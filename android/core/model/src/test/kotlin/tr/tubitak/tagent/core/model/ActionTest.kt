package tr.tubitak.tagent.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ActionTest {

    @Test
    fun `tap with element id is decoded from model json`() {
        val action = AgentJson.decodeFromString(Action.serializer(), """{"type":"tap","element_id":"7"}""")
        assertThat(action).isEqualTo(Action.Tap(elementId = "7"))
        assertThat(action.requiredCapability).isEqualTo(Capability.Gestures)
    }

    @Test
    fun `objects without fields round trip`() {
        val json = AgentJson.encodeToString(Action.serializer(), Action.Back)
        assertThat(json).isEqualTo("""{"type":"back"}""")
        assertThat(AgentJson.decodeFromString(Action.serializer(), json)).isEqualTo(Action.Back)
    }

    @Test
    fun `unknown fields from the model are ignored`() {
        val action = AgentJson.decodeFromString(
            Action.serializer(),
            """{"type":"type_text","text":"merhaba","element_id":"3","reason":"arama kutusu"}""",
        )
        assertThat(action).isEqualTo(Action.TypeText(text = "merhaba", elementId = "3"))
    }

    @Test
    fun `done and fail are terminal, others are not`() {
        assertThat(Action.Done("ok").isTerminal).isTrue()
        assertThat(Action.Fail("yok").isTerminal).isTrue()
        assertThat(Action.Home.isTerminal).isFalse()
        assertThat(Action.Done("ok").requiredCapability).isNull()
    }

    @Test
    fun `descriptions are plain turkish`() {
        assertThat(Action.Scroll(ScrollDirection.Down).describeTr()).isEqualTo("Aşağı kaydırıyorum")
        assertThat(Action.OpenApp("Saat").describeTr()).isEqualTo("Saat uygulamasını açıyorum")
    }
}
