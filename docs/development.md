# Development

## Testing

- `mise run test`: unit tests (time math and the wear report), no device. They run on every change.
- `mise run check`: the unit tests and Android lint, as CI runs them on every push.
- `mise run run`: the debug build on a connected phone or emulator. `mise run smoke` installs the release build (R8) as a separate app, "Aligner Trackr (smoke)", so you can try it beside the installed release without touching its data.

The emulator scripts drive the UI with Google's Android CLI (`android`) through `release/rc-ui.py`. Every call passes `--no-metrics`, and the CLI version they were checked with is pinned in `release/android-cli.version` (another version only warns).

## Releasing

Releases are built and signed on the maintainer's computer. CI never sees the key.

1. Write the version's section in `CHANGELOG.md` (`## <version>`), and set `versionName` and `versionCode` in `app/build.gradle.kts`. Commit and push.
2. `mise run release` builds and signs `dist/aligner-trackr-<version>.apk` from that commit (you run it: it asks for the key alias and keystore password). It refuses with uncommitted changes, if R8 removed a class Android creates by name, if the APK is debuggable, or if the signing certificate doesn't match `release-cert.sha256`.
3. `mise run rc:check` checks that exact APK on an emulator (never a phone) and writes `dist/aligner-trackr-<version>.rc`. It uses a running emulator, or starts one headless (`RC_AVD`, else the first AVD) and stops it after. Each pass starts with the app uninstalled and needs an empty crash buffer:
   - **upgrade:** the last published release, with a removal logged through its own screen, then this APK installed over it: the removal must still be there. Recorded as skipped while there's no earlier release.
   - **fresh:** this APK alone: the timer and its notification, a shared PDF report, and a cold start.
4. The checklist below, on the phone, then `mise run rc:check phone` to record your answer.
5. `mise run publish` makes the GitHub release `v<version>`, with the APK, its SHA-256 and the changelog section as notes. It refuses unless the record is for this APK's sha256 and commit and says pass for all three, the commit is pushed, and you type the version.

A new build (a fix after a failed check) is a new APK: it gets a new sha256, and the checks start again from step 3.

## Release candidate on the phone

1. Install the candidate: `adb install -r dist/aligner-trackr-<version>.apk`. Over an installed release, never uninstall first: that deletes your logged removals.
2. Open the app. Today's total and your removals are as before, and it doesn't close.
3. Tap **Take aligners out** briefly: it buzzes, shakes and says Hold to take out, and the timer doesn't start. Hold it: it fills up and the timer starts. The Live Update appears: the status bar chip counts down, and the lock screen shows the progress bar, with its times even when the lock screen hides sensitive content (there it says Out, not Aligners out).
4. While out, tap **Change** next to the alarm time and pick another time: the card shows it. Tap **Aligners in** on the notification. The timer stops and the removal is listed. Open **All removals**: it's there under Today, with your earlier days below; tap one from yesterday, change its end time and save. Add one to an earlier day with its +; adding it again is refused as an overlap.
5. On the home screen widget, tap **Take out**, then **Put in**. The app shows both changes. Add **Timer and next set** from the widget picker: it shows the next set's date. It shows one time, what's left today (or Time exceeded, past the limit). Resize a widget to one row (time and a round button), and back.
6. Share a report. The PDF opens in a PDF viewer, with the patient's name and no individual removals: a summary and a page per set, each with its average, if sets are set up.
7. Open **Sets**: on a release updated from 1.3 it has a badge until opened, and Set up asks which set you're on. Change a set's end date: every later set moves with it. Open **Settings**: the daily limit, the alarm and About are there, and Set change reminder can be turned on (greyed out without sets). **Back up now** saves a file; **Restore** with that file says what's in it, and afterwards everything is as before. Turn on **Automatic backup**: it says Last backup: today, and the file is in Download/Aligner Trackr.
8. Swipe back slowly from **Stats**: the page follows your finger with Time behind it. Swipe the other way before letting go: it stays. From **Settings**, back goes to Time.
9. Force-stop the app (Settings → Apps → Aligner Trackr → Force stop) and open it again: it opens.
10. `adb logcat -b crash -d` has nothing from `io.github.kshatriyaabhay.alignertrackr`.

All ten pass: answer `pass`. Otherwise `fail` and what went wrong, and fix it before publishing.
