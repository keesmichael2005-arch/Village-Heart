# Archers (#52)

Approved by Kees, 2026-12-18. Built on the same branch as `trade-names-alarm-celebrations-rations.md`, after its steps.

## Goal

A guard can be an archer. A Steward picks Sword or Bow per guard, the same way as the shift. Archers man towers, keep back from the melee, and shoot mobs that attack villagers, and every raider in a raid. Never creepers.

## Decisions (Kees)

- **No new job.** An archer is a guard with role **Bow**. There's a **Role** button (Sword / Bow) next to the Shift button on the Villagers tab, for Steward and above. The default is Sword. Shifts, beds, training, alarm, food and retreat are shared with guards.
- **Bow:** at the start of its shift an archer takes the best bow (enchantments count) from the Barracks chest or Storage, like guard gear, and returns it off shift. **Unlimited arrows.** The bow wears per shot like a sword per hit. With no bow it fights with a sword, and its status is "No bow".
- **Position:** on duty it mans Watchtowers and lamp posts (defence patrol points) first; with none, it patrols with the guards. In a fight it keeps 8–16 blocks back from the target (`Balance`) and shoots.
- **Targets:** any mob that targets or hits a villager (guards and archers count), and every raider during a raid. **Never creepers** (owner rule). It doesn't shoot while a villager, player or golem is on the line of fire, and its arrows never damage villagers, players or golems.
- **Levels:** XP from kills as for guards. Arrow damage gets +0 / +1 / +2 per level (`Balance`, like the melee bonus).

## Out of scope

The smith making bows, special or tipped arrows, roles beyond Sword/Bow (#53), and player walls as defences (#51).

## Steps

1. Rules in core/ (`core/guard/`): the role enum (append-only), target choice (attacker of a villager or raider, never a creeper), stand-off distance, line-of-fire check inputs, bow choice. L1 tests.
2. Save: the role is saved next to the shift pin (`VillageCodecs` GuardShiftEntry area), as a new optional key in RAW_B. GameTest or unit codec test: a save without the key loads with Sword.
3. Glue: archer combat (vanilla `RangedBowAttackGoal`-like behaviour in the guard brain, or `BowAttack`), tower manning, bow gear pick-up and return, the no-bow fallback, friendly-fire protection (a mixin on arrow hits, or owner checks). GameTests:
   - an archer shoots a zombie attacking a villager and ignores a creeper beside it;
   - it holds fire with a villager in the line;
   - it takes a bow from Storage;
   - it mans a Watchtower;
   - with no bow it fights with a sword;
   - its arrow doesn't hurt a villager it hits.
4. Heart UI: the Role button (packet with a rank check like the Shift button). Client test with screenshot stem `guard_role_button`, `-Dvillageheart.l4.only=guard_role_button`.

## Risks

- Saves: RAW_B, flat, optional. Enums are append-only.
- Owner rules: nobody attacks creepers; raids are balanced with the player defending (archers help, but stay within the guard numbers); guards keep the shared patrol loop.
- Docs: DESIGN 5.6 (remove "archers are not built"), PLAYER_GUIDE guards section, CHANGELOG.

---

# Step 7: shelter at home during a raid (#118). Approved by Kees, 2026-12-18.

Changes the owner rule "everyone shelters" (2026-11-11):
- When a raid or zombie siege starts, **every villager in the claim, hired or not**, runs straight to its house: its own House bed's room, else a free House bed's room, else the nearest valid room, as the fallbacks are now. There is **no Storage drop first**, and a villager that is away turns back.
- **Inside, it isn't frozen at the bed.** It strolls about within the house (cells inside that room only), but never leaves it.
- **It closes the door behind it** and doesn't open it until the threat ends. Doors stay shut while villagers are sheltering.
- Guards and archers that are not training or wounded still fight.
- When it ends, **everyone comes out and celebrates** at the bell (#112, widened to unhired villagers too), then hired workers go back to work and the rest to their day.
- Tests (GameTest):
  - a worker carrying cargo far from home goes straight into its house during a raid, with no Storage visit;
  - an unhired villager does the same;
  - over 600 ticks of the raid, the villagers move inside the room but never leave it;
  - the door is closed while they shelter;
  - after the raid both hired and unhired villagers celebrate at the bell.
