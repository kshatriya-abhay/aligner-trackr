package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DayMathTest {
  private val zone = ZoneId.of("America/New_York")
  private val day = LocalDate.of(2026, 12, 16)
  private fun at(d: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(d, java.time.LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
  private val min = 60_000L

  @Test fun sumsSessionsWithinDay() {
    val sessions = listOf(Session(at(day, 8), at(day, 8, 30)), Session(at(day, 12), at(day, 12, 45)))
    assertEquals(75 * min, DayMath.totalOn(day, sessions, at(day, 20), zone))
  }

  @Test fun runningSessionCountsUpToNow() {
    val sessions = listOf(Session(at(day, 9), null))
    assertEquals(20 * min, DayMath.totalOn(day, sessions, at(day, 9, 20), zone))
  }

  @Test fun sessionAcrossMidnightIsSplitBetweenDays() {
    val prev = day.minusDays(1)
    val sessions = listOf(Session(at(prev, 23, 30), at(day, 0, 20)))
    assertEquals(30 * min, DayMath.totalOn(prev, sessions, at(day, 12), zone))
    assertEquals(20 * min, DayMath.totalOn(day, sessions, at(day, 12), zone))
  }

  @Test fun runningSessionResetsAtMidnight() {
    val prev = day.minusDays(1)
    val sessions = listOf(Session(at(prev, 23, 0), null))
    assertEquals(10 * min, DayMath.totalOn(day, sessions, at(day, 0, 10), zone))
  }

  @Test fun pickedStartInTheFutureMeansLastNight() {
    // At 00:20, a removal typed in as starting at 23:30 began yesterday.
    assertEquals(at(day.minusDays(1), 23, 30), DayMath.placeTime(at(day, 0, 5), 23, 30, at(day, 0, 20), zone))
  }

  @Test fun pickedEndBeforeTheStartMeansAfterMidnight() {
    val start = at(day.minusDays(1), 23, 30)
    assertEquals(at(day, 0, 15), DayMath.placeTime(at(day.minusDays(1), 23, 45), 0, 15, at(day, 9), zone, after = start))
  }

  @Test fun pickedTimesStayOnTheirDayOtherwise() {
    assertEquals(at(day, 8), DayMath.placeTime(at(day, 9), 8, 0, at(day, 12), zone))
    assertEquals(at(day, 10), DayMath.placeTime(at(day, 9, 30), 10, 0, at(day, 12), zone, after = at(day, 9)))
  }

  @Test fun dstDayIsHandled() {
    val dst = LocalDate.of(2026, 3, 8) // 23-hour day in New York
    val sessions = listOf(Session(at(dst, 1, 30), at(dst, 3, 30)))
    assertEquals(60 * min, DayMath.totalOn(dst, sessions, at(dst, 12), zone))
    assertEquals(at(dst.plusDays(1), 0), DayMath.nextMidnight(at(dst, 12), zone))
  }

  @Test fun sessionsOnListsNewestFirst() {
    val a = Session(at(day, 8), at(day, 9))
    val b = Session(at(day, 13), null)
    val other = Session(at(day.minusDays(2), 8), at(day.minusDays(2), 9))
    assertEquals(listOf(b, a), DayMath.sessionsOn(day, listOf(other, a, b), at(day, 14), zone))
  }

  @Test fun encodeDecodeRoundTrip() {
    val list = listOf(Session(1L, 2L), Session(30L, 400L))
    assertEquals(list, TrackerStore.decode(TrackerStore.encode(list)))
    assertEquals(emptyList<Session>(), TrackerStore.decode(""))
  }

  @Test fun formatsDurations() {
    assertEquals("1h 5m", formatDuration(65 * min))
    assertEquals("45m", formatDuration(45 * min))
    assertEquals("2h", formatDuration(120 * min))
    assertEquals("1:05:09", formatDuration(65 * min + 9_000, seconds = true))
  }

  @Test
  fun nextAtIsLaterTodayOrTomorrow() {
    val zone = java.time.ZoneId.of("Asia/Kolkata")
    val now = java.time.LocalDate.of(2026, 12, 27).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
    val later = DayMath.nextAt(11, 5, now, zone)
    assertEquals(35 * 60_000L, later - now)
    val earlier = DayMath.nextAt(10, 0, now, zone)
    assertEquals((24 * 60 - 30) * 60_000L, earlier - now)
  }

  @Test fun overlapsAreFoundButTouchingIsFine() {
    val m = 60_000L
    val other = Session(100 * m + 10_000, 120 * m + 40_000)
    val now = 500 * m
    assertEquals(other, DayMath.clash(Session(110 * m, 130 * m), listOf(other), now))
    assertEquals(other, DayMath.clash(Session(90 * m, 200 * m), listOf(other), now))
    assertEquals(other, DayMath.clash(Session(90 * m, null), listOf(other), now)) // still out, across it
    assertEquals(null, DayMath.clash(Session(120 * m, 130 * m), listOf(other), now))
    assertEquals(null, DayMath.clash(Session(90 * m, 100 * m), listOf(other), now))
    val running = Session(400 * m, null)
    assertEquals(running, DayMath.clash(Session(390 * m, 410 * m), listOf(running), now))
    // Entered as starting at the minute the other ended: the shared seconds go.
    assertEquals(Session(120 * m + 40_000, 130 * m), DayMath.trimmed(Session(120 * m, 130 * m), listOf(other), now))
    assertEquals(Session(90 * m, 100 * m + 10_000), DayMath.trimmed(Session(90 * m, 100 * m + 30_000), listOf(other), now))
  }

  @Test fun asksAboutALongRemovalAnHourPastTheLimit() {
    val h = 3_600_000L
    val state = TrackerState(emptyList(), 10 * h, 120)
    assertEquals(13 * h, state.checkAt)
    assertEquals(15 * h, state.copy(limitMinutes = 240).checkAt)
    assertEquals(13 * h, state.copy(limitMinutes = 30).checkAt)
    assertEquals(17 * h, state.copy(stillOutAt = 14 * h).checkAt)
    assertEquals(13 * h, state.copy(stillOutAt = 5 * h).checkAt) // from an earlier removal
    assertEquals(null, state.copy(runningSince = null).checkAt)
  }
}
