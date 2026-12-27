package io.github.kshatriyaabhay.alignertrackr.wear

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
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import io.github.kshatriyaabhay.alignertrackr.sync.WatchDay
import java.time.ZoneId

/** The timer outside the app: the icon and time on the watch face, and the alerts. The watch gives its own, phone near or not. */
object Alerts {
  const val ACTION_STOP = "io.github.kshatriyaabhay.alignertrackr.wear.STOP"
  const val ACTION_SNOOZE = "io.github.kshatriyaabhay.alignertrackr.wear.SNOOZE"
  const val ACTION_PUT_BACK = "io.github.kshatriyaabhay.alignertrackr.wear.PUT_BACK"
  const val ACTION_LIMIT = "io.github.kshatriyaabhay.alignertrackr.wear.LIMIT"
  const val ACTION_MIDNIGHT = "io.github.kshatriyaabhay.alignertrackr.wear.MIDNIGHT"
  const val SNOOZE_MINUTES = 10

  private const val CHANNEL_RUNNING = "timer"
  private const val CHANNEL_ALERTS = "alerts"
  private const val NOTIF_RUNNING = 1
  private const val NOTIF_PUT_BACK = 2
  private const val NOTIF_LIMIT = 3

  /** Brings the ongoing activity and the alarms in line with the timer. */
  fun refresh(context: Context) {
    val day = Watch.day(context) ?: return
    ongoing(context, day)
    val alarm = Watch.alarmAt(context, day)
    // Put back in, put off or changed, on either device: what was said no longer holds.
    val nm = NotificationManagerCompat.from(context)
    if (day.runningSince == null || alarm == null || alarm > day.now) nm.cancel(NOTIF_PUT_BACK)
    if (day.runningSince == null || !day.over) nm.cancel(NOTIF_LIMIT)

    schedule(context, ACTION_PUT_BACK, 11, alarm.takeIf { day.runningSince != null })
    schedule(context, ACTION_LIMIT, 12, (day.now + day.remainingMs).takeIf { day.runningSince != null })
    schedule(context, ACTION_MIDNIGHT, 13, (DayMath.nextMidnight(day.now, ZoneId.systemDefault()) + 1_000).takeIf { day.runningSince != null })
  }

  private fun ongoing(context: Context, day: WatchDay) {
    val nm = NotificationManagerCompat.from(context)
    if (day.runningSince == null) {
      nm.cancel(NOTIF_RUNNING)
      return
    }
    channels(context)
    val open = openApp(context)
    val label = if (day.over) "Time exceeded" else "Time left today"
    val builder = NotificationCompat.Builder(context, CHANNEL_RUNNING)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle("Aligners out")
      .setContentText(label)
      .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setLocalOnly(true)
      .setContentIntent(open)
    // Ticks by itself: down to the limit, then up from when it was crossed.
    val limitAt = SystemClock.elapsedRealtime() + day.remainingMs
    val time = if (day.over) Status.StopwatchPart(limitAt) else Status.TimerPart(limitAt)
    OngoingActivity.Builder(context, NOTIF_RUNNING, builder)
      .setStaticIcon(R.drawable.ic_tooth)
      .setTouchIntent(open)
      .setTitle("Aligners out")
      .setStatus(Status.Builder().addTemplate(if (day.over) "#time# over" else "#time# left").addPart("time", time).build())
      .build()
      .apply(context)
    notify(context, NOTIF_RUNNING, builder)
  }

  /** The put-back alarm or the daily limit. */
  internal fun alert(context: Context, action: String) {
    val day = Watch.day(context) ?: return
    val since = day.runningSince ?: return
    val due = if (action == ACTION_LIMIT) day.over else (Watch.alarmAt(context, day) ?: return) <= day.now + 1_000
    if (!due) return
    channels(context)
    val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
      .setSmallIcon(R.drawable.ic_tooth)
      .setContentTitle(if (action == ACTION_LIMIT) "Daily limit reached" else "Time to put your aligners back in")
      .setContentText("They've been out ${formatDuration(day.now - since)}.")
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setLocalOnly(true)
      .setAutoCancel(true)
      .setContentIntent(openApp(context))
      .addAction(R.drawable.ic_stop, "Aligners in", broadcast(context, ACTION_STOP, 14))
    if (action == ACTION_PUT_BACK) builder.addAction(0, "$SNOOZE_MINUTES more mins", broadcast(context, ACTION_SNOOZE, 15))
    notify(context, if (action == ACTION_LIMIT) NOTIF_LIMIT else NOTIF_PUT_BACK, builder)
  }

  private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
    try {
      NotificationManagerCompat.from(context).notify(id, builder.build())
    } catch (_: SecurityException) { // not allowed: the app still works, without them
    }
  }

  private fun channels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "Timer running", NotificationManager.IMPORTANCE_LOW))
    nm.createNotificationChannel(
      NotificationChannel(CHANNEL_ALERTS, "Put-back alarm and daily limit", NotificationManager.IMPORTANCE_HIGH).apply {
        enableVibration(true)
        vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
      },
    )
  }

  /** Sets the alarm for [action], or cancels it when [at] is null or past. */
  private fun schedule(context: Context, action: String, code: Int, at: Long?) {
    val am = context.getSystemService(AlarmManager::class.java)
    val intent = broadcast(context, action, code)
    when {
      at == null || at <= System.currentTimeMillis() -> am.cancel(intent)
      android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms() -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
      else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
    }
  }

  private fun broadcast(context: Context, action: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
    context, code, Intent(context, WatchReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
  )

  private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
  )
}

/** Alarms, notification buttons, and system events that make the ongoing activity stale. */
class WatchReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val now = System.currentTimeMillis()
    when (val action = intent.action) {
      Alerts.ACTION_STOP -> Watch.press(context, out = false)
      Alerts.ACTION_SNOOZE -> Watch.snooze(context, now + Alerts.SNOOZE_MINUTES * 60_000L)
      Alerts.ACTION_PUT_BACK, Alerts.ACTION_LIMIT -> {
        Alerts.refresh(context)
        Alerts.alert(context, action)
      }
      else -> Alerts.refresh(context)
    }
  }
}
