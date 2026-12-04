package app.memoclock

import android.app.Application
import app.memoclock.wu.WuJournal
import app.memoclock.alarm.Scheduler
import app.memoclock.state.ClockStore
import app.memoclock.wu.WuLook

class MemoClockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WuJournal.catchCrashes(this)
        ClockStore.init(this)
        Notifications.createChannels(this)
        WuLook.start(this)
        // Belt and braces: re-arm on every start, in case the system dropped
        // something (force-stop, restored backup, …). Idempotent.
        Scheduler.syncAll(this, ClockStore.state.value)
    }
}
