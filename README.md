# Aligner Trackr

A personal Android app that tracks how long your aligners are out of your mouth each day.

- A running total of out-of-tray time that resets at local midnight. A removal that crosses midnight is split between the two days.
- A daily limit (2 hours by default, adjustable in 15-minute steps), with an alert when you reach it.
- A home screen widget that starts and stops the timer, with a live total and time left (or time over).
- A Live Update while the aligners are out (Android 16+): a status bar chip counting down to the limit, then up past it, plus a progress bar on the lock screen and at the top of the shade, with an "Aligners in" button.
- Today's removals, which you can edit or delete, a way to add a removal you forgot to time, and a 7-day chart.
- A shareable PDF wear report for your orthodontist: patient name, worn time per day for 7, 14 or 30 days, a chart against the daily goal, and a summary. It never includes individual removals.
- Material 3 Expressive design, using the colors from your wallpaper.

## Workflows

Everything runs through [mise](https://mise.jdx.dev):

```sh
mise install              # Java 21
mise tasks                # list workflows
mise run test             # unit tests
mise run run              # build, install and launch the debug build
mise run install-release  # build the release APK and install it on your phone
```

With more than one device connected, choose one: `ANDROID_SERIAL=<serial> mise run run`.

The release build is signed with your local debug key. That's fine for sideloading onto your own phone, but keep using the same machine, or you'll have to uninstall the app (and lose its data) to update it.
