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
import androidx.compose.material.icons.filled.Add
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

/**
 * Every removal, newest first, under the day it started on: tap one to fix it. Tracked days without
 * any are listed too, as each day's + adds one that wasn't timed.
 */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
  var editing by remember { mutableStateOf<Session?>(null) }
  var adding by remember { mutableStateOf<LocalDate?>(null) }

  val zone = ZoneId.systemDefault()
  val now = remember(state, editing, adding) { System.currentTimeMillis() }
  val today = DayMath.dayOf(now, zone)
  val all = state.allSessions()
  val days = remember(state, today) {
    val byDay = all.sortedByDescending { it.start }.groupBy { DayMath.dayOf(it.start, zone) }
    val first = listOfNotNull(byDay.keys.minOrNull(), state.trackingSince, today).min()
    generateSequence(today) { it.minusDays(1) }.takeWhile { !it.isBefore(first) }.map { it to byDay[it].orEmpty() }.toList()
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
      days.forEach { (day, sessions) ->
        item(key = "day-$day") { DayHeader(dayLabel(day, today), formatDuration(DayMath.totalOn(day, all, now, zone))) { adding = day } }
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
      others = all - s,
    )
  }
  adding?.let { day ->
    SessionDialog(
      initial = null,
      now = now,
      onDismiss = { adding = null },
      onSave = { new -> if (new.end == null) store.start(new.start) else store.add(new); Tracker.sync(context); adding = null },
      onDelete = null,
      others = all,
      canStillBeOut = day == today && !state.isRunning,
      day = day.takeIf { it != today },
      title = "Add a removal\n${dayLabel(day, today)}",
    )
  }
}

/** The day's name, the time out that day (counting only what falls inside it), and a + to add to it. */
@Composable
private fun DayHeader(label: String, total: String, onAdd: () -> Unit) {
  Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
    Text("$total out", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    IconButton(onClick = onAdd) {
      Icon(Icons.Filled.Add, contentDescription = "Add a removal, $label", tint = MaterialTheme.colorScheme.primary)
    }
  }
}

private fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
  today -> "Today"
  today.minusDays(1) -> "Yesterday"
  else -> day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"))
}
