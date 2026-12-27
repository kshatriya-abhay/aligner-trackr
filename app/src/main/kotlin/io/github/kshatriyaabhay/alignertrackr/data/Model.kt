package io.github.kshatriyaabhay.alignertrackr.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One stretch with the aligners out. Times are wall-clock epoch millis; [end] is null while running. */
data class Session(val start: Long, val end: Long?) {
  fun endOr(now: Long): Long = end ?: now
}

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

/** Time math kept free of Android so it can be unit-tested. Days run from local midnight to midnight. */
object DayMath {
  fun dayStart(day: LocalDate, zone: ZoneId): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

  fun dayOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

  /** Milliseconds out on [day], counting only the part of each session that falls inside it. */
  fun totalOn(day: LocalDate, sessions: List<Session>, now: Long, zone: ZoneId): Long {
    val from = dayStart(day, zone)
    val to = dayStart(day.plusDays(1), zone)
    return sessions.sumOf { s ->
      val start = maxOf(s.start, from)
      val end = minOf(s.endOr(now), to)
      if (end > start) end - start else 0L
    }
  }

  /** Sessions that touch [day], newest first. */
  fun sessionsOn(day: LocalDate, sessions: List<Session>, now: Long, zone: ZoneId): List<Session> {
    val from = dayStart(day, zone)
    val to = dayStart(day.plusDays(1), zone)
    return sessions.filter { it.start < to && it.endOr(now) > from }.sortedByDescending { it.start }
  }

  fun nextMidnight(now: Long, zone: ZoneId): Long = dayStart(dayOf(now, zone).plusDays(1), zone)

  /**
   * A time picked on a clock face, put on the right day. It starts on [base]'s day, moves to the
   * next day if it must come after [after] (an end after its start, across midnight), and moves
   * back a day if that puts it in the future (23:30 picked at 00:20 means last night).
   */
  private fun minute(ms: Long) = Math.floorDiv(ms, 60_000L)

  /**
   * The first of [others] that [s] overlaps, or null. Compared in whole minutes, as they're shown
   * and picked: one ending at 8:55:40 doesn't clash with one entered as starting at 8:55.
   */
  fun clash(s: Session, others: List<Session>, now: Long): Session? = others.firstOrNull {
    minute(it.start) < minute(s.endOr(now)) && minute(s.start) < minute(it.endOr(now))
  }

  /**
   * [s] without the seconds it may share with a neighbour that [clash] lets touch it. Null if that
   * leaves nothing of it.
   */
  fun trimmed(s: Session, others: List<Session>, now: Long): Session? {
    val start = others.mapNotNull { it.end }.filter { minute(it) == minute(s.start) }.fold(s.start, ::maxOf)
    val end = s.end?.let { e -> others.map { it.start }.filter { minute(it) == minute(e) && it > start }.fold(e, ::minOf) }
    return if (start < (end ?: (now + 1))) Session(start, end) else null
  }

  /** The next time the clock shows [hour]:[minute], after [now]: today, or else tomorrow. */
  fun nextAt(hour: Int, minute: Int, now: Long, zone: ZoneId): Long {
    var t = Instant.ofEpochMilli(now).atZone(zone).withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    if (t.toInstant().toEpochMilli() <= now) t = t.plusDays(1)
    return t.toInstant().toEpochMilli()
  }

  fun placeTime(base: Long, hour: Int, minute: Int, now: Long, zone: ZoneId, after: Long? = null): Long {
    var t = Instant.ofEpochMilli(base).atZone(zone).withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    if (after != null && t.toInstant().toEpochMilli() <= after) t = t.plusDays(1)
    if (t.toInstant().toEpochMilli() > now) t = t.minusDays(1)
    return t.toInstant().toEpochMilli()
  }
}

fun formatDuration(ms: Long, seconds: Boolean = false): String {
  val totalSec = maxOf(ms, 0L) / 1000
  val h = totalSec / 3600
  val m = (totalSec % 3600) / 60
  val s = totalSec % 60
  return when {
    seconds -> "%d:%02d:%02d".format(h, m, s)
    h > 0 && m == 0L -> "${h}h"
    h > 0 -> "${h}h ${m}m"
    else -> "${m}m"
  }
}
