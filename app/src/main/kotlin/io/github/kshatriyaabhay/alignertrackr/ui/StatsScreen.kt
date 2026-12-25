@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Hint
import io.github.kshatriyaabhay.alignertrackr.data.Report
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import io.github.kshatriyaabhay.alignertrackr.report.ReportPdf
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

private val PERIODS = listOf(7, 14, 30)

/**
 * The last 7, 14 or 30 days in detail: the same summary, chart and days as the wear report, so
 * this doubles as its preview, with the share button to send it.
 */
@Composable
fun StatsScreen(onBack: () -> Unit) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
  var days by rememberSaveable { mutableIntStateOf(7) }
  var sharing by remember { mutableStateOf(false) }

  val zone = ZoneId.systemDefault()
  val now = remember(state) { System.currentTimeMillis() }
  val today = DayMath.dayOf(now, zone)
  val since = state.trackingSince
  val upcoming = since != null && since.isAfter(today)
  val summary = remember(state, days, now) {
    Report.summarize("", state.allSessions(), state.limitMs, now, zone, days, since, state.journeySince)
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Stats") },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
      verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
      item {
        PeriodPicker(days) { days = it }
        Spacer(Modifier.height(16.dp))
      }
      if (upcoming) {
        item {
          Text(
            "Stats start on ${since!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
        }
        return@LazyColumn
      }
      item {
        StartDates(summary)
        SummaryTiles(summary)
        Spacer(Modifier.height(12.dp))
        WearChart(summary)
        Spacer(Modifier.height(24.dp))
      }
      val rows = summary.days.reversed()
      itemsIndexed(rows, key = { _, d -> d.date.toEpochDay() }) { i, d -> DayRow(d, i, rows.size) }
      item {
        Spacer(Modifier.height(24.dp))
        FilledTonalButton(
          onClick = { sharing = true },
          modifier = Modifier.fillMaxWidth().height(56.dp),
          shapes = ButtonDefaults.shapes(),
        ) {
          Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(20.dp))
          Spacer(Modifier.width(8.dp))
          Text("Share as PDF", style = MaterialTheme.typography.titleMedium)
        }
      }
    }
  }

  if (sharing) {
    ShareDialog(
      initialName = remember { store.patientName() },
      initialDays = days,
      onDismiss = { sharing = false },
      onShare = { name, n ->
        store.setPatientName(name)
        store.markHintSeen(Hint.SHARE_REPORT.name)
        sharing = false
        val report = Report.summarize(name, state.allSessions(), state.limitMs, System.currentTimeMillis(), zone, n, state.trackingSince, state.journeySince)
        ReportPdf.share(context, report)
      },
    )
  }
}

/** 7, 14 or 30 days, as a connected button group. */
@Composable
private fun PeriodPicker(days: Int, onPick: (Int) -> Unit) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    PERIODS.forEachIndexed { i, n ->
      ToggleButton(
        checked = days == n,
        onCheckedChange = { onPick(n) },
        modifier = Modifier.weight(1f),
        shapes = when (i) {
          0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          PERIODS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
      ) { Text("$n days") }
    }
  }
}

/** As at the top of the report: when the aligners started, and when tracking did if that's later. */
@Composable
private fun StartDates(s: Report.Summary) {
  val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
  val since = s.journeySince
  val journey = since?.let { "Wearing aligners since ${it.format(fmt)} · day ${java.time.temporal.ChronoUnit.DAYS.between(it, s.generatedOn) + 1}" }
  val tracking = if (since == null || since.isBefore(s.trackingSince)) "Tracked since ${s.trackingSince.format(fmt)}" else null
  Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
    journey?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
    tracking?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
  }
}

/** Average wear time and days the goal was met: the report's summary tiles. */
@Composable
private fun SummaryTiles(s: Report.Summary) {
  val c = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Tile(s.averageWornMs?.let { formatDuration(it) } ?: "–", "average worn", c.primaryContainer, c.onPrimaryContainer, Modifier.weight(1f))
    Tile(if (s.fullDays > 0) "${s.daysMet}/${s.fullDays}" else "–", "days on goal (${formatDuration(s.goalMs)})", c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f))
  }
}

