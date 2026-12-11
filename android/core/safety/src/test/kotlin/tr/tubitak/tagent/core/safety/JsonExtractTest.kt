package tr.tubitak.tagent.core.safety

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import tr.tubitak.tagent.core.model.Action

/** `agent-core/src/json_extract.rs` testlerinin Kotlin karşılıkları. */
class JsonExtractTest {

    @Test
    fun `finds concatenated objects`() {
        val v = JsonExtract.objects("""{"a":1}{"b":2}""")
        assertThat(v).hasSize(2)
        assertThat(v[0]["a"]!!.jsonPrimitive.int).isEqualTo(1)
        assertThat(v[1]["b"]!!.jsonPrimitive.int).isEqualTo(2)
    }

    @Test
    fun `skips noise and code fences`() {
        val v = JsonExtract.objects("Plan:\n```json\n{\"a\":{\"x\":[1,2]}}\n```\nbitti {bozuk")
        assertThat(v).hasSize(1)
        assertThat(v[0]["a"]!!.jsonObject["x"]!!.jsonArray[1].jsonPrimitive.int).isEqualTo(2)
    }

    @Test
    fun `ignores think block`() {
        val v = JsonExtract.objects("<think>{\"no\":1}</think>\n{\"yes\":1}")
        assertThat(v).hasSize(1)
        assertThat(v[0].containsKey("yes")).isTrue()
    }

    @Test
    fun `braces inside strings are fine`() {
        assertThat(JsonExtract.objects("""{"t":"a } b {"} {"u":2}""")).hasSize(2)
    }

    @Test
    fun `escaped quotes inside strings are fine`() {
        assertThat(JsonExtract.objects("""{"t":"dedi ki \"{\" "} {"u":2}""")).hasSize(2)
    }

    @Serializable
    private data class Verdict(val verified: Boolean)

    @Test
    fun `firstAs picks the first matching shape`() {
        val v = JsonExtract.firstAs("""{"note":"x"} {"verified":true}""", Verdict.serializer())
        assertThat(v).isEqualTo(Verdict(verified = true))
    }

    @Test
    fun `model action is parsed even with chatter around it`() {
        val raw = "<think>Wi-Fi anahtarı 4 numara.</think>Tamam, şunu yapıyorum: {\"type\":\"tap\",\"element_id\":\"4\"} {\"type\":\"done\",\"summary\":\"x\"}"
        assertThat(JsonExtract.firstAs(raw, Action.serializer())).isEqualTo(Action.Tap(elementId = "4"))
    }

    @Test
    fun `no json returns null`() {
        assertThat(JsonExtract.firstAs("Üzgünüm, yapamam.", Action.serializer())).isNull()
    }
}
