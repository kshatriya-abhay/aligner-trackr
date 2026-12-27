package io.github.kshatriyaabhay.alignertrackr.data

import java.time.LocalDate

/** Where the user is in onboarding: not chosen yet, trying the app out, or tracking for real. */
enum class Mode { WELCOME, EXPLORE, TRACKING }

/** How often to export to the app's folder in Download. */
enum class AutoBackupEvery(val days: Int) {
  OFF(0), DAILY(1), WEEKLY(7);

  /** Whether a backup is due on [today], after the one on [last]. One dated ahead (the clock was changed) doesn't count. */
  fun isDue(last: LocalDate?, today: LocalDate): Boolean =
    this != OFF && (last == null || last.isAfter(today) || !today.isBefore(last.plusDays(days.toLong())))
}

data class TrackerState(
  val sessions: List<Session>, // completed sessions, oldest first
  val runningSince: Long?,
  val limitMinutes: Int,
  val mode: Mode = Mode.TRACKING,
  /** The first day that counts, in stats and reports: see TrackerStore.trackingSince. Null until tracking. */
  val trackingSince: LocalDate? = null,
  /** When the user started (or will start) wearing aligners. Null until tracking. */
  val journeySince: LocalDate? = null,
  /** The day the app began tracking for real; nothing before it was recorded. Null until tracking. */
  val begunOn: LocalDate? = null,
  /** Set a put-back alarm automatically each time the aligners come out. */
  val alarmOn: Boolean = true,
  /** How long after taking the aligners out the put-back alarm rings. */
  val alarmMinutes: Int = 30,
  /** When the current removal's put-back alarm rings (or rang), if it has one. */
  val alarmAt: Long? = null,
  /** The aligner sets, if set up. */
  val sets: SetPlan? = null,
  /** Remind on each set's first day, at [setReminderMinute] past midnight. */
  val setReminderOn: Boolean = false,
  val setReminderMinute: Int = 9 * 60,
  /** When the user last said the aligners are still out, if they were asked. */
  val stillOutAt: Long? = null,
  val autoBackup: AutoBackupEvery = AutoBackupEvery.OFF,
  /** The day of the last automatic backup that worked, and whether a later one failed. */
  val lastBackupOn: LocalDate? = null,
  val backupFailed: Boolean = false,
  /** The watch app has been in touch. */
  val watchPaired: Boolean = false,
) {
  val isRunning: Boolean get() = runningSince != null

  /**
   * When to ask whether a removal still running was forgotten: an hour past the daily limit, and
   * at least 3 hours in. Counted again from each "Still out" ([stillOutAt]). Null when not running.
   */
  val checkAt: Long? get() = runningSince?.let { maxOf(it, stillOutAt ?: 0L) + maxOf(3 * 3_600_000L, limitMs + 3_600_000L) }
  val limitMs: Long get() = limitMinutes * 60_000L

  fun allSessions(): List<Session> = if (runningSince != null) sessions + Session(runningSince, null) else sessions
}
