#!/usr/bin/env bash
# Refuses a signed build whose version is mistyped, isn't the one in app/build.gradle.kts, or isn't above the latest release.
#   VN=14.8 VC=25 PUBLISH=true NOTES="..." GITHUB_REPOSITORY=PeytonRingling/tap-zoo tools/check-version.sh
# Writes apk=<asset name> to $GITHUB_OUTPUT when that is set. Values come in through the environment, never pasted into a script.
set -euo pipefail
cd "$(dirname "$0")/.."
fail() { echo "FAIL: $1" >&2; exit 1; }
VN="${VN:-}"; VC="${VC:-}"
[[ "$VN" =~ ^[0-9]+(\.[0-9]+){0,2}$ ]] || fail "version name must look like 14.8"
[[ "$VC" =~ ^[1-9][0-9]{0,5}$ ]] || fail "version code must be a whole number"
grep -Fq "?.toInt() ?: $VC; versionName = (findProperty(\"vn\") as String?) ?: \"$VN\" }" app/build.gradle.kts ||
  fail "app/build.gradle.kts doesn't say version $VN ($VC): bump it there first, or fix the input"
if [[ "${PUBLISH:-false}" == true && -z "${NOTES//[[:space:]]/}" ]]; then fail "write what's new before publishing"; fi
latest=$(gh api "repos/$GITHUB_REPOSITORY/releases/latest" --jq '.assets[].name' | sed -n 's/^tap-zoo-v.*-vc\([0-9]*\)\.apk$/\1/p' | sort -n | tail -1)
[[ -n "$latest" ]] || fail "couldn't read the latest release"
[[ "$VC" -gt "$latest" ]] || fail "version code $VC is not above the latest release ($latest)"
echo "version $VN ($VC), latest release has code $latest"
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then echo "apk=tap-zoo-v$VN-vc$VC.apk" >> "$GITHUB_OUTPUT"; fi
