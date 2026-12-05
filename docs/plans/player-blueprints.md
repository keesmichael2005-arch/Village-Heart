# Player blueprints

This is its own feature, not 1.0.7. Stock plans, the sandbox, the hologram, and the book art travel together.

**Goal.** The stock blueprints are gone. Owner and Steward build their own plans in a shared creative sandbox from the Builder’s Table, save them by name into the Blueprint Book (up to 100), and place them as a see-through hologram of the real blocks. The builder copies only those blocks. After it finishes, you still mark the room yourself.

**Decisions**
- Every stock plan is removed from the book and the table (houses, job cottages, farm plot, walls, gate, lamp, watchtower). A new village starts with an empty book.
- No house type, no markers, no furniture unless you built it in the sandbox. You place markers in the world after the builder is done.
- One sandbox per village, entered only from that village’s Builder’s Table, Owner and Steward only. Everyone shares the same sandbox. Creative, fly, every placeable block, no mobs. 32×32 grass floor, 50 blocks tall, barriers around it.
- Unchanged grass is not in the plan. A grass cell you replace with a block is in the plan. Air is never in the plan. Item frames, mobs, and other non-blocks are never in the plan. Chests and such are empty.
- Save asks for a name. Max 100 plans per village. Save or Delete/Reset clears the sandbox. Edit loads that plan back onto the grass.
- Leaving the game in the sandbox keeps it like any world; you come back through the table.
- Walls are stamps you place next to each other. No stretch.
- Placement: hologram follows the look until you click to lock; arrow keys nudge one block (up = away, down = toward you, left/right sideways); sneak-use rotates; a second click confirms. Invalid sites stay visible but cannot confirm.
- While you are in the sandbox, the overworld is ordinary unloaded chunks. If someone else is still in the village, it keeps running.
- The Blueprint Book gets a real item texture (it is missing `items/blueprint_book.json` today).
- Custom stamps are not village “walls” for siege recording, lamp patrols, or builder wall-repair. They are blocks. Repair and raids keep working only on what those systems already know how to record.
- Tests may keep a hidden fixture plan so GameTests still have a house. Players never see it. An in-progress stock build on an old save can finish from that hidden text; you cannot start a new stock plan.

**Out of scope**
- Stretch-to-length walls, copying a build from the overworld, auto markers, filling interiors for you, a freeze of the village beyond vanilla unload, more than one sandbox per village.

**Steps**
1. Capture and catalog in core: only placed blocks, skip default grass, name + max 100, old-save list on `VillageState` RAW_B. Test: `PlayerBlueprintCaptureTest` — `./gradlew --no-daemon test --tests dev.villageheart.core.blueprint.PlayerBlueprintCaptureTest`
2. Site check and build steps use touched cells only (no air clear, no hollow box). Test: `PlayerBlueprintSiteTest` — same Gradle `--tests` for that class.
3. Hide stock plans from the catalog; book and table list village plans only. Test: `BlueprintCatalogTest` updated — `./gradlew --no-daemon test --tests dev.villageheart.core.blueprint.BlueprintCatalogTest`
4. Sandbox dimension, table Enter / Save / Edit / Reset, persist, 100 cap. GameTest: `SandboxGameTests` — `./gradlew --no-daemon gametest --tests dev.villageheart.gametest.SandboxGameTests`
5. Hologram (translucent real blocks) + lock + arrows + sneak rotate + confirm. Client: `BuildClientTests` screenshot stems `blueprint_hologram`, `blueprint_hologram_red`; `-Dvillageheart.l4.only=hologram`
6. Book item model/texture. Client stem `blueprint_book_item`; `-Dvillageheart.l4.only=book`
7. Sandbox screenshot stems `sandbox_empty`, `sandbox_build`; table stems `builders_table_create`; `-Dvillageheart.l4.only=sandbox`
8. Guide lines that name Small House / green dust; DESIGN, PLAYER_GUIDE, CHANGELOG Unreleased.

**Risks**
- Old villages lose the stock catalog; pending `small_house` jobs need the hidden resolver or they throw.
- No air means a hollow house does not clear trees or dirt inside the walls; you must place a floor if you want the grass gone.
- Defence, patrol lamps, and wall repair do not attach to custom stamps.
- `VillageState` new keys must be flat optional on RAW_B.

Playtest note (owner, 2026-12-06): skip GameTests and the client screenshot suite for this pass. Kees will playtest in Minecraft. Keep existing unit tests compiling. Hidden fixture plans may stay for tests that still need a house.
