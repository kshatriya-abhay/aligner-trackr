#!/usr/bin/env bash
# Checks a release candidate, dist/aligner-trackr-<version>.apk and the watch app beside it,
# aligner-trackr-wear-<version>.apk (the signed APKs release.sh made), on emulators, never a phone, and writes its record dist/aligner-trackr-<version>.rc, which publish.sh
# requires (release/rc-verify.sh). `mise run rc:check`; then, after the checklist on the phone in
# docs/development.md, `mise run rc:check phone` records your answer.
#
# Two runs on the emulator, each ending with the app alive and no crash in the crash buffer:
#   upgrade: the last published release, with a removal logged through its own screen, then this APK
#            installed over it (install -r): past the welcome screen, which must offer to keep it,
#            the removal must still be there. Skipped (and recorded as such) while there's no
#            earlier release.
#   fresh:   this APK alone: cold start, begin the journey on the welcome screen (with three sets), visit the tabs, take aligners out and put them in (the timer and its
#            notification), share a report (the PDF and the share sheet), then cold-started again.
# Every launchable activity is started too. Then, on a Wear OS emulator:
#   wear:    the watch app alone: it opens and asks for the phone. The two together are in the phone's checklist.
#
# The emulators: ones already running, else the AVDs named by RC_AVD and RC_WEAR_AVD (or the first of
# each kind in `emulator -list-avds`), started headless, one at a time, and stopped afterwards.
# Overrides, for trying the script itself: RC_APK and RC_WEAR_APK (default dist/…), FROM_APK (default: downloaded from
# the last GitHub release), RC_OUT (default dist/…rc).
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
fail() { echo "rc:check: $*" >&2; exit 1; }

NAME=aligner-trackr
PKG=io.github.kshatriyaabhay.alignertrackr
REPO=kshatriya-abhay/aligner-trackr
VERSION=$(sed -n 's/^app\.versionName=//p' gradle.properties)
RC_APK=${RC_APK:-dist/$NAME-$VERSION.apk}
WEAR_APK=${RC_WEAR_APK:-dist/$NAME-wear-$VERSION.apk}
RC_OUT=${RC_OUT:-dist/$NAME-$VERSION.rc}
CERT_FILE=${RELEASE_CERT_FILE:-$ROOT/release-cert.sha256}

SDK=${ANDROID_HOME:-$HOME/Android/Sdk}; SDK=${SDK/#\~/$HOME}
export ANDROID_HOME=$SDK
UI="$ROOT/release/rc-ui.py"  # the emulator's UI, through Google's Android CLI (release/android-cli.sh)
AAPT2=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/aapt2

# --- rc:check phone: your answer to the phone checklist, for the APK the record is for. ---
if [ "${1:-}" = phone ]; then
  [ -t 0 ] && [ -t 1 ] || fail "Run this yourself, in a terminal: it records your answer."
  [ -f "$RC_OUT" ] || fail "No $RC_OUT: run mise run rc:check first"
  SHA=$(sha256sum "$RC_APK" | cut -d' ' -f1)
  [ "$(sed -n 's/^sha256=//p' "$RC_OUT")" = "$SHA" ] || fail "$RC_OUT is for another APK: run mise run rc:check again"
  echo "The phone checklist for $RC_APK (sha256 $SHA) is in docs/development.md, \"Release candidate on the phone\"."
  read -rp 'Type "pass", or "fail" and what went wrong: ' ANSWER
  case "$ANSWER" in
    pass) PHONE="pass $(date -Iseconds)" ;;
    fail*) PHONE="fail $(date -Iseconds) ${ANSWER#fail}" ;;
    *) fail "Nothing recorded: the answer starts with pass or fail." ;;
  esac
  RESULT=fail
  if grep -qx 'upgrade=pass.*' "$RC_OUT" && grep -qx 'fresh=pass.*' "$RC_OUT" && grep -qx 'wear=pass.*' "$RC_OUT" && [ "${PHONE%% *}" = pass ]; then RESULT=pass; fi
  sed -i "s|^phone=.*|phone=$PHONE|; s|^result=.*|result=$RESULT|" "$RC_OUT"
  echo "Recorded: phone=$PHONE, result=$RESULT ($RC_OUT)."
  exit 0
