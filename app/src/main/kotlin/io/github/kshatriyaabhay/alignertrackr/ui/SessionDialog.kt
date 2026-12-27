@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Session
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Fix a mistake: move a session's start or end, delete it, or (with [initial] null) log one you
 * forgot to time. A running session only has a start to move. With [canStillBeOut], a new one can
 * be left without an end: the aligners are still out, so saving it starts the timer from its start.
 * It can't be saved while it overlaps one of [others]. A new one goes on [day], if given (a past day).
 */
@Composable
fun SessionDialog(
  initial: Session?,
  now: Long,
  onDismiss: () -> Unit,
  onSave: (Session) -> Unit,
  onDelete: (() -> Unit)?,
  others: List<Session>,
  canStillBeOut: Boolean = false,
  day: LocalDate? = null,
  title: String = if (initial == null) "Add a removal" else "Edit removal",
) {
  val zone = ZoneId.systemDefault()
  val noon = day?.atTime(12, 0)?.atZone(zone)?.toInstant()?.toEpochMilli()
  var stillOut by remember { mutableStateOf(false) }
  val running = (initial != null && initial.end == null) || stillOut
  var start by remember { mutableLongStateOf(initial?.start ?: noon ?: (now - 15 * 60_000L)) }
  var end by remember { mutableLongStateOf(initial?.end ?: noon?.plus(30 * 60_000L) ?: now) }
  var picking by remember { mutableStateOf<String?>(null) }

  val inOrder = start <= now && (running || (end > start && end <= now))
  val entered = Session(start, if (running) null else end)
  val clash = if (inOrder) DayMath.clash(entered, others, now) else null
  val toSave = if (inOrder && clash == null) DayMath.trimmed(entered, others, now) else null
  val valid = toSave != null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeRow("Taken out", clock(start)) { picking = "start" }
        if (canStillBeOut) {
          Row(
            Modifier.fillMaxWidth().toggleable(value = stillOut, role = Role.Switch, onValueChange = { stillOut = it }),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Still out", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = stillOut, onCheckedChange = null)
          }
        }
        if (!running) TimeRow("Put back in", clock(end)) { picking = "end" }
        Text(
          if (valid && stillOut) "Out ${formatDuration(now - start)} so far. Saving starts the timer."
          else if (valid) "Duration ${formatDuration((if (running) now else end) - start)}"
          else if (clash != null) "Overlaps ${clock(clash.start)} – ${clash.end?.let { clock(it) } ?: "now"}. Change the times, or edit that removal."
          else "The end must be after the start, and neither can be in the future.",
          color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    },
    confirmButton = {
      TextButton(enabled = valid, onClick = { toSave?.let(onSave) }) { Text("Save") }
    },
    dismissButton = {
      Row {
        if (onDelete != null) {
          TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )

  picking?.let { which ->
    val current = if (which == "start") start else end
    TimeDialog(
      initial = current,
      onDismiss = { picking = null },
      onPick = { h, m ->
        val picked = DayMath.placeTime(current, h, m, now, zone, after = if (which == "end") start else null)
        if (which == "start") {
          // On an earlier day the end is only a guess until it's picked: it moves along.
          if (day != null) end = minOf(picked + (end - start), now)
          start = picked
        } else {
          end = picked
        }
        picking = null
      },
    )
  }
}

@Composable
private fun TimeRow(label: String, time: String, onClick: () -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
      Text(time, style = MaterialTheme.typography.titleMedium)
    }
  }
}

@Composable
internal fun TimeDialog(initial: Long, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
  val zoned = Instant.ofEpochMilli(initial).atZone(ZoneId.systemDefault())
  val state = rememberTimePickerState(
    initialHour = zoned.hour,
    initialMinute = zoned.minute,
    is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current),
  )
  AlertDialog(
    onDismissRequest = onDismiss,
    text = { TimePicker(state) },
    confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text("OK") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun clock(millis: Long): String =
  android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(java.util.Date(millis))
