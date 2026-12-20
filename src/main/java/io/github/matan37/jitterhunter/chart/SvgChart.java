package io.github.matan37.jitterhunter.chart;

import io.github.matan37.jitterhunter.Sample;
import io.github.matan37.jitterhunter.analysis.SpikeDetector;
import io.github.matan37.jitterhunter.analysis.SpikeEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Draws one recording as a standalone SVG: latency over time on a log scale, the spike
 * threshold, and red bands where replies were lost. GitHub shows SVG files as images,
 * so the result can go straight into the README. Light and dark mode are both built in.
 */
public final class SvgChart {

    private static final int WIDTH = 960;
    private static final int HEIGHT = 340;
    private static final int LEFT = 64, RIGHT = 24, TOP = 72, BOTTOM = 44;
    private static final double MIN_MS = 1, MAX_MS = 1000; // log scale range
    private static final int MIN_LABEL_GAP_PX = 110;          // keep annotations from colliding
    private static final int COLUMN_PX = 2;                   // one line point per 2 px

    private final ZoneId zone;

    public SvgChart(ZoneId zone) {
        this.zone = zone;
    }

    public SvgChart() {
        this(ZoneId.systemDefault());
    }

    public String render(List<Sample> samples) {
        SpikeDetector.Result spikes = new SpikeDetector().detect(samples);
        long t0 = samples.getFirst().epochMillis();
        long t1 = samples.getLast().epochMillis();
        long serious = spikes.events().stream().filter(SpikeEvent::isSerious).count();
        long lost = spikes.events().stream().mapToLong(SpikeEvent::lostReplies).sum();

        Scale x = new Scale(t0, t1, LEFT, WIDTH - RIGHT);
        StringBuilder svg = new StringBuilder();
        header(svg);

        // Title + one-line summary
        DateTimeFormatter day = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(zone);
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm").withZone(zone);
        text(svg, LEFT, 28, "t1 title", "Wi-Fi latency to router, " + day.format(Instant.ofEpochMilli(t0))
                + "–" + hm.format(Instant.ofEpochMilli(t1)));
        double secondsPerColumn = (t1 - t0) / 1000.0 / ((WIDTH - LEFT - RIGHT) / (double) COLUMN_PX);
        text(svg, LEFT, 50, "t2 small", f("median %.0f ms · %s, %d serious · %s lost · "
                        + "line = worst reply per %.0f s · dashed = spike threshold %.0f ms · red = no replies",
                spikes.medianRttMs(), plural(spikes.events().size(), "lag episode"), serious,
                plural(lost, "reply", "replies"), secondsPerColumn, spikes.thresholdMs()));

        // Y grid (log scale) with labels
        for (double ms : new double[]{1, 10, 100, 1000}) {
            double y = y(ms);
            svg.append(f("<line class=\"grid\" x1=\"%d\" x2=\"%d\" y1=\"%.1f\" y2=\"%.1f\"/>%n", LEFT, WIDTH - RIGHT, y, y));
            text(svg, LEFT - 8, y + 4, "t2 small end", f("%.0f ms", ms));
        }

        // X axis: a tick every 10 minutes (every 5 if the recording is short)
        long stepMs = (t1 - t0) <= 40 * 60_000L ? 5 * 60_000L : 10 * 60_000L;
        long firstTick = ((t0 + stepMs - 1) / stepMs) * stepMs;
        for (long t = firstTick; t <= t1; t += stepMs) {
            double px = x.at(t);
            svg.append(f("<line class=\"axis\" x1=\"%.1f\" x2=\"%.1f\" y1=\"%d\" y2=\"%d\"/>%n",
                    px, px, HEIGHT - BOTTOM, HEIGHT - BOTTOM + 5));
            text(svg, px, HEIGHT - BOTTOM + 20, "t2 small mid", hm.format(Instant.ofEpochMilli(t)));
        }
        svg.append(f("<line class=\"axis\" x1=\"%d\" x2=\"%d\" y1=\"%d\" y2=\"%d\"/>%n",
                LEFT, WIDTH - RIGHT, HEIGHT - BOTTOM, HEIGHT - BOTTOM));

        // Red bands where replies were lost (drawn under the line)
        for (SpikeEvent e : spikes.events()) {
            if (e.lostReplies() == 0) continue;
            double a = x.at(e.startMillis()), b = Math.max(a + 4, x.at(e.endMillis()));
            svg.append(f("<rect class=\"band\" x=\"%.1f\" y=\"%d\" width=\"%.1f\" height=\"%d\"/>%n",
                    a, TOP, b - a, HEIGHT - BOTTOM - TOP));
        }

        // Spike threshold
        double thrY = y(spikes.thresholdMs());
        svg.append(f("<line class=\"thr\" x1=\"%d\" x2=\"%d\" y1=\"%.1f\" y2=\"%.1f\"/>%n", LEFT, WIDTH - RIGHT, thrY, thrY));

        // Latency line. 3600 points don't fit in 900 px, so each 2-px column shows the WORST reply in it
        // (we care about lag, so the max is the honest summary). Columns with no replies break the line.
        int columns = (WIDTH - LEFT - RIGHT) / COLUMN_PX;
        double[] worst = new double[columns];
        java.util.Arrays.fill(worst, Double.NaN);
        for (Sample s : samples) {
            int c = (int) Math.min(columns - 1, (x.at(s.epochMillis()) - LEFT) / COLUMN_PX);
            worst[c] = Double.isNaN(worst[c]) ? s.rttMs() : Math.max(worst[c], s.rttMs());
        }
        svg.append("<path class=\"line\" d=\"");
        boolean penDown = false;
        for (int c = 0; c < columns; c++) {
            if (Double.isNaN(worst[c])) {
                penDown = false;
                continue;
            }
            svg.append(penDown ? 'L' : 'M').append(f("%.1f %.1f ", LEFT + (c + 0.5) * COLUMN_PX, y(worst[c])));
            penDown = true;
        }
        svg.append("\"/>\n");

        // Annotations. Blackouts close together are grouped into one label ("4 blackouts, up to 9.6 s");
        // then big RTT spikes get a label if there is room. Worst first, never overlapping.
        List<Label> labels = new ArrayList<>();
        List<SpikeEvent> blackouts = spikes.events().stream().filter(e -> e.lostReplies() > 0).toList();
        for (int i = 0; i < blackouts.size(); ) {
            int j = i;
            while (j + 1 < blackouts.size()
                    && x.at(blackouts.get(j + 1).startMillis()) - x.at(blackouts.get(i).startMillis()) < MIN_LABEL_GAP_PX) {
                j++;
            }
            List<SpikeEvent> group = blackouts.subList(i, j + 1);
            double longest = group.stream().mapToDouble(SpikeEvent::durationSeconds).max().orElse(0);
            String text = group.size() == 1
                    ? f("%.1f s no reply", longest)
                    : f("%d blackouts, up to %.1f s", group.size(), longest);
            double groupEnd = Math.max(x.at(group.getLast().endMillis()), x.at(group.getLast().startMillis()) + 4);
            labels.add(new Label(x.at(group.getFirst().startMillis()), groupEnd, TOP + 6, text, 10_000 + longest));
            i = j + 1;
        }
        for (SpikeEvent e : spikes.events()) {
            if (e.lostReplies() == 0 && e.isSerious()) {
                double px = x.at(e.startMillis());
                labels.add(new Label(px, px, y(e.peakRttMs()), f("%.0f ms", e.peakRttMs()), e.peakRttMs()));
            }
        }
        labels.sort(Comparator.comparingDouble(Label::severity).reversed());
        List<Double> placed = new ArrayList<>();
        for (Label l : labels) {
            if (placed.stream().anyMatch(p -> Math.abs(p - l.x()) < MIN_LABEL_GAP_PX)) continue;
            placed.add(l.x());
            svg.append(f("<circle class=\"mark\" cx=\"%.1f\" cy=\"%.1f\" r=\"4\"/>%n", l.x(), l.y()));
            boolean nearRightEdge = l.textX() > WIDTH - RIGHT - 160;
            text(svg, nearRightEdge ? l.x() - 8 : l.textX() + 8, l.y() + 4,
                    "t1 small " + (nearRightEdge ? "end" : "start"), l.text());
        }

        svg.append("</svg>\n");
        return svg.toString();
    }

