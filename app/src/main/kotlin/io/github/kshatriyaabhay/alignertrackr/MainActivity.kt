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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Mode
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.ui.AboutScreen
import io.github.kshatriyaabhay.alignertrackr.ui.StatsScreen
import io.github.kshatriyaabhay.alignertrackr.ui.WelcomeScreen
import io.github.kshatriyaabhay.alignertrackr.ui.warnIfAlarmsInexact
import java.time.ZoneId
import io.github.kshatriyaabhay.alignertrackr.ui.MainScreen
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
        if (state.mode == Mode.WELCOME) {
          val zone = ZoneId.systemDefault()
          val today = DayMath.dayOf(System.currentTimeMillis(), zone)
          WelcomeScreen(
            today = today,
            loggedSince = remember { store.firstLoggedDay(zone) },
            alarmMinutes = state.alarmMinutes,
            onBegin = { begin ->
              store.beginTracking(begin.journeySince, today, zone, keepRecords = true)
              store.setAlarmOn(begin.alarmOn)
              store.setAlarmMinutes(begin.alarmMinutes)
              Tracker.sync(this)
              askForNotifications()
              if (begin.alarmOn) warnIfAlarmsInexact(this)
            },
            onExplore = { store.explore(); askForNotifications() },
          )
          return@AlignerTrackrTheme
        }
        var screen by rememberSaveable { mutableStateOf("main") }
        // Keeps each screen's saved state (the main screen's scroll position) while it's hidden.
        val saved = rememberSaveableStateHolder()
        AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { shown ->
          saved.SaveableStateProvider(shown) {
            when (shown) {
              "about" -> AboutScreen(onBack = { screen = "main" })
              "stats" -> StatsScreen(onBack = { screen = "main" })
              else -> MainScreen(onAbout = { screen = "about" }, onStats = { screen = "stats" })
            }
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
  }
}
