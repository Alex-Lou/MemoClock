package app.memoclock.wu

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import app.memoclock.alarm.Alarm
import app.memoclock.ring.Ringing
import app.memoclock.state.ClockStore

/**
 * Tells WuOS (our launcher) when an alarm is snoozed, so its « Prochain
 * réveil » card can show the snooze. Read-only, WuOS only.
 *   content://app.memoclock.snooze/snooze   no row, or one row: Snooze.COLUMNS
 */
class SnoozeProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        if (callingPackage != WUOS || uri.path != "/snooze") return null
        val context = context ?: return null
        ClockStore.init(context)
        val cursor = MatrixCursor(Snooze.COLUMNS.toTypedArray(), 1)
        Snooze.row(ClockStore.state.value.alarms, System.currentTimeMillis())?.let { cursor.addRow(it.toTypedArray()) }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    private companion object {
        const val WUOS = "app.wuos"
    }
}

/** The snooze shared with WuOS (version 1). Plain Kotlin, tested. */
object Snooze {
    val COLUMNS = listOf("version", "until", "length", "label")

    /** The snooze that rings first, or null when none is running. */
    fun row(alarms: List<Alarm>, now: Long): List<Any>? {
        val alarm = alarms.filter { it.enabled && (it.snoozedUntil ?: 0L) > now }.minByOrNull { it.snoozedUntil!! } ?: return null
        return listOf(1, alarm.snoozedUntil!!, Ringing.SNOOZE_MS, alarm.label)
    }
}
