@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kshatriyaabhay.alignertrackr.AutoBackup
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.AutoBackupEvery
import io.github.kshatriyaabhay.alignertrackr.data.Backup
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Automatic backups; back everything up to a place the user picks, or replace everything from a backup. [onMessage] says how it went. */
@Composable
internal fun BackupSection(state: TrackerState, today: LocalDate, onMessage: (String) -> Unit) {
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val scope = rememberCoroutineScope()
  var found by remember { mutableStateOf<Backup?>(null) }

  val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
    if (uri != null) scope.launch {
      val backup = Backup.of(store.read(), store.patientName())
      val saved = write(context, uri, backup.toJson(System.currentTimeMillis())) && read(context, uri)?.let(backup::matches) == true
      onMessage(if (saved) "Backup saved" else "Couldn't save the backup")
    }
  }
  val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) scope.launch {
      when (val r = read(context, uri)?.let(Backup::parse)) {
        null -> onMessage("Couldn't open the file")
        is Backup.Result.Ok -> found = r.backup
        Backup.Result.Newer -> onMessage("This backup needs a newer version of the app")
        Backup.Result.Unreadable -> onMessage("This isn't an Aligner Trackr backup, or it's damaged")
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    AutoBackupSetting(state, today) { every ->
      store.setAutoBackup(every)
      scope.launch {
        if (!withContext(Dispatchers.IO) { AutoBackup.runIfDue(context) }) onMessage("Couldn't save the backup")
      }
    }
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ListItem(
      onClick = { runCatching { export.launch("aligner-trackr-${LocalDate.now()}.json") }.onFailure { onMessage("No app here can save files") } },
      shapes = ListItemDefaults.segmentedShapes(index = 1, count = 3),
      colors = colors,
    ) { Text("Back up now") }
    ListItem(
      // Any type: file apps don't agree on what a .json file is. The contents decide.
      onClick = { runCatching { import.launch(arrayOf("*/*")) }.onFailure { onMessage("No app here can open files") } },
      shapes = ListItemDefaults.segmentedShapes(index = 2, count = 3),
      colors = colors,
    ) { Text("Restore") }
  }

  found?.let { b ->
    AlertDialog(
      onDismissRequest = { found = null },
      title = { Text("Restore this backup?") },
      text = { Text("It has ${contents(b)}. Restoring it replaces all removals, sets and settings in the app now.") },
      confirmButton = {
        TextButton(onClick = {
          found = null
          store.restore(b, System.currentTimeMillis())
          Tracker.sync(context)
          onMessage("Backup restored")
        }) { Text("Restore") }
      },
      dismissButton = { TextButton(onClick = { found = null }) { Text("Cancel") } },
    )
  }
}

/** The switch and where backups go, and once on, how often and when the last one was. */
@Composable
private fun AutoBackupSetting(state: TrackerState, today: LocalDate, onChange: (AutoBackupEvery) -> Unit) {
  val every = state.autoBackup
  val on = every != AutoBackupEvery.OFF
  Surface(
    shape = ListItemDefaults.segmentedShapes(index = 0, count = 3).shape,
    color = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(Modifier.fillMaxWidth().padding(16.dp).animateContentSize()) {
      Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { onChange(if (it) AutoBackupEvery.DAILY else AutoBackupEvery.OFF) },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text("Automatic backup", style = MaterialTheme.typography.bodyLarge)
          Text("Download/${AutoBackup.FOLDER}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = null)
      }
      if (on) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
          listOf(AutoBackupEvery.DAILY to "Daily", AutoBackupEvery.WEEKLY to "Weekly").forEachIndexed { i, (option, label) ->
            ToggleButton(
              checked = every == option,
              onCheckedChange = { onChange(option) },
              modifier = Modifier.weight(1f),
              shapes = if (i == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
            ) { Text(label) }
          }
        }
        val last = state.lastBackupOn
        if (state.backupFailed || last != null) {
          Spacer(Modifier.height(12.dp))
          Text(
            when {
              state.backupFailed -> "The last backup failed"
              last == today -> "Last backup: today"
              else -> "Last backup: ${last?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.backupFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/** Such as "312 removals (Nov 12, 2026 – Dec 27, 2026) and 20 sets". */
private fun contents(b: Backup): String {
  fun count(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"
  val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
  fun day(at: Long) = DayMath.dayOf(at, ZoneId.systemDefault()).format(fmt)
  val all = b.sessions.map { it.start } + listOfNotNull(b.runningSince)
  val span = if (all.isEmpty()) "" else listOf(day(all.min()), day(all.max())).distinct().joinToString(" – ", " (", ")")
  return count(all.size, "removal") + span + (b.sets?.let { " and ${count(it.days.size, "set")}" } ?: "")
}

private suspend fun write(context: Context, uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
  // "wt": over an existing longer file, plain "w" can leave its old end behind.
  runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
}

/** Null if it can't be opened. Reads at most [MAX_BYTES]: decades of removals fit, and a video picked by mistake doesn't. */
private suspend fun read(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
  runCatching {
    context.contentResolver.openInputStream(uri)!!.use { input ->
      val out = java.io.ByteArrayOutputStream()
      val buffer = ByteArray(64 * 1024)
      while (out.size() <= MAX_BYTES) {
        val n = input.read(buffer)
        if (n < 0) break
        out.write(buffer, 0, n)
      }
      if (out.size() > MAX_BYTES) "" else out.toString("UTF-8")
    }
  }.getOrNull()
}

private const val MAX_BYTES = 16 * 1024 * 1024
