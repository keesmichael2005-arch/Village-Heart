# Village walking (rebuild)

Approved by Kees, 2026-12-07. Replaces the 1.0.9 grid planner and the 1.0.10 road rule.

## Goal

A hired villager walking to a task plans one route across the whole village over a live map of the ground. They stay on roads and bridges whenever a road connects, however much longer, keep out of water and caves, and if they get stuck they back up and plan again instead of standing at a wall.

## Decisions

- **Who.** Hired villagers on task walks: job targets, Storage (deposit trips), the tool chest, the bell meeting, home to bed, and the morning walk to the job block (`GoToJobBlock`). Wandering (`ClaimStroll`), strikers, idle villagers and unhired villagers stay vanilla.
- **Guards.** Patrol and alarm walks use the same map but take the shortest dry way, not roads (ground costs the same as road for them; water still dear). Combat chase (`GuardCombat`) is unchanged.
- **The map.** One entry per block column: the walk height and the kind of ground. Built in 16×16 chunk pieces where villagers walk, dropped when the chunk unloads. Not saved. A block change re-reads that one column; a slow sweep (a few hundred columns per tick) catches anything missed. No claim radius is assumed (village-reach can come later unchanged).
- **Kinds of ground.**
  - Road: any built block you can stand on that is not natural terrain, in any mix (cobble, stone bricks, planks, slabs, stairs, concrete, dirt path, `villageheart:preferred_path`). Also a natural-looking block (gravel, sand, plain stone, dirt, coarse dirt, …) that differs from the most common top block in the 9×9 around it.
  - Bridge: any built block with water or a drop under it. Counts as road.
  - Ground: natural terrain.
  - Water: only when there is no dry way.
  - Closed: leaves, logs, walls, roofs (a step up of more than 1 block), drops of 2 or more (the 1.0.7 rule, `PathDrop`, stays), lava.
- **Route rule.** Each step has a price: road, path, stairs, bridge 1; ground `Balance.WALK_GROUND_COST`, set high enough that a connecting road always wins, however long; water far higher than ground; a small extra price per block climbed. The planner (A*) takes the cheapest route. The route stays on the surface, so it never goes through caves. A goal below the surface (the mine) is reached by Minecraft's walker from the nearest surface point.
- **Buildings.** A building is a closed shape on the map. The route ends just outside the door; Minecraft's own walker does the last few blocks inside.
- **Walking.** The route is cut into hops of about 10 blocks. Each hop is walked by Minecraft's walker with the hired rules: water dear, no 2-block drops, fence gates opened like doors.
- **Stuck and backtracking.** A failed hop marks that spot blocked for a few minutes and the route is planned again from where they stand. With no route forward, or when they are underground, they walk back along the trail they came by (the last ~64 blocks) to the last spot on the map, then plan again. If nothing works: today's stuck chat line and "can't reach" status stay, and they keep trying. A job target is still given up after a stall (the lumberjack picks another tree). No total walk time limit.
- **Performance.** At most 2 route plans per tick over all villagers. No log lines from the walker or the map. Speed is checked by `perfTest` and by `RoutePlannerTest`.
- **Old system removed:** the road ribbon (`PathRibbon`), the road rule (`RoadRoute`, `VillageRoutes`), the old path cost (`PathCost`, `DestinationWalk`) and the `[route]` log lines. The Guide's "lay a path" step reads the new map.
- **Rules only.** No client screenshot.

## Out of scope

- Unhired villagers, strikers, wandering.
- Guard fighting and chasing.
- Village-reach (the claim growing with buildings).
- Painting or marking roads by hand.
- Routes inside multi-storey buildings beyond the last hop.
- Keeping chunks loaded. Unloaded columns count as ordinary ground.
- A village with no roads still works: the shortest dry way.

## Delivery order (Kees, 2026-12-07)

Code first, then a playtest jar (1.0.11) as soon as it compiles and packages, with no test run before the jar. Tests and a green verify follow on the same branch while Kees plays.

## Steps

1. **Ground kinds** (core, pure Java). Gravel strip through grass is road; gravel beach is ground; mixed cobble/planks/slabs is road; built block over water is a bridge; leaves and roofs are closed.
   Test: `GroundClassTest`. Command: `./gradlew --no-daemon test --tests 'dev.villageheart.core.walk.GroundClassTest'`
2. **The map in chunk pieces** (core). A piece is built, one column is updated, a piece is dropped, an unloaded column counts as ground.
   Test: `WalkMapTest`. Command: `./gradlew --no-daemon test --tests 'dev.villageheart.core.walk.WalkMapTest'`
3. **The route planner** (core). Hill, river, bridge 40 blocks off the straight line: it crosses on the bridge. A road 5× longer still wins. No road: shortest dry way. Water only when nothing dry exists. A blocked spot: the route goes round. The route ends at the door. Never underground. With the ground price turned down to 5, a road 10× longer loses and one 3× longer wins. A full plan across a 300×300 map stays under a set time.
   Test: `RoutePlannerTest`. Command: `./gradlew --no-daemon test --tests 'dev.villageheart.core.walk.RoutePlannerTest'`
4. **The walker** (glue): `WalkTo` rebuilt on the map, with hops, re-planning and the backtrack trail.
   Tests in `VillageWalkGameTests`: `lumberjackTakesTheBridgeDownTheHill` (hill, river, a bridge off the line, a cave on the direct line: never in water, never below the surface, arrives, comes back the same way); `walkerBacksOutOfACave`; `blockedHopPlansAgain`; `longRoadStillTaken`.
   Command: `scripts/verify.sh --fast`
5. **The map stays current** on block changes and chunk loads; a road placed now is used on the next walk. `perfTest` still passes.
   Test: `VillageWalkGameTests.newRoadUsedNextWalk`. Command: `scripts/verify.sh --fast`
6. **Guards on patrol** use the map, shortest dry way.
   Test: `VillageWalkGameTests.guardPatrolCrossesByBridge`. Command: `scripts/verify.sh --fast`
7. **Remove the old code.** Guide "lay a path" uses the new map. The existing lake-route GameTest (`WorkerGameTests`, `workers_route_lake`) moves to the new map, not deleted.
   Tests: `GuideBookTest`, then `scripts/verify.sh --fast`.
8. **Docs.** `CHANGELOG.md` under Unreleased, `docs/DESIGN.md`, `docs/PLAYER_GUIDE.md`.

## Risks

- **Saves:** nothing new is saved; the map is live only. Old villages load unchanged.
- **Enums:** no saved enum changes; the new ground kinds are never saved.
- **Existing behaviour:** the door-jam rule, the idle-villager step-aside, fence gates and the drop ban stay. Every existing walking GameTest must still pass unchanged.
- **The mine:** a goal below the surface must stay reachable; the miner tests cover it.
- **Test size:** the hill and river scene is a large GameTest area, built in code, not from a saved structure.
- **Branch:** `feat/village-walking` from `release/1.0.10`. The PR into `dev` also carries the 1.0.9 and 1.0.10 work, because `dev` does not have it yet.
