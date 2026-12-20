package io.github.matan37.jitterhunter.ping;

import io.github.matan37.jitterhunter.events.EventSource;
import io.github.matan37.jitterhunter.events.WindowsEventLogSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Optional;

/**
 * Strategy per operating system: which ping command to run and how to find the
 * default gateway (your router). Add a new OS = add a new enum constant.
 */
public enum Platform {

    WINDOWS {
        @Override
        public List<String> pingCommand(String target) {
            return List.of("ping", "-t", target); // -t = run until stopped, 1 per second
        }

        @Override
        public Optional<String> findGateway() {
            // `route print 0.0.0.0` has a numeric line: 0.0.0.0  0.0.0.0  <gateway>  <interface> <metric>
            for (String line : run(List.of("route", "print", "0.0.0.0"))) {
                String[] p = line.trim().split("\\s+");
                if (p.length >= 3 && p[0].equals("0.0.0.0") && p[1].equals("0.0.0.0") && looksLikeIpv4(p[2])) {
                    return Optional.of(p[2]);
                }
            }
            return Optional.empty();
        }

        @Override
        public EventSource eventSource() {
            return new WindowsEventLogSource();
        }
    },

    MAC {
        @Override
        public List<String> pingCommand(String target) {
            return List.of("ping", target); // runs until stopped, 1 per second
        }

        @Override
        public Optional<String> findGateway() {
            for (String line : run(List.of("route", "-n", "get", "default"))) {
                String t = line.trim();
                if (t.startsWith("gateway:")) {
                    return Optional.of(t.substring("gateway:".length()).trim());
                }
            }
            return Optional.empty();
        }
    },

    LINUX {
        @Override
        public List<String> pingCommand(String target) {
            return List.of("ping", target);
        }

        @Override
        public Optional<String> findGateway() {
            // "default via 192.168.1.1 dev wlan0 ..."
            for (String line : run(List.of("ip", "route", "show", "default"))) {
                String[] p = line.trim().split("\\s+");
                if (p.length >= 3 && p[0].equals("default") && p[1].equals("via")) {
                    return Optional.of(p[2]);
                }
            }
            return Optional.empty();
        }
    };

    public abstract List<String> pingCommand(String target);

    public abstract Optional<String> findGateway();

    /** Where to read OS events from. Only Windows has one so far. */
    public EventSource eventSource() {
        return EventSource.NONE;
    }

    public static Platform current() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) return WINDOWS;
        if (os.contains("mac")) return MAC;
        return LINUX;
    }

    /**
     * Charset for reading tool output. Windows may use a legacy code page here; that's fine,
     * because parsing only relies on ASCII parts of the line ("TTL", "=", digits, "ms").
     */
    static Charset consoleCharset() {
        String native_ = System.getProperty("native.encoding");
        return native_ != null ? Charset.forName(native_) : Charset.defaultCharset();
    }

    private static List<String> run(List<String> command) {
        try {
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), consoleCharset()))) {
                List<String> lines = r.lines().toList();
                p.waitFor();
                return lines;
            }
        } catch (IOException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    private static boolean looksLikeIpv4(String s) {
        return s.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }
}
