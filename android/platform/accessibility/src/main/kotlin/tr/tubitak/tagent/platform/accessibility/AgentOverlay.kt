package tr.tubitak.tagent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Panelde gösterilecek durum. */
data class OverlayState(
    val status: String,
    val consentId: String? = null,
    val question: String? = null,
    val detail: String? = null,
    /** Görev bitti: Durdur yerine Kapat düğmesi. */
    val finished: Boolean = false,
)

/**
 * Ajan başka bir uygulamada çalışırken ekranın üstünde duran küçük panel:
 * "şu an ne yapıyorum", büyük kırmızı **Durdur** düğmesi ve gerektiğinde
 * **Evet / Hayır** onay soruları. Erişilebilirlik paneli olduğu için ek izin gerekmez
 * ve ajanın okuduğu ekran listesine girmez.
 */
class AgentOverlay internal constructor(private val service: AccessibilityService) {

    var onStop: () -> Unit = {}
    var onConsent: (id: String, approve: Boolean) -> Unit = { _, _ -> }

    /** "Uygulamaya dön": T-Agent ekranını öne getirir. */
    var onOpenApp: () -> Unit = {}

    private val main = Handler(Looper.getMainLooper())
    private val wm get() = service.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null

    fun show(state: OverlayState) = main.post {
        // Panel açılamazsa (ör. bazı telefonlar pencereyi reddederse) yalnızca panel gösterilmez;
        // hata ana iş parçacığında yükselip uygulamayı ve hizmeti çökertmesin.
        runCatching { render(state) }.onFailure {
            android.util.Log.e("TAgent", "panel açılamadı", it)
            ServiceHealth.record(service, "panel açılamadı: $it")
            root = null
        }
    }

    fun hide() = main.post {
        root?.let { runCatching { wm.removeView(it) } }
        root = null
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), service.resources.displayMetrics).toInt()

    private fun render(state: OverlayState) {
        val view = root ?: create().also { root = it }
        view.removeAllViews()
        view.addView(text(state.status, 17f, bold = state.question == null))
        val back = Color.parseColor("#3A4A66")
        val row = LinearLayout(service).apply { orientation = LinearLayout.HORIZONTAL }
        if (state.question != null && state.consentId != null) {
            view.addView(text(state.question, 19f, bold = true))
            state.detail?.let { view.addView(text(it, 15f, bold = false)) }
            row.addView(button("Hayır", Color.parseColor("#B3261E")) { onConsent(state.consentId, false) }, weighted())
            row.addView(button("Evet, yap", Color.parseColor("#1A7343")) { onConsent(state.consentId, true) }, weighted())
            view.addView(row)
            view.addView(button("Uygulamaya dön", back) { onOpenApp() }, full())
        } else if (state.finished) {
            row.addView(button("Kapat", back) { hide() }, weighted())
            row.addView(button("Uygulamaya dön", Color.parseColor("#315ECB")) { hide(); onOpenApp() }, weighted())
            view.addView(row)
        } else {
            row.addView(button("Uygulamaya dön", back) { onOpenApp() }, weighted())
            row.addView(button("Durdur", Color.parseColor("#B3261E")) { onStop() }, weighted())
            view.addView(row)
        }
    }

    private fun full() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
        setMargins(dp(4), dp(8), dp(4), 0)
    }

    private fun weighted() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
        setMargins(dp(4), dp(8), dp(4), 0)
    }

    private fun create(): LinearLayout {
        val layout = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#F215213B"))
            }
            elevation = dp(8).toFloat()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            x = 0
            y = dp(36)
            horizontalMargin = 0.03f
        }
        wm.addView(layout, params)
        return layout
    }

    private fun text(value: String, sizeSp: Float, bold: Boolean) = TextView(service).apply {
        text = value
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun button(label: String, color: Int, onClick: () -> Unit) = Button(service).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        minHeight = dp(56)
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(color)
        }
        setOnClickListener { onClick() }
    }
}
