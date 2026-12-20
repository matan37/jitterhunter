package io.github.matan37.jitterhunter.ping;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PingParserTest {

    @Test
    void windowsEnglish() {
        assertEquals(3.0, PingParser.parseRtt("Reply from 192.168.1.1: bytes=32 time=3ms TTL=64").getAsDouble());
    }

    @Test
    void windowsUnderOneMs() {
        assertEquals(1.0, PingParser.parseRtt("Reply from 192.168.1.1: bytes=32 time<1ms TTL=64").getAsDouble());
    }

    @Test
    void windowsPolish() {
        assertEquals(12.0, PingParser.parseRtt("Odpowiedź z 192.168.1.1: bajtów=32 czas=12ms TTL=64").getAsDouble());
    }

    @Test
    void windowsTurkish() {
        assertEquals(7.0, PingParser.parseRtt("192.168.1.1 yanıtı: bayt=32 süre=7ms TTL=64").getAsDouble());
    }

    @Test
    void macAndLinux() {
        assertEquals(4.512, PingParser.parseRtt("64 bytes from 192.168.1.1: icmp_seq=5 ttl=64 time=4.512 ms").getAsDouble());
    }

    @Test
    void nonReplyLinesAreIgnored() {
        assertTrue(PingParser.parseRtt("Request timed out.").isEmpty());
        assertTrue(PingParser.parseRtt("Pinging 192.168.1.1 with 32 bytes of data:").isEmpty());
        assertTrue(PingParser.parseRtt("round-trip min/avg/max/stddev = 2.1/3.4/9.9/1.2 ms").isEmpty());
        assertTrue(PingParser.parseRtt("").isEmpty());
    }
}
