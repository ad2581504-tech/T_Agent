package tr.tubitak.tagent.app

import android.content.Context
import android.os.Build
import java.io.File

/**
 * Uygulama çökerse hatayı telefonda bir dosyaya yazar; Ayarlar > Tanılama'da gösterilir ve
 * kopyalanabilir. Böylece USB hata ayıklama olmadan da hatanın nedeni görülebilir.
 * Dosyada kişisel bilgi yoktur: yalnızca hata türü ve kod satırları.
 */
object CrashLog {
    private const val FILE = "son-hata.txt"

    fun install(context: Context) {
        val file = File(context.filesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                file.writeText(
                    buildString {
                        append("Zaman: ").append(java.time.LocalDateTime.now()).append('\n')
                        append("Cihaz: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                        append(" · Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
                        append("İş parçacığı: ").append(thread.name).append('\n')
                        append(error.stackTraceToString().take(6_000))
                    },
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }
}
