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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import tr.tubitak.tagent.app.ui.theme.LocalStatusColors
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.riseIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip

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
    /** Biten görevi aynı metinle yeniden başlat. */
    val onRetry: () -> Unit = {},
    /** Eksik izni iste (ör. `"contacts"`), verilirse görevi yeniden dene. */
    val onGrantPermission: (String) -> Unit = {},
    /** "Yardımcı hizmet durdu" için markaya göre adım adım düzeltme. */
    val fixSteps: List<FixStep> = emptyList(),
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
    recentGoals: List<String> = emptyList(),
    /** Eller serbest / uyandırma sözü durumu (ör. "“Merhaba asistan” deyin"); `null` ise gösterilmez. */
    voiceStatus: String? = null,
) {
    // Zemin burada boyanır: Scaffold saydam (bulutlar görünsün diye), yoksa açık temalı pencere arkadan beyaz görünür.
    androidx.compose.foundation.layout.Box(modifier.background(MaterialTheme.colorScheme.background)) {
    tr.tubitak.tagent.app.ui.components.AmbientBackground(paused = state.state.isRunning)
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        // Saydam zeminde varsayılan yazı rengi siyah kalır; karanlık temada başlık okunmaz.
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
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
                        MainPane(state, accessibilityEnabled, apiKeySet, serviceBroken, actions, recentGoals, voiceStatus)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        StepHistory(state.steps)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    MainPane(state, accessibilityEnabled, apiKeySet, serviceBroken, actions, recentGoals, voiceStatus)
                    if (state.steps.isNotEmpty()) {
                        Spacer(Modifier.height(24.dp))
                        StepHistory(state.steps)
                    }
                }
            }
        }
    }

    }

    state.consent?.let {
        ConsentDialog(it, onDecision = actions.onConsent, onDraft = { actions.onConsent(false); actions.onStop() })
    }
}

@Composable
private fun MainPane(
    state: AgentUiState,
    accessibilityEnabled: Boolean,
    apiKeySet: Boolean,
    serviceBroken: Boolean,
    actions: HomeActions,
    recentGoals: List<String>,
    voiceStatus: String?,
) {
    val elder = tr.tubitak.tagent.app.ui.theme.LocalElderMode.current
    var fixing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        when {
            state.state.isRunning -> {
                LiveStepCard(state, onStop = actions.onStop)
                if (voiceStatus != null) VoiceStatus(voiceStatus)
            }
            else -> {
                if (state.showResult) {
                    ResultCard(
                        state,
                        onNewTask = actions.onNewTask,
                        onSpeak = actions.onSpeak,
                        onRetry = actions.onRetry,
                        onGrantPermission = actions.onGrantPermission,
                    )
                } else {
                    Greeting()
                }
                if (serviceBroken) {
                    if (fixing && actions.fixSteps.isNotEmpty()) {
                        FixWizard(actions.fixSteps, onClose = { fixing = false })
                    } else {
                        ServiceBrokenCard(actions, onFix = { fixing = true })
                    }
                }
                if (voiceStatus != null) VoiceStatus(voiceStatus)
                // Görev bittikten sonra da kutu hazır: "Yeni görev"e basmadan sıradaki iş yazılabilir.
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskInput(state, actions, next = state.showResult)
                    Suggestions(state, actions.onGoalChange)
                }
                // Sade ana ekran: en fazla 4 öneri; hazır komutlar ve 112 bir dokunuş uzakta.
                HomeChips(recentGoals, actions)
                var allQuick by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
                TextButton(onClick = { allQuick = !allQuick }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (allQuick) R.string.quick_hide else R.string.quick_title), style = MaterialTheme.typography.labelLarge)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = allQuick,
                    enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(260, easing = tr.tubitak.tagent.app.ui.components.EaseOutStrong)) +
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, delayMillis = 60)),
                    exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(200)) +
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        QuickCommands(actions.onQuickCommand, simple = elder)
                        EmergencyButton { actions.onQuickCommand(it) }
                    }
                }
                if (!accessibilityEnabled && !serviceBroken) AccessibilityOffCard(actions.onOpenSetup)
                if (!apiKeySet) ApiKeyCard()
            }
        }
    }
}

