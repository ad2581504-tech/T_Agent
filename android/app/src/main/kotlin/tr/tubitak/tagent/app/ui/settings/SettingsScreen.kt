package tr.tubitak.tagent.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.app.ui.components.BigOutlinedButton
import tr.tubitak.tagent.data.store.AppSettings

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val hasApiKey: Boolean = false,
    val apiKeyDraft: String = "",
    val budgetDraft: String = "1.0",
    val accessibilityEnabled: Boolean = false,
    val versionName: String = "",
    val hasGeminiKey: Boolean = false,
    val geminiKeyDraft: String = "",
    /** Rehber izni verildi mi ("Kızımı ara"). */
    val contactsGranted: Boolean = false,
    val hasElevenKey: Boolean = false,
    val elevenKeyDraft: String = "",
    /** Telefondaki ses modelinin durumu (eller serbest ve uyandırma sözü için); ekranda tek satır. */
    val voiceModelStatus: String? = null,
    /** Model indirilemediyse "Yeniden dene" gösterilir. */
    val voiceModelFailed: Boolean = false,
    val micGranted: Boolean = false,
    /** Yerel konumlandırıcı (GoClick-TR): indirme yüzdesi, hazır mı, indirilemedi mi. */
    val localModelPercent: Int? = null,
    val localModelReady: Boolean = false,
    val localModelFailed: Boolean = false,
)

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onApiKeyDraft: (String) -> Unit = {},
    val onSaveApiKey: () -> Unit = {},
    val onClearApiKey: () -> Unit = {},
    val onPlanner: (String) -> Unit = {},
    val onVerifier: (String) -> Unit = {},
    val onGrounder: (String) -> Unit = {},
    val onPrivacy: (Boolean) -> Unit = {},
    val onSpeakResults: (Boolean) -> Unit = {},
    val onBudgetDraft: (String) -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onRerunOnboarding: () -> Unit = {},
    val onOpenKeyWebsite: () -> Unit = {},
    val onPasteKey: () -> Unit = {},
    val onCopyDiagnostics: () -> Unit = {},
    val onProvider: (String) -> Unit = {},
    val onUseBackup: (Boolean) -> Unit = {},
    val onGeminiKeyDraft: (String) -> Unit = {},
    val onSaveGeminiKey: () -> Unit = {},
    val onClearGeminiKey: () -> Unit = {},
    val onGeminiModel: (String) -> Unit = {},
    val onOpenGeminiWebsite: () -> Unit = {},
    val onPasteGeminiKey: () -> Unit = {},
    val onAdvanced: (Boolean) -> Unit = {},
    val onGrantContacts: () -> Unit = {},
    val onElderMode: (Boolean) -> Unit = {},
    val onHandsFree: (Boolean) -> Unit = {},
    val onWakeWord: (Boolean) -> Unit = {},
    val onVoice: (String) -> Unit = {},
    val onTestVoice: () -> Unit = {},
    val onRetryVoiceModel: () -> Unit = {},
    val onElevenKeyDraft: (String) -> Unit = {},
    val onSaveElevenKey: () -> Unit = {},
    val onClearElevenKey: () -> Unit = {},
    val onPasteElevenKey: () -> Unit = {},
    val onOpenElevenWebsite: () -> Unit = {},
    val onElevenVoice: (String) -> Unit = {},
    val onGeminiTts: (String) -> Unit = {},
    val onDownloadLocalModel: () -> Unit = {},
    val onLocalGrounder: (Boolean) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    diagnostics: String? = null,
    fixSteps: List<tr.tubitak.tagent.app.ui.home.FixStep> = emptyList(),
) {
    val advanced = state.settings.advancedSettings
    var fixing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Sade / Gelişmiş: yaşlı kullanıcı yalnızca gerekenleri görür.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to R.string.settings_mode_simple, true to R.string.settings_mode_advanced).forEach { (value, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = advanced == value,
                        onClick = { actions.onAdvanced(value) },
                        label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text(stringResource(R.string.settings_mode_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()

            VoiceAndLookSection(state, actions, advanced)
            HorizontalDivider()

            Section(stringResource(R.string.settings_service))
            Text(
                stringResource(if (state.accessibilityEnabled) R.string.settings_service_on else R.string.settings_service_off),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (!state.accessibilityEnabled) {
                BigOutlinedButton(stringResource(R.string.settings_service_open), onClick = actions.onOpenAccessibilitySettings)
            }
            if (fixSteps.isNotEmpty()) {
                if (fixing) {
                    tr.tubitak.tagent.app.ui.home.FixWizard(fixSteps, onClose = { fixing = false })
                } else {
                    BigOutlinedButton(stringResource(R.string.settings_phone_setup), onClick = { fixing = true })
                }
            }
            HorizontalDivider()

            Section(stringResource(R.string.settings_provider))
            Text(stringResource(R.string.settings_provider_fixed), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()

            SwitchRow(
                title = stringResource(R.string.settings_speak),
                body = stringResource(R.string.settings_speak_body),
                checked = state.settings.speakResults,
                onChange = actions.onSpeakResults,
            )
            SwitchRow(
                title = stringResource(R.string.settings_privacy),
                body = stringResource(R.string.settings_privacy_body),
                checked = state.settings.privacyMode,
                onChange = actions.onPrivacy,
            )
            // Rehber izni: "Kızımı ara" gibi komutlar için.
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_contacts), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_contacts_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                if (state.contactsGranted) {
                    Text(stringResource(R.string.settings_contacts_on), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                } else {
                    androidx.compose.material3.FilledTonalButton(onClick = actions.onGrantContacts, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.settings_contacts_grant), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (advanced) {
                SwitchRow(
                    title = stringResource(R.string.settings_verification),
                    body = stringResource(R.string.settings_verification_body),
                    checked = true,
                    onChange = null,
                )
                HorizontalDivider()
                OutlinedTextField(
                    value = state.budgetDraft,
                    onValueChange = actions.onBudgetDraft,
                    label = { Text(stringResource(R.string.settings_budget)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider()
                LocalModelSection(state, actions)
            }
            HorizontalDivider()
            BigOutlinedButton(stringResource(R.string.settings_rerun_onboarding), onClick = actions.onRerunOnboarding)
            if (diagnostics != null) {
                HorizontalDivider()
                Section(stringResource(R.string.settings_diagnostics))
                Text(
                    diagnostics.take(if (advanced) 3_000 else 1_200),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
                BigOutlinedButton(stringResource(R.string.settings_copy_diagnostics), onClick = actions.onCopyDiagnostics)
            }
            Text(
                stringResource(R.string.settings_version, state.versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Telefonda çalışan konumlandırıcı modeli: indirme ve aç/kapa (yalnız gelişmiş görünüm). */
@Composable
internal fun LocalModelSection(state: SettingsUiState, actions: SettingsActions) {
    val mb = (tr.tubitak.tagent.app.agent.LocalModel.MODEL_BYTES / 1_000_000).toInt()
    Section(stringResource(R.string.settings_local_title))
    Text(stringResource(R.string.settings_local_body, mb), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val percent = state.localModelPercent
    when {
        state.localModelReady -> Text(stringResource(R.string.settings_local_ready), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        percent != null -> {
            Text(stringResource(R.string.settings_local_downloading, percent), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
        }
        else -> {
            if (state.localModelFailed) {
                Text(stringResource(R.string.settings_local_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            BigOutlinedButton(stringResource(R.string.settings_local_download, mb), onClick = actions.onDownloadLocalModel)
        }
    }
    SwitchRow(
        title = stringResource(R.string.settings_local_switch),
        body = stringResource(R.string.settings_local_switch_body),
        checked = state.localModelReady && state.settings.localGrounder,
        onChange = if (state.localModelReady) actions.onLocalGrounder else null,
    )
}

/** Yaşlı modu, eller serbest, uyandırma sözü ve konuşan ses. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VoiceAndLookSection(state: SettingsUiState, actions: SettingsActions, advanced: Boolean) {
    val s = state.settings
    Section(stringResource(R.string.settings_look_voice))
    SwitchRow(
        title = stringResource(R.string.settings_elder),
        body = stringResource(R.string.settings_elder_body),
        checked = s.elderMode,
        onChange = actions.onElderMode,
    )
    SwitchRow(
        title = stringResource(R.string.settings_hands_free),
        body = stringResource(R.string.settings_hands_free_body),
        checked = s.handsFree,
        onChange = actions.onHandsFree,
    )
    SwitchRow(
        title = stringResource(R.string.settings_wake),
        body = stringResource(R.string.settings_wake_body),
        checked = s.wakeWord,
        onChange = actions.onWakeWord,
    )
    if (s.handsFree || s.wakeWord) {
        if (!state.micGranted) {
            Text(stringResource(R.string.settings_mic_needed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        state.voiceModelStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (state.voiceModelFailed) BigOutlinedButton(stringResource(R.string.settings_voice_model_retry), onClick = actions.onRetryVoiceModel)
    }
    Text(stringResource(R.string.settings_voice), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.settings_voice_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    BigOutlinedButton(stringResource(R.string.settings_test_voice), onClick = actions.onTestVoice)
}

/** Anahtarın nasıl alınacağını adım adım anlatır; siteyi ve panodan yapıştırmayı tek dokunuşa indirir. */
@Composable
private fun ApiKeyHelp(actions: SettingsActions) {
    androidx.compose.material3.Card(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.key_help_title), style = MaterialTheme.typography.titleMedium)
            listOf(R.string.key_help_1, R.string.key_help_2, R.string.key_help_3, R.string.key_help_4).forEachIndexed { i, res ->
                Text("${i + 1}. " + stringResource(res), style = MaterialTheme.typography.bodyMedium)
            }
            BigButton(stringResource(R.string.key_help_open_site), onClick = actions.onOpenKeyWebsite)
            BigOutlinedButton(stringResource(R.string.key_help_paste), onClick = actions.onPasteKey)
        }
    }
}

/** Gemini anahtarı: Google AI Studio'da Google hesabıyla ücretsiz alınır. */
@Composable
private fun GeminiKeyHelp(actions: SettingsActions) {
    androidx.compose.material3.Card(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.gemini_help_title), style = MaterialTheme.typography.titleMedium)
            listOf(R.string.gemini_help_1, R.string.gemini_help_2, R.string.gemini_help_3).forEachIndexed { i, res ->
                Text("${i + 1}. " + stringResource(res), style = MaterialTheme.typography.bodyMedium)
            }
            BigButton(stringResource(R.string.gemini_help_open_site), onClick = actions.onOpenGeminiWebsite)
            BigOutlinedButton(stringResource(R.string.key_help_paste), onClick = actions.onPasteGeminiKey)
        }
    }
}

@Composable
private fun KeyField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
}

@Composable
private fun ModelField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Satırın tamamı dokunulabilir; [onChange] null ise anahtar kilitli (salt bilgi). */
@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: ((Boolean) -> Unit)?) {
    val rowModifier = if (onChange != null) {
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    Row(
        rowModifier.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = onChange != null)
    }
}
