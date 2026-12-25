package io.github.kshatriyaabhay.alignertrackr.data

/**
 * One-time hints about features that are easy to miss. Quiet on purpose: a small inline card
 * next to the feature, never a popup or an overlay, one at a time, and none after one is dismissed
 * until the app is opened again. Using a feature retires its hint too.
 */
enum class Hint(val text: String) {
  WHATS_NEW("New: a put-back alarm, your start date, and detailed stats."),
  ADD_MISSED("Forgot to time one? Tap + to add it."),
  EDIT_ROW("Tap a removal to edit or delete it."),
  SHARE_REPORT("Share a wear report with your orthodontist from Detailed stats."),
}

/** Which hint to show now, if any: the first one that applies and hasn't been seen. */
fun nextHint(seen: Set<String>, updatedFromOne: Boolean, hasRemovalToday: Boolean, hasFullDay: Boolean): Hint? =
  Hint.entries.firstOrNull { hint ->
    hint.name !in seen && when (hint) {
      Hint.WHATS_NEW -> updatedFromOne
      Hint.ADD_MISSED -> true
      Hint.EDIT_ROW -> hasRemovalToday
      Hint.SHARE_REPORT -> hasFullDay
    }
  }
