package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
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
        is Action.TypeText -> type(action.elementId, action.text)
        is Action.Scroll -> scroll(action.elementId, action.direction)
        Action.Back -> global(AccessibilityService.GLOBAL_ACTION_BACK)
        Action.Home -> global(AccessibilityService.GLOBAL_ACTION_HOME)
        else -> ActionOutcome(false, "Bu eylem burada uygulanmaz.")
    }

    private fun node(id: String?): AccessibilityNodeInfo? {
        val n = id?.toIntOrNull()?.let { reader.lastNodes[it] } ?: return null
        return n.takeIf { it.refresh() }
    }

    private fun center(id: String?): Pair<Float, Float>? {
        val e = id?.toIntOrNull()?.let { reader.lastElements[it] } ?: return null
        return ((e.left + e.right) / 2f) to ((e.top + e.bottom) / 2f)
    }

    private suspend fun tap(id: String?, x: Double?, y: Double?, long: Boolean): ActionOutcome {
        val actionId = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        node(id)?.let { n ->
            var target: AccessibilityNodeInfo? = n
            var hops = 0
            while (target != null && hops < 6) {
                val able = if (long) target.isLongClickable else target.isClickable
                if (able && target.performAction(actionId)) return ActionOutcome(true)
                target = target.parent
                hops++
            }
        }
        val point = center(id) ?: if (x != null && y != null) x.toFloat() to y.toFloat() else null
            ?: return ActionOutcome(false, "Öğe ekranda bulunamadı (ekran değişmiş olabilir).")
        return gesture(point.first, point.second, point.first, point.second, if (long) 800 else 60)
    }

    private suspend fun type(id: String?, text: String): ActionOutcome {
        val field = node(id)?.takeIf { it.isEditable }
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
        return if (now.contains(text.trim())) ActionOutcome(true) else ActionOutcome(false, "Yazı alana ulaşmadı (alanda: \"${now.take(40)}\").")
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
        val candidates = reader.lastNodes.values.filter { it.isScrollable && it.refresh() }
        val scrollable = target ?: candidates.firstOrNull { supports(it) } ?: if (!horizontal) candidates.firstOrNull() else null
        if (scrollable != null) {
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

    private fun global(action: Int): ActionOutcome =
        if (service.performGlobalAction(action)) ActionOutcome(true) else ActionOutcome(false, "Sistem tuşu çalışmadı.")

    private suspend fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): ActionOutcome {
        val path = Path().apply {
            moveTo(x1.coerceAtLeast(0f), y1.coerceAtLeast(0f))
            lineTo(x2.coerceAtLeast(0f), y2.coerceAtLeast(0f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val ok = suspendCancellableCoroutine { cont ->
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
        }
        return if (ok) ActionOutcome(true) else ActionOutcome(false, "Dokunma hareketi uygulanamadı.")
    }
}
