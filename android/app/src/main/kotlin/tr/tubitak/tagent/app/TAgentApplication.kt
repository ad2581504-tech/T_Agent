package tr.tubitak.tagent.app

import android.app.Application

class TAgentApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        tr.tubitak.tagent.platform.accessibility.ServiceHealth.record(this, "uygulama süreci başladı")
        container = AppContainer(this)
    }
}
