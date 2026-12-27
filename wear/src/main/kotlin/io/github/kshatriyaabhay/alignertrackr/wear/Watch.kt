package io.github.kshatriyaabhay.alignertrackr.wear

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import io.github.kshatriyaabhay.alignertrackr.sync.Paths
import io.github.kshatriyaabhay.alignertrackr.sync.PhoneState
import io.github.kshatriyaabhay.alignertrackr.sync.Press
import io.github.kshatriyaabhay.alignertrackr.sync.WatchDay
import io.github.kshatriyaabhay.alignertrackr.sync.WatchLog
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The watch's timer. It keeps the phone's last word on today and the presses the phone hasn't
 * confirmed, and shows the two together, so it works out of the phone's range too. Play services
 * delivers the presses when the phone is back, without this app being open.
 */
object Watch {
  private const val KEY_PHONE = "phone"
  private const val KEY_LOG = "log"

  private fun prefs(context: Context): SharedPreferences =
    context.applicationContext.getSharedPreferences("watch", Context.MODE_PRIVATE)

  private fun phone(context: Context): PhoneState? = PhoneState.decode(prefs(context).getString(KEY_PHONE, null))

  private fun log(context: Context): WatchLog = WatchLog.decode(prefs(context).getString(KEY_LOG, null)) ?: WatchLog("", emptyList())

  /** Presses the phone hasn't confirmed. */
  fun pending(context: Context): List<Press> = log(context).presses

  /** Today, or null until the phone app has been heard from. */
  fun day(context: Context, now: Long = System.currentTimeMillis()): WatchDay? =
    phone(context)?.let { WatchDay.of(it, pending(context), now, ZoneId.systemDefault()) }

  /** When the put-back alarm rings: the phone's time, or when it was put off to here and the phone hasn't heard. */
  fun alarmAt(context: Context, day: WatchDay): Long? = day.alarmAt?.let { maxOf(it, log(context).snoozedTo ?: 0L) }

  fun snooze(context: Context, until: Long) {
    prefs(context).edit().putString(KEY_LOG, log(context).copy(snoozedTo = until).encode()).commit()
    send(context)
    Alerts.refresh(context)
  }

  /** Take out ([out]) or put in, now. Nothing if they already are. */
  fun press(context: Context, out: Boolean) {
    val now = System.currentTimeMillis()
    val day = day(context, now) ?: return
    if (out == (day.runningSince != null)) return
    val log = log(context)
    // Always after what it follows, even if the clocks differ by a moment.
    val after = maxOf(day.runningSince ?: 0L, log.presses.maxOfOrNull { it.at } ?: 0L)
    val press = Press(UUID.randomUUID().toString().take(8), out, maxOf(now, after + 1))
    prefs(context).edit().putString(KEY_LOG, log.copy(presses = log.presses + press, snoozedTo = null).encode()).commit()
    send(context)
    Alerts.refresh(context)
  }

  /** On opening the app: tells the phone there's a watch, and reads what it said while this wasn't running. */
  fun hello(context: Context) {
    val app = context.applicationContext
    prefs(app).edit().putString(KEY_LOG, log(app).copy(hello = UUID.randomUUID().toString().take(8)).encode()).commit()
    send(app)
    Wearable.getDataClient(app).getDataItems(Uri.parse("wear://*${Paths.PHONE}")).addOnSuccessListener { items ->
      items.forEach { take(app, it) }
      items.release()
    }
  }

  private fun send(context: Context) {
    val request = PutDataMapRequest.create(Paths.WATCH).apply { dataMap.putString(Paths.KEY, log(context).encode()) }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context).putDataItem(request)
  }

  internal fun take(context: Context, item: DataItem) {
    if (item.uri.path != Paths.PHONE) return
    val text = DataMapItem.fromDataItem(item).dataMap.getString(Paths.KEY)
    val state = PhoneState.decode(text) ?: return
    val log = log(context)
    // Taken over by the phone, or changed there since.
    val snoozedTo = log.snoozedTo.takeIf { state.removals.runningSince != null && state.alarmAt == phone(context)?.alarmAt }
    // One write: the phone's record takes over from the presses it now holds.
    prefs(context).edit()
      .putString(KEY_PHONE, text)
      .putString(KEY_LOG, log.copy(presses = log.presses.filter { it.id !in state.applied }, snoozedTo = snoozedTo).encode())
      .commit()
    Alerts.refresh(context)
  }

  /** Whether the phone itself is reachable, whatever is installed on it. Not on the main thread. */
  fun phoneConnected(context: Context): Boolean =
    runCatching { Tasks.await(Wearable.getNodeClient(context).connectedNodes, 5, TimeUnit.SECONDS).isNotEmpty() }.getOrDefault(false)

  /** Emits whenever anything stored changes. */
  fun changes(context: Context): Flow<Unit> = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
    prefs(context).registerOnSharedPreferenceChangeListener(listener)
    trySend(Unit)
    awaitClose { prefs(context).unregisterOnSharedPreferenceChangeListener(listener) }
  }
}

/** Woken by Play services when the phone app has something new. */
class PhoneListenerService : WearableListenerService() {
  override fun onDataChanged(events: DataEventBuffer) {
    val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
    val done = CountDownLatch(1)
    Handler(Looper.getMainLooper()).post {
      try {
        items.forEach { Watch.take(this, it) }
      } finally {
        done.countDown()
      }
    }
    done.await(10, TimeUnit.SECONDS) // the process may go once this returns
  }
}
