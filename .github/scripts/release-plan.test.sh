#!/usr/bin/env bash
# Tests for release-plan.sh, run against throwaway git repositories.
# Run: .github/scripts/release-plan.test.sh
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/release-plan.sh"
failures=0

# A repository with gradle.properties on main, one commit per call to `commit`.
new_repo() {
  repo="$(mktemp -d)"
  git -C "$repo" init -q -b main
  git -C "$repo" config user.email test@example.com
  git -C "$repo" config user.name test
  git -C "$repo" config commit.gpgsign false
  git -C "$repo" config tag.gpgsign false
  printf 'org.gradle.jvmargs=-Xmx1G\nminecraft_version=26.4\nloader_version=0.20.1\n' > "$repo/gradle.properties"
  git -C "$repo" add gradle.properties
  git -C "$repo" commit -q -m initial
  # The workflow checks out with full history, which gives it origin/main.
  git -C "$repo" update-ref refs/remotes/origin/main HEAD
}

commit() {
  git -C "$repo" commit -q --allow-empty -m "$1"
  git -C "$repo" rev-parse HEAD
}

# Runs the script in the repository; sets `out` and `status`.
plan() {
  status=0
  out="$(cd "$repo" && "$script" "$@" 2>&1)" || status=$?
}

fail() {
  echo "FAIL: $current: $*"
  echo "  output: ${out//$'\n'/$'\n'  }"
  failures=$((failures + 1))
}

expect_ok() {
  [ "$status" -eq 0 ] || fail "exited $status"
}

expect_refused() {
  [ "$status" -ne 0 ] || fail "should have been refused"
  [[ "$out" == *"$1"* ]] || fail "message should contain '$1'"
}

expect_line() {
  grep -qxF -- "$1" <<< "$out" || fail "missing line '$1'"
}

test_release_tag_on_main() {
  new_repo
  head="$(git -C "$repo" rev-parse HEAD)"
  plan v1.2.3 "$head"
  expect_ok
  expect_line "version=1.2.3"
  expect_line "mod_version=1.2.3+26.4"
  expect_line "jar=bikemod-1.2.3+26.4.jar"
  expect_line "sources_jar=bikemod-1.2.3+26.4-sources.jar"
  expect_line "title=Bikemod 1.2.3+26.4"
  expect_line "prerelease=false"
}

test_zero_major_is_beta_in_title_only() {
  new_repo
  plan v0.1.0 "$(git -C "$repo" rev-parse HEAD)"
  expect_ok
  expect_line "title=Bikemod 0.1.0+26.4 (beta)"
  expect_line "prerelease=false"
}

test_suffix_is_a_prerelease() {
  new_repo
  plan v1.0.0-rc.1 "$(git -C "$repo" rev-parse HEAD)"
  expect_ok
  expect_line "version=1.0.0-rc.1"
  expect_line "jar=bikemod-1.0.0-rc.1+26.4.jar"
  expect_line "title=Bikemod 1.0.0-rc.1+26.4"
  expect_line "prerelease=true"
}

test_zero_major_with_suffix_is_beta_and_prerelease() {
  new_repo
  plan v0.2.0-alpha "$(git -C "$repo" rev-parse HEAD)"
  expect_ok
  expect_line "title=Bikemod 0.2.0-alpha+26.4 (beta)"
  expect_line "prerelease=true"
}

test_tags_that_are_not_semver_are_refused() {
  new_repo
  head="$(git -C "$repo" rev-parse HEAD)"
  local bad
  # From semver.org's list of invalid versions, plus tags a person might push by mistake.
  for bad in v1 v1.2 v1.2.3.4 v01.2.3 v1.02.3 v1.2.03 1.2.3 V1.2.3 v1.2.3- v1.2.3-01 \
    v1.2.3-rc..1 v1.2.3-rc_1 "v1.2.3 " vlatest v1.2.3-rc.1+build; do
    plan "$bad" "$head"
    expect_refused "not a release tag"
  done
}

test_semver_prerelease_forms_are_accepted() {
  new_repo
  head="$(git -C "$repo" rev-parse HEAD)"
  local good
  # Valid versions from semver.org.
  for good in v0.0.4 v10.20.30 v1.0.0-0.3.7 v1.0.0-x.7.z.92 v1.0.0-alpha-a.b-c v1.0.0-0A.is.legal; do
    plan "$good" "$head"
    expect_ok
    expect_line "version=${good#v}"
  done
}

test_commit_not_on_main_is_refused() {
  new_repo
  git -C "$repo" switch -q -c topic
  topic="$(commit "work on a branch")"
  plan v1.0.0 "$topic"
  expect_refused "not on main"
}

test_older_commit_on_main_is_accepted() {
  new_repo
  old="$(git -C "$repo" rev-parse HEAD)"
  commit "later" > /dev/null
  git -C "$repo" update-ref refs/remotes/origin/main HEAD
  plan v1.0.0 "$old"
  expect_ok
}

test_first_release_has_no_previous_tag() {
  new_repo
  head="$(commit "second")"
  git -C "$repo" update-ref refs/remotes/origin/main HEAD
  git -C "$repo" tag v0.1.0 "$head"
  plan v0.1.0 "$head"
  expect_ok
  expect_line "previous_tag="
}

test_previous_tag_is_the_last_release_tag_before_this_commit() {
  new_repo
  git -C "$repo" tag v0.1.0
  commit "fix" > /dev/null
  git -C "$repo" tag not-a-release
  head="$(commit "feature")"
  git -C "$repo" update-ref refs/remotes/origin/main HEAD
  git -C "$repo" tag v0.2.0 "$head"
  plan v0.2.0 "$head"
  expect_ok
  expect_line "previous_tag=v0.1.0"
}

for current in $(declare -F | awk '$3 ~ /^test_/ { print $3 }'); do
  "$current"
done

if [ "$failures" -gt 0 ]; then
  echo "$failures failure(s)"
  exit 1
fi
echo "all release-plan tests passed"
