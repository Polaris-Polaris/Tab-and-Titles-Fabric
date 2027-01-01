# Verification

Run `./gradlew build` on JDK 25. The verifyTitles task loads the documented starter files and independent YAML fixtures through the mod configuration loader. It deliberately corrupts a temporary JSON snapshot and checks backup recovery. The corresponding warning is expected.

## Companion and dedicated permission checks

The headless companion check loads the built JAR, verifies side-specific entrypoints, mixin scope and packaged assets, then covers all 128 lock masks at each of the three window widths. It applies the changes to the same open screen and checks for overlapping buttons, stale controls and incorrect reset availability.

Use a disposable dedicated server for LuckPerms. The GameTest probe enters the server lifecycle partway through startup. With LuckPerms 5.5.85 it can report TT ALL PASS and then throw an exception in WebEditorStore during shutdown. Always check the end of the process log.

For a dedicated check, compile `dedicated/PermissionObserver.java` with Java 25 against the server mod, 26.3 server, its libraries, Fabric Loader and Fabric API modules. Package the resulting tt directory and `dedicated/fabric.mod.json` at the root of a separate test JAR. Keep both test JARs out of production. Use only the observer on the dedicated test server with Carpet, LuckPerms and a fresh local database. Start with `-Dtt.observePermissions=true`, enable `features.permissions` and disable `opFallback`. Spawn a Carpet player named TTCheckLP. If Carpet skips preloading, use the LP user info command for its UUID and confirm that the observer sees each change.

Change the disposable default group's `tabandtitles.admin.validate` and `tabandtitles.player.layout` nodes. In TT PERMISSION lines the corresponding command requirements should follow explicit grants and denials. Unset both and expect validate=false and layout=true. The observer reads the actual player's command source. Running execute as from the console can retain console privileges. Stop the dedicated server and check the shutdown log.

With both progress bars disabled and the other five switches editable, expect locks=48.
Deny `tabandtitles.player.settings.footer` and expect 50. Deny the parent
`tabandtitles.player.settings` and expect 127. Remove the two denials in reverse
order and expect 50, then 48 again, without reconnecting.

## Optional game integration

Run `./gradlew build probeJar`. Create an isolated Fabric 26.3 test server directory with Fabric API, the regular mod JAR and optionally Carpet. Copy build/verification/probe.jar into its mods directory and the YAML files from examples/ into its config/tabandtitles/titles directory. For this probe only, replace the empty rarity map in a copy of src/main/resources/defaults.yml with the mapping from verification/legacy-rarities.yml. Save it as config/tabandtitles/config.yml before launching so that the example titles resolve their ranks. In that disposable directory launch the Fabric server with the JVM flag `-Dtt.runProbe=true` before `-jar` and the arguments `--initSettings nogui` after the launcher JAR.

The probe creates a test world, uses dummy connections, runs the checks and exits the JVM. Keep it away from live servers. Expect TT ALL PASS, including the extra bot checks when Carpet is installed. TT BENCH reports five-run medians after two warmups. The synthetic ticks omit network transit and ordinary server workloads. The measured work includes the mod tick and injected statistic updates. Live server TPS requires separate testing. The probe never ships in the release JARs.

Run once with Carpet and once without it in separate directories. Keep the example title files installed. The probe covers pinning, changing visibility, per-player progress, the two advancement modes, favorite removal, expiry, reward windows and every pane color. The eight400menu benchmark opens a menu for each of eight simulated connections with 400 extra titles. The eight400stone benchmark targets a block with 200 matching rules. Compare bytes/tick as well as time across repeated runs on the same machine.


## 0.7.4 stability checks

Headless tests damage a temporary primary file during operation and force a write failure, then verify backup rotation and newer changes after retry. A disposable child JVM exits without running shutdown hooks after two confirmed batches and one more queued batch. On reopen, the eight profiles and first-unlock record must belong to the same confirmed or newer generation. This does not simulate a disk losing power.

For the accelerated probe add `-Dtt.soakTicks=1728000` alongside `-Dtt.runProbe=true` in the isolated game setup above. The probe calls the mod tick for eight simulated players, injects mining activity and exercises menu layouts. At 20 ticks per second the tick count corresponds to 24 hours. Elapsed wall time, network behavior and full server uptime are separate measurements. Heap samples after GC cover the entire test JVM. The probe also checks session cleanup and a final statistic change on disconnect.

## 0.7.1 stability checks

The integration probe queues a real title event immediately before reloading. The fixture grants one experience level to a mock player. It checks that the reward survives the reload and is paid only once across ten subsequent reloads. It also calls the same pending-event drain used before shutdown, tests invalid reloads and cycles through all three menu modes 90 times. Burst tests inject 4,050 menu clicks plus stale input from old windows. The headless storage test checks eight profiles after each of five save and reopen cycles, totaling 4,000 save requests. The writer can coalesce these requests. This does not simulate 4,000 separate disk writes or abrupt loss of power.

## 0.7.7 performance checks

The eight400menu case measures 2,000 mod ticks per round, with two warmups and five measured rounds. Compare binaries with the same probe, Java flags and fixture. The 0.7.6 binary can run the benchmark but does not implement the later slot reuse assertions. Additional tests change a statistic, first winner, rate visibility and ownership while the same menu is open. The probe creates its own ranks in temporary scenario directories. Its initial configuration still needs the example ranks and titles described above.


The dedicated comparison run used the same benchmark-only harness on both JARs. It ran the same measure and bench routines with five warmups, nine measured rounds and 12,000 ticks per non-idle round. The idle case kept 200,000 ticks. Both runs used identical configs, the base Fabric environment and a 2 GiB heap. Full integration and soak tests ran separately with the normal probe.
