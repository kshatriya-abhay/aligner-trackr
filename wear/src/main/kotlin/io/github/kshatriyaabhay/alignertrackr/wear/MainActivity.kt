package io.github.kshatriyaabhay.alignertrackr.wear

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.MotionScheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import androidx.wear.compose.material3.ripple
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import io.github.kshatriyaabhay.alignertrackr.sync.WatchDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
  private var ambient by mutableStateOf(false)
  private var now by mutableLongStateOf(System.currentTimeMillis())

  private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { Alerts.refresh(this) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Stays on screen, dimmed, when the wrist goes down; then redrawn about once a minute.
    lifecycle.addObserver(
      AmbientLifecycleObserver(
        this,
        object : AmbientLifecycleObserver.AmbientLifecycleCallback {
          override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            now = System.currentTimeMillis()
            ambient = true
          }

          override fun onUpdateAmbient() {
            now = System.currentTimeMillis()
          }

          override fun onExitAmbient() {
            now = System.currentTimeMillis()
            ambient = false
          }
        },
      ),
    )
    setContent {
      MaterialTheme(
        colorScheme = dynamicColorScheme(LocalContext.current) ?: MaterialTheme.colorScheme,
        motionScheme = MotionScheme.expressive(),
      ) {
        var stored by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
          Watch.changes(this@MainActivity).collect {
            now = System.currentTimeMillis()
            stored++
          }
        }
        LaunchedEffect(ambient) {
          while (!ambient) {
            now = System.currentTimeMillis()
            delay(1_000 - now % 1_000)
          }
        }
        val day = remember(stored, now) { Watch.day(this, now) }
        val unsynced = remember(stored) { Watch.pending(this).isNotEmpty() }
        AppScaffold {
          if (day == null) NoPhone() else Timer(day, unsynced, ambient) { out ->
            Watch.press(this@MainActivity, out)
            if (out && Build.VERSION.SDK_INT >= 33) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    Watch.hello(this)
    Alerts.refresh(this)
  }
}

/**
 * Until the phone app has answered. Apps signed with different keys can't hear each other, and
 * aren't told why: a phone that's connected but silent for a while is the only sign of it.
 */
@Composable
private fun NoPhone() {
  val context = LocalContext.current
  var silent by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(20_000)
    silent = withContext(Dispatchers.IO) { Watch.phoneConnected(context) }
  }
  Column(
    Modifier.fillMaxSize().padding(horizontal = 28.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(painterResource(R.drawable.ic_tooth), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
    Text(if (silent) "No answer. Install both apps from the same release, and open the phone app" else "Open Aligner Trackr on your phone to connect", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
  }
}

/** One ring and one time, as on the phone's widget: what's left of today, then how far over. */
@Composable
private fun Timer(day: WatchDay, unsynced: Boolean, ambient: Boolean, onPress: (out: Boolean) -> Unit) {
  val c = MaterialTheme.colorScheme
  val running = day.runningSince != null
  val accent = if (day.over) c.error else if (running) c.tertiary else c.primary
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    // Open at the top, where the clock is.
    CircularProgressIndicator(
      progress = { (day.remainingMs.toFloat() / day.limitMs).coerceIn(0f, 1f) },
      modifier = Modifier.fillMaxSize().padding(4.dp),
      startAngle = 305f,
      endAngle = 235f,
      strokeWidth = if (ambient) 3.dp else 8.dp,
      colors = ProgressIndicatorDefaults.colors(
        indicatorColor = if (ambient) c.outline else accent,
        trackColor = if (ambient) Color.Transparent else if (day.over) c.errorContainer else c.surfaceContainer,
      ),
    )
    Column(
      Modifier.fillMaxWidth().padding(horizontal = 36.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (unsynced && !ambient) {
          Icon(painterResource(R.drawable.ic_unsynced), contentDescription = "Not on your phone yet", tint = c.onSurfaceVariant, modifier = Modifier.size(14.dp))
        }
        Text(if (day.over) "Time exceeded" else "Time left today", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
      }
      val shown = if (day.over) -day.remainingMs else day.remainingMs
      Text(
        // Redrawn once a minute when dimmed, so no seconds then.
        if (ambient) formatDuration(shown) else formatDuration(shown, seconds = true),
        style = MaterialTheme.typography.numeralMedium,
        color = if (ambient) c.onSurface else if (day.over) c.error else c.onSurface,
        maxLines = 1,
      )
      if (!ambient) HoldButton(running, Modifier.padding(top = 8.dp)) { onPress(!running) }
    }
  }
}

/** Acts only on a long press, as on the phone: fills while held; a tap shakes it and says to hold. */
@Composable
private fun HoldButton(running: Boolean, modifier: Modifier, onHeld: () -> Unit) {
  val c = MaterialTheme.colorScheme
  val haptics = LocalHapticFeedback.current
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val corner by animateDpAsState(if (pressed) 14.dp else if (running) 18.dp else 28.dp, MaterialTheme.motionScheme.fastSpatialSpec())
  val container by animateColorAsState(if (running) c.tertiary else c.primary)
  val content = if (running) c.onTertiary else c.onPrimary
  val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis.toInt()
  val fill = remember { Animatable(0f) }
  LaunchedEffect(pressed) {
    if (pressed) fill.animateTo(1f, tween(holdMs, easing = LinearEasing)) else fill.snapTo(0f)
  }
  val shake = remember { Animatable(0f) }
  var nudges by remember { mutableIntStateOf(0) }
  var hint by remember { mutableStateOf(false) }
  LaunchedEffect(nudges) {
    if (nudges == 0) return@LaunchedEffect
    hint = true
    for (x in listOf(-8f, 7f, -5f, 3f, 0f)) shake.animateTo(x, tween(45))
    delay(2_500)
    hint = false
  }
  LaunchedEffect(running) { hint = false }
  val action = if (running) "Put in" else "Take out"
  Row(
    modifier
      .fillMaxWidth()
      .height(52.dp)
      .graphicsLayer { translationX = shake.value.dp.toPx() }
      .clip(RoundedCornerShape(corner))
      .background(container)
      .drawBehind { drawRect(content.copy(alpha = 0.18f), size = size.copy(width = size.width * fill.value)) }
      .combinedClickable(
        interactionSource = interaction,
        indication = ripple(color = content),
        role = Role.Button,
        onClickLabel = "Show how to ${action.lowercase()}",
        onLongClickLabel = action,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.Reject)
          nudges++
        },
        onLongClick = {
          haptics.performHapticFeedback(HapticFeedbackType.Confirm)
          onHeld()
        },
      ),
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (!hint) Icon(painterResource(if (running) R.drawable.ic_stop else R.drawable.ic_play), contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
    Text(if (hint) "Hold to ${action.lowercase()}" else action, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
  }
}
