# Lively villagers: town meeting, own walking lines, small touches

Approved by Kees, 2026-12-17, as one PR. Issues #92 (meeting), #93 (walking lanes), #94 (liveliness). Kees's hard rule: **do not regress the village pathfinding**; it should only feel less robotic and more alive.

## Goal

At the bell meeting villagers arrive on the route planner as now, then mill about with Minecraft's own meeting behaviour: wander near the bell, walk up to another villager, face them and chat, wander again. On a road every hired walker keeps to its own line across the road's width, drifting gently, so walkers going the same way are not nose to tail on one block. And four small touches: per-villager walk speed, heads turning to passers-by, an occasional greeting stop, fidgeting when idle at the workstation.

## Decisions

### Part A: town meeting (#92)
- **Arriving is unchanged.** `MeetAtBell` still walks each villager on the route planner to its own spot round the bell (`MeetingSpots`).
- **Within `Balance.MEET_RADIUS` (8) blocks of the bell** the villager mills about with vanilla's meeting behaviours: socialising (`SocializeAtBell`: walk up to a nearby villager, face it), strolling near the bell, looking at and interacting with the player (`SetLookAndInteract`, `ShowTradesToPlayer`), vanilla villager ambient sounds.
- **The stroll stays near the bell:** stroll targets are open cells within `MEET_RADIUS` of the bell (from the walk map, e.g. `MeetingSpots` cells, else vanilla land positions clamped to the radius), walked by Minecraft's own walker with the hired rules. A villager farther than `MEET_RADIUS` from the bell is walked back on the route planner (`MeetAtBell`).
- **Left out of vanilla's meeting package:** `TradeWithVillager` (villagers throwing food to each other: it would move goods out of workers' cargo slots before the deposit), `GiveGiftToHero`, and vanilla's own `StrollAroundPoi` with its 40-block range and `SetWalkTargetFromBlockMemory` (replaced by the bounded stroll and `MeetAtBell`).
- Unchanged: who attends, 9000–11000, the deposit trip at the meeting (`DepositTrip` keeps priority), a sleeper stays in bed, guards on duty do not attend, the Heart's "Meeting" status.

### Part B: every walker on its own line (#93)
- **Keep right (`WALK_LANE_COST`, `roomOnTheRight`) is replaced** by each walker's own line: on a level step onto a road or bridge cell, the cell's position across the way (cells of the same kind and height to its left and right, counted up to a small cap) is compared with the walker's preferred position, a fraction 0..1 of the width fixed by the walker's seed (`WalkCosts.forWalker`) and re-drawn per 16×16 square (so the line drifts gently along a long road). Being off that line costs a few tenths of a road step (`Balance.WALK_LANE_COST`, keep it small).
- The extra stays tiny beside `WALK_GROUND_COST`: a road that connects still always beats ground; a way one wide, doorways, gates, stairs and ladders are walked exactly as now (they have one position across); no new drops, water or cave use.
- Head-on walkers rely on the existing `Passing` step-aside and narrow-stretch rules, unchanged.
- Guards on patrol/alarm: unchanged (no lane, no preference). Unhired villagers: unchanged.

