# Testing layers

| Layer | What | Command | Time |
|---|---|---|---|
| 1 | Unit tests on `core/` (pure logic) | `./gradlew build` | seconds |
| 2 | GameTests: headless server, real blocks/entities/ticks | `./gradlew runGameTest` | ~1 min |
| 3 | Long simulation runs: seeded world, claim a real village, fast-forward days, write metrics JSON | `scripts/simulate.sh <scenario> [days]` (by hand, not in verify) | ~1 min per in-game day |
| 4 | Client GameTests: real game on Xvfb, scripted, screenshots | `xvfb-run -a ./gradlew runClientGameTest` | ~2 min |

`scripts/verify.sh` runs layers 1, 2 and 4 (plus a stubbed self-test of the layer 3 script) and writes `reports/verify-summary.md` plus `reports/screenshots/`.
Client-test screenshots go through `ClientGameTestContextImpl.takeScreenshot`. The gametest mixin `ScreenshotToastClear` clears the vanilla toast manager on the client thread first, so a "New Recipe(s) Unlocked" toast cannot sit on the UI. It logs `SCREENSHOT_TOAST_CLEAR installed`; `verify.sh` fails if that line is missing. `VillageHeartClientTests.toastsClearedBeforeScreenshot` puts a toast up and asserts it is gone after the shot.
GitHub Actions runs the same script on every push.

Proven at setup: a deliberately broken GameTest fails the run (exit 1), so a green run means something.

## GameTest position helpers
In 1.21.11 `GameTestHelper.absolutePos(rel)` adds the offset to the structure origin and then runs `StructureTemplate.transform` with the test's rotation (`Mirror.NONE`). `relativePos(abs)` is not the inverse: it transforms the world position with `testRotation.getRotated(Rotation.CLOCKWISE_180)` and only then subtracts the origin. `transform` of `Rotation.NONE` is the identity, and of `CLOCKWISE_180` is `(2*pivotX - x, y, 2*pivotZ - z)`, so on an unrotated test (every test here) `relativePos(absolutePos(rel))` equals `-rel` and `absolutePos(relativePos(abs))` is the point rotated 180° around the origin, not `abs`. Feeding that result to `spawn`, `setBlock` or `getBlockState` (each calls `absolutePos` or `absoluteVec` again) therefore checks the mirrored cell, which is often air, so the assertion passes without looking at the real one. `relativeVec` is a different function: it subtracts the origin first and rotates by the test rotation with no extra 180°, so on an unrotated test it does undo `absoluteVec`; nothing in this suite calls it. Map a world `BlockPos` back with `VillageTestSupport.rel` (subtract `absolutePos(BlockPos.ZERO)` and assert the round trip) or compare world positions produced by `absolutePos`.

## Layer 4 and Fabric's NetworkSynchronizer (two stalls, two gametest mixins)
Fabric's client-gametest framework (fabric-client-gametest-api-v1 4.3.5, the newest for 1.21.11) counts in-flight packets so that every
tick ends with all packets handled. Its `NetworkSynchronizer.waitForPacketHandlers` checks "a packet is in flight and nothing is queued"
without the lock, then parks on `await(10 s)` without checking again. If the last packet is handled in between, the signal is lost, the
thread sleeps 10 s, the synchronizer marks itself invalid and the run dies with `AssertionError: Network synchronizer in invalid state`
plus a server crash. It hit on the server thread's first tick of a new world (the client's login packet races it, and only that thread could
make progress), more often under CPU load. Fix: the gametest-only, client-only mixin `dev.villageheart.gametest.mixin.NetworkSynchronizerLostWakeupFix`
(`villageheart-gametest.mixins.json`) wraps that `await`: it re-checks the predicate before parking and parks in 20 ms slices, keeping
Fabric's 10 s failure for a packet that really never arrives. It logs `LOST_WAKEUP_FIX installed` once and `LOST_WAKEUP_RESCUED` per rescue;
`verify.sh` fails if the first is missing and reports the rescue count. Do **not** set `fabric.client.gametest.disableNetworkSynchronizer`:
that would drop the "packets handled by the end of the tick" guarantee the client tests rely on. Remove the mixin when moving to a Fabric
version without `NetworkSynchronizer` (the mixin then no longer compiles; if the class stays but the `await` call changes, the
`required` injector stops the client at start-up, so it cannot silently stop working).

**Second stall: a leaked clientbound count when a singleplayer world closes.** Fabric counts a clientbound packet at the HEAD of the
server-side `Connection.sendPacket` and uncounts it when the client's `channelRead0` returns. `TestSingleplayerContext.close()` closes
the client's end of the in-memory channel (`ClientLevel.disconnect`), then `Minecraft.disconnect` calls `CLIENTBOUND.reset()` (at
`dropAllTasks`), its only reset. But Netty closes the server's end of a `LocalChannel` later, on that channel's own event loop, and the
integrated server keeps ticking meanwhile (the deferred disconnect runs in the client's tick phase, in parallel with the server's tick).
Until that close runs the server still sees `isConnected()`, so every packet it sends in that window is counted after the reset and then
fails to write to the closed client end: it is never uncounted. `disconnect` returns with `inFlightPackets > 0`, and the first client tick
after "Stopping server … All dimensions are saved" waits for packets that cannot come, for 10 s, then fails the run with the same
`AssertionError: Network synchronizer in invalid state` (stack: `postRunTasksHook` from `Minecraft.run`). CPU load delays the event loop and
widens the window; a busy server tick fills it. Seen naturally at the end of M8's `heartTabs` (it killed 20 villagers just before closing:
instrumentation counted 20 `set_entity_data` + 20 `set_entity_motion` + 1 `disconnect` sent after the reset, 41 in flight at the end of
`disconnect`); under the forced delay below even idle worlds leak (a `set_time`). Fix: the gametest-only, client-only mixin
`dev.villageheart.gametest.mixin.DisconnectInFlightLeakFix` re-applies Fabric's reset in `Minecraft.disconnect` after the client has waited
for the integrated server to stop (`isShutdown()`), before the next tick. There the client's connection is closed (nothing can be received)
and the server thread has finished (nothing can be sent), so any count left is a leak by construction. It changes nothing during gameplay
(a packet that really never arrives still fails after 10 s) and does not cover a disconnect from a dedicated server (not seen; Fabric's 10 s
would still report it). It logs `DISCONNECT_LEAK_FIX installed` once and `DISCONNECT_LEAK_CLEARED: n` per world close it repairs; `verify.sh`
fails if the first is missing and reports the count. Client tests should also quiesce before closing a world: no mass entity change in the
last ticks (wait until the effect has reached the client, as `heartTabs` now does after its kill), screens closed.
Forced reproduction (temporary probe, not committed): blocking the server channel's event loop for 500 ms when the client closes makes every
world close leak; without the fix the run dies at the first close, with it the run is green and logs `DISCONNECT_LEAK_CLEARED`.

## GameTests that touch the village claim (M1+)
The claim is global (one per world) and vanilla runs GameTests of the same test environment at the same time, so
claim tests would interfere. **Rule:** every test that reads or writes the claim declares its own environment,
`@GameTest(environment = "villageheart-gametest:<name>")`, backed by a JSON file
`src/gametest/resources/data/villageheart-gametest/test_environment/<name>.json` containing
`{"type": "minecraft:all_of", "definitions": []}`. It must call `VillageTestSupport.reset(h)` first and
`VillageTestSupport.done(h)` last. Use `VillageTestSupport.player(h, name, mode)` for players (a real `ServerPlayer`; the
vanilla mock player is always creative). `reset` clears the claim, leftover players, emerald items, the block-drops gamerule, and all POIs
(bells) within 48 blocks of the test, because bells of neighbouring or failed tests otherwise leak into "no bell nearby" checks.
Approach used in M1: custom environments (the documented single-sequence fallback was not needed). Probe tests `isolationProbeA/B` guard it.
Tests that wait need `maxTicks` set on the annotation (the default is short).

## Per-tick mod work and the 1 ms/tick budget (M2+)
All mod per-tick work must run either inside a `VillageSystem` (registered with `VillageSystems.register(id, system)`; runs once per
server tick while a claim exists) or inside `try (var t = VillageTicker.section()) { ... }` (for worker behaviour inside entity ticks).
`VillageTicker.TIMER` adds the sections of one tick into one sample; layer 3 reports its mean/p95/max per day as `village_ms.*`.
A separate tick listener, or behaviour code outside a section, escapes the budget measurement. GameTests T-L2-1 / T-L2-1b prove the hook measures real work.

## Needs GameTests (M11)
`NeedsGameTests`, `NeedsHousingGameTests`, `NeedsWorkGameTests`, `SimActionGameTests` (helpers in `NeedsTestSupport`). Rules:
- **Hooks.** `VillageTestSupport.reset` calls `NeedsTestHooks.disable()` (default needs for every worker, no dinner), so the worker tests of M7-M10 keep their
  pace. A `needs_<name>` test calls `NeedsTestHooks.enable()` after its scene. `existingWorkerTestsUnaffected` proves the switch.
- **Dinner** is triggered by `NeedsTestSupport.nextDinner(h)`: today's dinner counts as served, the clock goes to the NEXT day's 10980. Never a fixed day time.
  `storageScene` sweeps every villager within 100 blocks first (leftovers would eat the bread) and the test counts the census before the first dinner.
- Speed tests start at a day's 1000 with today's dinner marked as served and assert that `last_dinner_day` is unchanged at the end.
  Farmer gaps: 20 work units at x0.5 are 40 ticks, plus up to 2 for the planner (measured 40-42).
- `forcedChunkGrowsWithoutPlayer` pins the day time to noon with time frozen: saplings only grow in daylight (without it the test flaked at night).
- `SimActionGameTests` runs the scenario's own prefab/field/grove/hire actions in the yard through the `Host` interface (the simulation implements it too).

## Wage GameTests (M12+)
`WageGameTests` (helpers in `WageTestSupport`, environments `villageheart-gametest:wages_<name>`, structure `yard`, `skyAccess = true`). Rules:
- **Hooks.** `VillageTestSupport.reset` calls `NeedsTestHooks.disable()`, which also switches wages OFF (`NeedsOverride.wagesEnabled = false`): the wage
  system only consumes each day change, hires are not charged, nobody ever strikes. A wage test hires with wages off (so no hire is charged), then calls
  `NeedsTestHooks.enableWages()` (`WageTestSupport.wagesOn()`); fed/housed stay forced, `paid` always comes from the payroll. The old L4 tests run with wages off too
  (`VillageHeartClientTests` sets it); `TreasuryClientTests` turns them on.
- **`WorkerTestSupport.begin` first**: it turns `advance_time` on (the GameTest level has it off) and the day clock must run.
- **Crossing a dawn**: `WageTestSupport.toDawn(h, seq, out)` sets the day time to `index * 24000 + 23980` and waits (bound 60 ticks) until the payroll's
  `lastWageDay` is the next index; `out[0]` is the `PayResult` of the run (null when wages are off: the day was consumed). Never jump backwards except to
  test exactly that. `setPhase(h, 900)` moves inside the day without a new run.
