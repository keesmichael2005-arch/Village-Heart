# Mood (#133, first half)

Approved by Kees, 2026-12-30. Part of the Living Village work (#140). Wishes, the second half of #133, come in a later round.

## Goal

Every villager has a mood from 0 to 100, and the player can see exactly why. Good homes, food, friends and Tavern nights make villagers
happier and a bit faster. Hunger, missed pay and grief do the opposite.

## Decisions

- **Everyone in the claim** has a mood (unemployed villagers, nitwits and babies too). Only workers get a work effect.
- **Everyone starts at 50.** Each dawn the reasons below are added to 50 and clamped to 0-100: that is the target. Mood moves a third of
  the way toward the target each dawn (at least 1 point while it is not there).

| Reason | Points |
|---|---|
| Cooked dinner | +5 |
| 3 different foods in the last 3 days | +10 |
| House appeal above 40 | up to +15 (linear, full at 100) |
| House appeal below 40 | up to -10 (linear, full at 0) |
| Tavern last night | +10 |
| Each friend (score +30 or more) | +4, at most +12 |
| Raid won | +10, fades to 0 over 3 days |
| New baby in the family | +15, fades to 0 over 5 days |
| Missed one dinner / two or more | -15 / -30 |
| No home | -15 |
| Not paid | -20 |
| Each disliked coworker in the same building | -5, at most -15 |
| A friend died | -15, fades to 0 over 5 days |
| A family member died | -25, fades to 0 over 5 days (not also counted as a friend) |

- **Traits:** Social gets +15 from the Tavern. Homebody gets +5 from it, and its house points (both ways) count double. A Glutton's food
  points (cooked dinner, varied food, missed dinners) count double.
- A House with no appeal score yet gives 0, not a penalty.

| Mood | Score | Work speed |
|---|---|---|
| Miserable | 0-19 | x0.90 |
| Unhappy | 20-39 | x0.95 |
| Content | 40-59 | x1.00 |
| Happy | 60-79 | x1.05 |
| Joyful | 80-100 | x1.10 |

- Mood is one more factor in `Needs.speed`. The Cheerful morning (x1.25) stays and stacks with it.
- **Births:** among the ready pairs the one with the highest average mood is chosen; ties go to the nearest pair, as today. The skip list of
  pairs that could not meet still comes first. Low mood never blocks a birth.
- **Shown:** the villager's page ("Mood 72 (Happy)" and its reasons with their points, such as "+10 Tavern last night"), the Village page
  (average mood and the most common complaint), and a mood series on the Charts bookmark.
- The other systems, the speech work (#162) first, can read a villager's mood band and its strongest reason from one place in `core/mood`.
- Every number lives in `core/Balance.java`.

## Out of scope

Wishes, a villager refusing work or leaving because of mood, thought icons, speech, tier goals.

## Steps

Failing test first, then code. `export JAVA_HOME=$HOME/.jdk25`.

1. **Rules (pure Java, `core/mood`).** Reasons, target, the dawn step, fading, traits, bands, speed factor, village average and most common
   complaint, birth choice. Test: `MoodRulesTest`; `./gradlew --no-daemon test --tests '*Mood*'`.
2. **Saving.** One optional key on `WORLD_CLAIM` (RAW_B is at its limit of 16 fields), read leniently: a missing or broken value means
   everyone starts at 50 and never costs the claim. Test: `MoodCodecsTest` and an old save in `OldSaveTest`; same command.
3. **In the game.** The dawn update after the needs, appeal and people passes; the recent foods written at dinner; grief, raid and birth
   events; work speed; the birth choice. Test: `MoodGameTests`; `scripts/verify.sh --fast`.
4. **Heart book and chart** (after #134 step 5 is on the branch). Test: `MoodClientTests` with `context.takeScreenshot("mood_person")` and
   `("mood_village")`; `-Dvillageheart.l4.only=mood` runs only these and returns.
5. **Balance check.** `starter`, `full` and `raid` simulations against `main` before mood. Anything that shifts goes to Kees.
6. **Docs.** `CHANGELOG.md` under `## Unreleased`, `docs/DESIGN.md`, `docs/PLAYER_GUIDE.md`, `docs/CODEMAP.md`.

## Risks

- **Double punishment:** hunger and missed pay already slow or stop work, so low mood makes a recovery a few days longer. The 10% limit
  keeps it small.
- **Raids:** the raid simulation missed its limits before mood (#144), so compare against `main`, not against the bounds alone.
- **Old saves:** one new optional key; enums are append-only.
