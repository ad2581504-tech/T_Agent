package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import tr.tubitak.tagent.core.agent.ActionOutcome
import tr.tubitak.tagent.core.model.Action
import tr.tubitak.tagent.core.model.ScrollDirection
import kotlin.coroutines.resume

/**
 * Ajan eylemlerini uygular. Windows'taki dersten sonra yazı, sentetik tuş vuruşuyla değil
 * `ACTION_SET_TEXT` ile yazılır ve alanın metni geri okunarak kontrol edilir.
 * Düğüm eylemi işe yaramazsa öğenin ortasına dokunma hareketi gönderilir.
 */
internal class ActionPerformer(private val service: AccessibilityService, private val reader: ScreenReader) {

    suspend fun perform(action: Action): ActionOutcome = when (action) {
        is Action.Tap -> tap(action.elementId, action.x, action.y, long = false)
        is Action.LongPress -> tap(action.elementId, action.x, action.y, long = true)
        is Action.TypeText -> type(action.elementId, action.text).let { if (it.success && action.submit) submit() else it }
        is Action.Scroll -> scroll(action.elementId, action.direction)
        Action.Back -> global(AccessibilityService.GLOBAL_ACTION_BACK)
        Action.Home -> global(AccessibilityService.GLOBAL_ACTION_HOME)
        else -> ActionOutcome(false, "Bu eylem burada uygulanmaz.")
    }

