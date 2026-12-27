package io.github.kshatriyaabhay.alignertrackr

import android.app.AlarmManager
import android.app.Notification
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import io.github.kshatriyaabhay.alignertrackr.widget.TimerWidget
import java.time.ZoneId

/** Snapshot of today's numbers, shared by the widget, notification and alarms. */
data class Today(val state: TrackerState, val totalMs: Long, val now: Long) {
  val remainingMs: Long get() = state.limitMs - totalMs
  val overLimit: Boolean get() = totalMs >= state.limitMs
}

/** Entry point for every change: mutate the store, then bring widget, notification and alarms in line. */
object Tracker {
  const val ACTION_TOGGLE = "io.github.kshatriyaabhay.alignertrackr.TOGGLE"
  const val ACTION_STOP = "io.github.kshatriyaabhay.alignertrackr.STOP"
  const val ACTION_LIMIT = "io.github.kshatriyaabhay.alignertrackr.LIMIT"
  const val ACTION_MIDNIGHT = "io.github.kshatriyaabhay.alignertrackr.MIDNIGHT"
  const val ACTION_TICK = "io.github.kshatriyaabhay.alignertrackr.TICK"
  const val ACTION_LIVE_DISMISSED = "io.github.kshatriyaabhay.alignertrackr.LIVE_DISMISSED"
  const val ACTION_PUT_BACK = "io.github.kshatriyaabhay.alignertrackr.PUT_BACK"
  const val ACTION_SNOOZE = "io.github.kshatriyaabhay.alignertrackr.SNOOZE"
  const val ACTION_ALARM_DISMISSED = "io.github.kshatriyaabhay.alignertrackr.ALARM_DISMISSED"
  const val ACTION_SET_CHANGE = "io.github.kshatriyaabhay.alignertrackr.SET_CHANGE"
  const val ACTION_CHECK = "io.github.kshatriyaabhay.alignertrackr.CHECK"
  const val ACTION_STILL_OUT = "io.github.kshatriyaabhay.alignertrackr.STILL_OUT"
  const val SNOOZE_MINUTES = 10

  private const val CHANNEL_RUNNING = "timer"
  private const val CHANNEL_ALERTS = "alerts"
  private const val NOTIF_RUNNING = 1
  private const val NOTIF_LIMIT = 2
  private const val NOTIF_ALARM = 3
  private const val CHANNEL_ALARM = "put_back_alarm"
  private const val CHANNEL_SETS = "set_change"
  private const val NOTIF_SET = 4
  private const val CHANNEL_CHECK = "still_out"
  private const val NOTIF_CHECK = 5

  fun today(context: Context, now: Long = System.currentTimeMillis()): Today {
    val state = TrackerStore(context).read()
    val zone = ZoneId.systemDefault()
    return Today(state, DayMath.totalOn(DayMath.dayOf(now, zone), state.allSessions(), now, zone), now)
  }

  fun toggle(context: Context) {
    val store = TrackerStore(context)
    val now = System.currentTimeMillis()
    if (store.read().isRunning) store.stop(now) else store.start(now)
    sync(context)
  }

  fun stop(context: Context) {
    TrackerStore(context).stop(System.currentTimeMillis())
    sync(context)
  }

  fun sync(context: Context) {
    val today = today(context)
    TimerWidget.updateAll(context, today)
    updateNotification(context, today)
    // At midnight the total resets: yesterday's "time to put them back" alert no longer applies.
    if (!today.overLimit) clearLimitAlert(context)
    scheduleAlarms(context, today)
    WatchLink.publish(context, today.state, today.now)
  }

  /** Converts a wall-clock moment to the elapsedRealtime base a Chronometer needs. */
  fun chronoBase(wallMillis: Long, now: Long): Long = SystemClock.elapsedRealtime() - (now - wallMillis)

  // --- Notifications ---------------------------------------------------------------------------

