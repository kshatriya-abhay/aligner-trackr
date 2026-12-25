package io.github.kshatriyaabhay.alignertrackr.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * What goes into the shared wear report. Deliberately coarse: the total time out per day and a
 * summary. It never carries individual removals or their durations.
 */
object Report {
  data class Day(
    val date: LocalDate,
    /** Total time the aligners were out that day. */
    val outMs: Long,
    /** Today: the day isn't over, so it's shown "so far" and left out of the summary. */
    val partial: Boolean,
    /** Null for a partial day. */
    val withinLimit: Boolean?,
  )

  data class Summary(
    val patient: String,
    val days: List<Day>,
    val limitMs: Long,
    val averageOutMs: Long?,
    val daysWithin: Int,
    val fullDays: Int,
    val generatedOn: LocalDate,
    /** The first day the app tracked; earlier days aren't recorded. */
    val trackingSince: LocalDate,
    /** When the patient started wearing aligners, if known: [trackingSince] or earlier. */
    val journeySince: LocalDate?,
  )

  /**
   * The last [days] days up to and including today, but none before [trackingSince] (or, without
   * one, the day of the first recorded removal), so untracked days don't read as perfect ones.
   */
  fun summarize(
    patient: String,
    sessions: List<Session>,
    limitMs: Long,
    now: Long,
    zone: ZoneId,
    days: Int,
    trackingSince: LocalDate? = null,
    journeySince: LocalDate? = null,
  ): Summary {
    val today = DayMath.dayOf(now, zone)
    // A future start has no days yet: the list is empty (the app doesn't offer a report then).
    val first = trackingSince ?: sessions.minOfOrNull { it.start }?.let { DayMath.dayOf(it, zone) }?.coerceAtMost(today) ?: today
    val from = maxOf(today.minusDays(days - 1L), first)
    val list = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map { day ->
      val partial = day == today
      val out = DayMath.totalOn(day, sessions, now, zone)
      Day(day, out, partial, if (partial) null else out <= limitMs)
    }.toList()
    val full = list.filter { !it.partial }
    return Summary(
      patient = patient.trim(),
      days = list,
      limitMs = limitMs,
      averageOutMs = if (full.isEmpty()) null else full.sumOf { it.outMs } / full.size,
      daysWithin = full.count { it.withinLimit == true },
      fullDays = full.size,
      generatedOn = today,
      trackingSince = first,
      journeySince = journeySince?.coerceAtMost(first),
    )
  }

  /**
   * How many of [rows] table rows go on each page, when the first page has room for [first] and
   * later ones for [later]. Never leaves a single row alone on the last page: one more moves over
   * with it.
   */
  fun pageSizes(rows: Int, first: Int, later: Int): List<Int> {
    require(first >= 2 && later >= 2)
    if (rows <= first) return listOf(rows)
    val sizes = mutableListOf(first)
    var left = rows - first
    while (left > 0) {
      val take = minOf(left, later)
      sizes += take
      left -= take
    }
    if (sizes.last() == 1) {
      sizes[sizes.lastIndex - 1] -= 1
      sizes[sizes.lastIndex] += 1
    }
    return sizes
  }
}
