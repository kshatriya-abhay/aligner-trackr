package io.github.kshatriyaabhay.alignertrackr.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LicensesTest {
  @Test
  fun `paragraphs are joined into single lines`() {
    val text = "  1. Definitions.\n\n      \"License\" shall mean the terms\n      and conditions.\n\n\n   2. Grant.\n"
    assertEquals(listOf("1. Definitions.", "\"License\" shall mean the terms and conditions.", "2. Grant."), Licenses.paragraphs(text))
  }

  @Test
  fun `the bundled MIT license is the repo's LICENSE`() {
    // Tests run in app/; the raw copy must not drift from the repo's license.
    assertEquals(File("../LICENSE").readText(), File("src/main/res/raw/license_mit.txt").readText())
  }

  @Test
  fun `the bundled Apache license is the full text`() {
    val text = File("src/main/res/raw/license_apache_2_0.txt").readText()
    assertTrue(text.contains("Version 2.0, January 2004"))
    assertTrue(text.contains("END OF TERMS AND CONDITIONS"))
  }
}
