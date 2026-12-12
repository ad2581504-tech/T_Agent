package tr.tubitak.tagent.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.app.ui.components.BigOutlinedButton
import tr.tubitak.tagent.app.ui.theme.LocalStatusColors

/** Kurulum sihirbazının sayfaları. */
enum class OnboardingPage { Welcome, Disclosure, Accessibility }

data class OnboardingState(
    val page: OnboardingPage = OnboardingPage.Welcome,
    val disclosureChecked: Boolean = false,
    val accessibilityEnabled: Boolean = false,
)

data class OnboardingActions(
    val onNext: () -> Unit = {},
    val onCheckDisclosure: (Boolean) -> Unit = {},
    val onAccept: () -> Unit = {},
    val onDecline: () -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onOpenAppInfo: () -> Unit = {},
    val onFinish: () -> Unit = {},
    /** Yalnızca Xiaomi/Redmi/POCO'da: HyperOS'un hizmeti durdurmaması için üç ayar. `null` ise gösterilmez. */
    val xiaomi: XiaomiSetupActions? = null,
    /** "Arka planda çalışmasına izin ver" sistem penceresi; `null` ise zaten izinli, gösterilmez. */
    val onAllowBackground: (() -> Unit)? = null,
    /** "Yazılar büyük olsun mu?" (yaşlı modu). */
    val onElderMode: (Boolean) -> Unit = {},
)

data class XiaomiSetupActions(
    val onAutostart: () -> Unit = {},
    val onBattery: () -> Unit = {},
    val onOtherPermissions: () -> Unit = {},
)

/**
 * Kurulum sihirbazı. Play politikasının "uygulama içi belirgin açıklama +
 * olumlu kullanıcı eylemiyle onay" şartı 2. sayfada karşılanır: kutu
 * işaretlenmeden "Kabul ediyorum" etkinleşmez.
 */
@Composable
fun OnboardingScreen(state: OnboardingState, actions: OnboardingActions, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                stringResource(R.string.onb_step, state.page.ordinal + 1, OnboardingPage.entries.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (state.page) {
                OnboardingPage.Welcome -> Welcome(actions, tr.tubitak.tagent.app.ui.theme.LocalElderMode.current)
                OnboardingPage.Disclosure -> Disclosure(state, actions)
                OnboardingPage.Accessibility -> AccessibilitySetup(state, actions)
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Point(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Welcome(actions: OnboardingActions, elder: Boolean) {
    Title(stringResource(R.string.onb_welcome_title))
    Text(stringResource(R.string.onb_welcome_body), style = MaterialTheme.typography.bodyLarge)
    Point(stringResource(R.string.onb_welcome_point1))
    Point(stringResource(R.string.onb_welcome_point2))
    Point(stringResource(R.string.onb_welcome_point3))
    // İlk soru: yazı büyüklüğü. Anahtar değişince ekran hemen büyür, kişi farkı görür.
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .toggleable(value = elder, role = Role.Switch, onValueChange = actions.onElderMode)
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.onb_elder_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.onb_elder_body), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(12.dp))
            androidx.compose.material3.Switch(checked = elder, onCheckedChange = null)
        }
    }
    Spacer(Modifier.height(8.dp))
    BigButton(stringResource(R.string.action_continue), onClick = actions.onNext)
}

@Composable
private fun Disclosure(state: OnboardingState, actions: OnboardingActions) {
    Title(stringResource(R.string.onb_disclosure_title))
    Text(stringResource(R.string.onb_disclosure_body), style = MaterialTheme.typography.bodyLarge)
    Point(stringResource(R.string.onb_disclosure_point1))
    Point(stringResource(R.string.onb_disclosure_point2))
    Point(stringResource(R.string.onb_disclosure_point3))
    Point(stringResource(R.string.onb_disclosure_point4))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .toggleable(
                    value = state.disclosureChecked,
                    role = Role.Checkbox,
                    onValueChange = actions.onCheckDisclosure,
                )
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = state.disclosureChecked, onCheckedChange = null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.onb_disclosure_checkbox), style = MaterialTheme.typography.bodyLarge)
        }
    }
    BigButton(stringResource(R.string.onb_accept), onClick = actions.onAccept, enabled = state.disclosureChecked)
    BigOutlinedButton(stringResource(R.string.onb_decline), onClick = actions.onDecline)
    Text(
        stringResource(R.string.onb_declined_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun AccessibilitySetup(state: OnboardingState, actions: OnboardingActions) {
    Title(stringResource(R.string.onb_a11y_title))
    Text(stringResource(R.string.onb_a11y_body), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.onb_a11y_step1), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.onb_a11y_step2), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.onb_a11y_step3), style = MaterialTheme.typography.bodyLarge)
    BigButton(stringResource(R.string.onb_open_a11y_settings), onClick = actions.onOpenAccessibilitySettings)
    BigOutlinedButton(stringResource(R.string.onb_open_app_info), onClick = actions.onOpenAppInfo)
    actions.onAllowBackground?.let { allow ->
        Text(stringResource(R.string.fix_battery_b), style = MaterialTheme.typography.bodyLarge)
        BigOutlinedButton(stringResource(R.string.fix_battery_t), onClick = allow)
    }

    actions.xiaomi?.let { XiaomiSetup(it) }

    val status = LocalStatusColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(
            painterResource(if (state.accessibilityEnabled) R.drawable.ic_check_circle else R.drawable.ic_info),
            contentDescription = null,
            tint = if (state.accessibilityEnabled) status.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(if (state.accessibilityEnabled) R.string.onb_a11y_enabled else R.string.onb_a11y_disabled),
            style = MaterialTheme.typography.titleMedium,
        )
    }
    if (state.accessibilityEnabled) {
        BigButton(stringResource(R.string.onb_finish), onClick = actions.onFinish)
    } else {
        TextButton(onClick = actions.onFinish, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.onb_skip), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Xiaomi telefonlar hizmeti arka planda durdurabildiği için kurulumda üç ayar baştan yapılır. */
@Composable
private fun XiaomiSetup(actions: XiaomiSetupActions) {
    androidx.compose.material3.Card(
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(20.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.onb_xiaomi_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.onb_xiaomi_body), style = MaterialTheme.typography.bodyMedium)
            listOf(
                R.string.broken_autostart to actions.onAutostart,
                R.string.broken_battery to actions.onBattery,
                R.string.broken_popups to actions.onOtherPermissions,
            ).forEachIndexed { i, (label, onClick) ->
                androidx.compose.material3.FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("${i + 1}. " + stringResource(label), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
