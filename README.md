# Halftime

Halftime is a client-side Fabric mod by Misgiving. It measures frame times, records pacing problems and can try reversible adjustments when slowdown persists.

## Install

Put `halftime-0.2.1.jar` in the mods folder for Minecraft 1.21.11 with Fabric Loader 0.20.1 or newer and Java 21 or newer. The same JAR targets Windows, macOS and Linux. Install Fabric API in the same instance. If your pack already includes Fabric API, use that copy.

Halftime starts in monitor mode. All capture and reporting runs locally in the mod. Controls use chat commands and the configuration file.

## Capture and compare

| Command | Effect |
| --- | --- |
| `/halftime` | Show the latest pacing sample and diagnosis. |
| `/halftime monitor` | Measure pacing with analysis enabled. |
| `/halftime active` | Allow reversible FPS cap, particle and entity-view-scale trials. |
| `/halftime off` | Turn off analysis and restore normal rendering limits. An explicit capture can still record raw frames. |
| `/halftime export` | Start or stop a CSV capture for the current mode. |
| `/halftime report` | Show the summary from the last completed capture. |
| `/halftime reset` | Clear the learned actuator outcomes. |

For a comparison, repeat a route in off, monitor and active modes. Wait for world loading to settle and keep the shader pack, display settings and Java flags fixed. Start and stop a capture in each mode. CSVs and summaries go into `config/halftime/`. Capture starts on the next analysis pass. Try at least a few minutes per run so the 0.1% low contains more than a few frames.

Compare stutters per minute first, then p99, p99.9 and the 1% and 0.1% lows. In-game summaries group frame times into 0.1 ms bins below one second, with one overflow bin. The optional contributor script calculates exact CSV statistics with `python3 tools/compare.py off.csv monitor.csv active.csv`. It works with Python 3 on Windows, macOS and Linux.

## Settings and limits

Halftime applies temporary adjustments through game hooks. Minecraft keeps the original options, including across a crash. A manual change takes precedence. Render distance, simulation distance, shader packs and chunk-rebuild settings stay under player control. This release adds no GUI and uses no network connection during play.

Optional hardware telemetry can be supplied through `config/halftime/system.properties` by enabling `sidecar=true`. Capture, summaries and JVM/game diagnostics work with the default configuration. Supported sidecar fields are `epoch_ms`, `thermal`, `memory_pressure`, `gpu_percent`, `busiest_core_percent` and `background_cpu_percent`. The hardware signals are unavailable when there is no fresh local sample. Sodium's own chunk queue depth is unavailable in this build. Halftime reads Iris shader state through its public API.

## Build

Use JDK 21 and run `./gradlew clean build` on macOS or Linux, or `gradlew.bat clean build` on Windows. The output is in `build/libs/`. Tests cover frame statistics, capture output, recovery, manual changes and rollback. `./gradlew productionSmoke` starts an isolated client with the remapped release JAR. Use `-PsmokeMods=/absolute/path/to/mods` to add a local compatibility set.
