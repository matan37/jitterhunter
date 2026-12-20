package io.github.matan37.jitterhunter.analysis;

import io.github.matan37.jitterhunter.ping.Platform;

import java.util.ArrayList;
import java.util.List;


public final class CauseHints {

    private CauseHints() {
    }

    public static List<String> forPeriod(double periodSeconds, Platform platform) {
        List<String> hints = new ArrayList<>();

        if (periodSeconds >= 540 && periodSeconds <= 660) {
            hints.add("~10 min: Wi-Fi driver background scan (well known on Intel AX200/AX210/AX211/BE200). "
                    + "Check the adapter's 'Global BG Scan blocking' / roaming settings.");
        }
        if (periodSeconds >= 50 && periodSeconds <= 130) {
            hints.add("~1-2 min: the OS or an app scanning for Wi-Fi networks (location services, Wi-Fi menu/applet, "
                    + "or the access point scanning channels itself).");
        }
        if (periodSeconds >= 2 && periodSeconds <= 20 && platform == Platform.MAC) {
            hints.add("A few seconds on a Mac: AWDL (AirDrop / Continuity) hopping channels. "
                    + "Test with: sudo ifconfig awdl0 down  (undo: sudo ifconfig awdl0 up)");
        }
        if (periodSeconds >= 170 && periodSeconds <= 330) {
            hints.add("~3-5 min: periodic roaming scan to look for a better access point, often when signal is weak.");
        }
        if (hints.isEmpty()) {
            hints.add("No known match for this period yet. Next step: line it up with the OS Wi-Fi log.");
        }
        hints.add("Also try: run the same test with Bluetooth OFF, then ON with a controller/headset. "
                + "If lag only appears with Bluetooth on, it's Wi-Fi/Bluetooth coexistence.");
        return hints;
    }
}
