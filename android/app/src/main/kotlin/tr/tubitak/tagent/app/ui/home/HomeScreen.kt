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
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton

/** Görev ekranının kullanıcı eylemleri (UDF: olaylar yukarı). */
data class HomeActions(
    val onGoalChange: (String) -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onConsent: (Boolean) -> Unit = {},
    val onNewTask: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenSetup: () -> Unit = {},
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
                        MainPane(state, accessibilityEnabled, actions)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        StepHistory(state.steps)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    MainPane(state, accessibilityEnabled, actions)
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
private fun MainPane(state: AgentUiState, accessibilityEnabled: Boolean, actions: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DemoBanner()
        when {
            state.state.isRunning -> LiveStepCard(state, onStop = actions.onStop)
            state.showResult -> ResultCard(state, onNewTask = actions.onNewTask)
            else -> {
                if (!accessibilityEnabled) AccessibilityOffCard(actions.onOpenSetup)
                TaskInput(state, actions)
            }
        }
    }
}

@Composable
private fun DemoBanner() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.demo_banner), style = MaterialTheme.typography.bodyMedium)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskInput(state: AgentUiState, actions: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(R.string.task_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        OutlinedTextField(
            value = state.goal,
            onValueChange = actions.onGoalChange,
            label = { Text(stringResource(R.string.task_hint)) },
            textStyle = MaterialTheme.typography.bodyLarge,
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (state.canStart) actions.onStart() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.task_examples), style = MaterialTheme.typography.titleMedium)
        val examples = listOf(R.string.example_wifi, R.string.example_alarm, R.string.example_message).map { stringResource(it) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            examples.forEach { text ->
                SuggestionChip(
                    onClick = { actions.onGoalChange(text) },
                    label = { Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        BigButton(stringResource(R.string.action_start), onClick = actions.onStart, enabled = state.canStart)
    }
}