### Part C: livelier villagers (#94)
- **Walk speed:** each hired villager's walk speed is the base `WalkTo` speed times a factor in [1 − `WALK_SPEED_SPREAD`, 1 + `WALK_SPEED_SPREAD`] (spread 0.08), fixed by its UUID. Work paces are unchanged (builder 3.5 s per block etc.). Guards in combat are unchanged.
- **Look at passers-by:** while on a walk, the head turns toward a villager or player within 6 blocks (the body keeps following the path); a job's own look target (a chest, a crop, the workstation) still wins when the job sets one.
- **Greeting:** when two hired villagers both on a `WalkTo` pass within 3 blocks, with chance `GREET_CHANCE` (0.25) per encounter, both stop for `GREET_TICKS` (40–60), face each other, play the vanilla villager ambient sound, then walk on. At most once per `GREET_COOLDOWN` (2400 ticks, 2 minutes) per villager. Never: in SHELTER, PANIC, raid or hide activities; when either is a guard; while either is stepping aside or waiting at a narrow stretch (`Passing`); while either is backing up or stalled. The greeting pause does not count for the stall, hop or jam clocks (`WalkClock`, `WalkTo`), and never sends the stuck chat.
- **Fidget:** a villager standing idle at its workstation (the job's idle stand: farmer at the Farmhouse, cook idle, builder idle, others where the job has an idle stand; and the RAIN wait at the workstation) every `FIDGET_MIN`–`FIDGET_MAX` ticks (120–300) either looks at a random nearby spot, or steps to a free cell within 2 blocks of its stand and back. Only when the job has nothing to do; it never delays work.
- All numbers in `core/Balance.java`. Rules (spot picking, radius checks, lane preference, speed factor, greet decision, fidget timing) in `core/` with no Minecraft imports.

## Out of scope
- Unhired villagers, strikers, `ClaimStroll` wandering, guards' patrol and combat movement.
- Meeting times, attendance rules, deposit rules.
- New animations, models or sounds (vanilla sounds only).
- Any other walking price (ground, water, cave, climb, vary).

## Steps

Each step: failing test first, then code. `export JAVA_HOME=$HOME/.jdk25`.

1. **Meeting rules (core).** `core/worker/MeetingMingle` (or similar): close enough to mill about / too far and walked back; pick a stroll cell within `MEET_RADIUS`. Unit test `MeetingMingleTest`. Run: `./gradlew --no-daemon test --tests '*MeetingMingleTest'`.
2. **Meeting glue.** MEET activity in `WorkerBrain` + `MeetAtBell`. GameTest `meeting_villagers_mingle`: 4 hired workers at a bell for 600 ticks of MEET; each moves ≥ 3 blocks after arriving, all stay within `MEET_RADIUS` of the bell, cargo is unchanged, at least one pair stands facing each other within 2.5 blocks at some tick. Existing meeting GameTests (own spot round the bell) still pass.
3. **Lane rule (core).** Replace keep-right in `RoutePlanner`/`WalkCosts`. `RoutePlannerTest`: on a 5-wide road 5 walkers with different seeds use ≥ 3 distinct lines over the middle stretch; one seed gives the same route every time; a road still beats a ground shortcut; a 1-wide bridge is still used; route length ≤ 5% over the no-lane route. Replace the keep-right tests, saying why in the commit. Run: `./gradlew --no-daemon test --tests '*RoutePlannerTest'`.
4. **Walking GameTests unchanged.** All existing walking GameTests (VillageWalk, Worker) pass, apart from keep-right ones replaced in step 3.
5. **Speed factor, greet, fidget rules (core).** Unit tests: speed factor deterministic per id and within the spread; greet chance, cooldown and every "never" case; fidget timing. E.g. `LivelyRulesTest`.
6. **Liveliness glue.** GameTests: with `GREET_CHANCE` forced to 1, two walkers heading toward each other stop, face each other, and both still arrive with no stuck chat; two villagers with different speed factors walk the same 30-block road and arrive at different ticks; a walker passing a standing villager turns its head toward it.
7. **No-regression simulation.** Run the layer 3 simulation on `origin/main` and on this branch (`DEBBIE_JOB_MAX_MIN=0 ~/.local/bin/debbie-run scripts/simulate.sh <scenario> [days]`, same scenario and days). The branch has no more stuck chats and its average walk time is not more than 5% worse.
8. **Screenshots.** Client tests with `takeScreenshot`: `meeting_mingle` (key `-Dvillageheart.l4.only=meeting`), `walk_lanes` (key `lanes`: 3 villagers on a wide road, spread across it), `greet_pass` (key `greet`). Each key has a branch in `VillageHeartClientTests.runTest` that runs only that test and returns.
9. **Docs.** `CHANGELOG.md` under `## Unreleased`; `docs/DESIGN.md` (bell meeting, keep right → own line, walking speed, greeting, fidget) and `docs/PLAYER_GUIDE.md`; `docs/CODEMAP.md` for new classes.

## Risks
- **Pathfinding regression** (Kees's top concern): the lane change touches `RoutePlanner` costs. Mitigation: tiny lane price, the step 3 tests, all existing walk tests, the step 7 simulation comparison.
- More head-on encounters on wide roads, so more `Passing` step-asides; measured by step 7.
- Timing-sensitive GameTests (#60) may shift with varied speeds or greetings: tests that need exact timing set the speed factor to 1 / greet chance to 0 for their villagers; never loosen a test's limits.
- More villagers moving near the bell means more bumping; the jam rules handle it.
- Saves: nothing new is saved (speed and lane come from the UUID; greet cooldown and fidget timers are runtime only). No enum changes.
