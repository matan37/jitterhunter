package io.github.matan37.jitterhunter.ping;

import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public final class PingParser {

    private static final Pattern RTT = Pattern.compile("[=<]\\s*(\\d+(?:[.,]\\d+)?)\\s*ms", Pattern.CASE_INSENSITIVE);

    private PingParser() {
    }

    public static OptionalDouble parseRtt(String line) {
        if (line == null || !line.toLowerCase().contains("ttl")) {
            return OptionalDouble.empty();
        }
        Matcher m = RTT.matcher(line);
        if (!m.find()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(Double.parseDouble(m.group(1).replace(',', '.')));
    }
}
