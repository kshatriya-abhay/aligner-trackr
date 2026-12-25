package io.github.kshatriyaabhay.alignertrackr.data

import java.net.URLEncoder

/**
 * Feedback goes through a GitHub issue, opened in the browser with its text filled in. The app
 * sends nothing itself: the person sees the whole issue, and can change it, before posting.
 * Bug reports carry the app and phone details that help with a bug, never any removals.
 */
object Feedback {
  data class DeviceInfo(
    val appVersion: String,
    val android: String,
    val device: String,
    val notifications: Boolean,
    val exactAlarms: Boolean,
  ) {
    fun lines() = listOf(
      "App: $appVersion",
      "Android: $android",
      "Phone: $device",
      "Notifications: ${if (notifications) "allowed" else "not allowed"}",
      "Alarms & reminders: ${if (exactAlarms) "allowed" else "not allowed"}",
    )
  }

  fun bugBody(info: DeviceInfo) = buildString {
    appendLine("**What happened?**")
    appendLine()
    appendLine()
    appendLine("**What did you expect to happen?**")
    appendLine()
    appendLine()
    appendLine("**Steps to make it happen again**")
    appendLine("1. ")
    appendLine()
    appendLine("---")
    info.lines().forEach { appendLine("$it  ") } // two spaces: a line break in Markdown
  }.trimEnd()

  fun feedbackBody(info: DeviceInfo) = "\n\n---\nApp: ${info.appVersion}"

  /** The new-issue page of [repo] with [title] and [body] filled in. */
  fun issueUrl(repo: String, title: String, body: String): String {
    fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")
    return "$repo/issues/new?title=${enc(title)}&body=${enc(body)}"
  }
}
