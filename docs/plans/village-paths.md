# Village paths and destinations

## Goal

Hired villagers walk to a **destination** (`kind` + position) until they arrive. They prefer estimated village paths and stairs when they are not in a fight, but grass is still allowed. Guards on **patrol / on duty** take the **fastest** route, with **no 40-second walk cap**. Off duty they walk like the others. If a hired villager is truly stuck, owner, stewards, and residents get a chat line, the walker keeps trying, and the Villagers tab still shows they cannot reach the place.

## Decisions

- Destinations are data (`kind` + position), not a hardcoded list of places. New places later are a new kind.
- Hired villagers only. Unhired vanilla walk is unchanged.
- Path estimate: a cell is on an estimated path if it is in `villageheart:preferred_path`, or it is stairs, or it sits in a **ribbon** 1–3 blocks wide and at least **10** long whose top block is not `villageheart:natural_ground` (grass, dirt, sand, farmland, snow, stone, and similar). Preference is a cheaper path cost, never a hard rail. No path in the village means they walk as they do now, with no bonus.
- **Drop `WALK_TOTAL_TICKS` (800 / ~40s) for every hired walk, including guards.** Stall with no 1-block move (`WALK_STALL_TICKS` 200) means stuck: chat to owner, stewards, and residents (same flood cap as level-up: a few names, then “and N more”), then **keep trying**. Heart tab still uses Can’t reach storage / site.
- **Guards:** melee chase stays on `GuardCombat`. **On patrol / on duty** (patrol point, alarm gather): fastest path, no ribbon bias, no 40s cap. **Off duty** (home, bed, off shift): same destination walker as other hired villagers.
- Guide: new Hamlet step after Storage, **“Lay a path between buildings.”** Checks off when two valid buildings share one estimated path. Latched. No later nag.
- No client screenshot. GameTests and unit tests only.

## Out of scope

- Unhired villagers, creeper fights, rewriting fight-pathing for guards vs mobs, a Heart UI to paint roads, datapack docs as a player feature, requiring a path, nagging when a third building is off the road.
- A village that never lays a path is unchanged except the Guide step stays undone.

## Steps

1. **Ribbon and tags in `core/`.** Grid in, path cells out. Cobble 10×1 through grass is a path; 8 long is not; 4-wide plaza is not; grass is not.
   Test: `src/test/java/dev/villageheart/core/path/PathRibbonTest.java`
   Command: `export JAVA_HOME=$HOME/.jdk25 && ./gradlew --no-daemon test --tests 'dev.villageheart.core.path.PathRibbonTest'`

2. **Destinations.** A destination is kind + pos. Walk prefers path cells and stairs, still reaches on grass, no total time cap. A moving walk at 800 ticks is not unreachable. Stall then stuck. On-duty guard ignores ribbon cost; off-duty guard uses it.
   Test: `src/test/java/dev/villageheart/core/path/DestinationWalkTest.java`
   Command: `./gradlew --no-daemon test --tests 'dev.villageheart.core.path.DestinationWalkTest'`

3. **Glue: hired `WalkTo` uses that walker; waypoints if the goal is past 48 blocks.** Heart unreachable statuses unchanged.
   Test: `src/gametest/java/dev/villageheart/gametest/VillagePathGameTests.java` — takes the dirt path and stairs when a grass cut exists; still arrives with no path; a guard on patrol still arrives after 40s if the walk is long.
   Command: `scripts/verify.sh --fast`

4. **Stuck chat** (resident+), keep retrying.
   Test: same `VillagePathGameTests` with the chat sink, plus flood “and N more”.
   Command: `scripts/verify.sh --fast`

5. **Guide task** after Storage, two buildings linked, latched.
   Test: `GuideBookTest` + GameTest that a 10-block ribbon between house and storage checks it off.
   Command: `./gradlew --no-daemon test --tests 'dev.villageheart.core.guide.GuideBookTest'` then `scripts/verify.sh --fast`

6. **Docs:** `CHANGELOG.md` under Unreleased, `docs/DESIGN.md`, `docs/PLAYER_GUIDE.md` (walk, stuck line, Guide step).
   Then `scripts/verify.sh --fast` until it exits 0.

## Risks

- **Saves:** no new `VillageState` keys if the path map is live-only. Guide uses string ids; insert `lay_path` after Storage in `GuideTask` (book order). Do not persist `GuideTask` ordinals.
- **Timeouts:** job GameTests that relied on `WALK_TOTAL_TICKS` 800 to mark unreachable will fail; fix the walker, not by skipping those tests. Stall still exists.
- **Hired-only malus:** path cost must not change zombies, unhired villagers, or animals. Patrol must not pick up the path malus; off-duty guards must.
- Old villages with no roads keep walking; they just get no bonus. Guide step stays undone until they lay 10 blocks between two buildings.
