# Workflow: issues, fixes, features and releases

This is the overview for Kees. The step-by-step versions agents follow are the skills in `.claude/skills/`, and the agent rules are in `CLAUDE.md`.

## The short version

1. **Play** the newest playtest build from [Releases](https://github.com/keesmichael2005-arch/Village-Heart/releases).
2. **File** anything odd as an issue: the GitHub app (New issue → Bug, Idea or Balance), or tell an agent "file a bug: …" (`/bug`).
3. **Spend spare usage** with `/work`. The agent triages new issues (and tries to reproduce each bug with a failing test), then fixes the `ready` ones in priority order, one PR each. Bug fixes merge themselves when CI is green, and every merge publishes a new playtest build.
4. **Ideas** wait for you (`needs-kees`). `/feature #<n>` starts the interview.
5. **Release** when a playtest build feels good: `/release`.

## Issues

| Label | Meaning |
|---|---|
| `bug` `balance` `idea` `flaky-test` `tech-debt` | What kind of thing it is |
| `needs-triage` | New. No agent has looked yet |
| `ready` | Triaged, clear, ideally reproduced by a failing test. `/work` takes these |
| `needs-info` | The agent couldn't reproduce it. Its comment asks you something |
| `needs-kees` | Your decision: an idea, a balance number, or a change to a designed rule |
| `in-progress` | An agent is on it (see the linked PR) |
| `p1` `p2` `p3` | Breaks a village, a save or the build / noticeable in play / minor |
| `area:*` | Which part of the mod (`docs/CODEMAP.md`) |
| `main-red` | `main` failed its check after a merge. CI opens this by itself, and it goes first |

## Branches

There is one branch, `main`. It is always green.

- Each fix or feature is a short branch (`fix/<issue>-<slug>`, `feat/<issue>-<slug>`) and a PR into `main`, squash-merged once the `verify` check is green.
- **Agents merge every PR** once `verify` is green: fixes, features and balance changes (2026-12-18). You decide what gets built (plans, designed rules, numbers) before the work starts.
- **You merge** release PRs (stable versions).
- Merged branches are deleted automatically.

## Builds and releases

Version numbers are worked out by CI (`scripts/ci-version.sh`). Nobody edits them for a playtest.

| Build | When | Name | Where |
|---|---|---|---|
| **Playtest** | Every merge to `main`, after the full check passes | `1.0.14-dev.5` (next version, then the merge count since the last release) | Releases, marked pre-release. The newest 10 are kept |
| **PR jar** | Add the `playtest` label to a PR. It rebuilds on every push, with **no tests** | `1.0.14-pr.18.3` | Release `pr-18`, linked in a PR comment. Deleted when the PR closes |
| **Stable** | A release PR (`/release`) is merged | `1.1.0` | Release `v1.1.0`, notes from `CHANGELOG.md` |

- **Jar first, tests after:** an agent pushes the branch once it compiles, opens a draft PR with `playtest`, and keeps testing while you play.
- **Stable versions:** fixes only bump the last number (1.1.1), new features bump the middle one (1.2.0), and a save that cannot go back bumps the first (2.0.0). The release PR sets `version=` in `gradle.properties` and renames `## Unreleased` in `CHANGELOG.md` to `## 1.1.0 (date)`. When it merges, CI tags `v1.1.0` and attaches the jar.
- Install: put the jar in `.minecraft/mods` with Fabric API, on the client and the server. Back up your world first.
- Optional later: upload stable versions to Modrinth or CurseForge (Minecraft 1.21.11, Fabric, Fabric API as a dependency).

## The check (`verify`)

`.github/workflows/build.yml` runs `scripts/verify.sh` on every PR and every push to `main`.

| Layer | What | Where | Speed |
|---|---|---|---|
| L1 | Pure rules in `core/` (JUnit) | `src/test/java/dev/villageheart/core/...` | milliseconds |
| L2 | In-world GameTests on a headless server | `src/gametest/java/dev/villageheart/gametest/*GameTests.java` | ~10–15 min for all |
| L3 | Multi-day village simulations (balance work, not part of verify) | `sim/scenarios/*.json`, `scripts/simulate.sh <name>` | 10–60 min each |
| L4 | The real client, with screenshots | `*ClientTests.java`, screenshots in the `verify-reports` artifact | part of verify (CI only) |

- Use the lowest layer that proves the change.
- A visual change needs an L4 screenshot, shown to Kees in chat.
- `docs/TESTING.md` has the details and the flake rules. A test that fails at random gets a `flaky-test` issue. Never loosen it.

## Rules that do not change

- **Never weaken, skip or delete a test to make it pass.** If a test is wrong, fix it and say why.
- **Saves must keep loading.** `VillageState` saves through `Codec.mapPair(RAW_A, RAW_B)`. New keys go in RAW_B, flat and optional.
- **Ordinal-coded enums are append-only** (`ActivityKind`, `WorkerStatus`, `AlertCode` and the others).
- **`core/` has no Minecraft imports.**
- **No hacks that move or kill mobs** to make a test pass. The only allowed removal is the stuck-raider "flee" rule.
- **Owner decisions in `docs/DESIGN.md` are binding.** The build-phase decisions log is `docs/archive/build-phase/LOOP_STATE.md` (`decisions_by_human`).

## History

- The milestone plans and reviews stay in `docs/plans/` and `docs/reviews/`, because code comments link to them.
- The build-phase orchestration docs, and the old markdown backlog (now GitHub issues), are in `docs/archive/`.
- Until 2026-12-11 there was a `dev` branch, and playtest jars were cut by hand from feature branches (1.0.4–1.0.13). `v1.0.13` is the baseline the automatic builds count from.