fi

for F in "$RC_APK" "$WEAR_APK"; do [ -f "$F" ] || fail "No $F: mise run release first"; done
. "$ROOT/release/android-cli.sh"
android_cli_check || fail "rc:check drives the emulator with the android CLI"
# The record names the version the APK itself says (with RC_APK set, it needn't be the tree's).
VERSION=$("$AAPT2" dump badging "$RC_APK" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")
for F in "$RC_APK" "$WEAR_APK"; do
  [ -n "${RC_APK_UNSIGNED_OK:-}" ] || [ "$(release/cert.sh "$F")" = "$(tr -d '[:space:]' < "$CERT_FILE")" ] ||
    fail "$F isn't signed with the release key"
done
# The two only talk with the same id, and are released with the same version.
id_version() { "$AAPT2" dump badging "$1" | sed -n "s/^package: name='\([^']*\)'.*versionName='\([^']*\)'.*/\1 \2/p"; }
[ "$(id_version "$RC_APK")" = "$(id_version "$WEAR_APK")" ] ||
  fail "$RC_APK is $(id_version "$RC_APK"), but $WEAR_APK is $(id_version "$WEAR_APK")"

# One rc:check at a time on a shared emulator (the lock the maintainer's other apps' rc:check take).
exec 8>>/tmp/ferb-rc-emulator.lock
flock -n 8 || fail "Another rc:check is using the emulator."

WORK=$(mktemp -d)
EMU_PID=
cleanup() {
  # Stopped only if this run started it; one already running for other work stays.
  if [ -n "$EMU_PID" ]; then adb -s "$SERIAL" emu kill >/dev/null 2>&1 || true; fi
  rm -rf "$WORK"
}
trap cleanup EXIT

# --- The emulators. ---
is_emulator() { adb -s "$1" shell 'getprop ro.kernel.qemu; getprop ro.boot.qemu' 2>/dev/null | tr -d '\r' | grep -qx 1; }
is_watch() { adb -s "$1" shell getprop ro.build.characteristics 2>/dev/null | grep -q watch; }
running() { # running phone|watch: the first such emulator already up
  local s kind
  for s in $(adb devices | awk '$1 ~ /^emulator-/ && $2 == "device" {print $1}'); do
    if is_watch "$s"; then kind=watch; else kind=phone; fi
    if [ "$kind" = "$1" ]; then echo "$s"; return; fi
  done
}
avd() { # avd phone|watch: the first such AVD
  local d kind
  for d in $("$SDK/emulator/emulator" -list-avds); do
    if grep -qs '^tag.id *= *android-wear' "${ANDROID_AVD_HOME:-$HOME/.android/avd}/$d.avd/config.ini"; then kind=watch; else kind=phone; fi
    if [ "$kind" = "$1" ]; then echo "$d"; return; fi
  done
}
boot() { # boot AVD PORT: starts it headless and waits; sets SERIAL and EMU_PID
  SERIAL=emulator-$2
  setsid nohup "$SDK/emulator/emulator" -avd "$1" -port "$2" -no-window -no-audio -no-boot-anim \
    -no-snapshot-save -gpu swiftshader_indirect >"$WORK/emulator.log" 2>&1 < /dev/null 8>&- &
  EMU_PID=$!
  for _ in $(seq 180); do
    kill -0 "$EMU_PID" 2>/dev/null || fail "The emulator exited: $(tail -3 "$WORK/emulator.log" | tr '\n' ' ')"
    [ "$(timeout 5 adb -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && return
    sleep 2
  done
  fail "$1 didn't boot in 6 minutes"
}
stop_emulator() { # only if this run started it
  [ -n "$EMU_PID" ] || return 0
  adb -s "$SERIAL" emu kill >/dev/null 2>&1 || true
  for _ in $(seq 30); do kill -0 "$EMU_PID" 2>/dev/null || break; sleep 1; done
  EMU_PID=
}
SERIAL=$(running phone)
if [ -z "$SERIAL" ]; then
  AVD=${RC_AVD:-$(avd phone)}
  [ -n "$AVD" ] || fail "No emulator running and no AVD to start: make one (android emulator create), or set RC_AVD"
  boot "$AVD" 5554
fi
is_emulator "$SERIAL" || fail "$SERIAL isn't an emulator: refusing"
a() { adb -s "$SERIAL" "$@"; }
a shell input keyevent KEYCODE_WAKEUP; a shell wm dismiss-keyguard >/dev/null 2>&1 || true
for s in window_animation_scale transition_animation_scale animator_duration_scale; do a shell settings put global "$s" 0; done
# No copy from an earlier run (this is the emulator: never the phone).
a uninstall "$PKG" >/dev/null 2>&1 || true
EMULATOR="$(a shell getprop ro.build.fingerprint | tr -d '\r') abis=$(a shell getprop ro.product.cpu.abilist | tr -d '\r')"

# The last published release, checked against its .sha256 and the release certificate. Empty when
# there's none yet.
FROM_TAG=$(gh release view -R "$REPO" --json tagName -q .tagName 2>/dev/null || true)
if [ -z "${FROM_APK:-}" ] && [ -n "$FROM_TAG" ]; then
  mkdir -p "$WORK/from"
  gh release download "$FROM_TAG" -R "$REPO" --pattern "$NAME-[0-9]*.apk" --pattern "$NAME-[0-9]*.apk.sha256" -D "$WORK/from" >/dev/null
  FROM_APK=$(ls "$WORK"/from/*.apk | head -1)
  (cd "$WORK/from" && sha256sum -c --quiet "$(basename "$FROM_APK").sha256") || fail "$FROM_APK doesn't match its .sha256"
  [ "$(release/cert.sh "$FROM_APK")" = "$(tr -d '[:space:]' < "$CERT_FILE")" ] || fail "$FROM_APK isn't signed with the release key"
fi

# --- Steps, each echoing a problem and returning 1 on failure. ---
ui() { python3 "$UI" "$SERIAL" "$@"; }
crashed() { a logcat -b crash -d | grep -E "Process: $PKG\b" -A3 | head -8; }
alive() { a shell pidof "$PKG" >/dev/null; }
notified() { a shell dumpsys notification | grep -q "pkg=$PKG"; }
cold() { # cold start, wait, and check the app survived
  a shell am force-stop "$PKG"
  a shell am start -W -n "$PKG/.MainActivity" >/dev/null
  sleep 4
  alive || { echo "The app isn't running 4 s after a cold start"; return 1; }
  ui wait "Take aligners out" || ui wait "Put aligners in" || ui wait "Begin aligner journey" || { echo "No main or welcome screen after a cold start"; return 1; }
}
onboard() { # on the welcome screen (fresh install, or updated from 1.0): begin today, with the alarm on
  ui has "Begin aligner journey" || return 0
  ui tap "Begin aligner journey" || { echo "No Begin aligner journey button"; return 1; }
  ui wait "Next" || { echo "No start date step"; return 1; }
  ui tap "Next" || { echo "No Next button"; return 1; }
  # Releases from 1.4 on ask which set is worn (here set 1 of 3, 10 days each); earlier ones don't.
  sleep 1
  if ui has "Which set are you on?"; then
    ui tap "Total sets" && ui type "3" || { echo "Couldn't enter the total sets"; return 1; }
    ui tap "Next" || { echo "No Next button on the sets step"; return 1; }
  fi
  ui wait "Turn on alarm" || { echo "No put-back alarm step"; return 1; }
  ui tap "Turn on alarm" || { echo "No Turn on alarm button"; return 1; }
  ui wait "Take aligners out" || { echo "No main screen after beginning"; return 1; }
}
launch_all() { # every launchable activity of the RC
  local act
  for act in $("$AAPT2" dump badging "$RC_APK" | sed -n "s/^launchable-activity: name='\([^']*\)'.*/\1/p"); do
    a shell am start -W -n "$PKG/$act" >/dev/null
    sleep 3
    alive || { echo "The app died after starting $act"; return 1; }
  done
}
tabs() { # the Sets tab lists the sets from onboarding, Settings has the limit, then back to Time
  ui tap "Sets" || { echo "No Sets tab"; return 1; }
  ui wait "All sets" || { echo "The Sets tab doesn't list the sets set up while beginning"; return 1; }
  ui has "Set 1" || { echo "No Set 1 on the Sets tab"; return 1; }
  ui tap "Settings" || { echo "No Settings tab"; return 1; }
  ui wait "Daily limit" || { echo "No daily limit on the Settings tab"; return 1; }
  ui tap "Time" || { echo "No Time tab"; return 1; }
  ui wait "Take aligners out" || { echo "No timer back on the Time tab"; return 1; }
}
removal() { # take aligners out and put them back in, through the main screen
  ui tap "Take aligners out" || { echo "No Take aligners out button"; return 1; }
  ! ui has "Put aligners in" || { echo "A short tap on Take aligners out started the timer: it needs a long press"; return 1; }
  ui wait "Take aligners out" || { echo "Take aligners out didn't come back after a short tap"; return 1; }
  ui hold "Take aligners out" || { echo "No Take aligners out button"; return 1; }
  ui wait "Put aligners in" || { echo "The timer didn't start"; return 1; }
  sleep 2
  notified || { echo "No notification while the aligners are out"; return 1; }
  ui hold "Put aligners in" || { echo "No Put aligners in button"; return 1; }
  ui wait "Take aligners out" || { echo "The timer didn't stop"; return 1; }
  sleep 1
  ! notified || { echo "The notification stayed after the aligners went back in"; return 1; }
}
old_removal() { # the same on the published release: up to 1.3 a tap starts and stops it, later ones need holding
  ui tap "Take aligners out" || { echo "No Take aligners out button in $FROM_TAG"; return 1; }
  sleep 1
  if ! ui has "Put aligners in"; then removal; return; fi
  sleep 2
  ui tap "Put aligners in" || { echo "No Put aligners in button in $FROM_TAG"; return 1; }
  ui wait "Take aligners out" || { echo "The timer didn't stop in $FROM_TAG"; return 1; }
}
report() { # share a PDF report: the dialog, the PDF and the share sheet
  ui tap "All removals" || { echo "No All removals button"; return 1; }
  ui wait "Today" || { echo "Today's removal isn't in All removals"; return 1; }
  ui key back
  ui tap "Stats" || { echo "No Stats button"; return 1; }
  ui tap "Share as PDF" || { echo "No Share as PDF button"; return 1; }
  ui wait "Patient name" || { echo "No share dialog"; return 1; }
  ui tap "Patient name" || true
  ui type "RC Check" || { echo "Couldn't type the patient name"; return 1; }
  ui tap "Share PDF" || { echo "No Share PDF button"; return 1; }
  ui wait "Aligner-wear-report" || { echo "No share sheet with the PDF"; return 1; }
  ui key back
  sleep 1
  alive || { echo "The app died after sharing"; return 1; }
}
run() { # run STEP: "pass <detail>" or "fail <problem>" (the step's last line), with the crash buffer checked
  local all st=0 out c
  a logcat -b all -c
  all=$("$@" 2>&1) || st=$?
  out=$(printf '%s\n' "$all" | tail -1)
  c=$(crashed)
  if [ -n "$c" ]; then echo "fail crash: $(echo "$c" | tr '\n' ' ' | cut -c1-200)"
  elif [ "$st" = 0 ]; then echo "pass $out"
  else echo "fail $out"; fi
}

upgrade() {
  if [ -z "${FROM_APK:-}" ]; then echo "skipped: no earlier release to upgrade from"; return 0; fi
  a install "$FROM_APK" >/dev/null || { echo "Couldn't install $FROM_TAG"; return 1; }
  a shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
  cold || return 1
  onboard || return 1 # releases from 1.1 on open on the welcome screen
  old_removal || return 1
  a install -r "$RC_APK" >/dev/null || { echo "install -r failed"; return 1; }
  launch_all || return 1
  cold || return 1
  if ui has "Begin aligner journey"; then
    ui has "Your removals since" || { echo "The welcome screen doesn't offer to keep the removals logged with $FROM_TAG"; return 1; }
    onboard || return 1
  fi
  ui has "removal" || { echo "The removal logged with $FROM_TAG is gone after the upgrade"; return 1; }
  echo "from $FROM_TAG, its removal kept"
}
fresh() {
  a uninstall "$PKG" >/dev/null 2>&1 || true
  a install "$RC_APK" >/dev/null || { echo "Couldn't install"; return 1; }
  a shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
  cold || return 1
  onboard || return 1
  launch_all || return 1
  tabs || return 1
  removal || return 1
  report || return 1
  cold || return 1
  ui has "removal" || { echo "The removal isn't listed after a cold start"; return 1; }
  echo "sets and tabs, timer, notification, report, cold start"
}

watch() { # the watch app alone: with no phone paired, it must open and ask for one
  a uninstall "$PKG" >/dev/null 2>&1 || true
  a install "$WEAR_APK" >/dev/null || { echo "Couldn't install"; return 1; }
  a shell am start -W -n "$PKG/$PKG.wear.MainActivity" >/dev/null
  sleep 4
  alive || { echo "The watch app isn't running 4 s after a cold start"; return 1; }
  ui wait "Open Aligner Trackr on your phone to connect" || { echo "The watch app doesn't ask for the phone"; return 1; }
  echo "opens, and asks for the phone"
}

echo "Checking $RC_APK on $SERIAL ($EMULATOR)."
UPGRADE=$(run upgrade); echo "upgrade: $UPGRADE"
FRESH=$(run fresh); echo "fresh: $FRESH"
a uninstall "$PKG" >/dev/null 2>&1 || true
stop_emulator # one at a time: together they need a lot of memory

SERIAL=$(running watch)
if [ -z "$SERIAL" ]; then
  AVD=${RC_WEAR_AVD:-$(avd watch)}
  [ -n "$AVD" ] || fail "No Wear OS emulator running and no AVD to start: make one (docs/development.md), or set RC_WEAR_AVD"
  boot "$AVD" 5556
fi
is_emulator "$SERIAL" || fail "$SERIAL isn't an emulator: refusing"
echo "Checking $WEAR_APK on $SERIAL."
# Unplugged and awake: a charging watch covers apps with its charging screen.
a shell dumpsys battery unplug; a shell input keyevent KEYCODE_WAKEUP; a shell input keyevent KEYCODE_HOME; sleep 1
WEAR=$(run watch); echo "wear: $WEAR"
a uninstall "$PKG" >/dev/null 2>&1 || true
a shell dumpsys battery reset
RESULT=fail  # the phone's checklist is still to do

mkdir -p "$(dirname "$RC_OUT")"
cat > "$RC_OUT" <<REC
name=$NAME
version=$VERSION
apk=$(basename "$RC_APK")
sha256=$(sha256sum "$RC_APK" | cut -d' ' -f1)
commit=$(cat "${RC_APK%.apk}.commit" 2>/dev/null || echo unknown)
date=$(date -Iseconds)
emulator=$EMULATOR
upgrade_from=${FROM_TAG:-none} $( [ -n "${FROM_APK:-}" ] && sha256sum "$FROM_APK" | cut -d' ' -f1 )
upgrade=$UPGRADE
fresh=$FRESH
wear_apk=$(basename "$WEAR_APK")
wear_sha256=$(sha256sum "$WEAR_APK" | cut -d' ' -f1)
wear=$WEAR
phone=pending
result=$RESULT
REC
echo "Wrote $RC_OUT."
case "$UPGRADE$FRESH$WEAR" in
  *fail*) fail "The emulator runs failed (above); fix them before the phone." ;;
  *) echo "Next: the checklist on the phone (docs/development.md), then mise run rc:check phone." ;;
esac
