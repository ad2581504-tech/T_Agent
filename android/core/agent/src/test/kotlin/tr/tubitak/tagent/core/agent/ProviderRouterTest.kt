package tr.tubitak.tagent.core.agent

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ProviderRouterTest {

    private fun ok(tag: String, seen: MutableList<String>) = ChatModel { model, _, _ -> seen += "$tag:$model"; "yanıt-$tag" }
    private fun failing(tag: String, seen: MutableList<String>) = ChatModel { model, _, _ ->
        seen += "$tag:$model"
        throw ModelException("$tag yoğun", retryable = true)
    }

    @Test
    fun `primary answers and backup is not called`() = runTest {
        val seen = mutableListOf<String>()
        val router = ProviderRouter {
            listOf(ModelRoute("gemini", ok("g", seen), "gemini-3.8-flash", true), ModelRoute("nvidia", ok("n", seen), null, true))
        }
        assertThat(router.complete("nemotron", emptyList(), 10)).isEqualTo("yanıt-g")
        assertThat(seen).containsExactly("g:gemini-3.8-flash")
    }

    @Test
    fun `falls back to the second service with its own model`() = runTest {
        val seen = mutableListOf<String>()
        val router = ProviderRouter {
            listOf(ModelRoute("nvidia", failing("n", seen), null, true), ModelRoute("gemini", ok("g", seen), "gemini-3.8-flash", true))
        }
        assertThat(router.complete("nemotron", emptyList(), 10)).isEqualTo("yanıt-g")
        assertThat(seen).containsExactly("n:nemotron", "g:gemini-3.8-flash").inOrder()
    }

    @Test
    fun `services without a key are skipped and no key at all is explained`() = runTest {
        val seen = mutableListOf<String>()
        val router = ProviderRouter { listOf(ModelRoute("nvidia", ok("n", seen), null, false), ModelRoute("gemini", ok("g", seen), "x", true)) }
        assertThat(router.complete("m", emptyList(), 10)).isEqualTo("yanıt-g")
        val none = ProviderRouter { listOf(ModelRoute("nvidia", ok("n", seen), null, false)) }
        val e = runCatching { none.complete("m", emptyList(), 10) }.exceptionOrNull()
        assertThat(e).isInstanceOf(ModelException::class.java)
        assertThat((e as ModelException).messageTr).contains("anahtarı yok")
    }

    @Test
    fun `gemini body has no nim only fields`() {
        val body = NimChatModel.buildBody("gemini-3.8-flash", listOf(ChatMessage("user", "a")), 10, nimExtensions = false).toString()
        assertThat(body).doesNotContain("chat_template_kwargs")
        assertThat(body).doesNotContain("top_p")
        assertThat(NimChatModel.errorFor(400, "API key not valid", "Google Gemini").messageTr).contains("Google Gemini anahtarı")
    }
}
