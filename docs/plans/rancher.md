# Plan: Rancher (replaces the Hunter) + open job sites

Issue #61. Approved by Kees on 2026-12-11.

## Goal
The Hunter is gone. In its place is the **Rancher**, who works from a **Barn** with fenced **pens** around it. You can watch them breed every pair each morning, cull adults back down to the pen's limit, shear sheep and pick up eggs. Separately, job buildings and Storage no longer need to be fully enclosed: a barn with big open doors or a fenced camp now registers.

## Decisions
1. **The Hunter is removed completely:** Hunting Lodge, Hunting Flag, away trips, weapon and arrow rules, biome meat tables, guide steps, both blueprints (`hunting_lodge`, `hunting_grove`), sim actions and tests.
2. **Rancher** (Village tier) works from a **Barn**. Its job block is a new **Feed Trough** block (new art, like the Chopping Block), one worker per trough. The Barn needs at least 1 Feed Trough and a chest. The marker recipe is a Blank Marker with hay bales in the corners and leads on the edges.
3. **Pens:** you craft a **Pen marker** and put it on a pen's fence (an outdoor site). It links to the nearest Barn. A pen is the ground area closed in by fences, fence gates, walls or solid blocks at least 2 high, with **no gaps**, up to 256 floor blocks. The marker turns red with a reason: *Not fenced in*, *Mixed animals: cows and sheep*, *Needs at least 2 animals*, *No Barn nearby*. Each pen holds **one kind only: cow, sheep, pig or chicken**, and the player puts the first 2 in.
4. **Pen routine (every morning, per pen):**
   - The limit is the pen size: 1 animal per 4 floor blocks, at most 12, never below 2. Babies count toward the limit.
   - **Breed first.** At the start of each work day, the rancher feeds every adult that can breed, in pairs, whatever the limit. One odd adult left over just waits. Babies need one full day to grow (vanilla), so yesterday's babies are adults this morning.
   - **Then cull.** Once every pair in that pen has been fed and the babies are born, the rancher culls **adults only** until the pen is back at its limit. Babies are never culled.
   - Example: a pen with a limit of 8 holds 8 cows. In the morning the 8 breed and 4 calves are born, making 12. The rancher then culls 4 adults, leaving 4 cows and 4 calves. Next morning the calves are grown, the 8 breed again, and the cycle repeats.
   - A pen never drops below 2 animals.
   - Feeding happens once a morning per pen. Culling happens the same morning, right after that pen's breeding is done.
5. **Feed** comes from Storage with **no reserve**: wheat for cows and sheep; carrots, potatoes or beetroot for pigs; wheat, beetroot, melon or pumpkin seeds for chickens. With nothing to feed them, the pen does not breed (but culling still runs). Status: *Needs feed*.
6. **Culling needs an axe or a sword** from the Barn chest. It wears like the Hunter's weapon did, and the Blacksmith and self-crafting make a stone sword first, as they did for the Hunter (owner decision 2026-11-11, stone before iron). Without one, the rancher still feeds, shears and collects but does not cull. Status: *Needs axe or sword*. The rancher culls with real hits (arm swing, vanilla damage and death), and drops are vanilla (raw meat, leather, wool, feathers). The rancher picks them up and takes them to Storage, and the Cook cooks the meat.
7. **Shearing** uses shears from the Barn chest (they wear out). Without shears, the sheep keep their wool. **Eggs** laid in chicken pens are picked up. No milking.
8. **Open job sites:** Farmhouse, Lumber Camp, Kitchen, Builder's Hut, Mine, Barn, Market, Smithy **and Storage** may be open. Only **House and Barracks** must stay fully enclosed (unchanged rule, DESIGN 3.2).
   - The marker goes on any wall, post or fence. No door is needed.
   - The site is the roofed part around the marker, plus any part without a roof that walls or fences close in. Gaps up to **3 blocks** wide (`Balance`) are treated as closed.
   - An outside area that runs off (the yard beyond open barn doors) simply isn't part of the site.
   - A job block with nothing around it fails with *Needs walls, fences or a roof around it*.
   - Minimum floor area, required contents and the not-shared rule stay as they are. Any building that is valid today stays valid.
9. **Old worlds:** a hired Hunter, including one away on a trip (hidden: Invisible, Invulnerable, Silent, NoAI), comes back visible and normal at its spot and loses the job. It stays in the village and can be hired as a Rancher. Lodge and Flag markers disappear (unknown blocks load as air) and their building records are dropped. Fletching tables stay as plain vanilla blocks.
10. Creepers, raids, guards and sheltering are unchanged. Shelter stays in House beds. The rancher never touches animals outside a linked pen.

