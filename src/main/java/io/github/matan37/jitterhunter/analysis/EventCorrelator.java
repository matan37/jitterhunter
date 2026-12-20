package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.events.SystemEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Answers: "Does event X happen right around the lag episodes more often than chance?"
 *
 * Around the START of every lag episode we draw a window [start - window, start + window].
 * An event inside any of those windows is a "hit".
 *
 * Some events are just frequent: if an event fires every second it lands in every window
 * by accident. So we compare against chance:
 *
 *   coverage = total length of all windows (overlaps counted ONCE, clipped to the recording)
 *              / length of the recording
 *   expected = total * coverage     (hits we'd get if the event were spread randomly)
 *   lift     = hits / expected
 *
 *   lift ~ 1   -> coincidence
 *   lift >= 3  -> suspicious; lift >= 5 with several hits -> very likely the cause
 *
 * Example: recording = 1000 s, 4 episodes, window = 5 s
 *   -> 4 windows of 10 s = 40 s covered -> coverage = 0.04
 *   An event happening 4 times, every time 1 s before an episode:
 *     hits = 4, expected = 4 * 0.04 = 0.16, lift = 25  -> found the cause
 */
public final class EventCorrelator {

    private final Duration window;

    public EventCorrelator(Duration window) {
        this.window = window;
    }

    public EventCorrelator() {
        this(Duration.ofSeconds(5));
    }

    /**
     * @return one Correlation per event key that occurs inside [recordingStart, recordingEnd],
     *         sorted by lift (highest first). Empty list if there are no spikes.
     */
    public List<Correlation> correlate(List<SpikeEvent> spikes, List<SystemEvent> events,
                                       Instant recordingStart, Instant recordingEnd) {
        if (spikes.isEmpty()) {
            return List.of();
        }

        // 1. Keep only events inside the recording, grouped by kind ("WLAN-AutoConfig #8003" -> its events).
        Map<String, List<SystemEvent>> byKey = new LinkedHashMap<>();
        for (SystemEvent e : events) {
            boolean inside = !e.time().isBefore(recordingStart) && !e.time().isAfter(recordingEnd);
            if (inside) {
                byKey.computeIfAbsent(e.key(), k -> new ArrayList<>()).add(e);
            }
        }

        // 2. What fraction of the recording is covered by spike windows? (same for every event kind)
        double recordingSeconds = Duration.between(recordingStart, recordingEnd).toMillis() / 1000.0;
        double coverage = coverageSeconds(spikes, window, recordingStart, recordingEnd) / recordingSeconds;

        // 3. For each kind: count hits, compare with what chance would give.
        List<Correlation> result = new ArrayList<>();
        for (Map.Entry<String, List<SystemEvent>> group : byKey.entrySet()) {
            List<SystemEvent> sameKind = group.getValue();

            int hits = 0;
            for (SystemEvent e : sameKind) {
                if (isNearAnySpike(e, spikes)) {
                    hits++; // counted once, even if it is near two overlapping spikes
                }
            }

            double expected = sameKind.size() * coverage;
            double lift = hits / expected;
            result.add(new Correlation(group.getKey(), sameKind.size(), hits, expected, lift));
        }

        // 4. Most suspicious first.
        result.sort(Comparator.comparingDouble(Correlation::lift).reversed());
        return result;
    }

    /**
     * Total seconds covered by the windows [spike.start - window, spike.start + window],
     * clipped to [recordingStart, recordingEnd], counting overlapping parts only once.
     *
     * Spikes come in time order, so we walk through the windows left to right and remember
     * where the already-counted part ends (blockEnd). Each new window only adds the part
     * that sticks out past blockEnd.
     *
     *   A = [95, 105], B = [98, 108]
     *   A: nothing counted yet   -> add 95..105 = 10 s, blockEnd = 105
     *   B: 98..105 already counted -> add 105..108 = 3 s, blockEnd = 108   => 13 s
     */
    static double coverageSeconds(List<SpikeEvent> spikes, Duration window,
                                  Instant recordingStart, Instant recordingEnd) {
        long w = window.toMillis();
        long recStart = recordingStart.toEpochMilli();
        long recEnd = recordingEnd.toEpochMilli();

        long totalMs = 0;
        long blockEnd = Long.MIN_VALUE; // end of the part we have already counted

        for (SpikeEvent s : spikes) {
            long from = Math.max(s.startMillis() - w, recStart); // window start, not before the recording
            long to = Math.min(s.startMillis() + w, recEnd);     // window end, not after the recording

            from = Math.max(from, blockEnd); // skip what was already counted
            if (to > from) {
                totalMs += to - from;
            }
            blockEnd = Math.max(blockEnd, to);
        }
        return totalMs / 1000.0;
    }

    private boolean isNearAnySpike(SystemEvent event, List<SpikeEvent> spikes) {
        for (SpikeEvent s : spikes) {
            if (isNear(event, s)) {
                return true;
            }
        }
        return false;
    }

    /** True if the event time is inside the window around this spike's start. */
    boolean isNear(SystemEvent event, SpikeEvent spike) {
        long t = event.time().toEpochMilli();
        return Math.abs(t - spike.startMillis()) <= window.toMillis();
    }
}
