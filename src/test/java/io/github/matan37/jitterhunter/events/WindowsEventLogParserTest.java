package io.github.matan37.jitterhunter.events;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WindowsEventLogParserTest {

    // Shape of `wevtutil qe <log> /f:xml /e:Events` output (trimmed).
    private static final String XML = """
            <Events><Event xmlns='http://schemas.microsoft.com/win/2004/08/events/event'><System>\
            <Provider Name='Microsoft-Windows-WLAN-AutoConfig' Guid='{9580d7dd-0379-4658-9870-d5be7d52d6de}'/>\
            <EventID>8003</EventID><Version>0</Version><Level>4</Level>\
            <TimeCreated SystemTime='2026-12-18T10:57:54.0730000Z'/>\
            <Channel>Microsoft-Windows-WLAN-AutoConfig/Operational</Channel></System>\
            <EventData><Data Name='SSID'>Kawiarnia Żółw</Data></EventData></Event>\
            <Event xmlns='http://schemas.microsoft.com/win/2004/08/events/event'><System>\
            <Provider Name='Microsoft-Windows-NCSI'/><EventID>4042</EventID>\
            <TimeCreated SystemTime='2026-12-18T10:58:01.5000000Z'/></System></Event></Events>
            """;

    @Test
    void parsesIdTimeAndShortSource() {
        List<SystemEvent> events = WindowsEventLogSource.parse(XML);
        assertEquals(2, events.size());

        assertEquals(8003, events.get(0).eventId());
        assertEquals("WLAN-AutoConfig", events.get(0).source());
        assertEquals(Instant.parse("2026-12-18T10:57:54.073Z"), events.get(0).time());

        assertEquals("NCSI #4042", events.get(1).key());
    }

    @Test
    void emptyOrBrokenInputGivesEmptyList() {
        assertTrue(WindowsEventLogSource.parse("").isEmpty());
        assertTrue(WindowsEventLogSource.parse("<Events></Events>").isEmpty());
        assertTrue(WindowsEventLogSource.parse("not xml at all").isEmpty());
    }
}
