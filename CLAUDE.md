# Village Heart: agent guide

A Fabric mod for **Minecraft 1.21.11** (Mojang mappings, Java 21 target). The player crafts a Village Heart and places it near a village bell. That one village becomes theirs: they hire villagers into jobs, build workplaces, share resources, and help the village survive and grow.

**Status:** in playtest. Kees plays the automatic playtest builds and files issues. Agents triage and fix them. `AGENTS.md` points here. The human-readable overview is `docs/WORKFLOW.md`.

## How work flows

```
Kees files an issue ──> /triage ──> ready ──> /work ──> PR into main ──> verify green ──> merged ──> playtest jar
   (phone, or /bug)     reproduce             test first   ("Fixes #n")    (auto-merge)              v<next>-dev.<n>
idea ──> needs-kees ──> /feature (interview, plan, his yes, implementer, PR + jar + screenshots) ──> auto-merge on green
/release ──> release PR ──> merged ──> stable vX.Y.Z with the jar
```

The steps for each kind of work are skills in `.claude/skills/<name>/SKILL.md`. Load the matching one before you start. An agent without skill support reads that file.

| Kees says | Skill |
|---|---|
| "file this", "log a bug", `/bug` | `bug`: one issue per problem |
| "triage", `/triage` | `triage`: label every new issue and try to reproduce it with a failing test |
| "work through the issues", "fix #12", `/work` | `work`: test-first PRs for `ready` issues, in priority order |
| a new feature, a brain-dump, `/feature` | `feature`: interview, plan, his approval, one implementer, PR |
| "release", "ship 1.1.0", `/release` | `release`: the release PR. Its merge publishes the stable version |

A bug Kees reports straight in chat ("the farmer is stuck, fix it") is `bug`, then `work #<n>`: file it, then fix it.

## Branches and merging

- **`main` is the only long-lived branch.** It is always green. Every merge publishes a playtest build (`.github/workflows/build.yml`).
- Work happens on short branches: `fix/<issue>-<slug>`, `feat/<issue>-<slug>`, `release/<version>`. Each one lives in its own worktree off `origin/main` (`git worktree add ../vh-<n> -b fix/<n>-<slug> origin/main`). Never switch the branch of `/home/keesbryant/Village-Heart` itself.
- Every PR targets `main` and is squash-merged. A PR merges only with `verify` green. Nobody pushes to `main` directly.
- **Agents merge every PR once `verify` is green** (`gh pr merge --squash --auto`): fixes, features, balance changes and test changes alike (Kees, 2026-12-18: "not that deep, nothing is connected to main, just merge"). Kees still decides *what* gets built: designed rules, balance numbers and plans need his yes before the work starts, not at merge time.
- **Release PRs** (stable versions) still merge only when Kees says so.
- Label a feature or balance PR `playtest` so he gets a jar while CI runs.
- A PR labelled `playtest` gets a jar in about 3 minutes, without tests, as the pre-release `pr-<number>` (`.github/workflows/pr-jar.yml`). That is the "jar first, tests after" path.

## Role

The first line of your prompt decides this.

- **Implementer.** The prompt starts with `You are the implementer.` That prompt is your brief. Follow **Toolchain**, **Code layout**, **Definition of done** and **Do not break**. Don't load skills, open PRs, push, or start agents.
- **Anyone else** talks to Kees and follows the skill for the job.

## This machine (Debbie)

Java 25 is at `~/.jdk25`. `scripts/verify.sh` installs it when it is missing. `scripts/verify.sh --fast` is the local check. The Minecraft client that takes screenshots runs only on the GitHub `verify` workflow, which sets up its own virtual display. Leave Debbie's packages as they are.

Debbie is shared with every other project's agents (Kees, 2026-11-18). Builds and tests from all of them wait their turn in one queue, `debbie-run`, so the machine never overloads. Waiting is fine.

- Every `./gradlew` build joins the queue by itself. Other heavy commands go through `debbie-run <command>` (`--quick` for one test or a small script). `scripts/verify.sh --fast` runs as usual: each Gradle step waits for its turn, so a step can sit for a while. Give it a 2-hour tool timeout. `bash /Users/keesbryant/misure-agents/scripts/debbie.sh status` shows the queue.
- Lines starting `[debbie]` are the queue, in the console or in `reports/*.log`. "queued" and "waiting" are never failures.
- **A `[debbie] machine:` verdict is binding.** "PASSED on the quiet re-run", "inconclusive" or "may be the machine" mean Debbie failed, not the code. Never change code, tests, timeouts or retries because of it. Only "failed again on a quiet machine" or "Debbie was fine during this run" is a real failure.
- Run a simulation whole through the queue, so its timers start with its turn: `DEBBIE_JOB_MAX_MIN=0 ~/.local/bin/debbie-run scripts/simulate.sh <scenario> [days]`.

## Toolchain

- Gradle/Loom need **Java 25**: `export JAVA_HOME=~/.jdk25`. Always `./gradlew --no-daemon`.
- Never run two Gradle jobs at once in one worktree.
- Don't install `xvfb` or run the client locally. Client screenshots come from the `verify` workflow's `verify-reports` artifact.

## Code layout

- `src/main/java/dev/villageheart/core/` is **pure Java with no Minecraft imports.** All village rules live here and get JUnit tests in `src/test/`. Put logic here whenever you can: it tests in milliseconds.
- `core/Balance.java` holds every tunable number.
- Everything else under `src/main/java/dev/villageheart/` is thin Minecraft glue: blocks, entities, AI, saved data.
- `src/client/` is client-only code: screens, rendering.
- `src/gametest/` holds the in-world tests (`*GameTests`), client tests with screenshots (`*ClientTests`), and the simulation runner (`sim/`).
- `docs/CODEMAP.md` maps each feature to its rules, glue and tests. `docs/TESTING.md` has the test layers, helpers and flake rules.

## Definition of done

1. `verify` is green on the PR. CI runs the full `scripts/verify.sh` (layers 1, 2 and 4) on every PR and on every push to `main`.
2. New or fixed behaviour has a test at the lowest layer that can prove it: unit, then GameTest, then client. It failed before the change.
3. Any visual change has a client-test screenshot, and the png has been shown to Kees in chat.
4. Never weaken, skip or delete a test to make it pass. If a test is wrong, say why in the commit. Only Kees can quarantine a flaky test (`required = false`, listed in `docs/TESTING.md` with its issue).
5. A player-visible change has a line under `## Unreleased` in `CHANGELOG.md`. `docs/DESIGN.md` and `docs/PLAYER_GUIDE.md` match the behaviour.

## Do not break

- **Old saves must load.** `VillageState` uses `Codec.mapPair(RAW_A, RAW_B)`: add new keys to RAW_B, flat and optional.
- **Ordinal-coded enums are append-only.**
- **No moving or killing mobs to make a test pass.** The stuck-raider flee rule is the only allowed removal.
- **Owner decisions are binding:** they are in `docs/DESIGN.md` and in `docs/archive/build-phase/LOOP_STATE.md` (`decisions_by_human`). Examples: nobody attacks creepers; raids are balanced with the player defending; the merchant never strikes; builder pace is 3.5 s per block.
- **Never:** push to `main`, merge a red PR, install packages on Debbie, run heavy work around `debbie-run`, or add another copy of this guide.
