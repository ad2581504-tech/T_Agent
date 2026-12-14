package tr.tubitak.tagent.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tr.tubitak.tagent.platform.accessibility.AgentIsland
import tr.tubitak.tagent.platform.accessibility.IslandMode
import tr.tubitak.tagent.platform.accessibility.IslandStep
import tr.tubitak.tagent.platform.accessibility.IslandStepState
import tr.tubitak.tagent.platform.accessibility.OverlayState

/** Kendi adamızın görüntüleri: başka bir uygulamanın üstünde, kameranın hemen altında. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h560dp-xxhdpi")
class IslandScreenshotTest {

    @get:Rule val compose = createComposeRule()

    @Before fun stillOrbs() {
        android.provider.Settings.Global.putFloat(
            androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            0f,
        )
    }

    @androidx.compose.runtime.Composable
    private fun Scene(state: OverlayState, expanded: Boolean, dark: Boolean) {
        // Arkada başka bir uygulama varmış gibi sade bir zemin; üstte kamera deliği.
        Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF111314) else Color(0xFFEEF0F2))) {
            Column(Modifier.fillMaxWidth().padding(top = 96.dp, start = 24.dp, end = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(5) { Box(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(if (dark) Color(0xFF23272A) else Color.White)) }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(12.dp).clip(CircleShape).background(Color.Black))
            AgentIsland(
                state = state, expanded = expanded, onToggle = {}, onStop = {}, onConsent = { _, _ -> },
                onOpenApp = {}, onClose = {},
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
            )
        }
    }

    private fun shot(name: String, state: OverlayState, expanded: Boolean = false, dark: Boolean = false) {
        compose.setContent { Scene(state, expanded, dark) }
        compose.onRoot().captureRoboImage("$DIR/$name.png")
    }

    /** Açılma animasyonunun kareleri (yay): rapor ve önizleme için tek tek kaydedilir. */
    @Test
    fun openAnimationFrames() {
        var open by androidx.compose.runtime.mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { Scene(OverlayState("Wi-Fi anahtarına dokunuyorum", mode = IslandMode.Acting), open, dark = false) }
        compose.mainClock.advanceTimeByFrame()
        open = true
        var t = 0L
        listOf(16L, 64L, 112L, 160L, 224L, 320L, 480L).forEachIndexed { i, at ->
            compose.mainClock.advanceTimeBy(at - t)
            t = at
            compose.onRoot().captureRoboImage("$DIR/ada_animasyon/kare_${i + 1}_${at}ms.png")
        }
    }

    @Test fun thinking() = shot("31_ada_dusunuyor", OverlayState("Düşünüyorum…", mode = IslandMode.Thinking))
    @Test fun acting() = shot("32_ada_islem", OverlayState("Wi-Fi anahtarına dokunuyorum", mode = IslandMode.Acting))
    @Test fun actingOpen() = shot("33_ada_acik", OverlayState("Wi-Fi anahtarına dokunuyorum", mode = IslandMode.Acting), expanded = true)
    @Test fun consent() = shot(
        "34_ada_onay",
        OverlayState("Onayınızı bekliyorum", "c1", "Aziz'e mesaj göndereyim mi?", "Mesaj: \"bu bir test mesajıdır\"", mode = IslandMode.Waiting),
    )
    @Test fun done() = shot("35_ada_bitti", OverlayState("Tamamlandı. Wi-Fi açıldı.", finished = true, mode = IslandMode.Done))
    @Test fun actingDark() = shot("36_ada_koyu_zemin", OverlayState("Saat 7'ye alarm kuruyorum", mode = IslandMode.Acting), dark = true)

    /** Açık ada: geçen süre ve son adımlar (saat elle ilerletilir, süre sayacı testi bekletmez). */
    @Test
    fun actingOpenWithSteps() {
        compose.mainClock.autoAdvance = false
        val state = OverlayState(
            "Aziz aranıyor", mode = IslandMode.Acting, startedAtMs = System.currentTimeMillis() - 8_000,
            steps = listOf(
                IslandStep("WhatsApp açıldı", IslandStepState.Done),
                IslandStep("Aziz aranıyor", IslandStepState.Running),
            ),
        )
        compose.setContent { Scene(state, expanded = true, dark = false) }
        repeat(30) { compose.mainClock.advanceTimeByFrame() }
        compose.onRoot().captureRoboImage("$DIR/37_ada_adimlar_sure.png")
    }

    @Test
    fun actingCollapsedWithTime() {
        compose.mainClock.autoAdvance = false
        val state = OverlayState("WhatsApp açılıyor", mode = IslandMode.Acting, startedAtMs = System.currentTimeMillis() - 8_000)
        compose.setContent { Scene(state, expanded = false, dark = false) }
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        compose.onRoot().captureRoboImage("$DIR/38_ada_sure.png")
    }

    private companion object { const val DIR = "build/outputs/roborazzi" }
}
