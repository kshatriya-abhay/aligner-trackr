#!/usr/bin/env bash
# Builds Aligner Trackr's release APK and signs it with the release key, on this computer
# (`mise run release`). Gradle never sees the key: it builds an unsigned APK, and apksigner signs it.
#
# The key and its passwords come from the environment; the alias and store password are asked for if
# unset. They reach apksigner through the environment only, never a command line, a Gradle property
# or a file:
#   RELEASE_KEYSTORE        default ~/.android/keystores/release-key-abhay.jks
#   RELEASE_KEY_ALIAS
#   RELEASE_STORE_PASSWORD
#   RELEASE_KEY_PASSWORD    only if it differs from the store password (never asked for)
#   RELEASE_CERT_FILE       default release-cert.sha256 (tests point it elsewhere)
#
# The signed APK's certificate must match release-cert.sha256 (its SHA-256, public). Without that
# file, the first run writes it and stops, to be compared and committed.
# Out: dist/aligner-trackr-<versionName>.apk, its .sha256, and its .commit (the commit it was built
# from, which publish.sh tags). Checking it is rc-check.sh; publishing is publish.sh.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
fail() { echo "$*" >&2; exit 1; }

export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}; ANDROID_HOME=${ANDROID_HOME/#\~/$HOME}
BUILD_TOOLS=$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1 || true)
[ -n "$BUILD_TOOLS" ] || fail "No Android build-tools in $ANDROID_HOME"
export RELEASE_KEYSTORE=${RELEASE_KEYSTORE:-$HOME/.android/keystores/release-key-abhay.jks}
CERT_FILE=${RELEASE_CERT_FILE:-$ROOT/release-cert.sha256}
[ -f "$RELEASE_KEYSTORE" ] || fail "No keystore at $RELEASE_KEYSTORE (set RELEASE_KEYSTORE)"
# Built from a commit, so the release's source is exactly what the APK holds.
[ -z "$(git status --porcelain)" ] || fail "Commit or stash your changes first: a release is built from a commit"
COMMIT=$(git rev-parse HEAD)

# ask VAR prompt [secret]: VAR from the environment, or typed in.
ask() {
  [ -n "${!1:-}" ] && return
  [ -t 0 ] || fail "Set $1, or run this in a terminal"
  if [ "${3:-}" = secret ]; then read -rsp "$2" "$1"; echo; else read -rp "$2" "$1"; fi
  export "${1?}"
}
ask RELEASE_KEY_ALIAS "Key alias: "
ask RELEASE_STORE_PASSWORD "Keystore password: " secret
# Not asked for: in a PKCS12 keystore the key's password is the store's. Set it only when different.
export RELEASE_KEY_PASSWORD=${RELEASE_KEY_PASSWORD:-$RELEASE_STORE_PASSWORD}

VERSION=$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
[ -n "$VERSION" ] || fail "No versionName in app/build.gradle.kts"

# Unsigned: the release build type has no signingConfig, so Gradle never sees the key.
./gradlew -q --no-daemon :app:assembleRelease
UNSIGNED=app/build/outputs/apk/release/app-release-unsigned.apk
[ -f "$UNSIGNED" ] || fail "No $UNSIGNED"
# Classes Android creates by name (manifest, androidx.startup, ServiceLoader) must survive R8.
release/check-reflection.sh "$UNSIGNED" || fail "R8 removed something a class created by name needs (above)"

TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
"$BUILD_TOOLS/zipalign" -P 16 -f 4 "$UNSIGNED" "$TMP/aligned.apk"
"$BUILD_TOOLS/apksigner" sign --ks "$RELEASE_KEYSTORE" --ks-key-alias "$RELEASE_KEY_ALIAS" \
  --ks-pass env:RELEASE_STORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD \
  --out "$TMP/signed.apk" "$TMP/aligned.apk"

DIGEST=$(release/cert.sh "$TMP/signed.apk")
if [ ! -s "$CERT_FILE" ]; then
  echo "$DIGEST" > "$CERT_FILE"
  fail "First release: wrote the key's certificate SHA-256 to $CERT_FILE:
  $DIGEST
Check it's your release key's, commit the file, and run this again."
fi
[ "$DIGEST" = "$(tr -d '[:space:]' < "$CERT_FILE")" ] ||
  fail "Signed with a different key: $DIGEST, but $CERT_FILE says $(cat "$CERT_FILE")"

# A release must not be debuggable (debug builds also answer adb shell run-as).
if "$BUILD_TOOLS/aapt2" dump badging "$TMP/signed.apk" | grep -q application-debuggable; then fail "The APK is debuggable"; fi

mkdir -p dist
APK=aligner-trackr-$VERSION.apk
cp "$TMP/signed.apk" "dist/$APK"
(cd dist && sha256sum "$APK" > "$APK.sha256")
echo "$COMMIT" > "dist/aligner-trackr-$VERSION.commit"
echo "dist/$APK, built from $COMMIT, signed by $DIGEST"
cat "dist/$APK.sha256"
echo "Next: mise run rc:check (the emulator), the phone checklist (docs/development.md), then mise run publish."