/** Ana ekranın 4 önerisi: önce son kullanılanlar (hemen çalışır), sonra sabit örnekler. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeChips(recentGoals: List<String>, actions: HomeActions) {
    val fill = stringResource(R.string.example_whatsapp)
    val defaults = listOf(fill) + androidx.compose.ui.res.stringArrayResource(R.array.quick_frequent).take(3)
    val chips = (recentGoals + defaults).distinct().take(4)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { text ->
            val isRecent = text in recentGoals
            SuggestionChip(
                // Yapay zekâ örneği kutuya yazılır; hazır komut ve son kullanılan hemen çalışır.
                onClick = { if (text == fill && !isRecent) actions.onGoalChange(text) else actions.onQuickCommand(text) },
                shape = RoundedCornerShape(24.dp),
                label = { Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp)) },
                icon = if (isRecent) {
                    { Icon(painterResource(R.drawable.ic_history), contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors = androidx.compose.material3.SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

private val SUGGEST_SOURCES = listOf(
    R.array.quick_frequent, R.array.quick_call, R.array.quick_remind, R.array.quick_info,
    R.array.quick_fun, R.array.quick_go, R.array.quick_phone,
)

/** Yazılan sözcüklerin hepsi geçiyorsa eşleşir ("whats", "alarm 7"). Kutudaki metnin aynısı gösterilmez. */
internal fun suggestFor(query: String, fast: List<String>, ai: List<String>): List<Pair<String, Boolean>> {
    fun norm(t: String) = t.lowercase(java.util.Locale.forLanguageTag("tr")).replace("'", "").replace("’", "").trim()
    val q = norm(query)
    val words = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (q.length < 2) return emptyList()
    return (fast.map { it to true } + ai.map { it to false })
        .distinctBy { it.first }
        .filter { (t, _) -> norm(t) != q && words.all { norm(t).contains(it) } }
        .take(4)
}

/** Yazarken kutunun altında açılan öneriler; "anında" etiketliler yapay zekâ beklemeden yapılır. */
@Composable
private fun Suggestions(state: AgentUiState, onPick: (String) -> Unit) {
    val fast = SUGGEST_SOURCES.flatMap { androidx.compose.ui.res.stringArrayResource(it).toList() }
    val ai = listOf(R.string.example_whatsapp, R.string.example_wifi, R.string.example_alarm, R.string.example_message).map { stringResource(it) }
    val items = if (state.state.isRunning) emptyList() else suggestFor(state.goal, fast, ai)
    androidx.compose.animation.AnimatedVisibility(
        visible = items.isNotEmpty(),
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)) +
            androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(220, easing = tr.tubitak.tagent.app.ui.components.EaseOutStrong)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)) +
            androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(160)),
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                items.forEach { (text, isFast) ->
                    androidx.compose.runtime.key(text) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .riseIn(offset = 4.dp, durationMs = 200)
                                .tapRow { onPick(text) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                painterResource(if (isFast) R.drawable.ic_bolt else R.drawable.ic_send),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            if (isFast) {
                                Text(
                                    stringResource(R.string.suggest_instant),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .pill(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.tapRow(onClick: () -> Unit) =
    this.then(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick))

private fun Modifier.pill(color: androidx.compose.ui.graphics.Color) =
    this.then(Modifier.clip(RoundedCornerShape(50)).background(color))

/** Mikrofon dinlerken: ne denebileceğini söyleyen küçük şerit (ekran okuyucu da duyurur). */
@Composable
private fun VoiceStatus(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Dinleme orb'u: mikrofon açıkken nefes alan mavi küre.
        tr.tubitak.tagent.app.ui.components.ThinkingOrb(tr.tubitak.tagent.app.ui.components.OrbMode.Listening, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Son başarıyla yapılan görevler: tek dokunuşla tekrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentGoals(goals: List<String>, onRun: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.home_recent), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            goals.take(4).forEach { goal ->
                androidx.compose.material3.AssistChip(
                    onClick = { onRun(goal) },
                    shape = RoundedCornerShape(28.dp),
                    label = { Text(goal, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 10.dp)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_history), contentDescription = null) },
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 52.dp),
                )
            }
        }
    }
}

/** Acil durum: 112 tuşlanır, aramayı kullanıcı yeşil düğmeyle başlatır (yanlışlıkla arama olmaz). */
@Composable
private fun EmergencyButton(onRun: (String) -> Unit) {
    val command = "Ambulans çağır"
    androidx.compose.material3.OutlinedButton(
        onClick = { onRun(command) },
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.error),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Icon(painterResource(R.drawable.ic_phone), contentDescription = null)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.home_emergency), style = MaterialTheme.typography.labelLarge)
    }
}

