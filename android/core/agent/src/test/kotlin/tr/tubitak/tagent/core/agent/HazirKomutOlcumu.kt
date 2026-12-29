package tr.tubitak.tagent.core.agent

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Ölçüm (bench/results/elli-cumle): KOMUT_GIRDI'nin her satırı için hazır komutu KOMUT_CIKTI'ya yazar. */
class HazirKomutOlcumu {
    @Test
    fun `write matches`() {
        val input = System.getenv("KOMUT_GIRDI")
        assumeTrue(input != null)
        File(System.getenv("KOMUT_CIKTI")).writeText(
            File(input).readLines().joinToString("") { (FastPath.match(it)?.toString() ?: "MODEL").replace("\n", "⏎") + "\n" },
        )
    }
}
