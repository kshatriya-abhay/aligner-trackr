package io.github.kshatriyaabhay.alignertrackr.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Stores sessions in SharedPreferences. Synchronous on purpose: the widget and notification
 * receivers read and write it from onReceive, where there is no time for async I/O.
 */
class TrackerStore(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences("tracker", Context.MODE_PRIVATE)

  fun read(): TrackerState = TrackerState(
    sessions = decode(prefs.getString(KEY_SESSIONS, "") ?: ""),
    runningSince = prefs.getLong(KEY_RUNNING, 0L).takeIf { it > 0 },
    limitMinutes = prefs.getInt(KEY_LIMIT, DEFAULT_LIMIT_MINUTES),
  )

  @Synchronized
  fun start(now: Long) {
    if (read().isRunning) return
    prefs.edit().putLong(KEY_RUNNING, now).commit()
  }

  @Synchronized
  fun stop(now: Long) {
    val state = read()
    val since = state.runningSince ?: return
    val kept = prune(state.sessions + Session(since, maxOf(now, since)), now)
    prefs.edit().putString(KEY_SESSIONS, encode(kept)).remove(KEY_RUNNING).commit()
  }

  @Synchronized
  fun replace(old: Session, new: Session?) {
    val state = read()
    if (old.end == null) {
      // Editing the running session: only its start can move.
      if (new == null) prefs.edit().remove(KEY_RUNNING).commit()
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

  fun setLimitMinutes(minutes: Int) {
    prefs.edit().putInt(KEY_LIMIT, minutes.coerceIn(15, 6 * 60)).commit()
  }

  fun changes(): Flow<TrackerState> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
    prefs.registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
  }

  private fun prune(list: List<Session>, now: Long): List<Session> {
    val cutoff = now - KEEP_DAYS * 24 * 3_600_000L
    return list.filter { (it.end ?: now) > cutoff }.sortedBy { it.start }
  }

  companion object {
    const val DEFAULT_LIMIT_MINUTES = 120
    private const val KEEP_DAYS = 60
    private const val KEY_SESSIONS = "sessions"
    private const val KEY_RUNNING = "running_since"
    private const val KEY_LIMIT = "limit_minutes"
    private const val KEY_LIVE_DISMISSED = "live_dismissed_for"
    private const val KEY_PATIENT = "patient_name"

    fun encode(list: List<Session>): String = list.joinToString(";") { "${it.start}-${it.end}" }

    fun decode(raw: String): List<Session> = raw.split(';').mapNotNull { part ->
      val bits = part.split('-')
      val start = bits.getOrNull(0)?.toLongOrNull()
      val end = bits.getOrNull(1)?.toLongOrNull()
      if (start != null && end != null) Session(start, end) else null
    }
  }
}
