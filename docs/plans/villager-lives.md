# Villager lives (#132)

Approved by Kees, 2026-12-18. Part 1 of the Living Village work (#140).

## Goal

Every villager in the village becomes a person: two traits that change how they work and behave, people they like and
dislike (which speeds up or slows down work in a shared building), a known family, and a life story that grows as
things happen to them. A new **Population** tab lets the player scroll through everyone, click a villager and read it
all. The numbers are on screen, so the player can see who gets along and hire, fire and move workers to build good
teams.

## Decisions

Kees's:

- **Everyone in the claim** gets this: unemployed villagers, nitwits and babies too, not only hired workers.
- **Two traits each**, any mix of good and bad, never a contradicting pair. Each trait has an info (i) tooltip saying
  exactly what it does.
- **Likes and dislikes.** Liked coworkers in the same building speed each other up; disliked ones slow each other down.
- **No trait clashes** (Kees, 2026-12-18: too hard). Dislikes come only from personality clashes between two villagers
  (below). Traits never make two villagers dislike each other by themselves.
- **The numbers are visible** so the player can rearrange workers: relationship scores on the Population page, the
  team effect on the Villagers tab, the team effect in each building when hiring, and a Move action (below).
- **Families:** parents and children recorded from now on. Villagers from before the update read "Lived here before
  the Heart".
- **Remembered:** the dead keep their life story on the Population tab. A Cemetery is later (#142).
- **Couples are parked** (#141). **No book item.** The Population tab is for **Residents and above** (Visitors keep the
  Overview only, as today).
- `docs/DESIGN.md` §11 ruled out personalities and relationships for v1; Kees lifted that on 2026-12-18.

Parent's (approved with the plan):

### Traits

Rolled once from the villager's UUID the first time the mod sees it, then **saved**, so a trait added later never
reshuffles anyone. Contradicting pairs never roll together: Hard Worker / Lazy, Glutton / Light Eater, Early Riser /
Night Owl, Brave / Timid, Chatty / Shy, Social / Homebody. Every number below lives in `core/Balance.java`.

| Trait | Effect |
|---|---|
| Hard Worker | work speed x1.10 |
| Lazy | work speed x0.90 |
| Quick Learner | job XP x1.25 |
| Early Riser | starts work 500 ticks earlier; leaves the Tavern at 12000 |
| Night Owl | starts work 500 ticks later; a guard on night shift does +10% damage |
| Glutton | eats x1.2 food (the Overview's food days count it) |
| Light Eater | eats x0.8 food |
| Sturdy | +4 max health |
| Brave | a guard does +10% damage and falls back later when wounded |
| Timid | a guard falls back sooner; walks to shelter 15% faster |
| Chatty | greets x2 as often; friendship builds x1.5 as fast |
| Shy | greets x0.5 as often; friendship builds x0.5 as fast |
| Social | goes to the Tavern every night |
| Homebody | goes to the Tavern 1 night in 4 |

Trait work-speed factors multiply with the other factors in `Needs.speed` (hunger, housing, pay, cheerful).

### Relationships

- One score per pair, -100 to +100, stored sparsely (pairs at 0 are not stored).
- Events: a greeting on the road +1, a chat at the bell meeting +2, sharing a Tavern table +2, each day working in the
  same building +1, fighting in the same raid +5. Chatty and Shy scale the size of each change.
- **Personality clash:** about 1 pair in 6 (`Balance`) just doesn't get on. It is a pure function of the two UUIDs,
  fixed for life. For a clashing pair the same events count **against** them, so they drift to dislike.
- **Fading:** with no events, a score moves 1 point toward 0 every 2 days.
- **Thresholds:** +30 or more is a friend; the highest is the best friend. -30 or less is a dislike.
- **Family** (parent and child) starts at +40. Family pairs are never a clash.
- **Effects now:** work speed +5% for each liked coworker in the same building (cap +10%), -10% for each disliked
  coworker (cap -20%). Friends greet each other twice as often, drift together at the bell meeting and take the same
  Tavern table. Villagers who dislike each other never greet and never share a table.

### Life story

Entries (newest first): was here when the Heart was placed; born (with parents); arrived on day N; grew up; hired;
fired; moved to another building; levelled up; new friend; best friend; new dislike; a child was born; a friend or family
member died; survived a raid or siege; a guard's raid kills; went on a caravan trip; went on strike; played at the
Tavern for the first time; died (with the cause). At most 40 entries; the oldest go first, but "born" and "was here when
the Heart was placed" always stay. Remembered keeps the last 32 dead villagers.

### Population tab

Right after the Villagers tab (which stays for hiring and jobs).

- **List:** every villager (loaded in the claim, plus recorded workers that are not loaded), sorted by name. A row is
  name, job and level (or Unemployed / Baby), and both traits. It scrolls. A switch at the bottom: Living / Remembered.
- **Page** (click a row): name, job, days in the village, both traits with their (i) tooltips, family (each name
  clickable), best friend, up to 3 friends and up to 3 dislikes, **each with its score** (+42, -35), and the life
  story (scrolls). Back button.
- The page loads when opened (a request for one villager), so the Heart snapshot stays small.

### Seeing teams and moving workers (Kees: "so they can move around")

- **Villagers tab:** each hired worker's row shows its team effect ("Team +5%" green, "Team -10%" red, nothing at 0).
  The tooltip names who in the building they like or dislike, with scores.
- **Hiring:** after picking a villager and a job, the player picks the building (each building of that job with a free
  slot), and each choice shows how the villager would get on there ("Team +5%", "Team -10%"). Today the server picks
  the building (`AssignJobPayload` already carries an optional building).
- **Move:** a hired worker can be moved to another building of the **same job** with a free slot. It keeps its job,
  level, XP and pay. The same building list with team effects is shown. The life story gets "moved to …".

## Out of scope

Couples (#141), mood and wishes (#133), the Cemetery (#142), thought icons, unemployed villagers at the Tavern, new
villager models, a book item, moving a worker to a different job (that stays fire and hire). A village that never opens
the Population tab still gets traits and relationships: they change work.

## Steps

Every test fails before its step. Commands go through Debbie's queue (`./gradlew` joins it by itself).

1. **Traits (rules).** Trait enum (append-only), the once-only roll from the UUID, no contradicting pairs. L1
   `TraitRollTest` (always two, never contradicting, stable), `TraitEffectsTest` (work speed, XP, food, greeting and
   Tavern odds). `./gradlew --no-daemon test --tests '*Trait*'`
2. **Traits (game).** Work speed through `Needs.speed`, XP, food days, max health, guard damage and fall-back, shift
   start and Tavern times. GameTests: a Hard Worker out-works a Lazy one at the same job; a Glutton's food days.
3. **Relationships.** L1 `RelationRulesTest`: gains, clash pairs, fading, thresholds, family start, the coworker factor
   and its caps. Then the hooks: greeting, bell chat, Tavern table, shared workplace each day, raid. GameTest: two
   liked coworkers out-work two who dislike each other.
4. **Life story and families.** L1 `LifeStoryTest` (40 cap, kept entries). GameTests: a birth records the parents; a
   hire, a raid and a death write their entries; a death moves the villager to Remembered and gives friends "a friend
   died".
5. **Saving.** One new flat optional key `people` in `RAW_B` (traits, scores, family, stories, remembered). L1: an old
   save without the key loads; a round trip keeps everything.
6. **Teams and Move.** Team effect on the Villagers tab rows, the building choice with team effects when hiring, the
   Move action (server re-checks rank, same job, free slot). L1 for the team-effect text; GameTest
   `HeartActionGameTests` for Move (keeps level and pay, refuses another job or a full building).
7. **Population tab.** Client test `PopulationClientTests` with screenshots `population_list` and `population_detail`,
   plus one of the hire building choice `hire_building_team`. Key `-Dvillageheart.l4.only=population`.
8. **Docs.** CHANGELOG (Unreleased), DESIGN (a new People section; §11 updated), PLAYER_GUIDE. Remove the dropped
   minecart plan `docs/plans/P3-mine-carts.md` and its P3 lines in DESIGN and ROADMAP (#130).

## Risks

- **Existing job tests.** Random traits and friendships would change the output of today's timing-sensitive
  GameTests. A test-only switch gives every GameTest neutral traits and no relationships unless the test turns them on.
  L3 simulations keep them on (that is the real game); re-measure their balance bounds and note any change.
- **Old saves:** one new flat optional key; old villagers get their traits on first sight.
- **Append-only enums:** traits, life-story entry kinds, Heart tabs.
- **Balance:** the worst case (Lazy, two disliked coworkers) is about x0.72, above the hunger penalty.
