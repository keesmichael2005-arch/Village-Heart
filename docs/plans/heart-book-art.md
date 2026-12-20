# Heart book art pass (#155)

Approved by Kees, 2026-12-21. Follows the Heart book (#148, PR #149). Style reference: a picture Kees saw of another mod's spell book (ornate leather book, gold corner brackets, crossed-thread stitched spine, torn layered page edges, illuminated first letter, ink sketches, red ribbon-banner button, wax seal, parchment scraps). We draw our own village-themed art in that spirit; we do not copy that mod's art.

## Goal

The Heart book gets detailed, hand-drawn art: an ornate cover with a stitched spine, an illuminated first letter and a small ink sketch on every page, a red wax seal with a heart, red ribbon buttons for the main action, a village map scrap tucked out the side, and ink-sketch icons throughout. Same pages, same information, same buttons.

## Decisions (Kees)

- **Ornate cover:** gold corner brackets, metal clasps on the edges, crossed-thread stitched spine, layered torn page edges.
- **Ink sketches:** a small brown-ink sketch at the right end of each spread's title row. Village: cottages and the bell. People: a few villagers. Buildings: a house frame. Stores: a chest and barrels. Market: a caravan cart. Members: a key and a banner. Guide: a quill and scroll. A right page with nothing chosen yet (People, Buildings, Members) shows a bigger sketch under its prompt instead of blank paper.
- **Fancy headings:** each spread's left page opens with a title row: a big illuminated first letter in a small box in the bookmark's colour, the rest of the title, and a drawn divider under it. Titles: the village's name (Village, replacing the "Player0's village" line), People, Buildings, Stores, Market, Members, Guide.
- **Seal, ribbons, scraps:** a red wax seal with a heart at the book's bottom-right corner (replaces the page curl). The main action on each page is a red ribbon-banner button: Village "Deposit all"; People "Assign" / "Move here"; Buildings "Check now"; Market "Order" (Towns) / "Post" (Contracts); Members "Transfer ownership" / its confirm. A torn village map scrap, with an X for the Heart, sticks out of the book's left side (decoration only, not clickable).
- **Bookmarks stay on the right**, drawn in more detail (cloth texture, a stitched fold, a shaded tail).
- **Ink-sketch icons:** the Heart's job, building, status, need, goal, rank, tier, alert and ribbon icons are redrawn as brown ink drawings with one accent colour. Status keeps its meaning colours: tick green, cross red, warning amber, so meaning never relies on shape alone. Minecraft item pictures (cobblestone, logs) stay items. These icons are only used by the Heart screen.

## Out of scope

No new information, buttons, bookmarks or rules. Other screens (Builder's Table, Blueprint Book, pocket window).

## Steps

1. **Ornate book texture.** `scripts/art/heart_book.py` draws the new cover (corners, clasps, stitched spine, torn layered edges, seal), the map scrap and the detailed ribbons, from hand-made palette-indexed pixel grids where shapes need care. The page content rects in `core/heart/HeartBook` stay exactly where they are; decorations may extend outside the 320 x 200 book but the whole drawing (book, ribbons, scrap, seal, Done) fits a 427 x 240 GUI screen. Test: extend `GeneratedAssetsTest.heartBookArt` (and `HeartBookTest` if the layout gains decoration rects): page areas unchanged and light paper, decorations inside 427 x 240, the seal and scrap never over a page content rect. `./gradlew --no-daemon test --tests '*GeneratedAssetsTest' --tests '*HeartBookTest'`.
2. **Ink icons.** The asset generator (`src/test/java/dev/villageheart/tools/AssetGenerator.java`) redraws the Heart icons in ink style. Test: every referenced icon still exists (`ReferencedTexturesTest`), status tick/cross/warning keep green/red/amber accents, every icon has enough contrast on parchment.
3. **Title rows and sketches.** Each spread's left page starts with the title row (illuminated letter box, title, divider, sketch); content below moves down and scrolls where it no longer fits (scroll stops). Empty right pages show the bigger sketch. Test: the layout check (`layoutProblems` / `assertClean`: no clipped text, labels fit buttons, no holes in scroll areas) stays clean on every Heart frame; extend it so a sketch or title never overlaps text.
4. **Ribbon-banner buttons.** The main action per page draws as a red ribbon banner (new widget beside `PageButton`). Test: the layout check covers banner labels; every public HeartScreen helper still points at its button; existing client tests pass with no assertion edited.
5. **Screenshots.** Re-shot by the existing `HeartBookClientTests`: `heart_book_village`, `heart_book_people`, `heart_book_buildings`, `heart_book_stores`, `heart_book_market`, `heart_book_members`, `heart_book_guide`; `-Dvillageheart.l4.only=book` runs only these. Also check empty right pages appear in at least one frame (People before a villager is picked).
6. **Docs.** CHANGELOG (Unreleased), PLAYER_GUIDE where it describes the book.

## Risks

- Art quality: pixel art drawn from code can look stiff. Kees sees every frame and anything that looks off is redone before merge.
- Space: the title row takes about 18 px from each left page, so Village and People scroll a little sooner.
- No rules, saves, network or enums change.