## Out of scope
- Milking, goats, rabbits, mooshrooms, horses.
- The rancher building fences or pens itself. The player builds them. No Builder blueprint for Barn or Pen in this feature.
- A "keep N" setting per pen (the limit comes only from pen size).
- Wild animals outside pens.
- A village that never builds a Barn: no meat except what the player brings in. Nothing else changes for it.

## Steps
Each step ends green on `scripts/verify.sh --fast`.

1. **Hunter removal + old saves.** Delete the hunt rules (`core/hunt/`) and glue (`worker/hunt/`, away-trip hunter paths in `worker/job/`). Retire `HUNTER`, `HUNTING_LODGE` and `HUNTING_GROUND` without shifting any ordinal another save or packet relies on (check every `ordinal()` and enum codec), and append the new values (`RANCHER`, `BARN`, `PEN`). Old hunter records load as jobless, and a hidden away-hunter is restored to a normal villager.
   - Tests: `LegacySaveTest` (unit, `src/test/`), `RancherGameTests.oldHunterBecomesJobless`.
2. **Open sites (core).** Add `OpenSiteScanner` in `core/room/` (pure, `BlockView`).
   - Unit tests in `OpenSiteScannerTest`: barn with open doors valid; fenced camp with a 3-wide gate valid; 4-wide gap invalid; lone job block invalid with the reason; House and Barracks still need full enclosure; every room that passes in `RoomScannerTest` still passes the open scan.
   - Wire it into `BuildingValidator` for the open building types. GameTest: `BuildingGameTests.openLumberCampRegisters`.
3. **Barn, Feed Trough, Pen marker.** Blocks, items, recipes, loot, lang, textures and models. Add `PenRules` in `core/ranch/`: area, limit, mixed kinds, at least 2 animals, linking to the nearest Barn.
   - Tests: `PenRulesTest` (unit), `RancherGameTests.penMarkerReasons`.
4. **Rancher work.** Morning breed-then-cull routine, shear, eggs, pick-up, deposit, statuses, XP units and every number in `Balance`. Decisions (who to feed, who to cull, what to do next) go in `core/ranch/RancherPlanner`.
   - Unit tests in `RancherPlannerTest`: all pairs bred before any cull; culls adults only; babies count toward the limit; never below 2; odd adult left unbred; no feed means no breeding but culling still runs; no weapon means no cull.
   - GameTests: `breedsAllPairsInTheMorning`, `cullsAdultsAfterBreedingLeavesBabies`, `noWeaponNoCull`, `shearsSheepWithShears`, `picksUpEggs`.
5. **Smith, self-craft, guide, Heart screen, sim.** The smith and self-craft serve the rancher's weapon instead of the hunter's. Guide chapter: Barn marker, Barn, Pen marker, hire a rancher. The `full` and `full_raids` sim scenarios build a Barn with a cow pen instead of the lodge.
   - Tests: `GuideBookTest`, `SmithGameTests` (rancher sword), sim `full` (CI).
6. **Visual.** A client test with a Barn with open doors, a Feed Trough, a cow pen with a green Pen marker, and the rancher at work. It replaces `HunterClientTests`.
   - Screenshot stem `rancher_barn_pens`, key `-Dvillageheart.l4.only=rancher`.

Docs: CHANGELOG `## Unreleased`; DESIGN 3.2, 3.3, 3.4, 5.4 (rewritten as Rancher), 9; PLAYER_GUIDE; CODEMAP row.

## Risks
- **Saves:** retired enum values stay in place, new ones are appended, and new `VillageState` keys go in RAW_B, flat and optional. An old world with a Hunter away on a trip must come back with a visible, vulnerable villager. A unit test plus a GameTest prove it.
- **Removed blocks:** old Lodge and Flag marker blocks load as air (expected Minecraft behaviour). Their saved building records are dropped on load without errors.
- **Open-site rule:** a looser check must not invalidate a building that is valid today, and must not let House or Barracks pass open. The existing room tests are the guard. Other code that reads a building's room cells (container guard, shelter, job-block reservation) must work with the open site's cells.
- **Balance:** no feed reserve means cows and sheep compete with bread for wheat. The `full` 30-day economy sim may shift, and its bounds may need a look (`docs/M26-bounds.md`).
- Closes Hunter issues #23, #39 and #40.
