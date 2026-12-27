@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Session
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Every removal, newest first, under the day it started on. Tap one to fix it. */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
  var editing by remember { mutableStateOf<Session?>(null) }

  val zone = ZoneId.systemDefault()
  val now = remember(state) { System.currentTimeMillis() }
  val today = DayMath.dayOf(now, zone)
  val all = state.allSessions()
  val days = remember(state) {
    all.sortedByDescending { it.start }.groupBy { DayMath.dayOf(it.start, zone) }.toList()
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("All removals") },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    LazyColumn(
      Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      if (days.isEmpty()) {
        item {
          Text(
            "No removals yet",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
          )
        }
      }
      days.forEach { (day, sessions) ->
        item(key = "day-$day") { DayHeader(dayLabel(day, today), formatDuration(DayMath.totalOn(day, all, now, zone))) }
        itemsIndexed(sessions, key = { _, s -> s.start }) { i, s ->
          SessionRow(s, now, i, sessions.size) { editing = s }
        }
      }
    }
  }

  editing?.let { s ->
    SessionDialog(
      initial = s,
      now = now,
      onDismiss = { editing = null },
      onSave = { new -> store.replace(s, new); Tracker.sync(context); editing = null },
      onDelete = { store.replace(s, null); Tracker.sync(context); editing = null },
    )
  }
}

/** The day's name, and the time out that day (counting only what falls inside it). */
@Composable
private fun DayHeader(label: String, total: String) {
  Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
    Text("$total out", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

private fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
  today -> "Today"
  today.minusDays(1) -> "Yesterday"
  else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"))
}
