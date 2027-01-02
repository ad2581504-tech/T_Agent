package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Adada gösterilecek durum. */
data class OverlayState(
    val status: String,
    val consentId: String? = null,
    val question: String? = null,
    val detail: String? = null,
    /** Görev bitti: Durdur yerine Kapat düğmesi. */
    val finished: Boolean = false,
    val mode: IslandMode = IslandMode.Thinking,
    /** Görevin başladığı an (System.currentTimeMillis); 0 ise süre gösterilmez. */
    val startedAtMs: Long = 0L,
    /** Son adımlar, eskiden yeniye; açık adada liste olarak gösterilir. */
    val steps: List<IslandStep> = emptyList(),
)

/** Adadaki adım listesinin bir satırı. */
data class IslandStep(val text: String, val state: IslandStepState)

enum class IslandStepState { Done, Running, Failed }

/**
 * Ajan başka bir uygulamada çalışırken ekranın üstünde duran ada ([AgentIsland]): şu an ne
 * yapıldığı, her zaman erişilebilen **Durdur** ve gerektiğinde **Evet / Hayır** onayları.
 * Erişilebilirlik paneli olduğu için ek izin gerekmez ve ajanın okuduğu ekran listesine girmez.
 */
class AgentOverlay internal constructor(private val service: AccessibilityService) {

    var onStop: () -> Unit = {}
    var onConsent: (id: String, approve: Boolean) -> Unit = { _, _ -> }

    /** "Uygulamaya dön": T-Agent ekranını öne getirir. */
    var onOpenApp: () -> Unit = {}

    private val main = Handler(Looper.getMainLooper())
    private val wm get() = service.getSystemService(WindowManager::class.java)
    private var root: ComposeView? = null
    private var owner: OverlayOwner? = null

    private var state by mutableStateOf<OverlayState?>(null)
    private var expanded by mutableStateOf(false)
    private val visible = MutableTransitionState(false)
    private val removeView = Runnable { detach() }

    fun show(next: OverlayState) = main.post {
        // Ada açılamazsa (ör. bazı telefonlar pencereyi reddederse) yalnızca ada gösterilmez;
        // hata ana iş parçacığında yükselip uygulamayı ve hizmeti çökertmesin.
        runCatching {
            main.removeCallbacks(removeView)
            state = next
            if (root == null) attach() else root?.let { view ->
                val params = view.layoutParams as WindowManager.LayoutParams
                place(params, next)
                wm.updateViewLayout(view, params)
            }
            visible.targetState = true
        }.onFailure {
            android.util.Log.e("TAgent", "ada açılamadı", it)
            ServiceHealth.record(service, "ada açılamadı: $it")
            detach()
        }
    }

    /** Bu onay sorusu şu an adada görünüyor mu? Görünmüyorsa soruyu bildirim öne çıkarır. */
    fun isAsking(consentId: String): Boolean = root != null && visible.targetState && state?.consentId == consentId

    fun hide() = main.post {
        if (root == null) return@post
        visible.targetState = false
        expanded = false
        // Çıkış animasyonu (150 ms) bitince pencere kaldırılır.
        main.postDelayed(removeView, 220)
    }

    /** Ada penceresi dokunmaları alsın mı; ada yoksa bir şey yapmaz. Pencere yöneticisi uygulayana kadar bekler. */
    internal suspend fun setTouchable(on: Boolean) {
        val changed = kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.Main) {
            val view = root ?: return@withContext false
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return@withContext false
            val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            params.flags = if (on) params.flags and flag.inv() else params.flags or flag
            runCatching { wm.updateViewLayout(view, params) }.isSuccess
        }
        if (changed && !on) kotlinx.coroutines.delay(50)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics).toInt()

    @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetResource") // Pencere servisten açılır, WindowInsets yok.
    private fun statusBarHeight(): Int {
        val id = service.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) service.resources.getDimensionPixelSize(id) else dp(28)
    }

    private fun place(params: WindowManager.LayoutParams, s: OverlayState) {
        params.gravity = gravityFor(s)
        // Üstte ön kameranın hemen altında: kamera deliği yazının üstüne düşmesin.
        params.y = if (s.question != null) dp(56) else statusBarHeight() + dp(4)
    }

    private fun attach() {
        val lifecycle = OverlayOwner().also { owner = it }
        val view = ComposeView(service).apply {
            setViewTreeLifecycleOwner(lifecycle)
            setViewTreeSavedStateRegistryOwner(lifecycle)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val current = state ?: return@setContent
                AnimatedVisibility(
                    visibleState = visible,
                    // Kamera deliğinden çıkıyormuş gibi: üst ortadan, %90'dan yayla büyür.
                    enter = fadeIn(tween(180)) + scaleIn(
                        spring(dampingRatio = 0.75f, stiffness = 420f),
                        initialScale = 0.9f,
                        transformOrigin = TransformOrigin(0.5f, 0f),
                    ),
                    // Çıkış girişten hızlı.
                    exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.95f, transformOrigin = TransformOrigin(0.5f, 0f)),
                ) {
                    AgentIsland(
                        state = current,
                        expanded = expanded,
                        onToggle = { expanded = !expanded },
                        onStop = onStop,
                        onConsent = onConsent,
                        onOpenApp = onOpenApp,
                        onClose = { hide() },
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            state?.let { place(this, it) }
        }
        lifecycle.start()
        wm.addView(view, params)
        root = view
    }

    companion object {
        /** Soru alttan sorulur: formların Kaydet (✓) düğmesi üst köşededir, ada onu örtüyordu. */
        fun gravityFor(s: OverlayState): Int = (if (s.question != null) Gravity.BOTTOM else Gravity.TOP) or Gravity.CENTER_HORIZONTAL
    }

    private fun detach() {
        root?.let { runCatching { wm.removeView(it) } }
        owner?.stop()
        root = null
        owner = null
    }
}

/** Servis penceresindeki ComposeView'un istediği yaşam döngüsü ve SavedState sahibi. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
