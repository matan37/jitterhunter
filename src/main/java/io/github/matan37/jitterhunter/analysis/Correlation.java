package io.github.matan37.jitterhunter.analysis;

/**
 * How strongly one kind of system event is tied to the lag episodes.
 *
 * @param key      event kind, e.g. "WLAN-AutoConfig #8003"
 * @param total    how many times this event happened during the recording
 * @param hits     how many of those happened close to the start of a lag episode
 * @param expected how many hits we would expect by pure chance
 * @param lift     hits / expected. ~1 = coincidence, 5+ = strongly linked to the lag
 */
public record Correlation(String key, int total, int hits, double expected, double lift) {
}
