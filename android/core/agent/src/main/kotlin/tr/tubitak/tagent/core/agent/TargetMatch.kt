package tr.tubitak.tagent.core.agent

import java.util.Locale

/**
 * Hedef tarifini ("Ara düğmesi", "Mesaj") ekrandaki öğe adlarıyla eşleştirir. Önce tam eşleşme, sonra baş/son
 * eşleşmesi, sonra içerme. Aynı puanda iç içe olmayan birden çok öğe varsa tahmin etmez (`null`).
 */
object TargetMatch {
    private val TR = Locale.forLanguageTag("tr-TR")
    private val ROLE_WORDS = listOf(
        "düğmesi", "düğme", "butonu", "buton", "simgesi", "simge", "sekmesi", "sekme", "menüsü", "alanı", "kutusu",
        "bağlantısı", "öğesi", "seçeneği", "button", "tab", "icon", "field",
    )

    private fun norm(s: String): String =
        s.lowercase(TR).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    fun find(target: String?, elements: List<UiElement>): UiElement? {
        var t = norm(target ?: return null)
        ROLE_WORDS.firstOrNull { t.endsWith(" $it") }?.let { t = t.removeSuffix(it).trim() }
        if (t.length < 2) return null
        fun score(e: UiElement): Int = listOfNotNull(e.text, e.hint).maxOfOrNull { raw ->
            val n = norm(raw)
            when {
                n.isEmpty() -> 0
                n == t -> 3
                n.length >= 3 && (n.startsWith(t) || t.startsWith(n)) -> 2
                t.length >= 3 && t in n -> 1
                else -> 0
            }
        } ?: 0
        val scored = elements.map { it to score(it) }.filter { it.second > 0 }
        val top = scored.maxOfOrNull { it.second } ?: return null
        val tied = scored.filter { it.second == top }.map { it.first }
        val smallest = tied.minBy { (it.right - it.left).toLong() * (it.bottom - it.top) }
        val cx = (smallest.left + smallest.right) / 2
        val cy = (smallest.top + smallest.bottom) / 2
        // Düğme ve içindeki yazı gibi iç içe öğeler aynı hedeftir; ayrı yerlerdeki eşler belirsizdir.
        return smallest.takeIf { tied.all { e -> cx in e.left..e.right && cy in e.top..e.bottom } }
    }
}