    /** Hızlı ayarlar panelindeki parlaklık çubuğu: adından, adsızsa paneldeki tek çubuk olmasından tanınır. */
    suspend fun setBrightness(change: (Float) -> Float): Float? {
        val sliders = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (depth > 60 || !n.isVisibleToUser) return
            if (n.rangeInfo != null) sliders += n
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        service.windows.mapNotNull { it.root }.filter { it.packageName?.toString() == "com.android.systemui" || it.packageName?.toString() == "miui.systemui.plugin" }.forEach { walk(it, 0) }
        fun named(n: AccessibilityNodeInfo) = listOfNotNull(n.contentDescription, n.text, n.viewIdResourceName).any { t -> "parlak" in t.toString().lowercase() || "bright" in t.toString().lowercase() }
        fun settable(n: AccessibilityNodeInfo) = n.actionList.any { it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id }
        // Adı okunmayan çubuk ses çubuğu olabilir: yalnızca paneldeki tek ayarlanabilir çubuksa kabul edilir, sürüklenmez.
        val bar = sliders.filter(::named).ifEmpty { sliders.filter(::settable) }.singleOrNull()
        if (bar == null) {
            // Tanılama: yalnızca tür, kimlik ve eylem numaraları (ekrandaki yazılar değil).
            android.util.Log.i("TAgent", "parlaklık çubuğu seçilemedi: " + sliders.take(6).joinToString { "${it.className}/${it.viewIdResourceName}/${it.actionList.map { a -> a.id }}" })
            return null
        }
        val r = bar.rangeInfo
        val span = (r.max - r.min).takeIf { it > 0 } ?: return null
        val target = change((r.current - r.min) / span)
        val args = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, r.min + target * span) }
        if (!settable(bar) || !bar.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, args)) {
            // MIUI 14'te çubuk bu eylemi sunmuyor: parmakla sürüklenir, sonuç yine çubuktan okunur.
            val b = Rect().also(bar::getBoundsInScreen)
            if (b.isEmpty || !named(bar)) return null
            val d = tr.tubitak.tagent.core.agent.SliderDrag.line(b.left, b.top, b.right, b.bottom, (r.current - r.min) / span, target)
            if (!gesture(d.x1, d.y1, d.x2, d.y2, 400).success) return null
        }
        delay(600)
        if (!bar.refresh()) return null
        return (bar.rangeInfo.current - r.min) / span
    }

    private fun node(id: String?): AccessibilityNodeInfo? {
        val n = id?.toIntOrNull()?.let { reader.lastNodes[it] } ?: return null
        return n.takeIf { it.refresh() }
    }

    /** Düğümün şu anki yeri: eski koordinata dokunulursa yerine gelen başka bir şeye basılabilirdi. */
    private fun center(n: AccessibilityNodeInfo): Pair<Float, Float>? {
        val b = Rect().also(n::getBoundsInScreen)
        return if (b.isEmpty || !n.isVisibleToUser) null else b.exactCenterX() to b.exactCenterY()
    }

    private suspend fun tap(id: String?, x: Double?, y: Double?, long: Boolean): ActionOutcome {
        val actionId = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        val found = node(id)
        if (id != null && found == null) return ActionOutcome(false, GONE)
        // Uzun basma önce uygulamanın bu iş için verdiği eylemle yapılır: Dosyalar, erişilebilirlikten gelen parmak hareketiyle
        // seçim yapmıyor, düğümün "uzun basılabilir" işaretini de koymuyor; eylem yalnızca listede duruyor. Yoksa parmak hareketi.
        if (long && found != null) {
            val holder = generateSequence(found) { it.parent }.take(6).takeWhile { !it.isScrollable }
                .firstOrNull { n -> n.actionList.any { it.id == actionId } }
            if (holder?.performAction(actionId) == true) return ActionOutcome(true)
            center(found)?.let { (cx, cy) -> gesture(cx, cy, cx, cy, LONG_PRESS_MS).takeIf { it.success }?.let { return it } }
        }
        // Chrome, sayfadaki öğenin "tıkla" eylemine "oldu" deyip tepki vermiyor (bench/results/gelistirme-dokunma: 0/16, hareket 8/8).
        if (!long && found != null && found.actionList.any { it.id == AccessibilityNodeInfo.ACTION_NEXT_HTML_ELEMENT }) {
            center(found)?.let { (cx, cy) -> gesture(cx, cy, cx, cy, 60).takeIf { it.success }?.let { return it } }
        }
        found?.let { n ->
            var target: AccessibilityNodeInfo? = n
            var hops = 0
            while (target != null && hops < 6) {
                val able = if (long) target.isLongClickable else target.isClickable
                if (able && target.performAction(actionId)) return ActionOutcome(true)
                target = target.parent
                hops++
            }
        }
        val point = (if (found != null) center(found) else if (x != null && y != null) x.toFloat() to y.toFloat() else null)
            ?: return ActionOutcome(false, GONE)
        return gesture(point.first, point.second, point.first, point.second, if (long) LONG_PRESS_MS else 60)
    }

    private suspend fun type(id: String?, text: String): ActionOutcome {
        val asked = node(id)
        if (id != null && asked == null) return ActionOutcome(false, GONE)
        val field = asked?.takeIf { it.isEditable }
            ?: service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: return ActionOutcome(false, "Yazı alanı bulunamadı. Önce yazı alanına dokunun.")
        if (!field.isFocused) field.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return ActionOutcome(false, "Bu alana yazılamadı.")
        }
        delay(150)
        field.refresh()
        val now = field.text?.toString().orEmpty()
        // Alan yazıyı biçimlendirmiş olabilir ("5551234567" → "555 123 45 67"): yalnızca harf ve rakamlar karşılaştırılır.
        fun plain(s: String) = s.filter(Char::isLetterOrDigit)
        return if (now.contains(text.trim()) || plain(text).isNotEmpty() && plain(text) in plain(now)) ActionOutcome(true) else ActionOutcome(false, "Yazı alana ulaşmadı.")
    }

    /** Klavyenin Ara/Git tuşu (Android 11+), az önce yazılan odaktaki alanda. */
    private fun submit(): ActionOutcome {
        val field = service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val ok = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            field?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) == true
        return if (ok) ActionOutcome(true) else ActionOutcome(false, "Yazıldı ama klavyenin Ara tuşuna basılamadı; ekrandaki öneriye ya da arama düğmesine dokun.")
    }

    private suspend fun scroll(id: String?, direction: ScrollDirection): ActionOutcome {
        val horizontal = direction == ScrollDirection.Left || direction == ScrollDirection.Right
        val forward = direction == ScrollDirection.Down || direction == ScrollDirection.Right
        // Yöne özel erişilebilirlik eylemi (API 23+): yatay kaydırmada dikey listenin yanlışlıkla kaymasını önler.
        val directional = when (direction) {
            ScrollDirection.Up -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP
            ScrollDirection.Down -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN
            ScrollDirection.Left -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT
            ScrollDirection.Right -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT
        }
        val generic = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        fun supports(n: AccessibilityNodeInfo) = n.actionList.any { it.id == directional.id }

        val explicit = node(id)
        // Önce yöne özel eylemi destekleyen en yakın ata, sonra herhangi bir kaydırılabilir ata.
        var target: AccessibilityNodeInfo? = explicit
        while (target != null && !(target.isScrollable && supports(target))) target = target.parent
        if (target == null && !horizontal) {
            target = explicit
            while (target != null && !target.isScrollable) target = target.parent
        }
        // Dikey kaydırmada yatay sayfalar ve şeritler aday değildir: sayfa değiştirirlerdi.
        fun sideways(n: AccessibilityNodeInfo) = n.className?.toString().orEmpty().let { "ViewPager" in it || "HorizontalScrollView" in it }
        if (!horizontal && target != null && sideways(target)) target = null
        val candidates = reader.lastNodes.values.filter { it.isScrollable && it.refresh() && (horizontal || !sideways(it)) }
        val scrollable = target ?: candidates.firstOrNull { supports(it) } ?: if (!horizontal) candidates.firstOrNull() else null
        if (scrollable != null) {
            val ids = scrollable.actionList.map { it.id }
            val opposite = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            // Yalnızca ters yöne kayabiliyorsa bu yönde içerik bitmiştir: model aynı kaydırmayı tekrarlamasın.
            if (!horizontal && opposite in ids && generic !in ids && directional.id !in ids) return ActionOutcome(false, "Listenin sonu: bu yönde başka içerik yok.")
            val ok = if (supports(scrollable)) scrollable.performAction(directional.id) else scrollable.performAction(generic)
            if (ok) return ActionOutcome(true)
        }
        // Hareketle kaydır: öğe verildiyse onun üstünde, yoksa ekranın ortasında parmak kaydırma.
        // "Sağa kaydır" = sağdaki içeriği getir: parmak sağdan sola gider (sonraki sayfa/fotoğraf).
        val m = service.resources.displayMetrics
        val e = id?.toIntOrNull()?.let { reader.lastElements[it] }
        val cx = e?.let { (it.left + it.right) / 2f } ?: (m.widthPixels / 2f)
        val cy = e?.let { (it.top + it.bottom) / 2f } ?: (m.heightPixels / 2f)
        val halfW = (e?.let { (it.right - it.left) / 2f } ?: (m.widthPixels / 2f)) * 0.7f
        val halfH = (e?.let { (it.bottom - it.top) / 2f } ?: (m.heightPixels / 2f)) * 0.6f
        val dx = halfW.coerceAtLeast(m.widthPixels * 0.15f)
        val dy = halfH.coerceAtLeast(m.heightPixels * 0.12f)
        return when (direction) {
            ScrollDirection.Down -> gesture(cx, cy + dy, cx, cy - dy, 350)
            ScrollDirection.Up -> gesture(cx, cy - dy, cx, cy + dy, 350)
            ScrollDirection.Right -> gesture(cx + dx, cy, cx - dx, cy, 300)
            ScrollDirection.Left -> gesture(cx - dx, cy, cx + dx, cy, 300)
        }
    }

    private companion object {
        const val LONG_PRESS_MS = 800L
        const val GONE = "Öğe artık ekranda yok (ekran değişmiş olabilir)."
    }

    private fun global(action: Int): ActionOutcome =
        if (service.performGlobalAction(action)) ActionOutcome(true) else ActionOutcome(false, "Sistem tuşu çalışmadı.")

    private suspend fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): ActionOutcome {
        val path = Path().apply {
            moveTo(x1.coerceAtLeast(0f), y1.coerceAtLeast(0f))
            lineTo(x2.coerceAtLeast(0f), y2.coerceAtLeast(0f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        // Ada, dokunulacak noktanın üstünde olabilir: hareket sürerken dokunmalar altındaki uygulamaya geçer.
        val overlay = (service as? TAgentAccessibilityService)?.overlay
        overlay?.setTouchable(false)
        // Sistem sonucu hiç bildirmezse görev sonsuza dek beklemesin.
        val ok = try { withTimeoutOrNull(durationMs + 5_000) { suspendCancellableCoroutine { cont ->
            val sent = service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null,
            )
            if (!sent && cont.isActive) cont.resume(false)
        } } ?: false } finally {
            overlay?.setTouchable(true)
        }
        return if (ok) ActionOutcome(true) else ActionOutcome(false, "Dokunma hareketi uygulanamadı.")
    }
}
