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
import io.github.kshatriyaabhay.alignertrackr.ui.AboutScreen
import io.github.kshatriyaabhay.alignertrackr.ui.MainScreen
import io.github.kshatriyaabhay.alignertrackr.ui.theme.AlignerTrackrTheme

class MainActivity : ComponentActivity() {
  private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
    Tracker.sync(this)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= 33 &&
      checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
      askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    setContent {
      AlignerTrackrTheme {
        var about by rememberSaveable { mutableStateOf(false) }
        // Keeps each screen's saved state (the main screen's scroll position) while it's hidden.
        val saved = rememberSaveableStateHolder()
        AnimatedContent(about, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { showAbout ->
          saved.SaveableStateProvider(showAbout) {
            if (showAbout) AboutScreen(onBack = { about = false })
            else MainScreen(onAbout = { about = true })
          }
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    Tracker.sync(this)
  }
}
