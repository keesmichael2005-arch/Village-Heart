# Village Heart — player guide

Village Heart is a Fabric mod for Minecraft 1.21.11. You craft a Village Heart, place it by a village bell, and that village is yours: one village in the world. You mark buildings, hire villagers, and keep them fed, housed, and paid. They chop, farm, mine, raise animals, cook, build, sell, and stand guard. You lead. You can still do any of the work yourself.

A Minecraft day is 24000 ticks (20 real minutes). Day time 0 is dawn, 6000 is noon, 12000 is dusk, and 18000 is midnight. Where this guide gives a tick, that is the number you see as the day time.

This is the guide for version 1.0. Everything in it is in the game. The village has three tiers (Hamlet, Village, Town); more are planned for later, after the first version has been played.

## Craft the Heart and claim the village

The Village Heart is a shaped recipe. Gold ingots in the corners, emeralds on the edges, a diamond in the middle:

```
G E G      G = gold ingot
E D E      E = emerald
G E G      D = diamond
```

Place it within **16 blocks of a village bell**. You become the Owner. The claim is a sphere of **80 blocks** around the Heart. Buildings and work have to sit inside that sphere. Two outdoor sites, the Mineshaft and the Chopping Flag, may be up to **128 blocks** from the Heart.

One claimed village per world. A second Heart, anywhere, is refused and stays in your hand.

Only the Owner can break the Heart. Breaking it releases the village: every job is cleared, villagers go back to ordinary villagers, and the emeralds in the treasury drop as items. You can place the Heart again, at the same bell or another one. The wither and the ender dragon do not break it, and pistons do not push it.

Breaking takes two breaks. The first one does nothing: the Heart stays, and chat tells you to use Move if you only want to move it. Break it again within 10 seconds to release the village.

### Move the Heart

To move the Heart without losing anything, press **Move the Heart** on the Village page. The Owner and Stewards can; for everyone else the button is greyed out. The Heart becomes a **Packed Village Heart** in your inventory (at your feet if it is full). Its tooltip says whose village it is and where it stood. Moving is free.

While it is packed, the village keeps working, eating and being paid. Raids and sieges still centre on the old spot, and the Heart screen does not open.

Place the Packed Heart like a block, within **16 blocks of a bell** and inside the village (80 blocks from where the Heart stood), in the same dimension. Anywhere else is refused with a message. The village is now there, with its jobs, levels, tier, ranks, treasury and buildings. A building that ends up outside the new 80 blocks turns red ("Outside the village"), and its workers keep their jobs until you fix it.

Only the Packed Heart you got last works: a copy, or an old one, is refused.

If the Packed Heart is destroyed (lava, fire, the void, an explosion, a cactus, or left on the ground until it despawns), the Heart goes back to where it stood, and the Owner and Stewards are told where. If something is in that spot now, it takes the nearest free spot next to it. If it vanished some other way (`/clear`), an operator can bring it home with `/villageheart heart home`.

Village data is saved with the world: the claim, owner, ranks, treasury, tier, buildings, and workers. It is still there after you quit and rejoin.

If the chunks around the Heart are unloaded, the village pauses, the same way Minecraft pauses empty chunks. Dinner and wages are not made up for time nobody was nearby.

Right-click the Heart to open its screen. Sneaking with an item in your hand does not open it. Right-click with emeralds in your main hand to deposit that stack, if your rank allows it.

Press J anywhere, even in the Nether, to open the same screen. Rebind it in Controls under "Village Heart".

## Ranks

Several players can run the one village. A new player is a Visitor.

| Rank | What you can do |
|---|---|
| **Owner** (one) | Everything: set ranks, hand the village over, break the Heart, move the Heart, withdraw emeralds |
| **Steward** | Hire and fire, start blueprints and use the sandbox, set guard shifts and reserves, deposit and withdraw emeralds, move the Heart, and set ranks below Steward |
| **Resident** | Open Storage and the chests inside claimed buildings, deposit emeralds, open every part of the Heart except Members |
| **Visitor** | Open the Village and the Guide. Chests inside claimed rooms stay shut |

Stewards are close to co-owners. Only the Owner can break the Heart, hand the village over, make someone a Steward, or change a Steward. A Steward can set a Visitor or a Resident to Resident or Visitor, and cannot change the Owner, another Steward, or themselves. The buttons a Steward may not use are greyed out, and hovering one says why.

The Owner and Stewards set ranks on the Members page. The list is players who are online and players the village has already seen, up to 63 people with a rank. The Owner can give the village to a Steward or a Resident. That takes a second click to confirm. The old Owner becomes a Steward. The treasury, buildings, and workers stay as they are.

A Visitor cannot open or break a block that holds items inside a room building: chests, barrels, furnaces, hoppers, shulker boxes, brewing stands, and the like. The personal ender chest is left alone. A Visitor also cannot break a building marker. Sneak-placing a block against a chest still works.

Ranks are not grief protection. A Visitor can still break a wall or a floor. Hoppers, pistons, explosions, copper golems, and chest minecarts are not stopped. A Visitor's arrow, snowball, trident, or wind charge can still break a decorated pot. Outdoor sites have no chest protection. A server that needs a full claim should add a claim mod.

An operator can take over an abandoned village with `/villageheart owner <player>`. Being an operator does not bypass the other rank rules.

## Markers and valid buildings

