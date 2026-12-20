# Village appeal (#134)

Approved by Kees, 2026-12-20. Part of the Living Village work (#140), lane A, after #132. Mood (#133), reputation (#137) and the City tier (#136) read it later.

## Goal

Each House gets an appeal score of 0 to 100 from its light, space, decoration and windows. The village gets one too: the Houses' average plus how the outdoors looks (roads, light, flowers and trees). You see both in the Heart book, with a band word and a hint on what would raise it. For now it is only a number; mood (#133) is its first user.

## Decisions (Kees)

- **Only Houses** are scored. No game effect until mood exists: not on births, beds or work speed.
- **House score, 25 points per part:**
  - **Light:** share of floor cells (interior air cells standing on a solid block) with block light >= 8. Block light only, so day and night score the same.
  - **Space:** floor cells per bed: <= 4 gives 0, >= 12 gives full points, linear in between.
  - **Decoration:** less and less per item: 25 x (1 - 0.85^items). One item about 4, five about 14, ten about 20, twenty about 24.
  - **Windows:** glass, glass panes or tinted glass in the walls (shell cells beside the interior horizontally, not floor or roof). Full points at max(2, floor cells / 8) window blocks, linear below.
- **Decoration** is data, not code:
  - Block tag `#villageheart:decor`: flower pots (empty or planted, `#minecraft:flower_pots`), banners, carpets (wool, moss, pale moss), bookshelf, chiseled bookshelf, candles, lanterns (every kind), decorated pot, jukebox, note block, skulls and heads.
  - Entity type tag `#villageheart:decor`: painting, item frame, glow item frame, armour stand, counted when inside the room's interior.
- **Village score = 60% Houses + 40% outdoors.** No valid House: the Houses part is 0. Outdoors is three equal thirds:
  - **Roads:** share of the village's valid buildings joined by road to at least one other building (the same road check as the Guide's "lay a path", `core/walk/RoadLinks`).
  - **Light:** anywhere on the claim, not only the bell. Half is the share of road and path cells (walk map `Ground.isRoad()`) at block light >= 8; half is the share of all walkable ground cells in the claim with any block light.
  - **Flowers and trees:** flowers and trees (a log with leaves) within 4 blocks of a road or path cell, less and less per one (same curve shape as decoration).
- **Bands:** Bleak 0-19, Plain 20-39, Cosy 40-59, Lovely 60-79, Splendid 80-100.
- **Shown only in the Heart book:**
  - A House's Buildings page: "Appeal 62 (Cosy)" and a hint naming the part missing the most points (e.g. "Brighter floor: 6 dark spots", "More room: 3 beds on 14 floor", "Decorate: flower pots, paintings, carpets...", "Add windows").
  - The Village page: the village's appeal and band, the Houses' average, and the three outdoor parts.
- **When:** a House is scored on every House check (marker check, rescan) and at dawn. The outdoor parts are scored at dawn.
- Every number goes in `core/Balance.java`.

## Out of scope

- Any game effect (mood, births, work speed, tiers).
- Scores for buildings other than Houses.
- Chat lines, particles, wishes.
- Changes to the Heart book beyond these lines.
- A village with no Houses or roads works exactly as today; it only shows a low score.

## Steps

Each step: failing test first, then code. `export JAVA_HOME=$HOME/.jdk25`.

1. **Rules (pure Java).** `core/appeal/AppealRules` (plus small records as needed): the four House parts from room facts (floor cells, lit floor cells, beds, decoration count, window cells), the outdoor parts (buildings linked / total, lit road cells / road cells, lit ground / ground, greenery count), the 60/40 mix, bands, and the hint (the part missing the most points, with its numbers).
   Test: `AppealRulesTest`. Run: `./gradlew --no-daemon test --tests '*AppealRulesTest'`.
2. **Scoring a House in the world.** `appeal/HouseAppeal` reads the House's existing room scan (`RoomScan` interior and shell): block light per floor cell, `#villageheart:decor` blocks, decor entities inside the interior, glass in the walls. Called on every House check and at dawn. Tag files `data/villageheart/tags/block/decor.json` and `data/villageheart/tags/entity_type/decor.json`.
   Test: `AppealGameTests`: a bare House (1 bed, 1 torch, no glass) is Bleak or Plain; the same House with glass, lanterns, a painting and carpets scores higher; a dark corner lowers the light part; 40 flower pots do not pass the decoration cap; an invalid House has no score.
3. **The outdoors.** `appeal/VillageAppeal`, a `VillageDawn` listener over the claim's walk map. The light reads are spread over several ticks, not one.
   Test: GameTests in `AppealGameTests`: two buildings joined by a road score higher on roads than the same pair without one; a lit path scores higher on light than a dark one; flowers along a path raise the flowers-and-trees part.
4. **Saving.** A new `appeal` key on `RAW_B` (flat, optional): each House's parts by marker, and the outdoor parts.
   Test: an L1 codec test: an old save without the key loads, and its Houses show "not scored yet" until their next check. GameTest: the score is the same after a reload.
5. **Heart book (after #148 is merged into main).** The appeal fields go into the Heart snapshot payload; the lines are drawn on the book's Buildings (House) and Village pages.
   Test: `AppealClientTests` with `context.takeScreenshot("appeal_house")` and `("appeal_village")`; `-Dvillageheart.l4.only=appeal` runs only these and returns.
6. **Docs.** `CHANGELOG.md` under `## Unreleased`, `docs/DESIGN.md` (a new appeal section), `docs/PLAYER_GUIDE.md`, `docs/CODEMAP.md` (a row for appeal).

## Risks

- **Old saves:** the `appeal` key is new, flat and optional; nothing existing changes. No enum changes.
- **Dawn tick time:** an 80-block claim means tens of thousands of light reads. Spread over ticks; check tick time with an L3 simulation (tick time on threat days is already watched, #144).
- **Clash with #148:** step 5 waits for the book to be in main. Steps 1-4 and 6 do not touch the screen.
- **Payload:** the snapshot payload changes; server and client always run the same jar.
