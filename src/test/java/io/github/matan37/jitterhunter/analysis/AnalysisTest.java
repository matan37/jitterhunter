package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.Sample;
import io.github.matan37.jitterhunter.sim.Simulator;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AnalysisTest {

    private PeriodicityAnalyzer.Result run(List<Sample> samples) {
        SpikeDetector.Result spikes = new SpikeDetector().detect(samples);
        return new PeriodicityAnalyzer().analyze(spikes.events());
    }

    @Test
    void findsTenMinuteTimerDespiteRandomBlips() {
        PeriodicityAnalyzer.Result r = run(Simulator.generate(60, 600, 1));
        assertTrue(r.periodic());
        assertEquals(600, r.periodSeconds(), 3);
    }

    @Test
    void tenMinuteTimerWorksForManySeeds() {
        for (long seed = 0; seed < 50; seed++) {
            PeriodicityAnalyzer.Result r = run(Simulator.generate(60, 600, seed));
            assertTrue(r.periodic(), "seed " + seed);
            assertEquals(600, r.periodSeconds(), 3);
        }
    }

    @Test
    void findsOneMinuteTimer() {
        PeriodicityAnalyzer.Result r = run(Simulator.generate(20, 60, 2));
        assertTrue(r.periodic());
        assertEquals(60, r.periodSeconds(), 3);
    }

    @Test
    void cleanConnectionIsNotPeriodic() {
        for (long seed = 0; seed < 200; seed++) {
            assertFalse(run(Simulator.generate(60, 0, seed)).periodic(), "seed " + seed);
        }
    }

    @Test
    void lostRepliesBecomeAnEpisode() {
        List<Sample> s = new java.util.ArrayList<>();
        for (int i = 0; i < 60; i++) {
            if (i >= 20 && i < 25) continue; // 5 seconds with no replies
            s.add(new Sample(i * 1000L, 3.0));
        }
        SpikeDetector.Result r = new SpikeDetector().detect(s);
        assertEquals(1, r.events().size());
        assertEquals(5, r.events().getFirst().lostReplies());
    }

    @Test
    void needsEnoughEpisodes() {
        PeriodicityAnalyzer.Result r = new PeriodicityAnalyzer().analyze(List.of(
                new SpikeEvent(0, 1000, 100, 0), new SpikeEvent(60_000, 61_000, 100, 0)));
        assertFalse(r.periodic());
    }
}
