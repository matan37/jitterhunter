package io.github.matan37.jitterhunter.sim;

import io.github.matan37.jitterhunter.Sample;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;


public final class Simulator {

    private Simulator() {
    }


    public static List<Sample> generate(int minutes, int periodSeconds, long seed) {
        Random rnd = new Random(seed);
        List<Sample> out = new ArrayList<>();
        long t0 = 1_765_000_000_000L;
        int total = minutes * 60;

        for (int sec = 0; sec < total; sec++) {
            double rtt = 3 + rnd.nextGaussian() * 0.8;
            if (rnd.nextDouble() < 0.003) rtt += 20 + rnd.nextInt(40);

            if (periodSeconds > 0) {
                int intoCycle = (sec - 30) % periodSeconds;
                if (sec >= 30 && intoCycle < 8) {
                    if (intoCycle == 3 || intoCycle == 4) continue;
                    rtt = 80 + rnd.nextInt(150);
                }
            }
            long jitter = rnd.nextInt(40);
            out.add(new Sample(t0 + sec * 1000L + jitter, Math.max(0.5, rtt)));
        }
        return out;
    }
}
