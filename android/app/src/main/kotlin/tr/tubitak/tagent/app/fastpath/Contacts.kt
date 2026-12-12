package tr.tubitak.tagent.app.fastpath

import android.content.Context
import android.provider.ContactsContract
import java.util.Locale

/** Rehberde ada göre kişi arama (yalnızca "isimle ara" komutu için, izin verildiyse). Sonuç hiçbir yere gönderilmez. */
internal object Contacts {
    data class Match(val name: String, val number: String)

    private val TR = Locale.forLanguageTag("tr-TR")

    private fun fold(s: String) = s.lowercase(TR).replace('ı', 'i').replace("i̇", "i")
        .replace('ş', 's').replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('ç', 'c').trim()

    fun find(context: Context, candidates: List<String>): Match? {
        val all = runCatching { load(context) }.getOrDefault(emptyList())
        if (all.isEmpty()) return null
        for (c in candidates.map(::fold).filter { it.isNotEmpty() }) {
            // Önce tam ad, sonra adın ilk sözcüğü, sonra adın içinde geçen sözcük ("Kızım Ayşe").
            all.firstOrNull { fold(it.name) == c }?.let { return it }
            all.firstOrNull { fold(it.name).split(' ').firstOrNull() == c }?.let { return it }
            all.firstOrNull { c in fold(it.name).split(' ') }?.let { return it }
            all.firstOrNull { fold(it.name).startsWith(c) && c.length >= 3 }?.let { return it }
        }
        return null
    }

    private fun load(context: Context): List<Match> {
        val out = mutableListOf<Match>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.TIMES_CONTACTED + " DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 5_000) {
                val name = c.getString(0) ?: continue
                val number = c.getString(1) ?: continue
                out += Match(name, number)
            }
        }
        return out.distinctBy { it.name }
    }
}
