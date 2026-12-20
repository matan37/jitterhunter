package io.github.matan37.jitterhunter.events;

import java.time.Instant;

/**
 * One entry from the operating system's own logs (e.g. Windows Event Log).
 *
 * @param time    when the OS recorded it
 * @param source  which log/provider wrote it, e.g. "WLAN-AutoConfig"
 * @param eventId the provider's event number, e.g. 8003
 */
public record SystemEvent(Instant time, String source, int eventId) {

    /** Events with the same key are the "same kind" of event; correlation is done per key. */
    public String key() {
        return source + " #" + eventId;
    }
}
