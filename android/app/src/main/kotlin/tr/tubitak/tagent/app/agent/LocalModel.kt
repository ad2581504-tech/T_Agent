package tr.tubitak.tagent.app.agent

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import tr.tubitak.tagent.core.agent.ByteLevelBpe
import tr.tubitak.tagent.core.agent.GoClickText
import tr.tubitak.tagent.core.agent.LocalGrounder
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Telefonda çalışan konumlandırıcı modeli (GoClick-TR, Windows ile aynı paket): indirme,
 * SHA-256 doğrulama, açma ve ONNX Runtime ile çalıştırma. Model ~590 MB olduğu için APK'ya
 * gömülmez; kullanıcı Ayarlar > Gelişmiş'ten indirir.
 */
class LocalModel(context: Context, private val log: (String) -> Unit = {}) {
    sealed interface State {
        data object Missing : State
        data class Downloading(val percent: Int) : State
        data object Ready : State
        data class Failed(val reason: String) : State
    }

    private val root = File(context.filesDir, "models")
    private val dir = File(root, MODEL_NAME)
    private val _state = MutableStateFlow(if (installed()) State.Ready else State.Missing)
    val state: StateFlow<State> = _state
    private val lock = Mutex()
    private var loaded: GoClickOnnx? = null

    fun installed() = FILES.all { File(dir, it).isFile }

    /** Kuruluysa modeli (ilk çağrıda, birkaç saniyede) yükler. */
    suspend fun grounder(): LocalGrounder? = lock.withLock {
        if (!installed()) return null
        loaded ?: withContext(Dispatchers.Default) {
            runCatching { GoClickOnnx(dir) }
                .onFailure { log("yerel model yüklenemedi: ${it.javaClass.simpleName}") }
                .getOrNull()
        }?.also { loaded = it }
    }

    suspend fun download(): Boolean = lock.withLock {
        if (installed()) {
            _state.value = State.Ready
            return true
        }
        withContext(Dispatchers.IO) {
            runCatching { fetch() }
                .onSuccess { _state.value = State.Ready }
                .onFailure {
                    log("yerel model indirilemedi: ${it.javaClass.simpleName}")
                    _state.value = State.Failed(it.message ?: it.javaClass.simpleName)
                    root.listFiles()?.filter { f -> f.name.endsWith(".part") }?.forEach { f -> f.deleteRecursively() }
                }
        }
        installed()
    }

