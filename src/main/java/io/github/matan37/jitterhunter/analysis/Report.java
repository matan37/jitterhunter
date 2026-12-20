package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.Sample;
import io.github.matan37.jitterhunter.events.SystemEvent;
import io.github.matan37.jitterhunter.ping.Platform;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;


public final class Report {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private Report() {
    }

    /** Minimum hits and lift for an event to be called a suspect. */
    static final int SUSPECT_MIN_HITS = 2;
    static final double SUSPECT_MIN_LIFT = 3.0;

    public static String build(List<Sample> samples, Platform platform) {
        return build(samples, platform, null); // null = logs were not checked (e.g. simulated data)
    }

    /**
     * @param events OS events from the recording period. Empty list = logs were read and had nothing;
     *               null = logs were not checked at all, so the evidence section is skipped.
     */
    public static String build(List<Sample> samples, Platform platform, List<SystemEvent> events) {
        SpikeDetector.Result spikes = new SpikeDetector().detect(samples);
        PeriodicityAnalyzer.Result period = new PeriodicityAnalyzer().analyze(spikes.events());

        double minutes = (samples.getLast().epochMillis() - samples.getFirst().epochMillis()) / 60_000.0;
        StringBuilder sb = new StringBuilder();
        sb.append("=== JitterHunter report ===\n");
        sb.append(f("Samples: %d over %.1f min (one every ~%d ms)%n", samples.size(), minutes, spikes.normalIntervalMs()));
        sb.append(f("Normal RTT (median): %.1f ms, spike threshold: %.1f ms%n", spikes.medianRttMs(), spikes.thresholdMs()));
        sb.append(f("Lag episodes found: %d%n%n", spikes.events().size()));

        for (SpikeEvent e : spikes.events()) {
            String peak = Double.isNaN(e.peakRttMs()) ? "only lost replies" : f("peak %.0f ms", e.peakRttMs());
            String length = e.endMillis() == e.startMillis() ? "  <1 s" : f("%4.1f s", e.durationSeconds());
            sb.append(f("  %s  %s  %s%s%n",
                    TIME.format(Instant.ofEpochMilli(e.startMillis())), length, peak,
                    e.lostReplies() > 0 ? f(", %d lost", e.lostReplies()) : ""));
        }

        long serious = spikes.events().stream().filter(SpikeEvent::isSerious).count();

        sb.append('\n');
        if (period.periodic()) {
            sb.append(f("VERDICT: PERIODIC - one episode every %.0f s (%.1f min), timing varies only %.1f%%.%n",
                    period.periodSeconds(), period.periodSeconds() / 60, period.coefficientOfVariation() * 100));
            sb.append(f("%d of %d episodes line up on this timer; the rest look like random blips.%n",
                    period.matchedEvents(), period.totalEvents()));
            sb.append("Something on a timer is causing this, not your internet line.\n\nLikely causes:\n");
            for (String hint : CauseHints.forPeriod(period.periodSeconds(), platform)) {
                sb.append("  - ").append(hint).append('\n');
            }
        } else if (serious == 0) {
            sb.append(f("VERDICT: STABLE - %s in %.0f min, no lost replies, nothing above %.0f ms. Nothing to fix.%n",
                    spikes.events().isEmpty() ? "no lag at all" : plural(spikes.events().size(), "minor blip"),
                    minutes, SpikeEvent.SERIOUS_RTT_MS));
        } else if (spikes.events().size() < PeriodicityAnalyzer.MIN_EVENTS) {
            sb.append(f("VERDICT: %s, %d serious (lost replies or >= %.0f ms), but too few to check for a timer "
                    + "(need %d).%nRecord again for 60+ min to see whether it repeats.%n",
                    plural(spikes.events().size(), "lag episode"), serious, SpikeEvent.SERIOUS_RTT_MS,
                    PeriodicityAnalyzer.MIN_EVENTS));
        } else {
            sb.append(f("VERDICT: NOT periodic - %d serious episode(s) at random times. Looks like interference, "
                    + "congestion or a router/driver hiccup rather than a scheduled task.%n", serious));
        }

        appendEvidence(sb, samples, spikes.events(), events, platform);
        return sb.toString();
    }

    /** Section 2: which OS events line up with the lag episodes. */
    private static void appendEvidence(StringBuilder sb, List<Sample> samples,
                                       List<SpikeEvent> spikes, List<SystemEvent> events, Platform platform) {
        if (events == null || spikes.isEmpty()) return;
        if (events.isEmpty()) {
            // Only worth saying for real problems: tiny blips never show up in OS logs anyway.
            boolean anySerious = spikes.stream().anyMatch(SpikeEvent::isSerious);
            if (platform == Platform.WINDOWS && anySerious) {
                sb.append("\n=== Evidence from system logs ===\n");
                sb.append("Windows logged NO Wi-Fi or connectivity events during this recording.\n");
                sb.append("So the lag happened while Windows still considered the link up: the cause is below\n");
                sb.append("what Windows logs (Wi-Fi driver, radio interference, or the router itself).\n");
                sb.append("(If you saw a 'could not read' warning above, the logs were not readable instead.)\n");
            }
            return;
        }

        sb.append(f("%n=== Evidence from system logs (%d events read) ===%n", events.size()));
        List<Correlation> correlations;
        try {
            correlations = new EventCorrelator().correlate(spikes, events,
                    Instant.ofEpochMilli(samples.getFirst().epochMillis()),
                    Instant.ofEpochMilli(samples.getLast().epochMillis()));
        } catch (UnsupportedOperationException e) {
            sb.append("  (EventCorrelator not implemented yet: ").append(e.getMessage()).append(")\n");
            return;
        }

        sb.append(f("  %-32s %6s %5s %9s %7s%n", "event", "total", "hits", "expected", "lift"));
        for (Correlation c : correlations.subList(0, Math.min(8, correlations.size()))) {
            sb.append(f("  %-32s %6d %5d %9.2f %7.1f%n", c.key(), c.total(), c.hits(), c.expected(), c.lift()));
        }

        List<Correlation> suspects = correlations.stream()
                .filter(c -> c.hits() >= SUSPECT_MIN_HITS && c.lift() >= SUSPECT_MIN_LIFT)
                .toList();
        if (suspects.isEmpty()) {
            sb.append("\nNo logged event lines up with the lag. The cause is not written to these logs "
                    + "(e.g. driver-level Wi-Fi scans) - try the Bluetooth on/off test.\n");
        } else {
            Correlation top = suspects.getFirst();
            sb.append(f("%nSUSPECT: %s - %d of %d times it happened right at a lag episode "
                    + "(%.1fx more than chance).%n", top.key(), top.hits(), top.total(), top.lift()));
            sb.append("Look it up: Event Viewer > Applications and Services Logs > Microsoft > Windows > "
                    + "WLAN-AutoConfig (or NCSI) > Operational, filter by this Event ID.\n");
        }
    }

    private static String plural(long n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    private static String f(String format, Object... args) {
        return String.format(Locale.ROOT, format, args);
    }
}
