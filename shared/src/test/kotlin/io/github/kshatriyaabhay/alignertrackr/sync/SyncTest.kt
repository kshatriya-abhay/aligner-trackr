package io.github.kshatriyaabhay.alignertrackr.sync

import io.github.kshatriyaabhay.alignertrackr.data.Session
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SyncTest {
  private val zone = ZoneId.of("Asia/Kolkata")
  private val midnight = LocalDate.of(2026, 12, 27).atStartOfDay(zone).toInstant().toEpochMilli()
  private fun t(h: Int, m: Int) = midnight + (h * 60 + m) * 60_000L
  private val now = t(22, 0)
  private fun out(h: Int, m: Int) = Press("o$h$m", true, t(h, m))
  private fun put(h: Int, m: Int) = Press("i$h$m", false, t(h, m))
  private fun s(h1: Int, m1: Int, h2: Int, m2: Int) = Session(t(h1, m1), t(h2, m2))
  private val none = Removals(emptyList(), null)

  @Test fun watchAlone() {
    assertEquals(Removals(emptyList(), t(9, 0)), none.with(listOf(out(9, 0)), now))
    assertEquals(Removals(listOf(s(9, 0, 9, 20)), null), none.with(listOf(out(9, 0), put(9, 20)), now))
  }

  @Test fun watchEndsWhatThePhoneStarted() {
    assertEquals(Removals(listOf(s(9, 0, 9, 20)), null), Removals(emptyList(), t(9, 0)).with(listOf(put(9, 20)), now))
  }

  @Test fun bothStoppedTheSameOneTheEarlierCounts() {
    assertEquals(Removals(listOf(s(9, 0, 9, 20)), null), Removals(listOf(s(9, 0, 9, 45)), null).with(listOf(put(9, 20)), now))
    assertEquals(Removals(listOf(s(9, 0, 9, 20)), null), Removals(listOf(s(9, 0, 9, 20)), null).with(listOf(put(9, 45)), now))
  }

  @Test fun overlappingBecomeOne() {
    val phone = Removals(listOf(s(9, 5, 9, 25)), null)
    assertEquals(Removals(listOf(s(9, 0, 9, 25)), null), phone.with(listOf(out(9, 0), put(9, 30)), now))
    // The phone's later removal keeps its own start when the watch's ended in between.
    val later = Removals(listOf(s(10, 0, 10, 30)), null)
    assertEquals(Removals(listOf(s(9, 0, 9, 20), s(10, 0, 10, 30)), null), later.with(listOf(out(9, 0), put(9, 20)), now))
  }

  @Test fun aLateStopCantEndANewerRemoval() {
    val phone = Removals(listOf(s(9, 0, 9, 30)), t(12, 0))
    assertEquals(phone, phone.with(listOf(put(9, 40)), now))
    assertEquals(Removals(listOf(s(9, 0, 9, 10)), t(12, 0)), phone.with(listOf(put(9, 10)), now))
  }

  @Test fun startedOnBothIsOneRunningRemoval() {
    assertEquals(Removals(emptyList(), t(9, 0)), Removals(emptyList(), t(9, 3)).with(listOf(out(9, 0)), now))
    assertEquals(Removals(emptyList(), t(9, 0)), Removals(emptyList(), t(9, 0)).with(listOf(out(9, 3)), now))
  }

  @Test fun earlierDaysAndNeighboursAreUntouched() {
    val odd = listOf(s(1, 0, 2, 0), s(1, 30, 3, 0), Session(t(4, 0), t(4, 0))) // overlapping, from an old version; and empty
    val r = Removals(odd, null).with(listOf(out(9, 0), put(9, 10)), now)
    assertEquals(odd + s(9, 0, 9, 10), r.done)
    // One that begins the moment another ends stays separate.
    val touching = Removals(listOf(s(9, 0, 9, 10), s(9, 10, 9, 20)), null)
    assertEquals(touching.done + s(9, 30, 9, 40), touching.with(listOf(out(9, 30), put(9, 40)), now).done)
    assertEquals(touching, touching.with(listOf(put(9, 10)), now))
  }

  @Test fun aFastWatchClockIsHeldToNow() {
    assertEquals(Removals(emptyList(), now), none.with(listOf(Press("a", true, now + 5000)), now))
  }

  @Test fun messagesComeBack() {
    val p = PhoneState(120, true, 30, t(9, 30), Removals(listOf(s(8, 0, 8, 20), s(8, 30, 8, 31)), t(9, 0)), listOf("a", "b"), "h")
    assertEquals(p, PhoneState.decode(p.encode()))
    val empty = PhoneState(90, false, 5, null, none, emptyList(), "")
    assertEquals(empty, PhoneState.decode(empty.encode()))
    val w = WatchLog("h", listOf(out(9, 0), put(9, 20)))
    assertEquals(w, WatchLog.decode(w.encode()))
    assertEquals(w.copy(snoozedTo = 5), WatchLog.decode(w.copy(snoozedTo = 5).encode()))
    assertEquals(WatchLog("h", emptyList()), WatchLog.decode(WatchLog("h", emptyList()).encode()))
    listOf(null, "", "x", "2|h|", "1|h", "1|h|a").forEach { assertEquals(null, WatchLog.decode(it)) }
    listOf(null, "", "9" + p.encode().drop(1), p.encode().substringBeforeLast('|')).forEach { assertEquals(null, PhoneState.decode(it)) }
  }

  @Test fun theWatchsDay() {
    val phone = PhoneState(120, true, 30, t(9, 45), Removals(listOf(s(8, 0, 8, 20)), t(9, 0)), emptyList(), "h")
    val running = WatchDay.of(phone, emptyList(), t(9, 10), zone)
    assertEquals(30 * 60_000L, running.totalMs)
    assertEquals(90 * 60_000L, running.remainingMs)
    assertEquals(t(9, 45), running.alarmAt) // moved on the phone
    val stopped = WatchDay.of(phone, listOf(put(9, 5)), t(9, 10), zone)
    assertEquals(null, stopped.runningSince)
    assertEquals(null, stopped.alarmAt)
    assertEquals(25 * 60_000L, stopped.totalMs)
    val again = WatchDay.of(phone, listOf(put(9, 5), out(9, 8)), t(9, 10), zone)
    assertEquals(t(9, 38), again.alarmAt)
    // Past midnight only the new day counts.
    assertEquals(10 * 60_000L, WatchDay.of(phone, listOf(put(9, 5), out(23, 50)), t(24, 10), zone).totalMs)
  }
}
