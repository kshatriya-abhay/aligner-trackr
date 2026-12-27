#!/usr/bin/env bash
# Publishes the phone app and the Wear OS app, dist/aligner-trackr-<version>.apk and
# dist/aligner-trackr-wear-<version>.apk, as GitHub release v<version> (`mise run publish`). Only you run this: it needs a terminal and asks you to type the version.
# It refuses when the tag exists, the tree has changes, the commit isn't pushed, either APK is missing,
# wasn't built from this commit (release.sh's .commit) or isn't signed with the key in release-cert.sha256,
# CHANGELOG.md has no section for the version (its notes: release/changelog-section.sh), or the APKs have
# no passing release-candidate record (release/rc-verify.sh, written by mise run rc:check).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
fail() { echo "$*" >&2; exit 1; }
[ -t 0 ] && [ -t 1 ] || fail "Run this yourself, in a terminal."

VERSION=$(sed -n 's/^app\.versionName=//p' gradle.properties)
TAG=v$VERSION
APK=dist/aligner-trackr-$VERSION.apk
WEAR_APK=dist/aligner-trackr-wear-$VERSION.apk
CERT_FILE=${RELEASE_CERT_FILE:-$ROOT/release-cert.sha256}
[ -s "$CERT_FILE" ] || fail "No $CERT_FILE"
[ -z "$(git status --porcelain)" ] || fail "Commit or stash your changes first"
HEAD=$(git rev-parse HEAD)
for F in "$APK" "$WEAR_APK"; do
  [ -f "$F" ] || fail "No $F: mise run release first"
  (cd dist && sha256sum -c --quiet "$(basename "$F").sha256") || fail "$F doesn't match its .sha256"
  [ "$(release/cert.sh "$F")" = "$(tr -d '[:space:]' < "$CERT_FILE")" ] || fail "$F isn't signed with the key in $CERT_FILE"
  BUILT=$(cat "${F%.apk}.commit" 2>/dev/null || true)
  [ "$BUILT" = "$HEAD" ] ||
    fail "$F was built from ${BUILT:-an unknown commit}, not HEAD $HEAD: check out that commit, or run mise run release again"
done
git fetch -q origin
git merge-base --is-ancestor HEAD origin/main || fail "Push $(git rev-parse --short HEAD) to origin/main first"
! gh release view "$TAG" >/dev/null 2>&1 || fail "Release $TAG exists"
# Only APKs that passed their release-candidate checks (the emulators' and the phone's).
release/rc-verify.sh "dist/aligner-trackr-$VERSION.rc" "$APK" "$VERSION" "$WEAR_APK" || fail "Not published."
# The release notes are CHANGELOG.md's section for this version, with the signing line after it.
NOTES=$(release/changelog-section.sh "$VERSION") || fail "Write the \"## $VERSION\" section in CHANGELOG.md first"

echo "Publishing $APK and $WEAR_APK as $TAG at $(git rev-parse --short HEAD) on $(gh repo view --json url -q .url)."
read -rp "Type $VERSION to publish: " ANSWER
[ "$ANSWER" = "$VERSION" ] || fail "Not published."
# The tag goes on the commit the APKs were built from (checked above).
gh release create "$TAG" "$APK" "$APK.sha256" "$WEAR_APK" "$WEAR_APK.sha256" --target "$HEAD" --title "Aligner Trackr $VERSION" --notes "$NOTES

---

**$(basename "$APK")** is the phone app, for Android 12 or later. **$(basename "$WEAR_APK")** is the optional watch app, for Wear OS 3 or later: it goes on the watch, and needs the phone app. Later releases are signed with the same key, so they install over this one and keep your data. Signing certificate SHA-256: $(cat "$CERT_FILE").

SHA-256:
- phone: $(cut -d' ' -f1 "$APK.sha256")
- watch: $(cut -d' ' -f1 "$WEAR_APK.sha256")"
