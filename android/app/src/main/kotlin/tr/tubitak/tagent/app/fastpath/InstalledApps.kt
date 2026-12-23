package tr.tubitak.tagent.app.fastpath

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tr.tubitak.tagent.core.safety.AppNameMatcher

/**
 * Ana ekranda simgesi olan uygulamaların küçük, önbellekli dizini.
 *
 * `<queries>` içindeki MAIN/LAUNCHER bildirimi sayesinde tüm paketleri görme izni
 * (QUERY_ALL_PACKAGES) gerekmez. Dizin 5 dakikada bir ya da bir arama boş dönünce
 * yenilenir; arama birkaç yüz uygulamada milisaniyeler sürer.
 */
class InstalledApps(context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val context = context.applicationContext

    data class App(val label: String, val packageName: String)

    @Volatile private var cache: List<AppNameMatcher.Candidate<App>> = emptyList()
    @Volatile private var loadedAt = 0L

    suspend fun find(names: List<String>): App? {
        if (clock() - loadedAt > MAX_AGE_MS || cache.isEmpty()) reload()
        return bestOf(names) ?: run {
            // Uygulama az önce kurulmuş olabilir: bir kez yenileyip tekrar dene.
            if (clock() - loadedAt > 2_000) reload()
            bestOf(names)
        }
    }

    /** Önce söylenen ad; yoksa İngilizce karşılığı ("hava durumu" → "Weather"). */
    private fun bestOf(names: List<String>): App? = match(names) ?: match(names.flatMap(AppNameMatcher::englishNames))

    private fun match(names: List<String>): App? = names
        .mapNotNull { AppNameMatcher.best(it, cache) }
        .maxByOrNull { it.score }
        ?.candidate?.value

    private suspend fun reload() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        cache = pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .asSequence()
            .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .map { AppNameMatcher.Candidate(it.label, it) }
            .toList()
        loadedAt = clock()
    }

    private companion object {
        const val MAX_AGE_MS = 5 * 60_000L
    }
}
