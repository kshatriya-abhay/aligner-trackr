@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kshatriyaabhay.alignertrackr.R
import java.time.Instant
import io.github.kshatriyaabhay.alignertrackr.data.SetPlan
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * First thing a new install sees, and an install updated from 1.0: start tracking for real, or
 * look around first. [loggedSince] is the first day of removals already logged (an update), which
 * are kept when tracking begins from here.
 */
@Composable
fun WelcomeScreen(today: LocalDate, loggedSince: LocalDate?, alarmMinutes: Int, onBegin: (Begin) -> Unit, onExplore: () -> Unit) {
  var asking by rememberSaveable { mutableStateOf(false) }
  val c = MaterialTheme.colorScheme
  Surface(Modifier.fillMaxSize(), color = c.surface) {
    Column(
      Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(Modifier.weight(1f))
      Box(Modifier.size(220.dp)) {
        Box(
          Modifier.size(168.dp).align(Alignment.Center).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(painterResource(R.drawable.ic_tooth), contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(72.dp))
        }
        Box(Modifier.size(44.dp).align(Alignment.TopEnd).clip(MaterialShapes.SoftBurst.toShape()).background(c.tertiaryContainer))
        Box(Modifier.size(28.dp).align(Alignment.BottomStart).clip(MaterialShapes.Sunny.toShape()).background(c.secondaryContainer))
      }
      Spacer(Modifier.height(24.dp))
      Text("Welcome to Aligner Trackr", style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
      Spacer(Modifier.height(12.dp))
      Text(
        "Track time out, stay under your daily limit, and share reports with your orthodontist.",
        style = MaterialTheme.typography.bodyLarge,
        color = c.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      if (loggedSince != null) {
        Spacer(Modifier.height(12.dp))
        Text(
          "Your removals since ${loggedSince.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))} are kept.",
          style = MaterialTheme.typography.bodyMedium,
          color = c.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
      Spacer(Modifier.weight(1f))
      Spacer(Modifier.height(24.dp))
      Button(
        onClick = { asking = true },
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shapes = ButtonDefaults.shapes(),
      ) { Text("Begin aligner journey", style = MaterialTheme.typography.titleMedium) }
      Spacer(Modifier.height(12.dp))
      OutlinedButton(
        onClick = onExplore,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        shapes = ButtonDefaults.shapes(),
      ) { Text("Get familiar with the app", style = MaterialTheme.typography.titleMedium) }
      Spacer(Modifier.height(8.dp))
      Text(
        "Nothing counts until you begin.",
        style = MaterialTheme.typography.bodySmall,
        color = c.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
  if (asking) {
    BeginFlow(begunOn = loggedSince ?: today, clearsRecords = false, alarmMinutes = alarmMinutes, onDismiss = { asking = false }) {
      asking = false
      onBegin(it)
    }
  }
}

/** What the user chose when beginning: when the aligners start, their sets (if given), and the put-back alarm. */
data class Begin(val journeySince: LocalDate, val alarmOn: Boolean, val alarmMinutes: Int, val sets: SetPlan? = null)

/** Beginning to track, in three steps: the start date, the sets (skippable), then the put-back alarm. */
@Composable
fun BeginFlow(begunOn: LocalDate, clearsRecords: Boolean, alarmMinutes: Int, onDismiss: () -> Unit, onDone: (Begin) -> Unit) {
  var journey by rememberSaveable { mutableStateOf<Long?>(null) } // epoch day, once chosen
  var setsAsked by rememberSaveable { mutableStateOf(false) }
  var sets by rememberSaveable { mutableStateOf<String?>(null) } // SetPlan.encode(), if given
  val chosen = journey
  when {
    chosen == null ->
      StartDateDialog(begunOn = begunOn, clearsRecords = clearsRecords, confirmLabel = "Next", onDismiss = onDismiss, onConfirm = { journey = it.toEpochDay() })
    !setsAsked ->
      SetupSetsDialog(
        suggestedStart = LocalDate.ofEpochDay(chosen),
        confirmLabel = "Next",
        dismissLabel = "Skip",
        onDismiss = { setsAsked = true },
        onDone = { sets = it.encode(); setsAsked = true },
      )
    else -> AlarmSetupDialog(
      initialMinutes = alarmMinutes,
      onDismiss = onDismiss,
      onDone = { on, minutes -> onDone(Begin(LocalDate.ofEpochDay(chosen), on, minutes, SetPlan.decode(sets))) },
    )
  }
}

/**
 * The put-back alarm, offered while beginning: on by default, 30 minutes (about a meal), adjustable.
 * Turning it on is followed by Android's notification prompt, since the alarm rings as one.
 */
@Composable
private fun AlarmSetupDialog(initialMinutes: Int, onDismiss: () -> Unit, onDone: (on: Boolean, minutes: Int) -> Unit) {
  var minutes by rememberSaveable { mutableStateOf(initialMinutes) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Remind you to put them back in?") },
    text = {
      Column {
        Text("Rings this long after you take them out. A meal takes about 30 min, brushing about 15.")
        Spacer(Modifier.height(16.dp))
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            io.github.kshatriyaabhay.alignertrackr.data.formatDuration(minutes * 60_000L),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            modifier = Modifier.weight(1f),
          )
          androidx.compose.material3.FilledTonalIconButton(onClick = { minutes = (minutes - 5).coerceAtLeast(5) }, enabled = minutes > 5) {
            Icon(painterResource(io.github.kshatriyaabhay.alignertrackr.R.drawable.ic_remove), contentDescription = "5 minutes sooner")
          }
          Spacer(Modifier.size(8.dp))
          androidx.compose.material3.FilledTonalIconButton(onClick = { minutes = (minutes + 5).coerceAtMost(180) }, enabled = minutes < 180) {
            Icon(androidx.compose.material.icons.Icons.Filled.Add, contentDescription = "5 minutes later")
          }
        }
        Spacer(Modifier.height(8.dp))
        Text(
          "Next, allow notifications so it can ring.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = { TextButton(onClick = { onDone(true, minutes) }) { Text("Turn on alarm") } },
    dismissButton = { TextButton(onClick = { onDone(false, minutes) }) { Text("Not now") } },
  )
}

/** At the top of the main screen while the journey's start is still ahead. */
@Composable
fun UpcomingBanner(start: LocalDate, today: LocalDate) {
  val c = MaterialTheme.colorScheme
  val days = java.time.temporal.ChronoUnit.DAYS.between(today, start)
  Surface(shape = MaterialTheme.shapes.extraLarge, color = c.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(20.dp)) {
      Text(
        "Your aligner journey starts ${if (days == 1L) "tomorrow" else "in $days days"}",
        style = MaterialTheme.typography.titleMediumEmphasized,
        color = c.onTertiaryContainer,
      )
      Text(
        start.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
        style = MaterialTheme.typography.bodyMedium,
        color = c.onTertiaryContainer,
      )
    }
  }
}

/** At the top of the main screen while exploring: nothing counts until tracking begins. */
@Composable
fun ExploreBanner(today: LocalDate, alarmMinutes: Int, onBegin: (Begin) -> Unit) {
  var asking by rememberSaveable { mutableStateOf(false) }
  val c = MaterialTheme.colorScheme
  Surface(shape = MaterialTheme.shapes.extraLarge, color = c.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(20.dp)) {
      Text("You're exploring", style = MaterialTheme.typography.titleMediumEmphasized, color = c.onTertiaryContainer)
      Text(
        "Nothing counts until you begin.",
        style = MaterialTheme.typography.bodyMedium,
        color = c.onTertiaryContainer,
      )
      Spacer(Modifier.height(16.dp))
      FilledTonalButton(
        onClick = { asking = true },
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.tertiary, contentColor = c.onTertiary),
      ) { Text("Begin tracking", style = MaterialTheme.typography.titleMedium) }
    }
  }
  if (asking) {
    BeginFlow(begunOn = today, clearsRecords = true, alarmMinutes = alarmMinutes, onDismiss = { asking = false }) {
      asking = false
      onBegin(it)
    }
  }
}

/**
 * When the aligners started, or will: today (or, for kept records, when logging began), or any
 * other day, past or future. [begunOn] is the first day the app tracked (or will); days before it
 * weren't recorded. With [clearsRecords] it also warns that what was logged while exploring goes.
 * [initial] preselects a date (when changing it).
 */
@Composable
fun StartDateDialog(
  begunOn: LocalDate,
  clearsRecords: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (LocalDate) -> Unit,
  initial: LocalDate? = null,
  title: String = if (clearsRecords) "Begin tracking?" else "When do you start?",
  confirmLabel: String = "Begin tracking",
) {
  val today = remember { LocalDate.now() }
  var other by rememberSaveable { mutableStateOf(initial != null && initial != begunOn) }
  var picked by rememberSaveable { mutableStateOf(initial?.toEpochDay()) }
  var picking by remember { mutableStateOf(false) }
  val fmt = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
  val chosen = if (other) picked?.let(LocalDate::ofEpochDay) else begunOn
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      Column {
        Text("When do your aligners start?")
        if (clearsRecords) {
          Spacer(Modifier.height(8.dp))
          Text("What you logged while exploring will be cleared.", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(12.dp))
        Column(Modifier.selectableGroup()) {
          Choice(if (begunOn == today) "Today" else "When I started logging (${begunOn.format(fmt)})", selected = !other) { other = false }
          Choice(
            if (other && picked != null) "On ${LocalDate.ofEpochDay(picked!!).format(fmt)}" else "Pick a date",
            selected = other,
          ) { other = true; picking = true }
        }
        val note = when {
          chosen == null || chosen == begunOn -> null
          chosen.isAfter(today) -> "Nothing counts until then."
          chosen.isBefore(begunOn) -> "Days before ${begunOn.format(fmt)} weren't tracked."
          else -> null
        }
        if (note != null) {
          Spacer(Modifier.height(8.dp))
          Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { chosen?.let(onConfirm) }, enabled = chosen != null) { Text(confirmLabel) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
  if (picking) {
    fun millis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val latest = today.plusYears(1)
    val state = rememberDatePickerState(
      initialSelectedDateMillis = millis(picked?.let(LocalDate::ofEpochDay) ?: today),
      yearRange = (today.year - 5)..latest.year,
      selectableDates = object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= millis(latest)
      },
    )
    val close = { picking = false; if (picked == null) other = false }
    DatePickerDialog(
      onDismissRequest = close,
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { picked = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
          close()
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    ) { DatePicker(state, title = { Text("Aligners start", Modifier.padding(start = 24.dp, top = 16.dp)) }) }
  }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
  androidx.compose.foundation.layout.Row(
    Modifier.fillMaxWidth().height(48.dp).selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    RadioButton(selected = selected, onClick = null)
    Text(label, style = MaterialTheme.typography.bodyLarge)
  }
}
