# The Heart as a book (#148)

Approved by Kees, 2026-12-20. Mockup: `docs/plans/heart-book-mockup.html` (open it in a browser; the font there is a stand-in, in game it is Minecraft's own font). The art style follows a Minecraft-style open book Kees showed (dark rounded leather cover, worn cream page edges, spine with binding notches top and bottom, faint page numbers, a page curl bottom right). Our own art, not a copy.

## Goal

Opening the Heart shows an open leather book with two parchment pages instead of the dark see-through full-screen panel. Coloured bookmark ribbons on the right edge replace the row of 8 tabs, and switching bookmarks plays the vanilla page-turn sound. Same information and the same actions, laid out as two-page spreads.

## Decisions (Kees)

- Minecraft-style book: dark rounded cover, worn page edges, spine with notches, faint page numbers, page curl.
- Seven bookmarks: **Village, People** (Villagers + Population together), **Buildings, Stores, Market, Members, Guide**. Map (#138) and Charts (#139) come later as extra bookmarks.
- Switching to a different bookmark plays the vanilla page-turn sound (`SoundEvents.BOOK_PAGE_TURN`). Clicking the open bookmark does not.
- Fixed book size: 320 x 200 GUI pixels, centred, Done button underneath like the vanilla book. Long lists scroll inside their page.

## What each spread shows (left page | right page)

| Bookmark | Left | Right |
|---|---|---|
| Village (old Overview) | village name, tier, goals for the next tier with progress bars for the counted ones, ticks for the rest | "Needs you" alerts, today's numbers (population and beds, workers, food days, treasury, wages tomorrow), treasury buttons, Move the Heart |
| People (old Villagers + Population) | everyone, grouped (workers by job, then no job), name, job and level, a status icon | the chosen villager: job, level bar, fed/paid/bed, status line; then traits, friends, dislikes, family, life story. A friend's or family member's name opens their page (today's links) |
| Buildings | building list with status icon | the chosen building: valid or not, what it needs, slots or containers, the Build button |
| Stores (old Stockpile) | item list | totals, free slots, food days, merchant note, keep controls |
| Market (old Trade) | caravan status lines and your goods | towns' goods / contracts, with the trade bar under both pages |
| Members (old Ranks) | players with rank icon and online dot | the chosen player: rank buttons, hand over ownership and its confirm |
| Guide | task list (next task, tier headings) | the chosen task, its steps and recipe grid |

- Text is dark ink on parchment, drawn without text shadow. Today's bright green, red, yellow, gold and blue get darker versions that read on cream; their meaning stays the same.
- Ctrl+1..7 jump to the bookmarks in order.
- Bookmarks the player may not open (same permissions as today's tabs) are drawn greyed with today's "locked" tooltip.
- Hover tooltips stay vanilla tooltips.
- If the screen in GUI pixels is smaller than the book plus Done, the book is drawn scaled down to fit (pose scale), with clicks mapped through the same scale.

## Out of scope

- No new information, no new actions, no server, network, save or rule change.
- Map, Charts, the Builder's Table, the Blueprint Book and other screens.

## Steps

1. **Book rules, pure Java.** `core/heart/HeartBook`: the ordered bookmarks, which existing tab index each one shows (People shows both the old Villagers and Population content), which permission gates it (today's `tabAllowed` rules), `turnsPage(from, to)` (true only when the bookmark changes), and the layout maths for a screen of w x h GUI pixels: book origin, both page content rects, each ribbon's hit box, the Done button, and the scale when it does not fit.
   Test: `HeartBookTest`. `./gradlew --no-daemon test --tests '*HeartBookTest'`.
2. **Art.** `textures/gui/heart_book.png` (320 x 200) from `scripts/art/heart_book.py` (refine the drawing there and regenerate; commit both). Ribbon sprite(s) for the seven colours under `textures/gui/sprites/heart/`. Existing icons are reused on the ribbons.
3. **Book screen.** `HeartScreen` draws the book, ribbons and Done, and lays out each bookmark as its spread (table above). All existing actions keep working. Every public helper the client tests use (`tabButtonCentre`, row and button centres, and the rest) returns the right spot in the new layout; a test that opens the old Population or Villagers tab lands on People. Internal tab indices stay (append-only).
   Test: every existing client test passes unchanged (CI `verify`); their screenshots now show the book. Do not weaken or delete any test.
4. **New screenshots.** `HeartBookClientTests`: one frame per bookmark, stems `heart_book_village`, `heart_book_people`, `heart_book_buildings`, `heart_book_stores`, `heart_book_market`, `heart_book_members`, `heart_book_guide`. `-Dvillageheart.l4.only=book` runs only these and returns.
5. **Docs.** `CHANGELOG.md` (Unreleased), `docs/PLAYER_GUIDE.md` (the book, bookmarks, People), `docs/DESIGN.md` where it describes the Heart tabs, `docs/CODEMAP.md` row for the Heart screen.

## Risks

- HeartScreen is about 2,500 lines and some 25 client test classes click into it: the biggest risk is a helper that no longer points at its button. Keep every helper working.
- Market is the densest page; at the fixed size it scrolls more than today.
- No save keys, no enums, no payloads change: old saves and multiplayer are untouched.