@Composable
private fun Tile(value: String, label: String, container: Color, content: Color, modifier: Modifier) {
  Surface(shape = RoundedCornerShape(28.dp), color = container, modifier = modifier) {
    Column(Modifier.padding(20.dp)) {
      Text(value, style = MaterialTheme.typography.headlineMediumEmphasized, color = content, maxLines = 1)
      Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
  }
}

/**
 * Wear time per day on a 0–24 h axis against the dashed goal, as in the report. Days below the
 * goal are red. Today shows what's worn so far, over a faint bar for what it reaches by midnight
 * if they stay in. Starts at the first tracked day of the period, like the report.
 */
@Composable
private fun WearChart(s: Report.Summary) {
  val c = MaterialTheme.colorScheme
  val measurer = rememberTextMeasurer()
  val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant)
  val n = s.days.size
  val grow = remember { Animatable(0f) }
  val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
  LaunchedEffect(n, s.days.firstOrNull()?.date) { grow.snapTo(0f); grow.animateTo(1f, spec) }
  val locale = LocalConfiguration.current.locales[0]
  val below = s.days.count { it.goalMet == false }

  Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainer) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
      Canvas(
        Modifier.fillMaxWidth().height(180.dp).semantics {
          contentDescription = "Wear time per day, $below of ${s.fullDays} days below the goal"
        },
      ) {
        // Bars stop short of the goal's label on the right.
        val label = measurer.measure(formatDuration(s.goalMs), labelStyle)
        val barsW = size.width - label.size.width - 8.dp.toPx()
        val slotW = barsW / n
        val barW = minOf(slotW * if (n <= 7) 0.6f else 0.7f, 40.dp.toPx())
        val radius = CornerRadius(minOf(barW / 2, 12.dp.toPx()))
        val g = grow.value.coerceAtLeast(0f)
        fun h(ms: Long) = size.height * (ms / Report.DAY_MS.toFloat()).coerceIn(0f, 1f) * g
        s.days.forEachIndexed { i, d ->
          val x = i * slotW + (slotW - barW) / 2
          if (d.partial) {
            val ph = h(d.possibleMs)
            val faint = if (d.possibleMs < s.goalMs) c.error else c.primary
            drawRoundRect(faint.copy(alpha = 0.16f), Offset(x, size.height - ph), Size(barW, ph), radius)
          }
          val wh = maxOf(h(d.wornMs), 2.dp.toPx())
          val color = when (d.goalMet) {
            false -> c.error
            else -> c.primary
          }
          drawRoundRect(color, Offset(x, size.height - wh), Size(barW, wh), radius)
        }
        val goalY = size.height * (1f - s.goalMs / Report.DAY_MS.toFloat())
        drawLine(
          c.onSurfaceVariant,
          Offset(0f, goalY),
          Offset(barsW, goalY),
          strokeWidth = 1.5.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
        drawText(label, topLeft = Offset(size.width - label.size.width, goalY - label.size.height / 2))
      }
      Spacer(Modifier.height(8.dp))
      if (n <= 7) {
        Row(Modifier.fillMaxWidth().padding(end = with(androidx.compose.ui.platform.LocalDensity.current) { (measurer.measure(formatDuration(s.goalMs), labelStyle).size.width).toDp() } + 8.dp)) {
          s.days.forEach { d ->
            Text(
              d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
              style = if (d.partial) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
              color = if (d.partial) c.primary else c.onSurfaceVariant,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.weight(1f),
            )
          }
        }
      } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(s.days.first().date.format(DateTimeFormatter.ofPattern("d MMM", locale)), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
          Text("Today", style = MaterialTheme.typography.labelLargeEmphasized, color = c.primary)
        }
      }
    }
  }
}

/** One day of the report: the date, a status mark, and the time out. */
@Composable
private fun DayRow(d: Report.Day, index: Int, count: Int) {
  val c = MaterialTheme.colorScheme
  val overLimit = d.goalMet == false
  val locale = LocalConfiguration.current.locales[0]
  ListItem(
    onClick = {},
    enabled = false,
    shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors = ListItemDefaults.colors(
      containerColor = c.surfaceContainer,
      disabledContainerColor = c.surfaceContainer,
    ),
    leadingContent = {
      Box(
        Modifier.size(36.dp)
          .clip(if (d.partial) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape())
          .background(if (overLimit) c.errorContainer else c.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        when {
          d.partial -> Icon(painterResource(R.drawable.ic_tooth), contentDescription = "Today, so far", tint = c.onSecondaryContainer, modifier = Modifier.size(18.dp))
          overLimit -> Icon(Icons.Filled.Warning, contentDescription = "Below goal", tint = c.onErrorContainer, modifier = Modifier.size(18.dp))
          else -> Icon(Icons.Filled.Check, contentDescription = "Goal met", tint = c.onSecondaryContainer, modifier = Modifier.size(18.dp))
        }
      }
    },
    trailingContent = {
      Text(formatDuration(d.wornMs), style = MaterialTheme.typography.titleMedium, color = if (overLimit) c.error else c.onSurface)
    },
  ) {
    Text(if (d.partial) "Today, so far" else d.date.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)), color = c.onSurface)
  }
}
