package io.github.kshatriyaabhay.alignertrackr.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.text.format.DateUtils
import android.widget.RemoteViews
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.Today
import io.github.kshatriyaabhay.alignertrackr.Tracker

/**
 * Home screen widget. The two Chronometers tick on their own while the aligners are out, so the
 * widget only needs redrawing on toggles, at the limit, and at midnight.
 */
class TimerWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    Tracker.sync(context)
  }

  companion object {
    fun updateAll(context: Context, today: Today) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = manager.getAppWidgetIds(ComponentName(context, TimerWidget::class.java))
      if (ids.isEmpty()) return
      manager.updateAppWidget(ids, views(context, today))
    }

    /** How a Chronometer shows a duration (MM:SS, or H:MM:SS from an hour), for fixed text. */
    private fun elapsed(ms: Long): String = DateUtils.formatElapsedTime(maxOf(ms, 0L) / 1000)

    private fun views(context: Context, today: Today): RemoteViews {
      val v = RemoteViews(context.packageName, R.layout.widget_timer)
      val running = today.state.isRunning
      val now = today.now

      v.setInt(
        R.id.widget_root,
        "setBackgroundResource",
        when {
          today.overLimit -> R.drawable.widget_bg_over
          running -> R.drawable.widget_bg_running
          else -> R.drawable.widget_bg_idle
        },
      )
      v.setTextViewText(R.id.widget_status, if (running) "Aligners out" else "Aligners in")

      // Total out today: counts up while running.
      v.setChronometer(R.id.widget_total, Tracker.chronoBase(now - today.totalMs, now), null, running)

      if (today.overLimit) {
        // Time over the limit: counts up from the moment the limit was crossed.
        v.setChronometerCountDown(R.id.widget_remaining, false)
        v.setChronometer(R.id.widget_remaining, Tracker.chronoBase(now + today.remainingMs, now), "%s over limit", running)
      } else {
        // Time left: counts down toward the limit while running.
        v.setChronometerCountDown(R.id.widget_remaining, true)
        v.setChronometer(R.id.widget_remaining, Tracker.chronoBase(now + today.remainingMs, now), "%s left", running)
      }

      if (!running) {
        // A stopped Chronometer works out its text from the time it's drawn, and the launcher
        // redraws widgets on its own (after the phone sits idle, say), so the numbers would drift
        // by however long it has been. When nothing is counting, show fixed text instead.
        v.setTextViewText(R.id.widget_total, elapsed(today.totalMs))
        v.setTextViewText(
          R.id.widget_remaining,
          if (today.overLimit) "${elapsed(-today.remainingMs)} over limit" else "${elapsed(today.remainingMs)} left",
        )
      }

      v.setTextViewText(R.id.widget_button, if (running) "Put in" else "Take out")
      v.setImageViewResource(R.id.widget_button_icon, if (running) R.drawable.ic_stop else R.drawable.ic_play)
      v.setOnClickPendingIntent(R.id.widget_button_row, Tracker.broadcast(context, Tracker.ACTION_TOGGLE, 30))
      v.setOnClickPendingIntent(R.id.widget_info, Tracker.openApp(context))
      return v
    }
  }
}
