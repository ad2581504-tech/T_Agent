package tr.tubitak.tagent.app.ui.home

import tr.tubitak.tagent.app.ui.components.riseIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.app.ui.theme.LocalStatusColors
import tr.tubitak.tagent.core.model.AgentState

/**
 * Sonuç kartı. Yeşil "Tamamlandı" yalnızca doğrulayıcı sonucu ekranda gördüyse
 * gösterilir ve kanıt yazılır; aksi halde açıkça "doğrulayamadım" denir.
 */
@Composable
fun ResultCard(
    state: AgentUiState,
    onNewTask: () -> Unit,
    modifier: Modifier = Modifier,
    onSpeak: (() -> Unit)? = null,
    onRetry: () -> Unit = {},
    onGrantPermission: (String) -> Unit = {},
) {
    val result = state.result ?: return
    val verified = result.verified && state.state == AgentState.Done
    // Hazır komut uygulandı ama sonucu sistem geri okuyamadı (ör. panel açıldı): yeşil "tamamlandı" denmez.
    val applied = !result.verified && state.state == AgentState.Done
    val status = LocalStatusColors.current
    val (container, content) = when {
        verified -> status.successContainer to status.onSuccessContainer
        applied -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    val title = when {
        verified -> stringResource(R.string.result_verified)
        applied -> stringResource(R.string.result_applied)
        state.state == AgentState.Stopped -> stringResource(R.string.result_stopped)
        else -> stringResource(R.string.result_failed)
    }
    Card(
        // Sonuç kartı biraz daha ağır oturur: alttan 8 dp, %98'den.
        modifier = modifier.riseIn(8.dp, fromScale = 0.98f, durationMs = 320).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(
                        when {
                            verified -> R.drawable.ic_check_circle
                            applied -> R.drawable.ic_info
                            else -> R.drawable.ic_cancel
                        },
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
            Text(result.summaryTr, style = MaterialTheme.typography.bodyLarge)
            val evidence = result.evidenceTr
            if (verified && evidence != null) {
                Text(stringResource(R.string.result_evidence, evidence), style = MaterialTheme.typography.bodyMedium)
            } else if (applied) {
                Text(stringResource(R.string.result_applied_note), style = MaterialTheme.typography.bodyMedium)
            } else if (!verified && state.state == AgentState.Failed) {
                Text(stringResource(R.string.result_unverified_note), style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(R.string.result_stats, result.turns, (result.durationMs / 1000).toInt()),
                style = MaterialTheme.typography.bodySmall,
            )
            if (onSpeak != null) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onSpeak,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_volume), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.result_speak), style = MaterialTheme.typography.labelLarge)
                }
            }
            val permission = result.needsPermission
            if (permission != null) {
                BigButton(stringResource(R.string.result_grant_contacts), onClick = { onGrantPermission(permission) })
            } else if (!verified && !applied && state.lastGoal.isNotBlank()) {
                BigButton(stringResource(R.string.result_retry), onClick = onRetry, icon = R.drawable.ic_refresh)
            }
            tr.tubitak.tagent.app.ui.components.BigOutlinedButton(stringResource(R.string.action_new_task), onClick = onNewTask)
        }
    }
}
