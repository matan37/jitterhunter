package io.github.matan37.jitterhunter;

import io.github.matan37.jitterhunter.analysis.Report;
import io.github.matan37.jitterhunter.chart.SvgChart;
import io.github.matan37.jitterhunter.events.SystemEvent;
import io.github.matan37.jitterhunter.io.CsvStore;
import io.github.matan37.jitterhunter.ping.PingCollector;
import io.github.matan37.jitterhunter.ping.Platform;
import io.github.matan37.jitterhunter.sim.Simulator;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;


public final class JitterHunter {

    public static void main(String[] args) throws Exception {
        String cmd = args.length > 0 ? args[0] : "help";
        Platform platform = Platform.current();

        switch (cmd) {
            case "collect" -> collect(args, platform);
            case "analyze" -> {
                if (args.length < 2) usage();
                else analyze(CsvStore.read(Path.of(args[1])), platform);
            }
            case "events" -> listEvents(args.length > 1 ? Integer.parseInt(args[1]) : 60, platform);
            case "chart" -> {
                if (args.length < 2) usage();
                else chart(Path.of(args[1]), args.length > 2 ? Path.of(args[2]) : null);
            }
            case "simulate" -> {
                int minutes = args.length > 1 ? Integer.parseInt(args[1]) : 60;
                int period = args.length > 2 ? Integer.parseInt(args[2]) : 600;
                List<Sample> fake = Simulator.generate(minutes, period, 42);
                System.out.println("(simulated data: " + minutes + " min, lag every " + period + " s)\n");
                System.out.println(Report.build(fake, platform));
            }
            default -> usage();
        }
    }

    private static void collect(String[] args, Platform platform) throws Exception {
        int minutes = args.length > 1 ? Integer.parseInt(args[1]) : 30;
        String target = args.length > 2 ? args[2] : platform.findGateway().orElse(null);
        Path file = Path.of(args.length > 3 ? args[3] : "jitter-" + System.currentTimeMillis() + ".csv");

        if (target == null) {
            System.err.println("Could not find your router's IP. Pass it yourself, e.g.: collect 30 192.168.1.1");
            System.exit(1);
        }

        System.out.printf("Platform: %s | pinging %s for %d min -> %s%n", platform, target, minutes, file);
        System.out.println("Use the computer normally (or stream a game). Press Ctrl+C to stop early; data is saved as it goes.\n");

        int count;
        try (CsvStore store = new CsvStore(file)) {
            count = new PingCollector(platform).collect(target, Duration.ofMinutes(minutes), sample -> {
                store.append(sample);
                if (sample.rttMs() > 50) System.out.printf("  slow reply: %.0f ms%n", sample.rttMs());
            });
        }
        System.out.printf("%nCollected %d replies.%n%n", count);
        if (count >= 10) analyze(CsvStore.read(file), platform);
    }

    /** Draws a recording as an SVG image next to the CSV (or where asked). */
    private static void chart(Path csv, Path out) throws Exception {
        String name = csv.getFileName().toString().replaceFirst("\\.csv$", "") + ".svg";
        Path target = out != null ? out : csv.resolveSibling(name);
        java.nio.file.Files.writeString(target, new SvgChart().render(CsvStore.read(csv)));
        System.out.println("Chart written to " + target.toAbsolutePath());
    }

    /** Report on a recording, with evidence from the OS logs of the same time range. */
    private static void analyze(List<Sample> samples, Platform platform) {
        Instant from = Instant.ofEpochMilli(samples.getFirst().epochMillis());
        Instant to = Instant.ofEpochMilli(samples.getLast().epochMillis());
        List<SystemEvent> events = platform.eventSource().read(from, to);
        System.out.println(Report.build(samples, platform, events));
    }

    /** Shows which event IDs the OS wrote recently, so you can see what there is to correlate. */
    private static void listEvents(int minutes, Platform platform) {
        Instant to = Instant.now();
        List<SystemEvent> events = platform.eventSource().read(to.minus(Duration.ofMinutes(minutes)), to);
        System.out.printf("Events in the last %d min on %s: %d%n%n", minutes, platform, events.size());

        Map<String, Integer> counts = new TreeMap<>();
        for (SystemEvent e : events) counts.merge(e.key(), 1, Integer::sum);
        counts.forEach((key, n) -> System.out.printf("  %-32s x%d%n", key, n));
    }

    private static void usage() {
        System.out.println("""
                JitterHunter - find lag that comes on a timer

                  collect  [minutes] [target] [file.csv]   measure (default 30 min, your router), then analyze
                  analyze  file.csv                        analyze an existing recording
                  simulate [minutes] [periodSeconds]       demo with fake data, no network needed
                  events   [minutes]                       list what the OS logged recently (default 60)
                  chart    file.csv [out.svg]              draw a recording as an SVG image
                """);
    }
}
