# Merchant caravans (#91)

Approved by Kees on 2026-12-17 ("just build it out to green"). This plan replaces the M22 stall sales in DESIGN §5.9. Kees asked
for one PR built in two phases, merged by the parent agent once `verify` is green.

## Goal

The Market stops selling a trickle of goods at the stall. Every 4 days the merchants load a caravan with the goods the player
chose, walk out of the village and come back 3 days later with emeralds and the goods the player bought from other towns. Prices
live: what the village sells floods the market, what it buys pushes prices up, and made-up rival towns move prices too, so buying
on sale and selling later can make a profit. A caravan with no guard can be robbed, and the village can take on contracts for a
bigger reward, with a penalty for failing them.

## Decisions (Kees)

- **Cycle of 4 days.**
  - **Prep day**: the merchant stands at its stall. At the start of work it moves the surplus (the export rules below) from Storage
    into its own Market chest, and the village gets the chat message *"The caravan leaves tomorrow: check its chest."* The player can
    add or take out goods all day.
  - **Departure** (next morning, start of work): the merchants load everything sellable in their chests plus the shopping list, walk
    out about 50 blocks past the claim edge (through a gate when there are walls), and disappear there.
  - **Away 3 days**, then they reappear at that spot on the morning of the 4th day, walk to the stalls, put the imports and nothing
    else in the chests (emeralds go to the treasury), and that day is the next prep day.
