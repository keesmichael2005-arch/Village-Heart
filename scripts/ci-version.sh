#!/usr/bin/env bash
# Works out the version CI stamps on a jar. Nobody edits a version number by hand for a playtest (docs/WORKFLOW.md, Releases).
# Prints two lines for $GITHUB_OUTPUT: kind=<stable|playtest|pr> and version=<x>.
#
#   scripts/ci-version.sh main               # a push to main
#   scripts/ci-version.sh pr <number> <run>  # a playtest jar for an open pull request
#
# - The newest stable tag vX.Y.Z is the baseline. Playtest builds are the next patch, then -dev.<commits on main since that tag>:
#   v1.0.13 plus 4 merges gives 1.0.14-dev.4. PR jars are <next patch>-pr.<number>.<run>.
# - A stable release happens on main when gradle.properties says version=X.Y.Z, CHANGELOG.md has a "## X.Y.Z" heading,
#   and the tag vX.Y.Z does not exist yet. The release PR made by the release skill sets both.
# Needs the full history and the tags (actions/checkout with fetch-depth: 0).
set -euo pipefail
mode=${1:?usage: ci-version.sh main | pr <number> <run>}

prop=$(sed -n 's/^version=//p' gradle.properties | tr -d '[:space:]')
last=$(git tag -l 'v*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -n1 || true)
if [ -z "$last" ]; then echo "ci-version: no stable tag vX.Y.Z in this checkout (fetch-depth: 0 and tags needed)" >&2; exit 2; fi
IFS=. read -r major minor patch <<< "${last#v}"
next="$major.$minor.$((patch + 1))"
since=$(git rev-list --count --first-parent "$last"..HEAD)

case $mode in
  main)
    heading="^## ${prop//./\\.}( |\$)"
    if ! git rev-parse -q --verify "refs/tags/v$prop" > /dev/null && grep -qE "$heading" CHANGELOG.md; then
      if [ "$(printf '%s\n%s\n' "${last#v}" "$prop" | sort -V | tail -n1)" != "$prop" ]; then
        echo "ci-version: release $prop is not newer than $last" >&2; exit 2
      fi
      echo kind=stable
      echo "version=$prop"
    else
      echo kind=playtest
      echo "version=$next-dev.$since"
    fi
    ;;
  pr)
    echo kind=pr
    echo "version=$next-pr.${2:?pr number}.${3:?run number}"
    ;;
  *) echo "ci-version: unknown mode $mode" >&2; exit 2 ;;
esac
