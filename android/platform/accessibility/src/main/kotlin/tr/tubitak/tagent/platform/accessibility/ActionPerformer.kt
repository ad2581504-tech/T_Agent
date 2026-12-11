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
        val forward = direction == ScrollDirection.Down || direction == ScrollDirection.Right
        val actionId = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        val explicit = node(id)
        var target: AccessibilityNodeInfo? = explicit
        while (target != null && !target.isScrollable) target = target.parent
        val scrollable = target ?: reader.lastNodes.values.firstOrNull { it.isScrollable && it.refresh() }
        if (scrollable?.performAction(actionId) == true) return ActionOutcome(true)
        // Hareketle kaydır: ekranın ortasından parmak kaydırma.
        val m = service.resources.displayMetrics
        val cx = m.widthPixels / 2f
        val cy = m.heightPixels / 2f
        val dy = m.heightPixels * 0.3f
        val dx = m.widthPixels * 0.3f
        return when (direction) {
            ScrollDirection.Down -> gesture(cx, cy + dy, cx, cy - dy, 350)
            ScrollDirection.Up -> gesture(cx, cy - dy, cx, cy + dy, 350)
            ScrollDirection.Right -> gesture(cx + dx, cy, cx - dx, cy, 350)
            ScrollDirection.Left -> gesture(cx - dx, cy, cx + dx, cy, 350)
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
