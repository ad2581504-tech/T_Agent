package tr.tubitak.tagent.app

import android.content.Context
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Son görevlerin adım adım kaydı (Tanılama'da gösterilir): her turda önde hangi uygulama vardı, kaç öğe
 * okundu, yapay zekâ ne kadar sürede ne dedi, adım oldu mu. Görev metni, ekrandaki yazılar ve kişisel
 * bilgiler yazılmaz. Böylece "uygulama açıldı ama devam etmedi" gibi sorunlar USB olmadan görülebilir.
 */
class TaskLog(context: Context) {
    private val file = File(context.applicationContext.filesDir, "gorev-gunlugu.txt")
    private val time = DateTimeFormatter.ofPattern("HH:mm:ss")

    @Synchronized
    fun add(line: String) {
        runCatching {
            val entry = "${LocalTime.now().format(time)} $line"
            val lines = (if (file.exists()) file.readLines() else emptyList()) + entry
            file.writeText(lines.takeLast(MAX_LINES).joinToString("\n"))
        }
    }

    @Synchronized
    fun read(): String? = runCatching { file.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()

    private companion object {
        const val MAX_LINES = 60
    }
}
