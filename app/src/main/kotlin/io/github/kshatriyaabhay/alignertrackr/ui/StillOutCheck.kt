package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.Session
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import kotlinx.coroutines.delay
import java.util.Date

/**
 * Over any screen, once a removal has run unusually long (TrackerState.checkAt): asks if the
 * aligners are still out, and if not, when they went back in. Dismissed, it asks again the next
 * time the app comes to the front.
 */
@Composable
fun StillOutCheck(state: TrackerState) {
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var hidden by remember { mutableStateOf(false) }
  var fixing by remember { mutableStateOf(false) }
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      hidden = false
      while (true) {
        now = System.currentTimeMillis()
        delay(15_000)
      }
    }
  }
  val since = state.runningSince
  if (since == null) {
    fixing = false
    return
  }
  if (fixing) {
    SessionDialog(
      // A guess to correct: put back when the alarm would have said so.
      initial = Session(since, minOf(since + state.alarmMinutes * 60_000L, now)),
      now = now,
      onDismiss = { fixing = false },
      onSave = { fixing = false; TrackerStore(context).finish(it); Tracker.sync(context) },
      onDelete = null,
      others = state.sessions,
      title = "When did you put them back?",
    )
  } else if (!hidden && now >= (state.checkAt ?: Long.MAX_VALUE)) {
    AlertDialog(
      onDismissRequest = { hidden = true },
      title = { Text("Are your aligners still out?") },
      text = { Text("The timer has run for ${formatDuration(now - since)}, since ${android.text.format.DateFormat.getTimeFormat(context).format(Date(since))}.") },
      confirmButton = { TextButton(onClick = { fixing = true }) { Text("I put them back") } },
      dismissButton = { TextButton(onClick = { Tracker.stillOut(context) }) { Text("Still out") } },
    )
  }
}
