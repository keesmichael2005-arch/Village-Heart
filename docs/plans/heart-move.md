# Move the Village Heart (#146)

Approved by Kees, 2026-12-20.

## Goal

An Owner or Steward presses **Move the Heart** on the Heart screen. The Heart becomes a **Packed Village Heart** item in their inventory, and the village keeps running. Placing it near a bell inside the current claim puts the village there, with jobs, levels, tier, ranks, treasury and buildings all kept.

## Decisions (Kees, 2026-12-20)

- **How:** a button on the Heart screen. The block becomes a Packed Heart item in the player's inventory; if the inventory is full, it drops at their feet. Placing it again restores the village there.
- **Who:** Owner and Stewards. Anyone else sees the button greyed out, and hovering it says why. Only the Owner can still release the village.
- **Where:** within 16 blocks of a bell (`ClaimRules.MAX_BELL_DISTANCE`), inside the current claim (within `Balance.CLAIM_RADIUS` of the old Heart), same dimension. Any other spot is refused with a message.
- **Buildings left outside the new claim:** the Heart is placed. Those buildings go red with the existing "Outside the village" reason (`ClaimArea.check`). Their workers keep their jobs, as with any red building. The Mineshaft and the Chopping Flag keep their 128-block limit (`OUTDOOR_SITE_RADIUS`).
- **While packed:** the village runs as usual (work, pay, needs). Protection, raids and sieges use the old Heart position as the centre until the Heart is placed. The Heart screen cannot be opened.
- **Lost Packed Heart:** if the item entity is destroyed (lava, fire, void, explosion, cactus, despawn), the Heart goes back to its old spot with the village unchanged. If something fills that spot now, it goes to the nearest free spot (air or replaceable, replacing nothing) that is still within 16 blocks of a bell and inside the claim. Owner and Stewards get a chat line with the coordinates.
- **Plain break:** the first break of the claimed Heart does not happen. The block stays, and chat says: "Breaking the Heart releases the village. Use Move on the Heart screen to move it. Break it again to release." A second break by the same player within 10 seconds (`Balance.HEART_BREAK_CONFIRM_TICKS` = 200) releases the village as today. Commands and other removals without a player are unchanged.

### Defaults in the approved plan

- **Item:** `villageheart:packed_village_heart`, the Heart's model with an enchantment glint. Its tooltip says "Village of <owner>" and where it came from (x y z). It does not stack. A player places it like a block.
- **Sound and messages:** a packing sound (`SoundEvents.BUNDLE_INSERT` or similar). Owner, Stewards and Residents get "<name> packed up the Heart", then "The Heart now stands at x y z" when it is placed.
- **Cost:** free, with no cooldown.
- **Copies:** the item carries a token (component). Only the token the village holds right now can be placed. A creative-mode copy or a stale item is refused with a message.
- **Ops:** `/villageheart heart home` (permission level 2) sends a packed Heart home by the same rule as a lost item. It covers `/clear` and the creative-mode trash slot, which can't be detected.

## Out of scope

- Moving to another village's bell or to another dimension.
- Moving buildings or markers.
- Any change for a village that never moves its Heart, apart from the two-step break.
- A release button on the screen.

## Steps

Each step's test is written first and fails before the code. The local check is `export JAVA_HOME=$HOME/.jdk25 && scripts/verify.sh --fast`.

1. **Rules: `core/heart/HeartMove`** (no Minecraft imports). Who may move it (Owner, Steward). Whether a new spot is allowed (bell within 16, inside the claim of the old Heart, same dimension), with a reason code for each refusal. The order for picking the home spot (the old spot first, then nearest free cells by distance, each still near a bell and inside the claim). The break-confirm window (a first break arms it for one player; a second break by that player within the window releases; anything else warns again). Test: L1 `HeartMoveTest`.
2. **Save.** `VillageState` gains a packed token (for example `long packedToken`, 0 = not packed, or an optional UUID), saved as a flat, optional key in RAW_B. A save that is packed reloads still packed, and an old save loads as not packed. `VillageClaims.healStaleClaim` skips a packed village. Test: L1 `VillageStateCodecTest` (new cases: round-trip packed; an old save with no key).
3. **Pack and place (glue).** A `HeartAction` for Move with its permission check on the server, and the button on the client `HeartScreen`. Packing removes the block without releasing the village (`affectNeighborsAfterRemoval` must not call `releaseAt` while packing), sets the token and gives the item. Placing the item runs the step 1 check, sets the block, moves the claim's `heart` to the new spot, clears the token, and queues a re-check of the buildings so the ones outside go red. Everything that reads the Heart position must see the new one: walk-map chunks around the Heart, the bell meeting, raids, the caravan, `MarkerAdoption`. Test: L2 `HeartMoveGameTests`. Cases: workers, treasury, tier and ranks survive a move, and a worker still works and gets paid afterwards; spots outside the claim, with no bell, or in another dimension are refused; a Resident can't move it; a building left outside the new claim goes red and its worker keeps the job.
4. **Lost item, plain break, command.** An ItemEntity holding the packed item with the live token, removed as killed or discarded (not picked up, not merged), sends the Heart home. Also in L2 `HeartMoveGameTests`: an item burned in lava goes home; a home spot that is taken falls back to a free one; the first break warns and keeps the block, and the second within the window releases; a stale or copied item is refused; `/villageheart heart home` works.
5. **Visual.** L4 `HeartMoveClientTests`, run with `-Dvillageheart.l4.only=heart-move`, with stems `heart_move_button` (the Heart screen showing the Move button) and `packed_heart_tooltip` (the item's tooltip in the inventory).
6. **Docs.** `CHANGELOG.md` under `## Unreleased`; the Claiming sections of `docs/DESIGN.md` (record the two-step break as Kees's decision, 2026-12-20) and `docs/PLAYER_GUIDE.md`; `docs/CODEMAP.md` row; lang strings in `en_us.json`.

## Risks

- **The automatic stale-claim release** (`healStaleClaim`) must never fire for a packed village, or the village would be released silently. Step 2 has a test for this.
- **Old saves:** the new key is optional and flat in RAW_B, so an old save reads as not packed. No enum changes; if one is needed, append only.
- **Everything that reads the Heart's position** has to follow the move. The step 3 test checks that a worker still works and gets paid afterwards.
- **The two-step break changes a designed rule.** Kees chose it on 2026-12-20, and DESIGN records it.
- **Undetectable loss** (`/clear`, the creative trash slot) is covered only by the op command.
