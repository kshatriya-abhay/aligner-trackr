package io.github.kshatriyaabhay.alignertrackr.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.text.format.DateUtils
import android.util.SizeF
import io.github.kshatriyaabhay.alignertrackr.data.AlignerSet
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import android.widget.RemoteViews
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.Today
import io.github.kshatriyaabhay.alignertrackr.Tracker

/**
 * Home screen widget. The two Chronometers tick on their own while the aligners are out, so the
 * widget only needs redrawing on toggles, at the limit, and at midnight.
 */
open class TimerWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    Tracker.sync(context)
  }

  companion object {
    fun updateAll(context: Context, today: Today) {
      val manager = AppWidgetManager.getInstance(context)
      val ids = listOf(TimerWidget::class.java, TimerPlusWidget::class.java)
        .flatMap { manager.getAppWidgetIds(ComponentName(context, it)).toList() }
      if (ids.isEmpty()) return
      manager.updateAppWidget(ids.toIntArray(), responsive(context, today))
    }

    /**
     * Android shows the largest of these sizes (in dp) that fits the widget, and switches as it's
     * resized. One row high: the compact timer. From two rows: the timer; with more room, and sets
     * set up, the next set too: a line under the timer when taller, a side panel when wider.
     * For scale, a 2×2 widget is about 170–200 dp wide and 225–260 tall, a row about 110–130.
     */
    private fun responsive(context: Context, today: Today): RemoteViews {
      val next = nextSet(today)
      val compact = R.layout.widget_timer_compact
      val compactWide = if (next != null) R.layout.widget_timer_compact_wide else compact
      val small = R.layout.widget_timer
      val tall = if (next != null) R.layout.widget_timer_tall else small
      val wide = if (next != null) R.layout.widget_timer_wide else small
      // A RemoteViews per size, even where the layout repeats: Android keeps each one's size on it.
      return RemoteViews(
        listOf(
          SizeF(110f, 50f) to compact,
          SizeF(240f, 50f) to compactWide,
          SizeF(110f, 150f) to small,
          SizeF(110f, 300f) to tall,
          SizeF(240f, 150f) to wide,
          SizeF(240f, 300f) to wide,
        ).associate { (size, layout) -> size to views(context, today, layout, next) },
      )
    }

    /** The next set's number and start, or null without sets or once the last has begun. */
    private fun nextSet(today: Today): AlignerSet? {
      val plan = today.state.sets ?: return null
      val i = plan.indexOn(DayMath.dayOf(today.now, ZoneId.systemDefault()))
      return plan.sets.getOrNull(i + 1)
    }

    /** How a Chronometer shows a duration (MM:SS, or H:MM:SS from an hour), for fixed text. */
    private fun elapsed(ms: Long): String = DateUtils.formatElapsedTime(maxOf(ms, 0L) / 1000)

    private fun views(context: Context, today: Today, layout: Int, next: AlignerSet?): RemoteViews {
      val v = RemoteViews(context.packageName, layout)
      if (next != null) {
        val date = next.start.format(DateTimeFormatter.ofPattern("MMM d"))
        if (layout == R.layout.widget_timer_tall) v.setTextViewText(R.id.widget_next, "Set ${next.number} · $date")
        if (layout == R.layout.widget_timer_wide || layout == R.layout.widget_timer_compact_wide) {
          v.setTextViewText(R.id.widget_next_date, date)
          v.setTextViewText(R.id.widget_next_set, "Set ${next.number}")
          v.setContentDescription(R.id.widget_next_box, "Set ${next.number} starts $date")
        }
      }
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

/** The same widget under another name in the picker: placed bigger, and previewed with the next set. */
class TimerPlusWidget : TimerWidget()
