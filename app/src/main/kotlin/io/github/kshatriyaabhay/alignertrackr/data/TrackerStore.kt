package io.github.kshatriyaabhay.alignertrackr.data

import android.content.Context
import android.content.SharedPreferences
import io.github.kshatriyaabhay.alignertrackr.sync.Removals
import io.github.kshatriyaabhay.alignertrackr.sync.WatchLog
import io.github.kshatriyaabhay.alignertrackr.sync.with
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Stores sessions in SharedPreferences. Synchronous on purpose: the widget and notification
 * receivers read and write it from onReceive, where there is no time for async I/O.
 */
class TrackerStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("tracker", Context.MODE_PRIVATE)

  fun read(): TrackerState {
    val begun = day(KEY_BEGUN)
    val journey = day(KEY_JOURNEY_SINCE)
    return TrackerState(
      sessions = decode(prefs.getString(KEY_SESSIONS, "") ?: ""),
      runningSince = prefs.getLong(KEY_RUNNING, 0L).takeIf { it > 0 },
      limitMinutes = prefs.getInt(KEY_LIMIT, DEFAULT_LIMIT_MINUTES),
      // Unset on a fresh install and on one updated from 1.0: both see the welcome screen.
      mode = prefs.getString(KEY_MODE, null)?.let { runCatching { Mode.valueOf(it) }.getOrNull() } ?: Mode.WELCOME,
      trackingSince = trackingSince(begun, journey),
      journeySince = journey,
      begunOn = begun,
      alarmOn = prefs.getBoolean(KEY_ALARM_ON, true),
      alarmMinutes = prefs.getInt(KEY_ALARM_MINUTES, DEFAULT_ALARM_MINUTES),
      alarmAt = prefs.getLong(KEY_ALARM_AT, 0L).takeIf { it > 0 },
      sets = setPlan(),
      setReminderOn = prefs.getBoolean(KEY_SET_REMINDER_ON, false),
      setReminderMinute = prefs.getInt(KEY_SET_REMINDER_MINUTE, 9 * 60),
      stillOutAt = prefs.getLong(KEY_STILL_OUT, 0L).takeIf { it > 0 },
      autoBackup = prefs.getString(KEY_AUTO_BACKUP, null)?.let { runCatching { AutoBackupEvery.valueOf(it) }.getOrNull() } ?: AutoBackupEvery.OFF,
      lastBackupOn = day(KEY_LAST_BACKUP),
      backupFailed = prefs.getBoolean(KEY_BACKUP_FAILED, false),
      watchPaired = watchHello() != null,
    )
  }

  private fun day(key: String): LocalDate? =
    prefs.getLong(key, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)

  /** Try the app out: everything works, and nothing counts until [beginTracking]. */
  fun explore() {
    prefs.edit().putString(KEY_MODE, Mode.EXPLORE.name).commit()
  }

  /**
   * Start tracking for real, with aligners worn from [journeySince] (past, today or future). With
   * [keepRecords] (an install updated from 1.0, choosing on the welcome screen) the removals logged
   * so far stay and the app counts as tracking from the first of them; otherwise they're cleared
   * and it tracks from [today].
   */
  @Synchronized
  fun beginTracking(journeySince: LocalDate, today: LocalDate, zone: ZoneId, keepRecords: Boolean) {
    val begun = (if (keepRecords) firstLoggedDay(zone) else null)?.coerceAtMost(today) ?: today
    val edit = prefs.edit()
      .putString(KEY_MODE, Mode.TRACKING.name)
      .putLong(KEY_BEGUN, begun.toEpochDay())
      .putLong(KEY_JOURNEY_SINCE, journeySince.toEpochDay())
    // Removals kept from 1.0 (only 1.0 had removals before the welcome screen): an update.
    if (keepRecords && firstLoggedDay(zone) != null) edit.putBoolean(KEY_UPDATED_FROM_ONE, true)
    if (!keepRecords) edit.remove(KEY_SESSIONS).remove(KEY_RUNNING).remove(KEY_LIVE_DISMISSED).remove(KEY_ALARM_AT)
    edit.commit()
  }

  /** Change when the aligners started (or will). Logged removals are untouched. */
  fun setJourneySince(day: LocalDate) {
    prefs.edit().putLong(KEY_JOURNEY_SINCE, day.toEpochDay()).commit()
  }

  /** The aligner sets, if set up. */
  fun setPlan(): SetPlan? = SetPlan.decode(prefs.getString(KEY_SETS, null))

  fun setSetPlan(plan: SetPlan?) {
    prefs.edit().apply { if (plan == null) remove(KEY_SETS) else putString(KEY_SETS, plan.encode()) }.commit()
  }

  /** The day of the earliest removal logged so far, or null if there are none. */
  fun firstLoggedDay(zone: ZoneId): LocalDate? = read().allSessions().minOfOrNull { it.start }?.let { DayMath.dayOf(it, zone) }

  @Synchronized
  fun start(now: Long) {
    val state = read()
    if (state.isRunning) return
    val edit = prefs.edit().putLong(KEY_RUNNING, now)
    if (state.alarmOn) edit.putLong(KEY_ALARM_AT, now + state.alarmMinutes * 60_000L) else edit.remove(KEY_ALARM_AT)
    edit.commit()
  }

  @Synchronized
  fun stop(now: Long) {
    val state = read()
    val since = state.runningSince ?: return
    finish(Session(since, maxOf(now, since)))
  }

  /** Ends the running removal as [session]: with the time it was really put back, if that was forgotten. */
  @Synchronized
  fun finish(session: Session) {
    val state = read()
    if (!state.isRunning || session.end == null) return
    val all = (state.sessions + session).sortedBy { it.start }
    prefs.edit().putString(KEY_SESSIONS, encode(all)).remove(KEY_RUNNING).remove(KEY_ALARM_AT).remove(KEY_STILL_OUT).commit()
  }

  /** The user says the aligners are still out: ask again later (see TrackerState.checkAt). */
  fun confirmStillOut(now: Long) {
    prefs.edit().putLong(KEY_STILL_OUT, now).commit()
  }

  @Synchronized
  fun replace(old: Session, new: Session?) {
    val state = read()
    if (old.end == null) {
      // Editing the running session: only its start can move.
      if (new == null) prefs.edit().remove(KEY_RUNNING).remove(KEY_ALARM_AT).commit()
      else prefs.edit().putLong(KEY_RUNNING, new.start).commit()
      return
    }
    val list = state.sessions.toMutableList()
    list.remove(old)
    if (new != null) list.add(new)
    prefs.edit().putString(KEY_SESSIONS, encode(list.sortedBy { it.start })).commit()
  }

  /** Adds a finished session logged after the fact (forgot to start the timer). */
  @Synchronized
  fun add(session: Session) {
    if (session.end == null) return
    prefs.edit().putString(KEY_SESSIONS, encode((read().sessions + session).sortedBy { it.start })).commit()
  }

  /** Replaces the records and settings with [b]'s, all in one write. A removal running in the file keeps running. */
  @Synchronized
  fun restore(b: Backup, now: Long) {
    val edit = prefs.edit()
      .putString(KEY_SESSIONS, encode(b.sessions))
      .putString(KEY_MODE, (if (b.tracking) Mode.TRACKING else Mode.EXPLORE).name)
      .putInt(KEY_LIMIT, b.limitMinutes.coerceIn(15, 6 * 60))
      .putBoolean(KEY_ALARM_ON, b.alarmOn)
      .putInt(KEY_ALARM_MINUTES, b.alarmMinutes.coerceIn(5, 180))
      .putBoolean(KEY_SET_REMINDER_ON, b.setReminderOn)
      .putInt(KEY_SET_REMINDER_MINUTE, b.setReminderMinute.coerceIn(0, 24 * 60 - 1))
      .putString(KEY_PATIENT, b.patientName)
      .putString(KEY_AUTO_BACKUP, b.autoBackup.name)
      .remove(KEY_ALARM_AT).remove(KEY_STILL_OUT).remove(KEY_LIVE_DISMISSED)
    fun day(key: String, day: LocalDate?) = if (day == null) edit.remove(key) else edit.putLong(key, day.toEpochDay())
    day(KEY_BEGUN, b.begunOn)
    day(KEY_JOURNEY_SINCE, b.journeySince)
    if (b.sets == null) edit.remove(KEY_SETS) else edit.putString(KEY_SETS, b.sets.encode())
    val running = b.runningSince?.takeIf { it <= now }
    if (running == null) edit.remove(KEY_RUNNING) else edit.putLong(KEY_RUNNING, running)
    edit.commit()
  }

  /** What the watch app last said hello with, or null if there has never been one. */
  fun watchHello(): String? = prefs.getString(KEY_WATCH_HELLO, null)

  /** The watch app is gone (its data goes with it). Its next hello pairs it again. */
  fun forgetWatch() {
    prefs.edit().remove(KEY_WATCH_HELLO).commit()
  }

  /** The ids of the latest presses taken over from the watch. */
  fun appliedPresses(): List<String> = (prefs.getString(KEY_APPLIED, "") ?: "").split(',').filter { it.isNotEmpty() }

  /** Adds the presses in [log] that haven't been yet (see Removals.with). True if anything in it was new. */
  @Synchronized
  fun takeFromWatch(log: WatchLog, now: Long): Boolean {
    val applied = appliedPresses()
    val new = log.presses.filter { it.id !in applied }
    val snoozed = log.snoozedTo?.takeIf { it > now && it != prefs.getLong(KEY_WATCH_SNOOZE, 0L) }
    if (new.isEmpty() && snoozed == null && log.hello == watchHello()) return false
    val state = read()
    val merged = Removals(state.sessions, state.runningSince).with(new, now)
    val edit = prefs.edit()
      .putString(KEY_WATCH_HELLO, log.hello)
      .putString(KEY_APPLIED, (applied + new.map { it.id }).takeLast(maxOf(50, log.presses.size)).joinToString(","))
      .putString(KEY_SESSIONS, encode(merged.done))
    val since = merged.runningSince
    if (since == null) {
      edit.remove(KEY_RUNNING).remove(KEY_ALARM_AT).remove(KEY_STILL_OUT)
    } else if (since != state.runningSince) {
      edit.putLong(KEY_RUNNING, since).remove(KEY_STILL_OUT)
      // Heard of late, its alarm may be past: the watch has rung then.
      val alarm = since + state.alarmMinutes * 60_000L
      if (state.alarmOn && alarm > now) edit.putLong(KEY_ALARM_AT, alarm) else edit.remove(KEY_ALARM_AT)
    }
    // Once each: changing the alarm on the phone afterwards wins.
    if (since != null && snoozed != null) edit.putLong(KEY_ALARM_AT, snoozed).putLong(KEY_WATCH_SNOOZE, snoozed)
    edit.commit()
    return true
  }

  /** The removal (by start time) whose Live Update the user swiped away, so it isn't reposted. */
  fun liveDismissedFor(): Long = prefs.getLong(KEY_LIVE_DISMISSED, 0L)

  fun setLiveDismissedFor(runningSince: Long) {
    prefs.edit().putLong(KEY_LIVE_DISMISSED, runningSince).commit()
  }

  /** Last patient name typed into the share dialog, so it doesn't have to be retyped. */
  fun patientName(): String = prefs.getString(KEY_PATIENT, "") ?: ""

  fun setPatientName(name: String) {
    prefs.edit().putString(KEY_PATIENT, name.trim()).apply()
  }

  /** Remind on each set's first day, at [minuteOfDay] past midnight. */
  fun setSetReminder(on: Boolean, minuteOfDay: Int) {
    prefs.edit().putBoolean(KEY_SET_REMINDER_ON, on).putInt(KEY_SET_REMINDER_MINUTE, minuteOfDay.coerceIn(0, 24 * 60 - 1)).commit()
  }

  /** Turning it on makes the next check back up at once. */
  fun setAutoBackup(every: AutoBackupEvery) {
    val edit = prefs.edit().putString(KEY_AUTO_BACKUP, every.name).remove(KEY_BACKUP_FAILED)
    if (read().autoBackup == AutoBackupEvery.OFF) edit.remove(KEY_LAST_BACKUP)
    edit.commit()
  }

  /** Saved [on] that day, or null if it failed: then the last good day stays, and it's still due. */
  fun setBackupResult(on: LocalDate?) {
    val edit = prefs.edit().putBoolean(KEY_BACKUP_FAILED, on == null)
    if (on != null) edit.putLong(KEY_LAST_BACKUP, on.toEpochDay())
    edit.commit()
  }

  /** Turn the automatic put-back alarm on or off (for future removals). */
  fun setAlarmOn(on: Boolean) {
    prefs.edit().putBoolean(KEY_ALARM_ON, on).commit()
  }

  fun setAlarmMinutes(minutes: Int) {
    prefs.edit().putInt(KEY_ALARM_MINUTES, minutes.coerceIn(5, 180)).commit()
  }

  /** Set, move (snooze) or cancel ([at] null) the current removal's put-back alarm. */
  @Synchronized
  fun setAlarmAt(at: Long?) {
    if (at != null && !read().isRunning) return
    if (at == null) prefs.edit().remove(KEY_ALARM_AT).commit() else prefs.edit().putLong(KEY_ALARM_AT, at).commit()
  }

  fun setLimitMinutes(minutes: Int) {
    val edit = prefs.edit().putInt(KEY_LIMIT, minutes.coerceIn(15, 6 * 60))
    // Back at or under the usual limit: raising it again warns again.
    if (minutes <= DEFAULT_LIMIT_MINUTES) edit.remove(KEY_LIMIT_WARNING_DISMISSED)
    edit.commit()
  }

  /** One-time feature hints already shown and dismissed, or made moot by using the feature. */
  fun hintsSeen(): Set<String> = (prefs.getString(KEY_HINTS_SEEN, "") ?: "").split(',').filter { it.isNotEmpty() }.toSet()

  @Synchronized
  fun markHintSeen(hint: String) {
    val seen = hintsSeen()
    if (hint !in seen) prefs.edit().putString(KEY_HINTS_SEEN, (seen + hint).joinToString(",")).commit()
  }

  /** Set when an install updated from 1.0 begins tracking with the removals it had: it gets a What's new hint. */
  fun updatedFromOne(): Boolean = prefs.getBoolean(KEY_UPDATED_FROM_ONE, false)

  /** Whether the "check with your dentist" note for a limit over 2 hours was dismissed. */
  fun limitWarningDismissed(): Boolean = prefs.getBoolean(KEY_LIMIT_WARNING_DISMISSED, false)

  fun dismissLimitWarning() {
    prefs.edit().putBoolean(KEY_LIMIT_WARNING_DISMISSED, true).commit()
  }

  fun changes(): Flow<TrackerState> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  companion object {
    const val DEFAULT_LIMIT_MINUTES = 120
    const val DEFAULT_ALARM_MINUTES = 30
    private const val KEY_SESSIONS = "sessions"
    private const val KEY_RUNNING = "running_since"
    private const val KEY_LIMIT = "limit_minutes"
    private const val KEY_LIVE_DISMISSED = "live_dismissed_for"
    private const val KEY_PATIENT = "patient_name"
    private const val KEY_MODE = "mode"
    private const val KEY_BEGUN = "begun_on"
    private const val KEY_ALARM_ON = "alarm_on"
    private const val KEY_SET_REMINDER_ON = "set_reminder_on"
    private const val KEY_SET_REMINDER_MINUTE = "set_reminder_minute"
    private const val KEY_HINTS_SEEN = "hints_seen"
    private const val KEY_UPDATED_FROM_ONE = "updated_from_1_0"
    private const val KEY_LIMIT_WARNING_DISMISSED = "limit_warning_dismissed"
    private const val KEY_ALARM_MINUTES = "alarm_minutes"
    private const val KEY_ALARM_AT = "alarm_at"
    private const val KEY_JOURNEY_SINCE = "journey_since"
    private const val KEY_SETS = "sets"
    private const val KEY_AUTO_BACKUP = "auto_backup"
    private const val KEY_LAST_BACKUP = "last_backup_on"
    private const val KEY_BACKUP_FAILED = "backup_failed"
    private const val KEY_WATCH_HELLO = "watch_hello"
    private const val KEY_WATCH_SNOOZE = "watch_snooze"
    private const val KEY_APPLIED = "watch_applied"
    private const val KEY_STILL_OUT = "still_out_at"

    /**
     * The first day that counts: the journey's start, but never before the app began tracking, as
     * earlier days weren't recorded. A future journey start counts from that day.
     */
    fun trackingSince(begunOn: LocalDate?, journeySince: LocalDate?): LocalDate? =
      if (begunOn == null) null else maxOf(begunOn, journeySince ?: begunOn)

    fun encode(list: List<Session>): String = list.joinToString(";") { "${it.start}-${it.end}" }

    fun decode(raw: String): List<Session> = raw.split(';').mapNotNull { part ->
      val bits = part.split('-')
      val start = bits.getOrNull(0)?.toLongOrNull()
      val end = bits.getOrNull(1)?.toLongOrNull()
      if (start != null && end != null) Session(start, end) else null
    }
  }
}
