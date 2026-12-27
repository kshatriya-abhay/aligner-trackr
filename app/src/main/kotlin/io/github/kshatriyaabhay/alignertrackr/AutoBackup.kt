package io.github.kshatriyaabhay.alignertrackr

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import io.github.kshatriyaabhay.alignertrackr.data.Backup
import io.github.kshatriyaabhay.alignertrackr.data.TrackerStore
import java.time.LocalDate

/**
 * Exports to the app's folder in Download, daily or weekly. Android needs no permission for files an
 * app makes there itself, and keeps them when the app is uninstalled. There's no timer of its own:
 * it's checked at midnight, on boot and whenever the app opens, so a missed one is caught up.
 */
object AutoBackup {
  const val FOLDER = "Aligner Trackr"
  private const val KEEP = 10
  private val path = "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER/"
  private val files = MediaStore.Downloads.EXTERNAL_CONTENT_URI

  /** Backs up if one is due and there's anything to keep. Off the main thread; false only if saving failed. */
  @Synchronized
  fun runIfDue(context: Context): Boolean {
    val store = TrackerStore(context)
    val state = store.read()
    val today = LocalDate.now()
    if (!state.autoBackup.isDue(state.lastBackupOn, today)) return true
    val backup = Backup.of(state, store.patientName())
    if (backup.isEmpty) return true
    val saved = runCatching { save(context, "aligner-trackr-backup-$today", backup) }.isSuccess
    store.setBackupResult(today.takeIf { saved })
    // Only once the new one is safely there.
    if (saved) runCatching { prune(context) }
    return saved
  }

  private fun save(context: Context, name: String, backup: Backup) {
    val resolver = context.contentResolver
    val earlier = mine(context).filter { it.second.startsWith(name) } // from today already
    val uri = resolver.insert(
      files,
      ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.json")
        put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
        put(MediaStore.MediaColumns.RELATIVE_PATH, path)
      },
    )!!
    try {
      resolver.openOutputStream(uri, "wt")!!.use { it.write(backup.toJson(System.currentTimeMillis()).toByteArray()) }
      // Read back before it counts, and before any older one goes.
      check(resolver.openInputStream(uri)!!.use { backup.matches(it.reader().readText()) })
    } catch (e: Exception) {
      resolver.delete(uri, null, null)
      throw e
    }
    earlier.forEach { resolver.delete(it.first, null, null) }
  }

  /** Keeps the newest [KEEP]. */
  private fun prune(context: Context) =
    mine(context).drop(KEEP).forEach { context.contentResolver.delete(it.first, null, null) }

  /** Backups this install made, newest first. By id, not date: with the
   * clock wrong for a while, dates would put the one just saved last, and prune it. Never the user's own exports or other apps' files. */
  private fun mine(context: Context): List<Pair<Uri, String>> {
    val found = mutableListOf<Pair<Uri, String>>()
    context.contentResolver.query(
      files,
      arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
      "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?",
      arrayOf(path, "aligner-trackr-backup-%", context.packageName),
      "${MediaStore.MediaColumns._ID} DESC",
    )?.use { c -> while (c.moveToNext()) found += ContentUris.withAppendedId(files, c.getLong(0)) to c.getString(1) }
    return found
  }
}
