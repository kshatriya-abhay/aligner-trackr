@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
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
import androidx.compose.material3.ButtonGroupDefaults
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
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Hint
import io.github.kshatriyaabhay.alignertrackr.data.Mode
import io.github.kshatriyaabhay.alignertrackr.data.nextHint
import io.github.kshatriyaabhay.alignertrackr.data.Session
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date

@Composable
fun MainScreen(onAbout: () -> Unit) {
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
  var sharing by remember { mutableStateOf(false) }

  // One-time feature hints: at most one, in place, and only once onboarding is done.
  val hints = rememberHintState(store::hintsSeen, store::markHintSeen)
  val hint = if (hints.restingUntilNextVisit || state.mode == Mode.WELCOME) null else nextHint(
    seen = hints.seenNow,
    updatedFromOne = remember(state.mode) { store.updatedFromOne() },
    hasRemovalToday = todaySessions.any { it.end != null },
    hasFullDay = state.trackingSince?.isBefore(today) == true,
  )
  @Composable
  fun HintFor(h: Hint, modifier: Modifier = Modifier) {
    // Kept in composition so dismissing animates out.
    var shown by remember { mutableStateOf<Hint?>(null) }
    if (hint == h) shown = h
    shown?.let { HintCard(it, visible = hint == h, onDismiss = { hints.dismiss(it) }, modifier = modifier) }
  }

  val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    topBar = {
      LargeFlexibleTopAppBar(
        title = { Text("Aligner Trackr") },
        subtitle = { Text(today.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM"))) },
        actions = {
          androidx.compose.material3.IconButton(onClick = {
            val since = state.trackingSince
            if (since != null && since.isAfter(today)) {
              android.widget.Toast.makeText(context, "Reports start on ${since.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM))}", android.widget.Toast.LENGTH_SHORT).show()
            } else {
              hints.used(Hint.SHARE_REPORT)
              sharing = true
            }
          }, shapes = androidx.compose.material3.IconButtonDefaults.shapes()) {
            Icon(Icons.Filled.Share, contentDescription = "Share wear report")
          }
        },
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
      if (state.mode == Mode.EXPLORE) {
        item {
          ExploreBanner(today, state.alarmMinutes) { begin ->
            store.beginTracking(begin.journeySince, DayMath.dayOf(System.currentTimeMillis(), zone), zone, keepRecords = false)
            store.setAlarmOn(begin.alarmOn)
            store.setAlarmMinutes(begin.alarmMinutes)
            if (begin.alarmOn) warnIfAlarmsInexact(context)
            Tracker.sync(context)
          }
          Spacer(Modifier.height(12.dp))
        }
      }
      val start = state.trackingSince
      if (state.mode == Mode.TRACKING && start != null && start.isAfter(today)) {
        item {
          UpcomingBanner(start, today)
          Spacer(Modifier.height(12.dp))
        }
      }
      item { HintFor(Hint.WHATS_NEW, Modifier.padding(bottom = 8.dp)) }
      item {
        // Hero card: big top corners, bigger bottom corners, so it reads as one object.
        Surface(
          shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 48.dp, bottomEnd = 48.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
          Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            TimerHero(state, total, now)
            Spacer(Modifier.height(20.dp))
            TimerControls(state.isRunning, onToggle = { Tracker.toggle(context) }, onAdd = { hints.used(Hint.ADD_MISSED); adding = true })
            if (state.isRunning) {
              PutBackAlarmRow(state.alarmAt, state.alarmMinutes, now) { at -> store.setAlarmAt(at); Tracker.sync(context) }
            }
          }
        }
        HintFor(Hint.ADD_MISSED, Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        StatTiles(todaySessions, all, now, zone, state.limitMs, state.trackingSince)
        Spacer(Modifier.height(28.dp))
      }

      item { SectionHeader("Today") }
      item { HintFor(Hint.EDIT_ROW, Modifier.padding(bottom = 8.dp)) }
      if (todaySessions.isEmpty()) {
        item { EmptyState() }
      }
      itemsIndexed(todaySessions, key = { _, s -> s.start }) { i, s ->
        SessionRow(s, now, i, todaySessions.size) { hints.used(Hint.EDIT_ROW); editing = s }
      }

      item {
        Spacer(Modifier.height(24.dp))
        HintFor(Hint.SHARE_REPORT, Modifier.padding(bottom = 16.dp))
        SectionHeader("Last 7 days")
        WeekChart(all, now, zone, state.limitMs, state.trackingSince)
        Spacer(Modifier.height(24.dp))
        SectionHeader("Daily limit")
        var warningDismissed by remember { mutableStateOf(store.limitWarningDismissed()) }
        LimitSetting(
          state.limitMinutes,
          warningDismissed,
          onDismissWarning = { store.dismissLimitWarning(); warningDismissed = true },
        ) {
          store.setLimitMinutes(it)
          warningDismissed = store.limitWarningDismissed()
          Tracker.sync(context)
        }
        Spacer(Modifier.height(24.dp))
        SectionHeader("Put-back alarm")
        AlarmSetting(state.alarmOn, state.alarmMinutes, onToggle = { store.setAlarmOn(it) }, onMinutes = { store.setAlarmMinutes(it) })
        WidgetPrompt()
        // When the journey started: near the end, where it can be changed.
        val journey = state.journeySince
        val begun = state.begunOn
        if (state.mode == Mode.TRACKING && journey != null && begun != null) {
          Spacer(Modifier.height(24.dp))
          SectionHeader("Your aligners")
          JourneyRow(journey, today, begun) { store.setJourneySince(it) }
        }
      }
      aboutSection(onAbout)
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
  if (sharing) {
    ShareDialog(
      initialName = remember { store.patientName() },
      onDismiss = { sharing = false },
      onShare = { name, days ->
        store.setPatientName(name)
        sharing = false
        val summary = io.github.kshatriyaabhay.alignertrackr.data.Report.summarize(name, all, state.limitMs, System.currentTimeMillis(), zone, days, state.trackingSince, state.journeySince)
        io.github.kshatriyaabhay.alignertrackr.report.ReportPdf.share(context, summary)
      },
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

/**
 * Connected button group: the wide start/stop toggle and a small "log a removal" button share one
 * row with tight inner corners. The toggle morphs from pill (idle) to rounded square (running).
 */
@Composable
private fun TimerControls(running: Boolean, onToggle: () -> Unit, onAdd: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().height(96.dp),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    ToggleButton(
      checked = running,
      onCheckedChange = { onToggle() },
      modifier = Modifier.weight(1f).fillMaxHeight(),
      shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(
        shape = RoundedCornerShape(topStart = 48.dp, bottomStart = 48.dp, topEnd = 12.dp, bottomEnd = 12.dp),
        pressedShape = RoundedCornerShape(20.dp),
        checkedShape = RoundedCornerShape(28.dp),
      ),
      colors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        checkedContainerColor = MaterialTheme.colorScheme.tertiary,
        checkedContentColor = MaterialTheme.colorScheme.onTertiary,
      ),
    ) {
      Icon(
        painterResource(if (running) R.drawable.ic_stop else R.drawable.ic_play),
        contentDescription = null,
        modifier = Modifier.size(32.dp),
      )
      Spacer(Modifier.width(12.dp))
      Text(
        if (running) "Put aligners in" else "Take aligners out",
        style = MaterialTheme.typography.titleLargeEmphasized,
        maxLines = 1,
      )
    }
    ToggleButton(
      checked = false,
      onCheckedChange = { onAdd() },
      modifier = Modifier.width(80.dp).fillMaxHeight(),
      shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(
        shape = RoundedCornerShape(topEnd = 48.dp, bottomEnd = 48.dp, topStart = 12.dp, bottomStart = 12.dp),
        pressedShape = RoundedCornerShape(20.dp),
      ),
      colors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ),
    ) {
      Icon(Icons.Filled.Add, contentDescription = "Log a removal you forgot to time", modifier = Modifier.size(28.dp))
    }
  }
}

/** Today at a glance, in expressive shapes: number of removals, longest one, days under the limit this week. */
@Composable
private fun StatTiles(today: List<Session>, all: List<Session>, now: Long, zone: ZoneId, limitMs: Long, trackingSince: LocalDate?) {
  val longest = today.maxOfOrNull { it.endOr(now) - it.start } ?: 0L
  val day = DayMath.dayOf(now, zone)
  // Only count days since tracking began, so a fresh start doesn't claim a perfect week. While
  // exploring there's no tracking start: count from the first removal.
  val first = trackingSince ?: all.minOfOrNull { it.start }?.let { DayMath.dayOf(it, zone) }
  val tracked = first?.let { (java.time.temporal.ChronoUnit.DAYS.between(it, day) + 1).coerceIn(0, 7) } ?: 0L
  val underLimit = (0L until tracked).count { DayMath.totalOn(day.minusDays(it), all, now, zone) < limitMs }
  val c = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    StatTile("${today.size}", if (today.size == 1) "removal" else "removals", MaterialShapes.Cookie9Sided, c.primaryContainer, c.onPrimaryContainer, Modifier.weight(1f))
    StatTile(if (longest > 0) formatDuration(longest) else "–", "longest", MaterialShapes.Clover4Leaf, c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f))
    StatTile(if (tracked > 0) "$underLimit/$tracked" else "–", "days on track", MaterialShapes.SoftBurst, c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f))
  }
}

@Composable
private fun StatTile(
  value: String,
  label: String,
  shape: androidx.graphics.shapes.RoundedPolygon,
  container: androidx.compose.ui.graphics.Color,
  content: androidx.compose.ui.graphics.Color,
  modifier: Modifier,
) {
  Box(
    modifier.aspectRatio(1f).clip(shape.toShape()).background(container),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(value, style = MaterialTheme.typography.titleLargeEmphasized, color = content, maxLines = 1)
      Text(label, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1)
    }
  }
}

