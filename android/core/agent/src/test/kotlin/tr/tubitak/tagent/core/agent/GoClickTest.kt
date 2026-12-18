package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.zip.GZIPInputStream

/** Beklenen kimlikler Python `tokenizers` 0.22 ile aynı tokenizer.json'dan üretildi. */
class GoClickTest {
    private val bpe by lazy {
        val res = javaClass.getResourceAsStream("/goclick/tokenizer.json.gz")!!
        ByteLevelBpe(GZIPInputStream(res).readBytes().toString(Charsets.UTF_8))
    }

    @Test
    fun `tokenizer matches the reference ids`() {
        val cases = listOf(
            "Gönder düğmesi" to intArrayOf(0, 725, 196, 4550, 118, 22382, 35, 41135, 10330, 385, 2768, 26828, 12579, 118, 36, 48293, 5, 1312, 34721, 9, 5, 1002, 43, 2),
            "Ayarlar  simgesi" to intArrayOf(0, 725, 196, 4550, 118, 22382, 35, 5847, 11278, 271, 1437, 16207, 5641, 118, 36, 48293, 5, 1312, 34721, 9, 5, 1002, 43, 2),
            "\"Kaydet\" düğmesine tıkla" to intArrayOf(0, 725, 196, 4550, 118, 22382, 35, 22, 28421, 17701, 113, 385, 2768, 26828, 12579, 833, 326, 10031, 330, 2560, 36, 48293, 5, 1312, 34721, 9, 5, 1002, 43, 2),
            "İŞĞÜÇÖ ışığüçö 123 — test\t" to intArrayOf(0, 725, 196, 4550, 118, 22382, 35, 4236, 7487, 1277, 17772, 649, 17772, 3849, 48, 3849, 6382, 3849, 25448, 1437, 10031, 5235, 10031, 26828, 2768, 3381, 3671, 17072, 93, 1296, 36, 48293, 5, 1312, 34721, 9, 5, 1002, 43, 2),
            "menü ⋮ 3 nokta" to intArrayOf(0, 725, 196, 4550, 118, 22382, 35, 604, 2768, 14333, 13859, 2840, 155, 295, 1638, 4349, 36, 48293, 5, 1312, 34721, 9, 5, 1002, 43, 2),
        )
        for ((q, ids) in cases) assertThat(bpe.encode(GoClickText.prompt(q)).toList()).containsExactlyElementsIn(ids.toList()).inOrder()
    }

    @Test
    fun `loc tokens decode to normalized points`() {
        assertThat(bpe.token(50269)).isEqualTo("<loc_0>")
        assertThat(bpe.token(51268)).isEqualTo("<loc_999>")
        val p = GoClickText.parseLocs(listOf("</s>", "<s>", "(", "<loc_500>", ",", "<loc_250>", ")", "</s>"))!!
        assertThat(p.first).isWithin(1e-9).of(0.5005)
        assertThat(p.second).isWithin(1e-9).of(0.2505)
        assertThat(GoClickText.parseLocs(listOf("<loc_12>", "x"))).isNull()
    }
}
