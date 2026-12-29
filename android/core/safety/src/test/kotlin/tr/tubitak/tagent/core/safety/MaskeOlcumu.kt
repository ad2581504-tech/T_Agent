package tr.tubitak.tagent.core.safety

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Ölçüm (bench/maskeleme): MASKE_GIRDI dosyasının her satırını maskeleyip MASKE_CIKTI'ya yazar. */
class MaskeOlcumu {
    @Test
    fun `write masked lines`() {
        val input = System.getenv("MASKE_GIRDI")
        assumeTrue(input != null)
        File(System.getenv("MASKE_CIKTI")).writeText(
            File(input).readLines().joinToString("") { Redaction.mask(it) + "\n" },
        )
    }
}
