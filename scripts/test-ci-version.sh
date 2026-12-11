#!/usr/bin/env bash
# Self-test of scripts/ci-version.sh in a throwaway git repo.
set -uo pipefail
script="$(cd "$(dirname "$0")" && pwd)/ci-version.sh"
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
cd "$dir"
git init -q -b main . && git config user.email t@t && git config user.name t
FAILED=0
commit() { echo "$1" >> log.txt; git add -A && git commit -q -m "$1"; }
expect() { # name, want (two lines joined by a space), args...
  local name=$1 want=$2; shift 2
  local got; got=$("$script" "$@" 2>/dev/null | tr '\n' ' ' | sed 's/ $//')
  if [ "$got" = "$want" ]; then echo "ok   $name ($got)"; else echo "FAIL $name: expected '$want', got '$got'"; FAILED=1; fi
}
expect_exit() { # name, want exit, args...
  local name=$1 want=$2; shift 2
  "$script" "$@" > /dev/null 2>&1; local got=$?
  if [ "$got" -eq "$want" ]; then echo "ok   $name (exit $got)"; else echo "FAIL $name: expected exit $want, got $got"; FAILED=1; fi
}

printf 'version=1.0.13\n' > gradle.properties
printf '# Changelog\n\n## Unreleased\n\n- a thing\n' > CHANGELOG.md
commit base
expect_exit no_stable_tag 2 main

git tag v1.0.13
git tag v1.0.14-dev.9   # a playtest tag is never the baseline
expect on_the_tag "kind=playtest version=1.0.14-dev.0" main
commit fix-one; commit fix-two
expect two_merges "kind=playtest version=1.0.14-dev.2" main
expect pr_jar "kind=pr version=1.0.14-pr.17.5" pr 17 5

# A release PR: version 1.1.0 and a "## 1.1.0" heading, with no v1.1.0 tag yet.
printf 'version=1.1.0\n' > gradle.properties
printf '# Changelog\n\n## Unreleased\n\n## 1.1.0 (2026-12-11)\n\n- a thing\n' > CHANGELOG.md
commit release
expect release_ready "kind=stable version=1.1.0" main
git tag v1.1.0
expect released_already "kind=playtest version=1.1.1-dev.0" main
commit after; expect after_release "kind=playtest version=1.1.1-dev.1" main

# A heading only partly matching (1.1.00, 1.1.0-rc) is not a release.
printf 'version=1.2.0\n' > gradle.properties
printf '# Changelog\n\n## 1.2.0-rc\n\n## 1.1.0\n' > CHANGELOG.md
commit no-heading
expect heading_must_match "kind=playtest version=1.1.1-dev.2" main

# A release older than the newest tag is refused.
printf 'version=1.0.20\n' > gradle.properties
printf '# Changelog\n\n## 1.0.20\n' > CHANGELOG.md
commit backwards
expect_exit older_release 2 main
exit $FAILED
