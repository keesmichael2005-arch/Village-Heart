# Tavern (#116)

Approved by Kees, 2026-12-18.

## Goal

A village can build a **Tavern**. After the bell meeting, about 3 in 4 workers spend the evening there: they hang out,
eat dinner standing at the tables and listen to music until 13000, then walk home to bed. Some nights a random villager
plays a tune at the note block; otherwise the jukebox plays Stal. A night at the tavern gives a **Cheerful** morning:
that worker works faster until noon.

## Decisions

Kees's:

- **Every room (and open site) may hold up to 15000 air** (was 4096). `Balance.ROOM_MAX_AIR`. The Mineshaft's own
  `SHAFT_MAX_AIR` (4096) is unchanged.
- **Tavern:** Village tier, marker ring oak-log corners (`minecraft:oak_log`) and barrel edges (`minecraft:barrel`), a ROOM building.
- **Table** = any wooden fence with any pressure plate directly on top. No seats; villagers stand around tables.
- **Evening with a tavern:** bell meeting 9000-10000. Tavern-goers walk to the tavern straight after the meeting and hang
  out until dinner at 11000, eat at a table, and leave at **13000** to go home and sleep. Home-goers leave the bell at
  10000 and go home as today.
- **75 / 25:** each worker rolls once per day (75% tavern, 25% home). The roll is a pure function of the worker's UUID and
  the day number, so a reload does not re-roll it.
- **Music:** some nights a random tavern-goer performs at the note block (note-block sounds, note particles above them,
  listeners face the performer and hop now and then). Whenever nobody performs, the tavern's jukebox plays Stal by
  itself, no disc needed.
- **Cheerful morning:** a worker who ate dinner at the tavern works at **x1.25 from 1000 to 6000** the next day. The
  Villagers tab row says "Cheerful" while it lasts.

Parent's (Kees approved with the plan):

- A village **without** a tavern keeps today's evening exactly (bell 9000-11000, home 11000-12000, sleep 12000).
- Required contents: floor >= 16, >= 2 tables, a note block, a jukebox, a light source.
- A performer on **1 in 3 nights** (also a roll of the day), playing from 11300 to 13000. The jukebox is quiet while they play.
- A disc the player put in the jukebox: vanilla plays it as usual and we leave that jukebox alone. Only an **empty**
  jukebox plays Stal, during tavern hours (10000-13000) when nobody performs, and stops at 13000.
- Food is unchanged: dinner is still the abstract meal from Storage at 11000. At the tavern the goer just shows eating
  (holds a food item it ate, eat sound and particles for a few seconds), then puts it away.
- 4 spots per table (the four sides). Extra goers mill about inside the tavern room.
- Who goes: hired workers only. A guard on duty does not go; raids and sieges send everyone to shelter as now.
  Unemployed villagers, nitwits and children stay vanilla.
- Several taverns: each goer uses the nearest valid one in the claim. No route to it: go home.
- Cheerful multiplies with the other speed factors (hungry x0.5 and cheerful = x0.625).
- All numbers (75%, 1 in 3, x1.25, times, 4 spots, floor 16, 2 tables) live in `core/Balance.java`.

## Out of scope

Seats or sitting; a builder blueprint for the tavern; drinks or food stocked in the tavern; non-workers at the tavern;
widening the container-lock box (stays 16 blocks around the marker).

## Steps

Commands go through Debbie's queue (`./gradlew` joins it by itself). Every test below fails before its step.

1. **15000-air rooms.** `Balance.ROOM_MAX_AIR = 15000`; tests that pin 4096 are updated (designed rule changed by Kees).
   L1 `RoomScannerTest.roomOf12000AirIsValid`, `roomOver15000AirIsTooBig`.
   `./gradlew --no-daemon test --tests '*RoomScannerTest*'`
2. **Tavern building.** `TAVERN` appended at the **end** of `BuildingType`; requirements, the table check
   (fence + pressure plate on top), lang lines. L1 `TavernRequirementsTest`; GameTests
   `TavernGameTests.aTavernWithTablesNoteBlockAndJukeboxIsValid`, `aMissingTableSaysNeeds1MoreTable`.
   `./gradlew --no-daemon test --tests '*TavernRequirementsTest*'`, then the gametest run of `TavernGameTests`.
3. **Evening rules** (`core/tavern/TavernEvening`): the daily roll, the phase for a time of day with and without a
   tavern, table spots and overflow. L1 `TavernEveningTest`.
4. **Evening in the world:** a TAVERN activity in `worker/WorkerBrain`, walk to the tavern (route planner), stand at a
   table spot, eating show at dinner, leave at 13000 and sleep. GameTests `goersWalkToTheTavernAfterTheMeeting`,
   `homeGoersGoHomeAt10000`, `goersStayUntil13000ThenSleep`, `noTavernKeepsTheOldEvening`, `guardOnDutyDoesNotGo`,
   `raidSendsTavernGoersToShelter`.
5. **Music:** `core/tavern/TavernMusic` (performer roll and pick, schedule) and `core/tavern/Tunes` (a few short fixed
   tunes as note lists); glue plays them at the note block, note particles, listeners face and hop; an empty jukebox
   plays Stal when nobody performs and stops at 13000. L1 `TavernMusicTest`; GameTests `performerPlaysAtTheNoteBlock`,
   `jukeboxPlaysStalWhenNobodyPerforms`, `jukeboxStopsWhileSomeonePerforms`.
6. **Cheerful morning:** a saved per-villager attachment `villageheart:tavern` (the day it ate at the tavern), read by
   `core/job/WorkSpeed`; "Cheerful" on the Villagers tab row. L1 `WorkSpeedTest.cheerfulMorningIsQuickerUntilNoon`;
   GameTest `aTavernNightGivesACheerfulMorning`.
7. **Screenshot:** L4 `TavernClientTests.tavernEvening`, stem `tavern_evening`, `-Dvillageheart.l4.only=tavern`:
   villagers at tables, the performer at the note block with notes overhead.
8. **Docs:** CHANGELOG (Unreleased), DESIGN (3.2 room cap, 3.3 building table, 4 day shape, 6 food), PLAYER_GUIDE,
   CODEMAP row.

## Risks

- **Bigger rooms touch every building**: a marker that said "Room too big" may now resolve, a big hall may become a
  valid House. Flood fills are bigger (15000 cells max); a GameTest times a full-size scan.
- **Walking home at 13000**: zombie luring starts at 13000 (`LURE_NIGHT_START`). Walls and lamps protect them; without,
  villagers may get hit on the way home. Kees chose 13000.
- **Saves**: buildings save by id string, `TAVERN` appended last; the cheerful attachment is new and optional. Nothing
  added to `VillageState` unless needed, and then flat and optional in RAW_B.
- **Jukebox**: making an empty jukebox play Stal needs glue. Fallback: play the Stal sound event at the jukebox and stop
  it at 13000 / when a performer starts.