A building counts when it is enclosed (a House or a Barracks), or closed in enough (every other building, see [Open sites](#open-sites)), holds what that type asks for, and a marker names it.

### Craft a marker

A **Blank Marker** is 8 planks of any wood around an item frame:

```
P P P      P = any planks
P F P      F = item frame
P P P
```

Each building marker is a Blank Marker in the **centre**, with that building's ingredients in the eight slots around it. Corners are one ingredient. The four edges are another. Two markers put a tool on the top edge and a different item on the other three edges: the Lumber Camp (stone axe on top, sticks on the sides and bottom) and the Mine (stone pickaxe on top, rails on the sides and bottom).

The marker is a small plaque. Place it on the **outside** wall, above or beside a door, so it faces out. The room behind that door is the building. A building may have several doors. It needs one marker. Outdoor sites are placed on a post or a fence at the site, not on a room.

Three colours:

- **Grey** — not checked yet
- **Red** — invalid. Right-click the plaque. The reasons are printed in chat, with a position when a block is missing
- **Green** — valid

You can craft and place a marker from a higher tier. It stays red with the reason "Requires Village tier" or "Requires Town tier" until the village reaches that tier.

Buildings are re-checked about once a second, one after another, and straight away when you use the marker or the Heart screen. A change shows up within about one second per building.

### What every room must be

The check starts in the air just inside the marked door and fills outward. A House and a Barracks must pass all of this. Every other building may also be an open site (below).

- **Enclosed.** Walls, floor, and roof are solid. Doors, glass, panes, fences, trapdoors, and slabs count as wall. If the fill reaches the sky, or more than **15000** air blocks (a hall of about 30 × 25 × 20), the room fails.
- **A door** in the marked doorway.
- **Minimum floor area** for that type, in the table below.
- **Required blocks** anywhere inside the filled room.
- **One building per room.** Two markers on the same room make both of them invalid.

Every failure has a reason, such as "Roof missing at (12, 70, -4)", "Needs 1 more chest", or "Room too big (max 15000 air)". Storage counts chests and barrels, and the reason still says "chest". A marker outside the claim turns red and is not registered: "Outside the village: 93 blocks from the Heart (max 80)" is the shape of that message. A marker placed before you claim is adopted when the Heart is placed, if its chunk is loaded, or when you right-click it.

Each **job block** inside a valid building is one worker slot.

### Open sites

Job buildings and Storage do not have to be closed rooms: a barn with big open doors, a fenced lumber camp, or a roof on posts counts. Only the **House** and the **Barracks** still need a closed room behind a door.

- Hang the marker on any wall, post, or fence. No door is needed.
- The building is the **roofed part** around the marker, plus any part **without a roof that walls or fences close in**. Gaps up to **3 blocks** wide, like a gate, count as closed. A gap of 4 or more does not.
- The open ground outside (the yard beyond open barn doors) is simply not part of it.
- The floor size, the required blocks, and "one building per room" work as for a room. A closed room with a door still counts as it always did.
- A job block with nothing around it says **"Needs walls, fences or a roof around it"**.

### Room buildings

| Building | Tier | Min floor | Required blocks | Marker corners / edges |
|---|---|---|---|---|
| House | Hamlet | 12 | at least 1 bed, and a light | planks / white wool |
| Storage | Hamlet | 9 | at least 2 chests or barrels | planks / chest |
| Farmhouse | Hamlet | 9 | composter, chest | dirt / wheat |
| Lumber Camp | Hamlet | 9 | Chopping Block, chest | logs / stone axe on top, sticks on the other edges |
| Kitchen | Hamlet | 9 | smoker, chest, crafting table | cobblestone / coal |
| Builder's Hut | Village | 9 | Builder's Table, chest, crafting table, furnace | brick / ladder |
| Mine | Village | 9 | stonecutter, chest, a linked Mineshaft | cobblestone / stone pickaxe on top, rails on the other edges |
| Barracks | Village | 16 | grindstone, 1 bed per guard slot, chest | cobblestone / iron ingot |
| Market | Village | 9 | Market Stall, chest | white wool / emerald |
| Smithy | Town | 12 | blast furnace, anvil, chest | iron ingot / smooth stone |
| Barn | Village | 9 | Feed Trough, chest | hay bale / lead |
| Tavern | Village | 16 | at least 2 tables, a note block, a jukebox, and a light | oak log / barrel |

The Smithy is the blacksmith's workshop. What the blacksmith does is in [Blacksmith](#blacksmith).

A Tavern's **table** is any wooden fence with any pressure plate on top. There are no seats: villagers stand round the tables. Nobody works in a Tavern; it is where workers spend the evening (see [The day](#the-day)).

A House's beds are homes: one bed, one villager. A Barracks needs a bed for every grindstone, because each grindstone is a guard slot. Where the table says a workstation, more than one means more than one worker.

Four job blocks are crafted. The others are vanilla blocks.

| Job block | Recipe |
|---|---|
| Chopping Block | any axe on top of any log |
| Builder's Table | paper, centred, over a row of brick, crafting table, brick |
| Market Stall | three wool over plank, emerald, plank |
| Feed Trough | plank, hay bale, plank over three planks |

```
Chopping Block     Builder's Table     Market Stall     Feed Trough

A                  . P .               W W W            P H P
L                  B C B               P E P            P P P
```

A is any axe, L any log, P paper (Builder's Table) or any planks (Market Stall, Feed Trough), B a brick, C a crafting table, W any wool, E an emerald, H a hay bale. The paper sits in the middle of the top row.

### Outdoor sites

These have no room and no floor size. The marker goes on a post or a fence. The Mineshaft and the Chopping Flag may be up to 128 blocks from the Heart. The Training Yard and the Pen use the normal 80-block claim.

| Site | Tier | Marker corners / edges | Valid when |
|---|---|---|---|
| Mineshaft | Village | rail / torch | The entrance is a player-dug hole. Connected air drops **at least 12 blocks** below the marker, with **at least 8 rails** and a light. The hole has to be under the post or next to it: near the surface the check only spreads one block around the marker. It links to the nearest Mine within **48 blocks**. |
| Pen | Village | wooden fences / wheat | Hang it on the pen's fence. The pen is the ground closed in by fences, fence gates, walls, or blocks at least 2 high, **with no gaps**, up to **256** floor blocks. It holds **one kind** of animal (cows, sheep, pigs, or chickens), at least **2** of them, which you put in. It links to the nearest Barn within 48 blocks. Red reasons: "Not fenced in", "Mixed animals: cows and sheep", "Needs at least 2 animals", "No Barn nearby". |
| Chopping Flag | Hamlet | logs / saplings | Links to the nearest Lumber Camp that does not have one yet. The camp cuts nothing until the flag is placed. |
| Training Yard | Village | hay bale / wooden sword | **At least 2** armor stands or target blocks within 6 blocks. It links to the nearest Barracks. Optional. Guards gain sparring experience only here. You build the targets yourself. |

The Mineshaft's deepest point picks the ore table in the miner section. A light set into the shaft wall counts. The fill stops at 4096 cells and at 16 blocks sideways.

## Jobs

Hire on the Heart's People page. Pick an adult villager inside the claim, then a job with a free slot. Steward and Owner can hire and fire. A baby cannot be hired.

A villager you have not hired shows its name in its trade window: "Bramda · Farmer", the same name as on the People page. Hire the ones you do not trade with, so you keep the trades you like.

A hired villager drops its old profession and **does not trade** while it works for you. Firing makes it unemployed. It can take a vanilla profession again. Its old trades are not given back.

A worker you fire puts its tool back in its own chest, then walks to Storage and empties its pockets there, so it starts any new job with nothing left over from the old one. If you hire it again before it gets there, for any job, it still goes to Storage first and then starts work. Anything Storage has no room for is dropped at its feet, and so is what it still carries if it cannot get to Storage within 5 minutes.

Breaking a workplace does not fire anyone. Only you firing them, their death, a zombie conversion, or breaking the Heart ends the job. They keep the job, the level, and their pay. During the work day they wander inside the claim. They do not walk to the job block and they do not deliver to Storage. They still go home, eat dinner, and sleep. The People page says **No workstation** for that worker, and the Village page says "1 worker has no workstation" (or "N workers"). The Paid icon stays lit when the treasury can pay them. A building that is still there, even a red one, keeps its workers until it is valid again. If you put the workstation back somewhere else in the same building, the worker goes to the new one. When the building is gone, they take the next free job block of their own job, earliest hire first. A new valid workplace of that job puts them back to work. A House is a home, not a job.

Workers are ordinary villagers. The job shows on the profession clothing, on what they hold, and with particles.

### The day

For every job except the guard:

| Day time | What they do |
|---|---|
| 0–1000 | Wake, and stroll about near their workplace (within 8 blocks of the job block) |
| 1000–9000 | Work |
| 9000–11000 | Meeting at the bell: each walks to its own spot round the bell, then mills about near it, strolling, walking up to each other to chat, and looking at you. Someone more than 8 blocks from the bell walks back. Nothing changes hands. Someone already in bed stays there. A guard on duty does not attend |
| 11000 | Dinner, taken from Storage wherever they stand |
| 11000–12000 | Walk home |
| 12000 onward | Sleep in a bed |

**With a Tavern** the evening changes. The meeting at the bell is 9000–10000. Then about 3 in 4 workers spend the evening at the tavern; the rest go home from the bell and sleep at 12000 as usual. Each worker decides once a day, and reloading the world does not change it. Everyone puts their tool back in their chest when the meeting ends (a goer before it heads off). A goer then walks to the nearest Tavern, stands at a free side of a table (four to a table; with every side taken they wander about the room), eats dinner there at 11000, listens to the music, and at **13000** walks home to bed. Someone who cannot get to the tavern goes home instead. Guards keep their shifts and never go. A raid or a siege sends everyone to shelter as usual. Without a Tavern nothing changes.

One night in three, one of the goers plays the **note block**: from 11300 they stand at it and play a tune on its instrument, with notes over their head, while the others face them and now and then hop. On the other nights, and before the performer starts, the tavern's **empty jukebox plays Stal** by itself; it stops at 13000. Put a disc in it and it plays your disc as usual, and the tavern leaves it alone.

A worker who ate dinner at the tavern is **Cheerful** the next morning: from 1000 until 6000 they work at ×1.25. It multiplies with the needs (a hungry, cheerful worker works at ×0.625). The People page says "Cheerful" while they work, and "At the tavern" in the evening.

Hired villagers walk until they get there, including a fetch from Storage, walking to a dropped crop or log, the cook walking to the crafting table, and a hurt golem walking to the Smithy. They will not walk off a drop of two blocks or more. Roads lead where they need to go. A worker plans one route all the way to where they are going before setting off: in through the door, up the stairs or a ladder, onto a deck or under it, into a basement or a loft. They open wooden doors and fence gates on the way, never iron doors or trapdoors, and they never climb in through a window. Whenever a road connects where they are to where they are going, they keep to it, however long the way round is. A road is any built block they can stand on (cobble, stone bricks, planks, slabs, stairs, concrete, dirt path, in any mix) or a strip of gravel, sand, dirt or stone that stands out from the ground around it. A gravel beach or a sandy field is just ground. Any bridge counts, of any material and length. On a road or bridge two or more wide each villager walks its own line across it, drifting gently from side to side along the way, so villagers going the same way spread over the road instead of walking nose to tail. Narrow paths, bridges one wide, doorways, stairs and ladders are walked as before. Each villager also has a small fixed liking of its own among roads of about the same length, so traffic spreads over parallel roads, but a road still always wins over open ground. Someone coming the other way is passed by stepping aside for a moment. Where there is no room to pass (a bridge one wide, a doorway, a gate, a ladder), one waits just before it until the other is through: whoever is already on it goes first, otherwise the first villager by id. Someone who just stands in the way, say in a doorway (an idle villager, an iron golem or a wandering trader), is asked to step aside and walks a few blocks out of the way; one on a lead or riding something is left alone, and the worker goes round or waits. At the bell meeting each villager first walks to its own spot round the bell. With no road they take the shortest dry way. They only swim when there is no dry way at all, and they never take a short cut through a cave: a natural cave or overhang is used only when there is no other way at all. A tunnel or basement you built (a built floor, or a built roof over it) is walked like any building. A villager who ends up in the water swims to the nearest shore on the way and stays out. Ladders, vines and scaffolding are climbed. A target on a deck is reached on the deck, by its stairs, never from underneath. If something blocks the way, they go round it, or back up the way they came and try again. A guard on patrol takes the shortest dry way, roads or not; off duty they plan their walk like everyone else. If someone is truly stuck, the People page says they cannot reach the place (there is no chat line for it). On the way home, to Storage, to the bell or to their tool chest they keep trying (home until morning, the bell until the meeting ends). On the way to a job (a tree, a crop, a build spot, a shaft) they leave that one, try another or come back to it later. When a villager dies, Residents and above see a line with their name, job, and the block they died on. A guard still gives up a fight chase, and a golem that has arrived will only wait so long for the smith.

Hired villagers are a little livelier than plain ones. Each walks at its own pace, a little faster or slower than the others (up to 8%). On the way they turn their heads to look at villagers and players they pass. Now and then two passing on the way stop for two or three seconds to greet each other, then walk on; each does this at most once every two minutes, never during a raid, a siege or an alarm, and never a guard. A worker standing idle at its workstation fidgets: it looks about, or takes a step or two and comes back, but never into a doorway. None of this slows their work.

### Villagers talk

Villagers speak out loud. Walk within about 5 blocks of one that can see you and it may turn its head to you and say something that fits the moment: a raid comes first, then a raid just won, being walked into, a missing tool or a full Storage, hunger, rain, the evening, and otherwise just hello. Hired or not, every grown villager of the village can; babies, sleepers and a villager you are trading with stay quiet. You hear about one line a minute (more often in a raid and just after you win one), the same villager at most once every two minutes, and never two at once near you. When two hired villagers stop to greet each other or chat at the bell while you are within 24 blocks, they may have a short conversation; they walk on when it is over. Talking never stops a walk to you or any work.

**Voices**, beside Move the Heart on the Heart book's Village page, sets how much they talk to you: **Off**, **Quiet**, **Normal** or **Lots**. It is your own setting, kept on your computer; other players have theirs. The volume is Minecraft's Voice/Speech slider. To read the lines, turn on Minecraft's subtitles.

A talking villager nods and moves its arms. With the **Fresh Animations** resource pack (by FreshLX) its mouth and brow move too. The mod downloads that pack from [Modrinth](https://modrinth.com/resourcepack/fresh-animations) on your first start, switches it on and says so once in the chat. If you already have it, yours is used. Turn it off under Options, Resource Packs and it stays off. To never download it, set `"freshAnimations": false` in `config/villageheart-client.json`.

On a server, one player in bed is enough to skip the night or a thunderstorm for everyone. The others do not have to sleep.

A lumberjack, miner, rancher, or farmer keeps the first slot for the tool. The other slots carry goods. When those are full, or when work ends, they walk up to the chest in the nearest Storage with room and put the goods in, one item every quarter of a second, then go on. Chests stacked two high are fine: they fill the top one standing on the floor beside the stack. A chest with nowhere to stand next to it is skipped. The tool stays in the pocket. Tools, seeds, raw food, and ore are fetched the same way. At a workstation they stand beside the block, not on top of it.

While it is raining, snowing, or thundering, workers stop during work time and wait inside their workplace, beside the workstation. They do not keep working there. A drop-off that has already started is finished; anything still in their hands stays until the usual deposit. The moment the sky clears, if it is still work time, they go straight back to work. Dinner, the walk home, and sleep happen on time even in the rain. The People page says "Out of the rain".

### Tools and levels

Right-click a hired villager to see what they are carrying. The window title is their name. Job, level, and XP sit on the right, plus what they are doing and whether they are fed, housed, and paid. The eight slots on the left are look-only. A guard's window also shows the sword and armour they are wearing. An unhired villager still opens their trades.

Each worker has their own chest in the workplace, the nearest one nobody else owns. A lumberjack, miner, rancher, or farmer keeps the first slot for their tool. During the work day the tool is in that slot. At the end of work they put it back in their chest, take gathered goods to Storage, then go home. In the morning they take the tool out again. If the chest is full, or they cannot get to it, the tool stays in their pocket overnight. With a Tavern in the village the end of work is when the meeting ends, at 10000. If they die, the tool goes back into the chest and the rest drops. Nothing a worker makes or carries is lost when their pocket is full: it goes to Storage, and if Storage is full too it is dropped at their feet. A room with two workplaces and one chest hires one worker. The other, in an old village that already had two, waits until you add a chest and shows "Needs a chest".

A tool in **that worker's chest** is the one they carry. It loses durability while they work. A better tier is faster. The multiplier is the vanilla tool speed divided by 2, so a stone tool is the baseline:

| Tool | Speed |
|---|---|
| Wood | ×1.0 |
| Stone | ×2.0 |
| Copper | ×2.5 |
| Iron | ×3.0 |
| Diamond | ×4.0 |
| Netherite | ×4.5 |
| Gold | ×6.0 |

When a workplace has several tools for its workers, the earliest hired gets the fastest. **Gold** is the exception: it is the fastest but wears out quickly, so a worker takes a golden tool only when there is no other tool left for them.

The lumberjack and the miner do nothing without their tool; the rancher only stops culling. The farmer works at full speed without a hoe; a hoe is ×1.25.

Workers are level 1, 2, or 3. Level 2 is **100 XP**. Level 3 is **300 XP**. Speed is ×1.0, ×1.25, and ×1.5. Hamlet caps them at level 1, Village at 2, Town at 3. XP still banks up to 300 while the tier holds the level back, and the level arrives within a second of the tier-up. Firing wipes level and XP. A rehire starts at level 1 with 0 XP.

XP per bit of work: a log, a harvested crop, a cooked item, or a mined item is 1. An animal fed, culled, or sheared, or a pick-up in a pen, is 1. A kill is 5. A sparring unit is 1. A block the builder places is 0.2. A sale is 2. Walking, replanting, and the trip to Storage earn nothing. A level-up plays the celebrate sound, shows happy particles, and tells Residents and above in chat.

Work speed is tool × level × the needs multipliers below.

### Wooden and stone tools, made on the job

Until the smith arrives, a hired lumberjack, miner, rancher, or farmer makes a missing tool, or replaces one that is about to wear out (under 10% durability, or under two uses left). They do this at every tier.

They make **stone** when Storage can afford cobblestone, blackstone, or cobbled deepslate, plus sticks or planks. Otherwise they make **wood** from planks, sticks, or logs. They never make copper or better. Those tiers are the smith's (see [Blacksmith](#blacksmith)). The counts are the vanilla ones: an axe or a pickaxe is 3 material and 2 sticks, a hoe is 2 and 2, a sword is 2 and 1. Two planks make 4 sticks. One log makes 4 planks. A usable tool already in Storage is fetched instead of crafted.

It is slow, and it uses that worker's own work time. At level 1, wood takes **1200 ticks** and stone takes **2400 ticks** at the job block. The craft is saved. It pauses overnight and continues. The farmer, whose hoe is only a bonus, makes one only when there is nothing else to do. A working tool is never thrown away because better material showed up. A tool you put in the chest cancels a craft, and the materials go back to Storage.

The People page says "Making a wooden axe" or "Making a stone pickaxe", "Needs axe (no wood)" when the material is missing, and "Needs axe (no room)" when the chest has no free slot.

### Lumberjack

Needs a Lumber Camp, a Chopping Block, a chopping flag, and an **axe**. Without an axe the status is "Needs axe" and no tree is cut. Without a flag the status is "Needs a chopping flag" and nothing is cut. Replanting still runs.

They fell the nearest **natural tree** within 32 blocks horizontally and 16 blocks vertically of the chopping flag: a column of natural logs touching leaves. The whole connected tree comes down, top first. Leaves decay as usual. Drops (logs, saplings, sticks, apples) are picked up, and a sapling of that wood is replanted on the stump. Logs you placed are left alone. Logs inside a valid building are left alone. A bare log post standing on soil under a few natural leaves can be mistaken for a tree. One camp has one flag. A second grove is a second camp.

At level 1 with a stone axe, one log takes about **2 seconds** (40 ticks). A wooden axe takes about 4 seconds. An iron axe takes about 1.3 seconds. No new tree starts after day time 5000, because drops despawn, and a long walk home starts none earlier than that. A tree already started is finished, then they walk back. If Storage is full or out of reach, they stop cutting. Saplings the stumps still need, plus 4, are kept back from Storage.

### Farmer

Needs a Farmhouse and a composter. No tool is required. A hoe in that farmer's chest is ×1.25, any tier, and wears out one durability per harvest. Without a hoe nothing is reported and the work is full speed.

They work the connected farmland. The seed is farmland within **24 blocks** horizontally of a composter and within 8 blocks of height. From there, farmland that shares a side is included, including a step of one block up or down. A two-block rise, a diagonal touch, or a one-block gap of path, fence, or water stops the field. Every farmer of that Farmhouse shares one field. They harvest ripe wheat, carrots, potatoes (age 7), and beetroots (age 3), and replant in the same moment. They do not till new ground, and they do not touch torchflowers, pitcher plants, stems, berries, or nether wart. Empty farmland in the field is planted with whichever of those four crops is most common next to it. Ties go wheat, then carrots, potatoes, beetroots.

They harvest until the field is done, then wait at the Farmhouse. During work they go to Storage only when **every** crop they will hand in is at least **32**, or **one** of those crops is a full stack of 64 (then they dump everything). A full pocket does not send them. A full stack of seeds is put in the **Farmhouse chest**; they keep 16 in the pocket. If nothing is left to harvest they stay put and only empty at Storage at the end of the day. Composting does not interrupt a harvest. They keep **16 of each** seed, carrot, and potato for replanting, and bone meal. Surplus seeds above 16 are composted when there is nothing left to harvest and they do not have a stack to stash. Composting is steady: 21 seeds make one bone meal. Bone meal goes on the youngest crops, crops other than beetroot first. A full Storage stops the harvest. Planting, bone meal, and composting continue.

### Miner

Needs a Mine, a stonecutter, a linked Mineshaft, and a **pickaxe**. They walk to the shaft and work down inside it, hidden, then come back with one haul. While they are away you cannot click them, other villagers walk through them, and lightning down the shaft leaves them alone. If they cannot get back up (every spot around the shaft top is blocked), the People page says "Can't reach the Mineshaft". There is no tunnelling you can watch. A haul is **2 in-game hours** of underground work: 2000 ticks with a stone pickaxe at level 1 (about 100 seconds), plus the walk. Wood takes 4000 ticks, copper 1600, iron about 1333, diamond 1000, netherite 889, gold 667. The pickaxe loses 10 durability per haul. They come up at day time 11000 without a haul, and they do not start a new descent after 10400.

The haul depends on the shaft's deepest Y, at level 1 with a stone pickaxe. A **wooden pickaxe** mines only the stone and the coal, more slowly: no copper, iron, redstone, lapis, gold or diamonds. Diamonds need an iron pickaxe or better, and Y below 0.

| Depth | Each haul |
|---|---|
| Y ≥ 40 | 24 cobblestone, 2 coal, 1 raw copper, 30% chance of 1 raw iron |
| 0 ≤ Y < 40 | 18 cobblestone, 2 coal, 2 raw copper, 2 raw iron, 20% redstone, 10% lapis |
| Y < 0 | 18 cobbled deepslate, 1 coal, 3 raw iron, 30% redstone, 20% lapis, 20% raw gold, 2% diamond (iron pickaxe or better) |

A redstone or lapis hit is 4 of that item. Gold and diamond hits are 1. What does not fit is delivered later, never dropped on the ground (unless the miner dies: then it drops with the rest of its load). If the rails are removed, the miner comes up and the Mine goes invalid until a Mineshaft is linked again.

### Rancher

Needs a **Barn** with a Feed Trough and a chest, and at least one valid **Pen** next to it (see [Outdoor sites](#outdoor-sites)). A pen's **limit** is one animal per 4 floor blocks, from 2 to 12; babies count.

**Every morning**, pen by pen:

1. A baby about to grow up is waited for, so yesterday's calves are adults this morning.
2. **Breed first.** The rancher feeds every adult that can breed, **in pairs**, whatever the limit. An odd one out waits. The feed comes from Storage, with no reserve kept: wheat for cows and sheep; carrots, potatoes, or beetroot for pigs; wheat, beetroot, melon, or pumpkin seeds for chickens. With nothing to feed them, that pen does not breed today ("Needs feed").
3. **Then cull.** Once the pairs have bred and the babies are born, the rancher calms any animal still in love (so no calf comes mid-cull), then culls **adults only** until the pen is back at its limit. Babies are never culled, and a pen never drops below 2.

Example: a pen with a limit of 8 holds 8 cows. In the morning the 8 breed and 4 calves are born, making 12. The rancher culls 4 cows, leaving 4 cows and 4 calves. Next morning the calves are grown, the 8 breed again, and so on.

Culling needs an **axe or a sword** in the Barn chest. It wears 5 per animal. Without one the rancher still feeds, shears, and collects, but culls nobody ("Needs axe or sword"); like the other tool jobs it makes itself a stone sword from Storage, or the blacksmith makes one. With **shears** in the chest it shears the sheep (the shears wear out). It picks up the meat, leather, wool, feathers, and eggs lying in its pens, also on top of or against the pen's fence, and takes them to Storage, where the cook finds the meat. No milking. The rancher only touches animals in its own pens. While it holds a pen's gate open, the pen's animals still cannot get out through it, even when a cull knocks one back; you can still lead an animal in or out on a lead.

The Hunter is gone. A hunter hired in an older world comes back as an ordinary villager at its spot; hire it again as a Rancher. Hunting Lodge and Hunting Flag markers disappear.

### Cook

Needs a Kitchen, a smoker, a chest, and a crafting table. No tool. They need fuel from Storage: coal and charcoal are worth 1600 heat, a log is worth 300, and one cooked item costs 200. Heat is saved on that smoker, so half a coal is not wasted. With food to cook and no fuel, the status is "Needs fuel". With nothing to cook, it is "Nothing to cook".

Recipes, best nutrition gain first:

| Result | Inputs | Nutrition gain |
|---|---|---|
| Cooked beef, cooked porkchop | the raw item, at the smoker | +5 |
| Bread | 3 wheat, at the crafting table | +5 |
| Cooked chicken, mutton, salmon | the raw item, at the smoker | +4 |
| Baked potato | potato, at the smoker | +4 |
| Cooked cod | cod, at the smoker | +3 |
| Cooked rabbit | rabbit, at the smoker | +2 |
| Beetroot soup | 6 beetroot and a bowl, at the crafting table | 0 |

The cook stands at the smoker and converts what they are carrying. One item takes **125 ticks** at level 1 before the walk, which is 8 items per in-game hour at the block. With fetching and depositing, expect about 4 or 5 items an hour. A batch is at most 8 items, and soup does not stack, so a batch of soup is smaller. No batch starts unless it can be back in Storage before dinner at 11000. At the end of the work day the cook keeps nothing.

### Builder

Needs a Builder's Hut with a Builder's Table, a chest, a crafting table, and a furnace. The blueprints, the site rules, and the pace are in [The builder and blueprints](#the-builder-and-blueprints).

The builder **makes what Storage lacks**. If a plan needs planks and Storage has logs, glass and Storage has sand and fuel, or stone bricks and Storage has cobblestone and fuel, the builder takes those raw items, makes the block at the hut's crafting table and furnace, and builds with it. A plan that needs stripped logs or stripped wood gets them from plain logs or wood in Storage: the builder strips them at the crafting table, one for one, any wood type, with no axe. Raw items another build is waiting for are left alone. With no fuel, or no raw material, the build waits and says what it needs.

### Guard

Needs a Barracks. Shifts, training, rations, and the alarm are in [Guards](#guards).

### Merchant

Needs a Market with a Market Stall and a chest for each merchant: that chest is the caravan chest. Trips, prices and guards are in [Caravans](#caravans).

### Blacksmith

Town tier. Needs a valid Smithy (blast furnace, anvil, chest). The blacksmith works in work hours (day time 1000–9000) and picks a craft up again the next morning. A tool you put in the camp chest cancels an order that has not started. Two blacksmiths at two furnaces work at the same time, each at their own anvil.

- **Tools and armour, on demand.** The smith makes a tool or a piece of armour only when a worker is missing one or has a worn-out one. A working tool is never replaced or upgraded, and there are no spares. The tier is the best the stockpile can pay for (wood, stone, copper, iron, diamond). Guards get swords and armour the same way. Diamonds are kept back: five are always left in Storage. Crafting is slow: an iron tool takes 2400 ticks of work at speed 1, a diamond tool 4800. Raw iron, copper, and gold are smelted into ingots first, using fuel from Storage.
- **Repairs.** Put worn gear in the Smithy chest. One ingot (or one leather) restores a quarter of the item's durability. Wood and stone tools are replaced, not repaired.
- **Iron golems.** 36 iron ingots and 1 carved pumpkin, one day of work at the anvil. At most one golem per 5 villagers. Vanilla villagers no longer spawn golems inside the claim, so these are the village's golems. A golem below half health walks to the Smithy, and the smith heals it, 25 health per ingot. During a raid it stays and fights instead, and goes for repair once the raid is over. Golems never go after creepers.
- With no smith hired, workers keep making their own wooden and stone tools.
- A worker who is missing a needed tool waits for the smith while the smith is busy and has the materials for it. They make their own wooden or stone tool only if the smith has not got to it after about 3000 ticks of the smith standing idle, being stuck, being too hungry to work, or having nothing to make it from.

## Food, needs, and dinner

Three needs. They show as icons on a worker's page (People). How a villager feels is separate: see [Mood](#mood).

| Need | Rule | If it fails |
|---|---|---|
| Fed | Ate at least 10 nutrition at the last dinner. A child needs 5. | One missed dinner: work at ×0.5. Two or more: they stop working. They never die of hunger. |
| Housed | A bed in a valid House, or in their own building. Guards sleep in the Barracks. | Work at ×0.75. |
| Paid | The wage was paid at the last dawn. | On strike. Work speed is 0 until the treasury can pay. Unpaid wages are not saved for later. |

Dinner is at day time **11000**. The meal comes straight out of Storage chests. At the tavern, a goer shows it: they hold something they ate for a few seconds, with the eating sound, then put it away. No food or drink is kept in the tavern. Nobody walks to the kitchen for it. Every living, loaded villager inside the claim eats: workers, unemployed villagers, nitwits, and children. A villager in an unloaded chunk keeps their old hunger and is not fed in arrears. Food in a villager's own inventory is not the dinner. Items a build or a cook has reserved are not eaten.

Best food first: cooked before raw, then higher nutrition, then higher saturation. Bread is 5, a baked potato is 5, cooked beef is 8, a carrot is 3, an apple is 4, and raw meat counts as its vanilla raw value. Never served: rotten flesh, spider eye, poisonous potato, pufferfish, suspicious stew, chorus fruit, golden apple, enchanted golden apple, and golden carrot. The hungriest eat first. A villager eats until they reach their 10 (a second beef can go past 10) or, if the food left cannot cover them, they get nothing. Stews put the bowl back in Storage.

**Food days left** is the nutrition in Storage divided by the daily need: adults × 10, plus children × 5. That number is on the Village page.

An unhoused worker who is awake moves into the nearest free bed in a valid House. They do not take another worker's bed.

## Wages and the treasury

The treasury is emeralds stored in the Heart, capped at **100,000**.

Deposit: right-click the Heart with emeralds in your main hand. The whole stack goes in, up to the cap. Owner, Steward, and Resident can deposit. A Visitor is told no, and the Village page opens instead. "Deposit all" on the Village page takes every emerald in your inventory. A renamed emerald still counts, and it loses its name.

Withdraw 1 or 64 from the Village page. **Owner and Stewards.** What does not fit in your inventory drops at your feet.

Wages are paid at **dawn**, once, while the Heart's chunk is loaded. There is no catch-up for days you skipped or spent elsewhere.

| Level | Emeralds per day |
|---|---|
| 1 | 1 |
| 2 | 1 |
| 3 | 2 |

If the treasury is short, workers are paid in hiring order. A worker who cannot be paid **strikes for that day**, and the pay run continues, so a later worker with a smaller wage can still be paid. A striker's row says **On strike**, and that wins even when the workplace is also missing. The emerald warning stays. During the work day they wander inside the claim the same way as a worker with no workstation: no work and no delivery. They still go home and sleep. A missing workplace does not take them off the payroll. Any new emeralds (a deposit, or a caravan coming home) pay today's strikers immediately, at the wage they were owed at dawn, in hiring order.

A villager you hire is charged at once. Hiring when the treasury is empty puts them on strike. Firing at dusk and hiring again at dawn is not a free day. Hiring someone who was already paid today costs nothing more that day.

**The merchant never strikes.** Their caravans pay every wage, their own first, so a village with an empty treasury can still earn its way out, but the first emeralds come about 4 days after the first merchant is hired.

The Village page shows the treasury, "Wages tomorrow", in red when the purse is short, and a line when workers are on strike.

## Tiers and how to grow

The village starts as a **Hamlet** the moment the Heart is placed. The tier is checked once at each dawn, after wages, and it rises by at most one step. It never drops. The Village page lists each goal.

Population is the villagers loaded inside the claim, babies included, plus hired workers who are recorded but not currently loaded. Workers include people on strike. A fed day is a dinner where every villager who ate at that dinner was fed, children included. A hungry dinner resets the streak to 0. A day with no dinner, because the chunks were unloaded or the clock jumped over 11000, leaves the streak as it is. The treasury goal looks at the purse after wages, and once it has been true at a dawn it stays true.

| Tier | Reached when | What it unlocks | Job level cap |
|---|---|---|---|
| Hamlet | Heart placed | House, Storage, Farmhouse, Lumber Camp, Kitchen | 1 |
| Village | population at least 6, at least 3 workers, a valid Storage, Farmhouse, and Kitchen, and fed 3 days in a row | Builder's Hut, Mine and Mineshaft, Barn and Pens, Barracks and Training Yard, Market, and your own blueprints | 2 |
| Town | population at least 12, at least 8 workers, at least 2 guards, fed 7 days in a row, and treasury at least 32 at some dawn | The Smithy (blacksmith, gear, golems). | 3 |

On the way up, everyone online at Resident or above gets a chat line and a sound, and every building is re-checked.

Babies count toward population and eat half a meal.

**Growth.** Inside the claim, feeding villagers does not make babies. At each dawn the village starts at most one birth, and only if there is a free bed in a valid House, at least **3 days of food**, and two adults who are fed and housed. The two happiest of them (the pair with the highest average [mood](#mood); if equal, the two closest to each other) get a licence for the day, walk to each other, and the baby is born into the free bed. A parent rests for a while after a birth. Outside the claim, vanilla breeding is unchanged. Babies grow up and can be hired like anyone else.

## Appeal: how lovely the village is

Every House has an **appeal** of 0 to 100, and so does the village. A villager in a House above 40 is happier for it, one in a House below 40 less happy: see [Mood](#mood).

A House gets up to 25 points for each of four things:

- **Light:** how much of its floor has block light 8 or more (torches and lanterns, not the sun).
- **Space:** floor per bed. 4 blocks of floor per bed or fewer give nothing, 12 or more give all 25.
- **Decoration:** flower pots, banners, carpets, bookshelves, candles, lanterns, decorated pots, jukeboxes, note blocks, skulls and heads in the room or its walls, and paintings, item frames and armour stands inside. Each one adds a little less than the one before: one gives about 4 points, ten about 20.
- **Windows:** glass, stained or tinted glass, or panes in the walls. One per 8 floor blocks (at least 2) gives all 25.

The village's appeal is 60% the average of its Houses and 40% its outdoors: roads that join your buildings, light on the roads and paths and anywhere else in the village, and flowers and trees near the roads and paths. A House is scored each time it is checked and every morning; the outdoors every morning.

The score comes with a word: Bleak (0-19), Plain (20-39), Cosy (40-59), Lovely (60-79) or Splendid (80-100).

The Heart book shows it in two places:

- **A House:** on the Buildings page, click the House. It reads, for example, "Appeal 46 (Cosy)", and under it the one thing that would raise it the most: "Brighter floor: 6 dark spots", "More room: 3 beds on 14 floor", "Decorate: flower pots, paintings, carpets and more" or "Add windows: 1 of 3". A House that is not scored yet says so (press Check now), and an invalid House shows no score.
- **The village:** on the Village page, above Today: its appeal, its Houses' average, and its roads, light, and flowers and trees, each out of 100. When many things need you there is no room for all that, so only the score shows, on the line of the word Today; hover it for the rest. A new village gets its first score at the next dawn.

## Mood

Everyone in the village has a **mood** from 0 to 100, babies and the unemployed too. It starts at 50. Every morning the things below are added to 50, and the mood moves a third of the way there, so one bad day does not ruin a villager and one good dinner does not cure it.

| What | Points |
|---|---|
| A cooked dinner (nothing raw in it; bread is fine) | +5 |
| 3 different foods in the last 3 dinners | +10 |
| A House with an appeal above 40 | up to +15, at 100 |
| Dinner at the Tavern last night | +10 |
| Each friend | +4, at most +12 |
| The village won a raid | +10, gone after 3 days |
| Had a baby | +15, gone after 5 days |
| Missed dinner | -15; two or more in a row -30 |
| No bed in a House (or in its own building) | -15 |
| A House with an appeal below 40 | up to -10, at 0 |
| Not paid | -20 |
| Each coworker in its building it dislikes | -5, at most -15 |
| A friend died | -15, gone after 5 days |
| A parent or child died | -25, gone after 5 days |

Social villagers get +15 from the Tavern. For a Homebody the Tavern gives only +5, but its House counts double, for better or worse. For a Glutton everything about dinner counts double.

| Mood | Score | Work speed |
|---|---|---|
| Miserable | 0-19 | 10% slower |
| Unhappy | 20-39 | 5% slower |
| Content | 40-59 | normal |
| Happy | 60-79 | 5% faster |
| Joyful | 80-100 | 10% faster |

The happiest pair that is ready for a baby has it. A low mood never stops a birth, and nobody refuses work or leaves because of it. A villager who is away with the caravan keeps its mood until it is back.

The Heart book shows it in three places:

- **A villager:** on the People page, click the villager. Its page has its mood, for example "Mood 72 (Happy)", and under it every reason with its points, the strongest first: "+10 Tavern last night", "+8 Friends: Bram, Mara", "-15 No home". When there are more than seven, the last line says "(+N more)": hover it for the rest. The points are what pulls the mood up or down each morning, so they do not add up to the number of today. A villager you remember has no mood.
- **The village:** on the Village page, at Today: the average mood of everyone, for example "Mood 62 (Happy)", and the complaint most of them share, for example "3 complain: no home". When many things need you, the complaint, and then the word for the mood, make room; hover the mood for them.
- **Over time:** the average mood is one of the numbers on the **Charts** page.

## Caravans

Your merchants are the village's traders. Every 4 days they take a caravan to other towns: they sell the goods you chose and bring back emeralds and the goods you ordered. The towns are made up; nobody comes to your village.

**The cycle.** It runs on the start of work (day time 1000):
1. **Prep day.** Each merchant moves the village's surplus from Storage into its own Market chest, and you get "The caravan leaves tomorrow: check its chest." Add goods to that chest or take some out, all day.
2. **Departure, the next morning.** The merchants load everything in their chests that has a price (one chest each, 27 stacks: hire another merchant to carry more), pay for your orders from the treasury, and walk out of the village, through a gate if you have walls, until they are about 50 blocks past the edge of the claim. There they leave the world. A merchant that cannot get out in about 2 minutes leaves from where it is.
3. **Away for 3 days.** Away villagers are still hired, still paid, still count toward population and the tier, and do not eat the village's food.
4. **Back on the 4th morning.** They come back (the same villagers, with their names, levels and inventory), the emeralds go into the treasury, and the goods you ordered are in the caravan chests. That day is the next prep day. Take your orders out of the chest: goods left there are kept back from the next trip once, then sold.

**What is sold.** Anything you can get in survival has a price: raw blocks and drops from a table, made items from their recipe, so tools, armour and other crafted goods sell for more than their ingredients. Only plain items sell: renamed, enchanted or damaged ones stay in the chest. On the prep day the merchant takes, for each item:
- **Keep N**: everything above N (64 unless you change it). **Sell all** is Keep 0. **Never**: none.
- Food without a rule of its own keeps **3 days** of the village's food, shared by all food.
- Tools, weapons and armour are never taken unless you give them a rule.
- Goods a build or a cook has claimed are never taken.
- When there is more than fits, the most valuable goods per slot go first.

The two defaults (3 days of food, 64 of other items) are set at the foot of the Stores page; per-item rules are on the Market page.

**Prices live.** Each item has one price, for buying and for selling. What your caravans sell floods the market and lowers that price; what you buy pushes it up; both fade back over a few days. Selling a big pile goes at a falling price, lot by lot. Selling pays the price minus an **exchange fee** of 2% (1.5% at merchant level 2, 1% at level 3). Rival towns move prices too: a rumour on the Market page says when a town flooded the market with something (**Sale**) or is short of it (**In demand**). Buying on sale and selling later when the price is back up is a profit. Arrows show how a price moved since the last caravan. The Market page shows what a full stack of each of your goods is worth (one item for tools and other goods that do not stack); hover a row for the price of one item.

**Orders.** On the prep day 4 to 6 rival towns list what they have in their own caravans, one stack each. Common raws (logs, stone kinds, sand, crops, meat, coal, iron ...) come up nearly every cycle; rare goods (diamonds, name tags, saddles) only for a Town or a level 3 merchant. Click a listing and **Order** to put it on the list. It is paid when the caravan leaves; what the treasury cannot pay, or the chests cannot carry, is left off. A bought listing is gone.

**Guards.** With **Guard: on** (the default) the lowest-level day-shift guard goes along, and the caravan is never robbed. With no guard, **1 trip in 4 is robbed**: the goods sold and the goods ordered are lost, and the merchants come home safe with nothing.

**Breaking the Heart** while the caravan is away calls it home at once: the merchants come back, the unsold goods go back into the chests, and the order money goes back into the treasury (which then drops as emeralds, as always).

### Contracts

Click **Contracts** above the right page of the Market.

**The towns ask.** Every prep day three towns offer a contract: some goods by a given caravan (2 or 3 trips ahead) for a reward in emeralds. A Hamlet gets easy ones (common raws, reward 1.5x the goods' value), a Village medium ones (2x), a Town hard ones (2.5x) with rarer goods and an obscure block or two. Select one and **Accept**; you can hold 2 at once, and an accepted contract cannot be dropped. When a caravan leaves, the contract goods go first: from the caravan chests, then from Storage (export rules do not hold them back, but goods a build or the cook has claimed stay). They may go early, on any caravan up to the due one.
- Everything arrived: the full reward, when that caravan comes home.
- Part of it by the due caravan: half the reward rate for the share that arrived.
- Nothing by the due caravan: a quarter of the reward is taken from the treasury.
- A robbed caravan delivers nothing.

**You ask.** Select goods in the price list on the left (type in the search box to find goods you have none of), then set **Qty**, your price as a share of today's price (**100%** = today's price) and **Due** (the caravan it is due on: 1 is the next), and **Post**. The whole price is held from the treasury. At or above today's price it fills on the next caravan; below it fills slower, about a quarter per caravan at half price. Rare goods (diamonds and the like) need about 1.5x the price to fill at once. The goods come home in the caravan chests. After the due caravan, the money for what did not fill comes back. **Cancel** before the caravan leaves gives it all back. Up to 3 posted at once. A robbed caravan loses that trip's goods, but the money for what did not fill still comes back.

Breaking the Heart gives back the money your posted contracts hold; the towns' contracts lapse with no charge.

Merchants earn XP for every emerald they trade. Unemployed villagers keep their vanilla trades; a hired merchant has none.

## The builder and blueprints

At Village tier, craft a **Blueprint Book** from a book and two paper. A new village starts with an empty book. You draw the plans. There are no ready-made houses, walls, gates, lamps, or towers.

### The sandbox

The **Builder's Table** has **Enter sandbox** (Owner and Steward). It is a creative world shared by the whole village: you can fly and use any block, with no mobs, a 32×32 grass floor, 50 blocks of height, and barriers around it.

Your things stay safe. Going in, the game puts away your inventory, ender chest, experience, health, food, effects, game mode and position. Coming out gives all of it back, and nothing you picked up inside comes with you. Leave with **Leave sandbox** on the table in the north wall, or type `/leavesandbox`. Dying there, losing your rank, or releasing the village also sends you out. If you log out in the sandbox, you are still there when you return. The Heart screen does not open inside, items and animals you drop or spawn disappear, nothing grows, and portals do not work.

- **Save** asks for a name (up to 100 plans). Saving under a name you already used replaces that plan. The grass is cleared afterwards.
- **Edit** loads a saved plan back onto the grass.
- **Reset** clears the grass. **Delete** removes a plan, and clears the grass if you are inside.

A plan is the blocks you placed. Untouched grass is not in it; a grass cell you replace is. Air, item frames, paintings and armor stands are not. Chests and other containers are saved empty. Crops and the like are saved ungrown, potted plants become empty pots, waterlogging and flowing water are dropped, and markers, the Village Heart and blocks you cannot get in survival are left out (the save tells you how many).

The side of the sandbox with the table (north) is the side that faces you when you place the plan.

### Placing a plan

Use the book to arm a plan. (No book? Press **Get a Blueprint Book** at the Builder's Table. It is free and shows only when you carry none.) A see-through copy of the real blocks follows your look.

- **Click** a block to lock it there.
- **Arrow keys** move it one block: up = away from you, down = toward you, left and right = sideways.
- **Sneak-use** turns it.
- **Click again** to confirm. A spot the village cannot build in stays visible in red and cannot be confirmed; click somewhere else to move it.

Walls are stamps: place one next to the other. Nothing stretches. The builder copies only the blocks in the plan. After it finishes, you still place the markers yourself.

Press **V** to show or hide the outlines of plans that are placed and not finished. The outline is blue. The Buildings page lists eight of them; the outlines show the rest, up to 256 at once.

While you hold the book, every plan that is placed and not finished shows as a faint blue picture of what is still to build (the 32 oldest, within 96 blocks). Put the book away and they go.

Anyone in the claim may open the table and read it. Cancel, the sandbox buttons, and Get a Blueprint Book need Steward or Owner. The book is the only blueprint item; an old single-use Blueprint turns into a book when you carry it.

The site check refuses a plan that fails any of these, and the copy turns red:

- You are a Visitor or a Resident, the blueprint's tier is above the village, or the spot is in the wrong dimension or out of height
- It is outside the 80-block claim
- The chunks are not loaded
- It overlaps a marked building's room or marker, or another build's standing room
- Water or lava is in it or next to it
- A natural tree is in the way (fell it first)
- A block that is not natural ground is in the way
- The builder would have nowhere to stand within 7 blocks of every cell

Natural ground, which the builder may clear, is dirt, stone, sand, snow, plants, flowers, saplings, leaves, coal, iron, and copper ore, and a few wild crops. Player-placed leaves are left. Fluids and blocks with an inventory are left. A torch, ladder, door, sign, rail, lantern, item frame, or painting that would fall because the build clears its support refuses the site, or stops a build that is already going. The builder never breaks those.

Dirt, stone, or sand you placed in the open, outside any marked room, can be cleared, because it looks like terrain. The same is true of a pumpkin or melon patch. Mark a room you want kept, or do not confirm a site on top of it. Drops from what is cleared go to Storage.

The builder reserves every material for the build in Storage, fetches about a stack at a time, clears the touched cells (top first), and places from the bottom, working from the ring around the site rather than from inside it. Pace is **one block per 3.5 seconds** at level 1, faster with level and with needs met. Air inside a hollow plan is not cleared: put a floor in the sandbox if you want the grass inside gone. For the far parts of a large plan the builder reaches in from outside. If something is short, the build pauses and the Buildings page names it, for example "Needs 12 more planks". It resumes on its own after the planks arrive. Cancelling keeps the blocks already placed. A blueprint taken from the table was used up when the site was confirmed. The Blueprint Book is not used up. Firing the builder sends what they are carrying back to Storage.

Editing or deleting a plan does not change a build that is already placed.

## Guards

A guard is hired at a grindstone in a valid Barracks, by day only. From dusk to dawn (day time 12000–24000) the hire is refused. A guard who falls at night is replaced the next morning.

### Wooden sword, then whatever the village owns

A new guard starts with a **wooden sword and no armour**, and with **20 health**, the same as any villager. They take better gear from their own Barracks chest and from Storage: leather, then copper, then chainmail and gold, then iron, then diamond, then netherite, and swords by their attack damage. Enchantments are not compared. They pick up better gear at the start of duty and again every 1200 ticks. A night guard hands the sword and armour back to their own chest at dawn, and a day guard at dusk. Armour does not show on the villager. The sword does. A guard who dies drops that gear. A converted guard drops it too.

### Archers

A Steward or the Owner can make any guard an **archer** with the **Role** button (Sword / Bow) beside the Shift button on a guard's page (People). An archer is still a guard: the same shifts, beds, training day, alarm, food and falling back. At the start of its shift it takes the best **bow** from its Barracks chest or from Storage (enchantments count: Power most) and hands it back off shift, like a sword. **Arrows are unlimited**; the bow wears a little with every shot. With no bow it fights with a sword, and the People page says **No bow**.

On duty an archer mans the village's **Watchtowers and lamp posts** first, a minute at each; with none it patrols with the guards. It shoots any mob that is after a villager (guards count) or has just hurt one, whatever hurts the archer, and every raider during a raid. **Never creepers.** In a fight it keeps 8–16 blocks back. It holds its arrows while a villager, a player or an iron golem stands in the line, and its arrows never hurt them anyway. Arrows hit harder with the archer's level: +1 at level 2, +2 at level 3. Kills give XP as a guard's do.

### Shifts

Each guard is on a day shift or a night shift. **With 1, 2, or 3 guards, all of them work nights.** There is no day shift, so the alarm is the only daytime cover. From the 4th guard on, the day shift gets one guard per four: 4–7 guards means 1 on days, 8–11 means 2. Nights keep the rest, and nights always have at least 3.

**Seniors take the nights.** Seniority is level, then XP. A new guard has the least of both, so with four or more guards they take an open day slot and move to nights as they gain XP, or when a night guard falls. A Steward can pin a guard to a shift with the Shift button. A pin does not move.

| | On duty | Off duty, awake | Asleep |
|---|---|---|---|
| Night shift | 12000–24000 | 0–1000 | 1000–12000, in a Barracks bed |
| Day shift | 0–12000 | 12000–13000, handing gear in and sparring | 13000–24000 |

A night-shift guard sleeps through the day. Each guard has their own Barracks bed. Ordinary villagers are not given those beds.

### Training day

A newly hired guard spends **one day training**. The People page says "Training". They spar at the Training Yard linked to their Barracks and gain 1 XP every 40 ticks. With no valid yard they stand at the Barracks and gain nothing. They are not on duty, and a raid or the alarm does not call them up. In the rain they wait in the Barracks instead of sparring. They qualify at dusk (day time 12000) and fight that night.

After that day, awake off-shift time is spent sparring too, if a yard is valid. Kills inside the claim are 5 XP each.

### Level

| Level | Max health | Extra melee damage |
|---|---|---|
| 1 | 20 | +0 |
| 2 | 30 | +1 |
| 3 | 40 | +2 |

Hamlet caps the level at 1, so the extra health waits for a higher tier. The XP is kept. Firing and hiring again does not heal them.

### Rations

There is no free regeneration. A guard carries a ration of up to **12** nutrition, taken from cooked food in Storage, so it counts against food days. When they are below 6 they **walk to a Storage chest** that holds cooked food and take a little from it. Off duty they go whenever they are low, getting out of bed for it if they must, then go back. On duty they only go when the ration is empty and no hostile is within 10 blocks; with any food left they stay on duty. Nobody goes while the alarm is up or a raid is on.

A hurt guard with no hostile within 10 blocks eats one nutrition every **2 seconds** (40 ticks) and heals **1 health** per point, awake or asleep. No food in Storage means no healing. When Storage has none, or the chest cannot be reached, they try again after 200 ticks.

Below half health, a guard falls back to within 5 blocks of a healthy awake guard (at least 70% health) within 32 blocks, eats there, and fights again at 80%. With nobody to fall back to, they stay in the fight. Below 30% health they go to bed, and they get back up at 80%. A guard with no bed is never sent to bed this way. A bed does not heal. Food does.

### On patrol, and the alarm

On duty they patrol the Heart, a point just outside each valid building's door, and every Lamp Post and Watchtower the village built from the old ready-made plans.

They attack hostile mobs and raiders inside the claim, within 24 blocks. A neutral mob is attacked when it is hunting a villager. **Creepers are ignored**, because guards are melee. Flying mobs are not chosen. A sword wears down per hit. Armour wears down when they are hit.

The **alarm** is raised when a hostile hurts a villager inside the claim, or when a guard dies. It stays up while a hostile that is hunting a villager is within 24 blocks of a guard and can walk to that villager, and it ends **600 ticks** (30 seconds) after the last sign of a threat. A zombie outside a closed wall, or across water, that cannot get to anyone does not keep the guards up all night. One hostile keeps the alarm up for 2 minutes at most; if it hurts someone, the alarm goes up again. While it is up, every guard who is not wounded and not still training comes on duty, including guards who were asleep, and they gather at that spot. A wounded guard stays in bed.

A vanilla raid whose centre, or one of whose raiders, is inside the claim does the same call-up. See [Raids and sieges](#raids-and-sieges) for what happens when a raid or a siege comes.

## Raids and sieges

Raids and sieges are what the guards, gates, walls, and golems are for. They are hard, and they are meant to be fought **with you in the village**, not left alone.

### Warning

Before a random raid or a siege, everyone within 96 blocks of the Heart gets ominous **gold** chat lines spread over the hours before it ("Scouts have been spotted among the hills..."). When a **raid** starts you get the big title "A raid is starting!" and a **bold red** chat line, and the village bell rings. When a **siege** starts you get a **bold red** chat line ("The dead are coming!") and the bell rings. There is no title for a siege. Only the online Owner, Stewards, and Residents hear these.

### Everyone shelters

When a raid or a siege starts, the bell rings and every villager in the claim, hired or not, **runs straight home**: into their own House bed's room, a free House bed's room, or the nearest valid room. Nobody stops at Storage on the way, and a miner down a shaft comes up and goes home too. Inside they walk about the room, never out of it, and they keep the **door shut** until it is over. Hired workers go back to work when it is over. If it is still raining during work time, they wait at the workplace instead.

When you **win a raid**, or a **siege ends** with the village standing, everyone who sheltered, hired or not, comes out, walks to the village bell and celebrates there for about 30 seconds: they jump, cheer, and now and then let off a firework. Then the workers go back to work and the others to their day. They do not celebrate when it is time to go home or to bed, a new raid or siege stops it, and guards on duty stay on duty. **Guards stay out and fight**, unless they are still training or wounded. A guard on duty keeps the shift in the rain.

### Raids

- Vanilla Bad Omen raids still work. A raid counts as a village raid when its centre or one of its raiders is inside the claim. All your qualified guards come on duty, golems fight, and the Village page shows the raid line: coming, which wave, and how many raiders are left.
- Raids also start **on their own**, rolled once a day at day time 1000 (the game rule `villageheart:random_raids`, on by default). A young village gets a short one; a grown village faces the full raid. Winning a random raid pays the treasury once.
- Guards chase raiders up to 32 blocks past the claim, using the nearest gate if the wall is in the way.
- **Stuck raiders.** A raider that makes no progress toward the village for 12000 ticks and has nobody near starts to **glow**, and you are told. A minute later it flees, so the raid can end. A raider that is moving, fighting, or has someone near it is never removed.
- **Nobody attacks creepers.** Guards and golems ignore them.

### Sieges

A Village or Town can be besieged at night (the game rule `villageheart:sieges`, on by default; a Hamlet is never besieged). Vanilla's zombie siege is replaced: zombies appear at day time 18000 and are drawn toward your villagers, breaking whatever wall stands in the way. Creepers walk to a wall and blow up beside it, and the blast hurts the wall, not the houses behind it.

### Walls take damage

Zombies, raiders, and creepers break the blocks of walls and gates built from the old ready-made plans (game rule `villageheart:siege_damage`, on by default). Gates are the weak point. Stone cracks before it breaks. A hired builder repairs gates first, then broken stone, then cracked stone, from cobblestone in Storage (a fence gate for a gate). Nothing is repaired during a raid or a siege. The Village page lists the raid or siege, then "Walls damaged".

The honest summary: a village with no player in it can lose people to a raid, even behind walls. Stay near, bring a sword, keep the guards fed and equipped, and keep the builder hired.

## Gates, lamp posts, and walls

The ready-made Wall, Gate, Lamp Post and Watchtower plans are gone. Ones already built keep working as below. Walls, gates and lamps you draw yourself are ordinary blocks: light and fence gates behave the same, but guards do not patrol to them, sieges do not target them, and the builder does not repair them.

**Gates.** Hired workers and guards open and close the village's fence gates as they pass, the same way they open doors. Mobs cannot. A gate opens only inside the claim, never while a hostile is within **8 blocks** (a fighting guard who is not falling back may still open it), and never when redstone is powering it. It closes once nobody needs it, and if you pick up the Heart.

**Lamp posts.** A lantern on a fence post. Vanilla refuses a monster spawn in a cell whose block light is above 0. The lantern is light level 15, and that light falls by one per block. On level ground, every cell within **12 steps** (a diamond of blocks, not a circle) is safe from natural monster spawns. Pillager patrols, slimes, phantoms, drowned, spawners, raids, and mobs that walk in from outside are not stopped by the light. Walls and houses shade it. A finished lamp is a guard patrol point. If the lantern is broken, it stops being one.

**Walls.** A finished segment is solid cobblestone, 3 blocks high. A closed ring with gates still lets hired workers and guards through, because they open the gates. Mobs cannot open them. Walls can be broken: see [Raids and sieges](#raids-and-sieges).

**Watchtowers.** Town tier. The ground in front of the entrance is a patrol point. If a ladder is broken, it stops being one. The village remembers up to 64 finished lamps and towers.

## People

Every villager in the village is a person: workers, the unemployed, nitwits and babies alike. Open the **People** page of the Heart (Residents and above) to see them all, and click one for its page.

### Traits

Each villager has two traits, for life. Hover the (i) beside a trait on its page for exactly what it does.

| Trait | What it does |
|---|---|
| Hard Worker | works 10% faster |
| Lazy | works 10% slower |
| Quick Learner | gains job XP 25% faster |
| Early Riser | starts work 500 ticks earlier; leaves the Tavern at 12000 |
| Night Owl | starts work 500 ticks later; a guard on the night shift does 10% more damage (sword or bow) |
| Glutton | eats 20% more food (the Village page's food days count it) |
| Light Eater | eats 20% less food |
| Sturdy | 4 more health (2 hearts) |
| Brave | a guard does 10% more damage (sword or bow) and falls back only below 30% health |
| Timid | a guard falls back below 70% health; walks to shelter 15% faster |
| Chatty | greets twice as often; friendships (and grudges) build 1.5 times as fast |
| Shy | greets half as often; friendships (and grudges) build half as fast |
| Social | goes to the Tavern every night |
| Homebody | goes to the Tavern 1 night in 4 |

Opposites (Hard Worker and Lazy, Brave and Timid, and so on) never come together.

### Friends and dislikes

Every pair of villagers has a score from -100 to +100. Greeting on the road (+1), chatting at the bell (+2), sharing a Tavern table (+2), each day in the same building (+1) and fighting the same raid (+5) bring two villagers closer. About 1 pair in 6 just doesn't get on: for them the same things drive them apart. With nothing happening a score drifts back a point every 2 days. At +30 they are friends, at -30 they dislike each other.

Friends greet twice as often, stand together at the bell and sit at the same Tavern table. Villagers who dislike each other never greet, chat or share a table.

### Teams

Workers in the same building work faster with coworkers they like: **+5%** for each (at most +10%), and slower with ones they dislike: **-10%** for each (at most -20%). A worker's page shows its "Team +5%" or "Team -10%"; hover it to see who. When you hire, pick the building after the job: each choice shows how the villager would get on there. To fix a bad team, choose a worker on the People page, press **Move**, pick another building of the same job and press **Move here**: the worker keeps its job, level, XP and pay.

### Families and life stories

A baby born in the village knows its parents, and the parents their child; family starts at +40 and never falls out. Villagers who were already there "lived here before the Heart". Each villager's page has its life story: hired, levelled up, made a friend, survived a raid, went with the caravan, had a child, and more. Switch the People list to **Remembered** for the last 32 villagers who died, with their stories.

## The Heart screen

Right-click the claimed Heart, or press J from anywhere, in any dimension. Everything on the screen works from far away: hire, fire, ranks, shifts, reserves, and emeralds in and out. Walking away does not close it, and what you pick up meanwhile shows in your inventory at once. Far from home, villagers in unloaded chunks are not in the hire list, while your workers still show. With no village, J says "You have no village yet."

The Heart opens as a book: two parchment pages, with a coloured ribbon for each part hanging out of the right edge. Each part opens with its title, a big first letter in a box of its ribbon's colour, and a small ink sketch; the main button of a page is a red ribbon banner (Deposit all, Assign or Move here, Check now, Order or Post, Transfer ownership). The map scrap and the wax seal on the book are only decoration. Click a ribbon (or press Ctrl+1 to Ctrl+8) to turn to it; the page turns with the book sound. A ribbon you may not open is grey, and its tooltip says why. Lists scroll inside their page with the mouse wheel, a whole row at a time, and always start with a whole row at the top. Nothing is cut off: a long name goes on to a second line, and a button whose words are too long for the page says it shorter (hover it for the whole of it). Done is under the book. On a very small window the whole book is drawn smaller.

- **Village** (red). The village's name is the title. Left: its tier, the goals for the next tier (one line each, the count at the right and a bar under each goal with numbers), recent deaths, **Move the Heart** and **Voices** (how much villagers talk to you). Right: **Needs you** (starving, storage full, strikes, invalid buildings, a raid or siege line, damaged walls; when there are more than fit, the last line says "(+N more)": hover it for the rest), the village's **appeal** and what it is made of (only its score, on the line of Today, when the page is full), **Today** (the average [mood](#mood) and the most common complaint, population and beds, workers and slots, food days left, the treasury, tomorrow's wage bill, in red when the purse is short), and Deposit all / Withdraw 1 / Withdraw 64.
- **People** (blue). Left: everyone, grouped: workers by job, then those with no job, then the children; each with a mark for how they are doing (red when something is wrong). Switch the list between **Living** and **Remembered** at the top. Hover a name for its job and what it is doing. Right: with nobody chosen, what every worker is doing right now (and a sketch of villagers when there is room). Click a villager for its page: job, level and XP bar, fed / bed / paid, what they are doing, the team effect, its [mood](#mood) and why, traits with their (i), friends, dislikes, family (click a name to go to them) and the life story (scroll it). Under the page: assign a job (then pick the building), fire, move a worker to another building of its job, or a guard's Shift and Role. Click the open name again to close the page.
- **Buildings** (green). Left: every marker with its type and a valid / invalid mark (hover for the reasons). Click one for its place, valid or invalid, slots in use, homes or containers, a House's appeal and what would raise it, everything it needs, and **Check now**. With none chosen, the right page lists the builds in progress: the blueprint, the place, the percent, what is short, and the builder's name. An invalid workplace with someone still hired reads "No slots" instead of "Slots 1/0".
- **Stores** (gold). Left: every item in Storage with its count, green when the next caravan would take some of it (only while a merchant is hired). Right: the totals, food nutrition and days, what the last caravan brought, and at the foot what to keep: food in days and every other item (the default export rules).
- **Market** (teal). Left: **Your goods**, filling the page, each with its price a stack, an arrow if it moved, the colour of its tag (green Sale, blue Flooded, gold In demand), its rule and how many are in Storage. At the foot: the search box and the guard switch. Right: at the top the caravan, five short lines, each with a small ink picture: a cart (no merchant, waiting, prep day, or away and home in how many days), a shield (a guard goes with it, or 1 trip in 4 is robbed), a chest (your orders: slots used of the chests' slots, and their cost in emeralds), a scroll (the last trip: emeralds made and orders brought home, or robbed) and a quill (how many towns sent news). Hover a line for the whole story: the news line lists each rumour with its town and goods. Under them **Towns** (the towns' listings; Order or Cancel) or **Contracts** (the towns' offers, Accept; and yours: Qty, price, Due, Post for the goods selected on the left; Cancel). At the foot of the right page: -16 / +16, Sell all, Never or Reset for the goods selected on the left. The Owner and Stewards change it; Residents can look.
- **Members** (purple). Owner and Stewards. Left: every player with their rank and a dot when they are online. Click one for their rank and the buttons to change it, and Transfer ownership.
- **Guide** (rose). Left: the next step, what the village is waiting on, and the list of steps from the first marker to a Town. Right: the step you clicked, with what to do and the recipe when it is a craft. Each building is craft the marker, then make the building count. After Storage, lay a path between two buildings (cobble or similar, unbroken from one to the other). The field comes after the Farmhouse. Crafting checks off when the item is in your inventory. The next three steps sit on the left of the game screen under an underlined Tasks, numbered 1, 2, 3. H, shown beside that word, folds them up. Finishing a step plays the advancement sound. After a builder is hired, the next craft is the Blueprint Book. Save a plan in the sandbox, stock its materials, then place it with the hologram. The wall, gate, lamp post and watchtower steps only show if you had already finished them. The village can ask for emeralds before dawn, a planted field, or a Training Yard. Guards gain no training experience without a yard. Place two targets yourself after the Barracks is built.
- **Charts** (dark blue). How the village has done, day by day. Left: every number it writes down at dawn. The ticked ones have a chart on the right; click a name to tick it or untick it. Population, workers, food days and treasury are ticked when you open the book; babies, wage bill, births, deaths, settlers, caravan emeralds, appeal and average mood are there to add. Right: one chart for each, all over the same days, each drawn from 0 up to its own highest number (written at its top right). Scroll when there are more than fit. Point at a day to read that day's numbers on the left page. A red mark under the charts is a day with a raid or a zombie siege, a dark one a day someone died; point at it to read which. At the foot: the last 7 days, 30 days, or all of them; the village keeps 120. The charts begin at the first dawn after you claim the village (or after you update the mod). A day is only written down if the area around the Heart is loaded at dawn, so days you spend far away leave a gap in the line; births, deaths and emeralds from those days are added to the next day that is written down.

A Visitor can open the Village and the Guide.

The stockpile is the chests and barrels inside valid Storage buildings: chest, trapped chest, and copper chest. Ender chests and shulker boxes are not part of it. A chest that also sits in another room, even in a shared wall, is not stockpile. Building chests that hold tools are not stockpile. Workers put goods in the nearest Storage with space. If every Storage is full, they keep the goods and stop gathering, and the Village page says so.
