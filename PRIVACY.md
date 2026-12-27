# Privacy

Aligner Trackr has no account, no ads, no analytics and no crash reporting. It doesn't have the internet permission, so it can't send anything anywhere on its own. The one exception to staying on the phone is the watch app, if you install it: see [Watch app](#watch-app).

## What's stored on the phone

In the app's private storage, which other apps can't read:

- the start and end time of each removal;
- your daily limit, and your put-back alarm setting;
- the patient name you last entered for a wear report;
- your aligner sets, and their change reminder setting;
- the day you started (or will start) wearing aligners, and the day the app began tracking;
- whether the timer is running, and whether you dismissed its Live Update.

Uninstalling the app deletes all of it, but not backup files (see below).

## Android backups

If Android backup is on for your phone, Android includes this data in your device backup (stored by Google and encrypted with your screen lock), and restores it when you set up a new phone. Turn off backup in your phone's settings to keep it out.

## Backup files

**Back up now** in Settings saves a copy of your removals, sets, dates, settings and the patient name to a place you pick. The file isn't encrypted, so anyone who can open it can read it. The app doesn't keep track of it afterwards; delete it yourself when you no longer need it.

**Automatic backup**, off unless you turn it on, saves the same file to Download/Aligner Trackr daily or weekly, and deletes its own older ones past the newest 10. Files in Download stay on the phone when you uninstall the app, and apps you've allowed to manage all files can read them.

## Watch app

The Wear OS app is a separate download. Until you open it on a paired watch, the phone app sends it nothing. After that:

- **To the watch:** when today's removals started and ended, your daily limit, and your put-back alarm setting. Never the patient name, your sets or earlier days.
- **To the phone:** when you took your aligners out or put them in on the watch, or put off the alarm there.

Google Play services carries this between the two. It goes over Bluetooth, or when the watch is out of Bluetooth range but online, through Google's servers, encrypted so that only your devices can read it. Google's privacy policy applies to Play services. The watch app doesn't have the internet permission either, and uninstalling it deletes what it stored.

## Wear reports

A report is made only when you tap **Share PDF**. It holds the patient name you entered, when the aligners started and when tracking began, and the wear time per day for the period you chose, never individual removals. Android's share sheet then sends it to the app you pick, such as email or a messaging app; from there, that app's privacy policy applies. The app keeps the latest copy in its cache, which only it can read, and Android clears it when space runs low.

## Feedback and bug reports

**Send feedback / bug report** opens a new issue on the app's GitHub page in your browser, with its text filled in. A bug report includes the app version, the Android version, the phone model, and whether notifications and Alarms & reminders are allowed; the dialog shows these before anything opens. Nothing is posted until you post it, and you can edit or delete any of it first. Issues on GitHub are public, and GitHub's privacy policy applies to them. No removals or report data are ever included.

## Links

The About section's links (source code, this page) open in your browser. Opening them is up to you; the app itself never connects to them.
