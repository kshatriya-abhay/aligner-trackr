@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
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
  var beginning by rememberSaveable { mutableStateOf(false) }
  Pages(beginning, back = if (beginning) false else null, onBack = { beginning = false }, depth = { if (it) 1 else 0 }) { shown ->
    if (shown) {
      BeginScreen(begunOn = loggedSince ?: today, clearsRecords = false, alarmMinutes = alarmMinutes, onClose = { beginning = false }, onDone = onBegin)
    } else {
      Welcome(loggedSince, onBegin = { beginning = true }, onExplore = onExplore)
    }
  }
}

@Composable
private fun Welcome(loggedSince: LocalDate?, onBegin: () -> Unit, onExplore: () -> Unit) {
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
        onClick = onBegin,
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
}

/** What the user chose when beginning: when the aligners start, their sets (if given), and the put-back alarm. */
data class Begin(val journeySince: LocalDate, val alarmOn: Boolean, val alarmMinutes: Int, val sets: SetPlan? = null)

/**
 * Beginning to track, full screen, in three steps: the start date, the sets (skippable), then the
 * put-back alarm. Back goes a step back, and from the first one to [onClose].
 */
@Composable
fun BeginScreen(begunOn: LocalDate, clearsRecords: Boolean, alarmMinutes: Int, onClose: () -> Unit, onDone: (Begin) -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  var journey by rememberSaveable { mutableStateOf<Long?>(begunOn.toEpochDay()) } // epoch day, null while none is picked
  var sets by rememberSaveable { mutableStateOf<String?>(null) } // SetPlan.encode(), while the form is complete
  var minutes by rememberSaveable { mutableIntStateOf(alarmMinutes) }
  val back: () -> Unit = { if (step == 0) onClose() else step -= 1 }
  fun finish(alarm: Boolean) = onDone(Begin(LocalDate.ofEpochDay(journey!!), alarm, minutes, SetPlan.decode(sets)))

  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) { // the keyboard's height too
      Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 24.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Spacer(Modifier.size(12.dp))
        val progress by animateFloatAsState((step + 1) / 3f, MaterialTheme.motionScheme.defaultSpatialSpec())
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
      }
      val kept = rememberSaveableStateHolder() // what was entered, when going back a step
      // From the first step, back is left to the screen this one was opened from.
      Pages(step, back = if (step > 0) step - 1 else null, onBack = back, Modifier.weight(1f), PageMotion.STEP, depth = { it }) { shown ->
        kept.SaveableStateProvider(shown) {
          Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp)) {
            when (shown) {
              0 -> {
                StepTitle("When do your aligners start?")
                StartDateChoice(begunOn, clearsRecords, initial = null) { journey = it?.toEpochDay() }
              }
              1 -> {
                StepTitle("Which set are you on?")
                SetsForm(suggestedStart = LocalDate.ofEpochDay(journey ?: begunOn.toEpochDay())) { sets = it?.encode() }
              }
              else -> {
                StepTitle("Remind you to put them back in?")
                Text(
                  "Rings this long after you take them out. A meal takes about 30 min, brushing about 15.",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
                AlarmMinutes(minutes) { minutes = it }
                Spacer(Modifier.height(16.dp))
                Text("Next, allow notifications so it can ring.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
      Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (step) {
          0 -> StepButton("Next", enabled = journey != null) { step = 1 }
          1 -> StepButton("Next", enabled = sets != null) { step = 2 }
          else -> StepButton("Turn on alarm") { finish(true) }
        }
        // Kept on the first step too, empty, so the main button doesn't jump between steps.
        Box(Modifier.fillMaxWidth().height(48.dp)) {
          if (step > 0) {
            TextButton(onClick = { if (step == 1) { sets = null; step = 2 } else finish(false) }, modifier = Modifier.fillMaxSize()) {
              Text(if (step == 1) "Skip" else "Not now", style = MaterialTheme.typography.titleMedium)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StepTitle(text: String) {
  Text(text, style = MaterialTheme.typography.headlineLargeEmphasized)
  Spacer(Modifier.height(24.dp))
}

@Composable
private fun StepButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
  Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().height(64.dp), shapes = ButtonDefaults.shapes()) {
    Text(label, style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
private fun AlarmMinutes(minutes: Int, onChange: (Int) -> Unit) {
  Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(formatDuration(minutes * 60_000L), style = MaterialTheme.typography.displaySmallEmphasized, modifier = Modifier.weight(1f))
      FilledTonalIconButton(onClick = { onChange((minutes - 5).coerceAtLeast(5)) }, enabled = minutes > 5, shapes = IconButtonDefaults.shapes()) {
        Icon(painterResource(R.drawable.ic_remove), contentDescription = "5 minutes sooner")
      }
      Spacer(Modifier.size(8.dp))
      FilledTonalIconButton(onClick = { onChange((minutes + 5).coerceAtMost(180)) }, enabled = minutes < 180, shapes = IconButtonDefaults.shapes()) {
        Icon(Icons.Filled.Add, contentDescription = "5 minutes later")
      }
    }
  }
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
fun ExploreBanner(onBegin: () -> Unit) {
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
        onClick = onBegin,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.tertiary, contentColor = c.onTertiary),
      ) { Text("Begin tracking", style = MaterialTheme.typography.titleMedium) }
    }
  }
}

/** Changes when the aligners started (or will). [initial] is the date so far. */
@Composable
fun StartDateDialog(begunOn: LocalDate, initial: LocalDate, title: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
  var chosen by remember { mutableStateOf<LocalDate?>(initial) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { StartDateChoice(begunOn, clearsRecords = false, initial = initial) { chosen = it } },
    confirmButton = { TextButton(onClick = { chosen?.let(onConfirm) }, enabled = chosen != null) { Text(confirmLabel) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

/**
 * When the aligners started, or will: today (or, for kept records, when logging began), or any
 * other day, past or future. [begunOn] is the first day the app tracked (or will); days before it
 * weren't recorded. With [clearsRecords] it also warns that what was logged while exploring goes.
 * [initial] preselects a date (when changing it). [onChosen] gets null while no day is picked.
 */
@Composable
private fun StartDateChoice(begunOn: LocalDate, clearsRecords: Boolean, initial: LocalDate?, onChosen: (LocalDate?) -> Unit) {
  val today = remember { LocalDate.now() }
  var other by rememberSaveable { mutableStateOf(initial != null && initial != begunOn) }
  var picked by rememberSaveable { mutableStateOf(initial?.toEpochDay()) }
  var picking by remember { mutableStateOf(false) }
  val fmt = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
  val chosen = if (other) picked?.let(LocalDate::ofEpochDay) else begunOn
  LaunchedEffect(chosen) { onChosen(chosen) }
  Column {
    if (clearsRecords) {
      Text("What you logged while exploring will be cleared.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
      Spacer(Modifier.height(16.dp))
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
      Spacer(Modifier.height(12.dp))
      Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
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
  val c = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(MaterialTheme.shapes.large)
      .background(if (selected) c.secondaryContainer else c.surfaceContainer)
      .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    RadioButton(selected = selected, onClick = null)
    Text(label, style = MaterialTheme.typography.bodyLarge, color = if (selected) c.onSecondaryContainer else c.onSurface)
  }
}
