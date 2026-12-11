#!/usr/bin/env bash
# Usage: release-plan.sh <tag> <commit>
# Run from the repository root, with full history (origin/main and the tags).
# Prints key=value lines for $GITHUB_OUTPUT, or refuses the tag and exits 1.
# Tested by release-plan.test.sh.
set -euo pipefail

tag="${1:?usage: release-plan.sh <tag> <commit>}"
commit="${2:?usage: release-plan.sh <tag> <commit>}"

refuse() {
  echo "::error::${1}" >&2
  exit 1
}

# SemVer 2.0.0 (semver.org) behind a `v`, without build metadata: the build appends
# `+<game version>` itself, and a version has only one `+`.
num='(0|[1-9][0-9]*)'
ident="(${num}|[0-9]*[A-Za-z-][0-9A-Za-z-]*)"
semver="^v${num}\\.${num}\\.${num}(-${ident}(\\.${ident})*)?\$"
[[ "${tag}" =~ ${semver} ]] ||
  refuse "${tag} is not a release tag: expected v<major>.<minor>.<patch>[-<prerelease>], SemVer without build metadata"

# A tag can be pushed on any commit; only one that main contains is released.
git merge-base --is-ancestor "${commit}" refs/remotes/origin/main ||
  refuse "${tag} points at ${commit}, which is not on main"

version="${tag#v}"
game="$(sed -n 's/^minecraft_version=//p' gradle.properties)"
mod_version="${version}+${game}"

echo "version=${version}"
echo "mod_version=${mod_version}"
echo "jar=bikemod-${mod_version}.jar"
echo "sources_jar=bikemod-${mod_version}-sources.jar"
# The title is the tag's version; the asset names carry the game version.
title="Bikemod ${version}"
case "${version}" in 0.*) title="${title} (beta)" ;; esac

echo "title=${title}"
prerelease=false
case "${version}" in *-*) prerelease=true ;; esac

echo "prerelease=${prerelease}"

# Where the generated notes start: the nearest release tag before this commit, so the
# range does not rest on GitHub's guess. Empty for the first release.
previous_tag="$(git describe --tags --abbrev=0 --match 'v[0-9]*' "${commit}^" 2> /dev/null || true)"
echo "previous_tag=${previous_tag}"
