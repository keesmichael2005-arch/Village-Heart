# Trade-window names, guard alarm, celebrations, ration walk

Approved by Kees, 2026-12-18. Issues: #111, #19, #112, #113. One PR into main with the `playtest` label. Kees merges.

## Goal

An unhired villager's trade window shows its name and profession, so Kees can match it with the Villagers tab and not hire the ones he trades with. The guard alarm ignores hostiles that can't reach anyone. Workers celebrate at the bell after a raid or siege is won. Guards walk to Storage for their food.

## Decisions (Kees)

1. **#111** Unhired vanilla villagers: the trade window title reads `<name> · <profession>`. The name is the one the Heart's Villagers tab uses: the custom name if it has one, else `VillagerNames.of(uuid)`. The profession is vanilla's profession name. Only the title changes: trades, levels and the level text are untouched.
2. **#19** Both rules:
   - A hostile raises or holds the alarm (`GuardAlarm.refresh`) only when it has a walkable path to the villager it targets. A zombie outside a closed wall ring or across water doesn't count. Cache the path check per hostile, so it isn't planned every tick.
   - One hostile can hold the alarm for at most 2 minutes (`Balance`, 2400 ticks), counted from when it first held it.
   - A villager actually hit still raises the alarm as now.
3. **#112** When a raid or zombie siege ends with the village standing (a raid victory, or a siege that ends), sheltered hired workers come out and walk to the village bell. For about 30 seconds (`Balance`, 600 ticks) they celebrate there like vanilla villagers after a raid: jump, the celebrate sound, and now and then a firework. Then they go back to their job. Not during a new threat, not at night when it's time for bed, and guards on duty stay on duty.
4. **#113** A guard whose ration is below 6 points walks to Storage and takes cooked food from a Storage chest it stands beside, instead of the remote withdraw. **Off duty:** whenever it's low. **On duty:** only when its ration is empty and no hostile is within 10 blocks. Never while the alarm is up. Nothing in Storage means the same retry as now. Food still counts against the food days.

## Out of scope

Guard roles (#53), player walls as defences (#51), the Villagers tab layout, any change to trades or hiring.

## Steps

1. #111: a mixin on the villager's trade opening sets the title. GameTest: the menu title an unhired villager sends to a player is `<name> · <profession>` (capture the open-screen title). Client test with screenshot stem `trade_window_name`, `-Dvillageheart.l4.only=trade_window_name`.
2. #19: rules in `core/` (`GuardAlarmRule`: counts / cap), glue in `GuardAlarm`. GameTests: a zombie outside a closed wall ring targeting a villager inside raises no alarm; the same with a gap does; an unreachable hostile that once held it lets it drop after the cap.
3. #112: a celebration state after a threat ends; glue in the shelter / worker brain. GameTest: after a raid win, a sheltered worker reaches the bell, celebrates (at least one jump or the celebrate sound recorded), and is back at its job within the window plus its walk.
4. #113: the guard's refill becomes a walk to Storage (like the gear or deposit trip). GameTests: an off-duty guard with a low ration is beside a Storage chest when the ration fills; an on-duty guard with 1 point left does not leave; an on-duty guard with 0 points and no hostile goes.

## Risks

- **Saves:** runtime state only. Anything saved goes in RAW_B, flat and optional.
- **Owner rules:** raids are balanced with the player defending, so the alarm must still rise for real attacks. Nobody attacks creepers. Builder pace is unchanged.
- **Docs:** DESIGN (Guards: alarm and food; threats: after a threat ends), PLAYER_GUIDE, and CHANGELOG under `## Unreleased`.
