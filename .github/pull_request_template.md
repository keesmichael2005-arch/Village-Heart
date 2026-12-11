Fixes #

## What and why

<!-- One or two sentences: the bug or change, and how it shows in game. -->

## How it was tested

- [ ] A test that failed before this change (layer: L1 unit / L2 GameTest / L4 client):
- [ ] Mutation check: undoing the fix turns that test red
- [ ] `scripts/verify.sh --fast` exit 0 locally; `verify` green on this PR
- [ ] Visual change: screenshot shown to Kees (name it), or no visual change

## Checklist

- [ ] Branch from `origin/main`, PR into `main`
- [ ] `CHANGELOG.md` has a line under `## Unreleased` (player-visible changes only)
- [ ] `docs/DESIGN.md` / `docs/PLAYER_GUIDE.md` updated if behaviour or a number the player sees changed
- [ ] No test weakened, skipped or deleted
- [ ] Old saves still load (new save keys in RAW_B, optional; enums append-only)
- [ ] Merge: auto (bug / flaky-test / tech-debt with a failing-first test) or Kees (feature, balance, design rule)
