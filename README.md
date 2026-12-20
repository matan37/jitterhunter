# JitterHunter

**Find lag that comes on a timer, and check what Windows was doing when it hit.**

Your internet speed test looks fine, but game streaming (Moonlight, Steam Link, GeForce Now),
video calls or remote desktop stutter every few minutes. Very often that lag is not your
internet line at all: something on your own computer fires on a schedule, most commonly a
Wi-Fi background scan, and briefly knocks the connection off the air.

JitterHunter measures your connection to your router, finds the lag episodes, checks
whether they line up on a timer, and lines them up against the Windows event logs to see
which system event (if any) happens at the same moment.

![One hour of Wi-Fi latency on my PC: four blackouts of up to 9.6 s](docs/run2-blackouts.svg)

*A real recording from my PC: an otherwise perfect 2 ms connection, and four blackouts of
up to 9.6 seconds within five minutes. Windows logged nothing during any of them.*

```
VERDICT: PERIODIC - one episode every 600 s (10.0 min), timing varies only 0.0%.
6 of 17 episodes line up on this timer; the rest look like random blips.

=== Evidence from system logs (46 events read) ===
  event                             total  hits  expected    lift
  WLAN-AutoConfig #8003                 6     6      0.28    21.2
  NCSI #4042                           40     0      1.89     0.0

SUSPECT: WLAN-AutoConfig #8003 - 6 of 6 times it happened right at a lag episode (21.2x more than chance).
```
*(simulated recording with a matching event added; your own results go in the table below)*

## Real-world results

Measured on my own PC: Windows 11, Intel Wi-Fi 6 AX201, 5 GHz, strong signal (-47 dBm),
pinging the router once per second.

| Run | Length | Median RTT | Lag episodes | Serious (lost replies / ≥100 ms) | Verdict |
|---|---|---|---|---|---|
| 1 | 30 min | 2 ms | 1 | 1 (149 ms) | too few to judge |
| 2 | 60 min | 2 ms | 9 | 4 (up to **9.6 s with no replies**, 22 lost) | not periodic |
| 3 | 60 min | 2 ms | 3 | 0 (max 44 ms) | stable |

Run 2 is the interesting one: four blackouts of 2.5-9.6 seconds within five minutes, and
**Windows logged no Wi-Fi or connectivity event at all** during the recording. Windows kept
reporting the link as connected while packets were not getting through, so the cause sits
below what Windows logs (driver, radio, or router). The blackouts did not repeat in run 3,
which points to an occasional hiccup rather than a scheduled task.

![Run 3: one stable hour](docs/run3-stable.svg)

## How it works

1. **Measure**: runs the system `ping` against your router (found automatically) once per
   second and saves every reply to a CSV as it arrives.
2. **Detect episodes**: a reply is "bad" if it is slower than
   `median + max(5 × MAD, 30 ms)`. Missing replies (gaps) also count. Bad moments close
   together are merged into one episode. Median/MAD are used because they are not distorted
   by the spikes themselves. Episodes with lost replies or ≥100 ms are marked *serious*;
   smaller blips are normal on any Wi-Fi.
3. **Find the timer**: every gap between two episodes is a candidate period *P*. For each
   one, follow the chain `start, start+P, start+2P, ...` with a tight tolerance
   (max(1.5 s, 0.5 % of P)). The longest chain wins. A chain of 4+ episodes is periodic.
   This stays robust when random one-off blips are mixed in.
4. **Collect evidence (Windows)**: reads `WLAN-AutoConfig/Operational` and `NCSI/Operational`
   with `wevtutil` (XML, so it works in any Windows language). For each kind of event:
   - *hits* = how many happened within ±5 s of a lag episode start
   - *expected* = how many would land there by chance
     (`total × time covered by the windows / recording length`, overlapping windows counted once)
   - *lift* = hits / expected. ~1 is coincidence; 3+ with 2+ hits is reported as a suspect.
5. **Explain**: the period is matched against causes reported on forums
   (Intel background scan ~10 min, OS Wi-Fi scans ~1 min, macOS AWDL every few seconds, ...).

Measuring works on Windows, macOS and Linux. Windows ping output is localized
(EN `time=`, PL `czas=`, TR `süre=`), so the parser only relies on parts that are the same in
every language. Event-log evidence is Windows-only for now.

## Download and run

1. Install **Java 21** or newer (e.g. [Eclipse Temurin](https://adoptium.net/)).
2. Download `jitterhunter.jar` from the [latest release](https://github.com/matan37/jitterhunter/releases/latest).
3. Open a terminal in the download folder:

```bash
java -jar jitterhunter.jar simulate          # demo on fake data, no network
java -jar jitterhunter.jar collect 60         # measure 60 min, then analyze
java -jar jitterhunter.jar collect 60 192.168.1.1 run1.csv
java -jar jitterhunter.jar analyze run1.csv   # re-analyze a saved recording
java -jar jitterhunter.jar events 120         # what Windows logged in the last 2 h
java -jar jitterhunter.jar chart run1.csv     # draw a recording as an SVG (run1.svg)
```

Build from source instead: `mvn package` (the jar ends up in `target/`).

Tips:
- Record **60 minutes**: a 10-minute timer needs at least 4 episodes to be confirmed.
- Turn off sleep mode while recording; sleep drops Wi-Fi and looks like lag.
- Repeat with Bluetooth off / on. If lag only appears with Bluetooth on, it is Wi-Fi/Bluetooth coexistence.

## Project layout

| Package | Responsibility |
|---|---|
| `ping` | `Platform` (strategy per OS: ping command, gateway lookup, event source), `PingParser`, `PingCollector` |
| `analysis` | `SpikeDetector`, `PeriodicityAnalyzer`, `EventCorrelator`, `CauseHints`, `Report` |
| `events` | `EventSource` (strategy), `WindowsEventLogSource` |
| `chart` | `SvgChart`: latency over time (log scale), blackouts in red, light + dark mode |
| `io` | `CsvStore` |
| `sim` | `Simulator`: fake recordings with a known problem, used by tests and the demo |

31 unit tests; CI runs them on Windows, macOS and Linux on every push, and pushing a
`v*` tag builds and publishes the jar to Releases.

## Roadmap

- [x] Collector, CSV, spike detection, periodicity, cause hints
- [x] Evidence: correlate lag with Windows event logs (lift vs. chance)
- [x] Real-world recordings on an Intel AX201
- [x] SVG chart of a recording (shown above, generated by `chart`)
- [ ] Demo video
- [ ] Keep the PC awake while recording
- [ ] Event logs on Linux (`iw event -t`) and macOS (`log stream`)
- [ ] Fix mode: apply a fix while a game/stream is running, undo it afterwards
- [ ] Tolerate a missed beat in the timer chain

## License

MIT
