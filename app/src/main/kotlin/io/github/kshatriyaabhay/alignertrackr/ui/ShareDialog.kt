@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/** Asks for the patient's name (required) and which of [ranges] to cover, then hands back both. */
@Composable
fun ShareDialog(initialName: String, ranges: List<String>, initialRange: Int, onDismiss: () -> Unit, onShare: (name: String, range: Int) -> Unit) {
  var name by remember { mutableStateOf(initialName) }
  var range by remember { mutableIntStateOf(initialRange) }
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { if (initialName.isEmpty()) focus.requestFocus() }
  val valid = name.isNotBlank()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Share wear report") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
          "Wear time per day. Individual removals aren't included.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Patient name") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
          modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        // Connected button group to pick the period.
        if (ranges.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
          ranges.forEachIndexed { i, label ->
            ToggleButton(
              checked = range == i,
              onCheckedChange = { range = i },
              modifier = Modifier.weight(1f),
              shapes = when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                ranges.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
              },
            ) { Text(label) }
          }
        }
      }
    },
    confirmButton = { TextButton(enabled = valid, onClick = { onShare(name.trim(), range) }) { Text("Share PDF") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}
