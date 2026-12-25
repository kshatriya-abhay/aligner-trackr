package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class FeedbackTest {
  private val info = Feedback.DeviceInfo("1.1 (3)", "17 (API 37)", "Google Pixel 11", notifications = true, exactAlarms = false)

  @Test fun bugReportsEndWithTheDetails() {
    val body = Feedback.bugBody(info)
    assertTrue(body.startsWith("**What happened?**"))
    assertTrue(body.endsWith("Alarms & reminders: not allowed"))
    assertTrue("Phone: Google Pixel 11  " in body)
  }

  @Test fun theLinkCarriesTitleAndBody() {
    val url = Feedback.issueUrl("https://github.com/o/r", "Bug: ", "A & B\n#1 +")
    assertTrue(url.startsWith("https://github.com/o/r/issues/new?title=Bug%3A%20&body="))
    assertTrue(" " !in url && "+" !in url)
    assertEquals("A & B\n#1 +", URLDecoder.decode(url.substringAfter("body="), Charsets.UTF_8))
  }
}
