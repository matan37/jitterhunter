package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.Sample;

import java.util.ArrayList;
import java.util.List;


public final class SpikeDetector {

    private final double k;
    private final double minExtraMs;
    private final double gapFactor;
    private final long mergeWindowMs;

    public SpikeDetector() {
        this(5.0, 30.0, 2.5, 3_000);
    }

    public SpikeDetector(double k, double minExtraMs, double gapFactor, long mergeWindowMs) {
        this.k = k;
        this.minExtraMs = minExtraMs;
        this.gapFactor = gapFactor;
        this.mergeWindowMs = mergeWindowMs;
    }

    public record Result(double medianRttMs, double thresholdMs, long normalIntervalMs, List<SpikeEvent> events) {
    }

    public Result detect(List<Sample> samples) {
        if (samples.size() < 10) {
            throw new IllegalArgumentException("Need at least 10 samples, got " + samples.size());
        }

        double[] rtts = samples.stream().mapToDouble(Sample::rttMs).toArray();
        double median = Stats.median(rtts);
        double threshold = median + Math.max(k * Stats.mad(rtts, median), minExtraMs);

        long[] gaps = new long[samples.size() - 1];
        double[] gapsD = new double[gaps.length];
        for (int i = 1; i < samples.size(); i++) {
            gaps[i - 1] = samples.get(i).epochMillis() - samples.get(i - 1).epochMillis();
            gapsD[i - 1] = gaps[i - 1];
        }
        long interval = Math.max(1, Math.round(Stats.median(gapsD)));

        List<SpikeEvent> events = new ArrayList<>();
        Builder current = null;

        for (int i = 0; i < samples.size(); i++) {
            Sample s = samples.get(i);

            // 1) Missing replies before this sample?
            if (i > 0 && gaps[i - 1] > gapFactor * interval) {
                long gapStart = samples.get(i - 1).epochMillis() + interval;
                int lost = (int) Math.max(1, Math.round((double) gaps[i - 1] / interval) - 1);

                current = mark(events, current, gapStart, s.epochMillis(), Double.NaN, lost);
            }
            // 2) Slow reply?
            if (s.rttMs() > threshold) {
                current = mark(events, current, s.epochMillis(), s.epochMillis(), s.rttMs(), 0);
            }
        }
        if (current != null) events.add(current.build());

        return new Result(median, threshold, interval, events);
    }


    private Builder mark(List<SpikeEvent> events, Builder current, long from, long to, double rtt, int lost) {
        if (current != null && from - current.end <= mergeWindowMs) {
            current.add(to, rtt, lost);
            return current;
        }
        if (current != null) events.add(current.build());
        Builder b = new Builder(from);
        b.add(to, rtt, lost);
        return b;
    }

    private static final class Builder {
        final long start;
        long end;
        double peak = Double.NaN;
        int lost;

        Builder(long start) {
            this.start = start;
            this.end = start;
        }

        void add(long time, double rtt, int lostReplies) {
            end = Math.max(end, time);
            if (!Double.isNaN(rtt)) peak = Double.isNaN(peak) ? rtt : Math.max(peak, rtt);
            lost += lostReplies;
        }

        SpikeEvent build() {
            return new SpikeEvent(start, end, peak, lost);
        }
    }
}
