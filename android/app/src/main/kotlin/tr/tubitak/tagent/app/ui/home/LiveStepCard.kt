package tr.tubitak.tagent.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.core.model.AgentState
import tr.tubitak.tagent.core.model.StepInfo
import tr.tubitak.tagent.core.model.StepStatus

/**
 * Canlı "şu an" kartı (Windows'taki kartın karşılığı). Ajanın o an ne yaptığı
 * ekran okuyucuya da duyurulur (liveRegion); Durdur düğmesi her zaman görünür.
 */
@Composable
fun LiveStepCard(state: AgentUiState, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val now = when (state.state) {
        AgentState.Planning -> stringResource(R.string.live_thinking)
        AgentState.Verifying -> stringResource(R.string.live_verifying)
        AgentState.AwaitingConsent -> stringResource(R.string.live_waiting_consent)
        else -> state.currentStep?.descriptionTr ?: stringResource(R.string.live_thinking)
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                Spacer(Modifier.width(12.dp))
                Text(state.state.labelTr, style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.live_now), style = MaterialTheme.typography.labelMedium)
            Text(
                now,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text("“${state.goal}”", style = MaterialTheme.typography.bodyMedium)
            BigButton(
                text = stringResource(R.string.action_stop),
                onClick = onStop,
                icon = R.drawable.ic_stop,
                destructive = true,
            )
        }
    }
}

/** Adım geçmişi: her adım numarası, açıklaması ve durumuyla. */
@Composable
fun StepHistory(steps: List<StepInfo>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.steps_title), style = MaterialTheme.typography.titleLarge)
        if (steps.isEmpty()) {
            Text(stringResource(R.string.steps_empty), style = MaterialTheme.typography.bodyMedium)
        }
        steps.forEach { step -> StepRow(step) }
    }
}

@Composable
private fun StepRow(step: StepInfo) {
    val statusText = when (step.status) {
        StepStatus.Succeeded -> stringResource(R.string.step_done)
        StepStatus.Failed -> stringResource(R.string.step_failed)
        StepStatus.Running, StepStatus.Skipped -> stringResource(R.string.step_running)
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (step.status) {
            StepStatus.Succeeded -> Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            StepStatus.Failed -> Icon(painterResource(R.drawable.ic_cancel), contentDescription = null, tint = MaterialTheme.colorScheme.error)
            else -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                "${stringResource(R.string.step_number, step.index)} · $statusText",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(step.descriptionTr, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
