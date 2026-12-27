package io.github.kshatriyaabhay.alignertrackr.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * What goes into the shared wear report and the stats screen. Deliberately coarse: the wear time
 * per day and a summary. It never carries individual removals or their durations.
 */
object Report {
  data class Day(
    val date: LocalDate,
    /** Total time the aligners were out that day. */
    val outMs: Long,
    /** Time worn: the day's length (so far, for today) minus the time out. */
    val wornMs: Long,
    /** The most the day can reach: [wornMs] for a past day; for today, worn if they stay in until midnight. */
    val possibleMs: Long,
    /** Today: the day isn't over, so it's shown "so far" and left out of the summary. */
    val partial: Boolean,
    /** Whether the time out stayed within the limit (the wear goal was met). Null for a partial day. */
    val goalMet: Boolean?,
  )

  data class Summary(
    val patient: String,
    val days: List<Day>,
    val limitMs: Long,
    /** Daily wear goal: 24 hours minus the limit. */
    val goalMs: Long,
    val averageWornMs: Long?,
    val daysMet: Int,
    val fullDays: Int,
    val generatedOn: LocalDate,
    /** The first day the app tracked; earlier days aren't recorded. */
    val trackingSince: LocalDate,
    /** When the patient started wearing aligners, if known: [trackingSince] or earlier. */
    val journeySince: LocalDate?,
  ) {
    /** Full days below the goal. */
    val daysMissed: Int get() = fullDays - daysMet
  }

  const val DAY_MS = 24 * 3_600_000L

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
    return between(patient, sessions, limitMs, now, zone, maxOf(today.minusDays(days - 1L), first), today, first, journeySince)
  }

  /** One page of a report by set: a set, or the tracked days outside any set ([set] null). */
  data class SetPage(val title: String, val set: AlignerSet?, val summary: Summary)

  /**
   * The report split by aligner set, oldest first: each set's tracked days so far, with its own
   * average. Tracked days before the first set or after the last get a page of their own, so none
   * go missing. With [onlyCurrent], just the set worn today.
   */
  fun bySet(
    patient: String,
    sessions: List<Session>,
    limitMs: Long,
    now: Long,
    zone: ZoneId,
    plan: SetPlan,
    trackingSince: LocalDate?,
    journeySince: LocalDate?,
    onlyCurrent: Boolean = false,
  ): List<SetPage> {
    val today = DayMath.dayOf(now, zone)
    val first = trackingSince ?: sessions.minOfOrNull { it.start }?.let { DayMath.dayOf(it, zone) }?.coerceAtMost(today) ?: today
    fun page(title: String, set: AlignerSet?, from: LocalDate, to: LocalDate): SetPage? {
      val start = maxOf(from, first)
      val end = minOf(to, today)
      if (start.isAfter(end)) return null
      return SetPage(title, set, between(patient, sessions, limitMs, now, zone, start, end, first, journeySince))
    }
    val sets = plan.sets
    if (onlyCurrent) return listOfNotNull(sets.getOrNull(plan.indexOn(today))?.let { page("Set ${it.number}", it, it.start, it.end) })
    return listOfNotNull(page("Before set ${sets.first().number}", null, first, sets.first().start.minusDays(1))) +
      sets.mapNotNull { page("Set ${it.number}", it, it.start, it.end) } +
      listOfNotNull(page("After set ${sets.last().number}", null, sets.last().end.plusDays(1), today))
  }

  /** Every day of [pages] as one: the average is over days, so a longer set counts for more. */
  fun overall(pages: List<SetPage>): Summary {
    val days = pages.flatMap { it.summary.days }
    val full = days.filter { !it.partial }
    return pages.first().summary.copy(
      days = days,
      averageWornMs = if (full.isEmpty()) null else full.sumOf { it.wornMs } / full.size,
      daysMet = full.count { it.goalMet == true },
      fullDays = full.size,
    )
  }

  /** The days [from] through [to] (none after today), and their summary. */
  private fun between(
    patient: String,
    sessions: List<Session>,
    limitMs: Long,
    now: Long,
    zone: ZoneId,
    from: LocalDate,
    to: LocalDate,
    first: LocalDate,
    journeySince: LocalDate?,
  ): Summary {
    val today = DayMath.dayOf(now, zone)
    val list = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { day ->
      val partial = day == today
      val start = DayMath.dayStart(day, zone)
      // A day's real length: 23 or 25 hours where clocks change.
      val length = DayMath.dayStart(day.plusDays(1), zone) - start
      val out = DayMath.totalOn(day, sessions, now, zone)
      val worn = ((if (partial) now - start else length) - out).coerceAtLeast(0)
      Day(day, out, worn, (length - out).coerceAtLeast(0), partial, if (partial) null else out <= limitMs)
    }.toList()
    val full = list.filter { !it.partial }
    return Summary(
      patient = patient.trim(),
      days = list,
      limitMs = limitMs,
      goalMs = DAY_MS - limitMs,
      averageWornMs = if (full.isEmpty()) null else full.sumOf { it.wornMs } / full.size,
      daysMet = full.count { it.goalMet == true },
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
