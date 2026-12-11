package tr.tubitak.tagent.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R

/** Görev ekranının kullanıcı eylemleri (UDF: olaylar yukarı). */
data class HomeActions(
    val onGoalChange: (String) -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onConsent: (Boolean) -> Unit = {},
    val onNewTask: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenSetup: () -> Unit = {},
    val onQuickCommand: (String) -> Unit = {},
    val onOpenApiKey: () -> Unit = {},
    val onOpenAutostart: () -> Unit = {},
    val onOpenBattery: () -> Unit = {},
    val onOpenAccessibilitySettings: () -> Unit = {},
    val onCopyDiagnostics: () -> Unit = {},
    /** Xiaomi "Diğer izinler" (arka planda açılır pencere); `null` ise Xiaomi değil, gösterilmez. */
    val onOpenMiuiPermissions: (() -> Unit)? = null,
    /** Sesle görev söyleme; `null` ise telefonda konuşma tanıma yok, düğme gösterilmez. */
    val onVoice: (() -> Unit)? = null,
    /** Sonucu sesli okuma; `null` ise düğme gösterilmez. */
    val onSpeak: (() -> Unit)? = null,
)

/**
 * Durumsuz görev ekranı. Telefonda tek sütun; tablet/katlanabilirde (≥ 840 dp)
 * solda görev ve canlı kart, sağda adım geçmişi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: AgentUiState,
    accessibilityEnabled: Boolean,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    apiKeySet: Boolean = true,
    serviceBroken: Boolean = false,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = actions.onOpenSettings, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.action_settings))
                    }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                Row(Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        MainPane(state, accessibilityEnabled, apiKeySet, serviceBroken, actions)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        StepHistory(state.steps)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    MainPane(state, accessibilityEnabled, apiKeySet, serviceBroken, actions)
                    if (state.steps.isNotEmpty()) {
                        Spacer(Modifier.height(24.dp))
                        StepHistory(state.steps)
                    }
                }
            }
        }
    }

    state.consent?.let { ConsentDialog(it, onDecision = actions.onConsent) }
}

@Composable
private fun MainPane(state: AgentUiState, accessibilityEnabled: Boolean, apiKeySet: Boolean, serviceBroken: Boolean, actions: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        when {
            state.state.isRunning -> LiveStepCard(state, onStop = actions.onStop)
            state.showResult -> ResultCard(state, onNewTask = actions.onNewTask, onSpeak = actions.onSpeak)
            else -> {
                Greeting()
                if (serviceBroken) ServiceBrokenCard(actions)
                TaskInput(state, actions)
                QuickCommands(actions.onQuickCommand)
                if (!accessibilityEnabled && !serviceBroken) AccessibilityOffCard(actions.onOpenSetup)
                if (!apiKeySet) ApiKeyCard(actions.onOpenApiKey)
                ExampleTasks(actions.onGoalChange)
            }
        }
    }
}

/** Gemini tarzı karşılama: büyük, sade başlık. */
@Composable
private fun Greeting() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 8.dp)) {
        Text(
            stringResource(R.string.home_greeting),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(R.string.task_title), style = MaterialTheme.typography.headlineSmall)
    }
}

/** Tek dokunuşla çalışan hazır komutlar (modele sorulmaz, internetsiz). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCommands(onRun: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.quick_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        Text(stringResource(R.string.quick_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val commands = listOf(
            R.string.quick_torch, R.string.quick_alarm, R.string.quick_wifi,
            R.string.quick_text, R.string.quick_whatsapp, R.string.quick_volume,
            R.string.quick_battery, R.string.quick_weather,
        ).map { stringResource(it) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 2,
        ) {
            commands.forEach { text ->
                FilledTonalButton(
                    onClick = { onRun(text) },
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) {
                    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/**
 * Hizmet ayarlarda açık ama telefon onu durdurmuş ("Bu hizmet düzgün çalışmıyor"). Xiaomi/Redmi
 * telefonlarda genellikle otomatik başlatma kapalı veya pil kısıtlaması açık olduğu içindir.
 */
@Composable
private fun ServiceBrokenCard(actions: HomeActions) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.broken_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            Text(stringResource(R.string.broken_body), style = MaterialTheme.typography.bodyMedium)
            listOf(R.string.broken_step1, R.string.broken_step2, R.string.broken_step3, R.string.broken_step4).forEachIndexed { i, res ->
                Text("${i + 1}. " + stringResource(res), style = MaterialTheme.typography.bodyMedium)
            }
            FilledTonalButton(onClick = actions.onOpenAutostart, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.broken_autostart), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(onClick = actions.onOpenBattery, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.broken_battery), style = MaterialTheme.typography.labelLarge)
            }
            FilledTonalButton(onClick = actions.onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.broken_accessibility), style = MaterialTheme.typography.labelLarge)
            }
            actions.onOpenMiuiPermissions?.let { open ->
                Text(stringResource(R.string.broken_popups_hint), style = MaterialTheme.typography.bodyMedium)
                FilledTonalButton(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.broken_popups), style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(stringResource(R.string.broken_diag_hint), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = actions.onCopyDiagnostics, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.broken_copy_diag), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Yapay zekâ anahtarı yoksa: hazır komutlar çalışır, diğer görevler için anahtar gerekir. */
@Composable
private fun ApiKeyCard(onOpenApiKey: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_key), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.key_card_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            Text(stringResource(R.string.key_card_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpenApiKey, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.key_card_action), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AccessibilityOffCard(onOpenSetup: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.a11y_off_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.a11y_off_body), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onOpenSetup, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.a11y_open_setup), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Gemini tarzı yuvarlak görev kutusu; sağdaki düğmeyle başlatılır. */
@Composable
private fun TaskInput(state: AgentUiState, actions: HomeActions) {
    OutlinedTextField(
        value = state.goal,
        onValueChange = actions.onGoalChange,
        placeholder = { Text(stringResource(R.string.task_hint), style = MaterialTheme.typography.bodyLarge) },
        textStyle = MaterialTheme.typography.bodyLarge,
        minLines = 2,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { if (state.canStart) actions.onStart() }),
        trailingIcon = {
            // Kutu boşken mikrofon (sesle söyle), yazı varken gönder düğmesi: tek, büyük, belirgin düğme.
            val voice = actions.onVoice
            if (state.goal.isBlank() && voice != null && !state.state.isRunning) {
                FilledIconButton(onClick = voice, modifier = Modifier.padding(end = 8.dp).size(56.dp)) {
                    Icon(painterResource(R.drawable.ic_mic), contentDescription = stringResource(R.string.voice_input))
                }
            } else {
                FilledIconButton(
                    onClick = actions.onStart,
                    enabled = state.canStart,
                    modifier = Modifier.padding(end = 8.dp).size(56.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_send), contentDescription = stringResource(R.string.action_start))
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Yapay zekâ ile yapılan örnek görevler: dokununca kutuya yazılır. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExampleTasks(onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.task_examples), style = MaterialTheme.typography.titleMedium)
        val examples = listOf(R.string.example_wifi, R.string.example_alarm, R.string.example_message).map { stringResource(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            examples.forEach { text ->
                SuggestionChip(
                    onClick = { onPick(text) },
                    shape = RoundedCornerShape(16.dp),
                    label = { Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
}
