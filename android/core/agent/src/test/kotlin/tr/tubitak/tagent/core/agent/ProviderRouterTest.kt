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

    private fun slow(answer: String, ms: Long, onCancel: () -> Unit = {}) = ChatModel { _, _, _ ->
        try {
            kotlinx.coroutines.delay(ms)
        } catch (e: kotlinx.coroutines.CancellationException) {
            onCancel()
            throw e
        }
        answer
    }

    @Test
    fun `silent primary does not make the user wait`() = runTest {
        var cancelled = false
        val router = ProviderRouter {
            listOf(ModelRoute("ana", slow("geç", 60_000) { cancelled = true }, null, true), ModelRoute("yedek", slow("hızlı", 2_000), null, true))
        }
        assertThat(router.complete("m", emptyList(), 10)).isEqualTo("hızlı")
        assertThat(testScheduler.currentTime).isEqualTo(9_000)
        assertThat(cancelled).isTrue()
    }

    @Test
    fun `primary that answers late still wins over a slower backup`() = runTest {
        val router = ProviderRouter { listOf(ModelRoute("ana", slow("ana", 8_000), null, true), ModelRoute("yedek", slow("yedek", 5_000), null, true)) }
        assertThat(router.complete("m", emptyList(), 10)).isEqualTo("ana")
    }

    @Test
    fun `nobody answers ends at the deadline with a clear text`() = runTest {
        val router = ProviderRouter { listOf(ModelRoute("ana", slow("", 600_000), null, true), ModelRoute("yedek", slow("", 600_000), null, true)) }
        val e = runCatching { router.complete("m", emptyList(), 10) }.exceptionOrNull()
        assertThat((e as ModelException).messageTr).contains("45 saniyedir")
        assertThat(testScheduler.currentTime).isEqualTo(45_000)
    }

    @Test
    fun `both failing reports the primary error`() = runTest {
        val seen = mutableListOf<String>()
        val router = ProviderRouter { listOf(ModelRoute("ana", failing("ana", seen), null, true), ModelRoute("yedek", failing("yedek", seen), null, true)) }
        val e = runCatching { router.complete("m", emptyList(), 10) }.exceptionOrNull()
        assertThat((e as ModelException).messageTr).startsWith("ana yoğun")
    }

    @Test
    fun `response cut in the middle is an error, not an endless wait`() = kotlinx.coroutines.runBlocking {
        java.net.ServerSocket(0).use { server ->
            kotlin.concurrent.thread(isDaemon = true) {
                runCatching {
                    while (true) server.accept().use { s ->
                        s.getInputStream().read(ByteArray(8192))
                        s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 500\r\n\r\n{\"cho".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
            val model = NimChatModel(apiKey = { "x" }, baseUrl = "http://127.0.0.1:${server.localPort}/v1", retryBudgetMs = 0)
            val e = kotlinx.coroutines.withTimeout(10_000) { runCatching { model.complete("m", listOf(ChatMessage("user", "a")), 5) }.exceptionOrNull() }
            assertThat(e).isInstanceOf(ModelException::class.java)
        }
    }

    @Test
    fun `no internet is told in plain words within seconds`() = kotlinx.coroutines.runBlocking {
        val noDns = okhttp3.OkHttpClient.Builder().dns { throw java.net.UnknownHostException(it) }.build()
        val model = NimChatModel(apiKey = { "x" }, baseUrl = "https://evren.invalid/v1", client = noDns, retryBudgetMs = 30_000)
        val router = ProviderRouter(hedgeMs = 10) { listOf(ModelRoute("ana", model, null, true), ModelRoute("yedek", model, null, true)) }
        val started = System.currentTimeMillis()
        val e = runCatching { router.complete("m", listOf(ChatMessage("user", "a")), 5) }.exceptionOrNull()
        assertThat((e as ModelException).messageTr).isEqualTo(NimChatModel.OFFLINE)
        assertThat(System.currentTimeMillis() - started).isLessThan(15_000)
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