  private fun ensureChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    // Default importance, not low: Android hides low-importance ("silent") notifications from the
    // lock screen. No sound or vibration, so it still never makes a noise. A channel's importance
    // can't be raised once created, so this is a new channel that replaces the low one.
    nm.deleteNotificationChannel("running")
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_RUNNING, "Timer running", NotificationManager.IMPORTANCE_DEFAULT).apply {
        description = "Shown while the aligners are out, on the lock screen too"
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_ALERTS, "Daily limit", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Tells you when today's out-of-tray time reaches the limit"
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_ALARM, "Put-back alarm", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Rings when it's time to put your aligners back in"
        // An alarm, not a ping: the alarm sound and volume, which Do Not Disturb lets through by default.
        setSound(
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
          AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        )
        enableVibration(true)
        vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_CHECK, "Long removals", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Asks if your aligners are still out when the timer has run unusually long"
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_SETS, "Set change reminder", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Reminds you on the day to switch to your next set"
      }
    )
  }

  /**
   * The "Aligners out" notification, posted as a Live Update: a promoted ongoing notification that
   * shows as a chip in the status bar, at the top of the shade and on the lock screen (Android 16+).
   * Older versions get the same notification without promotion.
   */
  private fun updateNotification(context: Context, today: Today) {
    val nm = NotificationManagerCompat.from(context)
    val store = TrackerStore(context)
    val since = today.state.runningSince
    // Respect a swipe-away: once dismissed, don't bring it back until the next removal.
    if (since == null || store.liveDismissedFor() == since) {
      nm.cancel(NOTIF_RUNNING)
      return
    }
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)

    val limit = today.state.limitMs
    val over = today.overLimit
    val text = if (over) {
      "${formatDuration(-today.remainingMs)} over your ${formatDuration(limit)} limit"
    } else {
      "${formatDuration(today.remainingMs)} left · limit at ${clock(context, today.now + today.remainingMs)}"
    }

    // On a lock screen that hides sensitive content, Android shows this instead of "Contents
    // hidden": the same times, progress and button, without saying what's being timed.
    val lockScreen = NotificationCompat.Builder(context, CHANNEL_RUNNING)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle("Out · ${formatDuration(today.totalMs)} today")
      .setContentText(text)
      .setStyle(progressStyle(context, today))
      .setOngoing(true)
      .setRequestPromotedOngoing(true)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
      .setUsesChronometer(true)
      .setChronometerCountDown(!over)
      .setShowWhen(true)
      .setWhen(today.now + today.remainingMs)
      .setContentIntent(openApp(context))
      .addAction(0, "Stop", broadcast(context, ACTION_STOP, 10))
      .build()

    val notification = NotificationCompat.Builder(context, CHANNEL_RUNNING)
      .setSmallIcon(R.drawable.ic_tooth)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .setPublicVersion(lockScreen)
      .setContentTitle("Aligners out · ${formatDuration(today.totalMs)} today")
      .setContentText(text)
      .setStyle(progressStyle(context, today))
      .setOngoing(true)
      .setRequestPromotedOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
      // Status bar chip: counts down to the limit, then counts up the time over it.
      .setUsesChronometer(true)
      .setChronometerCountDown(!over)
      .setShowWhen(true)
      .setWhen(today.now + today.remainingMs)
      .setContentIntent(openApp(context))
      .setDeleteIntent(broadcast(context, ACTION_LIVE_DISMISSED, 12))
      .addAction(0, "Aligners in", broadcast(context, ACTION_STOP, 10))
      .build()
    try {
      nm.notify(NOTIF_RUNNING, notification)
    } catch (_: SecurityException) {
      // Notification permission was revoked; the widget still works.
    }
  }

  /** Progress toward the daily limit, in minutes. Past the limit, a red segment shows the overrun. */
  private fun progressStyle(context: Context, today: Today): NotificationCompat.ProgressStyle {
    val limitMin = (today.state.limitMs / 60_000).toInt()
    val totalMin = (today.totalMs / 60_000).toInt()
    val accent = context.getColor(android.R.color.system_accent1_500)
    // Our own red: the system's error palette (system_error_500) only exists from Android 15.
    val warn = context.getColor(R.color.live_over_limit)
    val style = NotificationCompat.ProgressStyle()
      .setStyledByProgress(true)
      .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_tooth))
      .addProgressSegment(NotificationCompat.ProgressStyle.Segment(limitMin).setColor(accent))
    if (today.overLimit) {
      style.addProgressSegment(NotificationCompat.ProgressStyle.Segment(maxOf(totalMin - limitMin, 1)).setColor(warn))
      style.addProgressPoint(NotificationCompat.ProgressStyle.Point(limitMin).setColor(warn))
    }
    return style.setProgress(totalMin)
  }

  private fun notifyLimitReached(context: Context, today: Today) {
    val nm = NotificationManagerCompat.from(context)
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)
    val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle("Time to put your aligners back in")
      .setContentText("You've had them out ${formatDuration(today.totalMs)} today.")
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_REMINDER)
      .setAutoCancel(true)
      .setContentIntent(openApp(context))
      .addAction(0, "Aligners in", broadcast(context, ACTION_STOP, 11))
      .setLocalOnly(watchAlerts(context))
      .build()
    try {
      nm.notify(NOTIF_LIMIT, notification)
    } catch (_: SecurityException) {
    }
  }

  /** With the watch app, the watch alerts by itself: this phone's alerts aren't mirrored there too. */
  private fun watchAlerts(context: Context) = TrackerStore(context).watchHello() != null

  fun clearLimitAlert(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_LIMIT)

  /** The put-back alarm going off: rings (looping, for up to 5 minutes) until acted on. */
  private fun ringPutBackAlarm(context: Context, today: Today) {
    val nm = NotificationManagerCompat.from(context)
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)
    val since = today.state.runningSince ?: return
    val notification = NotificationCompat.Builder(context, CHANNEL_ALARM)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle("Time to put your aligners back in")
      .setContentText("They've been out ${formatDuration(today.now - since)}.")
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
      .setTimeoutAfter(5 * 60_000L)
      .setContentIntent(openApp(context))
      .setDeleteIntent(broadcast(context, ACTION_ALARM_DISMISSED, 15))
      .addAction(0, "Aligners in", broadcast(context, ACTION_STOP, 13))
      .addAction(0, "$SNOOZE_MINUTES more mins", broadcast(context, ACTION_SNOOZE, 14))
      .setLocalOnly(watchAlerts(context))
      .build()
    notification.flags = notification.flags or Notification.FLAG_INSISTENT // loop the sound
    try {
      nm.notify(NOTIF_ALARM, notification)
    } catch (_: SecurityException) {
    }
  }

  /** "10 more mins": silence the alarm and set it again from now. */
  fun snooze(context: Context) {
    NotificationManagerCompat.from(context).cancel(NOTIF_ALARM)
    TrackerStore(context).setAlarmAt(System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L)
    sync(context)
  }

  internal fun onPutBackAlarm(context: Context) {
    val today = today(context)
    val at = today.state.alarmAt ?: return
    if (today.state.isRunning && at <= today.now + 1_000) ringPutBackAlarm(context, today)
  }

  // --- Alarms ----------------------------------------------------------------------------------

  private fun scheduleAlarms(context: Context, today: Today) {
    val am = context.getSystemService(AlarmManager::class.java)
    // Midnight: the daily total resets, so the widget's chronometers need new bases.
    setAlarm(am, DayMath.nextMidnight(today.now, ZoneId.systemDefault()) + 1_000, broadcast(context, ACTION_MIDNIGHT, 20))

    val limitIntent = broadcast(context, ACTION_LIMIT, 21)
    if (today.state.isRunning && !today.overLimit) {
      setAlarm(am, today.now + today.remainingMs, limitIntent)
    } else {
      am.cancel(limitIntent)
    }

    // The put-back alarm, as an alarm clock: exact even in Doze, and shown with the alarm icon in
    // the status bar. Gone (and silenced) once the aligners are back in.
    val putBack = broadcast(context, ACTION_PUT_BACK, 23)
    val alarmAt = today.state.alarmAt
    if (today.state.isRunning && alarmAt != null && alarmAt > today.now) {
      NotificationManagerCompat.from(context).cancel(NOTIF_ALARM) // put off, here or on the watch
      if (am.canScheduleExactAlarms()) am.setAlarmClock(AlarmManager.AlarmClockInfo(alarmAt, openApp(context)), putBack)
      else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarmAt, putBack)
    } else {
      am.cancel(putBack)
    }
    if (!today.state.isRunning) NotificationManagerCompat.from(context).cancel(NOTIF_ALARM)

    // The next set change, at the time picked in Settings. Exact, so 9:00 means 9:00.
    val setChange = broadcast(context, ACTION_SET_CHANGE, 24)
    val next = if (today.state.setReminderOn) today.state.sets?.nextChange(today.state.setReminderMinute, today.now, ZoneId.systemDefault()) else null
    if (next != null) setAlarm(am, next.second, setChange) else am.cancel(setChange)

    // Running unusually long: ask if it was forgotten.
    val check = broadcast(context, ACTION_CHECK, 25)
    val checkAt = today.state.checkAt
    if (checkAt != null && checkAt > today.now) setAlarm(am, checkAt, check) else am.cancel(check)
    if (checkAt == null || checkAt > today.now) NotificationManagerCompat.from(context).cancel(NOTIF_CHECK)

    // While running, refresh once a minute so the Live Update's progress bar keeps moving.
    // Doze throttles this when the screen is off, which is fine: nobody is looking then.
    val tickIntent = broadcast(context, ACTION_TICK, 22)
    val live = today.state.runningSince?.let { it != TrackerStore(context).liveDismissedFor() } ?: false
    if (live) {
      setAlarm(am, today.now + 60_000 - today.totalMs % 60_000, tickIntent)
    } else {
      am.cancel(tickIntent)
    }
  }

  private fun setAlarm(am: AlarmManager, at: Long, intent: PendingIntent) {
    if (am.canScheduleExactAlarms()) {
      am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    } else {
      am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }
  }

  // --- Intents ---------------------------------------------------------------------------------

  fun broadcast(context: Context, action: String, requestCode: Int): PendingIntent =
    PendingIntent.getBroadcast(
      context,
      requestCode,
      Intent(context, TrackerReceiver::class.java).setAction(action),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  fun openApp(context: Context): PendingIntent =
    PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  private fun clock(context: Context, millis: Long): String =
    android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(millis))

  /** "Still out": stop asking for now. */
  fun stillOut(context: Context) {
    TrackerStore(context).confirmStillOut(System.currentTimeMillis())
    sync(context)
  }

  /** The timer has run unusually long: ask. Opening the app from it asks there too (StillOutCheck). */
  internal fun onCheck(context: Context) {
    val state = TrackerStore(context).read()
    val now = System.currentTimeMillis()
    val since = state.runningSince ?: return
    if ((state.checkAt ?: return) > now + 1_000) return
    val nm = NotificationManagerCompat.from(context)
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)
    try {
      nm.notify(
        NOTIF_CHECK,
        NotificationCompat.Builder(context, CHANNEL_CHECK)
          .setSmallIcon(R.drawable.ic_tooth)
          .setContentTitle("Are your aligners still out?")
          .setContentText("The timer has run for ${formatDuration(now - since)}.")
          .setCategory(NotificationCompat.CATEGORY_REMINDER)
          .setAutoCancel(true)
          .setContentIntent(openApp(context))
          .addAction(0, "Still out", broadcast(context, ACTION_STILL_OUT, 26))
          .addAction(0, "I put them back", openApp(context))
          .build(),
      )
    } catch (_: SecurityException) {
    }
  }

  /** The set change reminder: today a new set starts. Ignored if the plan moved since it was set. */
  internal fun onSetChange(context: Context) {
    val state = TrackerStore(context).read()
    val zone = ZoneId.systemDefault()
    val set = state.sets?.sets?.firstOrNull { it.start == DayMath.dayOf(System.currentTimeMillis(), zone) } ?: return
    if (!state.setReminderOn) return
    val nm = NotificationManagerCompat.from(context)
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)
    try {
      nm.notify(
        NOTIF_SET,
        NotificationCompat.Builder(context, CHANNEL_SETS)
          .setSmallIcon(R.drawable.ic_layers)
          .setContentTitle("Time for set ${set.number}")
          .setContentText("Switch to your next aligners today.")
          .setCategory(NotificationCompat.CATEGORY_REMINDER)
          .setAutoCancel(true)
          .setContentIntent(openApp(context))
          .build(),
      )
    } catch (_: SecurityException) {
    }
  }

  internal fun onLimitAlarm(context: Context) {
    val today = today(context)
    if (today.state.isRunning && today.overLimit) notifyLimitReached(context, today)
  }
}

