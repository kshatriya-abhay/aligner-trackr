package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TrackingSinceTest {
  private val begun = LocalDate.of(2026, 12, 25)

  @Test fun notTrackingYet() = assertNull(TrackerStore.trackingSince(null, null))

  @Test fun earlierJourneyCountsFromWhenTheAppBegan() =
    assertEquals(begun, TrackerStore.trackingSince(begun, begun.minusDays(40)))

  @Test fun futureJourneyCountsFromItsStart() =
    assertEquals(begun.plusDays(3), TrackerStore.trackingSince(begun, begun.plusDays(3)))

  @Test fun startSameDay() = assertEquals(begun, TrackerStore.trackingSince(begun, begun))
}
