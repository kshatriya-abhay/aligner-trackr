@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.Tracker
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Mode
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import kotlinx.coroutines.launch
import java.time.ZoneId

/** The daily limit, the put-back alarm, the set change reminder, the widget, the start date, backup and restore, the watch app, feedback and About. */
@Composable
fun SettingsScreen(onAbout: () -> Unit) {
  val context = LocalContext.current
  val store = remember { TrackerStore(context) }
  val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
  val today = DayMath.dayOf(System.currentTimeMillis(), ZoneId.systemDefault())
  val snackbar = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
    snackbarHost = { SnackbarHost(snackbar) },
    topBar = { LargeFlexibleTopAppBar(title = { Text("Settings") }, scrollBehavior = scroll) },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      item {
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
        Spacer(Modifier.height(24.dp))
        SectionHeader("Set change reminder")
        SetReminderSetting(state.sets != null, state.setReminderOn, state.setReminderMinute) { on, minute ->
          store.setSetReminder(on, minute)
          Tracker.sync(context)
        }
        WidgetPrompt()
        val journey = state.journeySince
        val begun = state.begunOn
        if (state.mode == Mode.TRACKING && journey != null && begun != null) {
          Spacer(Modifier.height(24.dp))
          SectionHeader("Your aligners")
          JourneyRow(journey, today, begun) { store.setJourneySince(it) }
        }
        Spacer(Modifier.height(24.dp))
        SectionHeader("Backup & restore")
        BackupSection(state, today) { scope.launch { snackbar.showSnackbar(it) } }
        Spacer(Modifier.height(24.dp))
        SectionHeader("Wear OS companion")
        WatchSection(state.watchPaired)
      }
      aboutSection(onAbout)
    }
  }
}
