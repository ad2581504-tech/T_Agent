package tr.tubitak.tagent.app

import android.app.Application

class TAgentApplication : Application() {
    /**
     * İlk kullanımda kurulur. Sistem yalnızca yardımcı hizmeti başlatmak için süreci açtığında
     * (ör. telefon yeniden başlayınca) ayarlar/anahtar deposu gibi şeyler hiç yüklenmez:
     * hizmetin bağlanması uygulamanın geri kalanındaki bir sorundan etkilenmez.
     */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        tr.tubitak.tagent.platform.accessibility.ServiceHealth.record(this, "uygulama süreci başladı")
    }
}
