package io.github.matan37.jitterhunter.analysis;


public record SpikeEvent(long startMillis, long endMillis, double peakRttMs, int lostReplies) {

    public double durationSeconds() {
        return Math.max(1, endMillis - startMillis) / 1000.0;
    }
}
