# Village Heart: design (v1)

Agreed with the user on 2026-11-07. This is the source of truth for *what* v1 is. `docs/ROADMAP.md`
says *in what order* it gets built and how each piece is proven. Numbers marked *(tunable)* are
starting values. They live in one balance class in `core/` and get tuned from layer-3 simulation data.

## 1. Pitch and core loop

Craft a **Village Heart** and place it near the bell of a naturally generated village. That village
becomes yours: **one village per world**. From then on:

1. **Build**: put up rooms (or have a Builder construct them from blueprints) and mark each one with a
   crafted **building marker** above its door. A building counts once it is enclosed and furnished
   correctly.
2. **Hire**: assign villagers to jobs. A job needs a valid building with a free **job block** inside it.
3. **Gather**: workers chop, farm, mine and raise animals, and carry the results to the shared **stockpile**: the
   chests inside your Storage buildings.
4. **Sustain**: every day the village eats from the stockpile and you pay wages from the Heart's
   emerald **treasury**. Fed, housed and paid villagers work at full speed.
5. **Grow**: meet goals to raise the village tier (Hamlet → Village → Town). Each tier unlocks new
   buildings, jobs, blueprints and higher job levels. Free beds plus spare food mean babies.
6. **Defend**: guards, golems, walls and lamps keep night mobs and pillager raids away.

The player is the village's leader, not a god. They can do any job by hand, and the mod rewards them
for organising instead.

## 2. Claiming

- The Village Heart recipe is unchanged from M0: gold, emeralds and a diamond.
- It must be placed within **16 blocks of a bell** (`ClaimRules.MAX_BELL_DISTANCE`).
- **One claimed village per world.** A second Heart placed anywhere is refused with a message.
- **Claim area**: a sphere of radius **80** around the Heart *(tunable)*. Buildings and work areas must be
  inside it. Two outdoor sites, the **Mineshaft** and the **Chopping Flag**, may be up to **128** from the Heart.
- The placer becomes the **Owner**. Only the Owner can break the Heart. Breaking it releases the village:
  every job is cleared, villagers become ordinary vanilla villagers again, and the treasury drops as items.
  The Heart can then be placed again, at the same village or another one.
