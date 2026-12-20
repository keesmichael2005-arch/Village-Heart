# Changelog

## Unreleased

- **The Heart is a book.** Opening the Heart shows an open leather book with two parchment pages instead of the dark see-through panel. Coloured bookmark ribbons on the right edge take the place of the eight tabs: **Village** (was Overview), **People** (Villagers and Population together), **Buildings**, **Stores** (was Stockpile), **Market** (was Trade), **Members** (was Ranks) and **Guide**. Turning to another bookmark plays the page-turn sound; Ctrl+1 to Ctrl+7 open them in order. Each bookmark is a two-page spread with everything the tab had: People lists everyone on the left, grouped by job, and opens the chosen villager's page on the right, with its buttons (hire, fire, Move, Shift, Role) under it; Buildings, Members and the Guide show the chosen building, player or step on the right page. Move the Heart sits at the foot of the Village's left page. The Market's left page is your goods; the caravan's lines sit in a short block at the top of the right page, above Towns / Contracts. Each Village goal is one line with its count at the right, and alerts that do not fit say "(+N more)" with the rest in the tooltip. Nothing on a page is cut off: a line or button too long for its place ends in "…" with the whole of it in the tooltip, and scrolling pages show whole lines only, always starting with a whole row at the top (no blank gap where a half row was hidden). "1 day in the village", "1 player". Every ribbon has its own colour and icon (the Guide's is rose with a scroll); bookmarks you may not open are grey. On a very small window the book is drawn smaller.
- **Village appeal.** Every House now has an appeal score of 0 to 100: up to 25 points each for light (floor with block light 8 or more), space (12 floor blocks per bed for full points), decoration (flower pots, banners, carpets, bookshelves, candles, lanterns, paintings, item frames and more; each adds a little less) and windows (glass or panes in the walls, one per 8 floor blocks). The village's appeal is 60% its Houses and 40% its outdoors: roads joining the buildings, light on the paths and all over the claim, and flowers and trees by the roads. Bleak, Plain, Cosy, Lovely or Splendid. Houses are scored when checked and every morning, the outdoors every morning. It changes nothing in the game yet, and the Heart book shows it once the Heart book update lands. Old saves load as before; their scores come at the next check and dawn.
- **Move the Heart.** The Owner and Stewards can press **Move the Heart** on the Village page: the Heart becomes a Packed Village Heart in their inventory and the village keeps running. Place it within 16 blocks of a bell inside the village (80 blocks from where it stood) and the village is there, with its jobs, levels, tier, ranks, treasury and buildings. A building left outside the new claim turns red and its workers keep their jobs. Only the latest Packed Heart can be placed. If it is destroyed (lava, fire, the void, an explosion, despawning), the Heart goes back to where it stood, or the nearest free spot beside it, and the Owner and Stewards are told where. Operators: `/villageheart heart home`.
- **Breaking the Heart takes two breaks.** The first break does nothing and tells you to use Move if you only want to move it; a second break within 10 seconds releases the village.
- **Villagers are people now.** Every villager in the village, workers, the unemployed, nitwits and babies alike, has **two traits** that change how it works and lives: Hard Worker or Lazy (work ×1.10 or ×0.90), Quick Learner (job XP ×1.25), Early Riser or Night Owl (work starts 500 ticks earlier or later; an Early Riser leaves the Tavern at 12000; a Night Owl guard hits 10% harder at night), Glutton or Light Eater (eats ×1.2 or ×0.8, and the Village page's food days count it), Sturdy (+4 health), Brave or Timid (a guard hits 10% harder, with a sword or a bow, and falls back later, or falls back sooner and hurries to shelter), Chatty or Shy (greets twice or half as often and makes friends faster or slower), Social or Homebody (the Tavern every night, or 1 night in 4). Traits are rolled once and saved; two that contradict never come together. Each one has an (i) that says exactly what it does.
- **Likes and dislikes.** Every pair of villagers has a score from -100 to +100. Greeting on the road, chatting at the bell, sharing a Tavern table, working in the same building and fighting the same raid bring them closer; about 1 pair in 6 just doesn't get on, and for them the same things drive them apart. With nothing happening a score drifts back a point every 2 days. +30 is a friend, -30 a dislike. Friends greet twice as often, drift together at the bell and sit at the same Tavern table; villagers who dislike each other never greet, chat or share a table.
- **Teams.** In a shared building each liked coworker speeds a worker up by 5% (at most +10%) and each disliked one slows it by 10% (at most -20%). A worker's page shows its "Team +5%" or "Team -10%", with who it likes or dislikes there in the tooltip.
- **Choose the building when hiring.** After the job, pick which building of that job (with a free slot) the villager goes to; each choice shows how it would get on with the workers there.
- **Move a worker** to another building of the same job: it keeps its job, level, XP and pay. Pick the building (with its team effect), then Move here. Owner and Stewards.
- **Families and life stories.** Babies born from now on know their parents, and the parents their children (family starts at +40). Each villager has a life story: hired, levelled up, new friend, survived a raid, went with the caravan, a child was born, and more, up to 40 lines. Villagers from before this update "lived here before the Heart".
- **Everyone in the village** on the Heart's People page (Residents and above), with job and level; click one for its page with its traits, family (click a name to go to them), best friend, friends and dislikes with their scores, and its story. Switch to **Remembered** for the last 32 villagers who died, with their stories.
- Old saves load as before; each villager gets its traits the first time the village sees it.

- **The Tavern** (Village tier; marker: oak logs in the corners, barrels on the edges). It needs a floor of 16, at least 2 tables (any wooden fence with any pressure plate on top), a note block, a jukebox and a light. With a Tavern, the bell meeting ends at 10000 and about 3 in 4 workers spend the evening there: they stand round the tables, eat dinner there at 11000 (holding what they ate for a moment), listen to the music, and walk home to bed at 13000. The rest go home from the bell. Either way a worker puts its tool back in its chest when the meeting ends, a tavern-goer before it walks to the tavern. A village without a Tavern keeps its evening as before.
- Music at the Tavern: one night in three a villager plays a tune on the note block, with notes over their head, while the others face them and hop. Otherwise the empty jukebox plays Stal by itself, no disc needed, until 13000. A disc you put in plays as usual.
- **Cheerful**: a worker who ate dinner at the Tavern works ×1.25 faster the next morning, from 1000 until 6000. The People page shows "Cheerful", and "At the tavern" in the evening.
- Rooms (and open sites) may hold up to 15000 air instead of 4096, so a big hall can be one building. The Mineshaft's limit is unchanged.
- Zombie sieges and random raids no longer keep the chunks they load around the village loaded for good. The siege lets go of the chunks where its zombies appeared when it ends, and a raid of the ring 100 blocks out once it is over, so a long-lived world no longer keeps more and more chunks loaded and ticking. Chunks an older version kept loaded stay so (they cannot be told apart from your own `/forceload`): if you never used `/forceload`, `/forceload remove all` in each dimension clears them.
- A worker you fire now puts its tool back in its own chest, walks to Storage and empties its pockets there, so it no longer carries its old job's things (a farmer's crops, say) into a new job and gets stuck with full pockets. Hired again before it has emptied them, into any job, it still empties them first and then starts work. What Storage cannot take is dropped at its feet.
- The smith no longer says "Nothing to smith" while workers go days without a tool. When its work day ended (evening, the bell meeting, a raid) while it was walking to Storage for a tool or its materials, it kept that order to itself without making it. The smith then skipped that worker, and the worker kept waiting for the smith instead of making its own. Now the order is let go when the walk is cut short, and the smith takes it up again next time it works.
- An unhired villager or a baby that ends up inside a block (a tree grown round it, a block put where it stood) is moved out, as hired workers already were, instead of suffocating there.
- Two villagers meeting at a door, one going in and one coming out, no longer both stand and wait for the other for twelve seconds (again and again, in a mine): the one that goes first comes through and the other waits beside the doorway. This happened most after loading a world. A villager jumping at a step it cannot get up no longer keeps at it all day: it goes round, backs off, or tries again later.
- In the morning before work, hired workers stroll about near their workplace (within 8 blocks of the job block) instead of drifting 40 blocks or more across the village, so they are close by when work starts.
- A stuck villager no longer sends a "cannot reach that place" line to chat. The People page still says when a worker cannot reach where it is going.
- During a raid or a siege every villager runs straight home (no stop at Storage; a miner down its shaft comes up), walks about inside the house instead of standing at the bed, never leaves it, and keeps the door shut. Afterwards everyone who sheltered, unhired villagers too, celebrates at the bell.
- **Archers.** A Steward can make a guard an archer with the new Role button (Sword / Bow) beside the Shift button on a guard's page (People). An archer takes the best bow from its Barracks chest or Storage (unlimited arrows), mans the Watchtowers and lamp posts, keeps 8 to 16 blocks back, and shoots mobs that go after villagers and every raider in a raid. Never creepers, never through a villager, player or golem, and its arrows never hurt them. With no bow it fights with a sword and shows "No bow".
- Workers take the fastest tool in their chest first (copper before stone, iron before copper), and a golden tool only when there is no other tool left for them. Before, gold was handed out before iron.
- A miner with a wooden pickaxe brings up only stone and coal: no copper, iron, redstone, lapis, gold or diamonds. Make a stone pickaxe for ore.
- Guards walk to a Storage chest for their food instead of taking it from afar. Off duty they go whenever their ration is low (getting out of bed for it if needed); on duty only when it is empty and no hostile is near, so a guard with food left stays at its post. Nobody goes during the alarm or a raid.
- After you win a raid, or a zombie siege ends with the village standing, the workers who sheltered come out and celebrate at the village bell for about 30 seconds (jumping, cheering, the odd firework), then go back to work. Not at bedtime, not if a new threat comes, and guards on duty stay on duty.
- The guard alarm no longer stays up all night for a zombie that cannot get to anyone, such as one outside a closed wall or across water: only a hostile that can walk to the villager it hunts keeps the guards called out, and one hostile keeps them out for 2 minutes at most. A villager that is actually hurt still raises the alarm.
- An unhired villager's trade window now shows its name and profession ("Bramda · Farmer"), the same name as on the Heart's People page, so you can tell which villagers you trade with before you hire anyone. The trades are unchanged.
- **Merchant caravans** replace the stall sales. Every 4 days the merchants load a caravan: on the prep day each one moves the village's surplus into its own Market chest ("The caravan leaves tomorrow: check its chest"), you add or take out goods, and the next morning they walk out of the village with it and leave. Three days later they come back with emeralds for the treasury and the goods you ordered in their chests. One chest per merchant per trip; hire more merchants to trade more.
- Anything you can get in survival can be sold: raw goods have a price, made goods are worth their recipe plus a little for the work. Each item has one living price for buying and selling: selling a lot floods it, buying pushes it up, rival towns cause sales and shortages, and an exchange fee (2%, less at higher merchant levels) is taken on sales.
- Per-item export rules (Keep N, Sell all, Never): by default 64 of everything is kept, 3 days of food, and tools, weapons and armour never go. The Stores page's reserves are these defaults.
- Rival towns list goods each cycle; put listings on the shopping list and they are paid from the treasury when the caravan leaves.
- A caravan with a guard is never robbed; with none, 1 trip in 4 is robbed and its goods are lost. "Send a guard" is a switch on the Market page.
- New **Trade** tab on the Heart: the caravan, prices with arrows and tags, export rules, the towns' listings and your orders, the last trip and the rumours. Your goods show the price of a full stack ("2.6e"; one item for what does not stack), with the exact price of one item in the tooltip. A listing shows its goods ("64 Andesite") with its price in the Sale / In demand colour, and the town in its tooltip. The rumour has its own line; hover the last trip or the rumour for the whole story. A contract's goods show each icon with its count beside it, and the contracts column scrolls.
- While away with the caravan, merchants and the guard stay hired and paid, count toward population and the tier, and do not eat. Breaking the Heart while the caravan is away calls it home with its goods and order money.
- The first emeralds now come about 4 days after you hire a merchant, not within minutes.
- **Contracts** on the Market page (switch the right page to Contracts). On each prep day three towns offer a contract: these goods by a given caravan (2 or 3 trips ahead) for an emerald reward, 1.5x the goods' value for a Hamlet, 2x for a Village, 2.5x for a Town, whose contracts ask for rarer goods and obscure blocks. Accept up to 2. Their goods go first when the caravan leaves, from the caravan chests and then Storage, and can go early. Delivered in full: the reward when that caravan comes home. In part by the due caravan: half the reward rate for the share delivered. Nothing: a quarter of the reward is charged from the treasury. A robbed caravan delivers nothing.
- **Posted contracts**: ask the towns for any goods with a price (pick them in the price list, search for goods you have none of), how many, your price (a share of today's price) and the caravan it is due on (1 to 3 ahead), then Post. The money is held from the treasury. At or above today's price it fills on the next caravan; below it fills slower (about a quarter at half price), rare goods need well above the price. The goods come home in the caravan chests; after the due caravan the money for what did not fill comes back. Cancel before the caravan leaves to get it all back. Up to 3 at once. Breaking the Heart gives back the held money; accepted contracts lapse with no charge.

- A zombie siege no longer fizzles when the ground where the zombies appear is not ready yet as it begins (a chunk still loading). The bell rang and the siege was announced, but no zombie came. The zombies now wait for the ground, a second at most.
- Hiring into a building that has a free job block but no spare chest now says "That building needs another chest: each worker needs a chest of their own." instead of "There is no free job block for that job."
- Workers make their own tools twice as fast: a wooden tool takes 1200 ticks of work and a stone one 2400, down from 2400 and 4800, so a worker without a smith loses half a morning instead of most of a day.
- A worker whose workstation you broke and put back somewhere else in the same building goes back to work at it. Before, they stayed on "No workstation" for good.
- What you pick up, or get from /give, while the Heart screen is open now shows in your inventory at once. Before, it showed only once you closed the screen.
- A miner stuck down its shaft with nowhere to come up now shows "Can't reach the Mineshaft" on the People page, not "Away (mining)".
- A miner who dies with part of a haul still waiting for room in its pockets drops it, like the rest of its load. Before, that part was lost.
- Lightning down an open shaft no longer turns the miner working down there into a witch.
- A miner who went down under a potion of invisibility that wore off underground no longer shows up in the shaft, and comes up visible.
- A pen's animals no longer get out through the gate while the rancher holds it open. A cull hit could knock a cow out of the open gateway, where it was left loose in the yard. Animals on a lead still go through.
- The rancher no longer starts culling while a cow is still in love: a lone one that could still breed is calmed first, so no calf arrives in the middle of the cull and one adult too many is culled.
- Villagers plan every walk on a map of every spot they can stand in: inside rooms, on decks and under them, through doors, up stairs and ladders, over bridges. A walk is planned all the way to where they are going, so a worker no longer stops outside the back wall of Storage or under its deck, and goes to bed at night. Ladders, vines and scaffolding are climbed. Roads still win, water is still only for when there is no dry way, and wooden doors and fence gates are still opened (iron doors and trapdoors are not).
- Villagers still never take a short cut through a cave, and only swim when there is no dry way at all, even when the dry way is a long way round (a stream two blocks wide with its bridge far upstream is walked round, not swum). A natural cave is used only when there is no other way; a tunnel or basement you built is walked like any building. A villager who starts in the water swims to the nearest shore and stays out, and a job spot in the water is reached from the shore beside it.
- Villagers at the bell meeting no longer plan a fresh route every time someone jostles them off their spot.
- Villagers step aside for each other: one coming the other way is passed by stepping aside for a moment, and at a bridge one wide or a doorway one waits until the other is through. Villagers also spread a little over roads of about the same length, and at the bell meeting each one walks to its own spot round the bell instead of all pushing for the one beside it.
- On a wide road or bridge every villager walks its own line across it, drifting gently from side to side along the way, so villagers going the same way spread over the road instead of walking nose to tail down one lane. Roads still win, and narrow paths, bridges, doorways, stairs and ladders are walked as before.
- The bell meeting is livelier: once at their spot round the bell, villagers mill about like ordinary villagers, strolling near the bell, walking up to each other to chat face to face, and looking at you when you come close. One who ends up more than 8 blocks from the bell walks back. Nobody hands food to anyone at the meeting, so what a worker carries still goes to Storage.
- Villagers feel less robotic: each walks at its own pace (a little faster or slower than the others), turns its head to look at villagers and players it passes, and now and then two passing on the road stop for a couple of seconds to greet each other before walking on (each at most once every two minutes, never during a raid, a siege or an alarm, and never a guard). A worker standing idle at its workstation fidgets: it looks about, or takes a step or two and comes back. Work speed is unchanged.
- A walking villager no longer heads off somewhere else first. An unhired villager that was on its way to the bell when a raid or siege began goes straight into the house instead of wandering to the bell, or off the edge of the village, and a worker that stops at its workplace no longer sets off towards a free bed far away before it gets on with the job.
- A villager boxed into a corner of a room by chests climbs out over a chest instead of standing there, and a worker whose way is blocked for a while no longer wanders off under a floor or into the water looking for another.
- The builder strips logs and wood for a plan: a plan that needs stripped logs or stripped wood gets them from plain logs or wood in Storage, one for one, at the hut's crafting table, with no axe.
- A miner, lumberjack or rancher with a missing tool now waits for a busy smith instead of making a slow stone one. They still make their own when the smith is idle, stuck, too hungry to work, or has nothing to make it from.
- The Hunter is gone. In its place is the Rancher (Village tier), who works from a Barn. Craft a Barn Marker (a Blank Marker with hay bales in the corners and leads on the edges) and a Feed Trough (planks around a hay bale), the Rancher's job block: one rancher per trough, and the Barn needs a trough and a chest. Fence in some ground next to it with no gaps (fences, fence gates, walls or blocks two high, up to 256 floor blocks), put two cows, sheep, pigs or chickens inside (one kind per pen), and hang a Pen Marker (fences in the corners, wheat on the edges) on the fence. It links to the nearest Barn, and turns red with the reason: "Not fenced in", "Mixed animals: cows and sheep", "Needs at least 2 animals" or "No Barn nearby".
- Every morning the rancher feeds every pair in each pen with feed from Storage (wheat for cows and sheep; carrots, potatoes or beetroot for pigs; seeds for chickens; no reserve is kept), waits for the young to be born, then culls adults only until the pen is back at its limit: one animal per 4 floor blocks, from 2 to 12, babies included. A pen never drops below 2. Without feed the pen does not breed ("Needs feed"), and without an axe or a sword in the Barn chest there is no cull ("Needs axe or sword"); the rancher makes itself a stone sword, or the smith makes one, as for the hunter before. With shears in the chest it shears the sheep. It picks up the meat, leather, wool, feathers and eggs in its pens and takes them to Storage, where the cook finds the meat.
- The rancher also picks up wool, drops and eggs lying against or on top of its pen's fence. About half the wool of a sheep sheared next to the fence lands there, and it used to stay there for good.
- Old worlds: a hired hunter, even one away on a trip, comes back as an ordinary villager at its spot and loses the job; hire it again as a Rancher. Hunting Lodge and Hunting Flag markers disappear and their records are dropped; fletching tables stay as plain blocks.
- Job buildings and Storage no longer need to be fully enclosed. A barn with big open doors or a fenced camp now registers: the marker can hang on any wall, post or fence, the site is the roofed part around it plus whatever walls and fences close in, and gaps up to 3 blocks wide count as closed. A job block with nothing around it says "Needs walls, fences or a roof around it". Houses and Barracks still need a closed room behind a door, and every building that counted before still counts.
- Chests stacked two high in Storage now work. Once the bottom chests were full, every worker carrying goods showed "Storage unreachable" at once, because nobody could stand beside the top chest. Workers now fill the top chest from the floor beside the stack, and a chest with nowhere to stand next to it is skipped for one they can reach.
- Workers no longer lose items when their pockets are full. A tool a worker made for itself, the sticks and planks left over, a cook's food, a smith's materials and a builder's repair stone now go to Storage, and what Storage cannot take is dropped at the worker's feet. The iron and pumpkin of a golem build stopped by breaking the Smithy are no longer lost when the Smithy is far away and Storage is full: they wait until the Smithy is loaded again.
- An invalid workplace on the Heart no longer reads "Slots 1/0". It says "No slots" instead.
- Stockpile counts stay grey, not green, until the village has a merchant.
- A short deposit into Storage does not flash FULL while a Storage chest is still loading.
- Guard duty, beds and open-gate timers are forgotten when the server stops, so a new world in the same game does not inherit the last one.
- A wounded guard falling back no longer holds a wall gate open for the zombie chasing it.
- Fence gates a worker opened close when the Heart is removed.
- A miner away on a trip no longer catches the crosshair or blocks other villagers.
- A trench two blocks deep in front of a wall now always keeps zombies off it. A zombie that fell or jumped into the trench could start hitting the wall in mid-air and then go on breaking it from the trench floor.
- A zombie drawn to a walled village that reaches the wall at a corner, or away from the face nearest the villager it is after, now walks along the wall to that face and breaks in. It used to stop wherever it first touched the wall and stand there, sometimes for most of the night.
- An iron golem or a wandering trader standing still in a doorway, or right in front of a door, now steps aside for a worker who needs to get through, as an idle villager already did, instead of blocking the worker until it gave up. It walks a few blocks out of the way, to a spot it can reach. One on a lead or riding something is not asked: the worker goes round by another way, or waits.
- Two villagers leaving a room side by side through its one door, such as two guards called out by the alarm, no longer block each other in the doorway for up to a minute: the one that gives way now steps back from the door instead of into it.
- A wounded iron golem no longer leaves a raid to be repaired at the Smithy. While a raid is on the village it stays and fights, and one already on its way to the Smithy turns back; it goes for repair once the raid is over.
- A worker who fetched a tool back from Storage, or whose materials you took while they were fetching them, makes its next tool the same day again instead of waiting for the next morning.
- The Blueprint Book is the only blueprint item. At the Builder's Table, "Get a Blueprint Book" is free and shows only when you carry no book; it needs the same rank as starting a blueprint (Steward or Owner). The old single-use Blueprint stays in the game files so old worlds load, but nobody can get one, and one found in your pack turns into a Blueprint Book with the same plan armed when that plan still exists.
- Hold the Blueprint Book and every plan that is placed and not finished shows as a faint blue picture of what is still to build, up to 32 of the oldest, within 96 blocks. Put the book away and they go. The placing picture stays brighter, so the two never look alike.
- Builders craft and smelt. When a plan needs a block that Storage does not have but can be made from raw materials Storage does have (logs to planks and sticks and fence gates, sand to glass, cobblestone to stone to stone bricks), the builder takes the raw items and some fuel, walks to the hut's crafting table and furnace, makes it, and builds with it. Materials another build has reserved are left alone. With no fuel, or not enough raw material, the build waits and says what it needs, as before.
- A Builder's Hut now needs a crafting table and a furnace as well as the Builder's Table and the chest. A hut that already stands without them stops counting until you add both; its builder keeps the job and waits like any worker with no workstation. The Hut blueprint places them for you.
- Hired villagers plan one route across the whole village. On a task walk (to work, Storage, the tool chest, the bell, home to bed, and the morning walk to their job block) they keep to roads and bridges whenever a road connects, however much longer it is: any built block counts (cobble, bricks, planks, slabs, stairs, concrete, dirt path, in any mix), and so does a strip of gravel, sand or stone that stands out from the ground around it. A gravel beach is just ground. They keep out of water unless there is no dry way, never route through caves, and finish the last few blocks into a building or down into the mine themselves. If they get stuck they go round that spot, or back up the way they came and plan again, instead of standing at a wall; a villager who is truly stuck keeps trying. Guards on patrol take the shortest dry way. The walking writes nothing to the log any more. The Guide's "lay a path" step checks for an unbroken road between two buildings, of any length or width.
- Walking fixes since the 1.0.11 playtest: a hired villager now walks on the road their route follows, not on the grass beside it. A walk into a building or down to the mine ends right outside the door or above the shaft, not up to 8 blocks short. A way round a wall or a lake more than 48 blocks off the straight line is found instead of standing at the wall, and a door villagers cannot open (an iron door) is gone round at the first try. A route across a chunk that is not loaded no longer fails where the ground height changes.
- A hired villager crossing a one-block-wide bridge no longer cuts the corner where it steps on or off and falls into the water: a dry route never steps diagonally past a water block.
- Stock blueprints are gone, including the starter cottages. The Blueprint Book and the Builder's Table only show plans your village built. A build that was already running on an old save still finishes. Back up your world before updating: it gains a new dimension, and going back to 1.0.7 may not work.
- The Owner and Stewards can enter a shared creative sandbox from the Builder's Table, build on a 32 by 32 grass floor, and save it by name into the Blueprint Book (up to 100 plans; the same name replaces). Edit loads a plan back, Reset clears the floor, Delete removes a plan. Your inventory, ender chest, experience, health, effects, game mode and position are put away on the way in and given back however you leave: Leave at the table, `/leavesandbox`, dying, or losing your rank. If you quit inside, you come back inside.
- Place a saved plan as a see-through picture of its real blocks. It follows your look until a click locks it, the arrow keys move it one block (up is away from you), sneak-use turns it, and a second click builds. A red picture cannot be built. The builder copies only the blocks in the plan, so you place markers yourself afterwards. Markers, flowing water and blocks villagers cannot get are left out of a plan.
- A wall, gate, lamp post or tower you design is built like any other plan. It is not recorded as a defence (no guard patrol point or wall repair), so the Guide no longer asks for those four steps.
- The Blueprint Book has its own item picture.
- Hired villagers will not path off a drop of two blocks or more, so they stop walking off roofs and dying to fall damage. They walk until they arrive, and prefer a village path or stairs when they are not in a fight. Grass is still allowed. Guards on patrol take the fastest route, with no 40-second walk cap. Fetches, dropped-item pickups, a cook's walk to the crafting table, and a golem's walk to the Smithy no longer abort because the walk took too long. If someone is stuck, the villager keeps trying. When a villager dies, Residents and above see their name, job, and the block they died on. The Hamlet Guide asks you to lay a path between buildings after Storage.
- A hired villager stuck on the way to a job target (a tree, a crop, a build spot, a shaft, a hunting ground) gives that target back to the job, which tries another or tries again later, instead of standing there forever. Walks home, to Storage, to the bell and to the tool chest keep trying, and a Storage walk boxed in by natural leaves breaks out again.
- A worker whose bed cannot be reached no longer keeps walking towards it all through the next day instead of working. The walk home keeps trying only while it is time to go home or sleep, and the walk to the bell only during the meeting.
- A builder that gets stuck inside its own site, up on a low wall for example, now gets out by the nearest side and carries on building. One standing half over the edge of the floor no longer reports itself as the thing in the way.
- A merchant who stopped in a far corner of the square beside the stall now sells, instead of standing there all day as if they could not reach it.
- Hired villagers preferring village paths no longer mistake open air for walkable ground, and that mistake no longer spreads to other mobs' path-finding.
- Stewards are close to co-owners. They can take emeralds out of the treasury and use the Members page. On that page they can only move players below Steward between Resident and Visitor: only the Owner makes or changes a Steward. Breaking the Heart and handing the village over stay with the Owner alone.
- Right-click a hired villager and the pocket window shows their name in the title.
- On a server, one player in bed skips the night (or a thunderstorm) for everyone. The rest can stay up.
- A farmer harvests until the field is done, then hangs around the Farmhouse. During work they walk to Storage only when every crop they will hand in is at least 32, or one of those crops is a full stack of 64. A full pocket no longer sends them. A full stack of seeds is put in the Farmhouse chest (they keep 16). If there is nothing to harvest they stay at the Farmhouse and only empty at Storage at the end of the day. Composting no longer interrupts a harvest. They keep 16 of each seed, carrot, and potato.
- Press J anywhere, in any dimension, to open the Village Heart screen. It is the same screen as right-clicking the Heart, and everything on it works from far away, emeralds included. Walking away no longer closes the screen. Rebind J in Controls under "Village Heart". Far from home the hire list may be empty, because the screen only sees villagers in loaded chunks. With no village, J says "You have no village yet."
- A long walk home follows the meeting. A new tree 700 blocks out stops at day time 2000, and a level-1 hunt with no walk starts no later than 5700. A hunter who is still out reads Away on the People page.
- Two blacksmiths at two furnaces each use their own anvil. A craft stays uncommitted on the walk back, so a tool put in the camp chest still cancels an order that has not started. If the other smith is blocking the furnace, the craft is saved from where this one stands. Work still pauses at dusk.
- Hired villagers keep a villager's day. They work until late afternoon, meet at the bell, then go home. Someone already in bed stays there, and a guard on duty does not attend. They stand beside a workstation, and they walk up to the Storage chest and put goods away one item every quarter of a second. A cage of natural leaves still counts as boxed in, so they break out and finish that drop-off.
- A striking worker goes home to bed at the end of the day.
- Right-click a hired villager to see the eight things they are carrying, in the trading window, plus their name, job, level, and what they are doing. You can look, and you cannot take anything. Each worker has their own chest: the tool comes out in the morning and goes back at the end of work, and gathered goods go to Storage when those slots are full. The tool in that pocket is not a load, so they keep working while they hold it, and a worn tool is put in Storage when its replacement is made.
- A worker whose bed is farther than the short vanilla walk still gets home. Home time drops the rain stand's walk to the workplace and uses the long path to that worker's bed. A barracks bed is not the bed when a House bed is in reach, and they lie down at sleep time, not on the walk home.
- A farmer works the whole connected field, not only the circle around the composter. A lumberjack cuts inside a circle around a chopping flag, and a hunter walks to a hunting flag. Both flags can sit up to 128 blocks from the Heart, and a long walk sends that worker home before the work day ends.
- Hired workers wait inside their workplace while it rains, snows, or thunders during work time, and go straight back to work when it clears. Guards on duty stay out. The People page says "Out of the rain".
- Breaking a workplace no longer fires the worker. They keep the job, the level, and their pay, and wander inside the claim until a workplace of their job is valid again. The Heart says "No workstation". An unpaid striker wanders the same way, and the row still says "On strike".
- Client tests keep draining spawn chunks while a world loads, and they no longer log a line on every tick of that wait. A slow machine was sitting on the loading screen until the test gave up.
- A Blueprint Book, crafted from a book and two paper, holds every plan. Pick one, place it, and the book stays in your hand. You can place as many as you like. The builder finishes them when the blocks are in Storage. Press V to see the ones that are not built yet. The Guide asks you to craft the book after you hire a builder.
- The Heart has a Guide tab. The next three steps sit on the left under an underlined Tasks, numbered, and H beside that word folds them up. The advancement sound plays when a step is checked off. Click a step for the instructions and the recipe. Crafting counts as soon as the item is in your inventory. Each building is craft the marker, then make it count, and the field comes after the Farmhouse.

Fixes and changes since 1.0.0 go here (see `docs/WORKFLOW.md`).

## 1.0.0

Player-facing notes for Village Heart on Minecraft 1.21.11. Grouped by what you can do in a village. Numbers match the design: claim radius, wages, dinner, building sizes, and the rest.

This is the first full version. It has three tiers (Hamlet, Village, Town) and the whole loop: jobs, wages, the market, building, guards, raids and sieges, walls, the smith, and growth. Custom art (textures and screen sprites) is included.

### Claim a village

Craft a Village Heart from gold ingots, emeralds, and a diamond, and place it within 16 blocks of a bell. That village is yours. One village per world. The claim is an 80-block sphere around the Heart. A Mineshaft or a Hunting Ground may sit up to 128 blocks out.

You are the Owner. Only you can break the Heart. Breaking it clears every job, turns villagers back into ordinary villagers, and drops the treasury as emeralds. The claim, ranks, treasury, tier, buildings, and workers are saved with the world.

### Ranks

Owner, Steward, Resident, and Visitor. The Owner sets ranks and can hand the village to a Steward or a Resident. Stewards hire, fire, start blueprints, and set guard shifts. Residents open the village chests and deposit emeralds. Visitors see the Overview only.

Visitors cannot open or break containers inside claimed rooms, and they cannot break markers. Ranks are not grief protection: walls can still be broken, and hoppers, pistons, explosions, and golems are not stopped. An operator can assign a new owner of an abandoned village with `/villageheart owner`.

### Markers and buildings

Craft a Blank Marker from 8 planks around an item frame, then a building marker with that blank in the centre and the building's ingredients around it. Place the plaque on the outside wall by a door.

Grey means not checked yet, red means invalid (right-click for the reason), green means valid. A room has to be enclosed, under 4096 air blocks, big enough for its type, and stocked with the blocks that type needs. One room cannot belong to two markers.

Hamlet rooms: House (floor 12, a bed and a light), Storage (floor 9, two chests or barrels), Farmhouse, Lumber Camp, and Kitchen (floor 9). Village rooms: Builder's Hut, Mine, Hunting Lodge, Barracks (floor 16, a bed per guard), and Market. The Smithy room (Town, floor 12, blast furnace, anvil, chest) is the blacksmith's workshop.

Outdoor sites: a Mineshaft at least 12 deep with 8 rails and a light, a Hunting Ground with 40 grass, leaf, or log blocks, and a Training Yard with 2 armor stands or targets.

### Work

Hire an adult on the Villagers tab. A hired villager stops trading. The work day runs from day time 1000 to 11000, dinner is at 11000, and they sleep from 12000. They carry one stack and deliver it to the nearest Storage.

- **Lumberjack** (Chopping Block, needs an axe). Fells a whole natural tree near the camp and replants it. A stone axe takes about 2 seconds a log. Placed logs and logs inside buildings are left alone.
- **Farmer** (composter). Harvests and replants wheat, carrots, potatoes, and beetroots within 24 blocks. A hoe is a ×1.25 bonus. They do not till new fields.
- **Miner** (stonecutter, needs a pickaxe). Walks into a Mineshaft and returns with a haul every 2 in-game hours. The ore depends on how deep the shaft goes, from cobblestone and coal near the surface to iron, gold, and a rare diamond below Y 0.
- **Hunter** (fletching table, needs a bow, crossbow, or sword). Hunts for 3 in-game hours and brings back meat, leather, feathers, and sometimes a rabbit hide. A bow with an arrow adds one meat. Two trips a day at level 1, three after that.
- **Cook** (smoker and crafting table). Cooks meat and potatoes, bakes bread from 3 wheat, and makes beetroot soup. Needs coal, charcoal, or logs.
- **Builder.** Puts up blueprints. See below.
- **Guard.** See below.
- **Merchant.** Sells surplus for emeralds, and never goes on strike. See below.
- **Blacksmith.** See below.

Tools in the job chest set the pace: wood ×1, stone ×2, copper ×2.5, iron ×3, diamond ×4, netherite ×4.5, gold ×6. Workers gain XP and reach level 2 at 100 XP and level 3 at 300. Speed is ×1, ×1.25, ×1.5. Hamlet caps them at level 1, Village at 2, Town at 3.

With no smith yet, a lumberjack, miner, hunter, or farmer makes their own wooden or stone tool when they have none, or when the one they have is nearly broken. Stone if Storage can afford it, otherwise wood. At level 1 that takes 2400 ticks for wood and 4800 for stone.

### Food, needs, and dinner

At day time 11000 every loaded villager in the claim eats from Storage. An adult needs 10 nutrition, a child 5. Cooked food is served before raw. Bread is 5, a baked potato is 5, cooked beef is 8, a carrot is 3, an apple is 4.

One missed dinner slows work to half. Two or more stops work. Nobody dies of hunger. No bed in a valid House slows work to ×0.75. The Overview shows how many days of food are left.

### Wages and the treasury

Deposit emeralds at the Heart (Resident and above). Only the Owner withdraws. The cap is 100,000 emeralds.

Dawn pays 1 emerald to a level 1 or 2 worker and 2 to a level 3. If the purse is short, people are paid in hiring order and the rest strike until emeralds come in. A new hire is charged the same day. Strikers do no work. The merchant never strikes: their sales pay every wage, their own first.

### Tiers

The village starts as a Hamlet. At dawn it can rise one tier, and the tier never falls.

Village needs 6 population, 3 workers, a valid Storage, Farmhouse, and Kitchen, and 3 fed days in a row. It unlocks the builder, the mine, the hunt, the barracks, the market, and the blueprints other than the Watchtower, and job level 2.

Town needs 12 population, 8 workers, 2 guards, 7 fed days in a row, and a treasury that has held at least 32 emeralds after wages. It unlocks the Watchtower, the Smithy and the blacksmith, and job level 3. Town is the top tier in 1.0.

### The market

A merchant at a Market Stall sells one lot of surplus about every 30 seconds, for 1 emerald into the treasury. The village keeps 3 days of food and 64 of anything else. Those reserves are set on the Stockpile tab.

A lot is 8 logs, 20 wheat, 22 carrots, 26 potatoes, 15 beetroot, 16 cobblestone or cobbled deepslate, 10 coal, 6 raw iron, 14 raw copper, 4 iron ingots, 4 leather, or 10 cooked meat or fish. A merchant sells at most 16, 20, or 24 emeralds a day by level. The whole village sells at most 32.

### Builder and blueprints

From the Builder's Table, a Steward takes a blueprint and stamps the footprint. Green particles mean the site is allowed. Sneak rotates it. A second click confirms. Walls and gates are two clicks, a straight level line of at most 32 blocks.

The builder reserves materials in Storage, clears natural ground, and places one block every 3.5 seconds at level 1 (2.8 s at level 2, 2.3 s at level 3). They do not break a marked building. A site on a tree, in lava, or outside the claim is refused.

Blueprints: Small House and Storage Shed (a 5×5 floor inside a 7×7 shell), Farm Plot (11×11 fenced field around water), Wall Segment, Gate, Lamp Post, and, at Town, a Watchtower.

### Guards

A new guard starts with a wooden sword, no armour, and 20 health, and spends one day training. You can hire a guard only by day. They qualify at dusk and fight that night. Sparring at a Training Yard is how they gain XP off duty. Level 2 is 30 health and +1 damage. Level 3 is 40 health and +2 damage.

With 1 to 3 guards, all of them work nights. From the fourth guard, one per four works days, and the more experienced guards take the nights. A Steward can pin a shift.

They patrol the Heart, the doors, the lamp posts, and the watchtowers, and they fight hostiles in the claim. Creepers are left alone. There is no free healing: a ration of up to 12 nutrition from Storage heals 1 health a point, one point every 2 seconds. Below half health they fall back behind a healthier guard.

If a hostile hurts a villager, or a guard dies, the alarm wakes every guard who is not wounded or still training. It lasts 30 seconds after the last threat. A vanilla raid that reaches the claim does the same.

### Gates, lamps, and walls

Hired workers and guards open fence gates. Mobs do not. A gate stays shut while a hostile is within 8 blocks, and while redstone is powering it.

A lamp post stops natural monster spawns within 12 steps on level ground. A cobblestone wall is 3 high. A watchtower is a patrol point. Up to 64 finished lamps and towers are remembered.

### The blacksmith

Town tier, at a Smithy (blast furnace, anvil, chest). The smith smelts raw iron, copper, and gold, and makes a tool or armour piece only when a worker is missing one or has a worn-out one: the best tier the village can afford, never a spare, never an upgrade of a working tool. Crafting is slow (an iron tool is 2400 ticks of work). Worn gear in the Smithy chest is repaired with ingots, a quarter of its durability per ingot. The smith also builds iron golems from 36 iron ingots and a carved pumpkin (one day of work, at most one golem per 5 villagers) and heals hurt golems at 25 health per ingot. Vanilla golem spawning is off inside the claim. Golems and guards never attack creepers.

### Growth

At each dawn the village may start one birth, if there is a free bed in a valid House, 3 days of food, and two adults who are fed and housed. Inside the claim, feeding villagers does not make babies any more; this is the only way.

### Raids and sieges

- **Warnings.** Before a random raid or a siege, players near the Heart get ominous gold chat lines. A raid start shows the big title "A raid is starting!", a bold red chat line, and rings the bell. A siege start shows a bold red chat line and rings the bell (no title).
- **Everyone shelters.** When a raid or siege starts, the bell rings and every villager in the claim goes indoors. Guards stay out and fight.
- **Random raids** start on their own, rolled once a day (game rule `villageheart:random_raids`). A random victory pays the treasury once. Vanilla Bad Omen raids work too, and call the guards.
- **Stuck raiders** glow with a chat warning after 12000 ticks without progress and nobody near, then flee a minute later.
- **Sieges** (game rule `villageheart:sieges`; never for a Hamlet) replace vanilla's zombie siege: zombies appear at day time 18000 and are drawn to villagers, breaking walls in the way. Creepers blow up beside walls.
- **Walls take damage** (game rule `villageheart:siege_damage`). Gates are the weak point. A hired builder repairs gates, then broken stone, then cracks, from Storage, but never during a raid or siege. The Overview lists the raid or siege and the damaged walls.
- Raids are balanced for a village with a player defending it. A village left alone can lose people.

### Art

Custom textures and screen sprites replace the placeholder Heart icon and the vanilla textures the chopping block and marker edges borrowed.

### Known limits

See `docs/RELEASE_NOTES_v1.0.md`: the no-player raid and siege simulations can fail their bars, and a few timing-bound tests are flaky under load.
