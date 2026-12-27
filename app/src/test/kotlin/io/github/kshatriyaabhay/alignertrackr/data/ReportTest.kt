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

  @Test fun wearTimeIsTheDayMinusTimeOut() {
    val d = Report.summarize("A", sessions, limit, now, zone, 7).days
    assertEquals(90 * min, d[0].outMs)
    assertEquals(24 * 60 * min - 90 * min, d[0].wornMs)
    assertEquals(d[0].wornMs, d[0].possibleMs)
    assertEquals(true, d[0].goalMet)
    assertEquals(24 * 60 * min - 150 * min, d[1].wornMs)
    assertEquals(false, d[1].goalMet)
    // Today at 10:00 with 20 minutes out: 9h40m worn so far, 23h40m if they stay in. Not judged yet.
    assertEquals(9 * 60 * min + 40 * min, d[2].wornMs)
    assertEquals(23 * 60 * min + 40 * min, d[2].possibleMs)
    assertNull(d[2].goalMet)
  }

  @Test fun summaryExcludesToday() {
    val s = Report.summarize("  Alex Doe  ", sessions, limit, now, zone, 7)
    assertEquals("Alex Doe", s.patient)
    assertEquals(22 * 60 * min, s.goalMs)
    assertEquals(22 * 60 * min, s.averageWornMs) // 24h minus the average of 1h30m and 2h30m out
    assertEquals(1, s.daysMet)
    assertEquals(2, s.fullDays)
  }

  @Test fun aDayWhenClocksChangeHasItsRealLength() {
    val berlin = ZoneId.of("Europe/Berlin")
    val day = LocalDate.of(2026, 10, 25) // 25 hours long
    val start = day.atStartOfDay(berlin).toInstant().toEpochMilli()
    val d = Report.summarize("A", listOf(Session(start + 3_600_000, start + 2 * 3_600_000)), limit, start + 3 * Report.DAY_MS, berlin, 7).days.first()
    assertEquals(24 * 60 * min, d.wornMs)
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

  @Test fun aPagePerSetWithItsOwnAverage() {
    val from = today.minusDays(2)
    val plan = SetPlan(5, today.minusDays(1), listOf(1, 7, 7)) // set 5: yesterday; 6: from today; 7: later
    val pages = Report.bySet("A", sessions, limit, now, zone, plan, from, from)
    assertEquals(listOf("Before set 5", "Set 5", "Set 6"), pages.map { it.title })
    assertEquals(listOf(listOf(from), listOf(today.minusDays(1)), listOf(today)), pages.map { p -> p.summary.days.map { it.date } })
    assertEquals(24 * 60 * min - 90 * min, pages[0].summary.averageWornMs)
    assertEquals(24 * 60 * min - 150 * min, pages[1].summary.averageWornMs)
    assertNull(pages[2].summary.averageWornMs) // only today so far
    assertEquals(listOf("Set 6"), Report.bySet("A", sessions, limit, now, zone, plan, from, from, onlyCurrent = true).map { it.title })
  }

  @Test fun daysAfterTheLastSetKeepAPage() {
    val from = today.minusDays(2)
    val pages = Report.bySet("A", sessions, limit, now, zone, SetPlan(3, from.minusDays(10), listOf(5, 6)), from, from)
    assertEquals(listOf("Set 4", "After set 4"), pages.map { it.title }) // set 3 ended before tracking
    assertEquals(listOf(today.minusDays(1), today), pages[1].summary.days.map { it.date })
  }

  @Test fun overallAveragesDaysNotSets() {
    val from = today.minusDays(4)
    // Set 1: 3 full days (0, 0 and 90 min out). Set 2: yesterday (150 min out, missed) and today.
    val pages = Report.bySet("A", sessions, limit, now, zone, SetPlan(1, from, listOf(3, 7)), from, from)
    val all = Report.overall(pages)
    assertEquals(24 * 60 * min - 240 * min / 4, all.averageWornMs)
    assertEquals(3 to 4, all.daysMet to all.fullDays)
    assertEquals(listOf(0, 1), pages.map { it.summary.daysMissed })
    assertEquals(5, all.days.size)
  }
}
