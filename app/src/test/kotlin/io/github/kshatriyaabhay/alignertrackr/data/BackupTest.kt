package io.github.kshatriyaabhay.alignertrackr.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BackupTest {
  private val full = Backup(
    sessions = listOf(Session(1_765_000_000_123, 1_765_000_900_456), Session(1_765_100_000_000, 1_765_100_000_000)),
    runningSince = 1_765_200_000_789,
    tracking = true,
    begunOn = LocalDate.of(2025, 12, 1),
    journeySince = LocalDate.of(2025, 11, 1),
    sets = SetPlan(3, LocalDate.of(2025, 11, 30), listOf(10, 7, 12)),
    limitMinutes = 150,
    alarmOn = false,
    alarmMinutes = 45,
    setReminderOn = true,
    setReminderMinute = 555,
    patientName = "Zoë \"Z\" O'Neil",
    autoBackup = AutoBackupEvery.WEEKLY,
  )

  @Test fun everythingComesBack() {
    assertEquals(Backup.Result.Ok(full), Backup.parse(full.toJson(0)))
  }

  @Test fun emptyExplorerComesBack() {
    val b = full.copy(sessions = emptyList(), runningSince = null, tracking = false, begunOn = null, journeySince = null, sets = null, patientName = "")
    assertEquals(Backup.Result.Ok(b), Backup.parse(b.toJson(0)))
  }

  @Test fun otherFilesAreRefused() {
    listOf("", "hello", "[]", "{}", """{"app":"other","version":1}""", full.toJson(0).dropLast(40)).forEach {
      assertEquals(it, Backup.Result.Unreadable, Backup.parse(it))
    }
  }

  @Test fun oneBadEntryRefusesTheFile() {
    val json = full.toJson(0)
    assertEquals(Backup.Result.Unreadable, Backup.parse(json.replaceFirst("\"out\": \"2025", "\"out\": \"2027"))) // out after in
    assertEquals(Backup.Result.Unreadable, Backup.parse(json.replaceFirst("\"out\": \"2025", "\"out\": \"x")))
    assertEquals(Backup.Result.Unreadable, Backup.parse(json.replace("\"first\": 3", "\"first\": 0")))
  }

  @Test fun readBackMustMatch() {
    val json = full.toJson(0)
    assertEquals(true, full.matches(json))
    assertEquals(false, full.matches(json.dropLast(2)))
    assertEquals(false, full.matches(full.copy(limitMinutes = 60).toJson(0)))
  }

  @Test fun emptyMeansNothingRecorded() {
    val none = full.copy(sessions = emptyList(), runningSince = null, sets = null)
    assertEquals(true, none.isEmpty)
    assertEquals(false, none.copy(runningSince = 1).isEmpty)
    assertEquals(false, none.copy(sets = full.sets).isEmpty)
  }

  @Test fun automaticBackupsAreDue() {
    val day = LocalDate.of(2026, 12, 27)
    assertEquals(false, AutoBackupEvery.OFF.isDue(null, day))
    assertEquals(true, AutoBackupEvery.WEEKLY.isDue(null, day))
    assertEquals(false, AutoBackupEvery.DAILY.isDue(day, day))
    assertEquals(true, AutoBackupEvery.DAILY.isDue(day.minusDays(1), day))
    assertEquals(false, AutoBackupEvery.WEEKLY.isDue(day.minusDays(6), day))
    assertEquals(true, AutoBackupEvery.WEEKLY.isDue(day.minusDays(7), day))
    assertEquals(true, AutoBackupEvery.WEEKLY.isDue(day.plusDays(1), day)) // the clock went back
  }

  @Test fun laterFormatIsNamedAsSuch() {
    assertEquals(Backup.Result.Newer, Backup.parse(full.toJson(0).replace("\"version\": 1", "\"version\": 2")))
  }
}
