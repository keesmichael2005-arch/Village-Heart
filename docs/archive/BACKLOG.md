# Backlog (non-blocking review notes)

> **Archived 2026-12-11.** Every item that still applied is now a GitHub issue (#18–#56). New work goes in issues, not here.

## Priority (flaky infrastructure)
- [ ] **M16 stray-item flake clue (M15-r1):** in `minerHaulsFortyCobblestone`, the stray item was a STONE PICKAXE at age 0 at tick 11007 (just after the WORK window ends at 11000). Likely a tool returned or dropped at day end (CampTools lease release / dropPending?) instead of going back into the Mine chest. Root-cause it
- [x] **M9 `fellResumesAfterInterrupt` still flakes** (1 of 11 runs in M20-r3: "a log of the second oak fell on tick 4002" plus a "cannot reach the tree" line, same signature as M9-r1). Root-cause it (WalkTo / give-up path); not M20-caused
  - **Fixed (backlog-2).** A gameplay gap: the fired first lumberjack (a plain villager now) idled in front of the camp door; the second one stood in the doorway, its jam rule "stepped back" to its own cell (the idler has the lower id) and after 201 ticks gave the open oak up for 6000 ticks. `WalkTo` now asks an idle villager within a block to step aside (a vanilla WALK_TARGET away from it). Deterministic test `idlerInTheDoorwayStepsAside` (red without the nudge, with the natural signature).
- [ ] **M9 `workerOpensDoors` slow outliers** (456 vs 400 once; 301 once): add walk-time logging and root-cause it
  - backlog-2: walk-time logging added (`[m7] workerOpensDoors: at the job block after N ticks; trace [...]`, every 20 ticks: position, door, activity, WALK_TARGET/PATH/CANT_REACH, mobs within 8; also in the failure text). Not root-caused: 0 outliers in 9 full L2 runs (5 on origin/m11 + backlog-2) and 8 isolated runs, all 64 ticks from the start of the walk. Leave open until a slow run's trace shows the cause.
- [x] **M9 `sixOaksTwoDays` "oak N ... not replanted within a day"** (several full verify runs; ~2 of 5 on origin/m11)
  - **Fixed (backlog-2).** Oak leaf drops come from the per-world loot sequence `minecraft:blocks/oak_leaves`: alone the test always sees the same window (9 saplings, needs 6), in a full run earlier tests shift it, and 2-5% of this world's 250-300-roll windows hold fewer than 6 saplings. Game change: a felled tree gives its lumberjack the saplings its own stump still lacks (`ReplantRules.cuttings`). Test `stumpsReplantedWhenLeavesDropNoSapling` (sequence reset to a salt with no leaf sapling).
- [x] **M17 `farHunterWalksViaLodge` "the far spot is not entity-ticking yet on tick 2602"** (M21-r1)
  - **Fixed (backlog-2).** Not load: the test forced only the chunks of the strip's two corners; at 9 of 256 placements (mod 16) the far spot's chunk is neither and stays block-ticking. It now forces every chunk the strip touches and asserts the far spot's chunk is one of them.
- [x] **L4 client flake:** `AssertionError: Network synchronizer in invalid state` from Fabric's client-gametest synchronizer under load, followed by a server crash. Seen in the M3 builder's first full verify and in M4-r2 verify run 2; a rerun passed both times. Investigate (world-load waits? running two client tests in one JVM?) and fix or add a robust retry with logging
  - **Fixed (branch l4-flake).** Root cause is in Fabric, not our tests: a lost-wakeup race in `NetworkSynchronizer.waitForPacketHandlers` (predicate tested outside the lock, then `await(10 s)` with no re-test). The server thread's first tick of a new world misses the signal for the client's login packet and sleeps 10 s, which the synchronizer reports as invalid. Fixed by a gametest-only mixin that re-tests before parking and parks in 20 ms slices (no retry). See TESTING.md "Layer 4 and Fabric's NetworkSynchronizer".

Planners: scan this list. Pick up an item when it touches your milestone or is cheap, and tick it
when it's fixed. Source reviews: docs/reviews/.

## From M1-r3
- [x] No test for the `already_claimed_other` message or the "released" chat notice
  - Fixed (backlog-1): `claimRefusalAndReleaseMessages` (own environment `claim_messages`); `RecordingPlayer` now also records action-bar messages.
- [x] Tidy imports in VillageHeartGameTests (duplicate ModBlocks import)
- [ ] plans/M1.md §3.4 table says evaluate() runs the stale heal; the code (correctly) doesn't
- [x] The save/reload test doesn't assert the destroyBlock return value during release
  - Fixed (backlog-1): the release step asserts `destroyBlock` returns true.
- [x] An absent owner's Heart can only be removed by an op (/setblock). Ownership transfer is planned for M24
  - Fixed in M24: `/villageheart owner <player>` (op) hands the village over while the owner is offline; the Owner can also transfer in the Ranks tab.

## From M2-r1
- [x] **Concurrent sims kill each other:** `kill_group` runs a machine-wide `pkill -f villageheart.sim.request=`. Scope it to this run's PID/process group (matters before running sims while verify runs). Fixed: kills are scoped to the run's process group plus a per-run `SIM_RUN_TOKEN` in the environment; each run also gets its own free server port (25565 collided)
- [x] The report says `clean_shutdown: true` after a real crash; mark the crash in the report itself
- [x] No stub case where phase 2 reports a wrong `reloads` (that mutation survives)
- [ ] T-L2-2 doesn't test the spherical radius (a villager in a box corner outside the sphere)
- [x] The `SIM_DIR` override only works with the stub (now `build.gradle` reads `SIM_DIR` from the environment)
- [ ] `world.save_bytes` lags the autosave (fine for the soak, not for per-day trends)

## From M3-r1/r2
- [x] The sticky-piston test should assert that the wall block actually moved
  - Fixed (backlog-1): asserts the wall block now stands at z=4 and its old spot is vacated.
- [ ] Art polish: the Farmhouse sheaf glyph and the small Chopping Block axe head
- [x] The marker_items screenshot background is night; set noon before the shot
  - Done (backlog-1): `time set noon` + `weather clear` right before the shot, looked at. Finding: the test already set noon at the start; the dark backdrop is vanilla's screen dimming of a noon sky (the marker_wall shot, same time, is bright), not night.

## From M4-r1..r3
- [x] `verify.sh` header comment says `--fast` runs "layers 1, 2 only"; it also runs L3 self-test, model-log gate, perfTest
- [ ] MarkerView forces marker cell open for cell() but not openToSky (safe only while MarkerBlock has no collision)
- [ ] Cold-cache first real scan ~7 ms (logged, not asserted)

## From simfix-r1/r2
- [ ] kill_tokened pid-reuse race (pidfd would close it); free-port check-then-use race (gives ERROR, never false PASS)
- [ ] TESTING.md: SIM_REPORT_DIR must also differ for same-checkout concurrent runs
- [ ] Escapee marker not scoped to SIM_DIR; rename `escapee_killed (exit 2)` ok-line to avoid confusion next to the real check

## From M5-r1
- [x] `outsideClaimAndNoClaim` reads messages.get(0) without a non-empty assert (BuildingGameTests ~L205/218/239): a broken report crashes the whole GameTest server
  - Fixed (backlog-1): every `messages.get(n)` in the Building GameTests is preceded by a non-empty/size assert.
- [x] GameTest filter quirk: a non-exact filter runs 0 tests and "passes". Fail when a filter is set and 0 tests ran
  - Fixed (backlog-1): `scripts/check-gametest-log.sh` (run by verify.sh, self-tested) fails on "All 0 required tests passed"; documented in TESTING.md.
- [x] sweepStrayMarkers is only safe while each sweeping test has its own environment: add an assertion or a TESTING.md rule
  - Fixed (backlog-1): TESTING.md rule plus `BuildingTestSupport.assertOwnEnvironment` (run-time guard inside `sweepStrayMarkers`).
- [ ] L4 marker_validation checks the chat only via the screenshot; add a client-side assertion
- [ ] Known leniencies (documented): out-of-claim plaques stay red after release; late-loaded markers are adopted only on right-click

## From l4flake-r1
- [x] Possible 2nd synchronizer stall (seen once, only under a forced 30 ms delay): the Render thread waits on CLIENTBOUND right after "Stopping server" with inFlightPackets > 0 (a counter leak at disconnect, not a lost wakeup). If the AssertionError returns with that signature, investigate it
  - **Fixed (branch l4-flake-2).** It returned in full verifies (M20 builder: 2 of 3, at the end of `heartTabs`). Root cause, in Fabric: `Minecraft.disconnect` resets `CLIENTBOUND` once, right after the client closed its end of the in-memory channel, but the server's end closes later on its own Netty event loop while the integrated server keeps ticking; packets the server sends in that window are counted after the reset and can never be received, so the next client tick waits 10 s for them. Instrumented natural failure: 41 packets (20 `set_entity_data`, 20 `set_entity_motion` from the 20 killed villagers, 1 `disconnect`). Fixed by a gametest-only mixin (`DisconnectInFlightLeakFix`) that resets the count again once the integrated server has stopped, plus `heartTabs` waiting for the deaths to finish before it closes. No retry. See TESTING.md "Layer 4 and Fabric's NetworkSynchronizer".
- [ ] The wakeup wrapper doesn't check the `invalid` flag between slices (cosmetic; up to 10 s later failure)

## From M6-r1/r2
- [ ] Treat `unreadContainers > 0` like an unknown Storage when noting a short deposit (up to 10 s false FULL after a hidden chest loads)
- [x] "Readable full + unknown" alert case is tested at L1 only; a glue mutation passing 0 for unknownSites survives. Add an L2 test
  - Fixed (backlog-1): `readableFullPlusUnknownStorageIsFullWithOneUnknown` (restart-like scan loss, polls for the one-readable/one-unknown window).
- [ ] StockpilePerfTest has 4–10× headroom (a 3× slowdown stays green); tighten the limits or document StockpileCostTest as the regression guard
- [x] TESTING.md ~L139 still says snapshotCostReal asserts 3 ms (now print-only)
  - Fixed (backlog-1).
- [x] Pre-M6 `villageTickerTimesSystems` still has a wall-clock assert (`meanMs() < 0.5`) inside a GameTest; move it to perfTest
  - Fixed (backlog-1): the GameTest now counts runs (deterministic); the idle-tick wall-clock bound is `VillageTickerPerfTest` in perfTest.
- [x] The depositMarksChestChanged shrink step mostly empties slots; add a partial-shrink check that alone catches a missing changed() on withdraw
  - Fixed (backlog-1): a 10-item withdraw from a part-filled stack that empties no slot, comparator 8 -> 7. Mutation: dropping `touched.add` in `take` is now caught (survived before).
- [x] M8 alert text: one readable full Storage plus one unknown shows FULL by design; say so (done in M8: "... (1 Storage not checked yet)")

## From M7-r1/r2
- [ ] Deterministic regression tests for the deposit-trip guards: (a) erase the walk target mid-trip and assert it is re-pointed at Storage, not the job block; (b) only one of the WORK/go_home trips starts
- [ ] processPending "skip blocks the current village holds" branch has no test
- [ ] Tiny window: a pending release runs up to 20 ticks after the chunk loads; a break/re-place plus a vanilla claim in that window would free the new ticket
- [ ] Crash between the POI save and the saved-data save can leave a stale ticket (documented in TESTING.md)
- [x] Workers.levelOf/TRIPS use inline fully qualified names (cosmetic) (fixed in M15)
- [x] T-L2-14 breeding retry windows hide a vanilla breeding abort (~1 in 16); root-cause later (fixed in M23: `workersCanBreed` has one window and no retry. Root cause, measured with `breedingAbortProbe`: a pair that "reached" each other at block offset 2 stands up to 3 blocks apart while the birth tick needs sqrt(5); in 200 plain runs 1 aborted `TOO_FAR` (the 1 in 16 was an artefact of seeding both villagers). Licensed pairs walk to close-enough 1 and re-walk when the gap is too big: 100 runs, 0 aborts; docs/plans/M23.md section 8)
- [ ] DepositTrip keeps all crops forever; M10 changes this to keep food only up to the breeding threshold

## Cross-milestone (from the M12 plan)
- [x] **M11 `starter` scenario must seed the treasury** (`villageheart treasury add 32` or equivalent) once M12 lands, otherwise both workers strike from day 2 and "logs increase every day" fails. The M12 builder must re-run `starter` by hand. The M11 builder should leave a hook for it
  - Done in M12: `starter.json` seeds 32 emeralds and asserts the wage metrics (hand run recorded in PROGRESS).

## From M8-r1
- [x] No L2 test reaches the `STALE` rejection (the menu closes first). Add a one-tick test: break and re-place the Heart, send from the old menu, expect STALE
  - Fixed (backlog-1): `oldMenuAfterReplaceIsStaleInTheSameTick`.
- [x] The `nearHeart` check in HeartActions is untested: move the player away and send in the same tick
  - Fixed (backlog-1): `actionFromOutOfReachRejectedInTheSameTick`.
- [x] Villagers-tab need icons show M7 placeholder values (looks housed while Overview says beds 0). Re-check in M11
  - Done in M11: `WorkerData.needs` is now real (fed from the diet, housed from the House beds), so the icons follow it. Non-worker villagers still show no icons.
- [ ] An invalid Farmhouse with a worker reads "Slots 1/0" (confusing)

## From M24
- [ ] **Indirect container access by Visitors:** a hopper under or next to a protected container, copper golems, pistons, explosions, chest minecarts (v1 scope, documented in DESIGN section 2)
- [ ] **Creative pick-block with data copies a protected chest:** `PlayerPickItemEvents.BLOCK` exists in Fabric for a later fix
- [ ] Should breaking a registered marker be Steward-only (today Residents can, Visitors cannot)?
- [ ] No self step-down: an Owner can demote anyone but must transfer to stop being Owner
- [x] M12 must append `DEPOSIT_TREASURY(RESIDENT)` and `WITHDRAW_TREASURY(OWNER)` to `Permission` and add its rows to `PermissionsTest`; then add the plan's T-L2-6 `onlyOwnerCanWithdraw`, and a deposit/withdraw step to `MultiplayerClientTests`
  - Done in M12: both permissions and rows, `WageGameTests.onlyOwnerCanWithdraw`, and step 5 of `MultiplayerClientTests` (deposit all and withdraw 64 through the buttons on the dedicated server, inventory equality checked by `syncCheck`).
- [ ] `SimPlayer` could use `FakePlayer` (its own owner needs creative mode and a different position rule)
- [ ] Heart snapshot worst case is 481 KiB of 512 KiB: bound the next list before adding it
- [ ] Ranks tab: no "you" marker on the Owner's own row, no rename-collision hint when two players share a name

## From M24-r1
- [x] Add a dedicated GameTest for the double-chest partner check (a ready-to-copy test is in docs/reviews/M24-r1.md); the demotion double-chest close branch is also untested
  - Fixed (backlog-1): `doubleChestOuterHalfIsProtectedThroughItsPartner` (the demotion close branch `compoundIsProtected` is still untested).
- [x] Add to DESIGN's "not stopped" list: a Visitor's projectile breaking a protected decorated pot (vanilla onProjectileHit skips the break event); a button sneak-placed on a protected dispenser/dropper/crafter; lectern books, item frames, armor stands
  - Fixed (backlog-1): DESIGN section 2 now names them.
- [ ] Heart snapshot headroom is now 31 KiB (481/512 KiB); recheck the caps when adding fields
- [ ] MP_SESSION end is logged before the fake player leaves, so the gate misses shutdown errors

## From backlog1-r1
- [ ] VillageTickerPerfTest times only the empty-registry path (~600× headroom): time the real systems with a live claim, or document its scope
- [ ] assertOwnEnvironment reads the private GameTestHelper.testInfo by reflection; fix it on a Minecraft version bump

## From M9-r1/r2
- [ ] WalkTo clock restart after a gap in ticking has no test
- [ ] Path re-plan on vanilla path replacement has only a statistical guard; add a deterministic GameTest (open a door on the worker's path, assert the long path is planned again)
- [ ] assertNoGiveUpsAt comment and PROGRESS give the wrong reason (a regrown tree stands on the same base)
- [ ] Trees-before-drops: in a big forest early drops may despawn (collect window only from day time 5000 to despawn); plan T-L1-9 row still states the old order
- [ ] ToolKind Javadoc names the removed status.villageheart key; CANT_REACH_WALK_TARGET_SINCE not erased by DepositTrip

## From M20-r1 (builder)
- [ ] `workerOpensDoors` (M9) rarely fails with "reaching the job block through the closed door took 456 ticks, bound 400". Seen once in about 18 full Layer 2 runs on the M20 branch, never alone (6 of 6 pass) and never in the 17 other runs. Measured: it takes exactly 156 ticks every time otherwise, and the failure is 300 ticks later, which is three `GoToJobBlock` back-offs of 100 ticks (three consecutive failed paths out of the closed room). Not reproduced, so no root cause yet. Next step if it shows again: run the suite with `-Dvillageheart.lumber.trace=true` plus a log of `CANT_REACH_WALK_TARGET_SINCE` in `GoToJobBlock.start`.

## From M20-r2 (verifier)
- [ ] `SiteSupport` touched-cell exemption has no L2 test (a check-pass case with the build's own torch on a cell turned to dirt)
- [ ] Falling non-natural blocks (anvil, concrete powder) above a cleared cell fall into the box (not broken; untested)
- [ ] `workerOpensDoors` took 301 ticks once in 16 measured runs (156 otherwise): slowdown is not only 100-tick back-offs

## From l4flake2-r1
- [ ] Shared "kill villagers and wait until gone" helper for client tests; WorkerClientTests:122 and LumberClientTests:109/:174 kill villagers right before closing without waiting (the mixin covers it; this is cleanup)

## From M10-r1/r2
- [ ] No test isolates a COLLECT interrupted without a trip (the `before != COLLECT` restart path)
- [ ] clearStrayFarmland discards every item entity; javadoc and TESTING say crop items only
- [ ] workerOpensDoors doesn't log its walk time (near misses invisible); it flaked once at 456 vs 400 in the M20 builder's run
- [ ] The original storageFullStopsHarvest flake's cause is unconfirmed (not seen in ~40 runs since)

## From M11-r1
- [ ] T-L2-10(d) deferred: no L2 test for a villager 81 blocks (or at the box corner 84.9) from the Heart not eating; the census is `world.VillageCensus` over `ClaimGeometry` (L1-tested)
- [ ] T-L2-2 (`noFoodAllHungryNoDeaths`) only jumps dinner to dinner and never crosses dawn; M12's dawn wages need the plan's version (each round also crosses 23980)
- [ ] `sum(deaths.cause.minecraft:starve) == 0` in `starter` can never fail (villagers take no hunger damage); the L2 full-health check is the real guard
- [ ] `starter` workers sometimes die at night (run with 2 deaths, re-hired); the lumberjack's `no_work` on many days is the grove being felled on day 1 (saplings regrow slowly)
- [ ] The site ramp (`StarterActions.ramp`, `core/sim/RampProfile`) is 9 blocks wide plus up to 12 more while it still differs from the land by more than 1: a `max_deviation` above 8 leaves a larger step at the ring (the cone is floor +- k)
- [ ] `LeafEscape` is not a general unstick: it only frees a worker whose four sides at feet and head height are all blocked and at least one is natural leaves (M11 r2)

## From M16 (builder notes)
- [ ] A hidden miner's hitbox still catches the crosshair at the bottom of the shaft (placing or breaking rails there while a miner is down); fix with a `Villager.isPickable` mixin if players complain (the hold spot is the deepest cell, so the entrance and the marker stay free)
- [ ] The wooden pickaxe mines iron and lapis (vanilla's "wood cannot mine iron" is not modelled; it uses the stone table, only slower); redstone/lapis counts (4) are planner choices
- [ ] "Walk to the stonecutter first when more than 40 blocks from the shaft" (planner row 7) is tested at L1 only; the 32-wide yard cannot host a Storage 35 blocks from a shaft
- [ ] Lightning at an open vertical shaft can turn the hidden miner into a witch (vanilla, `Villager.thunderHit`); the conversion handler restores the witch's flags and M7 fires the record, the miner is lost
- [ ] Mod uninstalled while a miner is down leaves a hidden villager: `/data merge entity <uuid> {NoAI:0b,Invulnerable:0b,Silent:0b}` and `/effect clear` (Invisible is not saved, so it shows again by itself after a reload)
- [x] Heart snapshot crashed on any registered outdoor site (`BuildingRequirements.of(MINESHAFT)` in `HeartFacts`)
  - Fixed in M16: `DetailKind.NONE` for non-room buildings; covered by `minerStopsWhenShaftInvalid`.

## From M20-r1..r4
- [ ] checkPassLeavesWaterloggedPlayerBlocks stocks exactly one house of materials, so on old code it fails via "needs planks" rather than at the chest check; add a spare stack
- [ ] "Needs materials" fallback text has no test
- [ ] Falling non-natural blocks (anvil, concrete powder) above a cleared cell are untested
- [ ] BuildSystem.refresh returns early with no builds, so it never releases orphaned reservations (defensive)
- [ ] Known gap (documented): player-placed dirt/stone/pumpkins/melons outside rooms look natural and can be cleared

## From M16-r1
- [ ] A miner stuck hidden (no free cell to come up) has job status SITE_UNREACHABLE, but the Heart row shows "Away (mining)" (`HeartFacts` checks `isAway` first), not "Can't reach the Mineshaft"
- [ ] No committed test releases the Heart while a hidden miner is unloaded (the verifier's probe passed)
- [ ] `PriorFlags.invisible` records a potion's Invisible flag; if the effect ends underground the miner comes up invisible until the next effect change or reload (cosmetic)
- [ ] A hidden miner that dies (`/kill`, void) loses its pending haul (release drops it, death does not)
- [ ] The once-seen stray item in `minerHaulsFortyCobblestone` is still unexplained (0 of 8 in M16-r1); keep the diagnostic

## From M15-r1
- [x] (M14) "needs a Town" never fires for a worker that reached level 2 through a tier-up with 300 XP banked (XP clamps at 300, so no threshold is crossed again; the gold bar shows it)
- [ ] (M14: capped lines now have their own 3-per-tick budget, still dropped beyond it) `LevelUpFeedback.onCapped` lines beyond the 3-per-tick budget are dropped, not counted in the "and N more" summary
- [ ] `ironAxeOutFellsStoneSideBySide` clears its upper platforms only on success; a failed run leaves glass, dark oaks and villagers above its slot
- [ ] T-L2-11 starts the cure by reflection (`ZombieVillager.startConverting`); the public path (Weakness + golden apple via `mobInteract`) would survive a rename
- [ ] M16's stray item in `minerHaulsFortyCobblestone` seen again once (a stone_pickaxe at age 0, tick 11007) in an M15-r1 mutated run unrelated to mining

- [x] (M15 r1 fix) side-by-side cleanup in finally for assertion failures. [ ] Timeout cleanup and a public cure path for T-L2-11 are still open

## From M21
- [x] (done in M18 step 6: `PatrolPoints.register(Defences::patrolPoints)`, T-L2-17 `guardPatrolsLampPost`) **BLOCKING for M18 (guards): register the defence patrol points.** M18 step 6 must add `dev.villageheart.defence.Defences::patrolPoints` (a `List<BlockPos>` for the claimed village: finished Lamp Posts and Watchtowers, one walkable cell each) as a source of its `PatrolPoints.of(server)`. M21 could not do it (M18 not merged); until then guards do not patrol at defences. M21's T-L2-7 asserts the M21 side only
- [x] (done in M18, human decision 2026-11-09: path tweak `WalkNodeEvaluatorMixin`, `GateTraffic`, `GateKeeper`; tests in `GateGameTests`) Villagers cannot open fence gates (vanilla `InteractWithDoor` handles doors only): a wall ring with only gates cuts workers off; a later milestone could add gate opening to villager pathing
- [ ] Two builders working on two touching defence builds at once are untested (T-L2-9 runs three touching walls with the instant builder only)
- [ ] Walls are level at the start's height (no terrain following); a hilly village needs several segments. A `heights` list in `BlueprintParams` would allow a sloped wall
- [ ] The lamp test is time-warped (the day time is set per sample), not a real night of 11 000 ticks; the live spawner is not exercised (needs a player; random)
- [ ] The Watchtower platform centre cell (above the ladder hole) is ANY, not cleared: a natural block there (leaf) would stay in the rail


## From M17 (builder notes)
- [x] **Before v1:** a hidden hunter in the open keeps an invisible hitbox that can catch a player's crosshair (placing or breaking blocks next to the ground marker while a hunter is out); fix with a `Villager.isPickable` mixin (client side, guessing from the synced flags). Raised from the miner note: the hunter hides where players walk, the miner at the bottom of a pit **Gone with the Hunter (#61).**
- [ ] `DepositTrip` walks with `WalkTo` (range 48) and the Storage may be anywhere in the claim: a hunter that comes back 46 blocks out from a far Storage reports "Storage unreachable" and waits; give `DepositTrip` a walk-via-the-job-block step for all away jobs
- [x] Infinity bows are not modelled (an arrow is taken anyway); the crossbow counts as a bow; spears, the mace and the trident are not hunter weapons **Gone with the Hunter (#61).**
- [ ] The biome weights are read at the marker and 8 points 12 blocks away; a sample in an unloaded chunk is skipped and a partial result is not cached (the yield of a trip after a restart can differ from the one before it if a sample chunk is unloaded)
- [x] "Hunting Ground inside a house reads valid after a restart until re-scan" (M5): a hunter can go out to such a ground in the first re-check cycle after a restart (one trip at most); still open **Gone with the Hunter (#61).**
- [x] `farHunterWalksViaLodge` forces two chunks outside the structure and unforces them at its end; a failed run leaves them forced (harmless, they are 10 blocks from the yard) **Gone with the Hunter (#61).**
- [x] A hunter that arrives with a weapon that is unreadable for a moment (chest scan missing) does not go out and walks back to its table; the next plan decides again (not tested) **Gone with the Hunter (#61).**

## From M17-r1 (orchestrator, at merge)
- [x] Hunter awards no XP: M17 was built before M15 merged. Wire `WorkXp.award(v, GAME_HUNTED, 1)` per completed trip, with a GameTest (sent to the M17 builder)
- [ ] Hidden away villagers stay solid for every walker; consider making away villagers non-colliding (would replace the narrow touch rule)
- [ ] `MineTestSupport.clearHigh` spills chest contents into the world; emptying chests first would explain and close the M16 stray-pickaxe clue
- [ ] `touchesAwayVillager` also matches away miners (harmless today)

## From M26 plan (orchestrator)
- [ ] Village-logic tick timer double-counts nested sections (e.g. `BuildSystem.tick` inside `tickAll`) and misses work outside sections (`AwayTrips.processLoaded`, `LevelUpFeedback.flush`, event handlers). M26 step plans an outermost-only timer plus a JFR cross-check
- [x] (M17-xp) `farHunterWalksViaLodge` timed out at tick 2602 of 2600 under heavy machine load (another agent's GameTests running at the same time); M9 `sixOaksTwoDays` replant flaked again in the same window. Check the margin when the machine is quiet **Gone with the Hunter (#61).**

## From M21-r1
- [ ] No test with two builders on two touching defence builds (risk: slowness/stale stand ring, not safety)
- [ ] Watchtower rail centre cell is ANY: a natural block (e.g. leaf) left there can block climbing out of the ladder hole. Clear it or document it
- [ ] `walled_section` screenshot: the line action-bar text is still fading in (cosmetic)

## From M12 (builder notes)
- [ ] **No `GatedWork` wrapper** (plan 3.2 #7): a striker stops through M11's per-job speed-0 handling (planner rows and `WorkSpeed`), which every current job already honours; `core.worker.WorkGate.mayWork` exists and `StrikersProduceNothingTest` pins speed 0 for every `JobType`. A wrapper around `JobBehaviours.work` would also stop the idle walk-back of a hungry or unpaid lumberjack/farmer (M11 r2 legs), so it was left out. M13+ jobs must read `needs.speed()` themselves (or call `WorkGate.mayWork`).
- [ ] `NeedsOverride.forceDefaultNeeds` keeps its name (plan: `forceFedAndHoused`) to keep M11's tests untouched; its Javadoc says `paid` is never forced
- [ ] `frozenWhileHeartUnloaded` has no workers in the far village (building one 100 000 blocks away is heavy): it proves `lastWageDay` and the dawn counter do not move while unloaded and that exactly one run happens on load, not that a treasury figure stays put
- [ ] `threeWorkersTwoEmeraldsOneStrikes` uses two farmers and one lumberjack (C, the striker, is the only chopper, so any fallen log is C's; no per-villager log watcher exists) and watches the working day's first 2 500 ticks, not all 11 000
- [ ] A hungry creative client does not see inventory changes made while the Heart menu is open (a menu with no slots): `Treasury.refreshInventory` re-sends the inventory menu after a deposit or withdraw, but other server-side changes still wait for the screen to close
- [ ] Deposit all removes emeralds before the treasury write (the count is unknown before); a failed write puts them back. Nothing can fail between them today (one thread), so this is not exercised
- [ ] The `WageStats` test listener is a single slot (`toDawn` replaces any other listener); other tests count dawns with `VillageDawn.register("test:...")`
- [ ] The WAKE-phase stroll (vanilla `VillageBoundRandomStroll`) drifts workers 40+ blocks from their workplace every morning; a stroll around HOME or the job block would keep them near (M11 r4)
- [ ] `FarmJob.setAllCellsTakenForTest` is a test switch inside the production planner; prefer seeding real claims (M11 r4)
- [ ] The WAKE-phase stroll (vanilla `VillageBoundRandomStroll`) drifts workers 40+ blocks from their workplace every morning; a stroll around HOME or the job block would keep them near (M11 r4)
- [ ] `FarmJob.setAllCellsTakenForTest` is a test switch inside the production planner; prefer seeding real claims (M11 r4)

## From M12-r2
- [ ] Withdraw: give the emeralds before `changed()` (hardening; `changed()` cannot realistically throw today)
- [ ] `writeAndSettle` saves the payroll before the treasury: if the treasury write itself throws while strikers are settled, they end up paid with nothing taken

## From backlog-2-r2
- [ ] Iron golems and wandering traders standing in a doorway still jam a worker until it gives up (only `Villager` is nudged); leashed villagers and passengers are re-nudged with no effect
- [ ] Step-aside target (`LandRandomPos.getPosAway`, 4 blocks) has no reachability check (fenced villagers stay inside, since they cannot open gates)

## From backlog-2-r3
- [ ] `WalkTo.lastPath` is not cleared on `retarget()` or arrival: a walker whose navigation is idle reads the cells ahead of a stale path until it plans again (a stray nudge of a plain villager at most)

## From tool-speed-r1
- [ ] `ToolAllocation` ranks tools by enum order: gold ranks below iron although gold is now the fastest (but 32 durability) — decide the ranking rule
- [ ] A miner underground during the mod update keeps progress on the old 2500-unit scale (one longer haul; harmless)
- [ ] `minerComesUpAtDayEnd` second assertion is consistently 19 ticks off against a ±20 bound (pre-existing)
- [ ] `AwayCheckTest` renamed hunter-vs-miner test: `at3000` inputs identical to `at2980` (redundant case)
- [ ] `NO_TOOL_SPEED` (0.5) not rescaled: a future optional-tool job would work at 0.25× stone instead of 0.4×

## From M19a (builder)
- [ ] Out of scope by plan: copper or better tools (M19), shovels/spears, bows (string), a crafting-table station or held-item animation, repairing tools, XP for crafting, a Heart UI for craft times
- [ ] M26 tuning: `SELF_TOOL_TICKS` (wooden 2400, stone 4800) and `GEAR_MIN_DURABILITY`; in a dense forest a lumberjack spends about 45 % of its time on axes (plan 3.7)
- [ ] Wooden pickaxes mine iron (M16 rule as built): self-made wooden pickaxes make this common (plan risk 6)
- [ ] L3 by hand when M11's `starter` scenario exists: `starter` + Mine with a miner and no tools, 10 oak logs in Storage, 5 days; report `work.<job>.tools_made.<tier>` per day (expected wooden day 1, stone from day 2)
- [ ] M19 r3 note: the census uses lead 0 whatever `SmithService` says (the plan's 3.8 #4 gives the smith's lead when one serves); M19 passes its lead when it registers the service
- [ ] `ToolAllocation` still ranks by tier enum order (gold below iron); unchanged here, see the tool-speed item above
## From M19-r3
- [ ] `GolemBuilds.refund` removes the build record before the 36 ingots and the pumpkin are placed; with no Storage and the Smithy chunk unloaded they are logged as "left behind" (M19-r2 item 2). Note: on a claim release every refund-pending record goes with the claim anyway
- [ ] `SmithJob.withdraw`: the leftover of `Stockpiles.deposit(level, at, rest)` is not checked; `keepOrDrop` it (M19-r2 item 3; practically unreachable)
- [ ] `SelfCraftJob` (M19a) ignores the `addItem` leftover when the finished tool, the craft leftovers or a short fetch go to the worker after a full Storage (about lines 386, 419, 516, 528): keep the leftover or drop it at the worker
## From M11-r5
- [x] (done on branch `sim-area`: Heart-centred square + follow tickets around hired workers, `work.workers.max_heart_distance < 150` asserted; 8/8 `starter 10` green, and green at a ±3 square too) (high, before `starter` is reused) `starter` still flakes ~1 in 4: the sim forces +-6 chunks around the village START chunk, and a farmer fleeing a zombie at night ended 111 blocks from the Heart at x 752 (just past the east edge) and froze (`not_ticking` 530). Centre the forced area on the Heart with ~8 chunks, or let the fixture pull back a worker whose chunk stops ticking (logged), or treat `not_ticking > 0` as an invalid run
- [ ] `FarmJob`: the "Ticks of ripe crops ..." Javadoc sits above `allCellsTaken` instead of `STALL_TICKS_DEFAULT`

## From M12 (builder notes)
- [ ] **No `GatedWork` wrapper** (plan 3.2 #7): a striker stops through M11's per-job speed-0 handling (planner rows and `WorkSpeed`), which every current job already honours; `core.worker.WorkGate.mayWork` exists and `StrikersProduceNothingTest` pins speed 0 for every `JobType`. A wrapper around `JobBehaviours.work` would also stop the idle walk-back of a hungry or unpaid lumberjack/farmer (M11 r2 legs), so it was left out. M13+ jobs must read `needs.speed()` themselves (or call `WorkGate.mayWork`).
- [ ] `NeedsOverride.forceDefaultNeeds` keeps its name (plan: `forceFedAndHoused`) to keep M11's tests untouched; its Javadoc says `paid` is never forced
- [ ] `frozenWhileHeartUnloaded` has no workers in the far village (building one 100 000 blocks away is heavy): it proves `lastWageDay` and the dawn counter do not move while unloaded and that exactly one run happens on load, not that a treasury figure stays put
- [ ] `threeWorkersTwoEmeraldsOneStrikes` uses two farmers and one lumberjack (C, the striker, is the only chopper, so any fallen log is C's; no per-villager log watcher exists) and watches the working day's first 2 500 ticks, not all 11 000
- [ ] A hungry creative client does not see inventory changes made while the Heart menu is open (a menu with no slots): `Treasury.refreshInventory` re-sends the inventory menu after a deposit or withdraw, but other server-side changes still wait for the screen to close
- [ ] Deposit all removes emeralds before the treasury write (the count is unknown before); a failed write puts them back. Nothing can fail between them today (one thread), so this is not exercised
- [ ] The `WageStats` test listener is a single slot (`toDawn` replaces any other listener); other tests count dawns with `VillageDawn.register("test:...")`

## From M13 (builder notes)
- [ ] Cook: `KitchenSystem` drops a heat bank only when the smoker block is gone or the village has no Kitchen at all; a bank whose Kitchen was removed while another stands stays (harmless, one int)
- [ ] Cook: `JobBehaviours.keep` is by item, so a renamed beef in the cook's pockets is counted with the plain beef of the batch (a player would have to hand it to the cook)
- [x] (M13-r1 fix: L2 `hungryCookIsSlower`, red when hunger is dropped; see M13-r2) Cook: hunger pace (x0.5) is proven by L1 `CookPaceTest` and the `data.needs()` pass-through only; no L2 test drives a hungry cook's gaps
- [ ] Cook: T-L2-6 and T-L2-7 differ from the plan (no dinner, runtime reset instead of entity reload), see the plan's section 8
- [ ] No "baseline more than 50 commits old" warning in `simulate.sh`; only the scenario-hash guard
- [ ] (reviewer tip, M19a-r1) a lumberjack whose axe is only WORN could defer its replacement craft to the afternoon (after LUMBER_LAST_FELL) instead of losing a morning

## From M19a-r2
- [ ] Under heavy CPU load (load ~14) the first L4 client-test world can stall at "Preparing spawn area" until "Timeout loading world"; passed on rerun. Longer world-load timeout, or one full verify.sh at a time across worktrees

## From M14
- [ ] The Town goals have no L2 test that reaches Town through real guards and a 32-emerald dawn (T-L1-3 covers the rule, T-L2-5 the treasury number); `/villageheart tier set` is still missing
- [x] L3 metrics `village.tier` (0 hamlet, 1 village, 2 town) and `tier.fed_streak`, plus `tier.name` / `tier.fed_streak` on each day of the report and the summary table
  - **Fixed (backlog-small).** `DayMetrics.TierDay` is filled by `SimMetricsCollector` from the live tier and fed-days streak. `ScenarioFilesTest.reportCarriesVillageTierAndFedStreak` round-trips a Village day with streak 4 and evaluates both metrics. Old reports without the object read hamlet / 0.
- [ ] The L4 test cannot assert the drawn goal rows (the layout recorder is private to `HeartScreen`): it checks the snapshot, `assertClean` and the screenshot
- [ ] `VillageCodecs.RAW` is at 15 of 16 fields (M13 `smoker_heat` takes the last one); M18's `guard_shifts` must split it with `Codec.mapPair` keeping keys flat

## From M14-r1
- [ ] `TierFacts.inputs` guard count (`jobId == guard`) is not exercised by any test (every L2 test has 0 guards; L1 feeds the number in). M18 (guards) should add an L2 or glue check that 2 hired guards meet the Town guard goal
- [ ] Make the verifier's Mine probe permanent: a Hamlet Mine + Mineshaft (MineTestSupport) turns VALID after the real dawn tier-up (the roadmap's literal Mine wording; T-L2-1 uses a Builder's Hut). Probe source: Mine/Mineshaft built at Hamlet, `setTier(VILLAGE)` + `Buildings.requestAll`, both VALID within `bound(1, 2)`; it passed
- [ ] "Needs a Town" lines beyond 3 per tick are dropped with no "and N more" summary (`LevelUpFeedback.claimCapped`); fine at today's village sizes
- [x] The L3 report has no tier field: the `starter` run's tier (Hamlet, 2 workers < 3) can only be read from the absence of `[tiers]` log lines
  - **Fixed (backlog-small).** See the `village.tier` / `tier.fed_streak` item above.
- [x] `treasury_overview.png` has a vanilla "New Recipe(s) Unlocked" toast over the Stockpile/Ranks tabs; client tests could clear toasts before screenshots
  - **Fixed (backlog-small).** Gametest mixin `ScreenshotToastClear` clears the toast manager on the client thread at the head of every `takeScreenshot`. `toastsClearedBeforeScreenshot` is red while a toast survives the shot. After: Stockpile and Ranks are visible on `treasury_overview` / `treasury_villagers`.

## From M13-r1
- [ ] A cook that dies or is fired mid-batch loses what it carries (villagers don't drop inventory)
- [ ] Cook reservations stay held while the cook is unloaded (dinner can't see that food meanwhile)
- [ ] After a crash, cook inventory and heat bank can disagree by one unit
- [ ] Heat banks of smokers in no Kitchen are kept (not tied to a specific Kitchen)
- [ ] `completeUnit` ignores the `addItem` remainder when putting inputs back
- [ ] Cook keep rules count renamed stacks with plain ones
- [ ] M13 plan T-L2-10 (c) full Storage and (d) invalid Kitchen were never built
- [x] (orchestrator: verify.sh now runs L4 under `flock /tmp/villageheart-l4.lock`, one client at a time per machine) PRIORITY (infra): L4 "Timeout loading world" under load 10-14 (5/5 failures for the M13-r1 verifier) — raise the client world-load timeout or serialize full verify.sh runs across worktrees

## From M18-r1
- [ ] `GateKeeper` is a `VillageSystem`, so it only ticks while a village is claimed. A fence gate that a worker opened stays open if the Heart is removed meanwhile. Fix: close the ledger's gates on unclaim, or tick the keeper without a village
- [ ] Gate "reload" is proven only with `GateKeeper.forgetAgesForTests` and the L1 `GateLedgerTest` codec. No L2 does a real save/reload of `villageheart_gates` while a gate is open
- [ ] Two gate cases have no test: the keeper closing an open gate when a zombie comes near while a worker passes (the hostile branch of `GateRules.shouldClose`, at L2), and a zombie failing to walk through a gate that a worker holds open
- [ ] Static per-guard maps are never cleared: `GuardRuntime.STATES` (no `forget` on fire or unload), `GateKeeper.OPENED_AT` and `GuardSystem.BEDS` survive `SERVER_STOPPING` and a singleplayer world switch. This leaks memory and leaves stale trip/claim state for a re-hired guard
- [ ] `ShiftBalancer` min-move rule: when the night guard dies, the one remaining (unpinned) day guard stays on DAY and nobody guards at night, because 1 against 0 counts as balanced. Consider: an empty night shift takes an unpinned day guard
- [ ] A freshly hired and pinned guard can start in the wrong activity for up to 20 ticks. `GuardBrain.install` picks the activity before `withGuardPin` runs (trace: a DAY-pinned guard in `[core, rest]` at time 2000)
- [ ] `VillageCodecs.RAW` is now at 16 of 16 fields (M14 `tier_progress` + M18 `guard_shifts`). M13's `smoker_heat` must do the `Codec.mapPair` split: keep the keys flat and test that a pre-split save decodes. This replaces the "From M14" line that put the split on M18
- [ ] (carried from M14-r1) No test exercises the guard count in `TierFacts.inputs`. With M18 merged, an L2 can hire 2 guards and check the Town guard goal
- [ ] `self_craft_lifecycle_game_tests_craft_pauses_overnight_and_survives_reload` failed once in 3 L2 runs during M18-r1 ("progress after the evening: 4004.0", bound >= 4100). Nothing in M18 touches the self-craft path by inspection, so check it on dev for a timing flake
- [ ] `JobSiteReservations.evictHomeClaimants` scans the villagers within 64 blocks of every held Barracks bed on every reservation pass. Fine at v1 sizes; batch per Barracks if beds grow
## From M18-r2
- [ ] A guard that falls back below half health still counts as engaged, so `GatePaths.mayPass` ignores the hostile near a wall gate and `GateKeeper` holds the gate open for it. A wounded guard outside the wall can lead the zombie chasing it through the gate. Fix: a retreating guard does not count as engaged for gates. Add an L2 with a guard outside the ring and a healthy ally inside
- [ ] `GuardAlarm.refresh` keeps the alarm up while any in-claim hostile targets a villager. A zombie outside a wall, but inside the claim, keeps every guard on duty and walking toward an unreachable `spot` all night. Consider: only a hostile with a path to a villager, or a cap on the hold
- [ ] Sim `hire ... replace` re-hires a dead guard at once, mid-fight. In `defended` failure mode A, four fresh guards were fed in one by one and slain or zombified. Consider waiting until the alarm ends or dawn, as a player would
- [ ] `guard_on_duty.png` shows the sleeping night guard from the foot of the bed (robe and apron only). A side view, or a camera at the bed's side, would read better
## From M22-r1
- [ ] Merchant strike gate: `WorkGate.mayWork` in `MerchantJob.tick` is untested alone (speed 0 masks it), yet it is the only guard for a pending sale held after a SHORT/STOPPED attempt; add a test where a pending unit is held when a strike starts
- [ ] The per-stall cap (`SalesLedger.byStall`, the fire/re-hire exploit) is tested at L1 only; add an L2 case: a capped merchant is fired and another villager is hired at the same stall the same day
- [ ] Stockpile tab draws "for sale" counts in green even with no merchant ("No merchant: nothing is sold" above green counts); grey them when `merchants == 0`
- [x] "Market: sold 1 emeralds today": singular/plural
  - **Fixed (backlog-small).** `MarketTexts` picks "1 emerald" and "N emeralds" for the Stockpile line and for `/villageheart market status`. `MarketTextsTest` is red on the old "1 emeralds" string.
  - **Fixed everywhere (backlog-small r1).** `core/Plural` builds "1 emerald" / "N emeralds" / "1 merchant" and every emerald count (Overview treasury and wages, the treasury-short alert, treasury chat and commands, market) passes it as one `%s`. `PluralTest` is red on any lang text with a fixed noun after `%s`. Not covered: "Paid %s striking workers".
- [ ] The "Up to N for sale above the reserve" tooltip is never captured in a screenshot
- [ ] Load flake candidate (not M22): `sim_action_game_tests_forced_chunk_grows_without_player` timed out waiting for the forced chunk to be entity-ticking (tick 2202 of 2200, load ~8 on 4 cores); passed alone and in the next full run

## From M22-r2
- [ ] `VillageSavedData.setMarket`'s `setDirty()` is untested: with it removed, `ledgerSurvivesReload` and `reserveSettingsOnTheScreen` still pass, because each sale's `Treasury.deposit` dirties the same saved data. Add an L2 case that reloads right after a `SetReserves` with no sale after it (e.g. at night)
- [ ] The market can sell cook inputs above the reserve (coal, wheat, potato, logs) that no cook has reserved yet; only active reservations and the reserves protect them. Consider the cook's planned demand in `Surplus` (M26 tuning)
- [ ] `CookGameTests.restartMidBatchResumes` drops only the runtime state; `smoker_heat` is never read back from disk at L2 (L1 `VillageStateSmokerHeatTest` only). Add a `VillageTestSupport.reload(server)` assertion on the bank mid-batch
- [x] Load flake candidate (not M22): `hunter_game_tests_two_hunters_one_ground` "both hunters are out took 970 ticks, bound 450" once (load 8; the second hunter was SITE_UNREACHABLE at +460 and went out on the 600-tick retry); passed alone twice and in two full runs
  - **Fixed (backlog-small).** A walk that gives up while another villager is in the way is a jam, not a missing ground, so it does not wait `HUNTER_RETRY_TICKS` (600). The higher id steps aside after 30 ticks. `jamIsNotAnUnreachableGround` is red on the old SITE_UNREACHABLE report. `twoHuntersOneGround` passed 8 of 8 with the 450 bound unchanged.

## From M13-r2
- [ ] `strikingCookMakesNothing` (and any test asserting a sampler list in a `thenExecute` followed by more steps): when the list assertion fails, `GameTestSequence` carries on and a later step's message is logged ("first item after the pay ... 1200"), hiding the real finding. Stop with the list's message (e.g. `h.fail` and return, or guard the follow-up steps)
- [ ] `hungryCookIsSlower` shows hunger only in product with the unhoused factor (0.5 x 0.75 = gap 333; red at 167 when hunger is dropped). Add a housed hungry cook: gap 250 +- 1
- [ ] `starter` (no cook) failed "logs rise every day" on day 10 once during the M13 builder's baseline re-capture; not reproduced in M13-r2's `starter 10`. Track with the dev sim flakes
- [ ] `cook_at_smoker.png` framing: camera too high (half the frame is ceiling) and the cook hides half the smoker; aim from the side so the lit front and the cook are both in frame
- [ ] `VillageCodecs.RAW` is now 16 of 16 fields (M13 `smoker_heat` last): the next top-level village key must split the codec (see "From M14")

## Flakes on dev (orchestrator, 2026-11-09, from the M22 builder's runs) — next free slot: a flake-fix agent
- [x] (flake-fix: WalkTo 0.1 dead band in SelfCraftJob, see TESTING) `self_craft_lifecycle_game_tests_craft_pauses_overnight_and_survives_reload`: progress 4003-4004 vs bound 4100 (also seen by the M18 verifier).
- [x] (flake-fix: regrown saplings, random_tick_speed 0) `level_game_tests_iron_axe_out_fells_stone_side_by_side`: "axe wear 112 but 110 logs felled".
- [x] (flake-fix: test owns the clock) `tier_game_tests_village_goals_tier_up_at_dawn`: "Expected one dinner to be 1: was 2".
- [x] (flake-fix: WorldLoadTimeoutFix mixin, 1200 -> 6000 ticks; not reproducible here, so unproven by a run) L4 "Timeout loading world" still seen at load 10 despite the flock (other Gradle jobs compete).
Fix root causes; never loosen a bound without a written reason.
- [x] (flake-fix) `sim_action_game_tests_forced_chunk_grows_without_player` timed out at tick 2202 of 2200: async chunk promotion, now pre-generated.
- [x] (flake-fix 2) `WalkTo` arrival tolerance removed at the root; all callers audited.
- [x] `hunter_game_tests_two_hunters_one_ground` took 970 ticks vs bound 450 at load 8 (M22 review); not reproduced in 6 loaded runs and 2 full runs. Likely mechanism: the second hunter stalls behind the first at the ground (`WalkTo` stall rule -> UNREACHABLE -> `unreachableAt` retry delay), costing one retry of about 500 ticks. If it recurs, the test's +460 diagnostics line shows decisions and positions.
  - **Fixed (backlog-small).** Confirmed: `WALK_STALL_TICKS` is 200 and `HUNTER_RETRY_TICKS` is 600, which is the 970-tick total. See the M22-r2 item. The bound was not loosened.

## From M18 round 3
- [ ] A retreating guard still counts as engaged for gates (r2 note): it may lead the zombie through a gate. Fix: not engaged while `GuardCombat.retreating`.
- [ ] Guard ration withdrawal is remote (no walk to Storage); a walk would be more honest, and would need a trip state like the gear trip.
- [ ] A zombie outside the wall but inside the claim keeps the alarm up all night (r2 note).
- [ ] The `SERVER_STOPPING`/`SERVER_STARTING` listeners of `GuardAlarm` have no GameTest (only `reset()` does).
- [ ] Duel intent: with a better sword than wood (stone or iron) a level-1 guard should beat one zombie with at least 50 % of its max health; add a test when guards get better swords by default.
## Post-v1 idea (human, 2026-11-10): guard roles for big "castle" villages
- With 20+ guards per shift, guards need roles, not one shared patrol loop: **gate guards** (stand at a gate post), **wall/tower posts** (stand on a Watchtower or wall walk), **inside rovers**, and **patrol routes the player sets** (e.g. a Patrol Marker item placed in order, or a route on the Heart screen). Possibly squads with a leader.
- v1 keeps M18 as built: every on-duty guard walks the shared loop (Heart, door points, Lamp Posts, Watchtowers) and the alarm gathers them.
- Note (human): the start should be hard and the player should help defend; players often sleep through nights, so sieges/raids (M25) matter for the daytime threat.

## From M18 close-out (for M26)
- [x] (m26-prep: death log, hire counts and hostile origins in every sim report; answers in `docs/reviews/m26-prep-findings.md`: walled losses = unhired villagers in the old village outside the ring plus a wall_ring bug (wall and gate a one-block step on higher ground, fixed); no re-hire = village wiped out by vanilla's zombie siege, `no_free_villager`) Sims: log every villager death (who, what killed it, inside or outside the wall, day and tick). Then find out why `defended_walled` loses 1 to 3 villagers a run while the zombies are placed outside the wall (zombies through the gate, workers outside, natural spawns, fire?). Also find out why `defended` run 4 hired no replacement guard from day 7 to day 10 (employed stayed 2, duty_samples 0).
- [ ] Balance target (M26): `defended` and `defended_walled` pass their unchanged assertions (deaths.mobs <= 1, kills >= 15) once tools, armour, golems, walls and lights exist.

## From m26-prep (builder, 2026-11-11; details in docs/reviews/m26-prep-findings.md)
- [ ] **(M25)** Vanilla `VillageSiege` (20 zombies at day time 18000 on a 1-in-10 roll, about 32 blocks from a player in a village) runs inside a claimed village: in 10 `defended` runs it caused 28 of 49 deaths directly (4 more by villagers it converted) and wiped out three villages; the one siege-free run passed. Decide: replace it inside a claim with M25's sieges, or turn it off for the L3 `defended` scenarios and test sieges in their own scenario
- [ ] (M26 scenario) `defended_walled` spawns its scripted zombies 12-20 blocks from the Heart, which is in the old village outside the ring: the wall protects only the hired workers, the unhired villagers outside die, and after the wall fix the guards inside kill almost nothing (0-1 a run). Place the threat around the site, or ring the old village, or house everyone inside
- [ ] (M26 harness) Standing re-hires fill slots in scenario order (farmer, lumberjack, guard): after a bad night the first free villager becomes the farmer. A player would re-arm the guard first
- [ ] (sim) Deaths outside the claim radius are not logged: a census drop with no Deaths row (`defended_walled` round 1 run 3: population -2, one row) is a villager that left the radius or died outside it
- [ ] (sim) Natural hostile spawns other than sieges were 0 within the claim radius on every night of 20 runs (mob cap filled by cave mobs and persistent scripted zombies?). Unchecked; `defended` measures the scripted threat plus sieges, not ordinary night spawns
- [ ] **T-L2-46** `golemNotPulledDuringRaid` waits until M19 is merged. There is no `SmithyRepairGoal` on this branch, so the test is not written.

## From M25 (step 19)
- [x] Guards chase the tracked raid's raiders past the claim edge. Shipped in M25 step 19 after seed-1 raids stopped (`Balance.GUARD_RAID_CHASE`, 32 blocks: 16 left raiders vanilla still counts). A path that stops at the wall walks to the nearest gate first. A chase that is still changing blocks keeps the 200-tick give-up from firing on that walk.
- [ ] A creeper answer (archers). Guards and golems ignore creepers; the lure budget and the repair loop are what M25 ships (plan risk 4).
- [ ] Worker celebrations when a raid or a siege ends. Sheltered workers get no celebration in v1.
- [ ] `defences adopt` for walls a player built before M25. A hand-built wall has no hit points.
- [ ] A stone-brick wall upgrade. The builder does not change a wall's block.
- [ ] Guards repairing walls. Repair stays the builder's job, from Storage.

## From M26 (builder)
- `full` 30 days: 5 villagers died of `in_wall` (suffocation, no attacker) on days 6, 17, 19 (two), 23, with the Builder and births active. Not investigated: likely babies born, or villagers pushed, into a wall block; needs a repro. Population still grew 12 to 20.
- A striking miner re-tries to descend about 450 times a day (`work.miner.descents` and `miner.aborted` in the H1 and baseline `full` runs after day 13). Harmless for the budget (village_ms stayed under 0.2) but wasteful: it should stay at its door while on strike.
- Under load these M25 and older GameTests fail in a full `verify.sh` and pass when run alone: `siege_lure_game_tests_zombie_behind_closed_wall_breaks` (first damage after 2400-2700 ticks, limit 2000), `siege_lure_game_tests_trench_in_front_of_wall`, `siege_game_tests_ravager_breaks_wall_in_two_hits`, `stuck_raider_game_tests_walking_raider_is_never_removed`, `gate_game_tests_mobs_still_cannot_pass_the_gate`, `smith_game_tests_two_lumberjacks_two_smiths_share_acamp`.
