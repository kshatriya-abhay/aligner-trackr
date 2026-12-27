package io.github.kshatriyaabhay.alignertrackr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Mode
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.ui.AboutScreen
import io.github.kshatriyaabhay.alignertrackr.ui.Begin
import io.github.kshatriyaabhay.alignertrackr.ui.BeginScreen
import io.github.kshatriyaabhay.alignertrackr.ui.HistoryScreen
import io.github.kshatriyaabhay.alignertrackr.ui.StillOutCheck
import io.github.kshatriyaabhay.alignertrackr.ui.StatsScreen
import io.github.kshatriyaabhay.alignertrackr.ui.WelcomeScreen
import io.github.kshatriyaabhay.alignertrackr.ui.warnIfAlarmsInexact
import java.time.LocalDate
import java.time.ZoneId
import io.github.kshatriyaabhay.alignertrackr.ui.MainScreen
import io.github.kshatriyaabhay.alignertrackr.ui.Pages
import io.github.kshatriyaabhay.alignertrackr.ui.SETS_TAB_SEEN
import io.github.kshatriyaabhay.alignertrackr.ui.SetsScreen
import io.github.kshatriyaabhay.alignertrackr.ui.SettingsScreen
import io.github.kshatriyaabhay.alignertrackr.ui.Tabs
import androidx.compose.runtime.LaunchedEffect
import io.github.kshatriyaabhay.alignertrackr.ui.theme.AlignerTrackrTheme

class MainActivity : ComponentActivity() {
  private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
    Tracker.sync(this)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val store = TrackerStore(this)
    // Asked once past the welcome screen, so it doesn't cover it.
    if (store.read().mode != Mode.WELCOME) askForNotifications()
    setContent {
      AlignerTrackrTheme {
        val state by remember { store.changes() }.collectAsStateWithLifecycle(store.read())
        val zone = ZoneId.systemDefault()
        val today = DayMath.dayOf(System.currentTimeMillis(), zone)
        fun begin(begin: Begin, keepRecords: Boolean) {
          store.beginTracking(begin.journeySince, today, zone, keepRecords)
          store.setAlarmOn(begin.alarmOn)
          store.setAlarmMinutes(begin.alarmMinutes)
          begin.sets?.let(store::setSetPlan)
          Tracker.sync(this)
          askForNotifications()
          if (begin.alarmOn) warnIfAlarmsInexact(this)
        }
        // Fades, once the welcome screen is done with, into the app.
        AnimatedContent(state.mode == Mode.WELCOME, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "welcome") { welcome ->
          if (welcome) {
            WelcomeScreen(
              today = today,
              loggedSince = remember { store.firstLoggedDay(zone) },
              alarmMinutes = state.alarmMinutes,
              onBegin = { begin(it, keepRecords = true) },
              onExplore = { store.explore(); askForNotifications() },
            )
          } else {
            App(store, state, today) { begin(it, keepRecords = false) }
          }
        }
      }
    }
  }

  private fun askForNotifications() {
    if (Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  override fun onResume() {
    super.onResume()
    Tracker.sync(this)
    WatchLink.catchUp(this)
    kotlin.concurrent.thread { AutoBackup.runIfDue(applicationContext) }
  }
}

/** Everything past the welcome screen: the tabs, and the screens opened from them. */
@Composable
private fun App(store: TrackerStore, state: TrackerState, today: LocalDate, onBegin: (Begin) -> Unit) {
  // A tab of the navigation bar, or a screen opened from one (which hides the bar).
  var tab by rememberSaveable { mutableStateOf("time") }
  var screen by rememberSaveable { mutableStateOf<String?>(null) }
  // Keeps each screen's saved state (scroll positions) while it's hidden.
  val saved = rememberSaveableStateHolder()
  Pages(
    screen ?: "tabs",
    back = if (screen != null) "tabs" else null,
    onBack = { screen = null },
    depth = { if (it == "tabs") 0 else 1 },
  ) { shown ->
    when (shown) {
      "about" -> AboutScreen(onBack = { screen = null })
      "stats" -> StatsScreen(onBack = { screen = null })
      "begin" -> BeginScreen(
        begunOn = today,
        clearsRecords = true,
        alarmMinutes = state.alarmMinutes,
        onClose = { screen = null },
        onDone = { onBegin(it); screen = null },
      )
      "history" -> HistoryScreen(onBack = { screen = null })
      else -> Tabs(tab, onTab = { tab = it }, backToFirst = screen == null, setsNew = !store.hintsSeen().contains(SETS_TAB_SEEN) && store.setPlan() == null) { shownTab ->
        saved.SaveableStateProvider(shownTab) {
          when (shownTab) {
            "sets" -> {
              LaunchedEffect(Unit) { store.markHintSeen(SETS_TAB_SEEN) }
              SetsScreen()
            }
            "settings" -> SettingsScreen(onAbout = { screen = "about" })
            else -> MainScreen(onStats = { screen = "stats" }, onHistory = { screen = "history" }, onBegin = { screen = "begin" })
          }
        }
      }
    }
  }
  if (screen != "begin") StillOutCheck(state)
}
