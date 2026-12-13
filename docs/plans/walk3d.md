# Plan: villagers walk on a real 3D map (#79), plus the builder strips wood

Approved by Kees, 2026-12-13. Evidence: #67 (comments), the saved-world walk log from #77 / PR #78.

## Goal

Villagers plan every walk on a 3D map of every spot they can stand on: inside rooms, on decks and under them, through doors, up
ladders, over bridges. A walk is planned all the way to its target, so villagers get where they are going, stop getting stuck, and go to
bed at night. The builder can also strip logs and wood for a plan.

## Why (the root cause)

The current walk map (`core/walk/WalkMap`, glue `worker/walk/MapColumns`) holds one height per column: the top block. It cannot see
inside or under anything. A door sits under a wall or roof, so the map never knows where any entrance is. A walk into a building ends at
the nearest visible column, often outside the back wall or below a floor. Minecraft's short-range walker then fails and walks to the closest
reachable point: under the floor, at or into the water. The "short walk, so DIRECT" rule and the walks that never give up then loop
forever. On Kees's world, over 2 days, 34% of walks arrived, 6–7 of 12 workers spent every night under the Storage deck, and 5 villagers
were seen in water.

## Decisions (Kees)

- **Replace** the column map with a 3D walk map. One map per dimension, shared by all villagers, built only from Minecraft's block rules
  (collision shapes, block types, fluids). Nothing in the code is specific to any world.
- **Costs:** a connected road always wins, however far (road and bridge 1, ground `WALK_GROUND_COST`, water `WALK_WATER_COST`, climbing
  `WALK_CLIMB_COST`, as now). With no road, the shortest dry way. Water only when there is no dry way. A built block a villager stands on
  is road, as now (`villageheart:natural_ground` / `villageheart:preferred_path` tags keep their meaning), and bridges count as road.
- **New:** villagers climb ladders, vines and scaffolding.
- **Unchanged:** wooden doors and fence gates are opened, iron doors and trapdoors are not. No walking off a drop of 2 blocks or more
  (`PATH_MAX_DROP`). Guards on patrol or alarm take the shortest dry way (ground priced like road). Miners' trips down the shaft and their
  tunnels work as now. Unhired villagers keep vanilla walking.
- **No safety net:** a walk to Storage, home, the bell or the tool chest still never gives up (`keepTrying`).
- **Not saved:** the map is built as chunks load (a budget per tick), updated from the block-change hook (`ServerLevelWalkMapMixin`) plus
  a slow sweep, and dropped on unload. No save keys, no enum changes.
- **Jar first:** a draft PR with the `playtest` label as soon as `./gradlew --no-daemon build -x test` passes. Tests follow on the same
  branch. The PR merges when `verify` is green; then a stable release.
- **Builder strips wood:** when a plan needs a stripped log or stripped wood and Storage has the unstripped block, the builder's craft
  chain may strip it at the hut's crafting table: 1 log → 1 stripped log, 1 wood → 1 stripped wood, any wood type, 40 work units like a
  craft, no axe needed. Stripped wood can also come from 4 stripped logs (the vanilla recipe).
- **Fixed means**, on a 5-day run of Kees's world with the #77 tooling:
  - nobody out of bed at the night checks;
  - at least 95% of walks arrive, out of those that do not end "released" or "cut short" (a job cancelling its own walk or the day
    ending);
  - no water track samples during walks whose dry route exists;
  - median detour no worse than today's 2.04.

## Out of scope

A give-up rule for stuck walks. Any on-screen debug view. The miners' tunnels. Boats. The Nether and the End beyond what already works.
New player-facing UI (this change is rules-only, so there is no client screenshot).

## Steps

1. **Map rules, pure core** (`core/walk3d/` or a rework of `core/walk/`, no Minecraft imports). A cell model: which cells a villager
   (0.6 wide, 1.95 tall) can stand in, its floor height (slabs, stairs, carpets) and kind (road, ground, water, door, gate, ladder), and the
   moves between cells: walk, step up 1 (stairs, slab, full block with jump), step down at most 1, door, gate, climb (ladder, vine,
   scaffolding), swim. Read through an interface that gives a block's collision shape height and type, so tests use fake grids.
   Unit tests, written first: a door under a roof, a deck over a drop with room underneath (both levels standable, and linked only where a
   real connection exists), a basement, a ladder up to a loft, a fence too tall to step over, a 2-block drop not walkable, water, an open
   window not a door. `./gradlew --no-daemon test`
2. **Planner, pure core.** A* over the 3D cells with the costs above. Long routes are planned coarse first across chunk-sized regions,
   then in detail, within the per-tick plan budget (`WALK_PLANS_PER_TICK`). Frequent routes may be cached and dropped when a block on them
   changes. Unit tests: a road wins over a far shorter dry way; a bridge beats swimming; the route goes in through the door, not the
   window; the loft up the ladder is reached; for a target on a deck the route ends on the deck, not under it. A `perf`-tagged test on a
   made-up village three times the size of the default claim: time per route and memory per chunk, with limits.
3. **Glue.** Build the map from loaded chunk sections a little at a time; update the cells around a changed block from the block-change
   hook and the sweep; drop pieces on unload. Rewire `WalkTo` to follow the planned route all the way to the target: the "end on the
   nearest surface column" step and the "short flat distance, hand it to Minecraft" shortcut both go. Minecraft's own walker does only
   step-by-step movement along route nodes, opens doors on the way (the PATH memory, as now), and climbs. Keep the jam rules. Remove code
   the new map makes dead.
4. **Builder strips wood.** Extend the build craft chain (`CraftChain`, `CraftBook`, `CraftOrders`, `BuildCrafting`) with strip steps as
   decided above. A unit test that fails today: a plan needing `stripped_oak_log` with only `oak_log` in Storage gets a craft chain; the
   same for stripped wood.
5. **In-world tests** (`*GameTests`, generic builds, each failing on today's code): a Storage on a deck over a slope with its door round
   the side; a basement; a two-storey house with stairs; a ladder up to a loft; a lake with a bridge versus swimming; a lumber camp on a
   shore. `JAVA_TOOL_OPTIONS=-Dfabric-api.gametest.filter=walk3d ./gradlew --no-daemon runGameTest`
6. **Nothing else breaks:** all existing walking tests, `scripts/verify.sh --fast`, and a seeded simulation
   (`DEBBIE_JOB_MAX_MIN=0 debbie-run scripts/simulate.sh full 3`). A test whose time bound has to be re-measured is not weakened; the
   commit says why.
7. **Benchmark on Kees's world:**
   `DEBBIE_JOB_MAX_MIN=0 ~/.local/bin/debbie-run scripts/simulate.sh --world "/home/keesbryant/vh-playtest-worlds/village-multyplayer/Village multyplayer" 5`
   must meet "Fixed means". The world is never copied into the repo.
8. **Docs:** rewrite the walking bullets in `docs/DESIGN.md` §4, the walking paragraph in `docs/PLAYER_GUIDE.md`, the builder crafting
   lines for stripping, and a `CHANGELOG.md` line under `## Unreleased`.

## Risks

- **Speed** with many villagers on a 4-core server: the per-tick budget, the coarse-then-detailed planning and the perf test guard it.
- **Climbing:** vanilla movement has to actually follow ladder nodes; a GameTest proves it.
- **Existing walking GameTests** may need their bounds re-measured (never weakened without a reason in the commit).
- **Saves:** none affected (the map is not saved; no save keys; no enum changes).
- **Order:** built on the #77 branch (PR #78); #78 merges first, then this branch is brought up to date with `main`.