- Dawn counters: `VillageDawn.register("test:<name>", ...)` (ids starting with `test:` are dropped by `reset` and `WageTestSupport.done`).
- Strike proofs make the striker the only one who can do the work (two farmers and one lumberjack: any fallen log is the striker's) plus a capability check
  (one deposit and the same worker fells a log). A first version told two lumberjacks apart by distance to the trees and flaked (a striker may wander).
- The far-chunk test (`frozenWhileHeartUnloaded`) claims a village 100 000 blocks away in a force-loaded chunk, un-forces it and polls (bound 200 ticks)
  until it unloads. It has no workers: the proof is that `lastWageDay` and the dawn counter do not move while the Heart is unloaded.
- **L4** `TreasuryClientTests.overviewStrike` (`treasury_overview.png`, `treasury_villagers.png`; `-Dvillageheart.l4.only=treasury` runs just this): hires charged
  with an empty treasury, a real right-click with 2 emeralds, the Overview and Villagers tab, the Deposit all and Withdraw 1 buttons. Emeralds for the button
  are put in the hotbar BEFORE the screen opens (a creative client ignores inventory updates while a menu with no slots is open; `Treasury` re-sends the
  inventory menu after a deposit or withdraw for the same reason).
- **L3** `starter` seeds the treasury with `villageheart treasury add 32` and asserts `max(wages.strikers) == 0 from day 1`, `sum(wages.runs) >= 8 from day 1`
  and `treasury <= treasury@prev - 2 from day 3`. Metrics: `wages.runs|bill|paid|spent|strikers`.

## Cook GameTests (M13)
`CookGameTests` (helpers in `CookTestSupport`; environments `villageheart-gametest:cook_<name>`, one per test; the file `cook_prefabs` belongs to `SimActionGameTests.starterCookPrefabs`).
- **Scene:** `CookTestSupport.scene(h)`: a valid Kitchen at `WorkerTestSupport.ORIGIN_A` (smoker in the first column, crafting table and chest in the far corners, the door cell kept free: a table in front of the door shuts the cook in) and a Storage at `ORIGIN_B`, 8 blocks apart. Work tests set the day time to 1000 (or 9800 for the dinner cutoff) after the scene is valid. Needs, dinner and wages are off as in every non-`needs_` test.
- **Counts are exact** (`BatchMath.simulate` is the oracle: the roadmap case is 10 beef + 9 wheat + 4 coal = 10 cooked beef, 3 bread, 2 coal, bank 600); only walking time varies, so time limits are measured bounds, `cookBound(items, batches) = items * 125 + batches * 360 + 400`. Roadmap tests log their ticks (`[m13] ...`).
- `restartMidBatchResumes` drops the cook runtime (`CookRuntime.resetForTests`) instead of reloading the entity: the inventory is the state, and the saved heat bank must not be charged twice. `tablesMatchVanilla` compares the core tables with the game's food components, `minecraft:smoking` recipes, furnace burn times and the `#logs_that_burn` tag.
- **Layer 4** `CookClientTests` (`cook_at_smoker.png`: the smoker `LIT` on the client and the cook's profession asserted; `villagers_tab_needs_fuel.png`: the row reads "Needs fuel").
- **Layer 3 baseline.** `starter_cook` compares nutrition per eaten item with the committed run `sim/baselines/starter.json` through `x@base` (only inside a function: `sum(food.eaten_nutrition@base) / sum(food.eaten_items@base)`; no baseline or a scope the baseline does not cover is a FAIL with a reason). The report carries `scenario_sha256` (SHA-256 of the scenario's canonical JSON) and `git_commit`; `StarterCookFilesTest` fails when `sim/scenarios/starter.json` changed since the baseline was captured. **Rule:** a change to `starter.json`, `DinnerPlanner`, `FoodRules` or the farmer's harvest rules re-captures the baseline in the same commit: `scripts/simulate.sh starter`, then `cp reports/sim/starter.json sim/baselines/starter.json`.

## Layer 3: simulations
`scripts/simulate.sh <scenario> [days] [--assert "<expr>"]... [--reload-at <day>] [--walk-log]` (`--list` shows the scenarios; `--world <dir>` runs a saved world, below). It boots a real headless
dedicated server (`./gradlew runSimulation`, a Loom run config over the `gametest` source set, run dir `build/run/sim`) on seed 1, finds the plains
village, force-loads it, joins a fixed creative fake owner (`SimOwner`), runs the scenario's setup actions (the `claim` action places the Heart
through the real `useItemOn` path), sets the time to dawn, records a baseline and sprints N days (24000 ticks each). Output:
`reports/sim/<scenario>.json` (one record per day, schema in `core.sim.MetricsJson`), `.summary.md`, `.log` (`.2.log` after a reload).
Expect about 50 s per in-game day on 4 cores; a 5-day run is 5-6 minutes. The script's timeout is `240 + 150 * days` seconds.

**Ticking area (sim-area).** A villager in a chunk that is loaded but not entity-ticking freezes for good, and in a real game the player's
simulation distance is what keeps a village's surroundings ticking. The sim stands in for that presence in two parts (`core.sim.SimArea`, glue `SimWorld` + `SimTickets`):
- **Static square.** ±`SimArea.staticRadiusChunks(CLAIM_RADIUS)` = ±6 chunks, force-loaded. It is centred on the village start until the claim, then on the
  **Heart's** chunk (`SimWorld.recentre`), so it covers the whole claim plus one chunk on any seed. On seed 1 the Heart is in the start chunk, so the chunks do not change.
- **Follow tickets.** Every 20 ticks each loaded hired worker gets a non-persistent ticket (`SimTickets.WORKER`, loading + simulation) that keeps its chunk
  and 2 chunks around it entity-ticking, like a player's simulation distance that goes where the action is. One ticket per occupied chunk, shared
  and reference-counted (`SimArea.Follower`). So a worker that strolls or flees past the square keeps its brain and walks home (vanilla HOME walk limit 150 blocks).
- **Still visible.** `work.workers.max_heart_distance` is the farthest a hired worker was from the Heart that day (sampled every 20 ticks, blocks, rounded down),
  and `starter` asserts it stays `< 150`. A worker past the walk-home limit is lost for real and fails the run. `work.workers.not_ticking` (sampled every 100 ticks)
  stays asserted `== 0`: a worker that is unloaded or frozen anyway (for example after `--reload-at`, which starts with no follow tickets) is still red.
- L1 `SimAreaTest` (square coverage, the reference counts, a random walk); L2 `SimActionGameTests.followTicketKeepsFarChunkTicking` (a far chunk ticks entities
  under the ticket, 2 chunks out ticks too, 3 does not; the ticket moves; release leaves nothing). The GameTest server does not wait between ticks, so the test
  generates the ticket's square synchronously first (asynchronous generation 60 000 blocks out lasted longer than 2000 ticks).

| Exit | Meaning |
|---|---|
| 0 | `PASS`, `clean_shutdown`, N day records, no crash report, Gradle rc 0 |
| 1 | `FAIL`: an assertion was false (red is red) and everything else was healthy |
| 2 | `ERROR`: crash, hang, compile failure, timeout, stalled or missing report, bad assertion text, lock held. Gradle's own exit code is never trusted: a server crash still ends it with 0 |
| 64 | usage error (unknown scenario, `days` not 0..365, `days 0` with `--assert`, bad `--reload-at`, a `--world` folder that is missing, not a saved world, without a village or overlapping the run dir, `--world` with `--reload-at`) |

Concurrency: every run kills only what it started (its process group, plus any process carrying its private `SIM_RUN_TOKEN`), uses its own server port, and locks `$SIM_DIR/.lock`. Different worktrees (each with its own `build/run/sim`) can simulate at the same time; a second run in the same directory is refused (exit 2). On a crash, `simulate.sh` rewrites the report itself: `status: ERROR`, `clean_shutdown: false`, `crash_reports: [...]`.

**Saved world (#77).** `scripts/simulate.sh --world <saved world dir> [days] [--assert "<expr>"]...` (default 2 days) runs a player's own
world instead of seed 1. The folder is copied into `$SIM_DIR/world` (without its `session.lock`) and never written; a folder inside the run dir,
or a run dir inside the folder, is refused (64), as is a folder without `level.dat` or `data/villageheart_village.dat`. The report is
`reports/sim/world_<folder name, lower case, [a-z0-9_]>.json`. The village already in the save is watched as it is: no claim, no site, no
build, no hires, no golem count; the save's own clock, weather and gamerules stay (random raids and sieges included). The static square is
force-loaded round the saved Heart and the follow tickets work as above; the owner stand-in `SimOwner` joins at the Heart once the square is
entity-ticking, and the run records its baseline then. The one assertion is `claimed == 1 on every day`, plus any `--assert`. `--reload-at`
is refused with `--world`. Kees's playtest world lives on Debbie (`~/vh-playtest-worlds/`, other players' data): never commit it; a run is
`DEBBIE_JOB_MAX_MIN=0 ~/.local/bin/debbie-run scripts/simulate.sh --world "<dir>" 2` (about 2 minutes a day). L1: `SimRequestTest`; the
script's arguments, the copy and the untouched original: `scripts/test-simulate.sh`.

**Walk log (#77).** Off in play: the walker (`WalkTo`) writes through `worker/walk/WalkLogger`, which opens only when the JVM has
`-Dvillageheart.walklog=<file>`, and `SimulationRun` sets that from the request. `--world` always has it; `--walk-log` turns it on for a seeded
scenario. The file is `reports/sim/<name>.walk.jsonl`, one JSON object per line (`core.sim.WalkLog`): `session` (the file was opened; walk ids
start again), `note`, and per walk `start` (villager, job, purpose, from, goal, reach, keep_trying, fastest, resumed, straight), `plan` (the mode
chosen: ROUTE, DIRECT with the reason (`short`, `underground`, `not hired`), BACK, or NONE before the wide plan; the planner's status, route
length, the route's end column against the goal: `end_flat`, `end_dy`, `wide`, and the route kind `route`: `dry` (the dry way on the surface),
`out` (the same, from a start in the water), `wet` (no dry way: it swims or goes through a cave); status `REUSED` with note `reused` is a walk
begun again that walks its last route instead of planning, and status `NO_DRY_WAY` with note `wide next` a wet route planned again in the
widest box), `hop_failed` (where, the blocked stretch), `back`, `direct`
(a fall-back to Minecraft's walker), `retarget`, `stall`, `end` (`arrived`, `unreachable`, `released`, `cut_short` (begun again elsewhere, or
not ticked for `WalkLogger.ABANDON_TICKS`), `open`; ticks, walked, route length, straight line, plans, failed hops, stalls). A walk is logged from
its first tick that walks: one that is already there is not a walk, and one that walks again after it arrived is a new, `resumed` one. The
purpose is what the call site set with `WalkTo.purpose` (deposit, home, bell, tool chest, job block, shelter, guard patrol, guard alarm), else the
class and method that began it (`LumberJob.fell`). `SimWalkWatch` adds a `track` line for every loaded hired villager every 20 ticks (position,
walk mode or VANILLA / ASLEEP / IDLE, goal, purpose, in water, and the kind of route it is on while it walks one) and a night check when the day time passes 13000 and 18000: a `night` line for
each loaded hired villager that is not asleep (position, bed, current walk) and a `night_check` line with the counts. At the end
`core.sim.WalkSummary` adds a **Walks** section to `.summary.md`: walks, outcomes, median and worst ticks, detour (walked / straight line, walks
that arrived over at least 8 blocks), stalls, failed hops and far route ends per purpose; the same per villager; the stuck spots (failed hops,
stalls, give-ups by block); villagers seen in water, their samples split by the route the walk was on (on a dry route, swimming out, no dry
way, no route) with the count of water samples during walks on a dry route; the night checks. L1 `WalkLogTest`, `WalkSummaryTest`. A 2-day run of a 12-worker town writes
about 5 MB.

`days = 0` is a smoke run (boot, locate, claim, baseline, stop; ~35 s). A scenario may still list actions on later days; they are not run.
`--reload-at D` stops the server cleanly after day D (tick order: record
the day, run due actions, write, halt), restarts on the same world and finishes the run; `reloads` in the report is `[D]`.

## Lively villagers GameTests (#92, #93, #94)
`LivelyGameTests` (listed under `fabric-gametest`; environments `villageheart-gametest:lively_<name>`, structure `walk_yard`, the walking scene helpers of `VillageWalkGameTests`). The meeting test hires four workers with `hireDirect` and sets their `MEETING_POINT`; the walking tests walk plain villagers with the test seam and make them lively with `WalkTo.setLivelyForTest(villager, speedFactor, greetChance)` (per villager, so parallel tests never share it): a factor of 1 for timing, a chance of 1 to force a greeting, 0 for none. A walker's own line across a road comes from its id: a test that needs walkers on known lines spawns them with fixed ids (`VillageWalkGameTests.walker(h, rel, id)`, ids from `idWithLine`). Several tests at once: the filter takes a `*` wildcard (`-Dfabric-api.gametest.filter=villageheart-gametest:lively_game_tests_*`); a comma list runs only the first. Layer 4: `LivelyClientTests` (`meeting_mingle`, `walk_lanes`, `greet_pass`; `-Dvillageheart.l4.only=meeting`, `lanes`, `greet`).

## Tavern GameTests (#116)
`TavernGameTests` (helpers `TavernTestSupport`; environments `villageheart-gametest:tavern_<name>`, structure `yard` with sky access; the evening ones turn mob spawning and weather off). `TavernTestSupport.evening(h, tavern)` claims, lays a plank floor, sets Village tier, builds the tavern (a 6 x 5 room at (8, 0, 16): two tables, note block, jukebox, lantern) and a bed per villager in the open yard, and stops the day clock; `worker(h, i, goes)` hires a farmer with `hireDirect` and fixes its evening with `Taverns.setGoesForTest` (in place of the 75 / 25 roll); `at(h, t)` sets a time within the current day. The tool tests (`aTavernGoerPutsItsToolBackBeforeTheTavern`, `aHomeGoerPutsItsToolBackFrom10000`) add a Farmhouse with one chest at `ORIGIN_A` (`farmhouse(h)`) and hire into it the usual way with an iron hoe in the pocket (`farmerWithHoe(h, i, goes)`), so the farmer owns that chest (`hoesInChest`). `spotOf` is the table spot a villager stands on (a listener's hop counts). Music: `TavernMusicSystem.setPerformerNightForTest(true/false)` replaces the 1-in-3 roll; `notesPlayed`, `performerOf` and `jukeboxOn` read the night by the tavern's marker. The shelter test starts a real raid (`RaidStart`) and holds its waves. `aTavernNightGivesACheerfulMorning` serves dinner itself (`Dinner.serve`, a Storage with bread at `ORIGIN_A`) and then jumps to the next morning, the one test here that crosses a day. Run them all with `-Dfabric-api.gametest.filter=villageheart-gametest:tavern_game_tests_*`. Layer 4: `TavernClientTests.tavernEvening` (`tavern_evening`, `-Dvillageheart.l4.only=tavern`).

## Raid and siege GameTests (M25)
GameTests share one overworld clock. A test that sets the time of day stays inside the current day (`atTime` in `ZombieSiegeGameTests` and `RaidLayoutGameTests`). `setDayTime` across a 24000 boundary looks like missed dawns to `WageGameTests.frozenWhileHeartUnloaded`. A filter that matches nothing exits 0 with zero tests; `scripts/check-gametest-log.sh` fails that. Pass the filter with `JAVA_TOOL_OPTIONS=-Dfabric-api.gametest.filter=...`, not `./gradlew -D...`.

**Zombie siege GameTests** (`ZombieSiegeGameTests`, #85, #62). Test structures stand next to each other and nothing clears the ground between them, so
whatever an earlier test left outside the 32 by 32 yard is still there. `ring` lays stone under and air over each wall line and over the
rows either side of it (the builder's stand points), outside the yard only; `siegeSpawnsOutsideAndCallsGuards` fills those rows with
cobblestone first (`leftovers`), which refused a line ("No place to stand") before. `siegeWaitsForSpawnChunksToTick` makes the first three cell
searches find nothing entity-ticking (`ZombieSiege.missTickingForTest`) and expects the three zombies: before the fix the first group was never
tried again (pending day spent, no record yet). `vanillaSiegeSuppressedInClaim` forces the control village's chunks (7 by 7 round it, `TestChunks`) until it
ends: a chunk loaded only with `getChunk` unloads a few ticks later (0 of 49 loaded at 17999), vanilla's siege reads the ground with
`getHeight`, which gives the bottom of the world in an unloaded chunk, and the control night then spawns nothing. The test asserts the control
is loaded before its night.

**Chunks the threats load (#107).** `ZombieSiegeGameTests.siegeReleasesItsChunks` lays the spawn ring's ground without forcing it, so the
siege has to make its own cells tick. The ring's chunks are first loaded without being simulated (`TestChunks.loadOnly`, a gametest
ticket with `FLAG_LOADING` only, waited for with `TestChunks.ready`): read from disk on a busy machine, a cell and its neighbours took
longer than the siege's 20-tick wait (one of five runs: two of three groups gave up). The test asserts the siege held chunks while it
ran and, after it ends, `ServerLevel.getForceLoadedChunks()` is the
set from before and `ThreatChunks` holds nothing. Its last step forces the ring with the `pad` helper and runs `VillageTestSupport.reset`:
the helper's chunks must be gone too. `RandomRaidGameTests.raidRingChunksReleased` does the same for the raid ring once a started raid is
stopped. **Rule:** a GameTest that force-loads a chunk does it with `TestChunks.force`; `VillageTestSupport.reset` lets go of all of them
(`SmithTestSupport.force` and `WorkerGameTests`' far chunks keep their own release).

**Leftovers outside the structure (#115).** Every batch starts its first test at the same corner, and vanilla clears only the
finished test's structure box, so anything a test leaves outside its 32 by 32 yard is still there for the tests after it, inside
their 80-block claim (#115, three CI failures: `heart_screen snapshot_of_seeded_village` 4 not 3, `visitor_only_gets_overview` 2 not 1,
`sim_action raid_golems_and_guard_level` adults 1 not 0). A full-suite probe found three villagers that outlived their test:
`randomRaidOnlyWhenLoaded`'s far village (below), `vanillaSiegeSuppressedInClaim`'s control village 200 blocks out (now tracked with
`WorkerTestSupport.track`, its chunks forced with `TestChunks` until the clean-up), and `DeathLogGameTests`' outsider, killed in a
chunk 90 blocks out that does not tick, so its body never went (now discarded by the test). `randomRaidOnlyWhenLoaded`'s far village (a bell and a villager 90 blocks out) stood on for about 28000 ticks
and was counted in later claims (`heart_screen snapshot_of_seeded_village`: "Expected population to be 3: was 4"). Its villager and
bell are recorded and taken by `RandomRaidGameTests.clearFarVillages` in `VillageTestSupport.reset`, with the chunk forced until then;
`farVillageLeavesNothingBehind` guards it, and `vanillaSiegeSuppressedInClaim` ends with the same check for its control village
(`VillageTestSupport.assertNoVillagerLeftAt`: the shared clean-up, then the chunk loaded again with its entities, then no living villager
within 16 blocks). **Rule:** a test that puts an entity or a block outside its structure takes it in the shared
clean-up (`WorkerTestSupport.spawnVillager` or `track` for villagers in loaded chunks).

`RaidLayoutGameTests.raidLayoutValid` (`villageheart-gametest:raid_layout`, structure `raid_yard`) builds `sim/scenarios/raid.json` without the site finder or the raid: grass, the prefabs, the `build` action's walls and gates, the hires. It asserts 438 defence cells, the wall lengths, four guard slots, and a threat score in 400..800.

Layer 3: `scripts/simulate.sh raid` (6 days, seed 1, a 44 by 32 ring, one scripted raid on day 3). `scripts/simulate.sh raid 0` builds day 0 and stops. `scripts/simulate.sh raid_reload --reload-at 3` is the same town with the raid at day 3 tick 20000, and it asserts the raid is active on day 3 and starts once. The resumed process seeds its raid meter from the live raid and the saved in-claim death count, so that raid is not a second start and the deaths from before the reload are not counted again. The raid town's guards are level 3. A chase that cannot path straight to the raider walks to the nearest gate first, and the chase reaches 32 blocks past the claim. `scripts/simulate.sh siege` (4 days, 8 zombies on day 2 at tick 18000, which is night on seed 1) is reported, not a roadmap gate. The roll switch stays off; a siege the action started still runs. `siege.started`, `siege.villager_deaths` and `lure.max_lured` reset when the day is recorded, so those assertions are scoped `from day 1`. The new `build` action takes a blueprint and a site-relative `from`/`to` and advances the line to the end. Prefab words `blast_furnace`, `anvil` and `builders_table` place the Smithy and the Builder's Hut.
Env: `SIM_TIMEOUT_SECONDS`, `SIM_STALL_SECONDS` (report must change at least this often, default 600), `SIM_START_SECONDS` (default 180), `SIM_GRADLE_CMD`.
`scripts/test-simulate.sh` (run by `verify.sh`) checks this exit-code contract against a stub server (`scripts/testdata/fake-sim.sh`).

M11 actions (`StarterActions`, field shapes checked at parse time by `core.sim.ActionSpecs`): `site` (find, flatten and light a patch of untouched
natural land near the Heart: `size`, `min_distance`, `max_distance`, optional `max_deviation` and `odd_percent` for rough plains), `prefab` (a room with its
marker: `building`, `at`, `size`, `door`, `contents`, `chest_items`), `field`, `grove`, `hire` (nearest free adult, teleported to the door; with `replace: true`
a replacement is hired whenever the job has nobody). Positions are relative to the site origin. `starter` carries the M12 hook (a `treasury add` command) in its
description. Concurrent runs in one checkout need their own `SIM_REPORT_DIR` as well as `SIM_DIR`.

Scenarios are `sim/scenarios/<name>.json` (`ScenarioFilesTest` parses every file in L1). Fields: `schema` 1, `name` (= file name), `description`,
`default_days`, optional `seed`, `actions` (`action`, optional `day` (0 = setup, before the baseline) and `tick` 0..23999), `assertions`.
Assertion language (`core.sim.Assertion`): `population >= population@day1 - 1 on every day`, `sum(deaths.total) <= 1`, `mean(village_ms.mean) < 1 from day 2`.
Scopes: `on every day | on last day | on day N | on days A..B | from day N` (default: last day). Day refs: `@day1 @first @last @prev` (not inside a
function). Functions: `sum mean min max`. An empty or out-of-range scope is a FAIL, never a pass; an unknown metric is a parse error.

How to extend (each one place + a test):
- **A scenario:** drop a JSON file in `sim/scenarios/`; L1 parses it. The self-tests `selftest_error|crash|hang` must end in exit 2 (harness checks).
- **An action type:** a `SimAction` in `dev.villageheart.sim.SimActions.ALL` plus the id in `ScenarioParser.ACTION_TYPES` (a GameTest keeps the two in sync).
  M2 has `claim` (optional `offset` from the bell), `command` (a server command run at the Heart; `~` is relative to it; failure is an ERROR), `fail`, `crash`, `hang`.
- **A metric:** a field in `core.sim.DayMetrics` + its `flatten()` entry + `MetricNames.KNOWN`, the JSON read/write in `MetricsJson`, and the source in `SimMetricsCollector`.
  Each day also records `tier.name` / `tier.fed_streak` (the village tier id and the fed-days streak). The assertion metrics are `village.tier` (0 hamlet, 1 village, 2 town) and `tier.fed_streak`. The summary table `scripts/simulate.sh` prints (`SimSummary`) has those two columns. A report written before the field reads hamlet / 0.
- **An assertion function:** `core.sim.AssertionFunctions` + a test in `AssertionTest`.
Report JSON keys are snake_case and pinned by `MetricsJsonTest.pinnedKeys`.
Villager AI is not seeded, so runs differ (a night-one zombie attack can kill villagers). Write assertions with slack; never loosen one silently.

**Death log and hire counts (M26 prep, cause from the village log once M25's claim exists).** Every villager death within the claim radius gets a row in `deaths.list` (`day_time`, `name`, `job`,
`guard`, `damage`, `attacker`, `attacker_origin` = `scripted` (a `night_spawn` mob, entity tag `villageheart_sim_scripted`) | `converted` (a villager
turned zombie villager) | `natural` (anything else, including vanilla's zombie siege), `pos`, `wall` / `attacker_wall` = `inside` | `wall` | `outside`
of the scenario's `wall_ring` or "" without one, `zombified`) and in the summary's **Deaths** table; a log line `[sim-death]` too. The summary's
**Hires** table reads `work.sim.hires`, `work.sim.rehires` and `work.sim.rehire_wait.<job>.<reason>` (100-tick samples in which a standing hire had an
empty slot and could not fill it: `night`, `no_free_villager`, `no_building`, `refused_<result>`, `error`). The **Hostiles** table reads
`work.sim.hostile_spawn.<side>` (natural hostile spawns within the claim radius; `[sim-spawn]` lines carry the day time: a burst at 18000 is vanilla's
`VillageSiege`), `work.sim.hostile_inside.<origin>` (first sighting inside the wall ring; `[sim-breach]` lines carry the gate state) and
`work.sim.hostile_samples.<origin>` (hostiles present, 100-tick samples). Rendering and JSON are L1 (`core.sim.DeathLogTest`). Once a village is claimed, the cause, job, mob flag and cut name are copied from the village death log (`core.death.DeathLog`, L1 `core.death.DeathLogTest`) and a row is kept only when that log marks the death inside the claim, so `deaths.total` matches `deaths.logged`. A name longer than 32 characters is cut. A witch is `minecraft:lightning_bolt`, not `zombified`. With no claim the collector still uses the radius and `DeathCauses` directly. Deaths outside that scope are not logged (a census drop with no row is a villager that left or died outside it).
`wall_ring` builds each wall column `WALL_CLEARANCE` (2) above the natural ground just outside it and digs the gate approach down to the site's level
(L2 `SimActionGameTests.wallRingRisesOverHigherGround`): on seed 1 the ground is a block up along 80 of 148 wall cells and in front of the gate.
`move_in` (only `defended_walled`) runs after the wall and the lamps: it drops every bed, job site and bell that is not strictly inside the ring
and inside the claim, puts a bed and a floor bell on open grass inside when the houses are short, and teleports every villager in the claim onto
a bed inside (L2 `moveInPutsVillagersInsideTheRing`). A `night_spawn` with `outside` then stands in a band 3–8 blocks (Chebyshev) outside that
rectangle, on any side including the gate, instead of on the 12..`radius` disc around the Heart (L1 `OutsideBandTest`, L2
`nightSpawnOutsideStandsOutsideTheRing`). `radius` is still parsed and is not used for placement when `outside` is set.
`village_siege` (default true) is a harness flag, not a gamerule. `defended_nosiege` sets it false: the sim replaces the level's `VillageSiege`
with a wrapper that does not tick while a living player is inside `CLAIM_RADIUS` of the bell, then of the Heart (L2
`villageSiegeSuppressedInsideClaim`). Natural monster spawning is unchanged, and the main mod has no siege rule.

## Markers, generated assets and the model-log gate (M3+)
- **Generated assets.** Everything for markers and job blocks (blockstates, models, item definitions, loot tables, recipes, recipe-unlock
  advancements, the axe-mineable tag and all 16x16 PNGs) is produced from the `core.building` enums by `src/test/java/dev/villageheart/tools/AssetGenerator.java`
  (art in `MarkerArt` / `JobBlockArt`). After changing a `BuildingType`/`JobBlockType`, the art or `Balance.BLANK_MARKER_YIELD`, run
  `./gradlew --no-daemon genAssets` and commit the output; it also writes a x8 contact sheet to `build/asset-preview/markers.png`
  (look at it). `GeneratedAssetsTest` (L1) fails on any hand edit, stale file or orphan (JSON byte-for-byte, PNG pixel-for-pixel) and on unreadable
  art (glyph distance, contrast, status only on the frame). Lang (`en_us.json`) stays hand-written; `LangCoverageTest` checks it.
- **Marker GameTests** (`MarkerGameTests`) all use environment `villageheart-gametest:markers`, never call `VillageTestSupport.reset`, create players with
  `MarkerTestSupport.player` and remove only their own (`removePlayer`), and click through `MarkerTestSupport.clickFace`, not `placeAt` (which clicks the
  air in front of the block). Tests that check drops first assert the `block_drops` gamerule is on.
- **Model-log gate.** `scripts/check-model-log.sh <log>` fails (exit 1) when the client log has a `Missing textures in model`, `Missing block model`,
  `Missing model for variant` or `Unable to bake model` warning about `villageheart`; exit 2 if the log is missing or empty. `verify.sh` runs it on
  `reports/clienttest.log` after layer 4 and self-tests it (`scripts/test-check-model-log.sh`, sample logs in `scripts/testdata/`) in both modes.


## Room detection tests (M4+)
- **Core** (`src/test/java/dev/villageheart/core/room/`): `FakeGrid` is a sparse test world (unset = air) with `hollow`/`box`/`door` builders and a
  never-stale sky cache; the standard fixture `room5x5x3()` has its marker at `FakeGrid.MARKER`, outward NORTH. `RoomScannerCostTest` (normal `test`) pins the scan cost
  deterministically by counting `cell()` / `openToSky()` calls (16x16x8 and the 4097-cell cap case). The wall-clock limits (16x16x8 under 5 ms, cap worst case under 10 ms) are in
  `RoomScannerPerfTest`, tagged `perf`: excluded from `test`/`build`, run by `./gradlew --no-parallel perfTest`, which `verify.sh` runs as its own last step so nothing competes for the CPU.
  It times batches of 30 scans with 100 ms pauses until one batch median is under the limit (budget 50 batches / 5 s) and prints `perf ...` lines (copied into the verify summary).
- **Room GameTests** (`RoomGameTests`) **must declare `@GameTest(skyAccess = true)`**. The test framework encases the 8x8x8 structure in barrier blocks, on top
  too unless the test has sky access; with a barrier ceiling a roof hole is "enclosed" and every leak test passes (or here: fails) for the wrong reason.
  Leave a free strip at least 2 deep in front of the door wall, because the barrier wall at z = -1 would make a 1-deep strip an alley. Mutation-checked:
  removing `skyAccess` from `brokenRoofBlockReported` turns it red.
- `LevelBlockView` never loads chunks and `RoomScans.scan` throws off the server thread (`getChunkNow` returns null on other threads).

## Building GameTests (M5+)
- **Rules** (`BuildingGameTests`, helpers in `BuildingTestSupport`): every test touches the claim, so each declares its own environment `villageheart-gametest:buildings_<name>`
  (JSON `{"type": "minecraft:all_of", "definitions": []}`), uses the structure `villageheart-gametest:yard` (32x28x32, `gametest/structure/yard.snbt`, one air block, **`palette` required**:
  without it the template silently fails to load and the test dies with "Failed to place test structure") and `skyAccess = true` (rooms are scanned; see the room-test notes above).
  Start with `BuildingTestSupport.begin(h)` (reset, fresh runtime, **sweep stray markers**, bell, claim after 3 ticks) and end with `VillageTestSupport.done(h)`.
- **Stray markers.** Test structures sit only a few dozen blocks apart, inside each other's claim radius, so markers left by other tests would be adopted by this test's claim and change the
  number of registered buildings (and the round-robin timing). `begin` removes every marker in the loaded chunks within 160 blocks before the test builds anything; tests that claim by hand call `sweepStrayMarkers`.
  **Rule:** a test that calls `sweepStrayMarkers` (directly or through `begin`) must declare its own environment: same-environment tests run at the same time and would sweep each other's markers. `BuildingTestSupport.assertOwnEnvironment` enforces it at run time (fails on the default environment, or when a second test sweeps in an environment another test already swept in).
- **Measured waits.** `awaitWithin(h, seq, bound, what, check)` re-runs `check` every tick and then asserts it took at most `bound` ticks. `bound(n, hops) = n*20 + hops + 4`: a change that fires no hook is
  seen within `n x 20` ticks (`n` registered buildings), one more tick per dependent hop (site to parent), plus slack. The roadmap's "within 2 s" test (Storage green / red) uses 40 with `n = 1`. State `n` in the test.
- **Chat.** `recordingPlayer` is a `ServerPlayer` subclass that collects `sendSystemMessage`; read keys and fallbacks through `TranslatableContents` (`translatable`, `lineBody`).
  Right-click with `rightClick(...)` (`player.gameMode.useItemOn`, the main hand holds the stack so the sneak/hand rule works).
- **Far markers** (outside the claim, unloaded): 100 000 blocks along +z of the Heart; load with `level.getChunk` and keep with `setChunkForced`, clean up in the last step. Never load chunks from the code under test.
- **Running one GameTest:** `JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dfabric-api.gametest.filter=villageheart-gametest:<class_snake>_<method_snake>" ./gradlew --no-daemon runGameTest`
  (exact id, e.g. `building_game_tests_shared_room_both_red`; a regex or prefix selects nothing and the run "passes" with 0 tests).
  **Zero-test guard:** `scripts/verify.sh` runs `scripts/check-gametest-log.sh` on `reports/gametest.log` and fails when the log says "All 0 required tests passed" (or has no result line). For a raw gradle run, check the log yourself for that line; self-tested by `scripts/test-check-gametest-log.sh`.
- L4 `MarkerClientTests.validationReport` (`marker_validation.png`): claims by `VillageClaims.claim` (a `/setblock` Heart never runs `setPlacedBy`), builds two rooms with commands, waits until the
  server says green and red, aims at the red plaque (asserts `mc.hitResult` is on it, so it cannot click air), presses the right mouse button and shoots the chat.
  The player must be within the block reach (about 5), so FOV is 100 to get both plaques into the frame.

## Stockpile tests (M6+)
- **Core** (`src/test/java/dev/villageheart/core/stock/`): `FakeInventory` (strings as items, per-key limits, refuse sets, call counters) feeds `StockpileTest`
  (routing, fill order, spill, limits, reservations), `StorageSetTest`, `StorageAlertTest`. `StockpileCostTest` pins the work deterministically by counting slot reads
  (a spill across 64 sites reads each slot at most twice); the wall-clock budgets are in `StockpilePerfTest` (tag `perf`, run by `perfTest`):
  snapshot of 13 824 slots under 3 ms, full-storage deposit under 1 ms, a deposit spilling across 64 sites under 3 ms.
- **Glue GameTests** (`StockpileGameTests`, environment `villageheart-gametest:stockpile_glue`, no claim, no buildings): build a stockpile from hand-placed chests with
  `StockpileTestSupport.siteOf` (it goes through `ContainerBinder`, like the real code). Cover double chests, components, comparator update, unloaded/replaced positions.
  A comparator's `FACING` points at its input, so a comparator reading the chest to its west faces WEST.
- **Facade GameTests** (`StockpileFacadeGameTests`): follow the Building GameTests rules (own environment `stockpile_<name>`, `yard`, `skyAccess`, `begin`/`done`, `awaitWithin`).
- **Rule: stockpile code never calls `level.getBlockEntity`** (it loads the chunk synchronously on the server thread); it uses `StorageContainers.at` (`getChunkNow` + `LevelChunk.getBlockEntity`).
- **Budget** (docs/plans/M6.md 3.4): one snapshot (= one `StockpileSystem` refresh) of 32 full containers under 1 ms (`snapshotCostReal` only prints the measured time; the wall-clock limits are asserted in `StockpilePerfTest` via perfTest, and the call-count regression guard is `StockpileCostTest`), a deposit/withdraw under 0.3 ms.


## Worker GameTests (M7+)
`WorkerGameTests` (helpers in `WorkerTestSupport`, building helpers from `BuildingTestSupport`). Rules learned the hard way while building M7:
- **Environment per test** `villageheart-gametest:workers_<name>` (JSON `{"type": "minecraft:all_of", "definitions": []}`): the day time and the claim are global. Tests that need rooms use the `yard` structure, `skyAccess = true`, `BuildingTestSupport.begin(h)`, and `VillageTestSupport.done(h)` last (its `reset` also releases every POI ticket the mod holds, restores `JobSiteSource.DEFAULT` and discards the villagers the test spawned). Call `WorkerTestSupport.begin(h)` first (turns time on, remembers the day time) and `end(h)` last (restores it).
- **Time:** set the day time with `level.setDayTime(...)` and let it advance; assert it advanced (a check at tick 0 sees the old time). Tests that depend on vanilla job acquisition set 2000 first.
- **POIs are added and removed one `server.execute` later** than the block change: wait for `poiPresent` before reserving or asserting on a POI. A POI ticket leaked by a crashed run stays in the POI file.
- **Never call `runAfterDelay` / `thenExecuteAfter` from inside a callback** (it modifies the map `GameTestInfo.tickInternal` iterates: duplicated callbacks, then an NPE that crashes the server). Schedule every step up front from the test body or use `startSequence()` (loops that add `thenExecuteAfter` steps from the body are fine).
- **Villagers walk, open wooden doors and wander.** Position assertions of the kind "it has not reached X before time T" need a pen with an **iron door** (villagers cannot open it; the test opens it with `openDoor`). "It stays in the room" cannot be asserted; use controls instead (the same layout with the marker removed must let vanilla take the composter).
- **A control is timed from a known place.** `reservedComposterNotTaken` keeps the villager in the Farmhouse behind an iron door for its whole reserved day (#102). Left to stroll the yard, its control timed where the stroll ended: 13 to 53 ticks from the Farmhouse door, 350 to 909 from the far corner (vanilla's job-site search cannot path that far and backs off), never from off the yard's edge (the ground outside is two blocks lower). CI's 1287 against the bound of 1200 was that tail.
- **Framework tests without a claim** make workers with `WorkerTestSupport.hireDirect`, which exempts the villager from the orphan sweep (a worker with no registry record is restored to vanilla when it loads). Everything else uses `Workers.hire` into a real valid building.
- **Night tests** light the area (`light(...)`, torches every 4 blocks): the test level is NORMAL difficulty.
- **Breeding** (`workersCanBreed`, rewritten in M23) licenses the worker pair with `GrowthTestSupport.license` and gets ONE wake-up window: nobody seeds `BREED_TARGET` by hand and nothing is retried (the abort the old three-window retry hid is fixed, see "Growth GameTests").
- Run a flaky-suspect test alone and repeatedly: `JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dfabric-api.gametest.filter=villageheart-gametest:<class_snake>_<method_snake>" ./gradlew --no-daemon runGameTest` (exact id).
- Mutation-checked: skipping the `MOB_CONVERSION` profession reset turns `workerDeathAndConversion` red.
- **A failed assertion inside `thenWaitUntil` (and so inside `BuildingTestSupport.awaitWithin`) only means "not yet"**: the wait retries until it passes or the test times out. An invariant that must hold *while* waiting ("the gate never stands with 8 damage") cannot be asserted there: record the first violation in a flag and assert the flag after the wait (`SiegeGameTests.gateBreaksOnTheSecondHit`), or use `thenExecuteFor(ticks, ...)`, which fails at once (`StuckRaiderGameTests.sealedRaiderGlowsThenFlees`, `ThreatShelterGameTests.siegeKeepsUnhiredVillagersIndoors`). Check a new "never" test against its mutant: a "never" check inside a wait passed with the bug in it (`HP_GATE` 12) until it was moved out.
- **Lure tests and leftovers (M25).** The lure, its slots (24) and its path searches (2 a tick) are global to the one claimed village. Zombies a lure test spawns 15 to 95 blocks out are persistent and outside the structure, so the structure clean-up does not remove them, and tests stand about 100 blocks apart. `SiegeLureGameTests.ring` therefore discards leftover zombies, creepers, villagers, golems and turtles within `LURE_RADIUS + 40` of the Heart when a test starts, and `finish` does it again at the end (it logs `[lure-test] cleared N stray mobs` when it found any). Keep every spawn well inside `LURE_RADIUS` (112): a zombie the lure does not hold wanders and is shoved apart by the crowd (measured: 96 out at spawn, 101 at tick 200), and one that drifts past 112 is correctly never admitted, so a check that every free slot is used again fails for good (the `lureBudgetCaps` flake: `holding 19 of 20`, fixed by a spawn band of 66 to 81 and a setup assertion of a 30-block margin).
- **Layer 4** `WorkerClientTests.workersAtJobBlocks` (`workers_at_job_blocks.png`): nine workers at their job blocks and a vanilla villager; asserts each client-side `VillagerData` profession before the shot. The profession textures are generated (`ProfessionArt`, `./gradlew genAssets`, preview in `build/asset-preview/professions.png`); the glyph sits on the lower robe because the crossed arms hide the chest. `scripts/check-model-log.sh` also fails on `Missing resource villageheart:...` (what a profession without its PNG logs).

## Lumberjack GameTests (M9)
`LumberjackGameTests` (helpers in `LumberTestSupport`, building and worker helpers from `BuildingTestSupport` and `WorkerTestSupport`). The class must be listed under `fabric-gametest` in `src/gametest/resources/fabric.mod.json` (an unlisted class runs 0 tests and a filter on it still "passes"). Rules:
- Each test has its own environment `villageheart-gametest:lumber_<name>` (a JSON file like the worker ones), structure `yard`, `skyAccess = true`, `BuildingTestSupport.begin` first (through `LumberTestSupport.scene(h, twoChops, storage)`, which also sweeps, lays grass and waits for a valid camp and Storage) and `VillageTestSupport.done` + `WorkerTestSupport.end` last.
- **The ground is flat grass at relative y = -1** and a tree grown at relative y = 0 stands on it. `LumberTestSupport.grow(h, TreeFeatures.X, baseRel, seed)` places the configured feature with a fixed seed (the same tree every run; assert on the log count it prints), `logsOf` floods its exact logs. Keep trees inside the yard.
- **The yard is not cleared by the framework** (the structure is one air block): rooms, torches and the glass box of an earlier test that used the same place stay. `sweepStrayTrees` empties the yard (except the bell/Heart corner) before anything is built.
- **Stray trees:** `sweepStrayTrees(h, 48)` removes natural logs, leaves and saplings and item entities around the test before it builds (saplings the lumberjack planted in an earlier test grow into trees). Safe only because every lumber test has its own environment.
- **Registering per-tick samplers (`h.onEachTick`) must happen from the test body**, never inside a callback (same hazard as `runAfterDelay`); gate them with a flag set later. `LumberTestSupport.Watcher` records the tick of every log removal.
- **Never put a torch where a test block stands:** `lightYard` puts torches on the grass every 4 blocks outside the two rooms; call it before building anything else.
- **Farmer "stationary" gaps** (`harvestReplantsAtomically`, `hoeSpeedAndWear`): two harvests count as without moving only when the farm's unit log shows no walk at all between them (`FarmRuntime.Unit.walked`, the job walk's `WalkTo.walkingTicks`) and the farmer moved under 0.3 blocks. A step-in of a tenth of a block to get within `FARM_REACH` is a walk; the old position-only rule counted it as standing still (#79).
- **Measured bounds**, not guesses: `fellBound(logs, dist, tier) = logs * 80/multiplier + 10 * dist + 200`. Felling itself is deterministic (the gaps between logs are exactly 40 ticks with a stone axe, asserted); walking is not. Every roadmap test logs its tick counts (`[m9] ...`). Debug a stuck worker with `-Dvillageheart.lumber.trace=true` in `JAVA_TOOL_OPTIONS`: every plan, cut, path and jam is logged.
- **Walking.** A lumberjack walks with `WalkTo` (its own long-range path, published in the PATH memory so doors open), not with a WALK_TARGET: the vanilla sink plans about 16 blocks and stops at the first dead end (a worker in a room whose tree is on the far side of a wall walks to the wall). Two workers leaving one door jam (they push each other off the doorway); `WalkTo` makes the one with the higher entity id step back and wait 30-60 ticks: up to 4 nodes back along its path, or, when that is less than 1.5 blocks from where it stands (both walkers on the first node of a path planned in front of the door) and the other one is walking too, a few blocks away from where its path was heading. Beside a neighbour that stands still (NoAI) it stays, and the stall rule decides (`wallWithABystanderNearTheMarkerIsStillUnreachable`). Stepping "back" onto its own cell put it in the middle of the doorway and kept two guards jammed for hundreds of ticks (#58, `GuardGameTests.twoGuardsJammedInTheDoorwayBothGetOut`). `DepositTrip` uses it too. The tree search also runs in the background each tick.
- **Leaves block the ground up to the trunk**, so a tree is chopped from the nearest reachable spot within `CHOP_CLOSEST` (8 blocks); a tree inside a glass box with walls 9 blocks out is unreachable (T-L2-12).
- **Replanted saplings grow into trees** and the lumberjack fells those again: assert "felled" with a sticky flag from a per-tick sampler, never "no log stands" at the end of a long test.
- Leaf drops are random (5% saplings per oak leaf): only T-L2-6 relies on them, as the roadmap asks; the others put saplings in the chest or the worker's inventory.
- **Leaf drops are a per-world sequence.** Oak leaves draw their loot from `minecraft:blocks/oak_leaves` (a `RandomSequences` entry seeded by the world): a test run alone always sees the same drops, in a full run the earlier tests (random batch order) shift them. Never rely on leaf luck; to force a lean case reset the sequence (`level.getRandomSequences().reset(id, 0L, salt, false, true)`; salt 553 gives no oak sapling in its first 150 rolls), as `stumpsReplantedWhenLeavesDropNoSapling` does.
- **A sentinel of 0 for a start tick is wrong:** the first test tick is 0 (`t0 = {-1}` and `t0[0] < 0`, or a separate flag).
- `idlerInTheDoorwayStepsAside` holds a plain villager on a door-front cell until `WalkTo` asks it to move (`WalkTo.setNudgeListenerForTest`, reset by `VillageTestSupport.reset`).
- The roadmap tests: `sixOaksTwoDays` (at least 16 logs in Storage, every felled oak replanted, a 4x3 log wall whole for 30 000 ticks), `noAxeNoLogs` (status and text "Needs axe", a day without logs, then the same village produces with an axe).
- **Layer 4:** `LumberClientTests.lumberjackFelling` (`lumberjack_felling.png`) stages the scene (oak from the real feature, three logs gone, crack overlay on the next one, sapling on a stump, drops) and checks the client-side profession and blocks; real felling is covered by Layer 2.
## Level GameTests (M15)
`LevelGameTests` (helpers `LevelTestSupport`, `SideBySide`; listed under `fabric-gametest`). Own environment per test, `villageheart-gametest:levels_<name>`, the lumber scene (`scene`/`hire`), `begin` first and `done` + `end` last. Rules:
- **Set levels by writing the attachment** (`LevelTestSupport.put(v, level, xp)`: attachment and the vanilla badge); earn them through `Workers.addXp` or real work. The level pass runs every 20 ticks (`setTier` in a test turns banked XP into levels within 21 ticks: `awaitWithin(..., 21, ...)`).
- **Feedback seam:** `LevelUpFeedback.setSinkForTest(Consumer<FeedbackEvent>)` sees every event before particles and sound (neither is observable server-side); chat is asserted on `RecordingPlayer`s (`RankTestSupport.chatty`, and `LevelTestSupport.ownerRecorder` to make a recorder the Owner). `VillageTestSupport.reset` restores the seam and clears the XP accumulator. A test can also register its own `WorkerLevels.LevelListener` (unregister it at the end).
- **A plain oak has 4-6 logs** (probed seeds 1-60; oak seed 3 has 6), a fancy oak 4-29, a dark oak 26-60. Exact pace assertions (40 ticks per log with a stone axe, 32 after level 2) need a tree felled from one spot: oak seed 3.
- **The side-by-side test** (`ironAxeOutFellsStoneSideBySide`, environment `levels_side_by_side`, maxTicks 6500) stacks three identical yards 28 blocks apart (the lumberjack searches +-16 in y, a dark oak is at most 12 high, the claim radius is 80): level 0 is the test's yard, levels 1 and 2 are glass platforms (`SideBySide`) at +28 / +56 with a 2-high glass rim, a camp, a Storage and six dark oaks each (47-60 logs, the same seeds, asserted to be translations of each other, disjoint and inside the claim). This is the one exception to "keep trees inside the yard": `SideBySide.clearUpper` clears and discards everything above the yard **before the claim is made** (a failed earlier run may have left markers there) and `clearAll` again at the end. Iron works at level 0, stone at 1, wood at 2; each chest holds two axes of its tier, the first with 29 uses left (every worker's first axe breaks after 29 logs, which also tests the break to the next axe). Per tick a sampler counts the logs of each grove going in day ticks [1000, 5000), checks every tree's claim owner, the axe wear against the logs felled every 100 ticks (exactly equal) and that no "Needs axe" spell lasts over 40 ticks. It also counts each worker's ticks of felling work in the window (`LumberRuntime.workTicksOf`: the ticks its felling clock ran at a tree), and the axes are compared by **logs per tick of felling work**, with the 1.3x bar unchanged (#99): in a wall-clock window, time one worker lost away from its trees counted against its axe (CI: iron 1.29x with 9.7 lost ticks per log against 2.1-4.3 in every other run). To prove it, the iron lumberjack waits out 1000 ticks of rain inside the window (`WorkWeather.force`, day 2000-3000); the wall-clock counts and each worker's window ticks by planner phase are still printed (`[m15] side-by-side ...`). Walking is not deterministic: the wall-clock counts vary from run to run (iron 129-139 without the rain).
- Run one test alone with the exact id (`-Dfabric-api.gametest.filter=villageheart-gametest:level_game_tests_<method_snake>`): the filter takes no prefix and no regex, and an id that matches nothing "passes" with 0 tests (the zero-test gate catches it in `verify.sh`).
- **Layer 4:** `LevelClientTests` (`worker_level_badges.png`: three lumberjacks at levels 1/2/3, the client-side `VillagerData.level()` is asserted; `heart_villagers_levels.png`: the Villagers tab with a gold full bar for a capped Hamlet worker and a green 40 % bar). `-Dvillageheart.l4.only=levels` runs just these two.

## Farmer GameTests (M10)
`FarmerGameTests` (helpers in `FarmTestSupport`; the class is listed under `fabric-gametest` in `src/gametest/resources/fabric.mod.json`). Rules:
- **Frozen crops.** Every farmer test has its own environment `villageheart-gametest:farm_<name>`, a `minecraft:game_rules` environment
  (`{"type": "minecraft:game_rules", "rules": {"minecraft:random_tick_speed": 0}}`): crops never grow and farmland never dries, so every age in a
  test comes from the setup, the farmer's replant (age 0) or its bone meal. `FarmTestSupport.scene` asserts the rule first (a mis-parsed
  environment fails loudly). Batches run one after another and the teardown resets the rule to its default.
- **Fields** are built after the buildings validate: moist farmland at relative y = -1 and the crop at y = 0 (`plantAt`, `field`, `emptyFarmland`; crops
  with `setBlock(..., 2)`, so nothing re-checks the cell). The Farmhouse of `WorkerTestSupport.farmhouse` has its door in the **north** wall, so fields
  lie south of it (z 13-30) and the farmer walks around the room (about 10 ticks per block). `sweepStrayCrops` empties the yard and removes farmland,
  crops and crop items within 40 blocks (a 24-block work area reaches into the neighbouring test boxes).
- **Stray farmland (rule for every test that hires a farmer).** A hired farmer works any farmland within 24 blocks of its composter, and farm tests leave their fields behind. `WorkerTestSupport.begin` and `BuildingTestSupport.begin` therefore call `FarmTestSupport.clearStrayFarmland(h, 40)` (farmland, crops, stems, crop items) before the test builds anything; a test that builds a field of its own and does not need it afterwards removes it again at its end (`invalidBuildingKeepsWorker`). Any new test helper that skips both `begin`s must call it itself. `FarmTestSupport.loose` counts items only inside the farmer's work area (24-block disc around the composter), so an item the farmer cannot collect cannot hang a wait unseen.
- **A trip during a COLLECT** (`collectSurvivesTripThatStartsFirst`, `collectSurvivesTripThatPlannerYieldsTo`): the inventory is filled on a tick chosen by the trip's `(gameTime + id) % 20` check: on a check tick the trip behaviour starts first; on any other tick the test forces a plan (`FarmRuntime.forcePlanForTest`) so the planner yields first. Both go red when the collect clock is not restarted after a trip.
- **Unit log.** `FarmRuntime.unitLog()` records every finished unit (tick, worker, HARVEST / PLANT / BONEMEAL / COMPOST / TAKE_BONE_MEAL / FETCH / COLLECT, absolute cell,
  position of the worker). `FarmTestSupport.Watcher` samples only the cells of its own field at the end of every tick: a watched cell is never air ("harvest and
  replant are one tick"), every logged HARVEST reads age 0 at the next sample. Problems are collected and asserted at the end (never thrown inside a tick callback).
  Level events (bone meal particles) reach only clients, so bone meal is asserted through the log and the age change.
- **Pace** is exact while the worker stands still: `stationaryGaps` takes the HARVEST entries of a patch and keeps the pairs whose positions differ by less than
  0.3 blocks: 20 ticks without a hoe, 16 with any hoe (asserted +-1). Everything that involves walking uses `farmBound(units, unitTicks, dist) = units * (unitTicks + 20) + 10 * dist + 200`.
- **Keep rules**: `FarmJob.testKeepAll` (reset by `VillageTestSupport.reset`) lets a test fill the inventory with items the farmer "keeps" (a full inventory without a trip).
  `SimpleContainer.addItem` puts a whole oversized stack into one empty slot: add stacks of at most 64 (a 200-seed stack lost 136 seeds in the first draft of `depositKeepsSeedsAndFood`).
  World positions map back with `VillageTestSupport.rel` (see "GameTest position helpers"); `h.relativePos` mirrors the offset.
- **Stale PATH memory.** `WalkTo` publishes its path in the PATH memory so doors open, and the vanilla `MoveToTargetSink` only starts while PATH is **absent**. A walk cut short
  (the work day ended on the way, a trip ended) left PATH behind and the worker never walked to its bed (`workerFollowsDaySchedule` failed with a farmer that idled at its
  composter). `WalkTo.release(villager)` erases it; the job `stop`, idling at the job block and `DepositTrip.stop` call it.
- Roadmap tests: `nineByNineWheatOneDay` (9x9 wheat, at least 60 wheat in Storage within a day, every cell farmland with wheat, nothing outside the field changed) and
  `immatureAndOutsideUntouched` (immature crops and cells outside the 24-block circle, the diagonal (17, 17) at 24.04 and dy +9 are never touched for 24 000 ticks; a control cell that ripens at tick 8000 is harvested).
  Every test logs its tick counts (`[m10] ...`). Debug a stuck farmer with `-Dvillageheart.farm.trace=true`.
- **Layer 4:** `FarmerClientTests.farmerField` (`farmer_field.png`): its farmer between replanted sprouts and ripe wheat. The camera stands on the Farmhouse side of the field (the farmer harvests the rows nearest its door first, so the sprouts lie in front of the ripe rows; from the far side they hide behind the tall wheat).

## Miner GameTests (M16)
`MinerGameTests` (helpers in `MineTestSupport`; the class is listed under `fabric-gametest` in `src/gametest/resources/fabric.mod.json`). Rules:
- Each test has its own environment `villageheart-gametest:mine_<name>` (a JSON file like the worker ones), structure `yard`, `skyAccess = true`, `MineTestSupport.scene(h, dy, secondStonecutter, shafts...)` first (it begins like `BuildingTestSupport.begin(h, dy)`, builds the ground, a Mine at `ORIGIN_A`, a Storage at `ORIGIN_B` and the shaft(s), places the three markers and waits until all are valid **and the shafts' depth is known**), `WorkerTestSupport.begin` before it and `VillageTestSupport.done` + `WorkerTestSupport.end` last.
- **Two scenes, and why.** The GameTest world is a flat world: the structure block is at y -59 and the test's relative y 0 is absolute -58, so a shaft built in the yard is in the **Y < 0 band** (cobbled deepslate, not cobblestone). *Low scene* (`dy = 0`): a 13-high stone tower with the 12-deep shaft (the Building tests' shaft) and a staircase of stone stairs rising towards it in line with the marker (M5's tower has no way up; a path search that must go around a tower first runs out of nodes and leaves the miner at its foot). Deepest Y = -57, DEEP band: T-L2-0, 3, 7 and the unreachable-shaft test. *High scene* (`dy = MineTestSupport.high(h)` = `64 - absolute y of the test origin`, computed, never hard-coded): the whole village stands on a 13-thick stone platform in the air (top block at absolute Y 63, shaft floor at 52, HIGH band) inside the structure's own x/z footprint; every other miner test, including the roadmap's "at least 40 cobblestone". `BuildingTestSupport.begin(h, dy)` and `claim(h, dy)` place the bell and the Heart `dy` higher. `ground` clears what a failed earlier run left above the platform (not the bell and the Heart); a high test calls `clearHigh` at its end. Leftovers of a failed run are 110 blocks above every other test, outside their claim, and their markers are swept by the next test.
- `MineTestSupport.Tracker` (register `h.onEachTick(() -> t.sample(h))` from the test body) records every descent (tick, trip `since`, surface cell, day time) and ascent (tick, what the miner carried at that very tick, position, `AwayTrips.lastSurface`, the flags, day time, saved progress).
- **Measured bounds.** Underground time is `lastSurface.gameTime - trip.since` and is 1981 to 2000 ticks for a stone pickaxe (the first 20-tick step comes 1 to 20 ticks after the descent; the step phase follows the entity id, so across a reload allow +- 45); iron 1333 and stone 2000 +- 25. The walk down takes 183 to 250 ticks, a whole cycle (down, 2000 underground, deposit) about 2340. Roadmap test: 4 hauls and 64 cobblestone by day time 12000. Every roadmap test logs `[m16] ...` lines. Debug a stuck miner with `-Dvillageheart.miner.trace=true` (and `-Dvillageheart.lumber.trace=true` for the walk).
- **Exact haul check.** The haul of a miner is a function of (world seed, UUID, its saved haul counter): the tests compute `MineTestSupport.predicted(level, uuid, band, tier, n)` and compare it with what the miner carried when it came up and with Storage's totals, so a wrong band, a lost haul or a re-roll fails.
- The roadmap tests: `minerHaulsFortyCobblestone` (high scene, stone pickaxe, one day: at least 40 cobblestone and exactly the predicted hauls in Storage, 10 durability per haul) and `minerStopsWhenShaftInvalid` (two rails removed: the miner comes up with reason SITE_INVALID at its surface spot, progress reset, the Mine and the worker go invalid with M5's reasons, nothing is mined for 3000 ticks, with the rails back it goes down again).
- **Hiding is a villager with NoAI** (see DESIGN 5.3). `awayTripsRestoreFlags` pins flag restore, name tag, orphan repair on load and the witch conversion; `awayMinerSurvivesReload` saves, discards and loads a copy (`LumberTestSupport.reloadEntity`); `fireWhileAway` also fires by id while the entity is unloaded (`reloadEntity(level, v, whileUnloaded)`); `releaseWhileAway` breaks the Heart. **`Invisible` is not saved with a villager**: the reload test would be red without the re-apply at ENTITY_LOAD.
- **Hidden miner edge cases (#24)**, low scene, the miner hidden directly with `AwayTrips.hide` as going down does: `stuckHiddenMinerShowsUnreachable` (its surface spot and every cell round the marker filled: the row reads "Can't reach the Mineshaft"), `deadMinerDropsItsWaitingHaul` (a pending haul set as `MinerHauls` leaves it, then `kill`; it waits 3 ticks after the hire, because a villager killed in the tick it loaded is swept back to vanilla at the end of that tick, which drops the haul by another path), `lightningLeavesAHiddenMinerAlone` (`thunderHit` with a bolt; needs a difficulty other than peaceful), `invisibilityEndingUndergroundComesUpVisible` (a 40-tick potion: invisible while down after it ends, visible when it comes up) and `releaseWhileHiddenMinerUnloaded` (the Heart broken between the discard and the load of `reloadEntity`).
- **Layer 4:** `MinerClientTests.villagersTabAwayMining` (`villagers_tab_away_mining.png`): a real claim, a real Mine with a stone pickaxe in its chest and a real 12-deep Mineshaft, a real hire, the miner sent down by a test call to `AwayTrips.hide`; the row reads "Away (mining)" with the miner's name (asserted in the client's snapshot before the shot).

## Rancher GameTests (#61)
`RancherGameTests` (helpers in `RancherTestSupport`; listed under `fabric-gametest` in `src/gametest/resources/fabric.mod.json`). The Hunter's
tests (M17) went with the Hunter. Rules:
- Each test has its own environment `villageheart-gametest:ranch_<name>` (an empty `all_of` JSON: no time of day, no game rules; the test
  owns the clock), structure `yard`, `skyAccess = true`, `WorkerTestSupport.begin` then `RancherTestSupport.scene(h, animalType, n)` first,
  and `RancherTestSupport.clearPen` + `VillageTestSupport.done` + `WorkerTestSupport.end` last (the animals and loose items would outlive the
  test in the reused world).
- **The scene**: a stone floor (y -1) under the yard, a Barn room 5 x 4 at `ORIGIN_A` (a Feed Trough and the rancher's chest), a Storage
  room at `ORIGIN_B`, and south of them a 6 x 6 pen (36 floor blocks, limit 9) closed by an oak fence with a closed gate in its north side;
  every fence is joined to its neighbours (`Block.updateFromNeighbourShapes`) so a chicken cannot slip between two posts. The Pen marker
  hangs on the north fence facing north. The scene ends when Barn, Storage and Pen are valid and the pen is linked to the Barn.
- `RancherTestSupport.morning(h)` jumps to `WORK_START + 10` of the next day: the routine of a new morning (wages are off in tests).
- The tests: `oldHunterBecomesJobless` (an away Hunter saved before #61 loads visible, jobless and hireable), `penMarkerReasons` (the four
  reasons and the green plaque), `breedsAllPairsInTheMorning`, `cullsAdultsAfterBreedingLeavesBabies` (the peak of 12 proves every pair bred
  before any cull; 5 adults and 4 calves stay; the sword wore 15), `noWeaponNoCull`, `shearsSheepWithShears` (a failure says where every wool item is: Storage, pocket,
  pen floor, fence, outside, seen by the rancher or not), `picksUpWoolOnTheFence` (#87: wool at measured spots on and against the fence,
  where about half the wool of a sheep sheared by the fence lands; the lookup box once covered only the floor), `picksUpEggs`, `adultHitByTheOpenGateStaysInThePen` (#97: the cull's own hit, from a villager in the pen, on a cow one block in from the
  open gate; the knockback flew it out before the pen's gate stopped animals while open). The rules
  themselves are pinned at layer 1 (`RancherPlannerTest`, `PenRulesTest`, `OpenSiteScannerTest`, `LegacySaveTest`).
- **Layer 4:** `RancherClientTests.barnAndPens` (`rancher_barn_pens.png`, `-Dvillageheart.l4.only=rancher`): a Barn with a wide open front
  (an open site), a Feed Trough, a cow pen with a green Pen marker, and the hired rancher at its morning feeding.

## Heart screen tests (M8+)
- **L1**: `core/heart/*Test` (permissions matrix, action gate order, rate limiter, snapshot builder: rank filter, order, caps, alerts) and `heart/net/HeartCodecsTest` (round trips, the worst-case snapshot size with 3-byte characters, printed and asserted under 512 KiB, bounded strings and lists). `ByteBufCodecs` initialises in plain JUnit. `LangCoverageTest` pins every Heart text (`HeartTexts.EN`, rejections, alerts) against `en_us.json`.
- **L2** `HeartScreenGameTests` (menu, opening, refresh, snapshot numbers) and `HeartActionGameTests` (ranks, gate, bad packets, rate limit). Helpers in `HeartTestSupport`: `seed(h)` (claim, Storage with 64 logs and 20 bread, Farmhouse), `open(h, player)` (the real `useWithoutItem` path), `recorder()` (replaces `HeartNetwork`'s sender, restored by `done`), `send(player, codec, payload)` (encodes and decodes with the real codec, then `player.connection.handleCustomPayload`: Fabric dispatches it to our receiver synchronously on the server thread). Test players have random UUIDs, so rate-limit buckets are never shared; `HeartActions.reset()` clears them. `HeartActions.warnCount` is global: count the WARNs a test adds (before and after), never the total (#86). `inventoryChangeShowsWhileOpen` (#55) reads the real packets of a recording `Connection` after a `/give` to a survival player with the screen open. An unloaded worker is simulated by discarding the entity while its record stays.
- **L4** `HeartScreenClientTests.heartTabs`: precondition 427 x 240 GUI (fails loudly otherwise), a seeded village, right-click on the Heart, the four tabs by real clicks (`tabButtonCentre`), `heart_overview/villagers/stockpile/buildings.png`, Fire through the UI (`clickScreenButton`), a 20-villager list that scrolls and a long item name that is cut with an ellipsis. `HeartScreen.recordLayout = true` makes the screen record every drawn rectangle: the test asserts `layoutProblems()` is empty (nothing outside its area, no overlap inside a row, scrollbar inside the window) and `clippedThisFrame() == 0`. NoAI villagers keep their activity (WORKING at noon).
- Gotchas: `Screen.isPauseScreen()` is true by default (a singleplayer server would pause and never send a refresh); custom names in `summon` NBT are `CustomName:"Ada"` (a text component), not a quoted JSON string.


## Rank and multiplayer tests (M24+)
- **L1**: `PermissionsTest` (a literal table, not computed from `Permission.minimum()`, plus a row for every permission and the monotonic check; `Rank.values()` is pinned),
  `VillageStateMembersTest`, `RankRulesTest`, `ContainerGuardTest` (`FakeGrid` scans), `VillageCodecsMembersTest` (`known_players`, repair, the 63/64 caps), `ActionGateTest` (crafted rank values),
  `HeartSnapshotBuilderTest`/`HeartCodecsTest` (member rows only for the Owner, caps, worst case 481 KiB).
- **L2** `RankGameTests` (helpers `RankTestSupport`): own environment per test (`villageheart-gametest:ranks_<name>`), `seed`/`begin` first, `done` last. Visitors are `OverlayPlayer`s (they record the action bar), chat is
  recorded by `chatty(...)`. Open through `rightClickAbs` (real `useItemOn`, so Fabric's `UseBlockCallback` runs), break through `player.gameMode.destroyBlock` (never `level.destroyBlock`, which skips the event).
  **Raw `AssertionError`s thrown inside a `GameTestSequence` tick crash the whole GameTest server**; use `h.assertTrue` there. `joinAs(h, uuid, name)` joins a fresh player with a chosen UUID through `placeNewPlayer`:
  Fabric's JOIN event does fire for `EmbeddedChannel` players, so `Members.onJoin` is tested through the real path. Ops commands run through `Console` (a `CommandSource` that collects the replies);
  `lastKey()` looks inside the red wrapper component commands put around failures.
- **L4** `RanksClientTests.ranksTab` (`heart_ranks.png`, `heart_ranks_confirm.png`): offline members written into the saved data, the tab opened by a real click, a rank set through the buttons, the two-click transfer, and the
  Ranks tab locking again for the old Owner.
- **L4 2-player session** `MultiplayerClientTests.ownerAndResident` (`mp_ranks.png`): Fabric's `createServer()` starts an in-process **dedicated** server (random port, offline mode, EULA accepted in `build.gradle`) and `connect()` joins the one real
  client. The second player is a `FakePlayer` (the Owner "Olga"), a server-side `ServerPlayer` whose connection **drops every packet**: with a queueing `EmbeddedChannel` Fabric's `NetworkSynchronizer` would count them as
  in flight forever and the client would die after 10 s. So this is 1 real networked client + 1 server-side player, not two real clients. The session: Visitor refused on a chest, a jukebox (disc stays in hand) and the break of one half of a
  double chest (both halves' client state equals the server's); Resident opens the chest and moves a stack; the Heart screen as Resident, Steward and Owner (the Ranks tab unlocks, Olga online); Olga demoted through the UI.
  `syncCheck` after every step: still connected, Olga still listed, the client's inventory equals the server's (item, count, components), and with the Heart open the client's snapshot equals `HeartMenu.lastSent()` **and** shows the step's change.
  The test logs `MP_SESSION begin/end`; `scripts/check-mp-log.sh` (self-test `scripts/test-check-mp-log.sh`, sample logs in `scripts/testdata/mp-log-*.log`) fails when a `Server thread` or `villageheart` ERROR, or "Disconnected", "Connection lost", "Timed out" or "Failed to decode", appears between the markers.
  Authlib/Yggdrasil errors (no network in the sandbox) come from their own threads and are not matched. It took ~25 s and passed 5 of 5 runs. Whether "1 client + 1 server-side player" satisfies the v1.0 gate item is the release decision; M24 did not tick it.
- **No false "cannot reach":** `assertNoGiveUps(h)` (every verdict is in `LumberRuntime.giveUps()`); only `radiusAndUnreachable` may have one.

## Builder GameTests (M20)
`BuildGameTests` (helpers in `BuildTestSupport`; listed under `fabric-gametest` in `src/gametest/resources/fabric.mod.json`). Rules learned while building M20:
- **Environment per test** `villageheart-gametest:build_<name>`: JSON with `game_rules` (`minecraft:spawn_mobs` false, `minecraft:advance_weather` false, `minecraft:random_tick_speed` 3, 0 for `clearing`, 100 for `instant_farm`) and `weather` clear. Structure `yard`, `skyAccess = true`. `BuildTestSupport.layout(h, With.X)` cleans and grasses the yard (it is not cleared by the framework), claims, sets the tier to VILLAGE and builds a valid Storage (`STANDARD`: plus a Builder's Hut with a table and torch posts around the site area; `STORAGE_NO_HUT`; `GRID`: a small Storage in the east strip and four sites in a 2 x 2 grid). It resets the builder action listener. End with `VillageTestSupport.done(h)` (it resets the build runtime) and, for builder tests, `WorkerTestSupport.begin/end`.
- **`GameTestHelper.relativePos` is not the inverse of `absolutePos`** (see "GameTest position helpers"): use `VillageTestSupport.rel` or `BuildTestSupport.rel(h, Pos)`. Our tests are never rotated.
- **The instant builder:** `/villageheart build start <blueprint> <x y z> <rotation>` and `BuildJobs.advance(server, id, n)` run the same placement code as a builder villager (`BuildExecutor`), without walking; `n` counts cursor steps (free steps included): a Small House is 589 steps (246 clear, 172 place, 171 check). The instant tests (T-L2-2a/b/c, 3, 12) put every touched cell through the real site rules (`SiteValidation`).
- **The item flow** needs a SURVIVAL player (`BuildTestSupport.playerWithRank`): vanilla restores the stack count of a used stack in creative, so "the blueprint is used up" cannot be seen. Click with `BuildingTestSupport.rightClick(h, player, groundRel, Direction.UP, stack)`; the player stands at `PLAYER_SPOT` looking north, so the first click picks CLOCKWISE_180 (the door turns towards the player).
- **Builder timing** (measured, level 1, the standard site): a Small House takes about 5 200 ticks from the confirm (172 placements at 20 ticks, a fetch of about a stack at a time, the walks round the site); a Farm Plot about 5 900 (81 clears, 121 placements). The roadmap tests assert "before 2 days" (48 000) and log the real numbers (`[m20] ... after N ticks`).
- **Walking:** `WalkTo` accepts a path node within 1 block as "reached", so a villager may stop 1.2 blocks from its target: the builder's walk arrives within 1.4, aims one column further out than the stand point and acts within `BUILD_REACH` + 1.4. Debug a stuck builder with `-Dvillageheart.build.trace=true` (every plan, wait, claim and release) together with `-Dvillageheart.lumber.trace=true` (every path).
- **Per-block checks:** the builder opens doors, so "the site did not change" hashes the site box only (`BuildTestSupport.boxHash`), not the yard. A farmland cell must be placed moist: dry farmland turns to dirt on its first random tick and the water is the last thing placed.
- **Texts with positions** (`build.villageheart.*`) keep args of up to 32 characters on the wire (`HeartCodecs.BUILD_TEXT_LINE`); a test world's coordinates are 7 digits, so a 16-character cut shows at once ("Something is in the way at (7958345, -57, 1").
- The roadmap tests: `smallHouseWithinTwoDays` (a valid House, materials deducted exactly with every other id unchanged, every action from outside the box), `pausesAndResumes` ("Needs 12 more planks", nothing changes for 600 ticks, adding planks resumes), `buildSurvivesRestartAndFiring`; the edge cases `playerBlockAppearsMidBuild`, `checkPassRepairs`, `farmPlotBuilt`, `entityInTheWay`, `twoBuildersTwoBuilds`, `keptMaterialsNoTripLoop`, `buildersTablePermissions`.
- **Layer 4** `BuildClientTests.builderFlow` (`builders_table.png`, `blueprint_footprint.png`, `blueprint_footprint_red.png`, `build_mid.png`, `heart_buildings_build.png`, `build_finished.png`): the table opened by a real right-click, a blueprint taken through the screen, the footprint green and red (client-side `blueprint_site` asserted), two clicks confirm, the House staged at 50 percent by the instant builder with a frozen builder villager whose claim is pinned (`BuildSystem.pinClaimForTest`), the Buildings tab row asserted on the client snapshot ("Building: 50%", "Needs 12 more planks"), then the finished green House.

## Defence GameTests (M21)
`DefenceGameTests` (helpers in `DefenceTestSupport`, reusing `BuildTestSupport`; environments `villageheart-gametest:defence_<name>`, rules as for the builder tests).
- **Lines by command:** `DefenceTestSupport.startLine(h, id, fromRel, toRel)` runs `/villageheart build line`; `DefenceTestSupport.assertBuilt` checks every touched cell of a blueprint against the world; `advanceAll` finishes every pending build with the instant builder. Eight pending builds is the limit (rule 5): a test that starts more advances in between.
- **The line item** is tested with a SURVIVAL steward and `BuildingTestSupport.rightClick`: start, end, and a click on the shown line to confirm. A click on the shown box of a pending site confirms with a fresh check (M20): after a refusal is fixed (`setTier`) the next click builds, it does not just show.
- **Lamp spawn test (`lampPostStopsSpawnsOverOneNight`)** calls the predicate the natural spawner calls (`SpawnPlacements.isSpawnPositionOk` and `checkSpawnRules`, `EntitySpawnReason.NATURAL`, a seeded `RandomSource`) for zombie, skeleton, creeper and spider on every feet cell of the yard floor: the diamond of radius 12 around the post must give 0 passes over a night, the ring at 13 and a far control must give many (so the test could see a spawn), and the same cells before the lamp is built must give many. Block light is asserted to be exactly `15 - steps from the lantern` on every cell. The night is time-warped: the day time is set to every 100 ticks of the clock from 12 500 to 23 500, one sample per tick (the sky darkness is read one tick after `setDayTime`; 11 on the dark plateau). The Heart (light 10) and the small Storage sit in the NW and NE corners; their cells and a margin are left out of the sets. The test is deterministic and takes about 120 ticks. It proves the vanilla rule, not a live spawn (natural spawning needs a player 24 to 128 blocks away and is random).
- **Layer 4** `DefenceClientTests.walledSection` (`wall_line_preview.png`, `walled_section.png`, `walled_section_gate_closed.png`, `walled_section_gate_open.png`, `watchtower.png`): the line preview from two real clicks (client-side `blueprint_site` length 16, green dust), the section built by command at dusk and seen from a stand high over the wall (lanterns lit), the gate opened with a real right-click, the tower seen from inside the wall. Since M25 the section records 6 sites (wall, gate, wall, two lamp posts, watchtower); the pictures are unchanged. `-Dvillageheart.l4.only=defence` runs just this. `BuildClientTests.builderFlow` also selects the Gate and Watchtower rows of the table (`builders_table_gate.png`, `builders_table_watchtower.png`).
- **Siege GameTests** (M25 track B) live in `SiegeGameTests`, one environment `villageheart-gametest:siege_<name>`, walls built with `BuildJobs` and never filled. `wallIsRecorded` checks a wall of 10 and a gate of 5: lengths 10 and 5, 42 defence cells (39 cobblestone, 3 gates), no patrol point. Raider breach (`ravagerBreaksWallInTwoHits`, `vindicatorChopsGate`) uses a wide ring so the south face is the closest to the bell, and holds the raider on the attack block until the opening is air. `TrackedRaids.track` stops raids within 96 blocks and clears other occupied village points within 64, because the suite keeps earlier tests in the world and vanilla would centre the raid on a neighbour.
- **Shelter, warning and stuck-raider tests** (M25, owner decisions of 2026-11-11) live in `ThreatShelterGameTests`, `ThreatWarningGameTests` and `StuckRaiderGameTests`, one environment each (`threat_shelter_*`, `threat_warn_*`, `stuck_raider_*`). The chat and title sink is `ThreatMessages.setSinkForTest`; it must be installed **after** `BuildingTestSupport.begin`, whose reset puts the real one back, and the owner must be teleported next to the Heart (`nearHeart`) because the claiming player spawns wherever the world puts them and lines only go to players within `THREAT_PLAYER_RANGE`. `raidSendsEveryVillagerIndoors` puts a harvesting farmer and two unhired villagers 12 to 25 blocks from a House, checks the bell rang once at the raid start, the owner got the title, everyone is inside within 900 ticks and still there 200 later, then stops the raid and expects the farmer back at work and no brain held. `raidGuardsStayOutAndUnhiredHide` needs the guards on duty and awake and never in `SHELTER`. `siegeRingsBellAndSendsVillagersIndoors` uses `ZombieSiege.startNow` after `ZombieSiegeGameTests.pad` and 100 idle ticks (a group that finds no entity-ticking cell is tried again for 20 ticks, then skipped) and turns the one zombie's AI off. `unhiredVillagerWithNoHouseGoesToItsOwnBed` has no House or room at all. The warning tests set a pending raid (`PendingRaid(day, 11000)`) or `pendingSiegeDay` and move the day time: lines at 5000, 7000 and 9000 for the raid and 13000 and 15500 for the siege, none before, none twice, none for a player 400 blocks away. The stuck tests shorten the waits with `StuckRaiderSystem.setLimitsForTest` (L1 `StuckRaidersTest` pins 12000 and 1200), seal a pillager in a cobblestone box, and read `StuckRaiderSystem.glowed` and `.fled` (not `hasEffect(GLOWING)`: the bell makes raiders within 48 blocks glow for 60 ticks, which is vanilla). The walking raider uses its own navigation, aimed ten blocks at a time (a path longer than the follow range is not found) and the owner is parked far from the route. A raid needs an occupied village POI: tests with no hire take the bell's POI (`PoiManager.take`). Mutations that fail these tests: unhired shelter off, no bell, no siege title, no warnings, progress ignored, helper ignored, no removal, the own-bed fallback removed, `ReactToBell` back in the worker brain (`shelterInterruptsJobsCleanly`).
- **Threat start and warning packets** (owner, 2026-11-12): `ThreatStartMessageGameTests` uses the REAL sink and a player whose `Connection` records packets (`Capture`, as in `SiegeGameTests`): a raid start is one `ClientboundSetTitleTextPacket` (+ animation) and one bold red `ClientboundSystemChatPacket`, a siege start only the red chat packet (no title or animation packet), lead-up lines are gold and not bold. `ThreatShelterGameTests` and `ThreatWarningGameTests` prove the real raid/siege starts and the scheduler reach it (their recording sink now sees the tone; `heard` counts only gold lines).
- **L4** `ThreatTitleClientTests` (`-Dvillageheart.l4.only=title`) takes `raid_title` (a real `RaidStart` on the claim: title AND red chat line), `raid_title_gui1` (the same at GUI scale 1, the smallest) and `siege_start` (the same `ThreatMessages.started` call the siege start makes; a siege needs ground 44 blocks out; only the red chat line, asserts the client shows no title). It also asserts the raid title fits the screen at GUI scale 1, automatic and the largest.
- **Repair GameTests** (M25 track B, step 15) live in `SiegeRepairGameTests`: `builderRepairsWithStorageCobblestone`, `breachStaysOpenWithoutMaterial`, `noRepairDuringThreat` (environments `siege_repair_order`, `siege_repair_short`, `siege_repair_raid`) and `rationDoesNotRefillBesideAnEnemy` (`guards_ration_pin`). The gate is built with `DefenceTestSupport.startLine` and cracked by `SiegeDamage.hit`, then the stock is set to exactly 10 cobblestone and 1 oak fence gate. The repaired gate must equal the rotated blueprint state, Storage must be 6 cobblestone and 0 gates, work ticks at least 120, and the saved damage must be empty (a scan does not clear a crack). The short test puts back only the fence gate, so the gate closes and a stone hole stays air. The raid test holds vanilla waves (`raidCooldownTicks`) and requires the builder's brain to be `villageheart:shelter` with the stock untouched; after `TrackedRaids.stop` the fence gate must leave Storage. `rationDoesNotRefillBesideAnEnemy` holds the guard with `setNoAi` so a patrol cannot leave the 10-block bubble, and moves the zombie to `(30, y, 30)` inside the yard; since #113 the guard then gets its AI back, because the refill is a walk to the Storage chest. `watchtowerBreachKeepsSite` then hires a builder and requires both ladder keys back, with the saved breach cleared.
- **Lure GameTests** live in `SiegeLureGameTests`, one environment `villageheart-gametest:siege_<name>`. The ring is 15 by 15 outside, the gate on the north, so a zombie walking up from the south meets solid cobble. `zombieBehindClosedWallBreaks` allows 1200 ticks to stand beside the wall (the plan's 600 is a straight walk; the π/2 waypoint arrived in 794) and 2000 ticks for the first hit (a full suite measured 1802 before #69; with `Lure.handOff` alone about 400). A skeleton and a spider grow no mod goal. Daytime does not lure unless a siege is recorded. A lamp post is not a wall. At most 24 of 30 zombies are lured, and at most 2 paths run in one tick. A trench (one wide, two dug into the ground, so its floor is y -3: y 0 is the air a mob stands in, and a one-deep ditch lets a zombie stand with the wall's bottom cell at head height and break it, #16) stops the zombie, and a creeper there does not light; the test checks every tick for a crack or a breach, because a cell that broke reads as no crack. `zombieAtRingCornerWalksOnAndBreaks` (`siege_zombie_corner`, #69) starts the zombie at the ring's outside corner, beside the corner cell, with its blocked path ending on the east face: it must hit within 600 ticks. `zombieDroppedIntoTrenchStopsHitting` (`siege_trench_drop`, #16) lets a zombie break the wall from a one-deep step in the trench, removes the step, and requires no further hit for 400 ticks from the trench floor; before `BreachGoal` measured the opening from the ground under the mob and re-checked it while it hit, it broke the cell from there. `SiegeGameTests` pins raiders at the wall with zero motion (`holdAtWall`), which leaves `onGround` false, so a rule on `onGround` stops their hits; the ground under the mob does not. Before `Lure.handOff` required the end of the path, the lure stopped it at the corner, where the breach goal does not start, and it stood there until a random stroll moved it (1161 to 2762 ticks). A three-column gap is walked through with no damage. One short wall does not lure. `creeperBreachesWall` is the night breach and a day batch that never lights. `nobodyHuntsTheBreacher` keeps a guard and a player-built iron golem off the creeper. `breachSparesHousesBehindWall` leaves the plank house and hurts the villager. `vanillaCreeperStillVanilla` is the player-targeted crater, then a planned repair. `siegeDamageGameruleCreeper` is the creeper half of T-L2-36.
- **Text args:** `TextLine` keeps at most 2 args (`HeartLimits.MAX_TEXT_ARGS`); a lang text with three `%s` shows as the raw format string on the client (the L4 picture caught it).


## Guard tests (M18+)
- `GuardGameTests` (helpers `GuardTestSupport`: `scene(h, guards)` = claim + tier Village + a valid Barracks with that many grindstones and beds;
  `hireGuard(h, spawn, pin)`; recorders for damage and villager deaths; `zombie(h, rel)` = an adult that does not burn) and `GateGameTests`. Each test
  has its own environment `villageheart-gametest:guards_<name>` / `gates_<name>` (natural spawning off, so no mob joins a test that did not spawn it)
  and the `yard` structure. Filter ids: `villageheart-gametest:guard_game_tests_<method_snake>`, `villageheart-gametest:gate_game_tests_<method_snake>`.
- **Qualified or trainee**: `hireGuard` hires through the real path and then clears the training day (so the shift tests are about shifts); `hireTrainee`
  keeps it (the night-hire rule is switched off for the call by `Workers.nightGuardHireForTests`).
- **Level 3 guards in fights**: a test fight uses `level3` (40 health, +2 damage) so it is survivable; zombies are helmeted (no sun burn). A level 1 guard
  has 20 health, a wooden sword and no armour (`guardBeatsOneZombie` is the duel: the guard must WIN, the zombie dead within 400 ticks, with no health bound. Owner decision 2026-11-11: a wooden sword takes 5 hits at vanilla damage 4.0 and the zombie lands 5 or 6 hits of 3.0 meanwhile, so the health left varies from 2 to 20. "At least 50 % with a better sword" stays a BACKLOG idea, not a test).
- **Rules added by the M18 round-1 and -3 reviews** (each has a GameTest and, where it is pure, an L1 test): `alarmWakesSleepingGuardsAndTheyReturn`,
  `guardSwitchesToTheMobThatHurtsIt`, `barracksBedEvictsHiredWorker`, `brokenGrindstoneKeepsTheGuardOnDuty`, `guardBrainHasNoPanic` (the control villager is
  penned so it cannot stroll out of the zombie's range), `newGuardTrainsOneDayThenWorksTheNight`, `traineeSparsAtTheYardAndGainsXp`,
  `guardEatsItsRationToHeal`, `noFoodNoHealingNotEvenInBed`, `offDutyGuardRefillsFromStorageAndHeals`, `guardDeathWakesTheOffDutyGuards`,
  `noGuardIsHiredAtNight`, `seniorGuardsTakeTheNights`, `hurtGuardFallsBackEatsAndRejoins`, `alarmResetsAndKeepsItsDimension`,
  `fireAndRehireIsNoFreeHeal`, `alarmIgnoresAZombieOutsideAClosedRing` / `alarmRisesForAZombieThatCanGetIn` / `alarmHeldByOneHostileAtMostTwoMinutes` (#19: a two-high cobblestone ring south of the rooms, the guard held with `setNoAi` inside it, the zombie's target set by the test because the wall hides the guard from it; the zombie is discarded at the end, or it keeps the next test's alarm up), `rationOffDutyGuardWalksToTheStorageChest` / `rationOnDutyGuardWithOnePointStays` / `rationOnDutyGuardWithNothingLeftGoes` (#113: where the guard stood when its ration went up), `twoGuardsJammedInTheDoorwayBothGetOut` (#58: two guards pressed against the wall either side of the Barracks door, the alarm spot moving with the zombie; both out within 240 ticks. Before the fix 10 of 30 runs took 243 to 722). L1: `ShiftBalancerTest`, `GuardRationTest` (ration, heal, training, night hire), `GuardScheduleTest`, `GuardPerksTest`.
- **Archers (#52)**: `ArcherGameTests` (environments `guards_archer_<name>`): the archer is a hired guard made Bow with `VillageState.withGuardRole` and given a bow with `arm`; victims and blockers are villagers with `setNoAi`. `GuardCombat.shots` / `heldFire` count arrows and held shots per archer. `archerMansAWatchtower` builds the tower with the instant builder on the `GRID` layout (its Storage holds the materials) and records every patrol target the archer takes. The arrow test fires real `Arrow`s owned by the archer at a villager and a zombie. L4 `GuardClientTests.guardRoleButton` (`guard_role_button`, `-Dvillageheart.l4.only=guard_role_button`).
- **Gate tests are mutation-checked**: `mobsStillCannotPassTheGate` asks for the cell `(16,0,15)` at accuracy 0, which an unhired villager reaches when
  `GatePaths.isHired` is mutated to "any adult villager" (the earlier target `(15,0,16)` at accuracy 1 never reached, so that mutation stayed green).
- **Ask for a path with `GateGameTests.plan`, not `getNavigation().createPath`** (#65): `createPath` hands back the path the mob is walking,
  unchanged, when that path is not done and the target equals the last one asked for. A villager whose brain set off on a stroll between two asks
  "reached" the cell inside the ring by its stroll. `plan` searches on a fresh navigation with the mob's door, float and fence settings. The test
  sends the unemployed villager on a stroll before the first ask, which failed it before.
- **Trace**: `-Dvillageheart.guard.trace=true` logs every target, hit and drop of a guard (`[guard] ...`).
- **Gate scene** (`GateGameTests.ring`): a 31 x 18 cobblestone ring south of the camp with a three-wide gate of closed oak fence gates; the oak is more
  than 8 blocks from any spot outside the wall (the lumberjack chops from the nearest reachable spot within 8, so a smaller ring proves nothing).
  `insideRing` compares in world coordinates (structures may be rotated).
- **Layer 4**: `GuardClientTests` (`guard_on_duty.png`: a day guard holding an iron sword and a night guard asleep, the client-side main hand and pose
  are asserted. The client check waits for the client to have the sleep (pose and bed), then resends the guard's position and waits for the client's glide to end: the sleep data arrives one tick after the guard lay down, and vanilla adds that jump onto the bed to a glide still running, so a resend before it is undone (#58); `heart_villagers_guards.png`: the Villagers tab with a Shift button that is clicked once). `-Dvillageheart.l4.only=guards` runs just these.
- **Layer 3**: `scripts/simulate.sh defended` (the starter village + a Barracks with two guards + a Training Yard + 27 scripted zombies). New actions
  `tier`, `training_yard`, `night_spawn`; `prefab` words `grindstone` and `target`; two `hire ... replace` actions keep two guards on the roll.
  `scripts/simulate.sh defended_walled` is the realistic twin: the same village and assertions, plus `wall_ring` (a two-high cobblestone wall on the
  edge of the site with ONE oak fence gate that workers and guards open), `lamps` (fence posts with torches every 7 blocks), `move_in` (the vanilla
  village is brought inside the ring) and the zombies placed in the 3–8 band `outside` the wall. `defended` stays the harsh case (wooden kit, no walls).
  `scripts/simulate.sh defended_nosiege` is `defended` with `"village_siege": false` (same actions and assertions). All three run unseeded; the result
  varies run to run. New actions have `ActionSpecs` field checks and `DefendedScenarioTest` entries.
  The re-hire hook waits for the morning (no guard is hired at night). Per-day numbers worth reading: `deaths.mobs`, `work.guard.kills`, `duty_samples`,
  `employed`, `ration_items`/`ration_points`/`food_eaten` (food the guards took and ate), `retreats`, `guards_night`/`guards_day` (the shift counts).

## Tier tests (M14+)
`TierGameTests` (helpers in `TierTestSupport`): one yard with a Farmhouse (3 composters), a Storage with bread, a Kitchen, a Builder's Hut (a Village building, the "red until the tier-up" control) and six villagers; three of them hired as farmers. Seed the progress (`seedProgress`: a written history, the L1 tests prove the counting) and cross one real dinner (`toDinner`: forward only, waits for M11's record) and one real dawn (`toDawn` = `WageTestSupport.toDawn`). Dinner is switched on with `NeedsOverride.dinnerEnabled = true` (needs stay forced). Note that `nextDinner` jumps over a midnight, so a dawn already runs at the start of `toDinner`. `DawnProbe` is a `test:` dawn listener registered after M14's: it records the tier and `BuildingSystem.priorityQueuedForTests` inside the dawn tick, which proves `Buildings.requestAll` ran (a timing bound cannot: the round-robin might get there by luck). `WageTestSupport.done(h)` drops it.

## Market and caravan GameTests (M22, #91)
`MarketCaravanGameTests` (#91; helpers in `MarketTestSupport`): own `caravan_<name>` environment, `yard`, `skyAccess`, `WorkerTestSupport.begin` first. The scene is a Market (1 or 2 stalls, a chest each: a chest per merchant, #88) beside a Storage (2 chests) at the village tier, valid before the test starts. Rules:
- **Days are jumped with the day clock.** The caravan steps at the start of work (day time 1000) of a new day index, checked every 20 ticks. Tests set the clock to 500 of the current day before the hire (no prep yet), then `toPrep` (next morning, 1005: prep day), `toDepart` (the morning after: away) and `toReturn` (the next three mornings, 25 ticks apart: back on the 4th). Never wait 72000 ticks.
- **Switches** (`CaravanTestSwitch`, reset by `VillageTestSupport.reset` through `Markets.clearRuntime`, so set them **after** the scene): `instantLeave` (the caravan leaves the world at departure, no walk out) and `forceRobbery` (true / false overrides the seeded roll).
- `departureTakesTheGoodsAndLeaves` and `stuckMerchantStillLeaves` use the real walk out; the boxed merchant leaves after `Balance.CARAVAN_LEAVE_TICKS`.
- `awayVillagersSurviveARestart` reads the claim back from disk (`VillageTestSupport.reload`), puts that copy in place and clears the runtime, then runs the return.
- The GameTest id of `ItemValueGameTests.everySurvivalItemHasAValue` is `item_value_game_tests_every_survival_item_has_avalue` (the framework joins "AValue").
- `ContractGameTests` (#91 phase 2): own `contract_<name>` environment, the same scene and the day helpers of `MarketCaravanGameTests` (package-private there). Offered contracts are put on offer by hand (known goods, due on trip 1) and accepted through `Caravans.acceptContract`, so the goods and the reward are known; posted ones are priced from `Caravans.priceNow`. Run them all with `-Dfabric-api.gametest.filter=villageheart-gametest:contract_game_tests_*`.

`MarketGameTests` (M22) keeps the two tests whose rules survive the caravans: `unemployedKeepVanillaTrades` and `reserveSettingsOnTheScreen` (the reserves are the default export rules; the clock is set before work starts so no prep day moves the surplus). The M22 stall-sale tests (lots, daily caps, work hours, short withdraws, the ledger) were removed with that rule.
- L4: `MarketClientTests.stockpileReserves` (`-Dvillageheart.l4.only=market`): the Stockpile tab with the last caravan's emeralds, the reserve buttons clicked through the UI. `MarketClientTests.tradeTab` (`-Dvillageheart.l4.only=trade`): a real Market, Storage and merchant, a prep day, then this cycle's town events set (a Sale on cobblestone and on one listed good, re-priced at the sale; In demand on oak logs) so the shot shows the living-price signs, one rule and one order, the Trade tab shot `trade_tab`. `MarketClientTests.tradeContracts` (`-Dvillageheart.l4.only=contracts`): the same scene with one town's contract accepted and two posted (wheat at today's price, diamonds), the right column on Contracts scrolled to its end (the posted rows whole), shot `trade_contracts`.

## Self-craft GameTests (M19a)
`SelfCraftGameTests` (miner basics, helpers in `SelfCraftTestSupport`), `SelfCraftLifecycleGameTests` (wood then stone, the lumberjack bootstrap, overnight pause and reload, refunds, sharing, Storage tools, a full chest, worn-first) and `SelfCraftJobsGameTests` (rancher, farmer, the smith seam, the recipe tables against the game). Environments `villageheart-gametest:selfcraft_<name>` (the farmer's carries `random_tick_speed 0` like the farm ones); scenes come from `MineTestSupport` (the low scene, a second stonecutter where two miners are hired), `LumberTestSupport`, `RancherTestSupport` and `FarmTestSupport`, with the Storage's first chest filled by `SelfCraftTestSupport.add`. Day time is set to 1000 after the scene; every test logs `[m19a]` tick counts.
- **The clock**: `SelfCraftTestSupport.Sampler` (register `h.onEachTick(() -> s.sample(h))` from the test body) records when a worker's `self_crafts` record appeared (the commit), when it went, and the ticks its progress really advanced (`SelfCraftRuntime.State.progress`). The timing asserts check the clock against `Balance.SELF_TOOL_TICKS` (`[tier - 20, tier + 100]`) and the wall time against `selfBound(ticks, dist)`.
- **`WorkStats` counters are global**: read the counter before the scene and assert the delta.
- **A tick hook outlives the test's reset**: use `safeStatus` (null without a village) in `h.onEachTick`, not `status`.
- **The older tool tests**: a tool worker with no or a worn tool in a world whose Storage holds wood now stops to craft. Tests whose subject is the old "Needs <tool>" row (`minerNeedsPickaxe`, `noAxeNoLogs`, `noWeaponNoCull`, and the L4 `villagersNeedsAxe`) call `SelfCraftSwitch.off()` after the scene (`VillageTestSupport.reset` turns it back on); the row for "no tool and nothing to make one from" is the new `TOOL_NO_MATERIALS` ("Needs axe (no wood)"), shown by `noWoodSaysSo` and the L4 shot.
- **Restart path**: `SelfCraftRuntime.resetForTests()` + `GearOrders.rebuild(server)` is what a server start does (`SelfCraftRuntime.get` rebuilds the committed orders from the saved records).
- **Layer 4** `SelfCraftClientTests.villagersTabMakingTool` (`villagers_tab_making_tool.png`): a miner with a saved stone-pickaxe craft ("Making a stone pickaxe") and a lumberjack with an empty Storage ("Needs axe (no wood)").

## Smith GameTests (M19)
`SmithGameTests` (helpers in `SmithTestSupport`). One environment per test, `villageheart-gametest:smith_<name>`, structure `yard`, `skyAccess`. `SmithTestSupport.scene` claims a Town, builds a 4×4 Smithy (blast furnace, anvil, chest) and a Storage, paves y = 0, and turns self-crafting off. `VillageTestSupport.done` last (it turns self-crafting back on). Every test except `smithTakesOverFromSelfCraft` and `selfCraftFallbackWhileSmithBusy` leaves the switch off, so a long scene cannot start a wood craft beside the assertion.
- **Clock.** Day time advances. Tests set 1000 and let it run. Do not step the clock backward: the smith stays out of work. The next morning is `now - dayMod + 24000 + 1000`.
- **Two workers.** A second smith needs a second blast furnace and a second anvil (one anvil is flaky). A second lumberjack needs a second chopping block. `hire` asserts the first furnace; the second smith is hired with `Workers.hire` and an explicit marker. GameTest ids do not split consecutive capitals (`shareACamp` is `share_acamp`).
- **Delivery.** A walk that gives up within 3 blocks of the chest still inserts (`DELIVER_NEAR`). A full chest deposits the tool in Storage, keeps the hint "<building> chest is full" through the 1200-tick backoff, and a stored tool is fetched even when a new craft cannot be afforded.
- **Unknown camp.** `unloadedCampDoesNotCancel` pulls a Mine wall (the marker goes INVALID, the census answers unknown, the committed pickaxe pauses and is not cancelled). The structure chunk cannot be unloaded while the GameTest holds it, so the empty-chunk branch of `CampContainers.of` is not what this test hits.
- **Hand-off.** `smithTakesOverFromSelfCraft` turns the switch on. The second lumberjack is hired in the same tick as the smith: hired earlier, they start a fetch, and a fetch already walking is not cancelled when a smith arrives. The first lumberjack's stone axe still finishes on the self-craft clock `[4780, 4900]`. `selfCraftFallbackWhileSmithBusy` keeps a saved diamond axe at progress 0 (4800 ticks). The miner's fallback starts when `slotOpenTicks` reaches 3000, which is game tick 2981 on the 20-tick plan grid; the test allows game ticks `[2900, 3100]` and requires the work-tick counter `>= 3000`.
- **Far chunks.** `gateEdgeOfClaim` forces the pads at 84 and 100 blocks and waits until every spawn cell (the centre and two blocks either side, on both pads) is entity-ticking. A pad centre can sit on a chunk boundary, so one of the five villagers is in the next chunk. Waiting only on the centre left that villager out (4 of 5 at tick 28). A fixed five-tick idle is not enough either (0 of 5 at tick 8). The gate assertions stay: no golem at 84, a golem at 100. `SmithTestSupport.force` generates the ring 2 chunks round the forced box on the server thread first (#103): entity ticking waits for that ring, and generated on worker threads it took 116 ticks in a loaded full suite and over 380 on CI ("the far chunks are not ticking yet on tick 402"); now the far chunks tick from tick 3. The other #103 failure, "a golem spawns at" (no golem counted), is not explained yet: the far call seeds the world's random, and a failure prints whether vanilla made a golem, each chunk's state and the 10 spots replayed from the seed.
- **Review round 1 additions.** Count items on the ground too (`SmithTestSupport.groundCount`): container-only counts hid a duplicate for the whole milestone. `startsRefuseToOverwrite` calls the compare-and-insert starts directly; `twoSmithsStartOneGolemBuild` hires two smiths at population 10 with 72 ingots and checks that 36 stay in the world while the first build runs. `golemStandsOnTheWaitSpot` freezes the smith (`setNoAi`) so he cannot walk past the golem and nudge it onto the spot, starts the golem on the block corner a stalled one was seen on (spot + (2.0, 1.0), 1.58 from the centre), and bounds the arrival to 150 ticks; without the move-control stretch in `SmithyRepairGoal` it never arrives (3 of 3 red). `noGearIsLostWhenTheSmithIsFull` fills Storage with cobblestone (so a deposit trip ends FULL and the smith keeps working) and refills the smith's slots with dirt every tick. `repairStopsWhenTheItemIsSwapped` swaps a leather chestplate into the chest slot after the first repair unit; `inPlaceRepairMarksTheChunkForSaving` clears the chunk's unsaved flag every tick and requires it to be set on each tick the damage changes (red without the `setChanged()`). `golemIgnoresCreeper` forces the creeper target (direct `setTarget`, then the hurt-by route) with a zombie as the control, because vanilla's nearest-attackable goal never picks a creeper and the old test could not fail.
- **Raid (#20, T-L2-46).** `golemNotPulledDuringRaid` and `golemTurnsBackWhenRaidStarts` (`smith_golem_raid`, `smith_golem_raid_turn`) start a tracked raid with `TrackedRaids.track` centred on the blast furnace and hold its waves: `track` clears every other occupied village point within 64 of the centre, and the hired smith holds the furnace, so a raid centred on the bell would take the furnace away. No repair goal and no Smithy hold for 600 (400) ticks, and the first test requires the smith in `SHELTER`; after `TrackedRaids.stop` the repair goal runs within 200. Run both with the glob `-Dfabric-api.gametest.filter=villageheart-gametest:smith_game_tests_golem_*_raid*` (`*` works; a bare prefix does not).
- **Layer 4.** `SmithClientTests.smithyGolem` (`smithy_golem.png`; `-Dvillageheart.l4.only=smith` runs just this). The build is saved at 7990 and the smith finishes it, so the new golem is the one the build spawns. The cracked golem is at 20 health: crackiness HIGH is a fraction under 0.25, and 30 of 100 is MEDIUM. The south wall is opened only after the client has seen the lit furnace and the blacksmith profession, and the shot is taken before the missing wall fires the smith.
## Growth GameTests (M23)
`GrowthGameTests`, `GrowthCourtshipGameTests` (helpers in `GrowthTestSupport`, environments `villageheart-gametest:growth_<name>`, structure `yard`, `skyAccess = true`). Rules:
- `GrowthTestSupport.scene(h, beds1, beds2, bread)` first: claim, Storage holding `bread` bread (it waits until the stockpile sees it), a House with `beds1` beds (up to 4) and optionally a second one; dinner and wages stay off, **growth is switched on** (`NeedsOverride.growthEnabled`; `NeedsTestHooks.disable`, called by every reset, switches it off, so no older test ever licenses a baby; the breeding gate stays on in every test). `GrowthTestSupport.end(h)` last.
- **Crossing a dawn:** `GrowthTestSupport.toDawn` (the wage helper: day time 23 980, waits for the payroll's day index). The dawn listener runs in that tick; `GrowthStats.lastDawn()` has its decision and numbers.
- **Housing a villager:** `home(h, v, bedHead)` takes the bed's POI ticket and sets HOME; `housingNow(h)` rebuilds the House bed index (the needs system does it every 100 ticks).
- **Frozen (`NoAI`) villagers are not residents** (the census leaves them out): freeze the parents after the dawn, never before.
- **`h.relativePos(abs)` is not the inverse of `h.absolutePos(rel)`** in a GameTest (it applies an extra 180° turn). Assert on POIs with `GrowthTestSupport.spaceAbs(h, absolutePos)`; a check built on `relativePos` passed vacuously and hid a missing release. Rechecked for M23: no growth test asserts through `relativePos`.
- **`outsidePairCannotTakeClaimBed`:** the pair must stand on the Heart's Y. `getHeight()` is a few blocks lower, so a horizontal offset of 82 is only ~2 blocks outside the 80-block sphere and a stroll (max 10) walks them in; `canBreed` then stays false and no make-love run starts (`births=0 aborts={}`). The test leashes them at Heart x + 88 and puts the only free bed in range at Heart x + 76.
- **`noFreeBedNoBabyInThreeDays`:** clear `CANT_REACH_WALK_TARGET_SINCE` each tick and put a villager back if they have wandered more than 4 blocks (feet at y 0; do not snap them up every tick, that stacks fall damage). A stuck stroll makes the night home-walk release the House bed, and the next dawn is `TOO_FEW_READY` instead of `NO_FREE_BED`. The brain still ticks.
- **`oneBirthPerDay` day 2:** a cannot-reach stamp left by a stroll is not the courtship walk. `Courtship` counts it only while the walk target is the partner, and clears it when it first aims at the partner. Otherwise the morning window lapses `CANNOT_MEET` on the first walk tick (approach 0, no seed, no second baby). `staleCannotReachDoesNotEndCourtship` holds the pair 7 blocks apart, freezes both brains with NoAI once they are idle, and plants a stamp 5000 ticks old on a block walk target. NoAI is required: a live brain in the full suite puts the walk target back on the partner before courtship reads the stamp, so the stamp looks like this walk's own failure. It is red when that stamp lapses the licence.
- **`cannotMeetLapsesAndIsSkipped`:** hold A, B and C on their spots until the dawn snapshot. A and B start 3.0 apart and C is 4.5 from A in the same house, so a few ticks of strolling during the dawn wait makes A and C the closer pair. After the snapshot they walk and the walls stop them. The census at that moment is exactly those three.
- **A test that moves the clock has its own environment** (its own batch), never moves the time backwards over a day boundary except through `toDawn`, and sets the time it needs first. A licence that must outlive a day change without a dawn needs the payroll to count the new day first (`consumeDawn`), see `staleLicenceExemptsNobody`.
- **Births are counted twice**: by the mod's hook (`GrowthStats.births`) and by an `ENTITY_LOAD` listener (`GrowthTestSupport.loadedBabies`), and every test asserts `GrowthStats.unlicensedBirths() == 0`.
- **Prove a negative test can fail.** A "no baby" test only counts if the baby appears when the rule is removed: mutation-checked in M23 (gate off plus bed hook off: a baby on day 1 in `noFreeBedNoBabyInThreeDays`; bed hook off: a baby in `outsidePairCannotTakeClaimBed`; walk fixes off: `makeLoveClosesParkedGap` red). Two first versions were vacuous (a pair inside a closed House did not find a bed outside; a bed 42 blocks away was unreachable): look at `GrowthStats.droppedBeds()` and `BreedTrace.summary()` in the log.
- **`breedingAbortProbe` / `breedingAbortProbeLicensed`** (`GrowthProbeGameTests`) are the 100-run measurement of vanilla's breeding abort. They pass at once unless `-Dvillageheart.probe=true` (and print `[probe]` lines): `JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dvillageheart.probe=true -Dvillageheart.breed.trace=true -Dfabric-api.gametest.filter=villageheart-gametest:growth_probe_game_tests_breeding_abort_probe" ./gradlew --no-daemon runGameTest` (and `..._probe_licensed`). Each villager needs a home bed (or all of them take the spare beds) and the spare beds must outnumber the babies. Results in docs/plans/M23.md section 8.
- **L1:** `core/growth/*Test` (rules, windows, licence state machine), `world/GrowthCodecsTest`.

## Flake root causes (2026-11-09) and the rules they gave
- **Layer 4: the world-load timeout.** Fabric's `ClientGameTestImpl.waitForWorldLoad` (every `worldBuilder().create()`) polls "a level exists and the loading screen is gone" for
  1200 client ticks (`TICKS_PER_MINUTE`), then throws `Timeout loading world`. The signal is the right one, the bound is a tick count for wall-clock work (the integrated server
  prepares its spawn area on worker threads; at load 10+ it sat at "Preparing spawn area: 16%" for 2 min). No API or system property changes it, so the gametest-only client mixin
  `dev.villageheart.gametest.mixin.WorldLoadTimeoutFix` (`@ModifyConstant`, required) raises it to 6000 ticks. The same method also
  silences Fabric's per-poll "World loading finished" info line: a slow spawn was writing thousands of them, and the render
  thread held the log lock instead of reading chunk packets. `SpawnChunkDrain` runs queued chunk tasks on the server thread
  at the end of each `waitUntilNextTick`, so the flat world's spawn does not sit at "Preparing spawn area: 16%" until the
  bound expires. A world that really never loads still fails. The timeout mixin logs `WORLD_LOAD_TIMEOUT_FIX installed`;
  `verify.sh` fails if that line is missing. Written reason for the looser bound: the bound measured time, not progress.
- **Tick budgets and async work.** A GameTest server ticks as fast as it can, so 2200 ticks are a few seconds. Anything that completes on another thread (chunk generation and
  promotion to entity-ticking, lighting) can take far more ticks than that under load. `forcedChunkGrowsWithoutPlayer` waited 454 ticks for a forced far chunk to start ticking
  in a full run (7-15 alone) and timed out at 2200 under load. It now generates the chunk and its ring synchronously (`getChunk(..., FULL, true)`) before forcing it: ticking starts in 1 tick.
- **Own the world's random state.** Random ticks (default 3) grow replanted saplings: `ironAxeOutFellsStoneSideBySide` counted felled logs only inside the original groves, a regrown tree
  put logs outside them and the axes wore for logs the sampler never saw ("axe wear 115 but 114 logs felled"; reproduced at random_tick_speed 300). Its environment now sets `random_tick_speed` 0
  and the test asserts it. A test that counts world changes must not leave world generation or growth running.
- **Own the clock before switching on a clock-driven system.** The day time is whatever earlier tests left and it advances. `villageGoalsTierUpAtDawn` enabled dinner a few dozen ticks before 11000
  and the village served a natural dinner on top of the forced one ("Expected one dinner to be 1: was 2"; reproduced by starting at 10970). `TierTestSupport.pinClockEarlyInDay` sets
  1000 and counts today's dinner as served; use it before `NeedsOverride.dinnerEnabled = true`. Not a double count in the game: the second dinner was a real, different one.
- **A walk that "arrives" must arrive where the work starts.** `WalkTo` returned ARRIVED up to 0.1 block beyond the reach it was given, while every job works only within the reach itself,
  so a worker 1.5-1.6 blocks from its job block neither walked nor worked, for the rest of the day (a push from the other miner puts it there): `craftPausesOvernightAndSurvivesReload`
  "progress after the evening: 4003.0". Root fix in `WalkTo`: ARRIVED only when `distance <= reach` (the tolerance is gone; the `-0.2` workaround in `SelfCraftJob` is gone too).
  Tests: `craftWorksFromJustOutsideTheReach` (1.55 from the job block; progress 4003.0 without the fix) and `WorkerGameTests.walkToNeverArrivesBeyondItsReach` (reach + 0.05 for the reaches 1.5, 2.0, 3.0:
  not arrived, then walks inside). Every caller (miner, rancher, lumberjack, farmer, builder, cook, deposit trip, self-craft) walks through `WalkTo`, so that test covers them by construction; the full L2 suite is green
  with the strict rule. Item pickups pass 0.8, which a villager never reaches (it stops at about 0.85): they take by their own `COLLECT_TAKE` distance and ignore ARRIVED, so they are unaffected.
- A failing `craftPausesOvernight...` prints a 25-tick trace of the worker (position, decision, progress) in its message; a failing side-by-side run lists the ticks where logs and wear disagree.

## Guide
`GuideBookTest` checks the step order (Farmhouse before the field, a marker before its building), that an item in the inventory checks a craft step, and that a recipe grid is the shaped recipe. Layer 4 `GuideClientTests.tasksAndRecipe` (`guide_tasks.png`, `guide_detail.png`; `-Dvillageheart.l4.only=guide`) shows the next three tasks on the left and the Blank Marker recipe after a click, then checks the step off when the item is given.

## Heart key (heart-key)
Layer 2 `HeartScreenGameTests.openHeartFromAfar` sends the J payload from a Steward 200 blocks away and one in the Nether: each gets the menu of the Heart's own position, it stays open, and a deposit (and a withdraw from the Nether) works. `openHeartWithNoVillage` checks the action-bar line. `menuStaysOpenWhenFarClosesWhenHeartGone` and `HeartActionGameTests.actionFromOutOfReachAccepted` replace the old close-on-distance and reject-on-distance tests. Layer 4 `HeartRemoteClientTests.heartFromAfar` (`heart_opened_from_afar.png`; `-Dvillageheart.l4.only=heart_remote`) presses a real J 200 blocks from the Heart and photographs the Overview.

## Quarantined tests (optional until fixed)

Kees's decision (2026-12-12): a test that fails at random and has resisted a root-cause hunt may be made optional with
`required = false` on its `@GameTest`, so it cannot turn `main` red. It still runs, and its failure still prints in the log. Only
Kees decides this. Each one has an open issue. Remove the quarantine in the same PR that fixes the cause.

| Test | Issue | Why |
|---|---|---|
| `SelfCraftLifecycleGameTests.craftPausesOvernightAndSurvivesReload` | #59, #67 | A worker sometimes stays stuck at its workplace door after the night (also seen in play) |
| `SmithGameTests.craftPausesOvernightAndSurvivesRestart` | #59, #67 | The same worker-never-resumes failure |

## Walking GameTests on the 3D walk map (#79)
`VillageWalkGameTests` and `Walk3dGameTests` (one environment each, `walk_<name>` / `walk3d_<name>`, the empty `walk_yard` structure, 96 x 24 x
80). Run them all with the wildcard filter `JAVA_TOOL_OPTIONS="-Dfabric-api.gametest.filter=villageheart-gametest:*walk*_game_tests_*"` (the
filter is a vanilla resource selector: `*` and `?` wildcards work, a bare method name matches nothing). The walkers are plain villagers walked as
hired ones by `WalkTo.setRouteAllForTest`, their vanilla behaviours removed so an idle stroll does not pull them off the walk;
`Walk3dGameTests` gives back the two core behaviours a hired villager has, `InteractWithDoor` (without it a walker stands in a closed doorway
for ever) and `Swim`. Each walk3d scene must arrive within a measured bound (`Walk3dGameTests.*_BOUND`, the measured ticks with about half
again; each walk logs `[walk3d] <scene>: arrived after N ticks`). A scene meant to fail on the column map must defeat Minecraft's own path
search too: the old walker planned to the nearest open ground and let vanilla's walker (48 blocks, 4 x its nodes) do the rest, which still
finds a door 10 blocks round. The covered deck's only way on is more than 48 blocks from the room. On origin/main the deck, ladder and shore
scenes fail; the basement, two-storey and lake scenes pass there too. `outOfACornerBoxedInByChests` fails without the path node one block up
for a cell whose floor is inside its block (Minecraft's walker never jumps onto the chest). Two scenes walk two walkers at once, opposite
ways (#79 phase 3, `Walk3dGameTests.Pair`): `twoWalkersPassOnATwoWideRoad` (neither may stand still for `PAIR_STALL_TICKS`, 30) and
`twoWalkersMeetAtABridgeOneWide` (both get across dry); each logs `[walk3d] two walkers ...: arrived after N ticks` for both.
`reloadedWorkerAndAnotherMeetInDoorwayOneStepUp` (#59/#67) walks one walker out of a room one step up and one in through its door; the one
inside is spawned first and reloaded (`Pair.walk(..., reloadB)`: saved and loaded again, so its id becomes the higher one, as a world load
or rejoin does). On origin/main both waited out the 240-tick wait at the door (standing still 220 and 246 ticks); neither may stand still
for `DOOR_PAIR_STALL` (100). `WorkerGameTests.morningStrollStaysNearTheJobBlock` (#29) stops the clock at day time 500 (IDLE) for 3000
ticks and logs `[m29] morningStroll: farthest from the job block [...]`. The walk log of
a simulation counts blocking contacts between walkers (`BlockingContacts`) and the passes (`pass` lines). Turn the walk log on for a GameTest run with
`-Dvillageheart.walklog=<file>` in `JAVA_TOOL_OPTIONS` (the file is flushed only by the simulation's sweep, so the end of a short run may be
missing).