/** Handles the widget button, notification actions, alarms, and system events that invalidate state. */
class TrackerReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      Tracker.ACTION_TOGGLE -> Tracker.toggle(context)
      Tracker.ACTION_STOP -> {
        Tracker.stop(context)
        Tracker.clearLimitAlert(context)
      }
      Tracker.ACTION_LIVE_DISMISSED -> {
        TrackerStore(context).read().runningSince?.let { TrackerStore(context).setLiveDismissedFor(it) }
        Tracker.sync(context)
      }
      Tracker.ACTION_PUT_BACK -> {
        Tracker.onPutBackAlarm(context)
        Tracker.sync(context)
      }
      Tracker.ACTION_SNOOZE -> Tracker.snooze(context)
      Tracker.ACTION_CHECK -> {
        Tracker.onCheck(context)
        Tracker.sync(context)
      }
      Tracker.ACTION_STILL_OUT -> Tracker.stillOut(context)
      Tracker.ACTION_SET_CHANGE -> {
        Tracker.onSetChange(context)
        Tracker.sync(context) // sets the next one
      }
      Tracker.ACTION_ALARM_DISMISSED -> {} // swiped away: silenced, and the alarm stays spent
      Tracker.ACTION_LIMIT -> {
        Tracker.onLimitAlarm(context)
        Tracker.sync(context)
      }
      // Midnight, boot (elapsedRealtime restarts, so chronometer bases are stale), clock or zone changes.
      else -> {
        Tracker.sync(context)
        val pending = goAsync()
        kotlin.concurrent.thread {
          try {
            AutoBackup.runIfDue(context)
          } finally {
            pending.finish()
          }
        }
      }
    }
  }
}
