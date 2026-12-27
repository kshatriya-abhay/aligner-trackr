@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler

/** The README's Installing section: the download, and how it gets onto a watch. */
private const val WATCH_APP_URL = "$SOURCE_URL#installing"

/** Says the watch is paired, or tells that there's a watch app and where to get it. */
@Composable
fun WatchSection(paired: Boolean) {
  val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
  if (paired) {
    ListItem(
      modifier = Modifier.clip(MaterialTheme.shapes.large),
      colors = colors,
      content = { Text("Wear OS companion paired") },
    )
    return
  }
  var offer by remember { mutableStateOf(false) }
  ListItem(
    onClick = { offer = true },
    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
    colors = colors,
  ) { Text("Get the Wear OS companion") }
  if (offer) {
    val uris = LocalUriHandler.current
    AlertDialog(
      onDismissRequest = { offer = false },
      title = { Text("Aligner Trackr on your watch") },
      text = { Text("See the time left and start or stop the timer from a Wear OS watch. It's a separate download on GitHub. Once it's installed, open it on the watch to pair.") },
      confirmButton = { TextButton(onClick = { offer = false; uris.openUri(WATCH_APP_URL) }) { Text("Open GitHub") } },
      dismissButton = { TextButton(onClick = { offer = false }) { Text("Not now") } },
    )
  }
}
