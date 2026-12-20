package io.github.matan37.jitterhunter.events;

import java.time.Instant;
import java.util.List;

/**
 * Strategy: where to read system events from on this OS.
 * Windows reads the Event Log; other platforms return nothing for now.
 */
public interface EventSource {

    /** All events between from and to (inclusive). Never throws: returns an empty list if logs can't be read. */
    List<SystemEvent> read(Instant from, Instant to);

    EventSource NONE = (from, to) -> List.of();
}
