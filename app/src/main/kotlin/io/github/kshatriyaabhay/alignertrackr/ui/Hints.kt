@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.kshatriyaabhay.alignertrackr.data.Hint

/** The hint card: tonal, compact, with a small expressive shape and "Got it". */
@Composable
fun HintCard(hint: Hint, visible: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  val c = MaterialTheme.colorScheme
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
    exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
    modifier = modifier,
  ) {
    Surface(shape = MaterialTheme.shapes.large, color = c.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
      Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(MaterialShapes.Sunny.toShape()).background(c.secondary), contentAlignment = Alignment.Center) {
          Icon(Icons.Filled.Info, contentDescription = null, tint = c.onSecondary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(hint.text, style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer, modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("Got it") }
      }
    }
  }
}

/** Hint state for one visit to the main screen. */
class HintState(private val seen: () -> Set<String>, private val mark: (String) -> Unit) {
  var seenNow by mutableStateOf(seen())
    private set
  /** After a dismissal, no further hint this visit. */
  var restingUntilNextVisit by mutableStateOf(false)
    private set

  fun dismiss(hint: Hint) {
    mark(hint.name)
    seenNow = seen()
    restingUntilNextVisit = true
  }

  /** The feature was used: its hint is moot (no rest needed: nothing was shown to dismiss). */
  fun used(hint: Hint) {
    mark(hint.name)
    seenNow = seen()
  }
}

@Composable
fun rememberHintState(seen: () -> Set<String>, mark: (String) -> Unit) = remember { HintState(seen, mark) }
