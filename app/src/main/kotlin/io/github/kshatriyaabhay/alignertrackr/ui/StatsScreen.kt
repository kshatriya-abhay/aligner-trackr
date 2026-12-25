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
import kotlin.math.ceil

private val PERIODS = listOf(7, 14, 30)
private const val HOUR = 3_600_000L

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
        actions = {
          if (!upcoming) IconButton(onClick = { sharing = true }) { Icon(Icons.Filled.Share, contentDescription = "Share wear report") }
        },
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
        SummaryTiles(summary)
        Spacer(Modifier.height(12.dp))
        OutChart(summary, days, today)
        if (summary.days.size < days) {
          Text(
            "Tracked since ${summary.trackingSince.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
          )
        }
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

/** Average out and days within the limit: the report's summary tiles. */
@Composable
private fun SummaryTiles(s: Report.Summary) {
  val c = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Tile(s.averageOutMs?.let { formatDuration(it) } ?: "–", "average out", c.primaryContainer, c.onPrimaryContainer, Modifier.weight(1f))
    Tile(if (s.fullDays > 0) "${s.daysWithin}/${s.fullDays}" else "–", "days within limit", c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f))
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
 * Time out per day against the dashed daily limit, as in the report: over-limit days in red,
 * today lighter because it isn't over. One slot per day of the period; untracked days stay empty.
 */
@Composable
private fun OutChart(s: Report.Summary, period: Int, today: LocalDate) {
  val c = MaterialTheme.colorScheme
  val measurer = rememberTextMeasurer()
  val labelStyle = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant)
  val byDay = s.days.associateBy { it.date }
  val slots = (period - 1 downTo 0).map { today.minusDays(it.toLong()) }
  val maxOut = s.days.maxOfOrNull { it.outMs } ?: 0L
  val axisHours = maxOf(ceil((s.limitMs + HOUR) / HOUR.toDouble()), ceil(maxOut / HOUR.toDouble()), 3.0).toFloat()
  val grow = remember { Animatable(0f) }
  val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
  LaunchedEffect(period) { grow.snapTo(0f); grow.animateTo(1f, spec) }
  val locale = LocalConfiguration.current.locales[0]
  val over = s.days.count { it.withinLimit == false }

  Surface(shape = RoundedCornerShape(28.dp), color = c.surfaceContainer) {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
      Canvas(
        Modifier.fillMaxWidth().height(180.dp).semantics {
          contentDescription = "Time out per day, $over of ${s.fullDays} days over the limit"
        },
      ) {
        val slotW = size.width / period
        val barW = slotW * if (period <= 7) 0.6f else 0.7f
        val radius = CornerRadius(minOf(barW / 2, 12.dp.toPx()))
        fun y(ms: Long) = size.height * (1f - ms / (axisHours * HOUR))
        slots.forEachIndexed { i, day ->
          val d = byDay[day] ?: return@forEachIndexed
          val top = y(d.outMs).coerceAtMost(size.height - 2.dp.toPx())
          val h = (size.height - top) * grow.value.coerceAtLeast(0f)
          val color = when {
            d.partial -> c.primary.copy(alpha = 0.4f)
            d.withinLimit == false -> c.error
            else -> c.primary
          }
          drawRoundRect(color, Offset(i * slotW + (slotW - barW) / 2, size.height - h), Size(barW, h), radius)
        }
        val limitY = y(s.limitMs)
        val label = measurer.measure(formatDuration(s.limitMs), labelStyle)
        drawLine(
          c.onSurfaceVariant,
          Offset(0f, limitY),
          Offset(size.width - label.size.width - 6.dp.toPx(), limitY),
          strokeWidth = 1.5.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
        drawText(label, topLeft = Offset(size.width - label.size.width, limitY - label.size.height / 2))
      }
      Spacer(Modifier.height(8.dp))
      if (period <= 7) {
        Row(Modifier.fillMaxWidth()) {
          slots.forEach { day ->
            Text(
              day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
              style = if (day == today) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
              color = if (day == today) c.primary else c.onSurfaceVariant,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.weight(1f),
            )
          }
        }
      } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(slots.first().format(DateTimeFormatter.ofPattern("d MMM", locale)), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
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
  val overLimit = d.withinLimit == false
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
          overLimit -> Icon(Icons.Filled.Warning, contentDescription = "Over limit", tint = c.onErrorContainer, modifier = Modifier.size(18.dp))
          else -> Icon(Icons.Filled.Check, contentDescription = "Within limit", tint = c.onSecondaryContainer, modifier = Modifier.size(18.dp))
        }
      }
    },
    trailingContent = {
      Text(formatDuration(d.outMs), style = MaterialTheme.typography.titleMedium, color = if (overLimit) c.error else c.onSurface)
    },
  ) {
    Text(if (d.partial) "Today" else d.date.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)), color = c.onSurface)
  }
}
