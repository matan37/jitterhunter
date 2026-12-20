package io.github.matan37.jitterhunter.ping;

import io.github.matan37.jitterhunter.Sample;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.time.Duration;
import java.util.OptionalDouble;
import java.util.function.Consumer;


public final class PingCollector {

    private final Platform platform;

    public PingCollector(Platform platform) {
        this.platform = platform;
    }

    public int collect(String target, Duration duration, Consumer<Sample> listener) throws IOException {
        Process process = new ProcessBuilder(platform.pingCommand(target))
                .redirectErrorStream(true)
                .start();

        long deadline = System.currentTimeMillis() + duration.toMillis();
        int count = 0;


        Thread killer = Thread.ofVirtual().start(() -> {
            try {
                Thread.sleep(duration);
            } catch (InterruptedException ignored) {
                // stopped early
            }
            process.destroy();
        });

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), Platform.consoleCharset()))) {
            String line;
            while ((line = reader.readLine()) != null && System.currentTimeMillis() < deadline) {
                OptionalDouble rtt = PingParser.parseRtt(line);
                if (rtt.isPresent()) {
                    listener.accept(new Sample(System.currentTimeMillis(), rtt.getAsDouble()));
                    count++;
                }
            }
        } finally {
            killer.interrupt();
            process.destroy();
        }
        return count;
    }
}
