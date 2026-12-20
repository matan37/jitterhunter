# JitterHunter

**Find lag that comes on a timer.**

Your internet speed test looks fine, but game streaming (Moonlight, Steam Link, GeForce Now),
video calls or remote desktop stutter every few minutes. Very often that lag is not your
internet line at all: something on your own computer fires on a schedule, most commonly a
Wi-Fi background scan, and briefly knocks the connection off the air.

JitterHunter measures your connection to your router, finds the lag episodes, and checks
whether they line up on a timer. If they do, it tells you the period and the likely cause.

```
VERDICT: PERIODIC - one episode every 600 s (10.0 min), timing varies only 0.0%.
6 of 16 episodes line up on this timer; the rest look like random blips.
Something on a timer is causing this, not your internet line.

Likely causes:
  - ~10 min: Wi-Fi driver background scan (well known on Intel AX200/AX210/AX211/BE200).
```

## How it works

1. **Measure**: runs the system `ping` against your router (found automatically) once per
   second and saves every reply to a CSV as it arrives.
2. **Detect episodes**: a reply is "bad" if it is slower than
   `median + max(5 × MAD, 30 ms)`. Missing replies (gaps) also count. Bad moments close
   together are merged into one episode. Median/MAD are used because they are not distorted
   by the spikes themselves.
3. **Find the timer**: every gap between two episodes is a candidate period *P*. For each
   one, follow the chain `start, start+P, start+2P, ...` with a tight tolerance
   (max(1.5 s, 0.5 % of P)). The longest chain wins. A chain of 4+ episodes is periodic.
   This stays robust when random one-off blips are mixed in.
4. **Explain**: the period is matched against causes reported on forums
   (Intel background scan ~10 min, OS Wi-Fi scans ~1 min, macOS AWDL every few seconds, ...).

Works on Windows, macOS and Linux. Windows ping output is localized (EN `time=`, PL `czas=`,
TR `süre=`), so the parser only relies on parts that are the same in every language.

## Usage

Requires Java 21.

```bash
mvn package
java -jar target/jitterhunter-0.1.0.jar simulate          # demo on fake data, no network
java -jar target/jitterhunter-0.1.0.jar collect 30         # measure 30 min, then analyze
java -jar target/jitterhunter-0.1.0.jar collect 30 192.168.1.1 run1.csv
java -jar target/jitterhunter-0.1.0.jar analyze run1.csv   # re-analyze a saved recording
```

Tip: record 30-60 minutes while doing the thing that stutters. Then repeat with
Bluetooth off / on. If lag only appears with Bluetooth on, it is Wi-Fi/Bluetooth coexistence.

## Project layout

| Package | Responsibility |
|---|---|
| `ping` | `Platform` (strategy per OS: ping command, gateway lookup), `PingParser`, `PingCollector` |
| `analysis` | `SpikeDetector`, `PeriodicityAnalyzer`, `CauseHints`, `Report` |
| `io` | `CsvStore` |
| `sim` | `Simulator`: fake recordings with a known problem, used by tests and the demo |

## Roadmap

- [x] Week 1: collector, CSV, spike detection, periodicity, cause hints
- [ ] Week 2: confirm causes by matching OS Wi-Fi log timestamps
      (Windows `WLAN-AutoConfig/Operational`, Linux `iw event -t`, macOS `log stream`)
- [ ] Week 3: before/after chart (HTML report), demo video
- [ ] Fix mode: apply a fix while a game/stream is running, undo it afterwards
- [ ] Tolerate a missed beat in the timer chain

## License

MIT
