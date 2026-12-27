package io.github.kshatriyaabhay.alignertrackr.sync

import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Session
import java.time.ZoneId

/** Where the two apps leave their data for each other: Data Layer items, each a string under [KEY]. */
object Paths {
  /** Phone to watch: a [PhoneState]. Written only once a watch app has shown up. */
  const val PHONE = "/phone"

  /** Watch to phone: a [WatchLog]. */
  const val WATCH = "/watch"
  const val KEY = "data"
}

/** Take out ([out]) or put in, pressed on the watch. The id makes sure the phone counts it once. */
data class Press(val id: String, val out: Boolean, val at: Long)

/** Finished removals, oldest first, and the start of the one going on. */
data class Removals(val done: List<Session>, val runningSince: Long?)

/**
 * Adds presses to removals. There's one set of aligners, so presses from both devices are read as
 * one timeline: taking out what's already out changes nothing, nor does putting in what's in.
 * Overlapping removals so become one, the earlier of two stops counts, and a late stop can't end a
 * removal that began after it.
 */
fun Removals.with(presses: List<Press>, now: Long): Removals {
  if (presses.isEmpty()) return this
  val from = presses.minOf { it.at }
  // What ended before the first press stays exactly as it is.
  val (settled, near) = done.partition { it.end!! < from || it.end <= it.start }
  data class Edge(val at: Long, val out: Boolean)
  val edges = near.flatMap { listOf(Edge(it.start, true), Edge(it.end!!, false)) } +
    listOfNotNull(runningSince?.let { Edge(it, true) }) +
    presses.map { Edge(minOf(it.at, now), it.out) } // a watch clock slightly ahead
  val merged = mutableListOf<Session>()
  var since: Long? = null
  for (e in edges.sortedWith(compareBy({ it.at }, { it.out }))) {
    val start = since
    if (e.out && start == null) {
      since = e.at
    } else if (!e.out && start != null) {
      if (e.at > start) merged += Session(start, e.at)
      since = null
    }
  }
  return Removals((settled + merged).sortedBy { it.start }, since)
}

/** What the watch needs of the phone: today's removals and the settings that count them. Never a name or older days. */
data class PhoneState(
  val limitMinutes: Int,
  val alarmOn: Boolean,
  val alarmMinutes: Int,
  /** When the running removal's put-back alarm rings, if it has one. */
  val alarmAt: Long?,
  val removals: Removals,
  /** The latest presses taken over from the watch, which can now forget them. */
  val applied: List<String>,
  /** The [WatchLog.hello] this answers, which also makes it new, so it's sent again to a reinstalled watch app. */
  val hello: String,
) {
  fun encode(): String = listOf(
    VERSION, limitMinutes, if (alarmOn) 1 else 0, alarmMinutes, alarmAt ?: "", removals.runningSince ?: "",
    removals.done.joinToString(";") { "${it.start}-${it.end}" }, applied.joinToString(","), hello,
  ).joinToString("|")

  companion object {
    private const val VERSION = 1

    /** Null for anything unreadable, or from a version with another format. */
    fun decode(text: String?): PhoneState? = runCatching {
      val f = text!!.split('|')
      require(f[0].toInt() == VERSION && f.size == 9)
      PhoneState(
        limitMinutes = f[1].toInt(),
        alarmOn = f[2] == "1",
        alarmMinutes = f[3].toInt(),
        alarmAt = f[4].ifEmpty { null }?.toLong(),
        removals = Removals(
          f[6].split(';').filter { it.isNotEmpty() }.map { s -> s.split('-').let { Session(it[0].toLong(), it[1].toLong()) } },
          f[5].ifEmpty { null }?.toLong(),
        ),
        applied = f[7].split(',').filter { it.isNotEmpty() },
        hello = f[8],
      )
    }.getOrNull()
  }
}

/**
 * The presses the phone hasn't confirmed. [hello] is new each time the watch app opens, so the phone
 * hears of it. [snoozedTo] is when the put-back alarm rings again, if it was last put off on the watch.
 */
data class WatchLog(val hello: String, val presses: List<Press>, val snoozedTo: Long? = null) {
  fun encode(): String = "$VERSION|$hello|" + presses.joinToString(";") { "${it.id},${if (it.out) "out" else "in"},${it.at}" } + "|${snoozedTo ?: ""}"

  companion object {
    private const val VERSION = 1

    fun decode(text: String?): WatchLog? = runCatching {
      val f = text!!.split('|')
      val (v, hello, presses) = f
      require(v.toInt() == VERSION)
      WatchLog(hello, presses.split(';').filter { it.isNotEmpty() }.map { p -> p.split(',').let { Press(it[0], it[1] == "out", it[2].toLong()) } }, f.getOrNull(3)?.ifEmpty { null }?.toLong())
    }.getOrNull()
  }
}

/** Today as the watch shows it: the phone's last word, plus the watch's own presses since. */
data class WatchDay(val runningSince: Long?, val totalMs: Long, val limitMs: Long, val alarmAt: Long?, val now: Long) {
  val remainingMs: Long get() = limitMs - totalMs
  val over: Boolean get() = totalMs >= limitMs

  companion object {
    fun of(phone: PhoneState, pending: List<Press>, now: Long, zone: ZoneId): WatchDay {
      val r = phone.removals.with(pending, now)
      val all = r.done + listOfNotNull(r.runningSince?.let { Session(it, null) })
      return WatchDay(
        runningSince = r.runningSince,
        totalMs = DayMath.totalOn(DayMath.dayOf(now, zone), all, now, zone),
        limitMs = phone.limitMinutes * 60_000L,
        alarmAt = when {
          r.runningSince == null -> null
          r.runningSince == phone.removals.runningSince -> phone.alarmAt // changed or cancelled there, maybe
          phone.alarmOn -> r.runningSince + phone.alarmMinutes * 60_000L
          else -> null
        },
        now = now,
      )
    }
  }
}
