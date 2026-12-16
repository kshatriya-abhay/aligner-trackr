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

  @Test fun wornIsDayLengthMinusOut() {
    val d = Report.summarize("A", sessions, limit, now, zone, 7).days
    assertEquals(24 * 60 * min - 90 * min, d[0].wornMs)
    assertEquals(true, d[0].metGoal)
    assertEquals(24 * 60 * min - 150 * min, d[1].wornMs)
    assertEquals(false, d[1].metGoal)
    // Today: 10 hours elapsed, 20 minutes out; not judged yet.
    assertEquals(10 * 60 * min - 20 * min, d[2].wornMs)
    assertNull(d[2].metGoal)
  }

  @Test fun summaryExcludesToday() {
    val s = Report.summarize("  Alex Doe  ", sessions, limit, now, zone, 7)
    assertEquals("Alex Doe", s.patient)
    assertEquals(22 * 60 * min, s.goalMs)
    assertEquals(22 * 60 * min, s.averageWornMs) // (22h30m + 21h30m) / 2
    assertEquals(1, s.daysMet)
    assertEquals(2, s.fullDays)
  }

  @Test fun rangeLimitsDays() {
    assertEquals(2, Report.summarize("A", sessions, limit, now, zone, 2).days.size)
  }

  @Test fun noFullDaysYet() {
    val s = Report.summarize("A", listOf(Session(at(today, 8), at(today, 8, 5))), limit, now, zone, 7)
    assertNull(s.averageWornMs)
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
