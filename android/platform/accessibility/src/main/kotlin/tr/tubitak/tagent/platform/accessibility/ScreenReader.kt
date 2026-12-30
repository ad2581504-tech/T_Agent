package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import tr.tubitak.tagent.core.agent.ScreenObservation
import tr.tubitak.tagent.core.agent.UiElement
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/**
 * Öndeki uygulamanın erişilebilirlik ağacını numaralı öğe listesine çevirir.
 * Son okumadaki düğümler saklanır; ajan `element_id` verdiğinde aynı düğüme eylem yapılır.
 */
internal class ScreenReader(private val service: AccessibilityService) {

    /** Son gözlemdeki numara → düğüm. */
    @Volatile var lastNodes: Map<Int, AccessibilityNodeInfo> = emptyMap()
        private set

    @Volatile var lastElements: Map<Int, UiElement> = emptyMap()
        private set

    suspend fun observe(includeScreenshot: Boolean): ScreenObservation {
        val metrics = service.resources.displayMetrics
        val root = appRoot().let { r -> if (readHiddenIn(r?.packageName?.toString())) appRoot() else r }
        val pkg = root?.packageName?.toString()
        val own = pkg == service.packageName
        val elements = mutableListOf<UiElement>()
        val nodes = mutableMapOf<Int, AccessibilityNodeInfo>()
        if (root != null && !own) collect(root, elements, nodes, depth = 0)
        lastNodes = nodes
        lastElements = elements.associateBy { it.id }
        val label = pkg?.let { appLabel(it) }
        val shot = if (includeScreenshot && !own && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Sistem bazen hiç yanıt vermiyor: görev sonsuza dek beklemesin, görüntüsüz sürsün.
            withTimeoutOrNull(SCREENSHOT_MS) { screenshot() }
        } else {
            null
        }
        return ScreenObservation(
            packageName = pkg,
            appLabel = if (own) "T-Agent (kendi ekranım; görevi başka uygulamada yapın)" else label,
            elements = elements,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
            screenshotJpegB64 = shot,
        )
    }

    /**
     * Google Kişiler, formdaki ad ve soyad kutularını erişilebilirlik için "önemsiz" işaretliyor; bu bayrak olmadan ağaçta
     * hiç görünmüyorlar ve dolu form boş sanılıyordu. Ayar değiştiyse `true` döner.
     * shortcut: yalnızca rehber uygulamalarında açılır, çünkü diğer uygulamaların akışları bu bayraksız ağaçla denendi;
     * başka bir uygulamada da görünmeyen kutu çıkarsa genelleştirilir.
     */
    private fun readHiddenIn(pkg: String?): Boolean {
        if (pkg == null) return false
        val info = service.serviceInfo ?: return false
        val flag = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        val flags = if ("contacts" in pkg) info.flags or flag else info.flags and flag.inv()
        if (flags == info.flags) return false
        info.flags = flags
        service.serviceInfo = info
        return true
    }

    /**
     * Ajanın okuyacağı pencere. Sıra: açık bildirim paneli gibi odaktaki sistem penceresi, sonra odaktaki uygulama,
     * sonra içi dolu en üstteki uygulama penceresi. İçi boş pencereler atlanır: bazı telefonlarda (ör. HyperOS 3)
     * uygulamanın üstünde görünmez, boş bir pencere durur ve ekran "boş" sanılırdı.
     * Erişilebilirlik panelleri (T-Agent'ın kendi paneli dahil) hiç sayılmaz.
     */
    private fun appRoot(): AccessibilityNodeInfo? {
        val windows = runCatching { service.windows }.getOrDefault(emptyList())
        fun AccessibilityWindowInfo.contentRoot(): AccessibilityNodeInfo? =
            runCatching { root }.getOrNull()?.takeIf { it.childCount > 0 || !it.text.isNullOrEmpty() || !it.contentDescription.isNullOrEmpty() }
        val focused = { w: AccessibilityWindowInfo -> w.isActive || w.isFocused }
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        return windows.filter { it.type == AccessibilityWindowInfo.TYPE_SYSTEM && focused(it) }.firstNotNullOfOrNull { it.contentRoot() }
            ?: apps.filter(focused).firstNotNullOfOrNull { it.contentRoot() }
            ?: apps.sortedByDescending { it.layer }.firstNotNullOfOrNull { it.contentRoot() }
            ?: service.rootInActiveWindow
    }

