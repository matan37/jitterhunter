package io.github.matan37.jitterhunter.events;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads Windows Event Log channels with the built-in `wevtutil` tool.
 *
 * Output is XML, which is the same in every Windows language (unlike `ping`),
 * so we read the numeric EventID and the timestamp, never the message text.
 */
public final class WindowsEventLogSource implements EventSource {

    /**
     * Logs that may explain Wi-Fi lag. Add more here if you find a useful one
     * (list all logs with: wevtutil el | findstr /i wlan).
     */
    public static final List<String> DEFAULT_LOGS = List.of(
            "Microsoft-Windows-WLAN-AutoConfig/Operational", // connect, disconnect, roaming
            "Microsoft-Windows-NCSI/Operational"             // Windows checking "am I online?"
    );

    private final List<String> logs;

    public WindowsEventLogSource() {
        this(DEFAULT_LOGS);
    }

    public WindowsEventLogSource(List<String> logs) {
        this.logs = logs;
    }

    @Override
    public List<SystemEvent> read(Instant from, Instant to) {
        List<SystemEvent> all = new ArrayList<>();
        for (String log : logs) {
            for (SystemEvent e : readLog(log, from)) {
                if (!e.time().isBefore(from) && !e.time().isAfter(to)) all.add(e);
            }
        }
        all.sort((a, b) -> a.time().compareTo(b.time()));
        return all;
    }

    private List<SystemEvent> readLog(String log, Instant from) {
        // Ask for "events at most N ms old" with timediff() instead of comparing to an absolute
        // timestamp: comparing @SystemTime to a string with microseconds silently matched nothing.
        // +1 min margin; the exact range is filtered in read().
        // No spaces in the query on purpose: avoids quoting problems on the Windows command line.
        long maxAgeMs = Duration.between(from, Instant.now()).toMillis() + 60_000;
        String query = "/q:*[System[TimeCreated[timediff(@SystemTime)<=" + maxAgeMs + "]]]";
        try {
            Process p = new ProcessBuilder("wevtutil", "qe", log, query, "/f:xml", "/e:Events")
                    .redirectErrorStream(true)
                    .start();
            String xml;
            try (InputStream in = p.getInputStream()) {
                xml = new String(in.readAllBytes(), Charset.defaultCharset());
            }
            p.waitFor();
            if (p.exitValue() != 0) {
                System.err.println("  (could not read " + log + ": " + xml.strip() + ")");
                return List.of();
            }
            return parse(xml);
        } catch (IOException e) {
            System.err.println("  (wevtutil not available: " + e.getMessage() + ")");
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }

    /** Parses wevtutil XML output (wrapped in an Events root). Public for tests. */
    public static List<SystemEvent> parse(String xml) {
        List<SystemEvent> events = new ArrayList<>();
        if (xml == null || xml.isBlank()) return events;
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(false);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var builder = f.newDocumentBuilder();
            builder.setErrorHandler(null); // we report errors ourselves below, no "[Fatal Error]" spam
            Document doc = builder.parse(new InputSource(new StringReader(xml)));

            NodeList nodes = doc.getElementsByTagName("Event");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element event = (Element) nodes.item(i);
                Element provider = first(event, "Provider");
                Element id = first(event, "EventID");
                Element created = first(event, "TimeCreated");
                if (provider == null || id == null || created == null) continue;
                try {
                    events.add(new SystemEvent(
                            Instant.parse(created.getAttribute("SystemTime")),
                            shortName(provider.getAttribute("Name")),
                            Integer.parseInt(id.getTextContent().trim())));
                } catch (DateTimeParseException | NumberFormatException ignored) {
                    // skip malformed entries
                }
            }
        } catch (Exception e) {
            System.err.println("  (could not parse event log XML: " + e.getMessage() + ")");
        }
        return events;
    }

    private static Element first(Element parent, String tag) {
        NodeList list = parent.getElementsByTagName(tag);
        return list.getLength() == 0 ? null : (Element) list.item(0);
    }

    /** "Microsoft-Windows-WLAN-AutoConfig" -> "WLAN-AutoConfig" for shorter reports. */
    static String shortName(String provider) {
        return provider.startsWith("Microsoft-Windows-") ? provider.substring("Microsoft-Windows-".length()) : provider;
    }
}
