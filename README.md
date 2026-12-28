# Aligner Trackr

An Android app that tracks how long your clear aligners are out of your mouth each day.

<table>
  <tr>
    <th>Time</th>
    <th>Sets</th>
    <th>Stats</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/main.gif" width="250" alt="The Time tab while the aligners are out, ticking, in light and then dark mode: 1 hour 20 minutes out today and 39 minutes left of the 2-hour limit, the put-back alarm's time with Change and Cancel, 3 removals today and 6 of 7 days on track"></td>
    <td><img src="docs/screenshots/sets.gif" width="250" alt="The Sets tab in light and then dark mode: set 5, day 8 of 10, with a wavy progress bar and set 6 in 3 days, above the list of sets and their dates"></td>
    <td><img src="docs/screenshots/stats.gif" width="250" alt="Detailed stats for the last 7 days in light and then dark mode: 22 hours 14 minutes worn on average, the goal met on 5 of 6 days, and a chart of wear time per day against the 22-hour goal with one day below it in red"></td>
  </tr>
</table>

<table>
  <tr>
    <th>Notification and widgets</th>
    <th>Status bar</th>
  </tr>
  <tr>
    <td rowspan="3"><img src="docs/screenshots/widget.gif" width="330" alt="The timer notification with its progress bar above two home screen widgets, all counting down the time left today, in light and then dark mode: a 3 by 2 widget with the next set's date, Dec 30, in a side panel, and a one-row widget with the time, the next set and a stop button"></td>
    <td><img src="docs/screenshots/status-bar.gif" width="446" alt="The status bar while the aligners are out: a chip with a tooth counts down the time left before the daily limit"></td>
  </tr>
  <tr>
    <th>Wear OS</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/watch.gif" width="300" alt="The watch app on a round watch: 1 hour 52 minutes left today. Take out is held, the ring changes colour, and the time counts down above a Put in button"></td>
  </tr>
</table>

<table>
  <tr>
    <th>PDF wear report</th>
  </tr>
  <tr>
    <td><img src="docs/screenshots/report.png" width="802" alt="Two pages of a PDF wear report for a sample patient: a summary with a bar per set for its average wear time and red dots for days below the goal, and set 1's page with a chart and a table of wear time per day"></td>
  </tr>
</table>

- A running total of out-of-tray time that resets at local midnight. A removal that crosses midnight is split between the two days.
- A daily limit (2 hours by default, adjustable in 15-minute steps), with an alert when you reach it.
- A put-back alarm (on by default, 30 minutes after you take them out; adjustable), which rings as an alarm with a "10 more mins" button. Change its time while the aligners are out.
- Home screen widgets that start and stop the timer, with the time left today, or how far past the limit you are. Two in the widget picker, the timer and the timer with the next set, and both fit what they show to their size: one row high, the time and a round button; taller or wider, when your next set starts too.
- A Live Update while the aligners are out (Android 16+): a status bar chip counting down to the limit, then up past it, plus a progress bar on the lock screen and at the top of the shade, with an "Aligners in" button.
- Today's removals, which you can edit or delete, and a way to add a removal you forgot to time.
- Your aligner sets: the one you're wearing, how far into it you are and when the next starts. Set them up from any set number with a length each, add more in one go, and change any set's dates: the later sets move with it, with no gaps or overlaps.
- Stats for the last 7, 14 or 30 days, which double as a preview of the wear report.
- A reminder on the day each new set starts, at a time you pick.
- A log of every removal, day by day, to fix or add one on any day. Removals can't overlap.
- A check for a forgotten timer: when a removal runs unusually long, the app asks if your aligners are still out.
- A shareable PDF wear report for your orthodontist: patient name, when the aligners started and when tracking began, the wear time per day for 7, 14 or 30 days, a chart against the daily goal (24 hours minus your limit), and a summary. With sets set up, it has a page per set instead, each with that set's average, after a summary that compares the sets. It never includes individual removals.
- A welcome screen: begin your aligner journey (today, an earlier day or a future one, and you can change it later) and say which set you're on, or look around first and begin tracking when you're ready.
- Backup & restore: save everything to a file and restore it on the same phone or a new one, or let the app back up by itself, daily or weekly, to Download/Aligner Trackr.
- An optional Wear OS app: the time left today and a button to take out and put in, held as on the phone. While the aligners are out it stays on screen, dimmed when your wrist is down, with an icon on the watch face. It buzzes for the put-back alarm and the daily limit, works out of the phone's range too, and catches up when the phone is back.
- Material 3 Expressive design, using the colors from your wallpaper.

All data stays on your phone, and on your watch if you use the watch app. Neither app has the internet permission, accounts or analytics; Google Play services carries today's timer between the two. Details: [PRIVACY.md](PRIVACY.md).

Requires Android 12 (API 31) or later. Live Updates need Android 16 or later. The watch app requires Wear OS 3 or later.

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

### Wear OS app

The watch app is optional and works with the phone app. It needs Wear OS 3 or later. Download `aligner-trackr-wear-<version>.apk` from the same release as your phone app. We recommend installing it on the watch with adb: [the steps](docs/development.md#on-a-watch). Install the watch APK only on a Wear OS watch.

Then open Aligner Trackr on both once. The phone app shows **Wear OS companion paired** at the end of Settings.

How releases are built, checked and published: [docs/development.md](docs/development.md). What changed in each: [CHANGELOG.md](CHANGELOG.md). What's next: [ROADMAP.md](ROADMAP.md).

## Contributing

Issues and pull requests are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Disclaimer

This is a personal project, not medical software. Follow your orthodontist's instructions for how long to wear your aligners. The app isn't affiliated with or endorsed by any aligner brand or manufacturer.

## Credits

Built with [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/androidx), [Material Icons](https://github.com/google/material-design-icons), [Kotlin](https://github.com/JetBrains/kotlin), [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines), [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization), [Guava ListenableFuture](https://github.com/google/guava), [JetBrains Java Annotations](https://github.com/JetBrains/java-annotations) and [JSpecify](https://github.com/jspecify/jspecify), all under the Apache License 2.0. Talking to the watch uses Google Play services' [wearable library](https://developers.google.com/android/guides/setup), which isn't open source (Android SDK License). The app lists them, with both license texts, on its About page.

## License

[MIT](LICENSE)
