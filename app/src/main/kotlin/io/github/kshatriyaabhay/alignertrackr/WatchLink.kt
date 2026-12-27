package io.github.kshatriyaabhay.alignertrackr

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import io.github.kshatriyaabhay.alignertrackr.data.DayMath
import io.github.kshatriyaabhay.alignertrackr.data.Mode
import io.github.kshatriyaabhay.alignertrackr.data.TrackerState
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import io.github.kshatriyaabhay.alignertrackr.sync.Paths
import io.github.kshatriyaabhay.alignertrackr.sync.PhoneState
import io.github.kshatriyaabhay.alignertrackr.sync.Removals
import io.github.kshatriyaabhay.alignertrackr.sync.WatchLog
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The phone's end of the watch app (:wear), over Google Play services' Data Layer. The phone keeps
 * the record: it tells the watch about today, and takes over what was pressed there, in range or
 * not. It sends nothing until a watch app has said hello. Without Play services, nothing happens.
 */
object WatchLink {
  /** What was last sent, so the once-a-minute sync doesn't send it again. */
  @Volatile private var sent: String? = null

  fun publish(context: Context, state: TrackerState, now: Long) {
    val store = TrackerStore(context)
    val hello = store.watchHello() ?: return
    if (state.mode == Mode.WELCOME) return
    val zone = ZoneId.systemDefault()
    val text = PhoneState(
      limitMinutes = state.limitMinutes,
      alarmOn = state.alarmOn,
      alarmMinutes = state.alarmMinutes,
      alarmAt = state.alarmAt,
      removals = Removals(DayMath.sessionsOn(DayMath.dayOf(now, zone), state.sessions, now, zone).reversed(), state.runningSince),
      applied = store.appliedPresses(),
      hello = hello,
    ).encode()
    if (text == sent) return
    sent = text
    val request = PutDataMapRequest.create(Paths.PHONE).apply { dataMap.putString(Paths.KEY, text) }.asPutDataRequest().setUrgent()
    Wearable.getDataClient(context).putDataItem(request).addOnFailureListener { sent = null }
  }

  /** Reads what the watch left while this app wasn't there to hear it (just installed, say), or finds the watch app gone. */
  fun catchUp(context: Context) {
    val app = context.applicationContext
    Wearable.getDataClient(app).getDataItems(Uri.parse("wear://*${Paths.WATCH}")).addOnSuccessListener { items ->
      if (items.count == 0) TrackerStore(app).forgetWatch()
      items.forEach { take(app, it) }
      items.release()
    }
  }

  /** On the main thread, as everything that changes the record is. */
  internal fun take(context: Context, item: DataItem) {
    if (item.uri.path != Paths.WATCH) return
    val log = WatchLog.decode(DataMapItem.fromDataItem(item).dataMap.getString(Paths.KEY)) ?: return
    if (TrackerStore(context).takeFromWatch(log, System.currentTimeMillis())) Tracker.sync(context)
  }
}

/** Woken by Play services when the watch app opens or a button is pressed there. */
class WatchListenerService : WearableListenerService() {
  override fun onDataChanged(events: DataEventBuffer) {
    val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.freeze() }
    val done = CountDownLatch(1)
    Handler(Looper.getMainLooper()).post {
      try {
        items.forEach { WatchLink.take(this, it) }
      } finally {
        done.countDown()
      }
    }
    done.await(10, TimeUnit.SECONDS) // the process may go once this returns
  }
}