    /** x = where the dot goes, textX = where the text may start (after a group of bands). */
    private record Label(double x, double textX, double y, String text, double severity) {
    }

    private static double y(double ms) {
        double clamped = Math.max(MIN_MS, Math.min(MAX_MS, ms));
        double frac = (Math.log10(clamped) - Math.log10(MIN_MS)) / (Math.log10(MAX_MS) - Math.log10(MIN_MS));
        return HEIGHT - BOTTOM - frac * (HEIGHT - BOTTOM - TOP);
    }

    private record Scale(long t0, long t1, double px0, double px1) {
        double at(long t) {
            return px0 + (double) (t - t0) / Math.max(1, t1 - t0) * (px1 - px0);
        }
    }

    private static void header(StringBuilder svg) {
        svg.append(f("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 %d %d\" width=\"%d\" height=\"%d\" "
                + "role=\"img\" aria-label=\"Wi-Fi latency over time\">%n", WIDTH, HEIGHT, WIDTH, HEIGHT));
        svg.append("""
                <style>
                  .bg { fill: #ffffff; }
                  text { font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
                  .title { font-size: 16px; font-weight: 600; }
                  .small { font-size: 12px; }
                  .end { text-anchor: end; } .mid { text-anchor: middle; } .start { text-anchor: start; }
                  .t1 { fill: #191919; } .t2 { fill: #666666; }
                  .grid { stroke: #e6e6e6; stroke-width: 1; }
                  .axis { stroke: #b3b3b3; stroke-width: 1; }
                  .thr { stroke: #666666; stroke-width: 1; stroke-dasharray: 4 4; }
                  .line { fill: none; stroke: #257de0; stroke-width: 1.5; stroke-linejoin: round; }
                  .band { fill: #dc3c3d; fill-opacity: 0.18; }
                  .mark { fill: #dc3c3d; stroke: #ffffff; stroke-width: 2; }
                  @media (prefers-color-scheme: dark) {
                    .bg { fill: #191919; } .t1 { fill: #efefef; } .t2 { fill: #9c9c9c; }
                    .grid { stroke: #2e2e2e; } .axis { stroke: #555555; } .thr { stroke: #9c9c9c; }
                    .line { stroke: #338ced; } .band { fill-opacity: 0.28; } .mark { stroke: #191919; }
                  }
                </style>
                """);
        svg.append(f("<rect class=\"bg\" width=\"%d\" height=\"%d\" rx=\"8\"/>%n", WIDTH, HEIGHT));
    }

    private static void text(StringBuilder svg, double x, double y, String cls, String content) {
        svg.append(f("<text class=\"%s\" x=\"%.1f\" y=\"%.1f\">%s</text>%n", cls, x, y, escape(content)));
    }

    private static String plural(long n, String word) {
        return plural(n, word, word + "s");
    }

    private static String plural(long n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String f(String format, Object... args) {
        return String.format(Locale.ROOT, format, args);
    }
}