- **One chest per merchant per trip** (the merchant's own Market chest, 27 slots). To trade more, hire another merchant. All
  merchants always travel together in one caravan.
- **Anything can be sold.** Every item that is obtainable in survival has a value. Raw items (every natural block and drop: all
  stone kinds such as andesite, diorite, granite, tuff, calcite, deepslate, blackstone, basalt; ores' drops, wood, crops, mob drops,
  nether and end raws) come from a hand-made table. Made items (planks, glass, bricks, tools, armour, ...) are worth their recipe:
  the sum of the ingredients plus a small craft bonus, so armour and tools sell for more than their raw ingredients. Only plain
  items sell: a damaged, enchanted or renamed item stays in the chest (keep it simple).
- **Buying from other towns' listings.** The import catalogue is what rival towns have put in *their* caravan chests: each cycle
  4-6 made-up towns each list 6-12 goods with a quantity and a price (e.g. "Ashford: 64 andesite, 32 glass, 12 iron ingots").
  Common raws show up nearly every cycle, so anything raw can be bought within a cycle or two; rare goods (diamonds, name tags,
  saddles) are listed only to Town villages and level-3 merchants. Listings are limited: buying a
  listing removes it.
- **One price for buying and selling** an item at a given moment. Selling pays that price minus an **exchange fee** (2%
  at merchant level 1, tunable; lower at levels 2 and 3). Buying on sale and selling later when the price is back up is a profit
  ("investing").
- **Living prices, linked both ways.** Each item has one price: its base value x a mood.
  - The village **selling** an item floods it (price down); the village **buying** an item pushes it up. The effect is
    symmetric, so buying and selling the same goods straight back only loses the fee.
  - The village's own pressure fades back toward the base over a few days.
  - **Rival towns** move prices at random each cycle (seeded from the world seed and cycle number, so it can be tested). A
    random event shows as a rumour line on the Trade tab: *"A caravan from Ashford flooded the market with wheat."*
  - Tags: **Sale** (a town event made it cheap), **Flooded** (the village's own selling made it cheap), **In demand**
    (dear). Arrows show up or down since the last caravan.
- **Export rules** per item: *Keep N* (default 64), *Sell all* (keep 0) or *Never sell*. Food keeps 3 days of nutrition by
  default (today's reserve). Tools, weapons and armour default to *Never sell*. Goods claimed by builds and cooks are never
  moved. When the surplus is bigger than the chest, the most valuable goods per slot go first.
- **The shopping list** is paid from the treasury at departure, at the listing's price. What the treasury cannot pay is dropped
  from the bottom of the list (message). The list can hold at most what fits in the merchants' chests.
- **Guards.** "Send a guard" is a switch on the Trade tab. With one guard the caravan is never robbed. With none, 1 in 4 trips is
  robbed: the goods sold and the goods bought are lost, the merchants come home safely with nothing. The guard is away for the 3
  days.
- **Contracts** (phase 2). The village *accepts* a contract: goods by a given caravan, for an emerald reward. Delivered in full:
  the reward. Delivered in part: a bad payment. Not delivered: a charge from the treasury. Rewards are emeralds only. Harder
  contracts come as the village grows, up to obscure blocks.
- **The village posts its own contracts** (phase 2, Kees 2026-12-17): "we need 512 andesite for a build", "we need 64 iron
  ingots". Rival towns fill them. Any item with a value can be asked for, so this is also how to get something no town has listed.
- **No trade partners**, ever.

## Parent's calls (Kees saw them, did not change them)

- Merchant level: lowers the exchange fee (2% / 1.5% / 1%) and adds listings (towns list more and rarer goods). Merchants get XP
  per emerald traded.
- The guard taken is the lowest-level day-shift guard, else a night-shift guard. With no guard hired the tab warns "unguarded".
- A merchant that cannot reach the leaving spot in about 2 minutes leaves from where it is. A caravan never gets stuck.
- Loading order: contract goods first, then sellable goods. Items with no value stay in the chest.
- While away, the merchants and the guard are paid as usual and count toward population and tier. They do not eat village food.
- Breaking the Heart while the caravan is away brings it home at once: unsold goods go back into the chests and the shopping
  money back to the treasury (which then drops as items, as today).
- Contracts: 3 on offer, refreshed when the caravan returns; at most 2 accepted at once. Each is due on a caravan 2 or 3 trips
  ahead. Reward = the goods' value x 1.5 (easy), 2 (medium), 2.5 (hard). Part delivered: half the reward rate for the share
  delivered. Nothing delivered: a charge of 25% of the reward. Hamlet gets easy, Village medium, Town hard.
- Posted contracts (the village's own requests):
  - The player picks an item, a quantity, the price offered per item (starts at today's price), and a due caravan (1 to 3 trips
    ahead). The full amount is taken from the treasury when the contract is posted and held until it ends.
  - Each returning caravan, towns fill some or all of what is still open. Offering at least today's price fills it in full on the
    next caravan; less fills in part, with a smaller share the lower the offer (half the price: about a quarter of it); more fills
    it for sure and pushes the item's price up like any buying. Rare goods (Town tier) fill slower unless the offer is well above
    the price.
  - The goods come home in the caravan chests (they take chest space like the shopping list; what does not fit goes to Storage).
    The emeralds for what was not delivered by the due caravan go back to the treasury.
  - At most 3 posted contracts at once. The player can cancel one before the caravan leaves and gets the money back.
- Owner and Stewards change export rules, orders, the guard switch and contracts. Residents view the Trade tab.

## Out of scope

Trade partners; visible carts or llamas; real bandit mobs; buying outside caravan days; routes; items with components
(enchanted books included); creative-only items (bedrock, spawners, spawn eggs, command and structure blocks, barrier, light,
debug stick, budding amethyst, reinforced deepslate and the like); other dimensions. A village with no merchant sells nothing.

## Steps

Each step: the failing test first, then the code. Rules in `core/` with no Minecraft imports. `scripts/verify.sh --fast` green.

### Phase 1: the caravan

1. **Values.** `core/market` value table for raw items and a recipe valuer (ingredients + craft bonus, smelting adds fuel; cycles
   and unknowns give no value). Glue reads the server's recipes once per load. Tests: `ItemValuesTest` (every raw stone kind
   has a value; an iron chestplate is worth more than 8 iron ingots; a recipe loop terminates; a creative-only item has none),
   and a GameTest `ItemValueGameTests.everySurvivalItemHasAValue` that walks the item registry minus the exclusion list.
2. **Living prices.** Moods, the village's pressure and its fade, town events, the fee, tags and arrows. Tests: `LivingPricesTest`
   (selling lowers the price, buying raises it, the same goods bought and sold back lose only the fee, pressure fades, the same
   seed gives the same events, later lots in one trip sell lower).
3. **Listings.** Towns and their listings per cycle, by village tier and merchant level. Tests: `TownListingsTest` (seeded, tier
   gates rare goods, common raws appear in most cycles, a bought listing is gone).
4. **The cycle, export rules and robbery.** Tests: `CaravanCycleTest` (prep, departure, 3 days away, return; `/time set` back does
   not break it), `ExportRulesTest` (Keep N, Sell all, Never, food days, gear defaults to Never, most valuable per slot first,
   claimed goods stay), `RobberyTest` (no guard 1 in 4, one guard never).
5. **Saves.** New optional claim key `caravan` (cycle, chests' trip cargo, away villagers, rules, shopping list, pressure,
   listings, last trip result). Old worlds load; the old `market` key's reserves become the default rules. Test:
   `CaravanCodecTest` (round trip, old save with a hired merchant, a broken entry drops only itself).
6. **In the world.** Prep, departure (the merchants and the guard leave the world and are saved with the claim, with the same
   identity), the return, robbery, the stuck merchant, the Heart broken mid-trip, a server restart mid-trip. Tests:
   `MarketCaravanGameTests`: `prepDayFillsTheChest`, `departureTakesTheGoodsAndLeaves`, `returnBringsEmeraldsAndImports`,
   `guardGoesAndComesBack`, `unguardedCaravanRobbed` (forced roll), `stuckMerchantStillLeaves`, `brokenHeartBringsCaravanHome`,
   `twoMerchantsTravelTogether`, `awayVillagersSurviveARestart` (save and reload the claim mid-trip). The old stall-sale
   GameTests are rewritten or removed with the rule they test (say so in the commit).
7. **Trade tab** on the Heart: caravan status (prep / away, days left, guard switch), the price list (search box; stock on hand
   first; price, arrow, tag, export rule), town listings with a buy toggle and chest space used, rumours, last trip result.
   Client test screenshot stem `trade_tab`, `-Dvillageheart.l4.only=trade`.
8. **Docs and sim.** DESIGN §5.9 rewritten, PLAYER_GUIDE, CHANGELOG, CODEMAP; the simulation scenarios and their summary use
   caravans. Check the early-money risk below in a `full` sim.

### Phase 2: contracts

9. **Contract rules.** Offers by tier, accept, due caravan, full / part / missed outcomes. Posted contracts: money held at
   posting, fill share by offered price, rare goods slower, refund of the unfilled part, cancel. Tests: `ContractsTest`,
   `PostedContractsTest`.
10. **Contracts in the world and on the tab.** Tests: `ContractGameTests` (`deliveredInFull`, `partDelivered`, `missedCharges`,
    `postedContractFilled`, `postedContractRefundsTheRest`, `postedContractCancelled`). Screenshot stem `trade_contracts`,
    `-Dvillageheart.l4.only=contracts` (both kinds of contract on the tab).

## Risks

- **Villagers away from the world.** The merchants and the guard are taken out of the world and put back with the same UUID. A
  bad save or chunk load could lose one. Step 6 tests a restart mid-trip; worker records stay keyed by UUID while away.
- **Early money.** The first emeralds come about 4 days after hiring a merchant instead of minutes. A poor village may strike
  sooner. Check in the `full` sim and report numbers.
- **Saves.** New keys flat and optional (`RAW_B` / the claim codec), ordinal enums append-only, the old `market` key still read.
- **Balance.** Values, fee, pressure and robbery odds are in `Balance` and are first guesses for playtest.
- **Recipe values.** Mod recipes and odd vanilla recipes (dyes, unpacking blocks) can make cycles or silly values; the valuer
  takes the cheapest path and caps depth.
