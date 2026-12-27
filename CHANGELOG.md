# Changelog

## 2.0

- **A watch app**, for Wear OS. It shows the time left today, and you hold a button to take your aligners out or put them in. While they're out it stays on screen, dimmed when your wrist is down, and the watch face shows a tooth icon. It buzzes for the put-back alarm and the daily limit, and works without the phone nearby: what you did there reaches the phone when it's back in range. It's a separate file, `aligner-trackr-wear-2.0.apk`, and the phone app sends it nothing until you open it. Settings says when your watch is paired, or where to get the watch app.
- **Sets.** A new tab for your aligner sets: the one you're wearing, which day of it you're on, and when the next starts. Say which set you're on when you begin (or later, from the tab), how long each lasts and how many there are, and they're filled in. Change any set's dates and the later sets move with it: no gaps, no overlaps. Add more sets at any time.
- **Widgets that fit their size.** Two in the widget picker: the timer, and the timer with your next set. Make either one row high for the time and a round button; taller or wider, it shows when your next set starts.
- **Time, Sets and Settings** in a navigation bar. The daily limit, the put-back alarm, the widget, your start date, feedback and About move to Settings.
- **Set change reminder.** With sets set up, Settings can remind you on each set's first day, at a time you pick (9:00 AM to start with).
- **Change the put-back alarm** while the aligners are out: Change next to its time opens a clock.
- **All removals.** A log of every removal, day by day with each day's total, next to Stats. Tap one to fix it, from any day, or tap a day's + to add one you missed. Removals are now kept for good, not 60 days.
- **A report page per set.** With sets set up, the PDF has a page for each, with that set's average wear time and days on goal, after a summary page: a bar per set for its average, with a red dot above it for each day below the goal. Share all sets or just the current one.
- **Forgot to stop the timer?** When a removal runs an hour past your limit (and at least 3 hours), the app asks if your aligners are still out, and lets you enter when they went back in.
- **No overlapping removals.** A removal that overlaps another can't be saved, so no time is counted twice.
- **Backup & restore**, in Settings. Save your removals, sets and settings to a file, and restore them on this phone or a new one. Restoring shows what's in the backup before it replaces anything. Automatic backup saves one daily or weekly to Download/Aligner Trackr, checks that it can be read back, and keeps the newest 10.
- **One time on the widget**: how much is left today, or once that's used up, the time exceeded. It used to show the time out as well.
- **Back shows where it leads.** Swipe back slowly and the page follows your finger, with the one behind it showing; swipe the other way to stay. From Sets or Settings, back goes to Time before leaving the app.
- **Getting started is full screen**, and asks for your current set and the total.
- **Hold to take out, hold to put in.** The main button now needs a long press, so a stray tap can't start or stop the timer. It fills up while you hold it; a short tap buzzes, shakes it and says to hold. The widget and the notification's button still work with a tap.
- **The timer shows on the lock screen.** It was a silent notification, which Android leaves off the lock screen; it's now a normal one that still makes no sound. If your lock screen hides sensitive content, it shows the times and progress anyway, as "Out" instead of "Aligners out".

## 1.3

- **Forgot to start the timer?** Tap + and turn on Still out: the timer starts from when you took them out, as if you'd tapped Take aligners out then.
- **The widget keeps the right numbers while your aligners are in.** After the phone sat idle, the home screen could redraw it with the time out and time left drifting by however long it had been, until you opened the app.

## 1.2

- **Removals across midnight can be logged and edited.** Typing in 23:30 just after midnight means last night, and a put-back time earlier than the take-out time means the next morning. Before, the time stayed on the same day and the dialog called it invalid.
- **Yesterday's limit alert clears at midnight**, when the daily total starts again, instead of staying in the notification shade.

## 1.1

- **Welcome screen.** Begin your aligner journey, or get familiar with the app first: everything works, and a Begin tracking button starts fresh when you're ready (it clears what you logged while exploring). Installs updated from 1.0 see it too, and keep their removals when they begin.
- **Start date.** Tell the app when you started wearing aligners: today, an earlier day, or a future one. Change it any time under Your aligners. Stats and reports count from that day, or from when the app began tracking if that's later.
- **Put-back alarm.** Rings a set time after you take your aligners out (30 minutes unless you change it), as a real alarm that keeps ringing until you tap Aligners in or 10 more mins. On by default and set up on the welcome screen; set or cancel one for a single removal from the timer card.
- **Feature hints.** A few one-time tips, shown one at a time next to the feature they're about, and gone once you tap Got it or use the feature. Installs updated from 1.0 also get a short What's new.
- **A limit over 2 hours** shows a reminder to check with your dentist, which you can dismiss.
- **Detailed stats** replace the 7-day chart: the last 7, 14 or 30 days on one screen, with when the aligners started, the average wear time, days on goal, and a chart that fills the rest of the screen. Tap or drag across it to read a day. It's a preview of the wear report, and the one place to share it from. Days before tracking began are left out.
- **Send feedback / bug report**, above About. The app sends nothing itself, not even crash reports: it opens a new GitHub issue with the text filled in. A bug report starts with questions to answer and ends with the app version, Android version, phone model and whether notifications and alarms are allowed, all shown in the dialog first and editable before posting.
- **Less clutter.** No date under the title, no longest-removal tile, and shorter text throughout.
- **Wear time.** The report and Detailed stats show each day's wear time (the day's length minus the time out) against a goal of 24 hours minus your limit (22 hours by default), on a 0–24 hour chart. Today shows what's worn so far, over a faint bar for what it can still reach by midnight. The report also says when the aligners started and when tracking began.
- **Wear report.** A 7- or 14-day report now fits on one page; before, today's row could spill onto a second page by itself. Longer reports never leave a single row alone on their last page.

## 1.0

The first release.

- **Daily timer.** Tap when your aligners come out and again when they go back in. The day's total resets at midnight, and a removal that crosses midnight is split between the two days.
- **Daily limit.** 2 hours out by default, adjustable in 15-minute steps. An alert tells you when you reach it.
- **Home screen widget.** Starts and stops the timer, and shows today's total and the time left (or over).
- **Live Update** (Android 16 and later). While your aligners are out, a status bar chip counts down to the limit, and the lock screen shows your progress, with an "Aligners in" button.
- **Today's removals.** Edit or delete one, or add one you forgot to time. A 7-day chart shows how the week went.
- **Wear report.** Share a PDF for your orthodontist with the patient's name and the worn time per day for 7, 14 or 30 days. Individual removals are never included.
- **About page.** The version, links to the source code and the privacy note, and the open-source licenses of the app and its libraries.
