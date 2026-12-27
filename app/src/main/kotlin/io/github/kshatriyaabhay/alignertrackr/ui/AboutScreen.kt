@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.kshatriyaabhay.alignertrackr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.kshatriyaabhay.alignertrackr.R
import io.github.kshatriyaabhay.alignertrackr.data.Feedback

const val SOURCE_URL = "https://github.com/kshatriya-abhay/aligner-trackr"
const val PRIVACY_URL = "$SOURCE_URL/blob/main/PRIVACY.md"

/**
 * What the APK ships and under which license. The app is MIT; every library on the release
 * runtime classpath is Apache-2.0, so two texts (res/raw, copies of the repo's LICENSE and of the
 * Apache License) cover everything but Google Play services, which isn't open source: its row opens
 * its terms. Add a library here, and to the README's Credits, when adding it.
 */
object Licenses {
  data class Component(val name: String, val url: String)

  val libraries = listOf(
    Component("AndroidX (Compose, Material 3, Activity, Lifecycle, Core and their dependencies)", "https://developer.android.com/jetpack/androidx"),
    Component("Material Icons", "https://github.com/google/material-design-icons"),
    Component("Kotlin standard library", "https://github.com/JetBrains/kotlin"),
    Component("Kotlin coroutines", "https://github.com/Kotlin/kotlinx.coroutines"),
    Component("Kotlin serialization", "https://github.com/Kotlin/kotlinx.serialization"),
    Component("Guava ListenableFuture", "https://github.com/google/guava"),
    Component("JetBrains Java Annotations", "https://github.com/JetBrains/java-annotations"),
    Component("JSpecify", "https://github.com/jspecify/jspecify"),
    Component("Google Play services, for the watch app (Android SDK License)", "https://developer.android.com/studio/terms"),
  )

  /** [text]'s paragraphs (blank-line separated), each on one line so it wraps to the screen. */
  fun paragraphs(text: String): List<String> =
    text.split(Regex("\n\\s*\n")).map { it.trim().replace(Regex("\\s*\n\\s*"), " ") }.filter { it.isNotBlank() }
}

/** One row, last on the main screen, that opens the About page. */
fun LazyListScope.aboutSection(onAbout: () -> Unit) {
  item {
    Spacer(Modifier.height(24.dp))
    var feedback by remember { mutableStateOf(false) }
    ListItem(
      onClick = { feedback = true },
      shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
      colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Text("Send feedback / bug report") }
    if (feedback) FeedbackDialog { feedback = false }
  }
  item {
    ListItem(
      onClick = onAbout,
      shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
      colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Text("About") }
  }
}

/**
 * The app sends nothing anywhere, so feedback goes through a GitHub issue, opened with its text
 * filled in. A bug report adds the app and phone details shown here, which help with most bugs.
 */
@Composable
private fun FeedbackDialog(onDismiss: () -> Unit) {
  val uris = LocalUriHandler.current
  val context = LocalContext.current
  val info = remember { deviceInfo(context) }
  fun open(title: String, body: String) {
    onDismiss()
    uris.openUri(Feedback.issueUrl(SOURCE_URL, title, body))
  }
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Feedback and bug reports") },
    text = {
      androidx.compose.foundation.layout.Column {
        Text("Aligner Trackr never sends the developer anything, not even crash reports. Feedback goes in an issue on GitHub, which opens with the details below for a bug. You can check and change everything before posting.")
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.Surface(
          shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
          Text(
            info.lines().joinToString("\n"),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
          )
        }
      }
    },
    confirmButton = {
      androidx.compose.material3.TextButton(onClick = { open("Bug: ", Feedback.bugBody(info)) }) { Text("Report a bug") }
    },
    dismissButton = {
      androidx.compose.material3.TextButton(onClick = { open("", Feedback.feedbackBody(info)) }) { Text("Send feedback") }
    },
  )
}

/** What a bug report says about the app and the phone: versions, and the two permissions the app relies on. */
private fun deviceInfo(context: android.content.Context): Feedback.DeviceInfo {
  val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
  val nm = context.getSystemService(android.app.NotificationManager::class.java)
  val am = context.getSystemService(android.app.AlarmManager::class.java)
  val maker = android.os.Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
  val model = android.os.Build.MODEL
  return Feedback.DeviceInfo(
    appVersion = "${pkg.versionName} (${pkg.longVersionCode})",
    android = "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
    device = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model",
    notifications = nm.areNotificationsEnabled(),
    exactAlarms = am.canScheduleExactAlarms(),
  )
}

@Composable
private fun Row(index: Int, count: Int, title: String, detail: String?, onClick: () -> Unit) {
  ListItem(
    onClick = onClick,
    shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    supportingContent = detail?.let { { Text(it) } },
  ) { Text(title) }
}

@Composable
private fun SectionHeaderText(title: String) {
  Text(
    title,
    style = MaterialTheme.typography.titleLargeEmphasized,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
  )
}

/** Version, source, privacy, the disclaimer, and the licenses of the app and its libraries. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  val uris = LocalUriHandler.current
  val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
  // Each file is wrapped at 80 columns: its lines are joined per paragraph so it wraps to the
  // screen, and the list lays out only what's visible.
  val mit = remember { Licenses.paragraphs(context.resources.openRawResource(R.raw.license_mit).bufferedReader().use { it.readText() }) }
  val apache = remember { Licenses.paragraphs(context.resources.openRawResource(R.raw.license_apache_2_0).bufferedReader().use { it.readText() }) }
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("About") },
        navigationIcon = {
          IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        },
      )
    },
  ) { padding ->
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
      verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
      item {
        Text("Aligner Trackr", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
          "Version $version",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 16.dp),
        )
      }
      item { Row(0, 2, "Source code", "MIT License · GitHub") { uris.openUri(SOURCE_URL) } }
      item { Row(1, 2, "Privacy", "Your data stays on this phone") { uris.openUri(PRIVACY_URL) } }
      item {
        Text(
          "Aligner Trackr is not medical software. Follow your orthodontist's instructions for how long to wear your aligners.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
        )
        Spacer(Modifier.height(24.dp))
        SectionHeaderText("Licenses")
        Text(
          "All under the Apache License 2.0, except Google Play services.",
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
        )
      }
      Licenses.libraries.forEachIndexed { i, lib ->
        item { Row(i, Licenses.libraries.size, lib.name, null) { uris.openUri(lib.url) } }
      }
      licenseText("MIT License", mit)
      licenseText("Apache License 2.0", apache)
    }
  }
}

private fun LazyListScope.licenseText(title: String, paragraphs: List<String>) {
  item {
    Spacer(Modifier.height(24.dp))
    SectionHeaderText(title)
  }
  items(paragraphs) { p ->
    Text(
      p,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
  }
}
