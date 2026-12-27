package io.github.kshatriyaabhay.alignertrackr.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** One aligner set: worn from [start] through [end], both inclusive. */
data class AlignerSet(val number: Int, val start: LocalDate, val end: LocalDate) {
  val days: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
}

/**
 * The sets, back to back: the first is numbered [firstNumber] and starts on [start], and each lasts
 * its entry in [days]. Storing lengths, not dates, is what keeps them free of gaps and overlaps:
 * moving one set's dates moves every later set with it.
 */
data class SetPlan(val firstNumber: Int, val start: LocalDate, val days: List<Int>) {
  init {
    require(firstNumber >= 1 && days.isNotEmpty() && days.all { it >= 1 })
  }

  val sets: List<AlignerSet> by lazy {
    var from = start
    days.mapIndexed { i, d -> AlignerSet(firstNumber + i, from, from.plusDays(d - 1L)).also { from = from.plusDays(d.toLong()) } }
  }

  /** The set worn on [day]: its index, -1 before the first starts, or [days].size after the last ends. */
  fun indexOn(day: LocalDate): Int = when {
    day.isBefore(start) -> -1
    else -> sets.indexOfFirst { !day.isAfter(it.end) }.let { if (it == -1) days.size else it }
  }

  /**
   * Set [i] starts on [day]. The set before it ends the day before (it must keep at least a day),
   * and the later ones move with it. For the first set, the whole plan moves. Null if impossible.
   */
  fun withStart(i: Int, day: LocalDate): SetPlan? {
    if (i == 0) return copy(start = day)
    val before = ChronoUnit.DAYS.between(sets[i - 1].start, day).toInt()
    if (before < 1) return null
    return copy(days = days.toMutableList().also { it[i - 1] = before })
  }

  /** Set [i] ends on [day] (inclusive); the later ones move with it. Null if before its start. */
  fun withEnd(i: Int, day: LocalDate): SetPlan? {
    val length = ChronoUnit.DAYS.between(sets[i].start, day).toInt() + 1
    if (length < 1) return null
    return copy(days = days.toMutableList().also { it[i] = length })
  }

  /**
   * The next set change at or after [now]: the first set (after the one being worn) whose start
   * day, at [minuteOfDay] past midnight, hasn't come yet. Null when no change is left.
   */
  fun nextChange(minuteOfDay: Int, now: Long, zone: ZoneId): Pair<AlignerSet, Long>? =
    sets.asSequence()
      .map { it to it.start.atStartOfDay(zone).plusMinutes(minuteOfDay.toLong()).toInstant().toEpochMilli() }
      .firstOrNull { (_, at) -> at > now }

  /** [count] more sets after the last, [each] days each. */
  fun plusSets(count: Int, each: Int): SetPlan = copy(days = days + List(count) { each })

  /** Without the last set; null if it was the only one. */
  fun withoutLast(): SetPlan? = if (days.size > 1) copy(days = days.dropLast(1)) else null

  fun encode(): String = "$firstNumber|${start.toEpochDay()}|${days.joinToString(",")}"

  companion object {
    fun decode(raw: String?): SetPlan? = runCatching {
      val (n, s, d) = raw!!.split('|')
      SetPlan(n.toInt(), LocalDate.ofEpochDay(s.toLong()), d.split(',').map { it.toInt() })
    }.getOrNull()

    /** Set [number] started on [start] and lasts [each] days, with [more] after it of the same length. */
    fun of(number: Int, start: LocalDate, each: Int, more: Int): SetPlan = SetPlan(number, start, List(more + 1) { each })
  }
}
