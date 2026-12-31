package ir.ghabz.app

import android.app.Application
import ir.ghabz.app.data.Store
import ir.ghabz.app.out.DailyWorker
import ir.ghabz.app.out.Notify

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notify.channels(this)
        runCatching { DailyWorker.schedule(this) }
    }
}
