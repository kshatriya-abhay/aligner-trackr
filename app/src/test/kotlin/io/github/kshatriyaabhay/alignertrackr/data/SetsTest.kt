package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SetsTest {
  private val jan1 = LocalDate.of(2027, 1, 1)
  private val plan = SetPlan.of(number = 5, start = jan1, each = 7, more = 2) // sets 5, 6, 7

  @Test fun setsAreNumberedAndBackToBack() {
    val s = plan.sets
    assertEquals(listOf(5, 6, 7), s.map { it.number })
    assertEquals(LocalDate.of(2027, 1, 7), s[0].end)
    assertEquals(LocalDate.of(2027, 1, 8), s[1].start)
    assertEquals(LocalDate.of(2027, 1, 21), s[2].end)
  }

  @Test fun findsTheSetForADay() {
    assertEquals(-1, plan.indexOn(jan1.minusDays(1)))
    assertEquals(0, plan.indexOn(jan1))
    assertEquals(1, plan.indexOn(LocalDate.of(2027, 1, 8)))
    assertEquals(3, plan.indexOn(LocalDate.of(2027, 1, 22)))
  }

  @Test fun endingASetLaterMovesTheRest() {
    val p = plan.withEnd(0, LocalDate.of(2027, 1, 10))!!
    assertEquals(10, p.sets[0].days)
    assertEquals(LocalDate.of(2027, 1, 11), p.sets[1].start)
    assertEquals(7, p.sets[1].days)
  }

  @Test fun startingASetEarlierShortensTheOneBefore() {
    val p = plan.withStart(1, LocalDate.of(2027, 1, 5))!!
    assertEquals(4, p.sets[0].days)
    assertEquals(LocalDate.of(2027, 1, 12), p.sets[2].start)
  }

  @Test fun movingTheFirstStartMovesEverything() {
    val p = plan.withStart(0, jan1.plusDays(3))!!
    assertEquals(listOf(7, 7, 7), p.days)
    assertEquals(LocalDate.of(2027, 1, 24), p.sets[2].end)
  }

  @Test fun noSetCanBeEmpty() {
    assertNull(plan.withStart(1, jan1))
    assertNull(plan.withEnd(0, jan1.minusDays(1)))
    assertEquals(1, plan.withEnd(0, jan1)!!.sets[0].days)
  }

  @Test fun addsAndRemovesAtTheEnd() {
    assertEquals(listOf(7, 7, 7, 10, 10), plan.plusSets(2, 10).days)
    assertEquals(listOf(7, 7), plan.withoutLast()!!.days)
    assertNull(SetPlan.of(1, jan1, 7, 0).withoutLast())
  }

  @Test fun roundTrips() {
    assertEquals(plan, SetPlan.decode(plan.encode()))
    assertNull(SetPlan.decode("garbage"))
    assertNull(SetPlan.decode(null))
  }

  @Test
  fun nextChangeIsTheNextSetStartAtTheReminderTime() {
    val zone = java.time.ZoneId.of("Asia/Kolkata")
    val plan = SetPlan(4, LocalDate.of(2026, 12, 20), listOf(14, 14, 14))
    val at = { d: LocalDate, h: Int, m: Int -> d.atTime(h, m).atZone(zone).toInstant().toEpochMilli() }
    // Mid set 4: set 5 on Jan 3 at 9:00.
    assertEquals(5 to at(LocalDate.of(2027, 1, 3), 9, 0), plan.nextChange(540, at(LocalDate.of(2026, 12, 27), 10, 0), zone)?.let { it.first.number to it.second })
    // Change day, before 9: still today's.
    assertEquals(5, plan.nextChange(540, at(LocalDate.of(2027, 1, 3), 8, 59), zone)?.first?.number)
    // Change day, after 9: the one after.
    assertEquals(6, plan.nextChange(540, at(LocalDate.of(2027, 1, 3), 9, 1), zone)?.first?.number)
    // Before the plan starts: its first set.
    assertEquals(4, plan.nextChange(540, at(LocalDate.of(2026, 12, 1), 9, 0), zone)?.first?.number)
    // After the last set started: none.
    assertNull(plan.nextChange(540, at(LocalDate.of(2027, 1, 18), 0, 0), zone))
  }
}
