package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HintsTest {
  @Test fun updatesSeeWhatsNewFirst() =
    assertEquals(Hint.WHATS_NEW, nextHint(emptySet(), updatedFromOne = true, hasRemovalToday = true, hasFullDay = true))

  @Test fun newInstallsStartWithAddingAMissedRemoval() =
    assertEquals(Hint.ADD_MISSED, nextHint(emptySet(), updatedFromOne = false, hasRemovalToday = false, hasFullDay = false))

  @Test fun editHintWaitsForARemoval() {
    val seen = setOf("ADD_MISSED")
    assertNull(nextHint(seen, updatedFromOne = false, hasRemovalToday = false, hasFullDay = false))
    assertEquals(Hint.EDIT_ROW, nextHint(seen, updatedFromOne = false, hasRemovalToday = true, hasFullDay = false))
  }

  @Test fun shareHintWaitsForAFullDay() {
    val seen = setOf("ADD_MISSED", "EDIT_ROW")
    assertNull(nextHint(seen, updatedFromOne = false, hasRemovalToday = true, hasFullDay = false))
    assertEquals(Hint.SHARE_REPORT, nextHint(seen, updatedFromOne = false, hasRemovalToday = true, hasFullDay = true))
  }

  @Test fun noneOnceAllSeen() =
    assertNull(nextHint(Hint.entries.map { it.name }.toSet(), updatedFromOne = true, hasRemovalToday = true, hasFullDay = true))
}
