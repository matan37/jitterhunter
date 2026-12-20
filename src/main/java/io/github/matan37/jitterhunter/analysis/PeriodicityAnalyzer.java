package io.github.matan37.jitterhunter.analysis;

import java.util.ArrayList;
import java.util.List;


public final class PeriodicityAnalyzer {


    public static final int MIN_EVENTS = 4;

    public static final double MIN_PERIOD_S = 2.0;

    public record Result(boolean periodic, double periodSeconds, double coefficientOfVariation,
                         int matchedEvents, int totalEvents) {
    }


    static double tolerance(double period) {
        return Math.max(1.5, 0.005 * period);
    }

    public Result analyze(List<SpikeEvent> events) {
        int n = events.size();
        if (n < MIN_EVENTS) {
            return new Result(false, Double.NaN, Double.NaN, 0, n);
        }
        double[] starts = events.stream().mapToDouble(e -> e.startMillis() / 1000.0).toArray();

        double bestPeriod = Double.NaN;
        List<Double> bestGaps = List.of();

        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                double candidate = starts[j] - starts[i];
                if (candidate < MIN_PERIOD_S) continue;

                List<Double> gaps = chain(starts, j, candidate);
                gaps.addFirst(candidate);
                boolean better = gaps.size() > bestGaps.size()
                        || (gaps.size() == bestGaps.size() && candidate < bestPeriod);
                if (better) {
                    bestPeriod = candidate;
                    bestGaps = gaps;
                }
            }
        }

        double[] g = bestGaps.stream().mapToDouble(Double::doubleValue).toArray();
        double period = Stats.median(g);
        double cv = Stats.std(g) / Stats.mean(g);
        int chainLength = g.length + 1; // k gaps link k+1 episodes
        return new Result(chainLength >= MIN_EVENTS, period, cv, chainLength, n);
    }


    private static List<Double> chain(double[] starts, int from, double period) {
        double tol = tolerance(period);
        List<Double> gaps = new ArrayList<>();
        int current = from;
        boolean found = true;
        while (found) {
            found = false;
            for (int k = current + 1; k < starts.length; k++) {
                double d = starts[k] - starts[current];
                if (d > period + tol) break;
                if (Math.abs(d - period) <= tol) {
                    gaps.add(d);
                    current = k;
                    found = true;
                    break;
                }
            }
        }
        return gaps;
    }
}