/** Karşılama: Perplexity gibi ortada, sade ve büyük tek soru. */
@Composable
private fun Greeting() {
    // Ekran açıkken saat değişirse bir sonraki açılışta güncellenir; bu kadarı yeter.
    val part = remember { dayPartFor(java.time.LocalTime.now().hour) }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 4.dp)) {
        Text(
            stringResource(part.greeting),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(part.title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            modifier = Modifier.padding(top = 2.dp).semantics { heading() },
        )
    }
}

/** Günün bölümü: selam ve başlık saate göre değişir. */
internal enum class DayPart(val greeting: Int, val title: Int) {
    Morning(R.string.greet_morning, R.string.title_morning),
    Day(R.string.greet_day, R.string.task_title),
    Evening(R.string.greet_evening, R.string.title_evening),
    Night(R.string.greet_night, R.string.task_title),
}

internal fun dayPartFor(hour: Int): DayPart = when (hour) {
    in 5..10 -> DayPart.Morning
    in 11..16 -> DayPart.Day
    in 17..21 -> DayPart.Evening
    else -> DayPart.Night
}

/** Hazır komut kategorileri: her biri bir dizi kaynak (strings.xml) ve kısa ad. */
private val QUICK_CATEGORIES = listOf(
    R.string.quick_cat_frequent to R.array.quick_frequent,
    R.string.quick_cat_call to R.array.quick_call,
    R.string.quick_cat_remind to R.array.quick_remind,
    R.string.quick_cat_info to R.array.quick_info,
    R.string.quick_cat_fun to R.array.quick_fun,
    R.string.quick_cat_go to R.array.quick_go,
    R.string.quick_cat_phone to R.array.quick_phone,
)

/** Tek dokunuşla çalışan hazır komutlar (modele sorulmaz), kategorilere ayrılmış. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCommands(onRun: (String) -> Unit, simple: Boolean = false) {
    var selected by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.quick_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        if (!simple) Text(stringResource(R.string.quick_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!simple) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK_CATEGORIES.forEachIndexed { i, (label, _) ->
                androidx.compose.material3.FilterChip(
                    selected = selected == i,
                    onClick = { selected = i },
                    label = { Text(stringResource(label), style = MaterialTheme.typography.labelLarge) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        val all = androidx.compose.ui.res.stringArrayResource(QUICK_CATEGORIES[if (simple) 0 else selected].second).toList()
        val commands = if (simple) all.take(6) else all
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 2,
        ) {
            commands.forEach { text ->
                // Windows'taki gibi tek öneri stili: ince kenarlı, sakin hap. Renk yalnızca canlı kart ve sonuçta.
                androidx.compose.material3.OutlinedButton(
                    onClick = { onRun(text) },
                    shape = RoundedCornerShape(28.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp),
                ) {
                    Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
            // Tek sayıda komut varsa son satır yarım kalmasın.
            if (commands.size % 2 == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Hizmet ayarlarda açık ama telefon onu durdurmuş ("Bu hizmet düzgün çalışmıyor"). Kısa bir kart ve tek
 * büyük düğme: ayrıntılı adımlar düzeltme sihirbazında, her ekranda tek iş olarak gösterilir.
 */
@Composable
private fun ServiceBrokenCard(actions: HomeActions, onFix: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = LocalStatusColors.current.warningContainer,
            contentColor = LocalStatusColors.current.onWarningContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.broken_short_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            Text(stringResource(R.string.broken_short_body), style = MaterialTheme.typography.bodyLarge)
            if (actions.fixSteps.isNotEmpty()) {
                tr.tubitak.tagent.app.ui.components.BigButton(stringResource(R.string.broken_fix), onClick = onFix)
            } else {
                FilledTonalButton(onClick = actions.onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.broken_accessibility), style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(stringResource(R.string.broken_diag_hint), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = actions.onCopyDiagnostics, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.broken_copy_diag), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Derlemede anahtar yoksa (yerel geliştirme): hazır komutlar çalışır, yapay zekâ görevleri çalışmaz. */
@Composable
private fun ApiKeyCard() {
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
private fun TaskInput(state: AgentUiState, actions: HomeActions, next: Boolean = false) {
    OutlinedTextField(
        value = state.goal,
        onValueChange = actions.onGoalChange,
        placeholder = {
            Text(stringResource(if (next) R.string.home_next_hint else R.string.task_hint), style = MaterialTheme.typography.bodyLarge)
        },
        textStyle = MaterialTheme.typography.bodyLarge,
        minLines = 1,
        shape = RoundedCornerShape(28.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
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
