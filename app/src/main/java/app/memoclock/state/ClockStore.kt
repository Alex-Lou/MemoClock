package app.memoclock.state

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import app.memoclock.alarm.Alarm
import app.memoclock.alarm.Scheduler
import app.memoclock.timer.CountdownTimer
import app.memoclock.timer.Stopwatch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ClockState(
    val alarms: List<Alarm> = emptyList(),
    val timers: List<CountdownTimer> = emptyList(),
    val stopwatch: Stopwatch = Stopwatch(),
    /** "neo" (night) or "scrapbook" (paper), as in Kit-nNote. */
    val theme: String = "neo",
    /** Follow WuOS's theme and fonts when WuOS is there (else [theme]). */
    val followWuos: Boolean = true,
    val nextId: Int = 1,
)

/**
 * The single source of truth: alarms, timers, stopwatch and the theme, held
 * in memory (observed by the UI) and written to one JSON file on each change.
 *
 * The file lives in device-protected storage, readable before the phone is
 * first unlocked after a reboot, so alarms are re-armed even then. Every
 * change also re-syncs what AlarmManager holds ([Scheduler.sync]).
 */
object ClockStore {
    private const val TAG = "ClockStore"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private lateinit var appContext: Context
    private lateinit var file: AtomicFile
    private val _state = MutableStateFlow(ClockState())
    val state: StateFlow<ClockState> = _state.asStateFlow()

    /** Idempotent; called by the Application, and by receivers/services first. */
    @Synchronized
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val storage = appContext.createDeviceProtectedStorageContext()
        file = AtomicFile(File(storage.filesDir, "clock.json"))
        _state.value = load()
    }

    private fun load(): ClockState = try {
        if (!file.baseFile.exists()) ClockState()
        else json.decodeFromString(ClockState.serializer(), file.readFully().decodeToString())
    } catch (e: Exception) {
        // A broken file must never stop alarms from loading: start clean but log it.
        Log.e(TAG, "could not read clock.json, starting empty", e)
        ClockState()
    }

    /** Apply a change, save it, and update the scheduled alarms. */
    @Synchronized
    fun update(transform: (ClockState) -> ClockState) {
        val old = _state.value
        val new = transform(old)
        if (new == old) return
        _state.value = new
        save(new)
        Scheduler.sync(appContext, old, new)
    }

    /** A new unique id (alarms and timers share the sequence). */
    @Synchronized
    fun takeId(): Int {
        val id = _state.value.nextId
        update { it.copy(nextId = id + 1) }
        return id
    }

    private fun save(state: ClockState) {
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(ClockState.serializer(), state).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            Log.e(TAG, "could not save clock.json", e)
        }
    }

    // ---- Small helpers used across screens and receivers ----

    fun alarm(id: Int): Alarm? = _state.value.alarms.firstOrNull { it.id == id }
    fun timer(id: Int): CountdownTimer? = _state.value.timers.firstOrNull { it.id == id }

    fun upsertAlarm(alarm: Alarm) = update { s ->
        val exists = s.alarms.any { it.id == alarm.id }
        s.copy(alarms = if (exists) s.alarms.map { if (it.id == alarm.id) alarm else it } else s.alarms + alarm)
    }

    fun removeAlarm(id: Int) = update { s -> s.copy(alarms = s.alarms.filterNot { it.id == id }) }

    fun upsertTimer(timer: CountdownTimer) = update { s ->
        val exists = s.timers.any { it.id == timer.id }
        s.copy(timers = if (exists) s.timers.map { if (it.id == timer.id) timer else it } else s.timers + timer)
    }

    fun removeTimer(id: Int) = update { s -> s.copy(timers = s.timers.filterNot { it.id == id }) }
}
