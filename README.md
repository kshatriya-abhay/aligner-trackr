# Aligner Trackr

An Android app that tracks how long your clear aligners are out of your mouth each day.

<p>
  <img src="docs/screenshots/main.gif" width="250" alt="The timer while the aligners are out, ticking, in light and then dark mode: 1 hour 24 minutes out today and 35 minutes left of the 2-hour limit, with 3 removals today and 6 of 7 days on track">
  <img src="docs/screenshots/stats.gif" width="250" alt="Detailed stats for the last 7 days in light and then dark mode: 22 hours 16 minutes worn on average, the goal met on 5 of 6 days, and a chart of wear time per day against the 22-hour goal with one day below it in red">
  <img src="docs/screenshots/widget.gif" width="250" alt="The Live Update opened from its status bar chip above the home screen widget, both counting, in dark and then light mode">
</p>

<p>
  <img src="docs/screenshots/status-bar.gif" width="400" alt="The status bar while the aligners are out: a chip with a tooth counts down the time left before the daily limit">
</p>

<p>
  <img src="docs/screenshots/report.png" width="500" alt="A PDF wear report for a sample patient: when they started wearing aligners and when tracking began, the daily wear goal, average wear time, days the goal was met, a chart and a table of wear time per day">
</p>

- A running total of out-of-tray time that resets at local midnight. A removal that crosses midnight is split between the two days.
- A daily limit (2 hours by default, adjustable in 15-minute steps), with an alert when you reach it.
- A put-back alarm (on by default, 30 minutes after you take them out; adjustable), which rings as an alarm with a "10 more mins" button.
- A home screen widget that starts and stops the timer, with a live total and time left (or time over).
- A Live Update while the aligners are out (Android 16+): a status bar chip counting down to the limit, then up past it, plus a progress bar on the lock screen and at the top of the shade, with an "Aligners in" button.
- Today's removals, which you can edit or delete, and a way to add a removal you forgot to time.
- Your aligner sets: the one you're wearing, how far into it you are and when the next starts. Set them up from any set number with a length each, add more in one go, and change any set's dates: the later sets move with it, with no gaps or overlaps.
- Detailed stats for the last 7, 14 or 30 days, which double as a preview of the wear report.
- A shareable PDF wear report for your orthodontist: patient name, when the aligners started and when tracking began, the wear time per day for 7, 14 or 30 days, a chart against the daily goal (24 hours minus your limit), and a summary. It never includes individual removals.
- A welcome screen: begin your aligner journey (today, an earlier day or a future one, and you can change it later) and say which set you're on, or look around first and begin tracking when you're ready.
- Material 3 Expressive design, using the colors from your wallpaper.

All data stays on the device. The app has no internet permission, no accounts and no analytics. Details: [PRIVACY.md](PRIVACY.md).

Requires Android 12 (API 31) or later. Live Updates need Android 16 or later.

## Building

You need the Android SDK (with platform 37.2) and [mise](https://mise.jdx.dev), which sets up Java and runs the project's workflows:

```sh
mise install              # Java 21
mise tasks                # list workflows
mise run test             # unit tests
mise run run              # build, install and launch the debug build
mise run smoke            # the release build (R8) as a separate app, beside an installed release
```

- Point Gradle at your SDK with `ANDROID_HOME` or `sdk.dir` in `local.properties`, as usual.
- With more than one device connected, choose one: `ANDROID_SERIAL=<serial> mise run run`.
- To start an emulator: `AVD=<name> mise run emulator`.

## Installing

Download the APK from the [latest release](https://github.com/kshatriya-abhay/aligner-trackr/releases/latest) and open it on your phone. Every release is signed with the same key (its certificate's SHA-256 is in [release-cert.sha256](release-cert.sha256)), so updates install over it and keep your data.

How releases are built, checked and published: [docs/development.md](docs/development.md). What changed in each: [CHANGELOG.md](CHANGELOG.md).

## Contributing

Issues and pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Disclaimer

This is a personal project, not medical software. Follow your orthodontist's instructions for how long to wear your aligners. The app isn't affiliated with or endorsed by any aligner brand or manufacturer.

## Credits

Built with [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/androidx), [Material Icons](https://github.com/google/material-design-icons), [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization), [Guava ListenableFuture](https://github.com/google/guava), [JetBrains Java Annotations](https://github.com/JetBrains/java-annotations) and [JSpecify](https://github.com/jspecify/jspecify), all under the Apache License 2.0. The app lists them, with both license texts, on its About page.

## License

[MIT](LICENSE)