/** Empty state: a soft blob with the tooth, with two small shapes floating around it. */
@Composable
private fun EmptyState() {
  val c = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(140.dp)) {
      Box(
        Modifier.size(104.dp).align(Alignment.Center).clip(MaterialShapes.Cookie6Sided.toShape()).background(c.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(painterResource(R.drawable.ic_tooth), contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(40.dp))
      }
      Box(Modifier.size(28.dp).align(Alignment.TopEnd).clip(MaterialShapes.SoftBurst.toShape()).background(c.tertiaryContainer))
      Box(Modifier.size(18.dp).align(Alignment.BottomStart).clip(MaterialShapes.Sunny.toShape()).background(c.primaryContainer))
    }
    Text("All in so far today", style = MaterialTheme.typography.titleMediumEmphasized)
    Text(
      "Tap Take aligners out when you remove them.",
      style = MaterialTheme.typography.bodyMedium,
      color = c.onSurfaceVariant,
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

/** One removal, as an M3 Expressive segmented list item (corners tighten on press). */
@Composable
private fun SessionRow(s: Session, now: Long, index: Int, count: Int, onClick: () -> Unit) {
  val running = s.end == null
  val c = MaterialTheme.colorScheme
  ListItem(
    onClick = onClick,
    shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    leadingContent = {
      Box(
        Modifier
          .size(40.dp)
          .clip(if (running) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape())
          .background(if (running) c.tertiaryContainer else c.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painterResource(if (running) R.drawable.ic_play else R.drawable.ic_tooth),
          contentDescription = null,
          modifier = Modifier.size(20.dp),
          tint = if (running) c.onTertiaryContainer else c.onSecondaryContainer,
        )
      }
    },
    trailingContent = { Text(formatDuration(s.endOr(now) - s.start), style = MaterialTheme.typography.titleMedium) },
  ) {
    Text(if (s.end == null) "${clock(s.start)} – now" else "${clock(s.start)} – ${clock(s.end)}")
  }
}

@Composable
private fun WeekChart(sessions: List<Session>, now: Long, zone: ZoneId, limitMs: Long, trackingSince: LocalDate?) {
  val today = DayMath.dayOf(now, zone)
  val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
  // Days before tracking began (or a future start) are left empty: they don't count.
  val totals = days.map { if (trackingSince != null && it.isBefore(trackingSince)) 0L else DayMath.totalOn(it, sessions, now, zone) }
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
      day.dayOfWeek.getDisplayName(TextStyle.NARROW, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
      style = if (isToday) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
      color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun LimitSetting(minutes: Int, warningDismissed: Boolean, onDismissWarning: () -> Unit, onChange: (Int) -> Unit) {
  Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
   Column {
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
    // More than the usual 2 hours out: worth checking with whoever prescribed the aligners.
    if (minutes > TrackerStore.DEFAULT_LIMIT_MINUTES && !warningDismissed) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
      ) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(
            "Make sure that your dentist is fine with this.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
          )
          androidx.compose.material3.IconButton(onClick = onDismissWarning) {
            Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = MaterialTheme.colorScheme.onErrorContainer)
          }
        }
      }
    }
   }
  }
}

