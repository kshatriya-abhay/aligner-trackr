package io.github.kshatriyaabhay.alignertrackr.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * What goes into the shared wear report. Deliberately coarse: worn time per day (the day's length
 * minus time out) and a summary. It never carries individual removals or their durations.
 */
object Report {
  data class Day(
    val date: LocalDate,
    val wornMs: Long,
    /** Today: the day isn't over, so it's shown "so far" and left out of the summary. */
    val partial: Boolean,
    /** Null for a partial day. */
    val metGoal: Boolean?,
  )

  data class Summary(
    val patient: String,
    val days: List<Day>,
    val goalMs: Long,
    val averageWornMs: Long?,
    val daysMet: Int,
    val fullDays: Int,
    val generatedOn: LocalDate,
  )

  /**
   * The last [days] days up to and including today, but none before tracking began (the day of
   * the first recorded removal), so untracked days don't read as perfect ones.
   */
  fun summarize(patient: String, sessions: List<Session>, limitMs: Long, now: Long, zone: ZoneId, days: Int): Summary {
    val today = DayMath.dayOf(now, zone)
    val first = sessions.minOfOrNull { it.start }?.let { DayMath.dayOf(it, zone) } ?: today
    val from = maxOf(today.minusDays(days - 1L), first)
    val list = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { day ->
      val start = DayMath.dayStart(day, zone)
      val partial = day == today
      val end = if (partial) now else DayMath.dayStart(day.plusDays(1), zone)
      val out = DayMath.totalOn(day, sessions, now, zone)
      // Judge the goal by time out, so 23- and 25-hour DST days are treated fairly.
      Day(day, maxOf(end - start - out, 0L), partial, if (partial) null else out <= limitMs)
    }.toList()
    val full = list.filter { !it.partial }
    return Summary(
      patient = patient.trim(),
      days = list,
      goalMs = 24 * 3_600_000L - limitMs,
      averageWornMs = if (full.isEmpty()) null else full.sumOf { it.wornMs } / full.size,
      daysMet = full.count { it.metGoal == true },
      fullDays = full.size,
      generatedOn = today,
    )
  }
}
