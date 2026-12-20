package io.github.matan37.jitterhunter.analysis;


public record SpikeEvent(long startMillis, long endMillis, double peakRttMs, int lostReplies) {

    // At or above this RTT a spike is noticeable in games and calls.
    public static final double SERIOUS_RTT_MS = 100;

    public double durationSeconds() {
        return Math.max(1, endMillis - startMillis) / 1000.0;
    }

    // Serious = replies were lost, or the delay was big enough to notice. Small blips are normal on any Wi-Fi.
    public boolean isSerious() {
        return lostReplies > 0 || (!Double.isNaN(peakRttMs) && peakRttMs >= SERIOUS_RTT_MS);
    }
}