/** While the aligners are out: when the put-back alarm rings, with a way to cancel it, or to set one. */
@Composable
private fun PutBackAlarmRow(alarmAt: Long?, minutes: Int, now: Long, onChange: (Long?) -> Unit) {
  val context = LocalContext.current
  val pending = alarmAt != null && alarmAt > now
  Row(
    Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(
      if (pending) "Alarm at ${clock(alarmAt!!)}" else "No put-back alarm",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    if (pending) {
      androidx.compose.material3.TextButton(onClick = { onChange(null) }) { Text("Cancel") }
    } else {
      androidx.compose.material3.TextButton(onClick = {
        warnIfAlarmsInexact(context)
        onChange(System.currentTimeMillis() + minutes * 60_000L)
      }) { Text("Ring in ${formatDuration(minutes * 60_000L)}") }
    }
  }
}

/**
 * The put-back alarm setting: on or off for every removal, and how long after taking them out.
 * A single removal's alarm can still be set or cancelled from the timer card.
 */
@Composable
private fun AlarmSetting(on: Boolean, minutes: Int, onToggle: (Boolean) -> Unit, onMinutes: (Int) -> Unit) {
  val context = LocalContext.current
  Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text("Ring when I take them out", style = MaterialTheme.typography.titleMedium)
          Text(
            "An alarm with a ${SNOOZE_LABEL} button, so a meal doesn't turn into an hour.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(
          checked = on,
          onCheckedChange = { if (it) warnIfAlarmsInexact(context); onToggle(it) },
        )
      }
      Spacer(Modifier.height(12.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(formatDuration(minutes * 60_000L), style = MaterialTheme.typography.headlineMediumEmphasized)
          Text("after taking them out", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalIconButton(
          onClick = { onMinutes(minutes - 5) },
          enabled = minutes > 5,
          shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Spacer(Modifier.width(8.dp))
        FilledTonalIconButton(
          onClick = { onMinutes(minutes + 5) },
          enabled = minutes < 180,
          shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
        ) { Icon(Icons.Filled.Add, contentDescription = "Alarm 5 minutes later") }
      }
    }
  }
}

private val SNOOZE_LABEL = "\"${Tracker.SNOOZE_MINUTES} more mins\""

/**
 * The app holds USE_EXACT_ALARM, which grants "Alarms & reminders" without asking, so this
 * shouldn't happen; if that access is ever missing, say so and open the setting.
 */
fun warnIfAlarmsInexact(context: android.content.Context) {
  val am = context.getSystemService(android.app.AlarmManager::class.java)
  if (am.canScheduleExactAlarms()) return
  android.widget.Toast.makeText(context, "Allow Alarms & reminders so the alarm rings on time", android.widget.Toast.LENGTH_LONG).show()
  runCatching {
    context.startActivity(
      android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${context.packageName}"))
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
    )
  }
}

/** When the aligners started (or will), and which day of the journey it is. Tap to change it. */
@Composable
private fun JourneyRow(journey: LocalDate, today: LocalDate, begunOn: LocalDate, onChange: (LocalDate) -> Unit) {
  var editing by remember { mutableStateOf(false) }
  val fmt = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
  val days = java.time.temporal.ChronoUnit.DAYS.between(journey, today)
  ListItem(
    onClick = { editing = true },
    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    supportingContent = { Text(if (days >= 0) "Day ${days + 1} · tap to change" else "Starts in ${-days} ${if (days == -1L) "day" else "days"} · tap to change") },
  ) { Text(if (days >= 0) "Started on ${journey.format(fmt)}" else "Starting on ${journey.format(fmt)}") }
  if (editing) {
    StartDateDialog(
      begunOn = begunOn,
      clearsRecords = false,
      initial = journey,
      title = "Change start date",
      confirmLabel = "Save",
      onDismiss = { editing = false },
      onConfirm = { onChange(it); editing = false },
    )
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
        android.content.ComponentName(context, io.github.kshatriyaabhay.alignertrackr.widget.TimerWidget::class.java),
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
