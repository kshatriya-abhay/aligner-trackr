package dev.abhay.alignertrackr

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.abhay.alignertrackr.data.DayMath
import dev.abhay.alignertrackr.data.TrackerState
import dev.abhay.alignertrackr.data.TrackerStore
import dev.abhay.alignertrackr.data.formatDuration
import dev.abhay.alignertrackr.widget.TimerWidget
import java.time.ZoneId

/** Snapshot of today's numbers, shared by the widget, notification and alarms. */
data class Today(val state: TrackerState, val totalMs: Long, val now: Long) {
  val remainingMs: Long get() = state.limitMs - totalMs
  val overLimit: Boolean get() = totalMs >= state.limitMs
}

/** Entry point for every change: mutate the store, then bring widget, notification and alarms in line. */
object Tracker {
  const val ACTION_TOGGLE = "dev.abhay.alignertrackr.TOGGLE"
  const val ACTION_STOP = "dev.abhay.alignertrackr.STOP"
  const val ACTION_LIMIT = "dev.abhay.alignertrackr.LIMIT"
  const val ACTION_MIDNIGHT = "dev.abhay.alignertrackr.MIDNIGHT"

  private const val CHANNEL_RUNNING = "running"
  private const val CHANNEL_ALERTS = "alerts"
  private const val NOTIF_RUNNING = 1
  private const val NOTIF_LIMIT = 2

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
    scheduleAlarms(context, today)
  }

  /** Converts a wall-clock moment to the elapsedRealtime base a Chronometer needs. */
  fun chronoBase(wallMillis: Long, now: Long): Long = SystemClock.elapsedRealtime() - (now - wallMillis)

  // --- Notifications ---------------------------------------------------------------------------

  private fun ensureChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_RUNNING, "Timer running", NotificationManager.IMPORTANCE_LOW).apply {
        description = "Shown while the aligners are out"
        setShowBadge(false)
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_ALERTS, "Daily limit", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Tells you when today's out-of-tray time reaches the limit"
      }
    )
  }

  private fun updateNotification(context: Context, today: Today) {
    val nm = NotificationManagerCompat.from(context)
    if (!today.state.isRunning) {
      nm.cancel(NOTIF_RUNNING)
      return
    }
    if (!nm.areNotificationsEnabled()) return
    ensureChannels(context)
    val text = if (today.overLimit) {
      "Over today's ${formatDuration(today.state.limitMs)} limit"
    } else {
      "Limit reached at ${clock(context, today.now + today.remainingMs)} if you keep them out"
    }
    val notification = NotificationCompat.Builder(context, CHANNEL_RUNNING)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle("Aligners out")
      .setContentText(text)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
      .setUsesChronometer(true)
      .setShowWhen(true)
      .setWhen(today.now - today.totalMs) // chronometer shows today's total, not just this session
      .setContentIntent(openApp(context))
      .addAction(0, "Aligners in", broadcast(context, ACTION_STOP, 10))
      .build()
    try {
      nm.notify(NOTIF_RUNNING, notification)
    } catch (_: SecurityException) {
      // Notification permission was revoked; the widget still works.
    }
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
      .build()
    try {
      nm.notify(NOTIF_LIMIT, notification)
    } catch (_: SecurityException) {
    }
  }

  fun clearLimitAlert(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_LIMIT)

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
      Tracker.ACTION_LIMIT -> {
        Tracker.onLimitAlarm(context)
        Tracker.sync(context)
      }
      // Midnight, boot (elapsedRealtime restarts, so chronometer bases are stale), clock or zone changes.
      else -> Tracker.sync(context)
    }
  }
}
