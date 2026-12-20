package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.Sample;
import io.github.matan37.jitterhunter.ping.Platform;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportTest {

    /** 60 min of 2-3 ms replies, plus optional small blips and one silent gap. */
    private static List<Sample> recording(int[] blipSeconds, int gapStart, int gapLength) {
        List<Sample> s = new ArrayList<>();
        for (int sec = 0; sec < 3600; sec++) {
            if (gapLength > 0 && sec >= gapStart && sec < gapStart + gapLength) continue;
            double rtt = 2 + (sec % 3) * 0.5;
            for (int b : blipSeconds) if (b == sec) rtt = 42;
            s.add(new Sample(sec * 1000L, rtt));
        }
        return s;
    }

    @Test
    void fewSmallBlipsIsStable() {
        String r = Report.build(recording(new int[]{600, 1800, 3000}, 0, 0), Platform.WINDOWS, List.of());
        assertTrue(r.contains("VERDICT: STABLE"), r);
        assertTrue(r.contains("3 minor blips"), r);
        assertFalse(r.contains("NO Wi-Fi"), r); // no scary note for harmless blips
    }

    @Test
    void cleanRecordingSaysNoLag() {
        String r = Report.build(recording(new int[]{}, 0, 0), Platform.WINDOWS, List.of());
        assertTrue(r.contains("no lag at all"), r);
    }

    @Test
    void lostRepliesAreSeriousAndExplained() {
        String r = Report.build(recording(new int[]{}, 1000, 9), Platform.WINDOWS, List.of());
        assertFalse(r.contains("STABLE"), r);
        assertTrue(r.contains("1 serious"), r);
        assertTrue(r.contains("NO Wi-Fi"), r);
    }

    @Test
    void simulatedDataNeverMentionsWindowsLogs() {
        String r = Report.build(recording(new int[]{}, 1000, 9), Platform.WINDOWS);
        assertFalse(r.contains("Evidence"), r);
    }
}
