package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import tr.tubitak.tagent.core.agent.VoiceCommands.Reply
import tr.tubitak.tagent.core.model.ConsentRequest
import tr.tubitak.tagent.core.model.RiskLevel

class VoiceCommandsTest {

    @Test fun `low risk accepts a plain yes`() {
        assertThat(VoiceCommands.parseConsent("evet", RiskLevel.Low)).isEqualTo(Reply.Yes)
        assertThat(VoiceCommands.parseConsent("Tamam.", RiskLevel.Medium)).isEqualTo(Reply.Yes)
    }

    @Test fun `high risk needs evet gönder or evet yap`() {
        assertThat(VoiceCommands.parseConsent("evet", RiskLevel.High)).isEqualTo(Reply.Unknown)
        assertThat(VoiceCommands.parseConsent("gönder", RiskLevel.High)).isEqualTo(Reply.Unknown)
        assertThat(VoiceCommands.parseConsent("evet gönder", RiskLevel.High)).isEqualTo(Reply.Yes)
        assertThat(VoiceCommands.parseConsent("Evet, yap", RiskLevel.High)).isEqualTo(Reply.Yes)
    }

    @Test fun `no and stop win over yes`() {
        assertThat(VoiceCommands.parseConsent("hayır", RiskLevel.High)).isEqualTo(Reply.No)
        assertThat(VoiceCommands.parseConsent("evet hayır", RiskLevel.Low)).isEqualTo(Reply.No)
        assertThat(VoiceCommands.parseConsent("hayır durdur", RiskLevel.Low)).isEqualTo(Reply.Stop)
        assertThat(VoiceCommands.parseConsent("iptal", RiskLevel.Low)).isEqualTo(Reply.Stop)
    }

    @Test fun `unknown words never approve`() {
        assertThat(VoiceCommands.parseConsent("[unk]", RiskLevel.Low)).isEqualTo(Reply.Unknown)
        assertThat(VoiceCommands.parseConsent("", RiskLevel.Low)).isEqualTo(Reply.Unknown)
        assertThat(VoiceCommands.parseConsent("yapma", RiskLevel.Low)).isEqualTo(Reply.No)
    }

    @Test fun `wake phrase and stop words`() {
        assertThat(VoiceCommands.isWake("merhaba asistan")).isTrue()
        assertThat(VoiceCommands.isWake("Merhaba, asistan!")).isTrue()
        assertThat(VoiceCommands.isWake("merhaba")).isFalse()
        assertThat(VoiceCommands.isStop("dur")).isTrue()
        assertThat(VoiceCommands.isStop("[unk]")).isFalse()
    }

    @Test fun `prompt tells what to say`() {
        val msg = ConsentRequest("1", "Aziz'e mesaj gönderilsin mi?", "", RiskLevel.High)
        assertThat(VoiceCommands.consentPrompt(msg)).contains("evet gönder")
        val low = ConsentRequest("2", "Ayarlar açılsın mı", "", RiskLevel.Medium)
        assertThat(VoiceCommands.consentPrompt(low)).isEqualTo("Ayarlar açılsın mı? Evet ya da hayır deyin.")
    }

    @Test fun `grammar json`() {
        assertThat(VoiceCommands.grammarJson(listOf("evet", "[unk]"))).isEqualTo("[\"evet\",\"[unk]\"]")
        assertThat(VoiceCommands.speakable("Pil yüzde 80 (şarj oluyor)")).isEqualTo("Pil yüzde 80")
    }
}