    /**
     * Kesin akışlar (mesaj gönderme) için: öndeki tüm uygulama pencereleri, daha yüksek öğe sınırıyla.
     * Uzun sohbetlerde yazı alanı ve Gönder düğmesi ağacın en sonunda kalır; [MAX_NODES] sınırında kesilmesin.
     */
    fun observeDeep(): ScreenObservation {
        readHiddenIn(appRoot()?.packageName?.toString())
        val metrics = service.resources.displayMetrics
        val own = service.packageName
        val windows = runCatching { service.windows }.getOrDefault(emptyList())
        val roots = windows
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .sortedByDescending { it.layer }
            .mapNotNull { runCatching { it.root }.getOrNull() }
            .ifEmpty { listOfNotNull(service.rootInActiveWindow) }
            .filter { it.packageName?.toString() != own }
        val elements = mutableListOf<UiElement>()
        val nodes = mutableMapOf<Int, AccessibilityNodeInfo>()
        var pkg: String? = null
        for (r in roots) {
            val before = elements.size
            collect(r, elements, nodes, depth = 0, limit = DEEP_NODES)
            if (pkg == null && elements.size > before) pkg = r.packageName?.toString()
        }
        // Hiçbir uygulama penceresi okunamadıysa: öndeki pencere bizimse paket adı bizimkidir.
        if (pkg == null) pkg = appRoot()?.packageName?.toString()
        lastNodes = nodes
        lastElements = elements.associateBy { it.id }
        return ScreenObservation(
            packageName = pkg,
            appLabel = pkg?.let { appLabel(it) },
            elements = elements,
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
        )
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        out: MutableList<UiElement>,
        nodes: MutableMap<Int, AccessibilityNodeInfo>,
        depth: Int,
        limit: Int = MAX_NODES,
    ) {
        if (depth > 60 || out.size >= limit) return
        if (!node.isVisibleToUser) return
        val bounds = Rect().also(node::getBoundsInScreen)
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim() else null
        val interactive = node.isClickable || node.isLongClickable || node.isEditable || node.isScrollable || node.isCheckable
        val label = text.ifEmpty { desc }.ifEmpty { if (node.isClickable) childText(node) else "" }
        if ((interactive || label.isNotEmpty()) && !bounds.isEmpty) {
            val id = out.size + 1
            out += UiElement(
                id = id,
                role = role(node),
                text = if (node.isPassword) "••••" else label,
                hint = (hint?.takeIf { it.isNotEmpty() } ?: desc.takeIf { it.isNotEmpty() && it != label }),
                clickable = (node.isClickable || node.isLongClickable) && node.isEnabled,
                editable = node.isEditable,
                scrollable = node.isScrollable,
                checked = if (node.isCheckable) node.isChecked else null,
                selected = node.isSelected,
                left = bounds.left, top = bounds.top, right = bounds.right, bottom = bounds.bottom,
                viewId = node.viewIdResourceName,
            )
            nodes[id] = node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out, nodes, depth + 1, limit)
        }
    }

    /** Metni olmayan dokunulabilir satırlar (sohbet listesi gibi) için alt öğelerin metni. */
    private fun childText(node: AccessibilityNodeInfo): String {
        val parts = mutableListOf<String>()
        fun walk(n: AccessibilityNodeInfo, d: Int) {
            if (d > 4 || parts.size >= 3) return
            for (i in 0 until n.childCount) {
                val c = n.getChild(i) ?: continue
                (c.text ?: c.contentDescription)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
                walk(c, d + 1)
            }
        }
        walk(node, 0)
        return parts.joinToString(" · ").take(100)
    }

    private fun role(node: AccessibilityNodeInfo): String {
        val cls = node.className?.toString().orEmpty()
        return when {
            node.isEditable || cls.endsWith("EditText") -> "Yazı alanı"
            node.extras.getCharSequence("AccessibilityNodeInfo.roleDescription").toString().lowercase() in TAB_ROLES -> "Sekme"
            cls.endsWith("Switch") || cls.endsWith("ToggleButton") -> "Anahtar"
            cls.endsWith("CheckBox") -> "Onay kutusu"
            cls.endsWith("RadioButton") -> "Seçenek"
            cls.endsWith("Button") || cls.endsWith("ImageButton") -> "Düğme"
            node.isScrollable -> "Liste"
            cls.endsWith("ImageView") -> if (node.isClickable) "Simge" else "Resim"
            node.isClickable -> "Düğme"
            else -> "Metin"
        }
    }

    private fun appLabel(pkg: String): String? = runCatching {
        val pm = service.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    /** Ekran görüntüsü: 720 px genişliğe küçültülmüş JPEG. Çok sık istenirse sistem reddeder; o zaman `null`. */
    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun screenshot(): String? = suspendCancellableCoroutine { cont ->
        service.takeScreenshot(
            Display.DEFAULT_DISPLAY,
            service.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val encoded = runCatching {
                        result.hardwareBuffer.use { buffer ->
                            val hw = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return@use null
                            val soft = hw.copy(Bitmap.Config.ARGB_8888, false)
                            hw.recycle()
                            val scale = 720f / soft.width
                            val small = if (scale < 1f) Bitmap.createScaledBitmap(soft, 720, (soft.height * scale).toInt(), true) else soft
                            val out = ByteArrayOutputStream()
                            small.compress(Bitmap.CompressFormat.JPEG, 60, out)
                            if (small !== soft) small.recycle()
                            soft.recycle()
                            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }
                    }.getOrNull()
                    if (cont.isActive) cont.resume(encoded)
                }

                override fun onFailure(errorCode: Int) {
                    if (cont.isActive) cont.resume(null)
                }
            },
        )
    }

    private companion object {
        const val MAX_NODES = 400
        const val SCREENSHOT_MS = 5_000L
        val TAB_ROLES = setOf("tab", "sekme")
        const val DEEP_NODES = 1500
    }
}
