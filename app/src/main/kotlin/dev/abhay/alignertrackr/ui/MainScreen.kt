@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.abhay.alignertrackr.ui

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.abhay.alignertrackr.R
import dev.abhay.alignertrackr.Tracker
import dev.abhay.alignertrackr.data.DayMath
import dev.abhay.alignertrackr.data.Session
import dev.abhay.alignertrackr.data.TrackerState
import dev.abhay.alignertrackr.data.TrackerStore
import dev.abhay.alignertrackr.data.formatDuration
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

@Composable
fun MainScreen() {
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())

  // Ticks every second while running, and every 30 s otherwise so the day rolls over at midnight.
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(state.isRunning) {
    while (true) {
      now = System.currentTimeMillis()
      delay(if (state.isRunning) 1_000 - now % 1_000 else 30_000)
    }
  }

  val zone = ZoneId.systemDefault()
  val today = DayMath.dayOf(now, zone)
  val all = state.allSessions()
  val total = DayMath.totalOn(today, all, now, zone)
  val todaySessions = DayMath.sessionsOn(today, all, now, zone)

  var editing by remember { mutableStateOf<Session?>(null) }
  var adding by remember { mutableStateOf(false) }

  val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    topBar = {
      LargeFlexibleTopAppBar(
        title = { Text("Aligner Trackr") },
        subtitle = { Text(today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM"))) },
        scrollBehavior = scroll,
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = 16.dp,
        end = 16.dp,
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding() + 24.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      item { TimerHero(state, total, now) }
      item {
        Spacer(Modifier.height(16.dp))
        TimerToggle(state.isRunning) { Tracker.toggle(context) }
        Spacer(Modifier.height(28.dp))
      }

      item { SectionHeader("Today", action = { AddButton { adding = true } }) }
      if (todaySessions.isEmpty()) {
        item { EmptyRow("No removals yet today") }
      }
      itemsIndexed(todaySessions, key = { _, s -> s.start }) { i, s ->
        SessionRow(s, now, position(i, todaySessions.size)) { editing = s }
      }

      item {
        Spacer(Modifier.height(24.dp))
        SectionHeader("Last 7 days")
        WeekChart(all, now, zone, state.limitMs)
        Spacer(Modifier.height(24.dp))
        SectionHeader("Daily limit")
        LimitSetting(state.limitMinutes) { store.setLimitMinutes(it); Tracker.sync(context) }
        WidgetPrompt()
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
  if (adding) {
    SessionDialog(
      initial = null,
      now = now,
      onDismiss = { adding = false },
      onSave = { new -> store.add(new); Tracker.sync(context); adding = false },
      onDelete = null,
    )
  }
}

@Composable
private fun TimerHero(state: TrackerState, total: Long, now: Long) {
  val over = total >= state.limitMs
  val progress by animateFloatAsState(
    targetValue = (total.toFloat() / state.limitMs).coerceIn(0f, 1f),
    animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
  )
  val color by animateColorAsState(
    if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    MaterialTheme.motionScheme.defaultEffectsSpec(),
  )
  // The ring only waves while the aligners are out: motion means "the clock is running".
  val amplitude by animateFloatAsState(if (state.isRunning) 1f else 0f, MaterialTheme.motionScheme.slowEffectsSpec())

  Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
    CircularWavyProgressIndicator(
      progress = { progress },
      modifier = Modifier.size(280.dp),
      color = color,
      trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
      stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }, cap = androidx.compose.ui.graphics.StrokeCap.Round),
      trackStroke = androidx.compose.ui.graphics.drawscope.Stroke(width = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }, cap = androidx.compose.ui.graphics.StrokeCap.Round),
      amplitude = { amplitude },
      wavelength = 36.dp,
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        if (state.isRunning) "Out now" else "Out today",
        style = MaterialTheme.typography.titleMediumEmphasized,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        formatDuration(total, seconds = true),
        style = MaterialTheme.typography.displayLargeEmphasized.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.SemiBold,
        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { contentDescription = "${formatDuration(total)} out today" },
      )
      val left = state.limitMs - total
      Text(
        if (left >= 0) "${formatDuration(left)} left of ${formatDuration(state.limitMs)}"
        else "${formatDuration(-left)} over ${formatDuration(state.limitMs)}",
        style = MaterialTheme.typography.bodyLarge,
        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (state.runningSince != null) {
        Spacer(Modifier.height(4.dp))
        Text(
          "since ${clock(state.runningSince)}",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** Large shape-morphing toggle: pill when idle, squarer when running (checked). */
@Composable
private fun TimerToggle(running: Boolean, onToggle: () -> Unit) {
  ToggleButton(
    checked = running,
    onCheckedChange = { onToggle() },
    modifier = Modifier.fillMaxWidth().height(96.dp),
    // Pill when idle, rounded square while running: the shape itself says which state you're in.
    shapes = ToggleButtonShapes(
      shape = RoundedCornerShape(48.dp),
      pressedShape = RoundedCornerShape(20.dp),
      checkedShape = RoundedCornerShape(28.dp),
    ),
    colors = ToggleButtonDefaults.colors(
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
      checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ),
  ) {
    Icon(
      if (running) painterResource(R.drawable.ic_stop) else painterResource(R.drawable.ic_play),
      contentDescription = null,
      modifier = Modifier.size(32.dp),
    )
    Spacer(Modifier.width(12.dp))
    Text(
      if (running) "Put aligners in" else "Take aligners out",
      style = MaterialTheme.typography.headlineSmallEmphasized,
    )
  }
}

@Composable
private fun SectionHeader(title: String, action: (@Composable () -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      title,
      style = MaterialTheme.typography.titleLargeEmphasized,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.weight(1f),
    )
    action?.invoke()
  }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
  FilledTonalIconButton(onClick = onClick, shapes = androidx.compose.material3.IconButtonDefaults.shapes()) {
    Icon(Icons.Filled.Add, contentDescription = "Add a removal")
  }
}

@Composable
private fun EmptyRow(text: String) {
  Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Text(
      text,
      Modifier.fillMaxWidth().padding(20.dp),
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Segmented list: outer corners large, inner corners small, as in M3 Expressive lists. */
private fun position(index: Int, count: Int): RoundedCornerShape {
  val big = 24.dp
  val small = 6.dp
  return RoundedCornerShape(
    topStart = if (index == 0) big else small,
    topEnd = if (index == 0) big else small,
    bottomStart = if (index == count - 1) big else small,
    bottomEnd = if (index == count - 1) big else small,
  )
}

@Composable
private fun SessionRow(s: Session, now: Long, shape: RoundedCornerShape, onClick: () -> Unit) {
  val running = s.end == null
  Surface(onClick = onClick, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
    ListItem(
      colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
      leadingContent = {
        Box(
          Modifier
            .size(40.dp)
            .clip(if (running) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape())
            .background(if (running) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            if (running) painterResource(R.drawable.ic_play) else painterResource(R.drawable.ic_tooth),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (running) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      },
      headlineContent = { Text(if (running) "${clock(s.start)} – now" else "${clock(s.start)} – ${clock(s.end!!)}") },
      trailingContent = {
        Text(
          formatDuration(s.endOr(now) - s.start),
          style = MaterialTheme.typography.titleMedium,
        )
      },
    )
  }
}

@Composable
private fun WeekChart(sessions: List<Session>, now: Long, zone: ZoneId, limitMs: Long) {
  val today = DayMath.dayOf(now, zone)
  val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
  val totals = days.map { DayMath.totalOn(it, sessions, now, zone) }
  val max = maxOf(limitMs, totals.maxOrNull() ?: 0L).toFloat()

  Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(
      Modifier.fillMaxWidth().height(180.dp).padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      days.zip(totals).forEach { (day, total) ->
        DayBar(day, total, total / max, total >= limitMs, day == today, Modifier.weight(1f))
      }
    }
  }
}

@Composable
private fun DayBar(day: LocalDate, total: Long, fraction: Float, over: Boolean, isToday: Boolean, modifier: Modifier) {
  val animated by animateFloatAsState(fraction.coerceIn(0.02f, 1f), MaterialTheme.motionScheme.slowSpatialSpec())
  Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(
      if (total > 0) formatDuration(total).replace(" ", "") else "–",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
    Spacer(Modifier.height(4.dp))
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
      Box(
        Modifier
          .fillMaxWidth()
          .fillMaxHeight(animated)
          .clip(RoundedCornerShape(12.dp))
          .background(
            when {
              over -> MaterialTheme.colorScheme.error
              isToday -> MaterialTheme.colorScheme.primary
              else -> MaterialTheme.colorScheme.secondary
            },
          ),
      )
    }
    Spacer(Modifier.height(6.dp))
    Text(
      day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
      style = if (isToday) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
      color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun LimitSetting(minutes: Int, onChange: (Int) -> Unit) {
  Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(formatDuration(minutes * 60_000L), style = MaterialTheme.typography.headlineMediumEmphasized)
        Text(
          "out of the tray per day",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FilledTonalIconButton(
        onClick = { onChange(minutes - 15) },
        enabled = minutes > 15,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
      ) { Text("−", style = MaterialTheme.typography.titleLarge) }
      Spacer(Modifier.width(8.dp))
      FilledTonalIconButton(
        onClick = { onChange(minutes + 15) },
        enabled = minutes < 360,
        shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
      ) { Icon(Icons.Filled.Add, contentDescription = "Raise limit by 15 minutes") }
    }
  }
}

/** Offers to pin the widget when the launcher supports it (Pixel Launcher does). */
@Composable
private fun WidgetPrompt() {
  val context = LocalContext.current
  val manager = remember { android.appwidget.AppWidgetManager.getInstance(context) }
  if (!manager.isRequestPinAppWidgetSupported) return
  Spacer(Modifier.height(24.dp))
  androidx.compose.material3.FilledTonalButton(
    onClick = {
      manager.requestPinAppWidget(
        android.content.ComponentName(context, dev.abhay.alignertrackr.widget.TimerWidget::class.java),
        null,
        null,
      )
    },
    modifier = Modifier.fillMaxWidth().height(56.dp),
    shapes = androidx.compose.material3.ButtonDefaults.shapes(),
  ) {
    Text("Add widget to home screen", style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
private fun clock(millis: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(Date(millis))
