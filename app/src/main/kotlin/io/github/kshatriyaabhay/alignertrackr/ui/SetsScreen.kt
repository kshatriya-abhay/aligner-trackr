@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.toShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.AlignerSet
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.SetPlan
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

private val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
private val mediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

/** The aligner sets: the one worn now, then all of them, each editable. */
@Composable
fun SetsScreen() {
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
  val plan = state.sets
  val today = DayMath.dayOf(System.currentTimeMillis(), ZoneId.systemDefault())
  var settingUp by rememberSaveable { mutableStateOf(false) }
  var editing by rememberSaveable { mutableStateOf<Int?>(null) }
  var adding by rememberSaveable { mutableStateOf(false) }

  val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    topBar = { LargeFlexibleTopAppBar(title = { Text("Sets") }, scrollBehavior = scroll) },
  ) { padding ->
    if (plan == null) {
      NoSets(Modifier.padding(padding)) { settingUp = true }
    } else {
      val now = plan.indexOn(today)
      // The most common length: rows show theirs only when it's different.
      val usual = plan.days.groupingBy { it }.eachCount().maxBy { it.value }.key
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
      ) {
        item {
          CurrentSet(plan, now, today)
          Spacer(Modifier.height(28.dp))
          SectionHeader("All sets")
        }
        itemsIndexed(plan.sets, key = { _, s -> s.number }) { i, s ->
          SetRow(s, i, plan.sets.size, past = i < now, current = i == now, showDays = s.days != usual) { editing = i }
        }
        item {
          Spacer(Modifier.height(16.dp))
          FilledTonalButton(
            onClick = { adding = true },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shapes = ButtonDefaults.shapes(),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add sets", style = MaterialTheme.typography.titleMedium)
          }
        }
      }
    }
  }

  if (settingUp) {
    SetupSetsDialog(suggestedStart = today, onDismiss = { settingUp = false }) {
      store.setSetPlan(it)
      Tracker.sync(context) // the widget shows the next set
      settingUp = false
    }
  }
  val p = plan
  editing?.let { i ->
    if (p != null && i < p.sets.size) {
      EditSetDialog(p, i, onDismiss = { editing = null }) { store.setSetPlan(it); Tracker.sync(context); editing = null }
    }
  }
  if (adding && p != null) {
    AddSetsDialog(p.days.last(), onDismiss = { adding = false }) { count, each ->
      store.setSetPlan(p.plusSets(count, each))
      Tracker.sync(context)
      adding = false
    }
  }
}

@Composable
private fun NoSets(modifier: Modifier, onSetUp: () -> Unit) {
  val c = MaterialTheme.colorScheme
  Column(
    modifier.fillMaxSize().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(Modifier.size(136.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
      Icon(painterResource(R.drawable.ic_layers), contentDescription = null, tint = c.onSecondaryContainer, modifier = Modifier.size(56.dp))
    }
    Spacer(Modifier.height(24.dp))
    Text("Keep track of your sets", style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
    Spacer(Modifier.height(24.dp))
    Button(onClick = onSetUp, modifier = Modifier.height(56.dp), shapes = ButtonDefaults.shapes()) {
      Text("Set up", style = MaterialTheme.typography.titleMedium)
    }
  }
}

/** Hero card: the set worn today, how far into it, and when the next one starts. */
@Composable
private fun CurrentSet(plan: SetPlan, index: Int, today: LocalDate) {
  val c = MaterialTheme.colorScheme
  val sets = plan.sets
  Surface(
    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 48.dp, bottomEnd = 48.dp),
    color = c.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(24.dp)) {
      when {
        index < 0 -> {
          val first = sets.first()
          Big("Set ${first.number}")
          Line("Starts ${inDays(ChronoUnit.DAYS.between(today, first.start))}")
        }
        index >= sets.size -> {
          Big("All done")
          Line("Set ${sets.last().number} ended ${sets.last().end.format(shortDate)}")
        }
        else -> {
          val s = sets[index]
          val day = ChronoUnit.DAYS.between(s.start, today).toInt() + 1
          Big("Set ${s.number}")
          Line("Day $day of ${s.days}")
          Spacer(Modifier.height(16.dp))
          LinearWavyProgressIndicator(progress = { day.toFloat() / s.days }, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(16.dp))
          val next = sets.getOrNull(index + 1)
          Text(
            if (next != null) "Set ${next.number} ${inDays(ChronoUnit.DAYS.between(today, next.start))}"
            else "Last set · ends ${s.end.format(shortDate)}",
            style = MaterialTheme.typography.titleMedium,
            color = c.primary,
          )
        }
      }
    }
  }
}