    private fun fetch() {
        root.mkdirs()
        val zip = File(root, "$MODEL_NAME.zip.part")
        val sha = MessageDigest.getInstance("SHA-256")
        val c = URL(MODEL_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: MODEL_BYTES
            c.inputStream.use { input ->
                zip.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        sha.update(buf, 0, n)
                        read += n
                        _state.value = State.Downloading(((read * 100) / total).toInt().coerceIn(0, 99))
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        val digest = sha.digest().joinToString("") { "%02x".format(it) }
        // Paket çalıştırılabilir model kodu taşır: özet tutmazsa açılmaz.
        check(digest == MODEL_SHA256) { "indirilen dosya doğrulanamadı" }
        val tmp = File(root, "$MODEL_NAME.new.part").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(zip.inputStream().buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                // Yalnız beklenen düz dosya adları yazılır (onnxruntime.dll Windows içindir).
                if (e.isDirectory || e.name !in FILES) continue
                File(tmp, e.name).outputStream().use { z.copyTo(it) }
            }
        }
        zip.delete()
        check(FILES.all { File(tmp, it).isFile }) { "paket eksik" }
        dir.deleteRecursively()
        check(tmp.renameTo(dir)) { "model taşınamadı" }
    }

    companion object {
        const val MODEL_NAME = "goclick-tr-r2"
        const val MODEL_URL = "https://github.com/ad2581504-tech/T_Agent/releases/download/model-goclick-tr-r2/goclick-tr-r2.zip"
        /** `ml/results/kaggle/model_sha256.txt` (Windows ile aynı paket). */
        const val MODEL_SHA256 = "49184660bb91db430b9a2f5b33a3c001724d4336b6e258fb2a9ffff3ee70a462"
        const val MODEL_BYTES = 593_246_535L
        val FILES = listOf("vision_encoder_int8.onnx", "text_encoder_int8.onnx", "decoder_int8.onnx", "meta.json", "tokenizer.json")
    }
}

/** ONNX Runtime ile GoClick-TR: Windows'taki `agent-goclick` ve Python `OnnxGrounder` ile aynı akış. */
private class GoClickOnnx(dir: File) : LocalGrounder {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply {
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
    }
    private val vision = env.createSession(File(dir, "vision_encoder_int8.onnx").path, opts)
    private val text = env.createSession(File(dir, "text_encoder_int8.onnx").path, opts)
    private val decoder = env.createSession(File(dir, "decoder_int8.onnx").path, opts)
    private val bpe = ByteLevelBpe(File(dir, "tokenizer.json").readText())
    private val meta = Json.parseToJsonElement(File(dir, "meta.json").readText()).jsonObject
    private val startIds = meta.getValue("start_ids").jsonArray.map { it.jsonPrimitive.int.toLong() }
    private val eos = meta.getValue("eos").jsonPrimitive.int.toLong()
    private val size = meta.getValue("image_size").jsonArray.map { it.jsonPrimitive.int }
    private val mean = meta.getValue("image_mean").jsonArray.map { it.jsonPrimitive.float }
    private val std = meta.getValue("image_std").jsonArray.map { it.jsonPrimitive.float }

    override suspend fun locate(target: String, screenshotJpegB64: String): Pair<Double, Double>? = withContext(Dispatchers.Default) {
        val bytes = Base64.decode(screenshotJpegB64, Base64.DEFAULT)
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        val (h, w) = size[0] to size[1]
        val bmp = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
        val plane = w * h
        val data = FloatArray(3 * plane)
        for (i in 0 until plane) {
            val p = px[i]
            data[i] = (((p shr 16) and 0xff) / 255f - mean[0]) / std[0]
            data[plane + i] = (((p shr 8) and 0xff) / 255f - mean[1]) / std[1]
            data[2 * plane + i] = ((p and 0xff) / 255f - mean[2]) / std[2]
        }
        val feats = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, 3, h.toLong(), w.toLong())).use { t ->
            vision.run(mapOf("pixel_values" to t)).use { r -> copy(r[0] as OnnxTensor) }
        }
        val ids = bpe.encode(GoClickText.prompt(target)).map { it.toLong() }.toLongArray()
        val hidden = OnnxTensor.createTensor(env, FloatBuffer.wrap(feats.second), feats.first).use { f ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())).use { i ->
                text.run(mapOf("image_features" to f, "input_ids" to i)).use { r -> copy(r[0] as OnnxTensor) }
            }
        }
        val seq = startIds.toMutableList()
        OnnxTensor.createTensor(env, FloatBuffer.wrap(hidden.second), hidden.first).use { enc ->
            for (step in 0 until 12) {
                val next = OnnxTensor.createTensor(env, LongBuffer.wrap(seq.toLongArray()), longArrayOf(1, seq.size.toLong())).use { d ->
                    decoder.run(mapOf("decoder_input_ids" to d, "encoder_hidden_states" to enc)).use { r ->
                        val logits = (r[0] as OnnxTensor).floatBuffer
                        var best = 0
                        for (k in 1 until logits.limit()) if (logits[k] > logits[best]) best = k
                        best.toLong()
                    }
                }
                seq += next
                if (next == eos) break
            }
        }
        GoClickText.parseLocs(seq.mapNotNull { bpe.token(it.toInt()) })
    }

    private fun copy(t: OnnxTensor): Pair<LongArray, FloatArray> {
        val b = t.floatBuffer
        return t.info.shape to FloatArray(b.remaining()).also { b.get(it) }
    }
}
