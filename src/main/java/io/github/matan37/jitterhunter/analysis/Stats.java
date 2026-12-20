package io.github.matan37.jitterhunter.analysis;

import java.util.Arrays;


final class Stats {

    private Stats() {
    }

    static double median(double[] values) {
        if (values.length == 0) return Double.NaN;
        double[] v = values.clone();
        Arrays.sort(v);
        int mid = v.length / 2;
        return v.length % 2 == 1 ? v[mid] : (v[mid - 1] + v[mid]) / 2.0;
    }


    static double mad(double[] values, double median) {
        double[] dev = new double[values.length];
        for (int i = 0; i < values.length; i++) dev[i] = Math.abs(values[i] - median);
        return 1.4826 * median(dev);
    }

    static double mean(double[] values) {
        return Arrays.stream(values).average().orElse(Double.NaN);
    }

    static double std(double[] values) {
        double m = mean(values);
        double sum = 0;
        for (double x : values) sum += (x - m) * (x - m);
        return Math.sqrt(sum / values.length);
    }
}
