package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReportTest {
  private val zone = ZoneId.of("Asia/Kolkata")
  private val today = LocalDate.of(2026, 12, 16)
  private fun at(d: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(d, LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()
  private val min = 60_000L
  private val limit = 120 * min

  private val sessions = listOf(
    Session(at(today.minusDays(2), 8), at(today.minusDays(2), 8, 40)), // 40m out
    Session(at(today.minusDays(2), 13), at(today.minusDays(2), 13, 50)), // +50m = 1h30m out
    Session(at(today.minusDays(1), 9), at(today.minusDays(1), 11, 30)), // 2h30m out: over limit
    Session(at(today, 8), at(today, 8, 20)),
  )
  private val now = at(today, 10)

  @Test fun startsAtFirstTrackedDay() {
    val s = Report.summarize("A", sessions, limit, now, zone, 7)
    assertEquals(listOf(today.minusDays(2), today.minusDays(1), today), s.days.map { it.date })
  }

  @Test fun outIsTheDaysTotal() {
    val d = Report.summarize("A", sessions, limit, now, zone, 7).days
    assertEquals(90 * min, d[0].outMs)
    assertEquals(true, d[0].withinLimit)
    assertEquals(150 * min, d[1].outMs)
    assertEquals(false, d[1].withinLimit)
    // Today: 20 minutes out so far; not judged yet.
    assertEquals(20 * min, d[2].outMs)
    assertNull(d[2].withinLimit)
  }

  @Test fun summaryExcludesToday() {
    val s = Report.summarize("  Alex Doe  ", sessions, limit, now, zone, 7)
    assertEquals("Alex Doe", s.patient)
    assertEquals(limit, s.limitMs)
    assertEquals(120 * min, s.averageOutMs) // (1h30m + 2h30m) / 2
    assertEquals(1, s.daysWithin)
    assertEquals(2, s.fullDays)
  }

  @Test fun startsAtTrackingStartNotJourneyStart() {
    val s = Report.summarize("A", sessions, limit, now, zone, 7, trackingSince = today.minusDays(1), journeySince = today.minusDays(40))
    assertEquals(listOf(today.minusDays(1), today), s.days.map { it.date })
    assertEquals(today.minusDays(1), s.trackingSince)
    assertEquals(today.minusDays(40), s.journeySince)
  }

  @Test fun trackingThatStartsTodayHasOnlyToday() {
    val s = Report.summarize("A", emptyList(), limit, now, zone, 14, trackingSince = today, journeySince = today.minusDays(10))
    assertEquals(listOf(today), s.days.map { it.date })
    assertEquals(0, s.fullDays)
  }

  @Test fun rangeLimitsDays() {
    assertEquals(2, Report.summarize("A", sessions, limit, now, zone, 2).days.size)
  }

  @Test fun noFullDaysYet() {
    val s = Report.summarize("A", listOf(Session(at(today, 8), at(today, 8, 5))), limit, now, zone, 7)
    assertNull(s.averageOutMs)
    assertEquals(0, s.fullDays)
  }

  @Test
  fun pagesFitOnOnePageWhenTheyCan() {
    assertEquals(listOf(14), Report.pageSizes(14, first = 15, later = 30))
    assertEquals(listOf(15), Report.pageSizes(15, first = 15, later = 30))
  }

  @Test
  fun pagesNeverLeaveOneRowAlone() {
    assertEquals(listOf(14, 2), Report.pageSizes(16, first = 15, later = 30))
    assertEquals(listOf(15, 15), Report.pageSizes(30, first = 15, later = 30))
    assertEquals(listOf(15, 30, 29, 2), Report.pageSizes(76, first = 15, later = 30))
  }
}
