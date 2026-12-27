@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import io.github.kshatriyaabhay.alignertrackr.R

/** Marks the Sets tab as visited, in the store's hints-seen set: until then it wears a badge. */
const val SETS_TAB_SEEN = "SETS_TAB"

/** The three tabs, Time, Sets and Settings, in an M3 Expressive short navigation bar. */
@Composable
fun Tabs(tab: String, onTab: (String) -> Unit, setsNew: Boolean, content: @Composable (String) -> Unit) {
  Scaffold(
    bottomBar = {
      ShortNavigationBar {
        Item("time", "Time", painterResource(R.drawable.ic_timer), tab, onTab)
        Item("sets", "Sets", painterResource(R.drawable.ic_layers), tab, onTab, badge = setsNew && tab != "sets")
        Item("settings", "Settings", rememberVectorPainter(Icons.Filled.Settings), tab, onTab)
      }
    },
  ) { padding ->
    // The bar takes the navigation bar's inset, so each tab's own Scaffold doesn't add it again.
    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
      AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { content(it) }
    }
  }
}

@Composable
private fun Item(
  id: String,
  label: String,
  icon: Painter,
  tab: String,
  onTab: (String) -> Unit,
  badge: Boolean = false,
) {
  ShortNavigationBarItem(
    selected = tab == id,
    onClick = { onTab(id) },
    icon = {
      if (badge) BadgedBox(badge = { Badge() }) { Icon(icon, contentDescription = null) } else Icon(icon, contentDescription = null)
    },
    label = { Text(label) },
  )
}
