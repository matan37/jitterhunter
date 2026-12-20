package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.events.SystemEvent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The spec for YOUR EventCorrelator. Don't change these to make them pass; change the code.
 *
 * Setup used by most tests: a 1000 s recording, 4 lag episodes at 100 s, 300 s, 500 s, 700 s,
 * window = 5 s  ->  4 windows x 10 s = 40 s covered  ->  coverage = 0.04
 */
class EventCorrelatorTest {

    private static final Instant START = Instant.ofEpochSecond(1_000_000);
    private static final Instant END = START.plusSeconds(1000);
    private static final Duration WINDOW = Duration.ofSeconds(5);

    private final EventCorrelator correlator = new EventCorrelator(WINDOW);

    private static SpikeEvent spikeAt(long second) {
        long ms = START.plusSeconds(second).toEpochMilli();
        return new SpikeEvent(ms, ms + 3000, 200, 0);
    }

    private static SystemEvent eventAt(double second, int id) {
        return new SystemEvent(START.plusMillis((long) (second * 1000)), "WLAN-AutoConfig", id);
    }

    private static final List<SpikeEvent> SPIKES = List.of(spikeAt(100), spikeAt(300), spikeAt(500), spikeAt(700));

    private static Correlation find(List<Correlation> list, int id) {
        return list.stream().filter(c -> c.key().endsWith("#" + id)).findFirst()
                .orElseThrow(() -> new AssertionError("no correlation for event #" + id));
    }

    // ---------- coverageSeconds ----------

    @Test
    void coverage_separateWindows() {
        assertEquals(40.0, EventCorrelator.coverageSeconds(SPIKES, WINDOW, START, END), 1e-9);
    }

    @Test
    void coverage_overlappingWindowsCountedOnce() {
        // windows [95,105] and [98,108] overlap -> union [95,108] = 13 s
        List<SpikeEvent> spikes = List.of(spikeAt(100), spikeAt(103));
        assertEquals(13.0, EventCorrelator.coverageSeconds(spikes, WINDOW, START, END), 1e-9);
    }

    @Test
    void coverage_clippedToRecording() {
        // window [-3, 7] -> only [0, 7] is inside the recording = 7 s
        List<SpikeEvent> spikes = List.of(spikeAt(2));
        assertEquals(7.0, EventCorrelator.coverageSeconds(spikes, WINDOW, START, END), 1e-9);
    }

    // ---------- correlate ----------

    @Test
    void eventRightBeforeEverySpike_isTheCause() {
        List<SystemEvent> events = List.of(eventAt(99, 8003), eventAt(299, 8003), eventAt(499, 8003), eventAt(699, 8003));
        Correlation c = find(correlator.correlate(SPIKES, events, START, END), 8003);

        assertEquals(4, c.total());
        assertEquals(4, c.hits());
        assertEquals(0.16, c.expected(), 1e-9);   // 4 * 0.04
        assertEquals(25.0, c.lift(), 1e-9);       // 4 / 0.16
    }

    @Test
    void frequentEventEverywhere_isJustCoincidence() {
        List<SystemEvent> events = new ArrayList<>();
        for (int s = 0; s < 1000; s += 2) events.add(eventAt(s + 0.5, 4000)); // 500 events, every 2 s
        Correlation c = find(correlator.correlate(SPIKES, events, START, END), 4000);

        assertEquals(500, c.total());
        assertEquals(20, c.hits());               // 5 per 10-second window
        assertEquals(20.0, c.expected(), 1e-9);   // 500 * 0.04
        assertEquals(1.0, c.lift(), 1e-9);
    }

    @Test
    void sortedByLiftHighestFirst() {
        List<SystemEvent> events = new ArrayList<>();
        for (int s = 0; s < 1000; s += 2) events.add(eventAt(s + 0.5, 4000));
        events.addAll(List.of(eventAt(99, 8003), eventAt(299, 8003), eventAt(499, 8003), eventAt(699, 8003)));
        events.sort((a, b) -> a.time().compareTo(b.time()));

        List<Correlation> result = correlator.correlate(SPIKES, events, START, END);
        assertEquals(2, result.size());
        assertTrue(result.get(0).key().endsWith("#8003"));
        assertTrue(result.get(1).key().endsWith("#4000"));
    }

    @Test
    void eventsOutsideRecordingAreIgnored() {
        List<SystemEvent> events = List.of(eventAt(-50, 8003), eventAt(99, 8003), eventAt(1200, 8003));
        Correlation c = find(correlator.correlate(SPIKES, events, START, END), 8003);
        assertEquals(1, c.total());
        assertEquals(1, c.hits());
    }

    @Test
    void eventNearTwoOverlappingSpikesCountsOnce() {
        List<SpikeEvent> spikes = List.of(spikeAt(100), spikeAt(103), spikeAt(500), spikeAt(700));
        List<SystemEvent> events = List.of(eventAt(101, 8003)); // inside BOTH of the first two windows
        Correlation c = find(correlator.correlate(spikes, events, START, END), 8003);
        assertEquals(1, c.hits());
    }

    @Test
    void noSpikes_noResults() {
        assertTrue(correlator.correlate(List.of(), List.of(eventAt(10, 8003)), START, END).isEmpty());
    }
}
