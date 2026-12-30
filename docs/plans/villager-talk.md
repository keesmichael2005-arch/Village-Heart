# Villagers talk (#162)

Approved by Kees in chat, 2026-12-30.

## Goal

Villagers speak out loud: to you as you walk past, about what is happening to them, and to each other. Their mouths, brows, heads and arms move to the loudness of the voice. No speech bubbles (Kees, 2026-12-30).

## Decisions

- **One pool of lines.** Any villager says a random line that fits the moment, whichever character it was recorded as. No per-villager personality. The only split is by voice: each villager is male or female for life, from its id (nothing saved), and says only lines of that voice.
- **85 recorded lines**, made with Qwen3-TTS (Apache 2.0), kept as they are in `assets/villageheart/voice_lines.json` (id, gender, situation, chat, part, text, seconds, `loud`: one digit 0-9 per game tick) and `assets/villageheart/sounds/voice/<id>.ogg` (mono). The clips are recorded outside the build and committed; the implementer does not record or change them.
- **Situations**, highest first: `raid` (a raid or siege begins or is on), `won` (the celebration after it), `shoved` (a player walks into the villager), `problem` (its status is a missing tool or full storage), `hungry`, `rain`, `night` (walking home or in the evening), `pass` (none of the others).
- **To the player**: an awake adult villager of the village, hired or not, within `TALK_RANGE` (5) blocks with a clear line of sight, turns its head to the player and speaks. It never stops work or a walk to do so. Babies, sleepers and villagers in a trade window stay quiet.
- **How often**: per player, about one line a minute (`TALK_PLAYER_GAP` 1200 ticks, plus or minus a quarter); in a raid, and while a won one is celebrated, `TALK_RAID_GAP` 200. `shoved` skips the gap but has its own of 100 ticks. Per villager at most one a `TALK_VILLAGER_GAP` 2400 (not for `raid` and `shoved`). A line is not repeated to a player until at least half of its pool (that situation and voice) has been used. Never two lines at once within 16 blocks of a player.
- **To each other**: when two hired villagers stop to greet (`WalkTo`) or chat at the bell (`MingleAtBell`) and a player is within `TALK_HEAR_RANGE` (24), the pair may play one of the 8 conversations that fits their voices, the parts one after the other, 8 ticks apart. The stop lasts until the last part ends (at most 260 ticks) and, like today's greeting, does not count for the stall, hop or jam clocks. At most one a `TALK_CHAT_GAP` 2400 per player. No conversation for the pair, or no player near: today's greeting unchanged.
- **Setting**, per player, kept on the client (`config/villageheart-client.json`) and told to the server on join and on change: Villagers talk Off / Quiet (gap x3) / Normal / Lots (gap / 3). Opened with a "Villager voices" button on the Heart book's Village page. Volume is Minecraft's own Voice/Speech slider.
- **The server decides** who says what (rules in `core/talk`, no Minecraft imports) and sends one small payload (villager entity id, line id) to the players in hearing range whose setting is not Off. The client plays the sound from the villager and moves it. The words show only as Minecraft's own subtitles, for a player who has those on. The vanilla "hrmm" is not played while a villager talks.
- **Animation**: Entity Model Features (EMF) and Entity Texture Features (ETF), both LGPL-3.0, are nested in our jar with Loom `include`, licence and source link in the README. An `EMFAnimationHook.onAnimationEnd` adds the talking on top of the resource pack's pose: mouth opens, brow up, head nods and sways, nose wobbles, arms lift. The probe `TalkProbe.java` on branch `probe/162-video` does exactly this and is the reference for the amounts (Kees liked that film). When a villager's model has no EMF animation (no pack), a small mixin on `VillagerModel.setupAnim` nods the head and lifts the arms instead. Never both.
- **Fresh Animations is never in this repo or our jar.** Its terms forbid redistribution. On the first client start the mod downloads the official file from Modrinth (pinned URL and SHA-512 below) into the player's `resourcepacks` folder in the background, checks the hash, switches it on and says so once with the pack's name, its creator FreshLX and its link. If a pack named like FreshAnimations is already there, that one is switched on instead. It switches on only once: a player who turns it off keeps it off. A failed download logs one line, leaves nothing behind and tries again at the next start. `"freshAnimations": false` in the client config turns it off. Never in tests: off whenever the gametest property is set, unless `-Dvillageheart.freshAnimations=true`.
  - https://cdn.modrinth.com/data/50dA9Sha/versions/Mhvuk1Hn/FreshAnimations_v1.11.3_1.20%2B.zip
  - sha512: `caf0f158dca509c5182156e2dfa8e959e302548062942982e1a4ba8b0f4813c3553c91ffcc8eda4dd2169db67ddc053a04237aeb1c4265de3fe0a3ca0d5fa23a`

## Out of scope

Speech bubbles or any other text over a villager; answering what the player types; lines with names or numbers; other languages; new balance; anything a village does differently when talking is Off.

## Steps

1. **Rules.** `core/talk`: the line table, voice by id, situation priority, the pick without repeats, gaps and settings, the conversation choice and its timing. Numbers in `Balance`. L1 `TalkRulesTest`, `VoiceLinesTest` (every line in the json has its ogg and a `loud` as long as its seconds; every situation has both voices). `./gradlew --no-daemon test --tests '*Talk*' --tests '*VoiceLines*'`
2. **Talking to the player.** Server glue, payload, setting payload. L2 `TalkGameTests`: `villagerSpeaksToAPassingPlayer`, `aRaidLineBeatsAPassingLine`, `babiesAndSleepersStayQuiet`, `offMeansNoLines`, `talkingNeverStopsAWalk`. `./gradlew --no-daemon runGameTest`
3. **Talking to each other.** L2 `TalkGameTests.aGreetingPairHasAConversationAndWalksOn`, `noPlayerNearNoConversation`; the existing greeting and bell tests stay green unchanged.
4. **Client: sound, fallback animation.** `sounds.json` (stream false, subtitle is the line). L4 `TalkClientTests.talking`, shots `villager_talk` (head and arms moved against a silent villager beside it), `-Dvillageheart.l4.only=talk`.
5. **Client: EMF hook and the pack.** L1 `PackFetchTest` against a local file URL (good hash, bad hash, failed download, already there, turned off by the player). The hook is proven by the parent's film.
6. **Setting.** L1 for the config (missing, broken and old files load as defaults), L4 shot `voices_settings` in the same `l4.only=talk`.

Docs: `CHANGELOG.md`, `docs/DESIGN.md`, `docs/PLAYER_GUIDE.md`, `docs/CODEMAP.md`, README credits.

## Risks

- Old saves: nothing is saved in the world.
- Dedicated servers: EMF and ETF are client mods; the server must start without them.
- The conversation stop touches `WalkTo`, which every worker uses: only for a pair already stopping to greet.
- Tests must never use the network.
