package io.github.kshatriyaabhay.alignertrackr.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/** Everything worth keeping, as an exported file holds it: a readable JSON file with the user's records and settings. */
data class Backup(
  val sessions: List<Session>,
  val runningSince: Long?,
  val tracking: Boolean,
  val begunOn: LocalDate?,
  val journeySince: LocalDate?,
  val sets: SetPlan?,
  val limitMinutes: Int,
  val alarmOn: Boolean,
  val alarmMinutes: Int,
  val setReminderOn: Boolean,
  val setReminderMinute: Int,
  val patientName: String,
  val autoBackup: AutoBackupEvery,
) {
  /** Nothing recorded: not worth an automatic backup, which would push out one that has something. */
  val isEmpty: Boolean get() = sessions.isEmpty() && runningSince == null && sets == null

  /** Whether [text], read back from where this was saved, restores to exactly this. */
  fun matches(text: String): Boolean = parse(text) == Result.Ok(this)

  fun toJson(now: Long): String = JSONObject()
    .put("app", APP)
    .put("version", VERSION)
    .put("exportedAt", Instant.ofEpochMilli(now).toString())
    .put("tracking", tracking)
    .putOpt("trackingBegan", begunOn?.toString())
    .putOpt("alignersSince", journeySince?.toString())
    .put("patientName", patientName)
    .put("dailyLimitMinutes", limitMinutes)
    .put("putBackAlarm", JSONObject().put("on", alarmOn).put("minutes", alarmMinutes))
    .put("setReminder", JSONObject().put("on", setReminderOn).put("minuteOfDay", setReminderMinute))
    .put("autoBackup", autoBackup.name.lowercase())
    .putOpt("sets", sets?.let { JSONObject().put("first", it.firstNumber).put("start", it.start.toString()).put("days", JSONArray(it.days)) })
    .putOpt("outSince", runningSince?.let { Instant.ofEpochMilli(it).toString() })
    .put(
      "removals",
      JSONArray(sessions.map { JSONObject().put("out", Instant.ofEpochMilli(it.start).toString()).put("in", Instant.ofEpochMilli(it.end!!).toString()) }),
    )
    .toString(2)

  sealed interface Result {
    data class Ok(val backup: Backup) : Result

    /** Made by a later version of the app, with a format this one doesn't know. */
    data object Newer : Result

    /** Not an exported file, or a damaged one. Nothing is guessed: one bad entry refuses the whole file. */
    data object Unreadable : Result
  }

  companion object {
    private const val APP = "aligner-trackr"
    const val VERSION = 1

    fun of(s: TrackerState, patientName: String) = Backup(
      sessions = s.sessions,
      runningSince = s.runningSince,
      tracking = s.mode == Mode.TRACKING,
      begunOn = s.begunOn,
      journeySince = s.journeySince,
      sets = s.sets,
      limitMinutes = s.limitMinutes,
      alarmOn = s.alarmOn,
      alarmMinutes = s.alarmMinutes,
      setReminderOn = s.setReminderOn,
      setReminderMinute = s.setReminderMinute,
      patientName = patientName,
      autoBackup = s.autoBackup,
    )

    fun parse(text: String): Result = runCatching {
      val o = JSONObject(text.removePrefix("\uFEFF"))
      if (o.getString("app") != APP) return Result.Unreadable
      if (o.getInt("version") > VERSION) return Result.Newer
      fun time(o: JSONObject, key: String) = Instant.parse(o.getString(key)).toEpochMilli()
      fun day(key: String) = if (o.has(key)) LocalDate.parse(o.getString(key)) else null
      val removals = o.getJSONArray("removals")
      val alarm = o.getJSONObject("putBackAlarm")
      val reminder = o.getJSONObject("setReminder")
      val tracking = o.getBoolean("tracking")
      Result.Ok(
        Backup(
          sessions = List(removals.length()) { i ->
            val r = removals.getJSONObject(i)
            Session(time(r, "out"), time(r, "in")).also { require(it.start > 0 && it.end!! >= it.start) }
          }.sortedBy { it.start },
          runningSince = if (o.has("outSince")) time(o, "outSince").also { require(it > 0) } else null,
          tracking = tracking,
          begunOn = day("trackingBegan").also { require(!tracking || it != null) },
          journeySince = day("alignersSince"),
          sets = if (o.has("sets")) {
            val s = o.getJSONObject("sets")
            val days = s.getJSONArray("days")
            SetPlan(s.getInt("first"), LocalDate.parse(s.getString("start")), List(days.length()) { days.getInt(it) })
          } else {
            null
          },
          limitMinutes = o.getInt("dailyLimitMinutes"),
          alarmOn = alarm.getBoolean("on"),
          alarmMinutes = alarm.getInt("minutes"),
          setReminderOn = reminder.getBoolean("on"),
          setReminderMinute = reminder.getInt("minuteOfDay"),
          patientName = o.getString("patientName"),
          autoBackup = AutoBackupEvery.valueOf(o.getString("autoBackup").uppercase()),
        ),
      )
    }.getOrDefault(Result.Unreadable)
  }
}