- **Two-step break (decision, Kees 2026-12-20, #146).** The first break of the claimed Heart by a player does not happen: the block stays and
  chat says "Breaking the Heart releases the village. Use Move on the Heart screen to move it. Break it again to release." A second break by the
  same player within **10 seconds** (`Balance.HEART_BREAK_CONFIRM_TICKS` = 200) releases the village as above. A late second break, or another
  player's, warns again. Commands and other removals without a player release at once, as before.
- **Moving the Heart (decision, Kees 2026-12-20, #146).** The Owner and Stewards press **Move the Heart** on the Overview (`Permission.MOVE_HEART`;
  everyone else sees it greyed out, with a tooltip saying why). The Heart becomes a **Packed Village Heart** item in their inventory (at their
  feet when it is full): the Heart's model with a glint, one per stack, its tooltip "Village of <owner>" and where it came from. It is free,
  with no cooldown. Owner, Stewards and Residents get "<name> packed up the Heart".
  - **While packed** the village runs as usual (work, pay, needs). Protection, raids and sieges keep the old Heart position as the centre until
    the Heart is placed. The Heart screen cannot be opened. Nothing can release the village (no block is its Heart), and the stale-claim heal
    skips it.
  - **Placing it** (like a block) is allowed within 16 blocks of a bell, inside the current claim (within the 80 of the old spot), in the same
    dimension; any other spot is refused with a message. The village stands there with its jobs, levels, tier, ranks, treasury and buildings,
    and the village is told "The Heart now stands at x y z". Buildings left outside the new claim go red with the usual "Outside the village"
    reason, and their workers keep their jobs, as with any red building. The Mineshaft and the Chopping Flag keep their 128-block limit.
  - **Copies.** The item carries a token. Only the token the village holds right now can be placed: a creative-mode copy or an old item is
    refused.
  - **A lost Packed Heart** (lava, fire, the void, an explosion, a cactus, despawning, `/kill`) sends the Heart back to its old spot with the
    village unchanged. If something fills that spot, it goes to the nearest free cell (air or replaceable; nothing is replaced) within
    `Balance.HEART_HOME_SEARCH_RADIUS` (16) that is still within 16 of a bell and inside the claim. Owner and Stewards get a chat line with the
    coordinates. A loss the mod cannot see (`/clear`, the creative-mode trash slot) is covered by the operator command
    `/villageheart heart home`, which sends it home by the same rule.
  - Out of scope: moving to another village's bell or dimension, moving buildings or markers, and a release button on the screen.
- Village state is world saved data: claim position, owner, ranks, treasury, tier, buildings and workers.
  It survives a save and reload.

### Ranks (multiplayer)
Still one village per world, but several players can run it together.

| Rank | Can |
|---|---|
| **Owner** (one) | Everything: set ranks, transfer ownership, break the Heart, move the Heart, withdraw from the treasury |
| **Steward** | Everything a Resident can, plus hire and fire, start blueprints and use the sandbox, change guard shifts and reserves, withdraw from the treasury, move the Heart, and set Residents and Visitors to Resident or Visitor |
| **Resident** | Open Storage and building chests in the claim, deposit to the treasury, view every tab |
| **Visitor** (default) | View the Overview tab only. Cannot open chests inside claimed buildings |

**Decision (owner, 2026-12-06):** Stewards act as co-owners, with these limits. Only the Owner breaks the Heart or hands the village over. A
Steward may use the Ranks tab only on players below Steward, and may only give them Resident or Visitor: never the Owner, themselves or another
Steward, and never make a Steward. The server checks this against the ranks as they are when the request arrives, for online and offline
players alike. Resident and Visitor are unchanged, as are the ranks, the single recorded Owner, saved data and the operator commands.

As built in M24 (`docs/plans/M24.md`): each permission has one minimum rank (`Permission.minimum()`, cumulative as the table). The Owner (or a Steward, within
the limits above) gives a rank in the Ranks tab (online or offline players the village has seen; at most 63 ranked players, the name book keeps 64) and the Owner can **transfer ownership** to a
Steward or Resident after a second click; the old Owner becomes a Steward and the village, treasury, buildings and workers stay as they are.
An operator can take over an abandoned village with `/villageheart owner <player>` (and `rank`, `members`); ops get no other bypass.
**Chest rule:** a Visitor cannot open or break a block that holds items (chests, barrels, furnaces, hoppers, shulker boxes, brewing stands,
jukeboxes, decorated pots, ... but not the personal ender chest) inside a room building (the last enclosed room scan; a 16-block box around the marker
until the first scan), and cannot break a registered building marker. Sneak-placing a block against a chest still works. **This is not grief
protection:** a Visitor can still break a wall or floor, put a hopper under a Storage chest, and hoppers, pistons, explosions, copper golems, chest
minecarts and creative pick-block are not stopped. Also not stopped, because none of them goes through a player open or break: a Visitor's projectile
(arrow, snowball, trident, wind charge) breaking a protected decorated pot (vanilla `onProjectileHit` destroys it without the player-break event);
a button sneak-placed on a protected dispenser, dropper or crafter (sneak-placing against a container is allowed) that fires items out; and lectern
books, item frames and armor stands (not `Container` block entities, or entities). Outdoor sites have no protection. Servers that need more run a claim mod.

## 3. Buildings

### 3.1 Markers and recipes
- **Blank Marker**: 8 planks (any wood) around an item frame → 1 Blank Marker *(tunable)*.
- **Building markers**: a Blank Marker in the **centre** of the crafting grid, with that building's
  ingredients in the 8 surrounding slots (*corners* + *edges*). Every building has its own marker item
  and texture: a small sign-like plaque that shows the building's icon.
- Place the marker **on the outside wall, above (or beside) a door**. The room behind that door is the
  building. A building may have several doors, but it needs only one marker.
- The marker has three visual states:
  - **grey**: not checked yet
  - **red**: invalid. Right-click it to see the reasons
  - **green**: valid
- Markers for buildings above the current tier can be crafted and placed, but they show red with the
  reason *"Requires Village tier"*.

### 3.2 What makes a room valid (common rules)
Checked by a flood fill of air from the block just inside the marked door:
- **Enclosed**: the fill does not escape. Walls, floor and roof are solid blocks; doors, glass, panes,
  fences, trapdoors and slabs count as wall. A fill that reaches the sky or more than **15000** air blocks fails (`Balance.ROOM_MAX_AIR`;
  4096 until the Tavern, Kees 2026-12-18: a hall of about 30 x 25 x 20 is one room now).
- **Has a door** at the marked doorway.
- **Minimum floor area** per type (table below).
- **Required contents** per type, found anywhere inside the filled volume (blocks or block entities).
- **Not shared**: a room can belong to only one building. Two markers that resolve to the same room make
  both of them invalid.
- Buildings are re-checked in a round-robin (one per second) and immediately when their marker or Heart
  screen is used. Any change to the room is picked up within about `buildings × 1 s`.

**Open sites (#61, owner decision 2026-12-11).** Only the **House** and the **Barracks** must be such a closed room. Every job building
(Farmhouse, Lumber Camp, Kitchen, Builder's Hut, Mine, Barn, Market, Smithy) and **Storage** may be open: a barn with big open doors, a
fenced camp, a roof on posts.
- A marked room behind a door that is fully enclosed is used as it is, so every building that was valid before stays valid.
- Otherwise the marker goes on any wall, post or fence; no door is needed. The site is the **roofed part** around the marker, plus any
  part **without a roof that walls or fences close in**. Gaps up to **3 blocks** wide (`Balance.OPEN_SITE_GAP`, straight or diagonal) are
  treated as closed. An outside area that runs off (the yard beyond open barn doors) simply isn't part of the site.
- How it is read (`OpenSiteScanner`, pure): the ground a walker reaches from the four sides of the marker's post, within
  `Balance.OPEN_SITE_RADIUS` (24) of the marker. A walker steps level, up one block or down at most 3; fences, fence gates and walls block
  it whatever their height, and so do solid blocks two high. A deeper drop is a way out, not a wall (whoever goes over the edge is gone). The unroofed ground falls into yards, split by walls, fences, roofs and closed
  gaps; a yard that reaches the edge of the area or a drop, or is bigger than `OPEN_SITE_MAX_YARD` (512) floor blocks, is
  outside. The site's air is filled like a room's (under a roof up to the roof, in a yard up to 2 above the floor), so contents, floor
  area, the 15000-air cap and the not-shared rule work exactly as for a room.
- A job block with nothing around it fails with **"Needs walls, fences or a roof around it"**. A site whose own ground, or a yard it would
  take in, reaches an unloaded area gets no new verdict (the old one stays), as a room does.
- An animal in a fence gate no longer holds the gate open (`GateKeeper`): the pen's animals would walk out behind a worker passing it.
  An animal also never plans a path through a gate in a valid pen's fence, open or closed (`PenGates`, `WalkNodeEvaluatorMixin`).
  And while a worker holds such a gate open it is still a closed gate to the pen's animals (#97, `PenGateCollisionMixin`): a cull hit knocks an
  animal back about 2.7 blocks and a crowded pen shoves animals about, so one could fly out of the open gateway and be lost. An animal on a
  lead or carrying a rider passes, so a player still leads animals in and out.

Every failure has a clear reason, for example *"Roof missing at (12, 70, -4)"*, *"Needs 1 more chest"*
or *"Room too big (max 15000 air)"*.

Pinned details (M5): Storage counts chests **and barrels** but its reason reads *"Needs 1 more chest"*. A marker outside the claim sphere
turns red without being registered (*"Outside the village: 93 blocks from the Heart (max 80)"*); a marker placed before the village exists is
adopted when the Heart is claimed (loaded chunks) or when it is right-clicked. Releasing the village greys the plaques of loaded buildings;
plaques in unloaded chunks keep their colour until used. A room that reaches an unloaded area gets no new verdict (the old one stays).

### 3.3 Building list

Each **job block** inside a building is one worker slot.

| Building | Tier | Marker ring (corners / edges) | Min floor | Required contents | Jobs |
|---|---|---|---|---|---|
| **House** | Hamlet | planks / white wool | 12 | ≥1 bed, a light source | Each bed = 1 home |
| **Storage** | Hamlet | planks / chest | 9 | ≥2 chests or barrels | none (the stockpile) |
| **Farmhouse** | Hamlet | dirt / wheat | 9 | composter(s), chest | Farmer (per composter) |
| **Lumber Camp** | Hamlet | log / stone axe ×1 + sticks | 9 | **Chopping Block**(s), chest | Lumberjack |
| **Kitchen** | Hamlet | cobblestone / coal | 9 | smoker(s), chest, crafting table | Cook |
| **Builder's Hut** | Village | brick (the item) / ladder | 9 | **Builder's Table**(s), chest, crafting table, furnace | Builder |
| **Mine** | Village | cobblestone / stone pickaxe ×1 + rail | 9 | stonecutter(s), chest, linked Mineshaft | Miner |
| **Barracks** | Village | cobblestone / iron ingot | 16 | grindstone(s), 1 bed per guard slot, chest | Guard |
| **Market** | Village | white wool / emerald | 9 | **Market Stall**(s), chest | Merchant |
| **Smithy** | Town | iron ingot / smooth stone | 12 | blast furnace(s), anvil, chest | Blacksmith |
| **Barn** | Village | hay bale / lead | 9 | **Feed Trough**(s), chest | Rancher |
| **Tavern** | Village | oak log / barrel | 16 | ≥2 **tables**, a note block, a jukebox, a light source | none (the evening, §4) |

A **table** (#116) is any wooden fence with any pressure plate directly on top. There are no seats: villagers stand at the four sides of a
table. The Tavern may be an open site like a job building.

**Outdoor sites** do not need a room. Their marker is placed on a post or fence at the site.
- **Mineshaft** (marker: rail / torch). The marker sits at a player-dug entrance. Connected air must
  descend **at least 12 blocks** below the marker, with **≥8 rails** inside it and a light source.
  The deepest point reached sets the ore table (§5.3). It links to the nearest Mine within 48 blocks.
  The fill goes down from the marker cell through open air within 16 blocks sideways (at most 4096 cells); near the surface it only
  spreads one block around the marker, so the hole has to be right under (or next to) the post. A light source also counts when it is
  embedded in the shaft wall.
- **Pen** (#61, marker: wooden fences / wheat, Village). Put the marker on a pen's fence. A pen is the ground closed in by fences, fence
  gates, walls or solid blocks at least 2 high, **with no gaps**, up to **256** floor blocks (`PenScanner`: the side behind the post is
  tried first, then the marker's own side, then the other two). It holds **one kind only: cow, sheep, pig or chicken**, and the player puts
  the first 2 in. It links to the nearest Barn within 48 blocks. Reasons, in order: *Not fenced in*, *Mixed animals: cows and sheep*,
  *Needs at least 2 animals*, *No Barn nearby*. The pen's **limit** is 1 animal per 4 floor blocks, at most 12, never below 2; babies
  count toward it. The Hunting Lodge and the Hunting Flag were retired with the Hunter (old records are dropped, the marker blocks load as air).
- **Chopping Flag** (marker: logs in the corners, saplings on the edges, Hamlet). Links to the nearest Lumber Camp that has none, the same way. The camp cuts nothing until it has one. The circle is 32 blocks horizontally and 16 vertically of the flag.
- **Training Yard** (marker: hay bale / wooden sword). Valid if there are **≥2 armor stands or target
  blocks** within 6 blocks. It links to the nearest Barracks. It is optional, but guards only gain XP
  by sparring here. The player builds the yard: stock plans are gone, and a plan never places markers.

### 3.4 Job blocks: vanilla first
Vanilla workstations are reused where the job fits. Those inside a valid building are **reserved**: vanilla
villagers cannot claim them, and a villager assigned there takes the mod's profession for that job.

| Job | Job block | Source |
|---|---|---|
| Farmer | Composter | vanilla |
| Cook | Smoker | vanilla |
| Miner | Stonecutter | vanilla |
| Guard | Grindstone | vanilla |
| Blacksmith | Blast Furnace | vanilla |
| Lumberjack | **Chopping Block** | new (log stump with an axe in it) |
| Builder | **Builder's Table** | new (lists builds and village plans, enters the sandbox) |
| Merchant | **Market Stall** | new |
| Rancher | **Feed Trough** | new (a wooden trough of hay; planks around a hay bale) |

These vanilla workstations have no mod job and keep only their normal trading use: lectern, cartography
table, brewing stand, loom, cauldron, barrel and smithing table. The same workstation **outside** a mod
building behaves exactly as in vanilla.

### 3.5 Village appeal (#134)
**Decision (Kees, 2026-12-20):** each House gets an appeal score of 0 to 100, and so does the village. It has no effect
of its own on births, beds, work speed or tiers; a House's score feeds the mood of who sleeps there (§4.3). Reputation (#137) and the City tier (#136) may read it later.
Only Houses are scored. Every number is in `Balance` (`APPEAL_*`); the rules are `core/appeal/AppealRules`.

- **A House: four parts of 25 points.** From the House's room scan (the one its check already makes):
  - **Light:** the share of its floor cells (air cells of the room standing on a solid block: the floor, a bed, a carpet) with block light 8
    or more. Block light only, so day and night score the same.
  - **Space:** floor cells per bed: 4 or fewer give 0, 12 or more give 25, linear in between.
  - **Decoration:** 25 × (1 − 0.85^items): one item about 4, five about 14, ten about 20, twenty about 24; never quite 25. Items are blocks of
    the tag `#villageheart:decor` in the room or its walls (flower pots, empty or planted; banners; wool, moss and pale moss carpets;
    bookshelves and chiseled bookshelves; candles; every lantern; decorated pots; jukeboxes; note blocks; skulls and heads), and entities of
    the entity type tag `#villageheart:decor` inside the room (paintings, item frames, glow item frames, armour stands). Both tags are data,
    so a data pack can add to them.
  - **Windows:** blocks of `#villageheart:window` (glass, stained and tinted glass, glass panes) in the walls: wall blocks beside an air cell of
    the room horizontally, not floor or roof. Full points at one window per 8 floor cells (rounded up), and never fewer than 2; linear below.
  - The score is the four parts added up and rounded.
- **The village: 60% Houses, 40% outdoors.** The Houses' part is the average score of the scored Houses (0 with no valid House). The outdoors
  is three equal thirds, each 0 to 100:
  - **Roads:** the share of the village's valid buildings joined by road to at least one other, by the Guide's "lay a path" rule
    (`core/walk/RoadLinks`: road cells within 6 blocks of each, joined move by move over road, bridge, doors and gates).
  - **Light,** anywhere on the claim: half is the share of road and path cells of the walk map (`Ground.isRoad`) with block light 8 or more;
    half is the share of every walkable cell in the claim (water and caves left out) with any block light.
  - **Flowers and trees** within 4 blocks of a road or path cell: 100 × (1 − 0.95^n), less and less per one (the decoration curve's shape;
    about 40 for ten, 79 for thirty, 95 for sixty). Flowers are `#villageheart:appeal_flowers` (the small flowers and the tall ones, counted
    once a plant); a tree is a log standing on something that is not a log, with leaves beside its trunk or on top.
- **Bands:** Bleak 0-19, Plain 20-39, Cosy 40-59, Lovely 60-79, Splendid 80-100.
- **When.** A House is scored on every House check (the round-robin, a marker right-click, any re-check) and at each dawn, when every House
  is checked again. A House that is invalid, or no longer a building, has no score. The outdoors is surveyed at each dawn
  (`VillageDawn` listener `villageheart:appeal`): an `OutdoorSurvey` over the claim's walk map, spread over ticks (2 map pieces a tick, about
  60 ticks for a full claim, then the road links 2000 road cells a tick, then the flowers and trees), never in one tick. A piece whose chunk is
  not loaded is left out. The village has a score once the outdoors has been surveyed.
- **Saved** under one flat optional key, `appeal`, of the village (`world/AppealCodecs`): each scored House's facts by its marker (floor, lit
  floor, beds, decoration, windows) and the last outdoor facts. Scores are worked out from the facts when shown, so a changed number applies
  at once. An old save has no key: its Houses read "not scored yet" until their next check, the village until the next dawn.
- **Shown only in the Heart book.** The server puts the scores in the Heart snapshot (`AppealRow` on a House's row, `AppealView` on the
  overview); `core/heart/AppealLines` words them.
  - A House's **Buildings page**: "Appeal 46 (Cosy)" and a hint naming the part that misses the most points (at least 1):
    "Brighter floor: 6 dark spots", "More room: 3 beds on 14 floor", "Decorate: flower pots, paintings, carpets and more" or
    "Add windows: 1 of 3". A House with no score yet reads "Appeal: not scored yet"; an invalid House has no line.
  - The **Village page**, for every rank, above Today: "Appeal 56 (Cosy)" as a heading, then "Houses' average 62", "Roads 50, light 38" and
    "Flowers and trees 51", with the 60% / 40% mix in the tooltip. With no scored House it reads "No House scored yet"; before the first
    survey "Appeal: not scored yet" and "Scored at the next dawn". Alerts come first: when they would not all show whole above this section,
    it gives way to the score alone at the right end of the Today heading, with the parts in its tooltip.
- Out of scope: any game effect, scores for other buildings, chat lines, particles and wishes.

## 4. Villagers and jobs (common rules)

- **Hiring**: on the Heart screen's Villagers tab, pick an adult villager in the claim and then a job with
  a free slot. Ranks Steward and above can do this. The villager loses its vanilla profession and
  **trades while employed**. Firing them makes them unemployed. They can then pick up a vanilla
  profession again, but their old trades are not restored.
- **Trade window name** (#111): an unhired villager's trade window is titled `<name> · <profession>` (for example
  "Bramda · Farmer - Apprentice"), the name being the one the Villagers tab shows (its name tag, else the made-up name), so the
  player can tell which villager they trade with and not hire it. Only the title changes: the trades, the level and vanilla's
  level text are untouched.
- **Workers are vanilla villager entities** with mod data attached. Vanilla models only: job
  identity comes from the profession texture or held item, plus particles.
- **Day shape** *(tunable, ticks of the 24000-tick day)*: 0–1000 wake and eat (a hired worker strolls within `MORNING_STROLL_RADIUS`, 8 blocks flat, of its job block, else its bed, and walks back there first when farther; not vanilla's village-bound stroll, which drifted workers 40 blocks and more, #29), 1000–9000 work, 9000–11000 meet at the
  bell (arrive at an own spot, then mill about near the bell: §Walking, the bell meeting), 11000–12000 go home and eat dinner, 12000+ sleep in a bed. A villager already asleep stays in bed through the meeting
  and the walk home. Guards follow shifts instead (§5.6): a guard on duty does not attend, and a night guard sleeps through the
  day and wakes at dusk for patrol.
- **The evening with a Tavern** (#116, Kees 2026-12-18). A village **without** a valid Tavern keeps the day above exactly. With one, the
  bell meeting is 9000–10000, and each hired worker rolls once a day (`core.tavern.TavernEvening`: a pure function of its id and the day,
  so a reload does not re-roll): **3 in 4** spend the evening at the tavern, the rest go home from the bell at 10000 and sleep at 12000 as
  before.
  - A **tavern-goer** first puts its tool back into its own chest (§Own chest), then walks from there to the nearest valid Tavern (nearest
    to its workplace) on the route planner and stands at its own
    spot at a table: the first to come takes the lowest free spot (`TavernSeats`; 4 per table, north, east, south, west); with every spot
    taken it mills about the room. It faces its table, eats dinner there at 11000 (below, §6), listens to the music, and at **13000**
    walks home and goes to bed. A goer that finds no way to its tavern goes home that evening.
  - Only hired workers go. A guard keeps its shift (on duty or asleep through the tavern hours) and never goes; unemployed villagers,
    nitwits and children stay vanilla. A raid or a siege sends goers to shelter as everyone else; afterwards they go back.
  - **Music.** One night in 3 (a roll of the day and the tavern) one of the goers in the room is picked at 11300; it walks to the note
    block and plays the night's tune there until 13000 (`core.tavern.Tunes`: four short looping tunes on the note block's own instrument,
    a note every 5 ticks, note particles over its head). The others face it and hop now and then. Whenever nobody performs in the tavern
    hours (10000–13000), an **empty** jukebox plays Stal by itself (no disc needed) and stops at 13000 or when the performer starts. A
    jukebox with a player's disc in it is left to vanilla.
  - **Cheerful morning.** A goer that ate dinner in its tavern is **Cheerful** the next day from 1000 until 6000: it works at **x1.25**,
    multiplied with every other factor (hungry x0.5 and cheerful = x0.625). The day is saved on the villager (`villageheart:tavern`). The
    Villagers tab row reads "Cheerful" while it works.
  - Walking home at 13000 is after the zombie lure starts (13000): walls and lamps protect them; Kees chose 13000.
- **Rain and snow**: Minecraft rain, snow, and thunderstorms are one flag. During work time a hired worker stops,
  walks to their workplace, and stands beside the workstation. They do not keep working: a farmer leaves the field,
  a lumberjack the tree, a rancher its pens, a miner the Mineshaft, and a builder the site. A drop-off
  already on its way to Storage is finished first; anything still carried waits for the usual deposit (the cargo
  slots fill again once they are working, or work ends). The moment the weather clears during work time they go
  straight back to work. The meeting, dinner, the walk home, and sleep stay on the clock. A guard on duty patrols and fights
  in any weather; a raid or the alarm still calls them out. A guard who is asleep stays asleep. A trainee is not
  on duty, so a trainee waits in the Barracks instead of sparring. A raid or a siege still sends everyone to
  shelter; if it is still raining when the threat ends during work time, workers wait at the workplace. The
  Villagers tab says "Out of the rain". No new sound and no chat line.
- **Walking**: hired villagers on task walks (job targets, Storage deposit trips, the tool chest, the bell meeting, home to bed, and the morning walk to the job block, `GoToJobBlock`) plan one route all the way to the target over a live 3D map of every spot a villager can stand in (`core/walk`, glue in `worker/walk` and `WalkTo`; #79, Kees 2026-12-13, replacing the column map, which held one height per column and could not see inside or under anything). Wandering (`ClaimStroll`), strikers, idle and unhired villagers stay vanilla. **The map** (`WalkMap`, `WalkPiece`, `PieceBuilder`): a cell is a feet block where a villager (0.6 wide, 1.95 tall) fits, read only from Minecraft's block rules (`MapBlocks`: each block state's collision shape, its fluid, and whether it is a door a villager opens, a fence gate, climbable, leaves or dangerous; nothing in the code knows any world). It stands on top of a collision shape that is wide enough and at most a block tall (a full block, a slab, a carpet, a stair, a bed, farmland), or hangs on a ladder, vine or scaffolding, or swims at the top of water (water at the head is under water, never a cell); the body needs 1.95 blocks above the floor clear of collision shapes other than doors, gates and climbables, of leaves and of danger (fire, lava, cactus, magma, campfires, berry bushes, powder snow, cobwebs). So the inside of a room, a doorway under a lintel, a deck and the ground under it, a basement and a loft are all cells; a fence or wall (1.5 high) is too tall to stand on or step over; a pane, iron bars, an iron door or an open trapdoor are too thin to stand on and in the way; a one-high window has no room. Built in 16×16 chunk pieces around each Heart (`WALK_MAP_HEART_CHUNKS`) and along a walk about to be planned (`WALK_MAP_PIECES_PER_TICK`), for feet heights from `WALK_MAP_DEPTH` (20) below the chunk's lowest top block to just above its highest; dropped when the chunk unloads, never saved. A block change that alters a block's shape or kind re-reads that column (`ServerLevelWalkMapMixin`; a crop growing does not count), one above the piece's band builds the piece again; a slow sweep re-reads `WALK_SWEEP_COLUMNS_PER_TICK` columns a tick. An unloaded chunk has no cells. **Kinds**: a cell standing on a built block (not `villageheart:natural_ground`, or `villageheart:preferred_path`) is road in any mix, or bridge when water or a two-block drop is under that block (bridge counts as road; a deck over a slope is one too); on a road-like natural block (gravel, sand, plain stone, dirt) it is road when that block is not the most common block stood on in the 9×9 columns around at about its height (`GroundClass`), else ground; natural terrain is ground; natural ground whose first block in the way above is natural too (no sky above and no built roof: a cave or a natural overhang) is a cave; water; a door; a gate; a ladder (nothing under the feet). A built floor, a deck, a roof, leaves or the open sky above is not a cave, so built basements and tunnels lined with built blocks are walked like any building. **Moves** (`MoveRules`): a step to one of the 8 columns around goes up at most 1.125 blocks (a stair, a slab, a full block with a jump) and down less than two (`PATH_MAX_DROP` + 1: no two-block drops), with room for the body over both columns on the way; a diagonal needs room in both columns beside it at about the same height, never cuts past water on a dry step, and never goes into or out of a door, a gate or a ladder; a climb goes straight up or down a ladder, vine or scaffolding, which is got onto at its foot or from above and left at its top by a step up onto the floor beside it. Wooden doors and fence gates are walked through (opened on the way); iron doors and trapdoors are not. **Route** (`RoutePlanner`, A*): a move costs 1 into road, bridge, a doorway, a gate or a ladder, `WALK_GROUND_COST` (30) onto ground, `WALK_WATER_COST` (600) into water, `WALK_CAVE_COST` (2000) into a cave, plus `WALK_CLIMB_COST` per block climbed (diagonals 1.4×), so a connecting road always wins however long. **Each walker's own line** (#93, Kees 2026-12-17, replacing keep right): a level step onto a road or bridge cell counts the cells of the way beside it, left and right of the direction of travel (x east, z south: the right of east is south), each of the same kind at the same stand height and stepped to from the one before, up to `WalkCosts.LINE_CAP` (4) a side; the cell's place across the way is left / (left + right). The walker's own line is a share of the width (thousandths from the left of its direction of travel) fixed by its id and moved by up to `WalkCosts.LINE_DRIFT` (150) for each 16×16 square, so it drifts gently along a long road; seen from the direction of travel, a walker on the right going one way is on the right coming back. The step costs up to `WALK_LANE_COST` (4) tenths of a road step more, in proportion to how far the cell is from the line (`WalkCosts.offLine`), so walkers going the same way spread over a wide road instead of walking nose to tail, and a lane change (a diagonal, 0.4 of a step more) pays off within a few blocks. A way one wide, a doorway, a gate, stairs (a step up or down) and a ladder have one place across and are priced as before; the line never leaves the road's kind or changes height; the extra is tiny beside `WALK_GROUND_COST`, so a road that connects still always wins (L1 `RoutePlannerTest`: five walkers on a road five wide use at least three lines, routes at most 5% longer than with no line). Guards on patrol or alarm have no line. Two walkers on one line coming head on pass by the **Passing** rules below. **Each walker's preference**: the road and bridge cells of each 8×8 square cost up to `WALK_VARY_COST` tenths of a road step more, fixed by the villager's id (`WalkCosts.forWalker`), so villagers spread over parallel roads of about the same length; it only breaks near-ties between road routes (a road still beats ground by far), guards on patrol have neither, and a reused route is only ever the same villager's own. **Surface first**: the dry way on the surface is searched first, with no move from a dry cell into water or a cave; only when there is none is everything searched at its price, and a route that swims or goes through a cave is planned once more in the widest box first (the dry way may lie beyond the usual box). So a villager swims only when there is no dry way, and the route stays on the surface, so never through a cave (Kees; restored on the 3D map, #79): a cave is used only when there is no other way at all, after water. A walker that starts in the water swims on only through water to get out, and one that starts in a cave walks on only through the cave: neither goes from one into the other on the dry way (a shore under a natural overhang is a cave). A target in the water ends on the shore beside it. The route ends at the target when it is a cell, but never on top of the target block or on a floor inside it: a workstation, a chest or a bed is reached beside it (stood on only when nothing beside it is free); else at a cell beside it at its height (a bed, a workstation: the blocks left cost twice the ground price each, `OFF_ROUTE`), else at the nearest cell within `WALK_END_RADIUS` across (a target below the map, the mine). A target on a deck ends on the deck, never under it. Planned coarse first: the cells connected within a chunk and priced alike (road, ground, water) are a region; when the regions do not connect the two ends there is no route and no detailed search; for a long route (ends over 96 blocks apart) the cheapest way over the regions picks a corridor of chunks (those it crosses and the ones around them) and the detailed search keeps to it, searching the whole box only when the corridor has no way. The search box is the two ends plus `WALK_PLAN_MARGIN`, at most about `WALK_PLAN_MAX_SIDE` a side and `WALK_PLAN_MAX_NODES` cells; when it holds no route, the walk plans once more in the widest box (`planWide`, its map pieces built first). At most `WALK_PLANS_PER_TICK` (2) plans a tick over all villagers; a short walk (both ends within `WALK_HOP_BLOCKS` across and 4 up or down) is a small search and does not wait for that budget. Two ends farther apart than `WALK_PLAN_MAX_SPAN` (1000) on either axis are never planned between (a Storage of another village, a stale target): no map pieces are built for a box that size, and Minecraft's walker heads that way. A walk with both ends off the map and near each other (a miner deep in its tunnels) is Minecraft's walker alone; there is no short-walk shortcut any more. **Walking**: the route is cut into hops of `WALK_HOP_BLOCKS` (10) cells. Each hop is handed to Minecraft's walker as a path of the route's own cells from the one nearest the walker, so it only moves from cell to cell, climbs, and opens the doors on the way (the PATH memory); a cell whose floor is inside its own block (a chest, a slab, a carpet) gets its path node one block up, because Minecraft's walker aims at the top of the block under a node and would otherwise never jump onto a chest; a hop whose straight line stays on open, level ground of the route's own kind (every column the body passes is a cell at the same height, road where the route is all road, never a door, gate, ladder, water or cave) is walked straight at its last cell instead of cell by cell; a walker pushed more than 2.5 blocks off the route plans again. Progress along the route is the farthest route cell the walker has come to (within 1.5 across and a block up or down), looked for only a few cells ahead of where it already is, so a hop counts as reached along the route only, never because a later stretch passes close by on the far side of a wall or a floor. A walk begun again to the same place with the same prices within a minute of its plan walks that route again from the cell beside the villager, when every cell from there on is still on the map and not blocked (the bell meeting begins a walk whenever a villager is jostled off its spot; those walks cost no plan). When the route ends beside the target, Minecraft's walker does the last block or two. **Passing** (`Passing`, #79 phase 3): each walker on a route publishes which way it heads; a walker heading the other way within `Passing.LOOK` (2.5 blocks) ahead on this walker's next route cells is passed by stepping to a free dry cell beside the route (the right first, then the left; never a cell another villager stands in) and staying there until the other has gone by (at most 3 seconds). A narrow stretch has no such cell beside it (a bridge or path one wide over water or between walls, a doorway, a gate, a ladder): a walker about to enter one (within 3 cells) while another comes through it the other way, or is about to, waits beside the last cell before it (or where it stands) until the other is through and has walked past it (at most 12 seconds); the one already on the stretch goes on, and of two not on it yet the one with the lower entity id goes first. A walker counts as already through the stretch only when it is on this side of it (short of its first cell along the way): across a doorway the cell beside the door on the far side is as near as one on this side, and two walkers there each took the other for one that had come through and both waited (#59, #67). The one that waits does so beside the last cell before the stretch, also when it already stands at the stretch, never in the cell the other steps into. Walkers on a route are looked for up to `Passing.NARROW_MAX` (24) and 6 blocks round, so the far end of a bridge is seen; a stretch longer than 24 cells is treated as 24. A walker stepping aside or waiting beside the way is steered straight to the centre of that cell. Waiting is not standing still for the stall, hop or jam clocks. The jam rules (`WalkTo`: two walkers stopped against each other for 30 ticks, the one with the higher id steps back) stay the fallback. **Idlers in the way** (#26): a walker stopped for 30 ticks by somebody standing still on its next path cells or within a block of it (a plain villager, an iron golem or a wandering trader, say in a doorway or in front of a door) asks it to step aside: to a spot off the walker's way (`StepAside`: at least 2 blocks from its next cells where there is one, never nearer than 1.5) that it can walk to in at most 5 moves of the map without going through a door, a gate or a ladder, into water or a cave (the map is made for a villager's body, so for a villager that is its reach); a golem (another size, it opens no doors) or a trader goes to the first of those its own pathfinder reaches. The fewest moves first. A villager gets a vanilla walk target there, a golem or a trader a path of its own (a short walk, never a teleport). One it cannot ask is left alone: our own workers (two walkers settle it by the id rule; a worker at its work keeps working), a trading or sleeping one, a golem that is fighting, one with no AI, on a lead or riding something, and one with no such spot. Waiting for an idler to step aside is not a failed hop; one that was asked and has not moved a block since is asked again, but the hop clock runs, so the walker goes round it or waits as for any blocked stretch. **The bell meeting** (#92, Kees 2026-12-17): each hired villager walks on the route planner to its own spot round the bell (`MeetingSpots`: the dry open cells of the map from 1.9 to 5 blocks from the bell at about its height, every other cell first so no two spots are side by side, nearest first; given out by the order of the village's workers, or by id for a worker with no record), not all to the one cell beside it; with no map round the bell yet, the first open side of the bell as before. Within 1.5 blocks of its spot it has arrived for today's meeting (`MeetAtBell`). From then on, while it is within `MEET_RADIUS` (8) blocks across and 4 up or down of the bell and not on a deposit trip, it mills about with Minecraft's own meeting behaviour (`MingleAtBell`): vanilla `SocializeAtBell` (near the bell, now and then it walks up to the nearest villager), a stroll every 6 to 15 seconds (one that comes due during a chat comes after it, and one that never got going, no path or stopped at once, is tried again after 2 seconds, #123) to an open cell within the radius at least 4 blocks off (`MeetingMingle.strollCells`: road, bridge or ground cells within the radius and 2 up or down, reached from the cells round the bell without leaving the radius, never beside the bell; walked by Minecraft's own walker), and a chat face to face with the villager it walked up to (`lockGazeAndWalkToEachOther`, 3 to 5 seconds, one says something; then both rest from chatting for 10 to 20 seconds, so the villager nearest the bell is not talked to by everyone in turn; a villager on a stroll walks it to its cell before it walks up to anyone). Looking at and showing trades to a player (`SetLookAndInteract`, `ShowTradesToPlayer`) are vanilla's. Left out of vanilla's package: `TradeWithVillager` (villagers throw food to each other: it would move goods out of a worker's cargo before the deposit), `GiveGiftToHero`, vanilla's 40-block `StrollAroundPoi` and `SetWalkTargetFromBlockMemory`. A hired villager is only drawn into a chat while it mills about itself (a guard on duty or a worker on its way is never pulled off its walk). A villager farther than `MEET_RADIUS` from the bell is walked back to its spot on the route planner. Who attends, the hours, the deposit trip at the meeting (it keeps priority), a sleeper staying in bed and guards on duty not attending are unchanged. **Stuck**: a hop with no progress for half the stall time marks the stretch of route cells ahead of the walker (from the one just past it to the hop point) blocked for `WALK_BLOCKED_TICKS` (3 minutes) and the route is planned again from where the walker stands. When the blocked spots leave no way at all, the walk plans once more without them, before anything else (left to Minecraft's own walker, a walk goes to the nearest spot it can reach: under a floor, into the water). A walk left to Minecraft's walker while the villager was off the map (up on leaves, in a hole) plans again as soon as it stands on the map. With no route forward, off the map, or after `WALK_REPLANS` failed hops in a row, the walker backs up along its trail (the last `WALK_TRAIL_BLOCKS` blocks it walked) to the last spot on the map and plans again, once; then Minecraft's walker alone. Guards on patrol or alarm use the same map with ground priced like road (the shortest dry way), water still dear. Melee chase stays on `GuardCombat`. **Livelier walkers** (#94, Kees 2026-12-17), hired villagers that are not guards (`WalkTo`, rules in `core/worker/LivelyRules`): each walks at the base walk pace times its own factor from 1 − `WALK_SPEED_SPREAD` to 1 + it (0.08), fixed by its id (Minecraft moves a mob at about the square of its speed setting, so the setting is the base setting times the square root of the factor: `LivelyRules.speedSetting`) (work paces, such as the builder's 3.5 s a block, are not walk speed and are unchanged; guards and unhired villagers keep the base speed). On a walk the head turns to the nearest villager or player within `WALK_LOOK_RANGE` (6) while the body follows the path; a look target the job or the brain set (a chest, a crop, the workstation) wins. Two such walkers passing within `GREET_RANGE` (3) blocks roll `GREET_CHANCE` (0.25) once per encounter (an encounter ends after 40 ticks apart); when both may, both stop for `GREET_TICKS_MIN`–`GREET_TICKS_MAX` (40–60) ticks, face each other, one says something (the villager's ambient sound), then walk on from the route cell nearest them. A villager greets at most once per `GREET_COOLDOWN` (2400 ticks). Never: in shelter, panic, a raid or hiding; a guard; while stepping aside or waiting at a narrow stretch (Passing); while backing up, stalled or jammed (30 ticks without a block). The greeting stop does not count for the stall, hop or jam clocks and never sends the stuck chat. Nothing is saved: speed and line come from the id, the cooldown is runtime only. **Fidget**: a hired villager standing idle at its workstation (the farmer at the Farmhouse, the lumberjack at its camp, the builder, the cook, the smith, the rancher, and the rain wait at the workstation; not the merchant, who sells there, nor the miner) every `FIDGET_MIN`–`FIDGET_MAX` ticks (120–300) either looks at a random spot near it (60%) or steps to a free cell within `FIDGET_STEP` (2) blocks of its stand and back (`IdleFidget`, `LivelyRules.fidgetStep`: road, bridge or ground reached without leaving that square, never a cell another villager stands in, never a door, a gate, a gap one wide or a cell right before one). The step is steered straight and gives up after 3 seconds each way; while it runs the job's own walk back to the stand waits. Only when the job has nothing to do: a job with work does not call it, so a fidget never delays work. The walker and the map write no log lines in play (only the layer 3 simulation turns on its walk log file, `-Dvillageheart.walklog`; docs/TESTING.md). The Guide's "lay a path" step is two valid buildings linked by road on the map (`RoadLinks`, road within `WALK_LINK_REACH` of each). There is no 40-second walk cap, and job fetches, item collects, cook prep walks, and a golem walk to the Smithy have no duration cap either. Stall with no 1-block move for 200 ticks (`WalkClock`) is stuck; going back and forth between the same two spots is not a move (a walker jumping at a step it cannot get up, or pushed on and off a step's edge: a move counts only a block from both the last two spots moved to; #67): the walk records the reason (and the walk log, when on, a stall line); there is no chat line (removed, Kees 2026-12-18, #100). A walk home, to Storage, to the bell or to the tool chest then keeps trying (a Storage walk also breaks out of a cage of natural leaves; the walk home stops when it is no longer time to go home or sleep, and the bell walk when the meeting ends). A walk to a job target hands the target back to the job, which tries another or tries again later; the morning walk to the job block backs off 100 ticks. The Villagers tab still uses Can’t reach storage / site. A golem that has arrived still waits at most `GOLEM_WAIT_TIMEOUT` for the smith. Unhired vanilla walk is unchanged.
- **Delivery**: a worker carries goods in its eight inventory slots. A lumberjack, miner, rancher, or farmer keeps slot 0 for the tool, so goods use the other seven. When every cargo slot is taken, or when work ends at the meeting, the worker walks to a spot beside the chest in the nearest Storage with room and puts one item in every 5 ticks (a quarter of a second). The tool is not deposited. Fill order is unchanged: partial stacks of that item, then the first empty slot. Inputs (tools, seeds, raw food, ore) are fetched the same way.
- **Pocket**: right-click a hired villager for a read-only view of those eight slots, their name, job, level (the same XP bar as the Heart), what they are doing, and whether they are fed, housed, and paid. A guard's card also shows the sword and armour they are wearing. An unhired villager still opens the trade window. A miner underground still cannot be clicked.
- **Own chest**: hiring pairs the job block with the nearest chest in that room that no other worker owns. The tool lives in the pocket during the work day. At the end of work the worker puts it back, then dumps cargo at Storage. In the morning they take it out again. "The end of work" is the worker's own evening (`ToolDay.returnsTool`, `ToolErrand`): the walk home from 11000 without a Tavern; with one, from 10000, when the meeting ends: a home-goer on its walk home, a tavern-goer before it walks to the tavern (#116). The walk home and the walk to the tavern wait while the tool goes back; a deposit trip already under way finishes first. A full chest leaves the tool in slot 0 overnight, and so does a chest the worker cannot get to (the errand stalls on the way and gives up for the evening). On death, or if a zombie converts them, the tool goes back into that chest and the cargo drops. A room with two job blocks and one chest hires one worker. A double chest is one chest. A missing chest keeps the link and the worker shows "Needs a chest". Another villager never takes from that chest. The smith delivers a new tool into it.
- **Fired: pockets emptied at Storage** (#117, Kees 2026-12-18): a worker the player fires (Heart screen or command) puts its tool back into its own chest (a full chest leaves it in the pocket), then, if it still carries anything, walks to Storage and hands in everything it carries, the tool slot too, so it is clean for a new job. The errand is a saved mark on the villager (the entity attachment `villageheart:clean_out`, absent on old saves); while it is on, the villager runs a small brain of its own (`worker/CleanOut`: swim, doors and gates, vanilla panic, raid shelter as the unhired, and the deposit trip in its clean-out mode), walks the workers' routes, and works no job. Hired again before it is done, into another job or its old one, it still empties its pockets first and then starts the job with the worker brain (the same rule either way: it fetches its tool and seeds again as any new hire does). A stack that no Storage chest it can stand beside will take is dropped at its feet (#25), once every Storage has been read (a Storage not read yet after a load is waited for), and so is whatever it still carries if it is still on the way, or still waiting, `CLEAN_OUT_MAX_TICKS` (5 minutes) after the errand began. A worker fired while unloaded does the same when it loads. Death and conversion keep their own rule (tool to the chest, the rest drops); breaking the Heart releases everyone as they are, pockets and all (with no village there is no Storage), and a mark left from before stops at once.
- **Nothing is lost** (#25): an item a worker makes or carries that does not fit where it is going (the pocket, the camp chest) goes to Storage, and what Storage cannot take is dropped at the worker's feet (`Pockets.keepOrStore` / `storeOrKeep`). This covers a self-made tool and its leftovers, a cancelled fetch, a cook's food and a smith's materials.
- **Tools**: a tool in the worker's own chest is the one they carry. A better tier works faster:
  vanilla mining speed / 2, anchored on stone (wood 2, stone 4, copper 5, iron 6, diamond 8, netherite 9, gold 12 in vanilla): wood ×1.0, stone ×2.0, copper ×2.5, iron ×3.0, diamond ×4.0, netherite ×4.5, gold ×6.0 *(`Balance.VANILLA_TOOL_SPEED`; the base work constants are scaled so a stone tool is as fast as before)*. Tools lose durability as they are used.
  Some jobs can work without a tool at ×0.5; others cannot work at all without one (marked *requires tool* below).
  The Farmer is the exception to both: its hoe is only a bonus (×1.25), and without one it works at ×1.0 (§5.2).
- **Levels 1–3**: workers gain XP per unit of work. Level 2 at 100 XP and level 3 at 300 XP *(tunable)*. Speed is
  ×1.0 / ×1.25 / ×1.5. Tier caps: Hamlet caps at level 1, Village at 2, Town at 3.

  Rules as built (M15): XP is cumulative and **banked up to 300** even when the tier holds the level back; a worker with 300 XP at Hamlet
  stays level 1 and becomes level 2 within a second of the Village tier-up and level 3 at Town. Levels are **never lowered** (a level
  written above the cap, which only tests and admin tools do, is kept and used). XP per unit *(tunable)*: log felled 1, crop harvested 1,
  cooked item 1, mined item 1, ranch work 1 (an animal fed, culled or sheared, a pick-up), kill 5, sparring unit 1, smithed item 2, block placed 0.2, trade 2 (fractions carry per worker;
  walking, replanting and deposit trips earn nothing). **Firing a worker drops its level and XP**; a rehire starts at level 1 with 0 XP;
  unloaded workers earn nothing. A level-up shows happy-villager particles and the celebrate sound, tells every online Resident or above
  in chat (at most 3 lines per tick, then one "and N more" line), and moves the vanilla level badge on the villager's belt (stone, iron, gold).
  The first time a worker has the XP for a level its tier forbids, the same members hear "needs a Village / a Town"; the Villagers tab shows
  that worker's XP bar full and gold, with a tooltip.
- **Needs** (status icons on the Heart screen; the mood score of §4.3 is separate):
  - **Fed**: ate ≥10 nutrition at the last dinner. Hungry 1 day → work at ×0.5. Hungry 2+ days → stops
    working. **Never dies of hunger.**
  - **Housed**: has a bed in a valid House or their own building. If not → work at ×0.75 and cannot have children.
  - **Paid**: wage paid at the last dawn. If not → **on strike** (no work) until the treasury can pay. Owed wages
    are not carried over. A striker wanders inside the claim during the work day, the same as a worker with no workstation,
    and still goes home and sleeps. The row says "On strike", and that wins when the workplace is also missing.
- **A missing workplace does not fire anyone.** Only firing, death, a zombie conversion, or breaking the Heart ends the job.
  They keep the job, the level, and their pay. During the work day (ticks 1000–9000) they wander inside the claim: no walk to
  the job block, no deposit trip. They still go home, eat dinner, and sleep. The row says "No workstation". The Overview danger
  line says "1 worker has no workstation" or "N workers have no workstation", and it counts paid workers only. A building that
  is still registered, including a red one, keeps its workers until it is valid again. When it is valid again but a worker's own
  job block is no longer one of its slots (the workstation was broken and placed again elsewhere in the building), that worker
  takes a free slot of the same building, earliest hire first (#81). A building that is gone releases them
  onto the waiting list: in hiring order, each takes the first free job block of their own job, the same order a new hire would.
  One free block and two waiting: the earlier hire gets it. The other stays paid and wandering, and keeps the old building
  location on the record. A House is a home. A guard wanders only while already off duty and awake; a raid still calls them up;
  they still sleep. A merchant never wage-strikes. With no Market they wander, stay paid, and go with the caravan again when a stall is free.
  A tool craft in progress still refunds to Storage when its building is unregistered. The worker stays hired.
- **Work speed** = tool × level × needs multipliers, × the worker's traits and team (§4.2) and mood (§4.3). All of this rate math is in `core/` and unit-tested.
- **Which tool a worker gets** (#37, Kees 2026-12-18, `core.job.ToolRules.rank`): the tools in a camp's chests go out best first, workers in
  hiring order. Best is the faster tool (wood ×1, stone ×2, copper ×2.5, iron ×3, diamond ×4, netherite ×4.5), except **gold**: although the
  fastest (×6, 32 durability), a worker takes a golden tool only when no other usable tool is left. Among equals the more worn one goes first.
  `NO_TOOL_SPEED` (0.5) is unchanged (Kees).

### 4.2 People: traits, likes and dislikes, families and life stories (#132)
**Decision (Kees, 2026-12-18):** everyone in the claim is a person (unemployed villagers, nitwits and babies too), with two traits, people
they like and dislike, a known family and a life story, all visible so the player can build good teams. This lifts the "personalities and
relationships" line of §11. Couples are parked (#141), mood is §4.3, wishes come later (#133), the Cemetery is #142. No book item.

- **The book of people** (`core/people/People`) is saved under one flat optional key, `people`, of the village. A villager enters it the
  first time the mod sees it in the claim (`PeopleSystem`, every 100 ticks). On the first look at a fresh claim everyone *was here when
  the Heart was placed*; on an old save they *lived here before the Heart*; later ones *arrived*. At most 300 living (the longest unseen
  goes first) and 6000 scored pairs (the weakest goes).
- **Traits** (`Trait`, append-only): two each, rolled once from the villager's id (`Traits.roll`) and then saved, so a trait added later
  reshuffles nobody. Contradicting pairs never roll together: Hard Worker / Lazy, Glutton / Light Eater, Early Riser / Night Owl, Brave /
  Timid, Chatty / Shy, Social / Homebody. Effects (`TraitEffects`, every number in `Balance`): Hard Worker ×1.10 and Lazy ×0.90 work speed;
  Quick Learner ×1.25 job XP; Early Riser starts work 500 ticks earlier and leaves the Tavern at 12000; Night Owl starts 500 later and, as
  a guard on the night shift, does +10% damage; Glutton eats ×1.2 and Light Eater ×0.8 (dinner and the Overview's food days); Sturdy +4
  max health; Brave: a guard does +10% damage and falls back below 30% health (others 50%); Timid: a guard falls back below 70% and walks
  to shelter ×1.15 (home or the nearest room, #118); the guard damage counts for a sword's hit and an archer's arrow alike (#52), and an
  archer's arrow kills of raiders count in its story; Chatty greets ×2 and friendships build ×1.5; Shy greets ×0.5 and builds ×0.5; Social goes to the Tavern every
  night, Homebody 1 night in 4. The work speed factor multiplies with the others in `Needs.speed` (hunger, housing, pay, cheerful).
- **Relationships** (`RelationRules`): one score per pair, -100 to +100, kept in tenths, pairs at 0 not stored. Events: a greeting on the
  road +1, a chat at the bell +2, a shared Tavern table +2 (once an evening), each day in the same building +1, a raid fought together
  (guards) +5; each change is scaled by both villagers' Chatty/Shy factor. About **1 pair in 6** is a personality clash, a pure function of
  the two ids, fixed for life: the same events count against them. Traits alone never make two villagers dislike each other. With no event
  a score moves 1 point toward 0 every 2 days. +30 is a friend (the highest is the best friend), -30 a dislike. Parent and child start at
  +40, never clash, and fade back to +40, not to 0.
- **What relationships do:** work speed +5% for each liked coworker in the same building (at most +10%), -10% for each disliked one (at most
  -20%); the worst case, Lazy with two disliked coworkers, is ×0.72. Friends greet twice as often, drift together at the bell meeting and
  take the same Tavern table; villagers who dislike each other never greet, never chat at the bell and never share a table (with no table
  free of a dislike, a goer mills about in the room).
- **Life story** (`LifeStory`, newest first, at most 40 lines; "born" and "was here when the Heart was placed" always stay): was here when
  the Heart was placed, born (with the parents), arrived, grew up, hired, fired, moved, levelled up, new friend, best friend, new dislike,
  a child was born, a friend or a family member died, survived a raid or a siege, a guard's raid kills, went with the caravan, went on
  strike, played at the Tavern for the first time, died (with the cause). The **remembered** keep the last 32 dead with their stories.
- **Seeing teams and moving workers:** the Villagers tab shows each worker's team effect; hiring picks the building, each choice with the
  villager's team effect there; **Move** sends a worker to another building of the same job with a free slot, keeping its job, level, XP
  and pay (the server re-checks the rank, the job and the slot). Moving to another job stays fire and hire.
- **GameTests** run with the people switch off (`PeopleSwitch.live`): neutral traits and no relationship events, so older timing tests keep
  their pace; a #132 test turns it on. L3 simulations run with it on (the real game).

### 4.3 Mood (#133)
**Decision (Kees, 2026-12-30, `docs/plans/mood.md`):** everyone in the claim (unemployed villagers, nitwits and babies too) has a mood of 0 to
100 with reasons the player can act on. It makes a worker at most 10% faster or slower and picks the parents; it never stops work, never makes
anyone leave and never blocks a birth. Every number is in `Balance` (`MOOD_*`); the rules are `core/mood/MoodRules`.

- **Everyone starts at 50.** Each dawn the reasons are added to 50 and kept within 0 to 100: that is the target. The mood moves a third of the
  way to it (rounded), at least 1 point while it is not there.

| Reason | Points |
|---|---|
| Cooked dinner (fed, and nothing raw in the meal: `Balance.FOOD_RAW`) | +5 |
| 3 different foods in the last 3 dinners | +10 |
| House appeal (§3.5) above 40 / below 40 | up to +15 at 100 / up to -10 at 0, linear |
| Tavern last night | +10 |
| Each friend (score +30 or more) | +4, at most +12 |
| Raid won | +10, fades over 3 days |
| New baby (its parents) | +15, fades over 5 days |
| Missed the last dinner / the last two or more | -15 / -30 |
| No home (no bed in a valid House or its own building) | -15 |
| Not paid at the last dawn (a merchant never strikes, so never) | -20 |
| Each disliked coworker in the same building | -5, at most -15 |
| A friend died | -15, fades over 5 days |
| A parent or child died (not also as a friend) | -25, fades over 5 days |

- **Traits:** Social gets +15 from the Tavern. Homebody gets +5 from it, and its House points, both ways, count double (no home does not). A
  Glutton's cooked dinner, varied food and missed dinners count double. A House not scored yet, and a bed in the Barracks, give 0.
- **Fading:** an event counts in full until the first dawn after it and at that dawn, then loses an equal part each dawn: a won raid is
  worth 10, 7, 3, 0. Two deaths count twice.
- **Bands and work speed:** Miserable 0-19 ×0.90, Unhappy 20-39 ×0.95, Content 40-59 ×1.00, Happy 60-79 ×1.05, Joyful 80-100 ×1.10. One more
  factor in `Needs.speed`; the Cheerful morning (×1.25) stacks with it.
- **Births** (§7): of the ready pairs, the one with the highest average mood; a tie goes to the nearest pair.
- **The order of a dawn:** wages, then the `VillageDawn` listeners: tiers, appeal (Houses queued for a new check), **mood**, growth, history. The
  mood listener first runs the people pass (friendships of the day, §4.2) and looks at the beds, so it reads this morning's pay, homes and
  friends; growth then chooses with this morning's moods, and the Charts write them down. A House's score is the one of its last check.
- **Not seen at a dawn** (not loaded, or outside the claim): the mood stands still, and so do its reasons. Food is remembered by the last 3
  *dinners* the villager was there for, not by days, and the last known home stays, so nobody loses points for being away. What fades does
  fade by days, and catches up at the first dawn back. No dawn comes while the Heart's chunk is unloaded. Right after a restart, while a House
  has not been checked yet, a villager whose bed is in none of the known Houses keeps its last known home.
- **Saved** under one flat optional key, `mood`, of the claim (`world/MoodCodecs`): per villager the score, and only facts nothing else
  knows: the foods of its last 3 dinners, its home and House, its last Tavern day, the events with their day and name, and the last dawn it was
  seen. Points are never saved, so a new number in `Balance` applies at once. Friends, coworkers, pay and appeal are read from the village. A
  missing key or a broken value means 50, and never costs the claim.
- **Reading it:** `mood/Moods.of` gives a villager's score, band and reasons (strongest first, each with its points and names), and
  `mood/Moods.village` the village's average and the complaint most villagers share. The average is one of the Charts' numbers.
- **In the Heart book** (`core/heart/MoodLines` has the texts):
  - *A villager's page* (`MoodView` on `PersonPage`, sent when the page is opened, never in the snapshot): "Mood 72 (Happy)" above the traits,
    then the reasons with their points, strongest first. Up to 7 show; of more, the first 6 and a "(+N more)" line with the rest in its
    tooltip, so traits, friends and family stay near. The unemployed and babies have one too, the remembered none.
  - *The Village page* (`VillageMood` on `Overview`): the average with its band, and the complaint most villagers share with how many have
    it. Nobody in the village: nothing. The room is shared by `core/heart/VillageRoom`: alerts first, then the appeal's section (§3.5), then
    the mood. With the appeal's section shown, the mood stands at the right of the word Today and the complaint on the line under it, if one is
    left. With the appeal's score beside Today, the mood takes the line under it, and the complaint the next one if there is room. With no
    line left, "Appeal 56" and "Mood 62" share the line of Today. What is left out is in the tooltips.
- **GameTests** run with the mood switch off (`MoodSwitch.live`): everyone counts as 50. L3 simulations run with it on.

### 4.4 Villagers talk (#162)
**Decision (Kees, 2026-12-30, `docs/plans/villager-talk.md`):** villagers speak recorded lines out loud, to the player and to each other.
No speech bubbles or any other text over a villager. Nothing a village does changes with it, except that a greeting or a bell chat that
turns into a conversation lasts until its last word.
- **Lines**: `voice_lines.json` and `sounds/voice/*.ogg`, made outside the game. One pool; a villager's voice (male or female) comes from its
  id and nothing is saved. Situations, highest first: raid, won, shoved, problem (a missing tool, a full Storage), hungry, rain, night, pass.
- **To the player**: an awake grown villager of the village, hired or not, within `TALK_RANGE` (5) with a clear line of sight. It turns its
  head and speaks; its walk or work goes on. Babies, sleepers and villagers in a trade window are quiet.
- **How often**: a player hears a line every `TALK_PLAYER_GAP` (1200) ticks, a quarter more or less; 200 in a raid and while a won one is celebrated; being shoved skips that gap
  and has its own of 100. One villager speaks every 2400 (raid and shoved lines aside). No line comes back until half its pool was used,
  and no two villagers within 16 blocks of a player talk at once.
- **To each other**: two hired villagers that stop to greet or chat at the bell, with a player within `TALK_HEAR_RANGE` (24), may have one of
  the conversations that fits their voices, the parts 8 ticks apart. The stop lasts until the last part ends (at most `TALK_CHAT_MAX`, 260)
  and never counts as a stall. At most one every 2400 ticks for each player. An alarm breaks it off.
- **Setting** for each player, on the client (`config/villageheart-client.json`), told to the server on joining and on a change: Off, Quiet
  (gaps ×3), Normal, Lots (gaps ÷3). A client that told nothing (one without the mod) counts as Off.
- **The server decides** and sends the villager and the line; the client plays the sound (Voice/Speech slider; the line is the subtitle) and
  moves the villager by the loudness of the voice. The villager's "hrmm" is not played while it talks.
- **Movement**: on top of a resource pack's own animation through Entity Model Features (mouth, brow, nose, head, arms, body), else on
  Minecraft's model (head and arms). Never both.
- **Fresh Animations** (FreshLX) is never in the repository or the jar: the first client start downloads one fixed version from Modrinth,
  checks its SHA-512, switches it on and says so once. Only once: a player who turns it off keeps it off.

### 4.1 Where tools come from: self-made wooden and stone tools (M19a)
**Decision (owner, 2026-11-09):** "I like that smithy unlocks at tier three but before then villagers can make wooden and stone tools
themselves, just slowly, and then the smithy unlocks better tools." Clarified the same day: "They start with wood and as the miners bring
in stone they can start making stone etc." Plan: `docs/plans/M19a.md`.
- **Who**: a hired lumberjack (axe), miner (pickaxe), rancher (sword) or farmer (hoe) whose job chest holds no usable tool for it, or whose
  tool is about to wear out (below 10 % or two work units left), makes its **own** replacement, at every tier from Hamlet up. Demand is
  counted per camp: the worker without a tool makes the missing one; a worker with a working tool never crafts.
- **What**: **stone** (cobblestone, blackstone or cobbled deepslate, and sticks or planks) when the stockpile can afford it, otherwise
  **wooden** (planks, sticks, or logs turned into planks); never copper or better: those are the Smithy's (§5.7, Town). Vanilla recipe
  counts (axe and pickaxe 3 + 2 sticks, hoe 2 + 2, sword 2 + 1; 2 planks make 4 sticks; 1 log makes 4 planks). A usable tool already in
  Storage is fetched instead.
- **Slowly**: at its job block, in its own work time (so it costs that worker's output), wooden **1200** and stone **2400** ticks at level 1
  *(tunable; halved from 2400 and 4800, Kees, 2026-12-16, #38)*, twice the smith's. Saved; pauses overnight and continues. The farmer, whose hoe is only a bonus, makes it only when it
  has nothing else to do.
- **Demand only**: a working tool is never replaced because better material appeared; tools improve as they wear out. A worn tool of the
  same tier is used up before the new one. A usable tool the player puts in the chest always counts and cancels a craft in progress; the
  materials go back to Storage.
- **Progression**: a new village makes wooden tools; a miner's first haul brings enough cobblestone for several stone tools, so from about
  the second day every replacement is stone (with vanilla tool speeds a wooden tool works at half a stone tool's pace and lasts 59 uses
  against 131).
- **Hand-off to the smith (M19)**: once the village has a hired blacksmith at a valid Smithy, new tool demands go to the smith (faster,
  better tiers); a self-craft already started finishes. A worker whose required tool has been missing for 3000 work ticks with no order
  may still make its own. Those 3000 ticks do not count while a smith is working towards that tool (Kees, 2026-12-13, #82).

#### Rules as built (M19a)
- Pure core in `core.gear` (demand per camp and need, the worn line `ToolWear.worn`, `TierChoice.selfMade`, the cancel hysteresis, `SupplyRule`, `SelfCraftPlanner`); glue in `worker.gear` (`SelfCraftJob` is called at the top of each tool job's tick and owns the tick while it fetches or crafts; `SelfCraftSystem` checks every saved craft every 100 ticks).
- **Worn line** (self-craft, lead 0): below the larger of 10 % of the durability, two work units, so a stone axe (131) is replaced at 13 left, a wooden pickaxe (59, 10 per haul) at 19. Within a tier the tool with less left is used first.
- **Fetch and commit**: the worker reserves the planned items, walks to the Storage holding them and withdraws exactly those into its saved record (never into its inventory, so a death or a deposit trip cannot touch them); a withdraw that comes up short puts everything back. Then it works at its job block. A cancel (a fresh tool now covers the slot, the worker was fired or died, the building went) needs two checks 100 ticks apart and refunds the committed items to Storage.
- **Status**: "Making a wooden/stone <tool>"; "Needs axe (no wood)" when it cannot start for lack of material, "Needs axe (no room)" when the chest has no free slot.
- **Not here**: a crafting-table station, bows, shovels and spears, XP for crafting, copper or better (M19).

## 5. Jobs in detail

The work style is **hybrid**. Lumberjacks, farmers, cooks, builders, guards and blacksmiths act in the
world. Miners *go away and come back*: you see them walk to the site, vanish into it for a
while, and come back carrying goods, which are produced from a table.

### 5.1 Lumberjack (Lumber Camp, Chopping Block, *requires axe*)
Finds the nearest **natural tree** in the work area (within 32 blocks of the chopping flag): a log column touching
leaves. It walks there and fells the **whole tree**, all connected logs. Leaves decay as in vanilla.
It collects the drops (logs, saplings, sticks, apples) and **replants a sapling** on the stump spot.
Logs that the player placed are never touched: logs in valid rooms and logs without leaves contact are skipped.
Pace: about 1 log per 2 s at level 1 with a stone axe *(tunable)*.

  Rules as built (M9): a **natural tree** is a 26-connected set of natural logs (`#overworld_natural_logs`; no stripped logs, wood blocks or
  stems) that touches at least 3 non-persistent leaf blocks face to face, whose logs resting on soil (`#dirt`, farmland) all lie inside one
  2x2 footprint at its lowest y, with no log inside a valid building's room (interior or walls, any building type), at most 192 logs, 17
  wide and 48 tall. The base rule is what protects log walls and cabins; a lone log post on soil under 3 or more natural leaves is the one
  documented false positive, and mangroves, trees on sand and trees merged with player logs are skipped. It fells top-down (base last)
  inside the work area (32 blocks horizontally, 16 vertically of the chopping flag, nearest first; a camp with no flag cuts nothing) with a work clock: stone 2.0, copper
  2.5, iron 3.0, gold 6.0, diamond 4.0, netherite 4.5 (wood 1.0; vanilla speed / 2, anchored on stone: 80 work units per log, so stone fells a log in 40 ticks, wood in 80, iron in 27), times level, times needs (`WorkSpeed`). **The axe is in the lumberjack's pocket during the work day** and wears
  out there, 1 durability per log (Unbreaking applies); each lumberjack uses the axe in their own chest, and a second lumberjack does not take from the first. Without an
  axe the status is "Needs axe" (an unreadable chest is unknown, not missing); replanting and collecting still run. No new tree starts after
  day time 5000 (drops despawn after 6000 ticks); a fell in progress is saved with the village (`tree_tasks`) and any lumberjack of the camp
  finishes it. Drops (logs, saplings, sticks, apples) in the work area are collected. The base is replanted with the log's species (one sapling per
  base cell, four for 2x2 trunks) from the worker or the camp chest, after 6000 ticks with any one-cell sapling, and the spot expires after 3 days.
  **A felled tree gives its lumberjack the saplings its own stump still lacks** (backlog-2): leaf drops are random (and oak leaves draw from
  a per-world loot sequence), so six small oaks can give fewer than six saplings in a day; the worker counts its own and the camp chests'
  saplings against the camp's open spots and gets the rest of this stump's cells (none with `block_drops` off). Saplings in Storage and
  saplings lying on the ground are **not** counted, so the rule is "one guaranteed replant per felled stump" (also for a task tree the player
  cut down while the task was open). Leaf saplings are an intended small surplus (kept up to the reserve, the rest handed in to Storage).
  A walker blocked by a plain villager, an iron golem or a wandering trader that just stands in its way (on its next path cells or within a
  block, e.g. an idler in front of a door) asks it to step aside to a spot off the way that it can reach (section 4, Walking: idlers in the
  way). Our own workers are never asked (two walkers settle it by the id step-back rule; a worker standing at its work keeps working), nor
  trading, sleeping, NoAI, leashed or riding ones.
  A worker that cannot hand in its load (Storage full or unreachable) stops cutting. Saplings the open spots need, plus 4, are never handed in.

### 5.2 Farmer (Farmhouse, Composter)
Works the connected farmland of the Farmhouse. The seed is farmland within 24 blocks of a composter; farmland that shares a side, including a step of one block, is included. It harvests **mature** wheat, carrots, potatoes and
beetroots and replants from the yield. It composts surplus seeds into bone meal and uses the bone meal on
young crops. It **does not make new fields** in v1: the player or a Builder's Farm Plot does that. No tool is needed (a hoe gives ×1.25).

  Rules as built: the seed is every farmland cell whose crop cell (the block above) lies within 24 blocks (horizontal, Euclidean,
  inclusive) of a Farmhouse **composter** and within 8 blocks of it in height. From those cells, farmland that shares a side is included, including a step of one block up or down. A two-block rise, a diagonal, or a one-block gap stops the field. Every farmer of the Farmhouse shares one field, capped at 4096 cells nearest to a composter. Exactly four crops, matched by block id: wheat, carrots, potatoes (ripe at age
  7) and beetroots (ripe at 3); torchflowers, pitcher plants, stems, berries and nether wart are never touched. One unit of work is one atomic
  change of one cell: **harvest and replant happen in the same tick** (the seed comes out of the drops, so a full inventory cannot cost the
  replant; the rest of the yield goes to the inventory, what does not fit is dropped and collected later). Units cost 20 ticks (harvest, bone
  meal), 10 (plant, compost) at speed 1.0. Empty farmland is planted with the crop most common around it (ties: wheat, carrots, potatoes,
  beetroots) from the worker's seeds or the Farmhouse chest; it never tills. **Composting is deterministic**: the first seed raises the
  composter to level 1, every further seed adds 3 tenths of a level, so 21 seeds make one bone meal (the mean of vanilla's random composter); the
  farmer takes the bone meal at READY. Seeds above 16 per kind (wheat and beetroot seeds only) are surplus; a farmer composts a batch of 8, or
  anything left when there is nothing else to do. Bone meal goes to young crops, non-beetroot first, lowest age first, nearest the composter.
  The farmer keeps 16 of each seed, 16 carrots and 16 potatoes for replanting, and all its bone meal; the rest of the harvest goes to
  Storage. During work they walk to Storage only when every dumpable crop they carry is at least 32, or one of those crops is a full stack of 64. A full cargo pocket does not send them. A full stack of seeds is stashed in the Farmhouse chest (16 kept). With nothing to harvest they idle at the Farmhouse and deposit at the meeting. A farmer with a full Storage stops harvesting (planting, bone meal and composting go on). A **hoe** in the Farmhouse chest gives a flat
  ×1.25 (any tier, 1 durability per harvest, wears out in the chest); without one the farmer works at ×1.0 and nothing is reported. Every
  worker keeps up to 12 food points of bread, potatoes, carrots and beetroots (vanilla's breeding threshold, bread first) and hands in the rest.

### 5.3 Miner (Mine + Mineshaft, Stonecutter, *requires pickaxe*)
It walks from the Mine to the Mineshaft and disappears inside. It reappears every **2 in-game hours**
with one *haul*, which it delivers to Storage. The haul comes from a table chosen by the shaft's
**deepest point** and the pickaxe tier *(tunable)*:

| Depth band | Per haul at level 1 with a stone pickaxe |
|---|---|
| Y ≥ 40 | 24 cobblestone, 2 coal, 1 raw copper, 30% 1 raw iron |
| 0 ≤ Y < 40 | 18 cobblestone, 2 coal, 2 raw copper, 2 raw iron, 20% redstone, 10% lapis |
| Y < 0 | 18 cobbled deepslate, 1 coal, 3 raw iron, 30% redstone, 20% lapis, 20% raw gold, 2% diamond (iron pick+) |

There is no real tunnelling in v1 (post-v1 idea).

  Rules as built (M16): **"disappears inside"** means the villager stays a loaded entity: at the shaft entrance it is moved to the shaft's
  deepest cell (up the column if that cell is under a fluid or a full block; never the marker cell) and made Invisible, Invulnerable, Silent
  and NoAI (NoAI freezes the vanilla brain, invulnerable mobs are never targeted). The flags it had are saved in its own persistent
  attachment and given back when it comes up at the spot it went down from (or, if that is blocked, the nearest free standable cell within
  2 blocks of the marker; with none it stays hidden and reports "Can't reach the Mineshaft"). `Invisible` is not saved by vanilla, so it is set
  again when the entity loads, and kept while it is down even when a potion of invisibility ends underground; it comes up visible unless it is
  still under such a potion (#24). Players cannot trade with or hit a hidden miner, and lightning does nothing to it (vanilla would make it a
  witch, #24); it is re-pinned to its cell every step (pistons). Firing,
  releasing the village (also while its chunk is unloaded: it comes up when it loads), a conversion or an unreadable trip all bring it up (a
  villager is never left hidden). **2 in-game hours** means
  *underground work time*: a haul costs 4000 work units and a stone pickaxe at level 1 earns 2.0 per tick (2000 ticks; wood 4000, copper 1600, iron
  1333, diamond 1000, netherite 889, gold 667; vanilla speed / 2, anchored on stone), counted in 20-tick steps; the walk to the shaft and the deposit trip are on top, so a real cycle is
  about 2340 ticks. Progress is kept per shaft (reset when the miner uses another one) and overnight: it comes up at 11000 without a haul,
  and no new descent starts after 10400. The pickaxe stays in the Mine chest (M9) and loses 10 durability per haul. The band comes from the
  shaft's deepest Y at its last complete survey (unknown after a restart until the shaft is re-checked: the miner then waits). Diamonds need an iron
  pickaxe or better and Y < 0; every chance entry draws one number from a generator seeded by (world seed, villager UUID, the miner's haul
  counter), so a reload never re-rolls a haul. 4 redstone or lapis per hit, 1 gold, 1 diamond (DESIGN gave no counts). A wooden pickaxe mines only the stone and coal
  entries (#37, Kees 2026-12-18: no copper, iron, redstone, lapis, gold or diamond; `HaulTable.allows`), slower; it still draws the same numbers. What does not fit into the inventory stays pending and is delivered later (never dropped while it lives: a miner that dies or is
  converted drops it where it is, like its pockets, #24); the miner hands in everything but food
  as soon as it is up. A shaft that stops being valid (rails removed) brings the miner up at once with its progress reset; the Mine
  then turns invalid ("Needs a linked Mineshaft") and its miners report "No workstation" until it is fixed. Statuses: "Needs pickaxe",
  "No valid Mineshaft", "Can't reach the Mineshaft", and "Away (mining)" on the Heart screen while it is down (a miner down that cannot come
  up shows "Can't reach the Mineshaft", #24).

### 5.4 Rancher (Barn + Pens, Feed Trough, *an axe or a sword to cull*)
The Rancher replaced the Hunter (#61, owner decision 2026-12-11). It works from a **Barn** (§3.3: at least one Feed Trough and a chest;
one rancher per trough) and keeps the animals of the **Pens** linked to it (§3.3: fenced, one kind, at least 2). The rancher never
touches an animal outside a linked pen, and does not build fences or pens: the player does. A village that never builds a Barn has no
meat except what the player brings in; nothing else changes for it.

- **Every morning, per pen** (`RancherPlanner`, pure; `RancherJob`, glue):
  - **Grow.** A baby within `RANCHER_GROW_WAIT_TICKS` (1200) of growing up is waited for first. Babies need one full day to grow
    (vanilla), so yesterday's babies are adults this morning.
  - **Breed first.** At the start of the work day the rancher feeds every adult that can breed, **in pairs, whatever the limit**. One odd
    adult left over waits. Feed comes from **Storage with no reserve**: wheat for cows and sheep; carrots, potatoes or beetroot for pigs;
    wheat, beetroot, melon or pumpkin seeds for chickens. It fetches exactly what the pairs need. With nothing to feed them, the pen does
    not breed today ("Needs feed"), but the cull still runs. A feed is a real one: the item is used up and the animal falls in love
    (vanilla breeding then does the rest).
  - **Then cull.** Once every fed pair has bred and the babies are born (it waits at most `RANCHER_BREED_WAIT_TICKS`, 700, and never for a lone animal in love; any animal still in love then has its love ended first, so no calf is born once the cull has begun: vanilla's breeding can otherwise pair a parent that has just bred with a lone one, #90), the rancher
    culls **adults only** until the pen is back at its **limit** (1 per 4 floor blocks, 2 to 12, babies counted). Babies are never
    culled, the pen never drops below 2 animals, and 2 adults always stay so the pen breeds again tomorrow. Example: a pen with a limit
    of 8 holds 8 cows; in the morning the 8 breed and 4 calves are born (12); the rancher culls 4 adults, leaving 4 cows and 4 calves;
    next morning the calves are grown and the 8 breed again.
  - Feeding happens once a morning per pen; the cull happens the same morning, right after that pen's breeding. While one pen waits the
    rancher works at the next one. What a pen did today is not saved: after a restart the routine may run again, which is harmless
    (parents are on their breeding cooldown, and a cull only goes down to the limit).
- **Culling needs an axe or a sword** from the Barn chest (the job's tool, `ToolKind.AXE_OR_SWORD`, kept like any camp tool). It wears
  like the Hunter's weapon did: `RANCHER_WEAR_PER_CULL` (5) per animal culled. The Blacksmith and self-crafting make a **stone sword**
  first, as they did for the Hunter (owner decision 2026-11-11, stone before iron). Without one the rancher still feeds, shears and
  collects but does not cull ("Needs axe or sword"); a weapon that turns up later that day is used the same day. The cull is real hits:
  an arm swing every `RANCHER_HIT_TICKS` (20) for the damage a player would deal with that weapon (1 + its attack damage), vanilla death,
  and vanilla drops (raw meat, leather, wool, feathers).
- **Any time of the day**: with shears in the Barn chest (worn 1 per sheep, they wear out) it shears every sheep with wool; without
  shears the sheep keep their wool. It picks up what lies in its pens (the drops of a cull, wool, eggs), on the floor or on the pen's own fence (#87: about half the wool of a
  sheep sheared by the fence pops onto or against the fence). No milking.
- **Hand-in**: everything it picked up goes to Storage (a deposit trip once it has nothing to do at its pens); it keeps only feed. The
  Cook cooks the meat (§5.5). Raw meat is the rancher's product, so it is not kept as food.
- **Statuses**: "Needs axe or sword", "Needs feed", "No valid Pen" (no linked, valid pen), "Can't reach a Pen".
- **XP**: 1 per animal fed, culled or sheared and per pick-up (`WorkUnit.RANCH_WORK`).
- **Old worlds**: a hired Hunter, including one away on a trip (hidden), comes back visible and normal at its spot and loses the job (its
  worker data names a job that no longer exists and is not read; its record is dropped when the village loads). It stays in the village
  and can be hired as a Rancher. Lodge and Flag markers disappear (unknown blocks load as air) and their records are dropped; fletching
  tables stay as plain vanilla blocks.

### 5.5 Cook (Kitchen, Smoker)
It takes raw food from the stockpile, processes it at the Kitchen's smoker and crafting table, and stores the result:
raw meat → cooked; potato → baked potato; 3 wheat → bread; 6 beetroot + bowl → beetroot soup.
Pace: 8 items per in-game hour at level 1. Cooking needs fuel (coal, charcoal or logs) from the stockpile.

**Rules as built (M13).**
- **Mod-side conversion, not the vanilla smoker.** The cook converts the items it carries on a work clock while it stands at its smoker (125 ticks per item at speed 1.0, times level and needs; speed 0 cooks nothing). The smoker only shows it: its `LIT` state is set while the cook works, so the vanilla smoke and crackle play. Items are never parked in the smoker's slots and nothing is ever dropped into the world.
- **Recipes** (a fixed table, `CookRecipes`; component-free stacks only, a renamed beef is a player's item): beef, porkchop, chicken, mutton, rabbit, cod, salmon and potato at the smoker (the village's raw list); 3 wheat to bread and 6 beetroot + a bowl to beetroot soup after a stop at the crafting table. Every recipe costs fuel. Recipes are tried by gain (output nutrition minus input nutrition): beef, porkchop, bread (5), chicken, mutton, salmon, baked potato (4), cod, rabbit, soup.
- **Fuel is heat.** Coal and charcoal are worth 1600, a log 300 (vanilla's furnace burn times); one output item costs 200. Each smoker keeps a saved heat bank, so half a coal is never lost. Fuel is taken from the Storage only (not the Kitchen chest), charcoal and coal before logs. With raw food in stock and no fuel the Villagers tab says "Needs fuel"; with nothing to cook it says "Nothing to cook".
- **Batches.** The cook plans one recipe at a time: at most 8 items, by the inputs, the fuel, the free inventory slots (soup does not stack: at most 5 with an empty inventory) and the time. It reserves the inputs and fuel under its id first, so a second cook or the dinner cannot count on them, withdraws them at the nearest Storage that holds each, cooks, keeps the outputs until the batch is done and then hands everything in. No batch starts that cannot end by 10500 (the food must be in Storage before dinner at 11000); at the end of the work day the cook keeps nothing.
- **Overall rate.** 8 per hour is the rate at the smoker; with the fetch and deposit walks a cook makes about 4 to 5 items an hour.

### 5.6 Guard (Barracks, Grindstone)
- **Shifts**: each guard is on a **day** or a **night** shift. **Up to 3 guards all work nights** (where the mobs are) and there is no day shift; from
  the 4th guard on the day keeps `floor(n / 4)` guards (4-7 guards: 1, 8-11: 2), so nights always have at least 3. **Seniors take the nights** (level,
  then XP); a new guard has the least seniority, so it takes an open day slot and moves to the night as it gains XP or when a night guard falls.
  With no day guard the alarm (below) is the only daytime cover. A Steward can pin a guard to a shift (the Shift button).
  A guard sleeps in a Barracks bed during its off shift, so night-shift guards sleep in the day.
- **On shift**: it patrols between the Heart, Watchtowers and lamp posts. It attacks hostile mobs and raiders inside the claim. During a raid, or when a
  hostile hurts a villager, or when a guard dies, every guard that is not wounded or in training is called on duty.
- **Training**: a **newly hired guard spends one day training** (status "Training"): it spars at the Training Yard for XP (at a village without one it
  drills idle at the Barracks and gains nothing), is not on duty, and is qualified at dusk, so it fights that night. Guards are **hired by day only**: a
  guard that fell at night is replaced the next morning. After its training day, off-shift time while awake is spent sparring too. Guards also earn XP from kills.
- **Starting gear**: a **wooden sword and no armour**. A guard takes better gear only from what the village has (Barracks chest, Storage, later the Smithy).
- **Level perks**: max health **20 / 30 / 40** (a level 1 guard has the vanilla 20; more only from levelling; tunable for M26) and melee damage +0 / +1 / +2 *(tunable)*.
- **Food and healing**: there is **no free regeneration**. A guard carries a small food ration (nutrition points, up to 12) that it withdraws from the
  village's food Storage (so it counts against the food days) when it is low and the guard is off duty or at the Barracks. A hurt guard with no hostile
  near eats one point per 2 seconds and heals 1 health per point. No food in storage means no healing.
- **Retreat**: a guard below 50 % health falls back behind a healthy guard (at least 70 %), eats there and heals, and rejoins the fight at 80 %.
- **Gear**: at the start of each shift it equips the best armour and weapon available in the stockpile
  and Barracks chest (leather < chainmail < iron < diamond), and returns damaged gear when off shift. Archers: see below (#52).
- **Archers** (#52, Kees 2026-12-18, `docs/plans/archers.md`): no new job, a guard with role **Bow** (`core.guard.GuardRole`, Sword by default),
  set with the Role button beside the Shift button (Steward and above, `SetGuardRole`, the shift's permission). The role is saved in the village
  (`guard_roles`, a flat optional RAW_B key; a save without it is all Swords) and goes with a fired guard. Shifts, beds, training, alarm, food and
  retreat are the guards'. **Bow:** for an archer a bow is its weapon and beats any sword (`GuardGear`, ranked by `ArcherRules.bowScore`: Power x3,
  Flame x2, the rest x1, then durability), taken at the start of duty from the Barracks chest or Storage and returned off shift; arrows are unlimited
  (none to pick up) and the bow wears 1 per shot; with no bow it fights with its sword and the tab says "No bow" (a warning). **Position:** it mans
  the Watchtowers and lamp posts (`PatrolPoints.defences`, `ARCHER_MAN_TICKS` 1200 each, also during the alarm); with none it patrols with the
  guards. In a fight it keeps `ARCHER_STANDOFF_MIN`..`_MAX` (8..16) blocks back (`ArcherRules.move`; on its post it only moves to see the target)
  and shoots a mob arrow every `ARCHER_SHOT_TICKS` (30), velocity 1.6, spread 2, base damage 2 + `ARCHER_LEVEL_ARROW_DAMAGE` (0/1/2 by level).
  **Targets** (`ArcherRules.choose`, within `ARCHER_SIGHT` 24 and seen): what hurt it, then a mob that targets or hit (the last 100 ticks) a
  villager, then the nearest; every raider of the village's raid; **never a creeper** (owner rule); fliers too. It holds fire while a villager,
  player or iron golem is on the line (`ArcherRules.clearShot`), and `ArcherArrowFriendlyMixin` cancels an archer's arrow that hits one (no damage,
  no fire). Kills give XP as a guard's.

#### Rules as built (M18)
- **Shifts** (`core.guard.GuardSchedule`): day shift on duty `[0, 12000)`, off `[12000, 13000)` (hand in gear, spar), asleep `[13000, 24000)`; night
  shift off `[0, 1000)`, asleep `[1000, 12000)`, on duty `[12000, 24000)`. Overrides, first wins: wounded goes to bed (even in a raid), a trainee is
  off and awake (never on duty, never sent to bed by the clock), a raid or the alarm puts every guard on duty, a guard that cannot work (strike,
  starving) is off instead of on duty but still sleeps. `ShiftBalancer.assign` ranks the unpinned guards by level, then XP (ties keep the side a guard
  is on, then hiring order, so nothing flaps) and gives the best `n - floor(n / 4)` the night; pinned guards never move and count for their side.
  `GuardSystem` re-ranks every 20 ticks with the XP the village state does not hold.
- **Alarm** (`GuardAlarm`): raised when a hostile hurts a villager in the claim, or when a guard dies (so every sleeping or off-duty guard wakes and
  comes). `refresh` keeps it up every 20 ticks while a hostile that hunts a villager is within 24 blocks of a guard; it ends 600 ticks after the last
  sign of a threat (no flapping). #19 (Kees, 2026-12-18, `core.guard.GuardAlarmRule`): in `refresh` a hostile counts only when it has a walkable
  path to the villager it hunts (planned on a fresh ground navigation with its own door and fence settings, accuracy 1; a zombie outside a closed
  wall ring or across water does not count; a flyer, a swimmer or a spider is taken to reach it), and one hostile counts for at most 2 minutes
  (`GUARD_ALARM_HOSTILE_CAP_TICKS` 2400) from when it first held the alarm. The path answer is kept per hostile for 100 ticks or until its target
  changes, at most 4 paths are planned per refresh, and a hostile unseen for 2400 ticks is forgotten. A villager actually hit still raises it. Wounded guards stay in bed. While it is up the guards gather at its spot. The state is static, so it is cleared when
  a server stops or starts, and the spot is kept with its dimension.
- **Brain**: a guard has its own brain (`GuardBrain`): no panic trigger, no bell reaction, no raid hiding, no HOME acquisition. Activities
  `GUARD_DUTY`, `GUARD_OFF` (the default) and vanilla REST; combat runs in CORE so a guard that is attacked wakes up and fights even when it
  would go to bed (defend beats wounded and sleep). Night-shift guards sleep by day with vanilla `SleepInBed`, which has no time-of-day check.
- **Beds**: the mod holds the POI ticket of every Barracks bed, so no ordinary villager takes a guard's bed; each guard gets a bed of its own
  Barracks (`GuardBeds.assign`) and `HOME` is set by `GuardSystem` every 20 ticks. A guard below 30 % health goes to bed (hysteresis: back at 80 %),
  but a guard with no bed never counts as wounded. A bed does not heal: food does.
- **Food** (`core.guard.GuardRation`, `GuardRations`): the ration is in the guard's attachment (`ration`, nutrition points, cap 12). #113 (Kees,
  2026-12-18, `GuardRation.fetchesFood`): below 6 points the guard **walks to the nearest Storage chest holding cooked food**
  (`Stockpiles.nearestContainerHolding`) and takes it from that chest (`withdrawFirstFrom`, one item at a time, up to 4) when it stands within 2.5
  blocks of it. Off duty whenever it is low (a guard in bed gets up for it: `Guards.activityFor` gives OFF, then back to bed); on duty only when the
  ration is empty and no hostile is within 10 blocks; never while the alarm is up or a raid has called the guards. `GuardSystem` decides every 20
  ticks, `GuardRuntime` walks (mode FOOD, before the gear trip and the patrol). Nothing in Storage, or a chest it cannot reach, is retried after 200
  ticks, as before. A hurt guard with no hostile within 10
  blocks (and a retreating guard behind its ally) eats one point per 40 ticks for 1 health, asleep or awake. `work.guard.ration_items`,
  `ration_points` and `food_eaten` count it. The food leaves Storage, so it counts against the food days.
- **Combat**: the villager gets a real `ATTACK_DAMAGE` attribute (a mod registration for every villager), so vanilla `doHurtTarget` gives the
  sword's damage, enchantments and kill credit. Targets: hostiles and raiders inside the claim (24 blocks of sight), neutral mobs only when they
  hunt a villager; **creepers are ignored** (guards are melee) and flying mobs are never chosen. A kill in the claim is 5 XP; a sword wears per
  hit, worn armour per hit taken (vanilla's rule). A guard that a different hostile hurts switches to it. A guard below 50 % health with a healthy
  awake guard (at least 70 %) within 32 blocks falls back to within 5 blocks of it, eats and holds the line there, defending itself only against what
  reaches it, and fights again at 80 % (`work.guard.retreats`); with nobody to fall back to it fights on.
  A duel of one level-1 guard (wooden sword, no armour) against one zombie is a test (`guardBeatsOneZombie`): the guard must win (no health bound: a wooden sword takes 5 hits at vanilla damage and the health left varies from 2 to 20; owner decision 2026-11-11).
- **Gear**: worn on the villager with a guaranteed drop (a dead guard drops it intact; a converted guard's gear drops and the zombie villager
  wears nothing). A hired guard gets a wooden sword (a trainee keeps it; a fired guard hands it in with the rest). At the start of duty and every 1200
  ticks a guard plans one pick per slot, strictly better than what it wears, from the Barracks
  chest and the stockpile (leather < copper < chainmail = gold < iron < diamond < netherite by armour value; swords by attack damage), reserves
  it and fetches it; off shift it hands everything back to the Barracks chest (else Storage, else the ground). **Enchantments are not ranked**
  (they are no attribute modifiers) and **armour is invisible** on the villager model (v1: only the held sword shows).
- **Patrol**: the Heart, then a **door point** three cells outside every valid room's door (a guard is a hired worker, and workers are never
  asked to step aside, so a guard must not dwell in a doorway), then the finished Lamp Posts and Watchtowers. A closed fence gate on the way is
  opened by the guard (see below).
- **Training** (`core.guard.GuardTraining`, `GuardData.trainingUntil`): `Workers.hire` refuses a guard from day time 12000 to 24000
  (`HireRefusal.GUARD_AT_NIGHT`); a hire sets `trainingUntil` to dusk (12000) of that day. Until then `GuardSchedule` gives the trainee OFF, it
  spars at the valid Training Yard linked to its Barracks (one XP per 40 ticks) or stands at the Barracks, and the Villagers tab shows "Training".
  After it is qualified, off shift with a valid Training Yard a guard spars at its work pace the same way. Level perks are permanent attribute
  modifiers (`villageheart:guard_health`, `villageheart:guard_damage`), saved with the entity. Hiring and firing keep the health the guard has
  (clamped to the new max): a fire and a hire is no free heal.
- **Raid call-up**: `RaidCheck` (a raid that is not over or stopped, with its centre or a raider in the claim; `getRaidAt` alone matches any
  raid within 96 blocks). M25 replaces the answer through `RaidCheck.setSource`.

### 5.7 Blacksmith (Smithy, Blast Furnace), Town tier
- **Smelts** raw iron, copper and gold from the stockpile into ingots (it uses fuel).
- **Makes gear** from stockpile ingots and leather: iron tools, iron armour and leather armour. It keeps
  a *(tunable)* target, such as "2 spare iron axes, 1 set of armour per guard", and works towards it.
- **Repairs** tools and armour returned to the Smithy chest with ingots.
- **Builds iron golems**: 36 iron ingots + 1 carved pumpkin, 1 in-game day of work. The cap is 1 golem per 5
  villagers. Vanilla villager golem spawning is **disabled inside the claim**, so golems come from the Smithy.
- **Repairs golems**: golems below 50% health walk to the Smithy, and the Blacksmith uses ingots to heal them
  (25 HP per ingot, as in vanilla). A golem stays in a raid and goes for repair after it (#20).
- Before the Smithy (and whenever no smith is hired), workers make their own wooden and stone tools (§4.1, M19a); a hired smith takes
  over new tool demands.

#### Rules as built (M19)
- **On demand only.** A hired blacksmith at a valid Smithy makes a tool or a piece of armour when a slot is missing or worn out. A working tool is never replaced and never upgraded, and the smith does not keep spares. The tier is the best the stockpile can afford (wood, stone, copper, iron, diamond). The exception is the hoe and the hunter's sword, whose pace does not depend on the tier: the smith makes those in stone before iron, to save iron (orchestrator decision 2026-11-11). Diamonds are spent only when every other demanding slot is already iron or better and the diamonds left after the cost are strictly more than `SMITH_DIAMOND_RESERVE` (5). Gold, chainmail, netherite and shovels are not crafted. Logs are fuel, not tool material: a self-crafter can turn logs into a wooden tool, the smith cannot.
- **Times and shapes.** Vanilla counts. Tools: axe and pickaxe 3 heads + 2 sticks, hoe 2 + 2, sword 2 + 1. Armour: 5 / 8 / 7 / 4 (head, chest, legs, feet) for leather, copper, iron and diamond. Work ticks at speed 1: tools 600 / 1200 / 1800 / 2400 / 4800 (wood through diamond), armour 600 / 1800 / 2400 / 4800 (leather has no stone row). A stick batch is 2 planks to 4 sticks. Smelting is 100 ticks an item and 200 heat; coal and charcoal are 1600, and the cook keeps a reserve of 3200.
- **Demand.** `GearDemandPlanner` orders one slot at a time, per camp: a missing required pickaxe, then a guard's sword, then guard armour, then a worn tool, then a hoe. An open order, including a self-crafter's, occupies that slot. A usable tool already in Storage is fetched instead of crafted, even when nothing is left to craft a new one. A worn tool that a delivery replaces is put in the Smithy chest; a self-crafter puts a worn tool in Storage.
- **Hand-off.** `SmithServiceImpl` is registered while a blacksmith stands at a valid Smithy. New self-crafts stop. One that has already started is not cancelled and runs to the end. A missing required tool with no open order for 3000 work ticks still falls back to a self-craft (`SupplyRule`). **Owner decision (Kees, 2026-12-13, #82):** that clock waits while a smith is working towards the tool, so a busy smith gets to the order. A smith counts as working towards it while it is on a job (not idle), not stuck on a walk, able to work (not too hungry), and its last plan found the stockpile able to make that tool (`SupplyRule.smithWorking`, `SmithServiceImpl.busyWith`). When none is, the clock runs: a stuck, starving or idle smith, or one with nothing to make it from, still lets the worker make its own. Neither side takes the other's order key.
- **Delivery.** The finished tool goes to that camp's chest. If the walk gives up within 3 blocks (a coworker on the last cell), the smith still puts it in. A full chest sends the tool to Storage, the Villagers tab keeps "<building> chest is full" until the 1200-tick backoff ends, and then the smith tries again. An unknown camp (the building cannot be read) pauses a committed craft; it does not cancel it.
- **Repair.** One ingot or one leather restores a quarter of the max durability, floored (`RepairRules`). A remainder smaller than that quarter costs nothing. Wood and stone are replaced, not repaired. The smith repairs in the Smithy chest, and fetches damaged gear from the Barracks and Storage.
- **Golems.** 36 iron ingots and 1 carved pumpkin, 8000 work ticks, standing at the anvil. The new golem is player-created and waits on a 2×2 pad three to six blocks outside the door. The cap is `golems + builds < population / 5`, and every golem in the claim counts. Vanilla `spawnGolemIfNeeded` is cancelled inside the claim and 8 blocks past it, only when the villager would really have tried; a carved pumpkin, a spawn egg and a command still work. Below half health a golem walks to the Smithy and is healed 25 per ingot, but not while it has a target or a raid is on the village (`RaidCheck`, the guards' answer: a raid not over or stopped with its centre or a raider in the claim, or a tracked raid or siege); a golem already on the way turns back (#20). Iron golems never keep a creeper as a target. A build stopped by an unregistered Smithy gives its materials back to Storage, else drops them at the marker; while the marker's chunk is not loaded and Storage cannot take all of them, the build record stays and the refund waits for the chunk (#25).
- **Night.** Smelting, a committed craft and a golem build pause outside work hours `[1000, 9000)` and continue the next morning. The walk back from Storage stays uncommitted, so a tool put in the camp chest cancels an order that has not started. If that walk cannot reach the furnace, the craft is saved from where the smith stands, and it still pauses at dusk. Two furnaces an equal distance from two anvils each take the anvil on their own column, so both smiths can craft at once. Progress is saved every 200 ticks and when the smith stops. Stepping the day clock backward leaves the smith out of work; stepping it forward to the next morning does not.

### 5.8 Builder (Builder's Hut, Builder's Table)
- A Steward crafts one **Blueprint Book** (a book and two paper). A new village's book is empty. Owner and Steward
  enter the shared sandbox from the Builder's Table, save named plans (up to 100), and pick one from the book.
  A plan is placed as a see-through hologram of its real blocks. The book is not used up, and Storage does not have
  to hold the blocks yet. Any number of sites may be placed. The builder finishes them as the blocks arrive. **V**
  draws a blue outline of placed plans that are not finished (up to 256 on screen). The Buildings tab still lists eight.
- The Builder's Table lists village plans and builds, and can cancel a build. **Get a Blueprint Book** is free, is shown
  only when the player has no book (any slot, either hand), and gives an empty book. The old single-use `villageheart:blueprint`
  item stays registered so old worlds load, is not obtainable, and turns into a book (armed with the same plan while that
  plan exists) wherever it is found in an inventory (`LegacyBlueprints`, every 20 ticks). Get a book, Cancel, Enter sandbox,
  Save, Edit, Reset and Delete are Steward or Owner. Leaving the sandbox needs no rank (the table button or `/leavesandbox`).
- **Pending holograms.** A player holding the book (either hand) sees every placed-and-unfinished village plan as a faint blue
  hologram of what is still to build (`PendingBuilds`: village plans only, oldest first, at most 32, drawn within 96 blocks;
  `PendingBuildsSync` sends the list when it changes, and an empty one when the book is put away). The picture of the plan being
  placed is brighter. The **V** outline is separate.
- **The builder crafts.** When the next material of a build is missing from Storage but can be made from raw Storage items that no
  other build has reserved, the build system plans a craft chain (`CraftChain`, over the vanilla crafting and furnace recipes in
  `CraftBook`: fewest steps, then fewest items, at most 4 slots of raw items and one stack) and reserves its raw items and fuel
  under the build (`CraftOrders`). The chain may also strip wood (#79, Kees 2026-12-13): one log makes one stripped log and one wood one
  stripped wood, any wood type, at the crafting table like a craft, no axe needed (`CraftChain.strips`); stripped wood can also come
  from 4 stripped logs (the vanilla recipe). The builder fetches them, walks to the hut's crafting table (a craft is 40 work units) and
  furnace (a smelt is 200 units, the furnace shown lit, fuel from the same heat bank as the cook), and carries the product for the
  build. No fuel or not enough raw material: no order, and the build waits with its usual "Needs ..." line. The Builder's Hut needs a
  crafting table and a furnace beside the Builder's Table and the chest.

**Decisions (owner, 2026-12-06):** the Blueprint Book is the only blueprint item; holding it shows pending plans as holograms;
builders craft and smelt what a plan needs from raw Storage materials; the Builder's Hut needs a crafting table and a furnace.
- The builder **reserves materials** in the stockpile, fetches them, clears natural blocks (dirt, stone,
  plants and leaves, with drops returned to the stockpile) and places blocks layer by layer. It will
  **never break player-placed blocks**: a site that overlaps a valid room or claimed building is refused.
- Pace: one block per 3.5 seconds at level 1 (70 ticks; faster with level). If materials run out, it pauses and the reason appears on the Buildings tab.
- **Stock plans** (houses, job cottages, farm plot, wall, gate, lamp post, watchtower) are removed from the book and
  the table. Their data stays as hidden fixtures so a stock build already running on an old save finishes, and so
  tests have a house. Players cannot start one.

**Player blueprints** (`docs/plans/player-blueprints.md`):
- **Sandbox.** One per world, shared by the village's Owner and Stewards, entered only from the Builder's Table:
  creative with flight, a 32x32 grass floor, 50 blocks tall, barriers around and above. No entities other than
  players (and tamed pets and falling blocks), no random ticks, portals do not work, and the Heart screen is refused.
- **Nothing crosses over.** On entry the player's position, game mode, inventory, ender chest, experience, health,
  food and effects are saved on the player and the player is emptied. Any way out (the table button, the command,
  death, a teleport, losing the rank, a released village) gives that record back and discards what they held in the
  sandbox. A disconnect or server restart inside keeps both; they come back in the sandbox.
- **Capture** keeps placed blocks only: never air or entities, not the untouched grass floor (replaced grass is kept).
  Containers are saved empty. Growth, honey, charges, signals and waterlogging are reset; potted plants become empty
  pots; flowing liquid is skipped (a source costs its bucket). Markers, the Village Heart and blocks a survival
  village cannot obtain are left out, and the save says how many.
- **Book.** Up to 100 plans with names up to 32 characters, in `VillageState` (`player_plans` on RAW_B). Saving under
  an existing name replaces that plan. Save, Reset, and Delete (when used inside) clear the grass; Edit loads a plan
  back onto it. A build keeps its own copy of the plan, so editing or deleting it does not change a running build.
- **Placement.** The hologram follows the look until a click locks it. Arrow keys nudge one block (up = away from the
  player, down = toward, left/right = sideways). Sneak-use rotates. A second click confirms. An invalid site stays
  visible in red and cannot be confirmed. Plans may stand right against each other (walls are stamps; nothing
  stretches).
- **Building.** Only the touched cells are cleared and built; air inside a plan is not cleared. The builder still works
  from outside the site and may reach farther for the far cells of a large plan.
- A plan is only blocks: no building type, no marker, no furniture the player did not build. The player places markers
  afterwards. Player walls, gates and lamps are not recorded as defences (no siege lure, patrol point or repair).

**Rules as built (M20)** (`docs/plans/M20.md`; the stock plans below are now hidden fixtures):
- "5x5" means a 5x5 floor inside the walls (a 7x7 shell): a 5x5 outside gives 9 floor cells, under the House minimum of 12. Small House: 49 cobblestone, 119 planks, a door, a bed, a torch and the House marker (172 placements, the door and the bed one step each); Storage Shed: the same shell with two chests; Farm Plot: 11x11, 80 farmland (placed moist, moisture 7) around one water source (from a bucket, placed last, the bucket comes back), 39 fences and a gate.
- A blueprint is data in `core.blueprint` (palette, layers, `base`, anchor, front), parsed once; rotation about the anchor in 90 degree steps (vanilla's position rule, `BlockState.rotate` for the states). An L1 test runs the real `RoomScanner` and `BuildingRules` over both houses in all four rotations.
- Anyone in the claim may read the Builder's Table; its actions need `Permission.START_BLUEPRINT` (Steward). The site check (`SiteRules`) uses touched cells only (a hollow plan does not load or clear its interior).
- "Natural" = in `#villageheart:builder_clearable` (dirt, stone, sand, snow, replaceable plants, flowers, saplings, leaves, coal/iron/copper ore, a few crops of the wild) and, for leaves, not persistent (a player placed it), with no fluid and no block entity. The builder never breaks anything else; it stops on such a block that appears later ("glass in the way at ...", retried every 5 s). Known gap: dirt, stone or sand a player placed outside any marked room cannot be told from terrain and may be cleared (its drops go to Storage). The same holds for a player's pumpkin or melon patch (both are in the tag as crops of the wild).
- A natural cell is only cleared when nothing of a player rests on it: the site check (rule 11b, `SiteSupport`) refuses a site where a block outside the touched cells would lose its support (a torch, ladder, door, sign, rail or lantern on or against a cell the build clears, found by asking `canSurvive` with the cell as air) or a hanging entity (item frame, painting) is attached to one, naming the thing and its cell ("torch at (x, y, z) would fall: it rests on the site"). The builder asks the same before every clear step; a thing attached after the confirm stops the build with "torch in the way at (x, y, z)" and nothing is broken. Natural neighbours that pop or fall with the cell (flowers, sand) are not protected.
- The builder reserves the whole build's materials (keyed by the build id, oldest build first, one wood type when possible, transient like all reservations), fetches about a stack at a time, clears (top layer first, drops to Storage), places layer by layer from the bottom in perimeter order, then torches, then water, then a check pass that puts back anything a player removed, and the marker last, so the room is complete when it is first checked. It works only from the ring of columns around the site, never from inside it; one that gets stuck inside (up on a low wall) walks out to the nearest ring column before it goes anywhere else, and so does one whose own body is in the cell it has to fill. 1 action per second at level 1.
- A pause names the first material in step order that is short ("Needs 12 more planks"); it resumes by itself within a refresh (100 ticks) plus the walk after the planks arrive. Cancelling keeps the placed blocks and loses the blueprint; firing a builder hands the materials it carries back to Storage; a dead builder's carried materials are lost (vanilla villagers drop nothing), the shortfall is reserved again.

**Rules as built (M21)** (`docs/plans/M21.md`). Wall, Gate, Lamp Post and Watchtower can no longer be started; what is
already built (and a build already running) keeps these rules:
- **Two-click lines.** Wall Segment and Gate are LINE blueprints (`mode LINE`). With one in hand: click 1 sets the start (a short grass or snow click means the block below), click 2 sets the end, straight along x or z and at most 32 blocks including both ends (a gate at least 5): a diagonal is "A wall must run straight along x or z (n off the line)", a long one "Too long: 33 blocks (max 32)", a short gate "Too short: 4 blocks (min 5)", and the start is kept so the next click is another end. A good line is checked with the same twelve rules as any site and shown green or red as dust along its outline. A click on the shown line confirms, any other click is a new end (to shorten a line, sneak-click to clear the start and begin again). `/villageheart build line <wall_segment|gate> <from> <to>` is the same for operators.
- **Level, no terrain following.** The whole line is level at the start's ground height (the ok text says "level at y 65"). Higher ground inside the box is natural and is cleared; a block of a player there refuses as usual. Lower ground is the new rule 11c FOOTING ("No ground under (x, y, z): defences need level ground"): every ground cell under a defence must be solid (a dirt path or farmland counts, short grass and snow layer do not). A sloped wall is several segments.
- **Defences may touch** each other (wall end to end, a corner, a lamp beside a wall) but never overlap; a House still keeps a block of room from a pending defence. A builder never stands in a column that belongs to another pending build.
- **Wall:** 3 high cobblestone, 3 per block (a 20-long wall is 60). **Gate:** the same wall with a centred 3-wide opening: closed fence gates at the bottom, one block of air above, a cobblestone lintel on top, so a player passes (2 high) when a gate is opened and a closed gate cannot be jumped. A gate costs 3 per block minus 6 cobblestone and 3 fence gates. **Hired workers and guards open and close the village's fence gates as they pass, like doors; mobs still cannot** (M18, human decision 2026-11-09): a closed ring of wall with only gates no longer cuts workers off. A gate opens only inside the claim, never while a hostile mob is within 8 blocks of it (a guard that is fighting may), never when redstone powers it, and is closed again as soon as nobody needs it (see §12).
- **Lamp Post:** 2 fences and a lantern (it stands on the post). Vanilla refuses a natural monster spawn in a cell with block light above 0 (the overworld's limit), the lantern's 15 falls by one per block along x + z and up: on level ground every cell within 12 steps (a diamond, not a circle) is safe. Not stopped: pillager patrols, slimes, phantoms, drowned, spawners, raids, mobs walking in. Walls and houses shade the light.
- **Watchtower** (Town): a 3x3 cobblestone shaft 5 high with a ladder inside, an entrance 2 high on the front, a 5x5 plank platform with the ladder's hole and a fence rail round it: 38 cobblestone, 24 planks, 16 fences, 6 ladders. The centre cell above the ladder hole is left as it is (out of the builder's reach from the ring).
- **Patrol points.** A finished defence is saved with the village (`VillageState.defences`, at most 128, in finish order). A Lamp Post or Watchtower has a patrol point: the first walkable cell next to it (lamp: in front of the post; tower: in front of the entrance), found again at every query. A Wall or a Gate is recorded too, with its length and the cells the build placed, but it has no patrol point and no key block, so a missing block does not drop it (M25). A ravager or a vindicator that belongs to the village's tracked raid breaks the defence cells between it and where it is going (stone in two hits of 6, a gate in two hits of 4) and walks through the opening. At night, or during a siege, a zombie with no target is walked toward the nearest villager with no line-of-sight test and breaks the wall in its way (stone 1 a hit, 12 hits; a gate 2 a hit, 4 hits). When the wall blocks its path it walks that path to the end, the outside spot nearest the villager, and breaks in there, not wherever it first touched the wall (`core.siege.Lure.handOff`). A mob hits only the wall block one ahead of it at its feet or head height (`BreachChoice`), measured from the ground it stands over, not from where it is in a jump or a fall, and it stops when it leaves that spot. So a trench two deep in front of the wall protects it, even though the wall's bottom block is in reach from the trench floor. A creeper with no target walks to the nearest wall or gate and lights beside it. The blast is spent on the defence cells (the target and the one above or below, neighbours cracked) and still hurts entities; houses and other blocks stay. A creeper chasing a player keeps the vanilla crater. Guards and iron golems do not hunt it. At most 24 zombies and creepers are lured, and at most 2 siege paths run in one tick. A hired builder repairs a breached gate, then breached stone, then a crack at half the block's health or more, then a lighter crack, before starting a new build. The material comes from Storage (cobblestone, or any fence gate). A heavy crack costs one cobblestone and the block stays; a light crack is free. A missing watchtower ladder is repaired the same way. Nothing is repaired during a raid or a siege: a hired worker other than a guard stands in the shelter activity until that threat record is cleared. The Heart lists a raid, then a siege, then damaged walls. The first breach says "The wall of %s was breached" at most once a minute, and the last repair says "The walls of %s are repaired" (M25, track B; beds, doors and the death log are track A). A lamp or tower record goes when its lantern or one of its two ladders is gone (checked every 200 ticks in loaded chunks). `dev.villageheart.defence.Defences.patrolPoints(server)` lists the lamp and tower points for the guards (M18).

### 5.9 Merchant (Market, Market Stall): caravans
The merchant is the village's import and export agent (#91, plan `docs/plans/caravans.md`, approved by Kees on 2026-12-17; it replaces the
M22 stall sales). Every 4 days the merchants load a caravan with the goods the player chose, walk out of the village and come back 3 days
later with emeralds and the goods the player bought from the listings of made-up rival towns. There are no real trade partners. Unemployed
villagers keep their vanilla trades; a hired merchant has none. A village with no merchant sells nothing.

Rules as built (phase 1, the caravan; phase 2, contracts, at the end of this section):
- **The cycle** (`core.market.CaravanClock`), at the start of work (day time 1000) on a new overworld day index. A village with a merchant
  and no caravan has a **prep day**: each merchant moves its share of the surplus from Storage into its own Market chest (the Market needs a
  chest per merchant, #88), and the village is told "The caravan leaves tomorrow: check its chest." The player can add or take out goods
  all day. The next morning the caravan **departs**; it is **away 3 days** and is **back on the morning of the 4th day**, which is the next
  prep day. A day change counts the days that passed going forward and one day going back (`/time set` back cannot break it); with
  `advance_time` off nothing moves. With no merchant left a prep day ends without a trip.
- **Export rules** per item (`ExportRules`): Keep N (Sell all = keep 0) or Never. Without a rule of its own: tools, weapons and armour (anything
  with durability) are never sold; food keeps the village's food days of nutrition, shared by all food (the Overview's adults x 10 + children
  x 5); everything else keeps the item reserve. The two old M22 reserves on the claim (3 days, 64 items; Stockpile tab, `market reserves`) are
  these defaults. Only plain stacks with a value move (renamed, enchanted or damaged items stay), never what builds and cooks have claimed.
  When the surplus is bigger than the chest, the most valuable goods per slot (value x stack size) go first. What does not fit goes back to
  Storage.
- **Departure**. Each merchant in the world loads its own chest: every plain stack with a value, at most one chest (27 stacks); goods the
  last trip brought home are left in the chest up to their count, so uncollected imports are not sold back by accident. Accepted contracts'
  goods load first (below) and take the caravan's slots before the sale goods. The sale is settled at that moment at the living prices, lot by lot, minus the exchange fee of the best
  merchant level (2% / 1.5% / 1%); the fraction of an emerald is carried to the next trip. The shopping list is paid from the treasury, top
  first; a listing the treasury cannot pay or the chests cannot carry is dropped (message). The chests' room for imports leaves space for
  what the posted contracts may bring home on this caravan. Merchants get XP per emerald traded
  (`WorkUnit.TRADE_MADE`, shared). The robbery is rolled now (seeded) and told at the return.
- **Leaving the world.** The merchants walk out: through the gate nearest the Market when the village has gates (the village walker), then in
  hops toward a spot 50 blocks past the claim edge, out from the Heart toward that gate (or the Market). A merchant leaves the world at the
  spot, or after 2400 ticks (about 2 minutes) wherever it is, so a caravan never gets stuck. The guard leaves when the merchants are gone.
  Each traveller's whole entity is saved with the claim (SNBT in `CaravanState.away`) and the entity is discarded, never killed. While away
  it keeps its worker record, is paid, counts toward population and tier, and is not a dinner eater. A copy that loads in the world while
  its saved copy is away (a crash between saves) is removed; one still walking out when its chunk loads leaves.
- **The return.** The travellers come back with the same UUID, name, level, inventory and memories, at the spot they left from when that
  chunk is ticking, else above their job block. The emeralds go to the treasury (paying strikers at once), the imports go into the
  merchants' chests (then Storage, then the ground). Robbed: the goods sold and bought are lost and the merchants come home safely with
  nothing.
- **Guards.** "Send a guard" is a switch on the Trade tab (on by default). With one guard the caravan is never robbed; with none, 1 trip in 4
  is robbed (`Balance.CARAVAN_ROB_CHANCE`, seeded from the world seed and the trip). The guard taken is the lowest-level day-shift guard in
  the world, else a night-shift guard; it is away for the 3 days. With no guard hired the tab says "Unguarded".
- **Values** (`ItemValues`). Every item obtainable in survival has a value in emeralds. Raw items (every natural block and drop) come from a
  hand-made table (`RawValues`, on the M22 scale: 8 logs, 20 cobblestone or wheat to an emerald); made items are worth their cheapest
  recipe: the ingredients plus a 10% craft bonus (none for packing 2x2 or 3x3 of one item), smelting adds an eighth of a coal, a stonecutter
  divides the block. The server's recipes are read once per load. Recipe loops end (values only go down, at most 32 passes); creative-only
  items, component-only items (potions, enchanted books, maps) and the emerald itself have no value and never travel.
- **Living prices** (`LivingPrices`). One price per item for buying and selling: value x town factor x e^pressure. The village's selling
  floods an item (pressure down) and its buying pushes it up, by one step per item, where a step moves the price by e for every 32 emeralds'
  worth (clamped per item); a lot is paid the integral of the price, so later lots in one trip sell lower and the same goods bought and sold
  back lose only the fee. The pressure keeps 70% a day and is clamped to +-1.5. Each cycle 2-4 rival towns roll an event on a common or
  uncommon good: a glut (x0.6-0.8, tag **Sale**, rumour "A caravan from Ashford flooded the market with wheat.") or a shortage (x1.3-1.6,
  **In demand**). **Flooded** is the village's own selling; arrows show up or down since the last caravan.
- **Listings** (`TownListings`), rolled on each prep day: 4-6 made-up towns list 6-12 goods each (one more per merchant level above 1), one
  stack at most, priced at what buying them costs at the living price. Half of the common raws are always listed (alternating halves), so any
  common raw can be bought within two cycles. Rare goods (diamonds, name tags, saddles ...) only for a Town or a level 3 merchant. Buying a
  listing removes it.
- **Breaking the Heart mid-trip** brings the caravan home at once: the travellers come back, unsold goods go back into their chests and the
  shopping money back to the treasury, which then drops as items as before.
- **Saved state**: claim key `caravan` (`CaravanState`: the clock, rules, shopping list, guard switch, prices, listings, the trip, the away
  villagers, the last result, the carried fraction), flat and optional, written only when it differs from a fresh caravan; a broken entry
  drops only itself. The old `market` key keeps the reserves (its sales ledger is read and no longer used).
- **Trade tab** (Heart): the caravan's state, the guard switch, orders and their chest slots and cost, the last trip (a short line, the
  whole result in its tooltip) and the rumour on its own line (every rumour of the cycle in its tooltip); the village's goods (stock on
  hand first, then ruled items) with the price of a full stack (the item's max stack size, one item for what does not stack; at most one
  decimal under 10, whole numbers from 10; `core.market.PriceFormat`; the exact price of one item in the tooltip), arrow, tag colour and
  rule, and a search box; the town listings as count and item with the price in its tag's colour (the listing carries its item's tag,
  display only) and the town in the tooltip, the shopping list marked. The Owner and Stewards change rules, orders and the guard switch (`Permission.SET_TRADE`); Residents view it.
- Every number is in `Balance` (`CARAVAN_*`) and is a first guess for playtest. `/villageheart market status` shows the caravan's state.

Contracts (phase 2, steps 9 and 10; `core.market.Contracts`, `ContractBook`, `Contract`, `PostedContract`):
- **Offered contracts** (the towns ask the village). On each prep day, with the listings, 3 made-up towns offer a contract (seeded from the
  world seed and the cycle): a mix of goods by caravan N, for a reward in emeralds. Difficulty by tier: a Hamlet gets easy ones (1-2 common
  raws, 4-10 emeralds' worth each, reward x1.5), a Village medium (2-3 common or uncommon goods, 8-16 each, x2), a Town hard (2-4 goods,
  12-24 each, x2.5: uncommon and rare trade goods, and always one obscure block, a valued 64-stack block that is not a trade good and is
  worth at most 4 emeralds). A good is at most 2 stacks. The reward is the goods' value at today's living price x the multiplier, rounded
  up. Each offer is due on the caravan 2 or 3 trips ahead (the next caravan is 1 ahead). Offers are replaced on each prep day; the village
  may hold at most 2 accepted contracts at once. Accepted contracts cannot be dropped.
- **Delivery.** At departure the accepted contracts' goods (soonest due first) are taken from the merchants' chests first, then from Storage
  (free goods only, never what builds and cooks have claimed, whatever the export rules), inside the caravan's slots. Any caravan up to the
  due one may carry them. At its return what arrived counts. In full: the reward, paid at the return of the caravan that completed it. At
  the due caravan's return, in part: half the reward rate for the share delivered (share by each good's value). Nothing: a charge of 25% of
  the reward from the treasury. Rewards are emeralds only, paid like sales (striker pay included). A robbed caravan delivers nothing; if it
  was the due caravan the contract settles on what arrived before (missed if nothing). A caravan that does not leave (no merchant in the
  world) closes the contracts due on it with nothing delivered.
- **Posted contracts** (the village asks the towns). Any item with a value, a count, a total price in emeralds (the tab offers a share of
  today's price: 50% to 200%) and the caravan it is due on, 1 to 3 ahead. The whole price is taken from the treasury at posting and held.
  The returns of every caravan from the next one to the due one fill part or all of what is open, in posting order: an offer at or above
  today's price fills in full; below it fills (offer / price)^2 of what is open (half price: a quarter). Rare goods (the Town-tier trade
  goods) need 1.5x today's price to fill in full. Filled goods are paid from the held money at the offered price and push the price up like
  buying. They come home in the caravan chests like the imports (then Storage); the open goods take import room in the chests on each
  caravan that may fill them, and posting is refused when they would not fit beside the shopping list. After the due caravan's return (or
  once everything is filled) the money for the unfilled part comes back. Cancelling before the next caravan leaves gives back everything;
  after that a posted contract cannot be cancelled. At most 3 at once. A robbed caravan loses that trip's filled goods (they were paid for),
  but the money for the unfilled part still comes back after the due caravan.
- **Breaking the Heart**: contract goods on the road go back into the chests, the posted contracts' held money goes back to the treasury
  (which then drops), and offered and accepted contracts lapse with no charge.
- **Saved** in the `caravan` key as flat optional keys: `contract_offers`, `contracts` (accepted), `posted`, `next_posted_id`; the trip's
  `deliveries` and the result's `contract_rewards`, `contract_charges`, `posted_items`. A phase-1 caravan reads with no contracts; a broken
  contract drops only itself.
- **Trade tab**: the right column switches between the towns' goods and the contracts (the towns' offers and the accepted ones with their
  goods, each icon with its count beside it, reward and due caravan; the posted ones with filled / count, the emeralds held and due
  caravan; tooltips explain each, with the price of one item; the column scrolls). While it shows the contracts, the price list leaves out
  its rule column and the contracts column takes the room. The price list
  also carries the towns' trade goods at stock 0, shown only while searching, so a contract can be posted for goods the village has none
  of. Buttons: Qty, price share, Due and Post for the selected goods; Accept for a selected offer; Cancel for a posted one while it can be
  cancelled. The last trip line adds the contracts' rewards, charges and posted goods. Same permissions (`SET_TRADE`).
- Every number is in `Balance` (`CARAVAN_CONTRACT_*`, `CARAVAN_POSTED_*`).

## 6. Economy

- **Stockpile** = the combined contents of every chest and barrel inside valid **Storage** buildings.
  The player can open these chests normally. Workers put new goods in the nearest Storage with space.
  Building chests (tools, inputs) are *not* part of the stockpile.
  If all Storage is full, workers keep the goods in their inventory and stop gathering (shown as an alert).
  Rules as built (M6): the stockpile is a *live view* over the chests and barrels (chest, trapped chest and copper chests;
  not ender chests or shulker boxes) that the latest scan of a valid Storage lists; nothing is stored in the mod, so it can
  never drift from the chests.
  - A chest that is also in the scan of any other room building (a House, a Lumber Camp's tool chest, even in a wall shared
    with a Storage) is *not* stockpile. A Storage that ends up with no readable container is "unknown", not full.
    Right after a restart a Storage is unknown while a neighbouring room building (marker within 32 blocks) has no scan yet.
  - A double chest is two containers (each half has its own 27 slots); a half outside the room is not part of the stockpile.
  - Items are the same only with equal components (a renamed paper, an enchanted book or a damaged sword is a separate item).
  - *Nearest* Storage = nearest door (straight line) among those with space for that item; a deposit spills into the next
    nearest. Fill order inside a Storage: partial stacks first, then empty slots, in container then slot order. The worker
    walks to a spot beside the container that order would write first, and puts one item in every 5 ticks. The spot is an
    open side at the container's height, or else the floor beside it one block lower (`Balance.CHEST_REACH_BELOW`): the top
    chest of a two-high stack is filled from the floor in front of the stack. A container with neither is skipped for the
    next one in fill order, then the next Storage; with room only in such containers the worker shows "Storage unreachable"
    (#76). What does not fit is returned to the caller. Withdraw takes from the nearest Storage that has the item.
  - **Storage full** alert = no empty slot in any readable Storage, or a deposit that found no room within the last 10 s
    after it saw every Storage (an unread or unknown chest does not count as proof of full).
    It means "no empty slot", not per item: a partial stack can still take more of its item. *No Storage* alert when the
    village has no valid Storage. Shulker boxes and bundles count as one item, their contents are not counted (v1).
  - Reservations (a worker or build claims items, M20) are claims, not locks: the items stay in the chests.
- **Food**: villagers eat at **dinner (tick 11000)**. Each villager needs **10 nutrition** per day, using vanilla
  food values (bread 5, baked potato 5, cooked beef 8, carrot 3, apple 4, raw meat counts as its vanilla raw
  value). The best foods are eaten first, cooked before raw. Children need half.
  *Food days left* = stockpile nutrition ÷ (population × 10).
  Rules as built (M11):
  - **Abstract dinner.** At 11000 the village system takes every villager's meal straight out of the Storage chests (`Stockpiles.withdraw`),
    wherever they stand; nobody walks. Eaters = every living, loaded villager in the claim sphere (workers, unemployed, nitwits, children);
    unloaded ones keep their state (no catch-up). Food in a villager's own inventory is never eaten. Reserved items (M20) are never eaten.
    A day jump over the whole window (`/time add`) skips that dinner; `/time set` back re-serves it (`last_dinner_day` is compared with `!=`).
    Sleeping through a thunderstorm before 11000 also skips it. `last_dinner_day` is saved with the claim.
  - **At the tavern** (#116) dinner is the same abstract meal. A goer in its tavern who ate shows it: it holds one item it ate (the one it
    ate most of) for 3 seconds with the eating sound and crumbs, then puts it away; it is Cheerful the next morning (§4). No food or drink
    is stocked in the tavern.
  - **One player sleeps for the server** (Kees, 2026-12-05). With the mod installed, one player in bed skips the night (or a
    thunderstorm) for everyone, village member or not. Vanilla's `players_sleeping_percentage` rule is ignored
    (`SleepStatusMixin`, `Balance.SLEEPERS_TO_SKIP_NIGHT`). A skipped night is the same jump as in singleplayer.
  - **Need and order.** Adult 10, child (baby) 5. Best food first: prepared before raw (raw = beef, porkchop, chicken, mutton, rabbit, cod,
    salmon, potato), then nutrition, saturation, item id. Never eaten (= item tag `villageheart:not_village_food`): rotten flesh, spider eye,
    poisonous potato, pufferfish, suspicious stew, chorus fruit, golden apple, enchanted golden apple, golden carrot. Eaters: the hungriest
    first, then workers in hiring order, adults before children, UUID. A villager eats until it has 10 (a second beef overshoots) or, when
    the food left cannot cover its need, nothing at all. Stews leave their bowl in the Storage.
  - **Hunger** is a per-villager attachment (`villageheart:diet`, saved, claim-scoped). A missed dinner adds a day, a meal resets it.
    1 missed dinner: work speed x0.5; 2 or more: the worker stops working (status "Too hungry to work"; deposit trips still run).
    Nobody ever dies of hunger. `WorkerData.needs` is a derived copy written only by the needs system.
  - **Housing.** A worker is housed when its bed (HOME) is in a valid House (or its own building, M18); unhoused = x0.75. Every 100 ticks an
    awake unhoused worker moves into the nearest free House bed, else the nearest awake non-worker's; workers never take each other's beds.
  - *Food days left* uses the real daily need (adults x10 + children x5).
- **Treasury**: emeralds deposited at the Heart (Resident+). The Owner and Stewards can withdraw.
- **Wages**: paid at **dawn**: **1 / 1 / 2 emeralds** per day for levels 1 / 2 / 3 *(tunable)*. If the treasury is short,
  workers are paid in hiring order, and the rest strike for the day.
  Rules as built (M12):
  - **Deposit** = right-click the Heart with emeralds in the main hand: the whole stack goes in (as much as fits under 100 000), for Owner, Steward
    and Resident; a Visitor gets a message and the Overview opens instead. Sneaking with an item skips the block (vanilla). "Deposit all" on the
    Overview takes every emerald in the inventory. **Withdraw 1 / 64** (Overview, Owner and Stewards) puts emeralds in the inventory (what does not fit drops at
    the player). Any emerald counts (a renamed one loses its name). Every deposit and withdraw is one INFO log line with the player's name.
  - **Dawn** = the first tick of a new day index (`floorDiv(dayTime, 24000)`, also where sleeping lands). It runs once per index change and only while
    the Heart chunk is loaded: no catch-up for skipped days or unloaded time, `/time set` back pays once. A new claim or an old save starts at today
    (no instant charge). With `advance_time` off nobody is paid. `VillageDawn.register(id, listener)` lets later milestones react to the same dawn
    (after wages, with the pre- and post-wage treasury in `PayResult`).
  - **Pay rule.** Every registered worker, loaded or not (its level is mirrored in `WorkerRecord.level`), in hiring order; a worker whose wage fits what
    is left is paid, one that does not strikes **and the walk goes on** (a cheaper later worker can still be paid). Owed wages are never carried over.
  - **Strike** = on today's unpaid list. A striker's work speed is 0 (all jobs, via `needs.paid`). During the work day they wander inside the claim and do not deliver; they still go home and sleep. The row says "On strike"
    and it outranks hunger. **Every treasury increase** (deposit, the `treasury add` and `set` commands, a caravan's return) pays the strikers at
    their wage as charged at dawn, in hiring order, at once. **A hire is charged at once** (a fresh hire strikes when the treasury cannot pay), so
    firing at dusk and hiring again at dawn is no free day; a worker already paid today costs nothing to hire again the same day.
  - **Overview.** Treasury, "Wages tomorrow: N emeralds" (red when the treasury is short), a danger line "N workers are on strike" and a warning "Treasury
    short: X of Y". Alerts are ordered severity first (danger, then warning), so the five-line cap never hides a strike.
  - The treasury is capped at 100 000 emeralds (`Balance.MAX_TREASURY`). `/villageheart treasury get|add n|set n` (op) is the admin and test way in.
- **Simulation is frozen when the village's chunks are unloaded**, as in vanilla. There is no catch-up. Dinner and
  dawn events fire only while the Heart chunk is loaded.
  - The L3 harness models the player who keeps a village alive: a force-loaded square over the claim, centred on the Heart, plus a moving
    ticket around every hired worker, like a player's simulation distance. Without it, a worker that wanders past a fixed square freezes. That
    is a harness artefact that a nearby player never sees. Such a worker is still reported: its farthest distance from the Heart is a metric and
    is asserted under the 150-block walk-home limit (docs/TESTING.md, "Ticking area").

## 7. Population growth
At each dawn, if there is **≥1 free bed** in a valid House, **food days left ≥3**, and ≥2 adult villagers who are fed
and housed, the mod makes two of them willing to breed (vanilla breeding). The cap is 1 birth per day.
Babies are normal vanilla villagers and can be hired as adults.

Rules as built (M23):
- **No vanilla breeding inside the claim.** `Villager.canBreed` (and `getBreedOffspring`, the one place a villager baby is made) is gated by
  `growth.BreedingGate`: a villager standing in the claim sphere can breed only as a parent of today's licence. Feeding villagers bread does
  nothing there. Outside the claim vanilla is untouched, except that a villager outside cannot take a bed inside the claim (the make-love
  hook gives it back). The only birth path left is the licence; `GrowthStats.unlicensedBirths` counts any other and stays 0.
- **The dawn decision** (`VillageDawn` listener `villageheart:growth`, after the moods; `core.growth.GrowthRules`): checked in this order,
  *nobody* (no adult resident), *no free House bed* (a bed head of a valid House, loaded, nobody in it, a HOME POI with a free ticket),
  *low food* (the Overview's food days, adults 10 and babies 5 a day, must be >= `GROWTH_MIN_FOOD_DAYS` = 3.0), *too few ready* (an adult is
  ready when it is fed, housed in a valid House or its own building, and its vanilla breeding cooldown is over). Then the two ready adults
  with the highest average mood (§4.3) get the licence, a tie going to the two closest to each other; a pair that lapsed `CANNOT_MEET` in the last 3 days is skipped while another pair exists. One
  licence a day, and a parent is on a 6000-tick cooldown after a birth.
- **The baby's bed** is the free House bed nearest to the pair's midpoint; its POI ticket is taken at dawn (so no homeless villager and no
  re-homing takes it) and handed to vanilla's make-love behaviour, which makes it the baby's HOME. Vanilla would take the first free bed in
  range, which may be no House bed.
- **Courtship** (`growth.Courtship`): once both parents are awake and in their IDLE activity with at least 400 ticks of that window left
  (`core.growth.CourtshipWindow`: workers 0-1000; unemployed 10-9000 and 11000-12000 with a bell; professionals 10-2000 and the evening),
  they walk to each other; within 4 blocks and in sight, the initiator (lower UUID) gets `BREED_TARGET` and vanilla's `VillagerMakeLove`
  runs (hearts, then the baby). Their food level is topped up to the breeding threshold for the run (the dinner the village already paid for)
  and restored if the licence lapses. A licence lapses at the next dawn, when a parent dies, leaves or is away, when the pair cannot meet
  in 400 ticks of window time, after 3 seeds, or when the claim is released; each time the reserved bed is given back.
- **Vanilla's occasional abort** (BACKLOG "T-L2-14 breeding retry windows") has a root cause: the pair "reaches" each other at block
  offset 2 (Manhattan) and stands up to 3 blocks apart, but the birth tick needs sqrt(5); nothing moves them closer. For licensed pairs the
  walk uses close-enough 1 and the behaviour walks them together again when the gap is too big. Measured with `breedingAbortProbe`
  (docs/archive/build-phase/PROGRESS.md).
- Saved state is on the world claim (`growth`: licence, last birth day, births total, failed pairs), not in `VillageState`.

## 8. Threats and survival
- **Night mobs** (vanilla): villagers go indoors at night (vanilla behaviour). Guards on night shift patrol.
  Lamp posts and walls reduce spawns and access.
- **Raids** (vanilla Bad Omen raids). The Heart screen shows a raid alert, all guards come on duty,
  golems fight, and workers go indoors.
  As built (M25 track A, step 2): a raid counts when it is still going and its centre or a raider is inside the claim
  (the 80-block sphere, the edge included). The tracker latches that raid by its vanilla id; a different id does not
  replace it. Victory beats a loss, and a loss beats a stop or an over raid; a raid that vanishes is gone. The alert
  line is danger: coming, the wave and how many raiders are left, or between waves. The Overview shows that line,
  and every loaded qualified guard is called on duty. A random raid rolls once a day at day time 1000 while
  `villageheart:random_raids` is on (default on). A young village gets a short one. A random victory pays the
  treasury once. A scripted raid does not add those extra raiders. An on-duty guard follows a raider of the
  tracked raid up to 32 blocks past the claim, with or without a sight line. A direct path that stops at the wall
  walks to the nearest gate first. The walk out to a gate still counts as closing, and a kill inside that margin
  counts as the guard's.
  As built (step 3): a worker shelters in its own House bed, else the nearest free House bed, else the nearest
  valid room's inside door. A worker who is already asleep at home stays there. *(Changed by #118, below: a miner underground now comes up.)*
  Owner decisions of 2026-11-11: **everyone shelters.** When a raid or a zombie siege starts the village bell is rung and
  every villager in the claim, hired or not, goes indoors (own House bed, a free House bed, the nearest valid room, and as a last
  resort its own bed anywhere). Guards that are not training and not wounded stay out and fight; hired workers go back to work
  and the rest back to their day when it is over. **A lead-up warns the players.** Before a random raid or a siege, players within
  96 blocks of the Heart get ominous chat lines in **gold** spread over the hours before it (`Balance.WARNING_LEAD_TICKS`). When a
  **raid** starts they get the big on-screen title "A raid is starting!" (fade 10/70/20 ticks in `Balance`) and one **bold red** chat
  line ("Raiders are attacking the village!"); when a **siege** starts they get one bold red chat line ("The dead are coming!") and
  **no title**. Both starts ring the village bell (owner, 2026-11-12). **Stuck raiders are the one removal.** A raider of the tracked
  raid with no progress toward the village for 12000 ticks and nobody within 16 blocks glows and the players are told; 1200 ticks
  later it flees (smoke, removed, counted as lost, not as a kill) so the wave can advance. A raider that moves closer, fights or
  has someone near is never removed, and nothing ever moves, pulls or kills a raider to finish a raid.
  The online owner, stewards and residents are the ones who hear a raid.
  **Chunks the threats load** (#107): the siege loads the chunk of a spawn cell that is not entity-ticking yet, and a pending raid with
  a player near loads the 3×3 chunks round 16 points 100 blocks from the Heart, where vanilla looks for its spawns. Each is held by the
  mod's own ticket (`villageheart:threat_chunk`, `ThreatChunks`: the level of a force-load, never saved with the world). The siege lets
  its chunks go when it ends (or when no group is left to spawn and no siege runs), the raid ring when no raid is pending with a player
  near and no raid runs at the Heart. A ticket nobody refreshes for `THREAT_CHUNK_TICKET_TICKS` (1200 loaded ticks) runs out on its
  own, so a claim broken mid-siege leaves nothing behind. Before, both used `/forceload`-style force-loading and never let go, so those
  chunks stayed loaded and ticking for good and were saved with the world. Chunks an older version force-loaded cannot be told apart
  from a player's `/forceload` (nothing recorded which were the mod's), so they are left alone.
  **Shelter at home** (#118, Kees 2026-12-18; this changes the owner rule "everyone shelters" of 2026-11-11, with his yes): when a raid or a
  siege starts every villager in the claim, hired or not, runs **straight** to its house (own House bed's room, else a free House bed's room,
  else the nearest valid room, else its own bed anywhere, as before): nothing is taken to Storage first, and a miner underground comes up at once
  (its progress kept, as at the end of the day) and goes home too. **Inside it walks about** from one floor cell of that room to another every
  3 to 7 seconds (`core.raid.ShelterStroll`, `SHELTER_STROLL_TICKS`; never onto the furniture; Minecraft's own walker on a path that stays in the room,
  so no way round a jam leads out of the door; another walker does not ask it to step aside), never out of the room, and **the door stays shut** while it shelters
  (closed again whenever nobody stands in the doorway). An unhired villager's brain is held in the shelter, and later the celebration, so its
  schedule does not pull it out (sleep is let through). Guards and archers that are not training or wounded still fight.
  **After a threat ends** (#112, Kees 2026-12-18, `core.raid.Celebration`; widened to unhired villagers by #118): when the tracker closes a raid
  as a VICTORY, or a siege ends, every loaded villager of the village still in SHELTER, hired or not (never a guard), celebrates: the mod's
  `villageheart:celebrate` activity (`worker/CelebrateAtBell`, `worker/Celebrations`; its fireworks hurt nobody; an unhired villager's brain gets the same behaviour,
  held by `UnhiredShelter`); then hired workers go back to work and the rest to their day. It walks to its own meeting spot round the village bell (beside the bell if that cannot be
  reached, else where it stands); within the meeting radius its `CELEBRATE_TICKS` (600, about 30 s) begin, during which it jumps (1 in 20 a tick),
  plays the villager's celebrate sound (1 in 100) and, under open sky, lets off a firework (1 in 200), as vanilla villagers do after a raid. A
  worker that has not reached the bell `CELEBRATE_WALK_TICKS` (1200) after the end gives up. A new threat, the walk home (11000) or bedtime, or
  being asleep ends it at once; then the worker follows its day again. A lost, stopped or vanished raid is not celebrated. Runtime only (not saved).
- **Hunger and homelessness**: these slow or stop work (§4). Villagers **do not die** of either.
- **Out of a wall** (`WorkerUnstick`, once a second): a villager in the claim whose body is inside a solid block (a trunk grown round it, a block put where it stood) is moved to the nearest cell within 3 blocks where it fits and has ground below. Hired workers since M11 (not one hidden away on a trip); every other villager in the claim, unhired or a baby, since #33, when it is suffocating (its head inside a block; one only pressed against a block is left alone; they died there: the `in_wall` deaths of the 30-day `full` simulation). One riding something is left alone.
- Deaths are tracked (cause and day) for the Overview tab and the simulation metrics. Residents and above also get a chat line with the villager’s name, job, and the block they died on.
  As built (M25 steps 1 and 4): the village keeps the last 32 (cause, day, whether it was in the claim, and whether
  a raid was on). A hired worker is logged wherever they die. Any other villager is logged only inside the claim.
  A conversion within one tick is the same loss as the death, whichever event arrives first. A witch conversion is
  lightning. A cure is not a death. The Overview shows the last three of those rows.
- **Sieges and walls** (M25): inside a claim, vanilla's zombie siege is replaced by the mod's while `villageheart:sieges`
  is on (default on). A Hamlet does not get one. The first zombies spawn at day time 18000. `villageheart:siege_damage`
  (default on) lets zombies, raiders and creepers damage a recorded wall or gate. Gates are the weak point. A hired
  builder repairs those cells from Storage. The Heart lists the siege and the damaged walls. A group whose spawn chunk
  is not entity-ticking yet is tried again for 20 ticks, then skipped.

## 9. Progression: village tiers

| Tier | Reached when | Unlocks |
|---|---|---|
| **Hamlet** | Heart placed | House, Storage, Farmhouse, Lumber Camp, Kitchen. Job level cap 1 |
| **Village** | population ≥6, ≥3 workers, valid Storage + Farmhouse + Kitchen, fed 3 days in a row | Builder's Hut, Mine + Mineshaft, Barn + Pens, Barracks + Training Yard, Market. Blueprint Book and player plans. Level cap 2 |
| **Town** | population ≥12, ≥8 workers, ≥2 guards, fed 7 days in a row, treasury ≥32 at some dawn | Smithy (golems, gear). Level cap 3 |

The tier never goes down in v1. The Overview tab shows each goal's progress.

As built (M14): the check runs once at every dawn, after wages, and the tier goes up at most one step per dawn. Population is the Overview's number (loaded villagers in the claim, babies included, plus registered workers that are not loaded there). Workers are all registered workers, strikers included. A fed day is a dinner where every diner was fed (children included); a hungry dinner resets the streak to 0, a day without a dinner leaves it alone. The treasury goal counts the purse after wages at a dawn and is sticky ("at some dawn"). On a tier-up members get a chat line and a sound, and every building is re-checked at once.
At every tier, tool workers make their own wooden and stone tools (§4.1); the Smithy (Town) adds better tools.

## 10. UI

### Heart screen (right-click the Heart, or press J anywhere): a book

As built in #148 (Kees 2026-12-20, `docs/plans/heart-book.md`): the screen is an open leather book of two parchment pages (320 x 200 GUI
pixels, `textures/gui/heart_book.png` from `scripts/art/heart_book.py`), centred, with Done underneath. Coloured bookmark ribbons on the right
edge replace the row of tabs: **Village** (the Overview below), **People** (Villagers and Population together), **Buildings**, **Stores** (the
Stockpile), **Market** (Trade), **Members** (Ranks), **Guide**, **Charts** (#139); a Map comes later as one more ribbon. Each ribbon has its own colour and icon (the Guide's is rose with a
scroll); grey is only for a locked one. Each is a two-page spread with the
same information and actions as the tab it replaces. Switching to another bookmark plays the vanilla page-turn sound (`BOOK_PAGE_TURN`); the
open one does not. Ctrl+1..8 open the bookmarks in order. A bookmark the viewer may not open (the old tab rules: Village and Guide for
everyone, Members for the Owner and Stewards, the rest for Residents and above) is a grey ribbon with the old "locked" tooltip, and a click
on it does nothing. Writing is dark ink without a shadow; green, red, amber, gold and blue are darker versions with the same meanings. Lists
scroll inside their page and draw whole lines only (never half a line at the foot). A scroll stops only at the top of a row (a list
entry; a line on the villager page), so the first row always starts at the top of its area and no hole opens where a row is hidden: the
mouse wheel moves one row a notch, the end is the first row from which the rest shows whole, and showing a row moves the least that shows
it (`core/heart/ScrollStops`). Nothing is cut off, and nothing is shortened with "…" (Kees, 2026-12-21: "the market one has words cut
off"): a name too long for its row goes on to a second line and the row grows for it (People, Stores, the Market's goods and the towns'
listings), a long goal name or title wraps, and a button label too long for the page has a shorter designed wording (the long one in its
tooltip); the layout check fails on any writing that ends in "…" or is wider than its room; a count of one reads singular ("1 day", "1 player"). A screen smaller than the book plus Done (372 x 232 GUI pixels) draws the book scaled down, and mouse positions go
through the same scale. The rules (bookmarks, gates, the page turn, the layout) are `core/heart/HeartBook`.

**Charts** (#139): the village's numbers over time, for whoever may read the Heart's details (Residents and above). Nothing in the game
reads them.
- *What is written down.* One row at each dawn, after wages, tiers, appeal, mood and growth: population, workers, food days, treasury (after wages),
  babies, wage bill, births, deaths, settlers, caravan emeralds (sales and contract rewards), appeal and average mood. The day is the one that just ended.
  The first row only notes where the running counters stand, so an old save's earlier deaths and trips are not put on one day. No dawn comes
  while the Heart's chunk is unloaded, so those days have no row; what was counted then lands on the next one. Reputation is left out.
  The appeal is the village score as it stood at that dawn; the outdoors part of it is surveyed after the dawn, so it runs one day behind.
- *How long.* The last `Balance.HISTORY_DAYS` (120) rows, in the order they came, also when `/time set` turns the day back.
- *The page.* Left: every number with a tick; population, workers, food days and treasury are ticked first (`Series.shownFirst`). Right: one
  strip per ticked number over the same days, each from 0 to its own highest value, because one scale would flatten the small numbers. The line
  breaks over days that were not recorded. Pointing at a day shows its numbers on the left. Marks under the strips: red for a raid or a
  siege, dark for a death. Ranges: 7 days, 30 days, all. The choice is not kept when the book closes. No sharing or export.
- *Sent* only when the bookmark is opened (`HistoryRequestPayload`), never in the Heart's snapshot; an open page does not refresh.
- *Saved* on the world claim under the flat optional key `history` (the village's own two key groups are full): the days, their marks, and one
  column per series under its id. "Not recorded" is -1 and never reads as 0. A new series is one more `Series` constant: old rows have no
  value for it. Unknown ids are skipped, and a broken column loses only itself. Releasing the Heart forgets the history; packing it keeps it.
The art (#155, Kees 2026-12-21, `docs/plans/heart-book-art.md`), all hand-drawn pixel grids from `scripts/art/heart_book.py`: a leather cover
with gold corner pieces and clasps, torn older leaves under the pages, a dark spine with crossed thread stitches; a red wax seal with a heart on
the bottom-right corner and a village map scrap (an X for the Heart) out of the left side, decoration only and never over the writing. Each
spread's left page opens with a title row: the title's first letter twice its size in a gold-framed box of the bookmark's colour, the rest
of the title (the Village's is the village's name), the bookmark's ink sketch at the right end, a drawn divider under it; the left page's
writing starts under it (`HeartBook.leftBody`). A right page with nothing chosen (People, Buildings, Members) shows a bigger sketch where its
writing leaves room. Each page's main action is a red ribbon banner (`BannerButton`): Village Deposit all; People Assign and Move here;
Buildings Check now; Market Order and Post; Members Transfer ownership. The Heart's icons are brown ink drawings with one accent colour
(`InkArt`); status keeps green, red and amber. Item pictures stay items. Other screens keep their art.
The spreads: Village: tier, goals (one line each, the count right-aligned, a bar under a counted goal) and recent deaths, Move the Heart and Voices (§4.4)
at the foot of the left page | Needs you (the alerts; those that do not fit above Today are one "(+N more)" line with the rest in its
tooltip), the village's appeal (§3.5), Today (the average mood and the most common complaint (§4.3), population and beds, workers, food days, treasury, wages tomorrow), the treasury buttons. People: everyone, grouped
(workers by job, no job, children; Living or Remembered) with a status mark | the chosen villager's page (job, level bar, fed / bed / paid, what
it is doing, team, mood and its reasons (§4.3), traits, friends, dislikes, family, life story; it scrolls) with its buttons at the foot, or with nobody chosen what every
worker is doing. Buildings: the list with a status mark | the chosen building (place, valid or not, slots or containers, a House's appeal, what it needs, Check
now), or the builds in progress. Stores: the goods | totals, free slots, food days, the market line, the keep controls. Market: your goods
(the whole page scrolls with them), search and the guard switch at the foot | the caravan's lines at the top (five short lines, each led by an
ink icon and designed to fit whole in every state, `core/heart/CaravanLines`: a cart, where the caravan is; a shield, its guard; a chest, the
orders, their slots and cost; a scroll, the last trip; a quill, how many towns sent news. Names stay in the tooltips, which have the whole
sentence), then Towns or Contracts, with the rule, Order and contract buttons at the foot. Members: players with rank icon and online dot | the chosen player, the rank buttons and Transfer. Guide: the next
step and the task list | the chosen task with its steps and recipe. The old tab indexes stay (append-only); People answers to both 1 and 7.

The tabs it replaced, as they were specified:
- **Overview**: name and tier, next-tier goal checklist, population/beds, workers/slots, food days left,
  treasury and tomorrow's wage bill, and alerts (raid, starving, storage full, strikes, invalid buildings).
- **Villagers**: a list with name, job, level, XP bar, needs icons (fed, housed, paid), current activity and the team effect (#132).
  Actions: assign job (then pick the building, each with the villager's team effect there), fire, set guard shift, move (§4.2).
- **Population** (#132, Residents and above; drawn right after Villagers, its index appended): every villager sorted by name with job and
  level (or Unemployed, Baby, Nitwit) and both traits; a Living / Remembered switch. Click a row for its page: job, days in the village,
  the traits with (i) tooltips, family (names clickable), best friend, up to 3 more friends and up to 3 dislikes with their scores, and the
  life story (scrolls). The lists travel in their own payload beside the snapshot; a page is asked for when it is opened. On a narrow window
  each tab is as wide as its label plus an equal share of the rest, so no tab label is cut.
- **Buildings**: every marker, with type, position, valid or invalid and the reasons, worker slots used
  ("No slots" when the site is invalid),
  and an active blueprint with its missing materials.
  As built in M20: a "Builds" section under the buildings lists each build in progress (blueprint, where, "Building: 50%", what it is short of, the builder's name); Residents and above see it (at most 8 rows).
  The Builder's Table has its own screen (village plans with their material list and what Storage could still give, Take, the builds with Cancel, and the sandbox buttons).
- **Stockpile**: item totals across Storage, food nutrition total, and surplus reserve settings.
  As built in M22: a third header line shows the market (since #91 "Last caravan brought N emeralds", or "No merchant: nothing is sold" while the storage alert is not showing); an item
  count is green when a merchant is hired and the next caravan would take some of it (tooltip "Up to N for sale above the reserve"; for food the numbers share one spare, so it is not a
  sum); the bar at the bottom reads `Keep: food [-] 3 days [+]   other items [-16] 64 each [+16]` (buttons for a Steward or Owner, the values for
  Residents); these are the caravan's default export rules. The buttons send the absolute new pair, so a double click cannot drift.
- **Trade** (#91): the merchants' caravan, prices, export rules, town listings and the shopping list (section 5.9).
- **Ranks** (Owner and Stewards): players and their ranks.
- **Guide**: the path from a new claim to a Town, one small step at a time. A building is craft the marker, then make the
  building count. The field comes after the Farmhouse. The wall, gate, lamp post and watchtower steps are hidden unless
  already done, because player plans are not recorded defences. Craft steps check off when that item is in an inventory. While playing, the next
  three tasks sit on the left under an underlined Tasks, numbered. H, beside that word, folds the list. Checking a step off plays the advancement sound. In the Heart, click a task for its steps
  and, when it is a craft, the recipe. Three lines can sit above the list when the village is waiting on the player: emeralds before
  dawn, a planted field for a hired farmer, and a Training Yard for a hired guard. A Visitor can read this tab.

As built in M24: the fifth tab lists the Owner and every player the village has seen (online ones with a green dot), with their rank; the Owner or a Steward picks a row, then
`[Steward] [Resident] [Visitor]` or `[Transfer ownership]` (a second click on `[Confirm: give to X]` sends it, its tooltip says "give the village to X"; only a Steward or Resident can receive it).
Only the Owner's and Stewards' snapshots carry the list, so other players never receive other players' UUIDs. For a Steward the buttons they may not use are greyed out with the reason (their own row, another Steward, Make Steward, Transfer ownership).

As built in M8 (`docs/plans/M8.md`): the screen is a slotless menu (`ExtendedScreenHandlerType`) opened by right-clicking the claimed Heart with any item
(not while sneaking with an item: vanilla keeps that for placing). The server sends each viewer a full snapshot at most once a second and only when it
changed; a Visitor's snapshot holds the Overview only (no villager, building or stock data is sent). Actions (assign, fire, check now) are
client-to-server payloads that the server re-checks (rate limit, open screen, current village, rank re-read every time, villager and building looked up
in the Heart's dimension only). The screen is drawn for a 427 x 240 GUI (854 x 480 at GUI scale 2); the book, ribbons and lists are our own drawing (#148).
Population counts loaded villagers plus recorded workers that are not loaded. Food days use 10 nutrition per adult and 5 per baby a day,
times each villager's appetite (Glutton ×1.2, Light Eater ×0.8, #132);
foods in `#villageheart:not_village_food` do not count.

As built (heart-key, `docs/plans/heart-key.md`): J (rebindable, Controls under "Village Heart") opens the same screen from anywhere, in any
dimension, when no other screen is open. The client sends `OpenHeartPayload` (rate-limited per player); the server opens the menu of the world's
village with the Heart's own level and position, or says "You have no village yet." on the action bar. Distance no longer closes the menu or
rejects an action: it closes only when the village is released (breaking the Heart releases it) or claimed again, and every action keeps the
other checks (rate limit, current village, rank re-read, villager and building looked up in the Heart's dimension). A Visitor still sees the
Overview only. Far from home the snapshot only knows villagers in loaded chunks, so the hire list may be empty while recorded workers show.

As built (M25): the Overview lists a raid first (danger: coming, the wave, or between waves), then a zombie siege
("Zombie siege! N zombies left"), then damaged walls ("Walls damaged: N broken, N cracked", warning, or danger during
a raid or a siege, and "(no builder)" when nobody is hired to repair). The Villagers tab shows "Repairing" while the
builder's line is that. Recent deaths are at most three rows.

### In the world
- Marker colours (grey, red, green). Right-clicking a marker prints its validation report.
- Particles for work-site status (chopping, hauling).
- A see-through hologram of the plan's blocks while placing (red when the site is refused).

## 11. Explicitly OUT of v1
- Fire, lightning strikes, crop blight, seasons
- Real tunnel mining and minecart logistics (the cosmetic minecart haul was dropped, #130)
- Multiple villages per world, founding a village without a bell
- Marriage and couples (#141). Personalities, relationships and families came with #132: Kees lifted this line on 2026-12-18
- Custom villager models and animations (vanilla models + held items + particles only). Talking (4.3, #162) moves the model that is there
- Copying a build from the overworld; stretch-to-length walls; auto markers; more than one sandbox per village
- Bow-wielding guards, ranged combat AI
- Catch-up simulation while chunks are unloaded
- Config UI (the balance values are in code; a config file is allowed if it is cheap)

## 12. Technical notes for implementers
- **Core first**: rules, rates, tiers, needs, wages, food, blueprint data, room flood fill (over a
  `BlockView`-style interface with a fake grid in tests) and haul tables live in `dev.villageheart.core`
  and are unit-tested.
- **Villager control is the riskiest part.** Villagers use the `Brain` system, not goal selectors. The first
  jobs milestone starts with a spike to choose the approach: (a) add mod activities and behaviours to the
  villager brain via mixin, or (b) a separate mod-driven task runner that suspends the brain while
  working. Write the decision down in this file. Either way, reserving workstations means handling the
  POI system so that vanilla villagers cannot claim job blocks inside mod buildings.
  **Decision (M7 spike, 2026-11-07): (a), a brain mixin.** One mixin at the head of `Villager.registerBrainGoals` gives
  hired villagers a mod-built brain: the vanilla door, panic, raid, bell, home and sleep behaviours, plus mod work
  activities, and none of vanilla's job-site/profession behaviours (`ResetProfession` otherwise resets a mod profession
  within 200 ticks). Unhired villagers keep the untouched vanilla brain. The day shape stays in `core` (no data timeline).
  (b) was rejected: with the brain suspended a worker cannot open doors (stuck at a closed door in the spike), and it
  would still need a mixin. Workstations in valid buildings are reserved by the mod holding their POI ticket, with a
  retrying reconcile that evicts vanilla claimants (POI updates are deferred by the server). Mod professions have
  `heldJobSite`/`acquirableJobSite` = none and no trade table. Evidence and details: `docs/plans/M7.md` §3.1.
- **Gate opening (M18).** Vanilla types a closed fence gate `PathType.FENCE` (a wall for every mob), while a closed wooden door is
  `DOOR_WOOD_CLOSED`, which `WalkNodeEvaluator.getPathTypeWithinMobBB` turns into `WALKABLE_DOOR` for a mob that can open doors (villagers
  can), and vanilla's `InteractWithDoor` opens a door when the path reaches it. Two more mixins give gates the same treatment for hired
  workers and guards only: `WalkNodeEvaluatorMixin` redirects the per-cell path type so an eligible walker sees a gate as `DOOR_WOOD_CLOSED`
  (`GatePaths.mayPass`: a hired villager, a gate inside the claim, not powered, no hostile within 8 blocks unless an engaged guard that is not retreating), and
  `NodeEvaluatorAccess` reads the mob being planned for. `GateTraffic` (CORE of the worker and the guard brain) opens a gate that is among the
  next nodes of the navigation path; `GateKeeper` (a village system, every 5 ticks) closes each gate it opened when no worker is at it or about
  to pass, no one stands in it, and at the latest after 400 ticks. The gates it opened are a saved ledger (`GateLedger`), so a gate open at
  shutdown, or left by a fired or removed walker, is closed after the reload. Removing the Heart closes every open ledger gate at once.
- Worker data uses Fabric data attachments on the entity. Village data uses world saved data.
- **Performance budget**: village logic averages under **1 ms per tick** with 20 villagers, measured by layer 3. Nested ticker sections count only once (the outermost).
- Every number marked *(tunable)* belongs in one `core` balance class.
- **Raids and sieges (M25).** The rules live in `core.raid` and `core.siege`. The world glue is `VillageRaids`, `ZombieSiege`,
  `SiegeDamage` and `WallRepair`. Three gamerules default on: `villageheart:random_raids`, `villageheart:sieges`,
  `villageheart:siege_damage`. A raid is latched by its vanilla id and is found again after a reload, so a save in the
  middle of one does not start a second. GameTests share one overworld clock: a test that sets the time of day stays
  inside the current day. Crossing 24000 looks like missed dawns to a wage test in the same world.