@Composable
private fun Big(text: String) = Text(text, style = MaterialTheme.typography.displayMediumEmphasized)

@Composable
private fun Line(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun inDays(d: Long) = when (d) {
  0L -> "today"
  1L -> "tomorrow"
  else -> "in $d days"
}

/** One set: its number in a shape (filled for the one worn now, a check once done), dates, length. */
@Composable
private fun SetRow(s: AlignerSet, index: Int, count: Int, past: Boolean, current: Boolean, showDays: Boolean, onClick: () -> Unit) {
  val c = MaterialTheme.colorScheme
  val range = if (s.start.month == s.end.month && s.start.year == s.end.year) {
    "${s.start.format(shortDate)} – ${s.end.dayOfMonth}"
  } else {
    "${s.start.format(shortDate)} – ${s.end.format(shortDate)}"
  }
  ListItem(
    onClick = onClick,
    modifier = Modifier.semantics(mergeDescendants = true) {
      contentDescription = "Set ${s.number}, ${s.start.format(mediumDate)} to ${s.end.format(mediumDate)}, ${days(s.days)}" +
        if (current) ", now" else if (past) ", done" else ""
    },
    shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors = ListItemDefaults.colors(containerColor = if (current) c.primaryContainer else c.surfaceContainer),
    leadingContent = {
      Box(
        Modifier
          .size(40.dp)
          .clip(if (current) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape())
          .background(if (current) c.primary else if (past) c.surfaceContainerHighest else c.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        if (past) {
          Icon(Icons.Filled.Check, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
        } else {
          Text(
            "${s.number}",
            style = MaterialTheme.typography.titleMedium,
            color = if (current) c.onPrimary else c.onSecondaryContainer,
          )
        }
      }
    },
    trailingContent = if (showDays) {
      { Text(days(s.days), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
    } else {
      null
    },
  ) {
    Text(if (past) "Set ${s.number}" else range, modifier = Modifier.clearAndSetSemantics {}, color = if (past) c.onSurfaceVariant else c.onSurface)
  }
}

/** The sets, asked for in a dialog (from the Sets tab; onboarding has them on a page of its own). */
@Composable
private fun SetupSetsDialog(suggestedStart: LocalDate, onDismiss: () -> Unit, onDone: (SetPlan) -> Unit) {
  var plan by remember { mutableStateOf<SetPlan?>(null) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Which set are you on?") },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { SetsForm(suggestedStart) { plan = it } } },
    confirmButton = { TextButton(onClick = { plan?.let(onDone) }, enabled = plan != null) { Text("Save") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

/**
 * The set being worn, out of how many, when it started and how long each lasts. [suggestedStart] is
 * the first set's likely start; a later one more likely started recently. [onChange] gets the plan,
 * or null while the numbers don't make one.
 */
@Composable
internal fun SetsForm(suggestedStart: LocalDate, onChange: (SetPlan?) -> Unit) {
  val today = remember { LocalDate.now() }
  var current by rememberSaveable { mutableStateOf("1") }
  var total by rememberSaveable { mutableStateOf("") }
  var each by rememberSaveable { mutableStateOf(10) }
  var picked by rememberSaveable { mutableStateOf<Long?>(null) }
  var picking by remember { mutableStateOf(false) }
  val number = current.toIntOrNull()?.takeIf { it >= 1 }
  val of = total.toIntOrNull()
  val start = picked?.let(LocalDate::ofEpochDay) ?: if (number == 1) suggestedStart else today
  val plan = if (number != null && of != null && of >= number) SetPlan.of(number, start, each, of - number) else null
  LaunchedEffect(plan) { onChange(plan) }
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      NumberField("Current set", current, Modifier.weight(1f)) { current = it }
      NumberField(
        "Total sets",
        total,
        Modifier.weight(1f),
        error = if (number != null && of != null && of < number) "At least $number" else null,
      ) { total = it }
    }
    DateRow(if (number == null) "Started" else "Set $number started", start) { picking = true }
    Stepper("Each lasts", days(each), each, 1..60, "days per set") { each = it }
  }
  if (picking) {
    DatePick(start, title = "Current set started", onDismiss = { picking = false }) { picked = it.toEpochDay(); picking = false }
  }
}

/** Up to two digits: nobody has 100 sets. */
@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, error: String? = null, onChange: (String) -> Unit) {
  OutlinedTextField(
    value = value,
    onValueChange = { onChange(it.filter(Char::isDigit).take(2)) },
    label = { Text(label) },
    singleLine = true,
    isError = error != null,
    supportingText = error?.let { { Text(it) } },
    textStyle = MaterialTheme.typography.headlineSmall,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
    modifier = modifier,
  )
}

/** One set's dates (and, for the first, its number). Later sets move with it; only the last can go. */
@Composable
private fun EditSetDialog(plan: SetPlan, index: Int, onDismiss: () -> Unit, onSave: (SetPlan?) -> Unit) {
  var draft by remember { mutableStateOf(plan) }
  var picking by remember { mutableStateOf<String?>(null) }
  val s = draft.sets[index]
  val last = index == plan.sets.lastIndex
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Set ${s.number}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (index == 0) Stepper("Number", "${draft.firstNumber}", draft.firstNumber, 1..99, "set number") { draft = draft.copy(firstNumber = it) }
        DateRow("Starts", s.start) { picking = "start" }
        DateRow("Ends", s.end) { picking = "end" }
        Text(days(s.days), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    },
    confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("Save") } },
    dismissButton = {
      Row {
        if (last) TextButton(onClick = { onSave(plan.withoutLast()) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
  when (picking) {
    // A set can't start before the one before it has had a day.
    "start" -> DatePick(
      s.start,
      title = "Set ${s.number} starts",
      earliest = if (index == 0) null else draft.sets[index - 1].start.plusDays(1),
      onDismiss = { picking = null },
    ) { d -> draft.withStart(index, d)?.let { draft = it }; picking = null }
    "end" -> DatePick(s.end, title = "Set ${s.number} ends", earliest = s.start, onDismiss = { picking = null }) { d ->
      draft.withEnd(index, d)?.let { draft = it }
      picking = null
    }
  }
}

@Composable
private fun AddSetsDialog(lastDays: Int, onDismiss: () -> Unit, onAdd: (count: Int, each: Int) -> Unit) {
  var count by rememberSaveable { mutableStateOf(1) }
  var each by rememberSaveable { mutableStateOf(lastDays) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add sets") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Stepper("Sets", "$count", count, 1..99, "sets to add") { count = it }
        Stepper("Each lasts", days(each), each, 1..60, "days per set") { each = it }
      }
    },
    confirmButton = { TextButton(onClick = { onAdd(count, each) }) { Text("Add") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

/** A label, its value, and − / + buttons. [what] names the value for TalkBack ("Fewer days per set"). */
@Composable
internal fun Stepper(label: String, shown: String, value: Int, range: IntRange, what: String, onChange: (Int) -> Unit) {
  Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(shown, style = MaterialTheme.typography.titleLarge)
    }
    FilledTonalIconButton(
      onClick = { onChange(value - 1) },
      enabled = value > range.first,
      shapes = IconButtonDefaults.shapes(),
    ) { Icon(painterResource(R.drawable.ic_remove), contentDescription = "Lower $what") }
    Spacer(Modifier.width(8.dp))
    FilledTonalIconButton(
      onClick = { onChange(value + 1) },
      enabled = value < range.last,
      shapes = IconButtonDefaults.shapes(),
    ) { Icon(Icons.Filled.Add, contentDescription = "Raise $what") }
  }
}

@Composable
private fun DateRow(label: String, date: LocalDate, onClick: () -> Unit) {
  Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes()) {
      Text(date.format(mediumDate), style = MaterialTheme.typography.titleSmall)
    }
  }
}

/** A date picker dialog, from [earliest] (if any) on. */
@Composable
private fun DatePick(initial: LocalDate, title: String, onDismiss: () -> Unit, earliest: LocalDate? = null, onPick: (LocalDate) -> Unit) {
  fun millis(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
  val state = rememberDatePickerState(
    initialSelectedDateMillis = millis(initial),
    yearRange = (initial.year - 3)..(initial.year + 3),
    selectableDates = object : SelectableDates {
      override fun isSelectableDate(utcTimeMillis: Long) = earliest == null || utcTimeMillis >= millis(earliest)
    },
  )
  DatePickerDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      TextButton(onClick = {
        state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
      }) { Text("OK") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  ) { DatePicker(state, title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp)) }) }
}
