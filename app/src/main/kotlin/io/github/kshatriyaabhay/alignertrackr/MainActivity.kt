package io.github.kshatriyaabhay.alignertrackr

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
    setContent { AlignerTrackrTheme { MainScreen() } }
  }

  override fun onResume() {
    super.onResume()
    Tracker.sync(this)
  }
}
