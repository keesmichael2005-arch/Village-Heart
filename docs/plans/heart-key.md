# heart-key: the Heart menu from anywhere

Approved by Kees, 2026-12-05.

## Goal

Press **J** anywhere, in any dimension, and the Village Heart screen opens. It is the same screen as right-clicking the Heart, and everything on it works from far away, emeralds included.

## Decisions

- The key is J, rebindable in Controls under the "Village Heart" category (the category SchematicOverlay already registers).
- Every action works from far away: hire, fire, ranks, guard shifts, reserves, deposit and withdraw emeralds.
- Visitors still see only the Overview, the same as at the Heart.
- Right-clicking the Heart is unchanged.

## Out of scope

- No new tabs and no change to ranks.
- The screen only knows about villagers in loaded chunks. Far from home the hire list may be empty, while recorded workers still show.

## Steps

1. **Server.** A new client-to-server `OpenHeartPayload`, rate-limited, opens the Heart screen for the world's village (`HeartScreens.open` with the Heart's own level and position). A Heart menu no longer closes on distance from the Heart: it closes only when the village is released or claimed again (the epoch check). Heart actions (`HeartActions.handle`) accept a menu opened far away; all the other server checks stay (rank re-read, epoch, rate limit, villager looked up in the Heart's dimension). With no village, the player gets the action-bar line "You have no village yet." (text in lang/en_us.json).
   - Tests: `HeartScreenGameTests.openHeartFromAfar` (a player 200 blocks away, and one in the Nether, gets the menu; it stays open; a deposit works) and `openHeartWithNoVillage`.
   - Command: `scripts/verify.sh --fast`.
2. **Client.** A key mapping `key.villageheart.open_heart`, default J, sends the payload when no other screen is open.
   - Client test: the player stands 200 blocks from the Heart, presses J, and the Overview shows. Screenshot stem `heart_opened_from_afar`, run alone with `-Dvillageheart.l4.only=heart_remote`.

## Risks

- No save change.
- Remote actions go through the same server checks as now (rank, epoch, rate limit), so no new way to act without permission.
- The payload must be registered on both sides like the existing Heart payloads in `heart/net/HeartNetwork.java`.
