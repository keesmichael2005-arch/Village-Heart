# Code map

Where each feature lives. Paths are under `src/main/java/dev/villageheart/` unless noted.

- **Rules (pure Java):** `core/<feature>/`, unit-tested in `src/test/java/dev/villageheart/core/<feature>/`.
- **Minecraft glue:** the matching package outside `core/`, often `worker/<job>/` for jobs.
- **In-world tests:** `src/gametest/java/dev/villageheart/gametest/<Feature>GameTests.java`. Each feature has a `<Feature>TestSupport` helper.
- **Client tests and screenshots:** the matching `<Feature>ClientTests.java` in the same folder.

Start with the rules package. Most behaviour changes, numbers included, belong there.

## Everywhere

| What | Where |
|---|---|
| Mod entry point, registration | `VillageHeart.java` |
| **Every tunable number** (rates, wages, timings, raid sizes, tier goals) | `core/Balance.java` |
| The saved village (claim, owner, treasury, tier, buildings, workers); retired ids of old saves (`LegacySave`: the Hunter) | `core/VillageState.java`, `core/WorkerRecord.java`, `core/BuildingRecord.java`, `core/LegacySave.java`; saved data glue in `world/` |
| Claim radius and geometry | `core/ClaimRules.java`, `core/ClaimGeometry.java`, `core/WorldClaim.java` |
| Mixins into vanilla | `mixin/` (main), `src/gametest/java/.../gametest/mixin/` (test-only) |
| Blocks and items (Heart, markers, Chopping Block, Builder's Table, Market Stall, Feed Trough, Blueprints) | `block/`, `item/`, `build/BlueprintItem.java` |
| Recipes, loot, tags | `src/main/resources/data/villageheart/` |
| Textures, models, lang (all player-visible text) | `src/main/resources/assets/villageheart/` (`lang/en_us.json`) |
| Client: Heart screen, rendering, art | `src/client/java/dev/villageheart/client/` (`heart/`, `build/`, `art/`) |

## Features

| Feature | Rules (`core/…`) | Glue | GameTests (`…GameTests`) |
|---|---|---|---|
| Heart block and screen tabs, networking | `heart/` | `heart/`, `heart/net/`, client `heart/` | HeartAction, HeartScreen, VillageHeart |
| The Heart as a book (#148): bookmarks, page turn, two-page spreads, scaling | `heart/HeartBook` (L1 `HeartBookTest`), `heart/ScrollStops` (L1 `ScrollStopsTest`) | client `heart/HeartScreen` (the spreads, title rows, `layoutProblems`), `heart/PageButton`, `heart/BannerButton` (#155), `heart/PageSearchBox`, `art/ModTextures` (`HEART_BOOK`, ribbons, seal, map scrap, sketches); art from `scripts/art/heart_book.py` (L1 `GeneratedAssetsTest.heartBookArt`, `heartBookOrnaments`), icons from `tools/InkArt` (L1 `GeneratedAssetsTest.heartIconsAreInkOnParchment`) | every Heart client test; L4 `HeartBookClientTests.bookmarks` (`heart_book_village`, `_people_empty`, `_people`, `_buildings`, `_stores`, `_market`, `_members`, `_guide`, `_charts`; `-Dvillageheart.l4.only=book`); L1 `HeartTextsCountTest`; frames via `HeartScreenClientTests.bookShot` |
| Moving the Heart (#146): Move on the Overview, the Packed Village Heart, the home search for a lost one, the two-step break | `heart/HeartMove` (L1 `HeartMoveTest`), `VillageState.packedToken` (L1 `VillageStateCodecTest`, key `packed_token`) | `heart/HeartMoves` (pack, place, lost item, `confirmBreak`), `heart/HeartMoveCommands` (`/villageheart heart home`), `item/PackedHeartItem`, `item/PackedHeart` (component `villageheart:packed_heart`), `heart/net/MoveHeartPayload`, `rank/ContainerProtection.allowHeartBreak`, client `heart/HeartScreen` (`moveHeartBar`) | HeartMove (`HeartMoveGameTests`, helpers `HeartMoveTestSupport`; the two-step break in `VillageTestSupport.breakHeart`); L4 `HeartMoveClientTests.heartMove` (`heart_move_button`, `packed_heart_tooltip`; `-Dvillageheart.l4.only=heart-move`) |
| Ranks | `rank/`, `Rank.java` | `rank/` | Rank |
| Markers and room validation (flood fill), open job sites (`OpenSiteScanner`, `GroundWalk`) | `room/`, `building/` | `room/`, `building/` | Room, Building, Marker |
| Stockpile (Storage chests) | `stock/` | `stock/` | Stockpile, StockpileFacade |
| Hiring, worker status, the work day, the morning stroll near the job block (#29) | `worker/` (`MorningStroll`), `job/` | `worker/` (`MorningStrollBehaviour`), `worker/job/` | Worker |
| Own chest, the eight pockets, deposit trips; a fired worker empties its pockets at Storage (#117) | `job/PocketRules`, `job/ToolDay` | `worker/pocket/Pockets`, `worker/DepositTrip` (clean-out mode), `worker/CleanOut` (the saved mark and its brain), `Workers.fire` / `handBack`, `mixin/VillagerBrainMixin` | WorkerPocket (`firedWorkerEmptiesPocketsAtStorage`, `firedThenHiredElsewhereEmptiesPocketsFirst`) |
| Village walking (3D walk map of cells and moves, route planner over regions then cells, hops, trail; #79; idlers stepping aside, #26) | `walk/` (`WalkMap`, `PieceBuilder`, `MoveRules`, `RoutePlanner`, `StepAside`; each walker's own line across a wide way: `WalkCosts.line`, `offLine`, #93), `path/PathDrop` | `worker/walk/` (`MapBlocks` reads the blocks), `worker/job/WalkTo`, `worker/GoToJobBlock`, `mixin/ServerLevelWalkMapMixin`, `mixin/WalkNodeEvaluatorMixin`, `mixin/MobMaxFallMixin` | VillageWalk, Walk3d, DoorwayBlocker, Worker; L1 `WalkCellsTest`, `RouteThroughBuildingsTest`, `SurfaceFirstTest`, `StepAsideTest` |
| Bell meeting: arrive at an own spot, then mill about near the bell (#92) | `walk/MeetingSpots`, `worker/MeetingMingle` (L1 `MeetingSpotsTest`, `MeetingMingleTest`) | `worker/MeetAtBell`, `worker/MingleAtBell` (vanilla `SocializeAtBell`, the bounded stroll, the chat), MEET activity in `worker/WorkerBrain` | Lively (`meetingVillagersMingle`), Worker; L4 `LivelyClientTests.meetingMingle` (`meeting_mingle.png`, `-Dvillageheart.l4.only=meeting`) |
| Livelier walkers: own walk speed, heads turn to passers-by, greeting, fidget at the workstation (#94) | `worker/LivelyRules` (L1 `LivelyRulesTest`) | `worker/job/WalkTo` (speed, look, greeting; test hook `WalkTo.setLivelyForTest`), `worker/job/IdleFidget` (called by each job's idle stand), `worker/FidgetAtJobBlock` (the rain wait) | Lively (`passingWalkersStopAndGreet`, `walkersWithTheirOwnSpeedArriveAtDifferentTicks`, `aWalkerTurnsItsHeadToAVillagerItPasses`), Walk3d (`twoWalkersPassOnATwoWideRoad`: walkers with fixed lines, `VillageWalkGameTests.idWithLine`); L4 `LivelyClientTests.walkLanes` (`walk_lanes.png`, `lanes`), `greetPass` (`greet_pass.png`, `greet`) |
| Tavern (#116): the building and its tables, the evening (75 / 25 roll, phases, spots, seats), the music (performer nights, tunes, Stal), the cheerful morning | `tavern/` (`TavernTables`, `TavernEvening`, `TavernSeats`, `TavernMusic`, `Tunes`), `job/WorkSpeed.cheerful`, `worker/Needs.cheerful` (L1 `TavernRequirementsTest`, `TavernEveningTest`, `TavernSeatsTest`, `TavernMusicTest`, `WorkSpeedTest.cheerfulMorningIsQuickerUntilNoon`, `ToolDayTest.theToolGoesBackInTheWorkersOwnEvening`) | `tavern/` (`Taverns`: sites, plan, spots; `TavernVisit`: the TAVERN activity; `TavernShow`: the eating show; `TavernMusicSystem`: performer and jukebox; `TavernAttachments`: `villageheart:tavern`), `worker/WorkerBrain.phaseFor` (also the tool errand's evening: `ToolDay.returnsTool`, `pocket/ToolErrand`, `Pockets.mustReturnTool`), `food/Dinner` (the dinner hook) | Tavern (`TavernGameTests`, helpers `TavernTestSupport`); L4 `TavernClientTests.tavernEvening` (`tavern_evening.png`, `-Dvillageheart.l4.only=tavern`) |
| Trade window title of an unhired villager, `<name> · <profession>` (#111) | `heart/VillagerNames` (`shown`, `tradeTitle`; L1 `VillagerNamesTest`) | `mixin/VillagerTradeTitleMixin` | TradeWindow; L4 `TradeWindowClientTests.tradeWindowName` (`trade_window_name`, `-Dvillageheart.l4.only=trade_window_name`) |
| Villager lives (#132): traits, relationships, families, life stories, the Population tab, teams and Move | `people/` (`Trait`, `Traits`, `TraitEffects`, `RelationRules`, `People`, `LifeStory`), `heart/PeoplePages`, `heart/PeopleView`, `heart/PersonPage`, `worker/JobSlots.move` (L1 `TraitRollTest`, `TraitEffectsTest`, `RelationRulesTest`, `LifeStoryTest`, `PeoplePagesTest`, `JobSlotsMoveTest`, `world/PeopleCodecsTest`) | `people/` (`PeopleBook`: reads and writes the book; `PeopleSystem`: the census and the day pass; `PeopleHooks`: raids, sieges, births, deaths, level-ups; `PeopleSwitch`: the GameTest switch), `world/PeopleCodecs` (key `people`), `heart/PersonPages`, `heart/net/PersonRequestPayload`, `PersonPagePayload`, `PeopleViewPayload`, `MoveWorkerPayload`, `worker/Workers.move`, client `heart/HeartScreen` (Population tab) | People (`PeopleGameTests`), Archer (`anArchersArrowKillCountsForItsStory`; L1 `ArcherRulesTest.traitsScaleTheArrowDamage`), HeartAction (`moveKeepsLevelAndPay...`), Growth (`freeBedAndFoodGiveBabyWithinTwoDays` checks the parents); L4 `PopulationClientTests.population` (`population_list`, `population_detail`, `hire_building_team`; `-Dvillageheart.l4.only=population`) |
| Levels and XP | `job/`, `tier/` | `worker/` | Level |
| Food, dinner, needs (fed, housed, paid) | `food/`, `needs/` | `food/`, `needs/` | Needs, NeedsHousing, NeedsWork |
| Wages, treasury, strikes | `economy/` (`StrikeRules`) | `economy/`, `needs/PaidSource.java` | Wage |
| Tiers (Hamlet, Village, Town) | `tier/`, `Tier.java` | `tier/` | Tier |
| Lumberjack, trees | `lumber/`, `tree/`, `TreeTask.java` | `worker/lumber/` | Lumberjack |
| Farmer | `farm/` | `worker/farm/` | Farmer |
| Cook (Kitchen) | `cook/` | `worker/cook/` | Cook |
| Miner (Mine and Mineshaft) | `mine/` (`HaulTable`; a wooden pickaxe gets stone and coal only, #37) | `worker/mine/` | Miner |
| Rancher (Barn, Feed Trough, Pens) | `ranch/` (`RancherPlanner`, `PenRules`, `PenScanner`, `AnimalKind`) | `worker/ranch/` (`RancherJob`, `PenAnimals`, `RanchGear`) | Rancher |
| Self-made wood and stone tools, tool wear; which tool a worker gets (by speed, gold last: `job/ToolRules.rank`, `job/ToolAllocation`, #37) | `gear/`, `job/` | `worker/gear/`, `worker/job/CampTools` | SelfCraft*; L1 `ToolAllocationTest` |
| Merchant caravans (#91): values, living prices, town listings, the cycle, export rules, robbery, the Trade tab | `market/` (`RawValues`, `ItemValues`, `LivingPrices`, `TownListings`, `TradePool`, `CaravanClock`, `ExportRules`, `Robbery`, `CaravanState`, `TradeViewBuilder`, `PriceFormat`) | `market/` (`Caravans`, `MerchantJob`, `ItemValueBook`, `CaravanTestSwitch`), `world/CaravanCodecs`, `heart/net/TradeActionPayload`, client `heart/HeartScreen` (Trade tab) | MarketCaravan, ItemValue, Market; L1 `ItemValuesTest`, `LivingPricesTest`, `TownListingsTest`, `CaravanCycleTest`, `ExportRulesTest`, `RobberyTest`, `CaravanCodecTest`, `TradeViewBuilderTest`, `PriceFormatTest`; L4 `MarketClientTests.tradeTab` |
| Caravan contracts (#91 phase 2): offered (by tier, accept, due caravan, full / part / missed) and posted (held money, fill by price, refund, cancel) | `market/` (`Contracts`, `ContractBook`, `Contract`, `PostedContract`, `ContractCargo`) | `market/Caravans` (offers at prep, `loadContracts` at departure, settlement in `comeHome`, `acceptContract` / `postContract` / `cancelPosted`), `world/CaravanCodecs` (flat keys in `caravan`), `heart/HeartActions` (`AcceptContract`, `PostContract`, `CancelPosted`), client `heart/HeartScreen` (Contracts column) | Contract (`ContractGameTests`); L1 `ContractsTest`, `PostedContractsTest`, `CaravanCodecTest`, `TradeCodecsTest`; L4 `MarketClientTests.tradeContracts` (`trade_contracts`, `-Dvillageheart.l4.only=contracts`) |
| Builder and blueprints, the Blueprint Book, walls, gates | `blueprint/` (`BlueprintCatalog`, `CraftChain`, `PendingBuilds`), `defence/` | `build/` (`BlueprintBookItem`, `CraftBook`, `CraftOrders`, `LegacyBlueprints`, `PendingBuildsSync`), `build/net/`, `worker/build/` (`BuildCrafting`), `defence/` | Build, Defence, Gate |
| Guards (shifts, alarm, rations, training) | `guard/` (the alarm's reach and 2-minute cap: `GuardAlarmRule`, #19; the walk for food: `GuardRation.fetchesFood`, #113) | `worker/guard/` (`GuardAlarm`; the food walk in `GuardRuntime`, decided in `GuardSystem.feed`) | Guard (`alarm*`, `ration*`), SiegeRepair (`rationDoesNotRefillBesideAnEnemy`) |
| Archers: a guard with role Bow (#52) | `guard/GuardRole`, `guard/ArcherRules` (L1 `ArcherRulesTest`) | `worker/guard/GuardCombat` (`scanArcher`, `bowFight`, `shoot`), `GuardGear` (bows), `GuardRuntime` + `PatrolPoints.defences` (towers), `mixin/ArcherArrowFriendlyMixin`; the role in `VillageState.guardRoles` / `VillageCodecs` (`guard_roles`, L1 `VillageGuardRolesTest`); the Role button: `HeartAction.SetGuardRole`, `heart/net/SetGuardRolePayload`, client `heart/HeartScreen` | Archer, Guard (`setGuardRolePacket`); L1 `GuardRoleActionTest`; L4 `GuardClientTests.guardRoleButton` (`guard_role_button`, `-Dvillageheart.l4.only=guard_role_button`) |
| Blacksmith, guard gear, iron golems | `smith/`, `gear/` | `worker/smith/`, `golem/` | Smith |
| Raids: warnings, shelter, stuck raiders | `raid/` | `raid/`, `worker/shelter/` | Raid, RandomRaid, RaidLayout, ThreatShelter, ThreatWarning, ThreatStartMessage, StuckRaider |
| Zombie sieges, wall damage, repair; the chunks a siege or raid loads (#107) | `siege/` (`ChunkHolds`) | `siege/` (`ThreatChunks`) | Siege, SiegeLure, SiegeRepair, ZombieSiege, RandomRaid |
| Celebration at the bell after a won raid or a siege (#112) | `raid/Celebration` (L1 `CelebrationTest`) | `worker/Celebrations` (started by `raid/VillageRaids` and `siege/ZombieSiege.end`), `worker/CelebrateAtBell`, CELEBRATE in `worker/WorkerBrain` | ThreatShelter (`raidWonShelteredWorkerCelebratesAtTheBell`) |
| Shelter at home: straight home, walk about inside, door shut (#118) | `raid/ShelterStroll` (L1 `ShelterStrollTest`), `raid/ShelterPlanner` | `worker/shelter/ShelterRuntime` (`stroll`, `keepDoorShut`, `roomOf`), `worker/shelter/ShelterHold` (held brains stay in shelter or celebration), `worker/shelter/UnhiredShelter` (unhired celebration), `worker/mine/MinerSystem` (comes up), `WorkerBrain.threatened` | ThreatShelter (`raidEveryoneRunsHomeWalksInsideAndKeepsTheDoorShut`, `raidWonShelteredWorkerCelebratesAtTheBell`, `siegeKeepsUnhiredVillagersIndoors`) |
| Village appeal (#134): a House's light, space, decoration and windows; the village's Houses and outdoors (roads, light, flowers and trees); bands and hint | `appeal/` (`AppealRules`, `AppealBook`, `HouseFacts`, `OutdoorFacts`, `OutdoorSurvey`), `walk/RoadLinks.Count` (L1 `AppealRulesTest`, `OutdoorSurveyTest`, `RoadLinksCountTest`, `world/AppealCodecsTest`); in the Heart book: `heart/AppealRow` (a House), `heart/AppealView` (the village), `heart/AppealLines` (their texts) (L1 `HeartSnapshotAppealTest`, `AppealLinesTest`, `HeartCodecsTest.appealRoundTrips`) | `appeal/HouseAppeal` (called by `building/BuildingValidator` after each House check), `appeal/VillageAppeal` (dawn listener `villageheart:appeal` and the survey's `VillageSystem`), `world/AppealCodecs` (key `appeal`), tags `#villageheart:decor` (block and entity type), `#villageheart:window`, `#villageheart:appeal_flowers`; `heart/HeartFacts` hands the facts to the snapshot; client `heart/HeartScreen` (`drawAppeal`, `appealBeside`, `drawBuildingPage`) | Appeal (`AppealGameTests`, helpers `AppealTestSupport`); L4 `AppealClientTests.appeal` (`appeal_village`, `appeal_house`, `appeal_village_alerts`; `-Dvillageheart.l4.only=appeal`) |
| Mood (#133): a score a villager with its reasons, moved each dawn; work speed, the choice of parents, the village's average and complaint | `mood/` (`MoodRules`, `MoodVillage` to read it, `Mood`, `VillageMood`, `MoodBook`, `MoodRecord`), `Balance.MOOD_*`, `worker/Needs`, `growth/GrowthRules` (L1 `MoodRulesTest`, `world/MoodCodecsTest`, `world/OldSaveTest`) | `mood/Moods` (dawn listener `villageheart:mood`; hooks from `food/Dinner`, `people/PeopleHooks`, `raid/VillageRaids`), `mood/MoodSwitch`, `world/MoodCodecs` (claim key `mood`), `needs/Housing.house` | Mood (`MoodGameTests`) |
| Village history and the Charts bookmark (#139): a row of numbers each dawn, charts over 7, 30 or all days | `history/` (`Series`, `HistoryRow`, `VillageHistory`, `HistoryRules`, `ChartMath`), `Balance.HISTORY_*` (L1 `SeriesTest`, `HistoryRulesTest`, `ChartMathTest`, `world/HistoryCodecsTest`, `world/OldSaveTest`) | `history/HistorySystem` (dawn listener `villageheart:history`), `world/HistoryCodecs` (claim key `history`), `heart/net/HistoryRequestPayload`, `HistoryPayload`, client `heart/ChartsPage` | History (`HistoryGameTests`); L4 `ChartsClientTests.charts` (`heart_charts_empty`, `heart_charts`, `heart_charts_hover`, `heart_charts_all`; `-Dvillageheart.l4.only=charts`) |
| Population growth (births, move-ins) | `growth/` | `growth/` | Growth* |
| Death log | `death/` | `death/` | DeathLog |
| Day clock helpers | `time/` | — | — |
| 2-player session | — | — | `MultiplayerClientTests` (L4) |

## Simulations (L3)

| What | Where |
|---|---|
| Scenario files | `sim/scenarios/*.json` (`full` is the 30-day economy gate) |
| Scenario format, metrics, assertions (pure) | `core/sim/` (`ScenarioParser`, `ActionSpecs`, `MetricNames`, `AssertionFunctions`) |
| Runner and scripted actions | `src/gametest/java/dev/villageheart/sim/` (`SimulationRun`, `StarterActions`, `FullActions`) |
| Run one | `scripts/simulate.sh <scenario>`; the report goes to `reports/sim/<scenario>.json` |
| Run a saved player world (#77) | `scripts/simulate.sh --world <dir> [days]` (a copy in `build/run/sim/world`); report `reports/sim/world_<folder>.json` |
| Walk log (#77) | events and summary maths `core/sim/WalkLog`, `WalkSummary` (L1 `WalkLogTest`, `WalkSummaryTest`); writer `worker/walk/WalkLogger` (off unless `-Dvillageheart.walklog`), hooks in `WalkTo`; tracks and night checks `sim/SimWalkWatch` |
| Balance results so far | `docs/M26-results.md`, safe ranges in `docs/M26-bounds.md` |

## Docs

| Doc | Use it for |
|---|---|
| `docs/DESIGN.md` | How every system is meant to work, with the owner's decisions inline |
| `docs/PLAYER_GUIDE.md` | What the player sees. Keep it in sync with behaviour changes |
| `docs/TESTING.md` | Test layers, helpers, and flake rules |
| GitHub issues (`gh issue list`) | Known bugs, ideas and tech debt. The old `docs/archive/BACKLOG.md` was moved into issues on 2026-12-11 |
| `docs/plans/`, `docs/reviews/` | Why things are the way they are (milestone plans and their reviews) |
