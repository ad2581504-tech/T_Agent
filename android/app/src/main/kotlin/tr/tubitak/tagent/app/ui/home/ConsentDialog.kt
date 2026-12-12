package tr.tubitak.tagent.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.app.ui.components.BigOutlinedButton
import tr.tubitak.tagent.core.model.ConsentRequest

/**
 * Riskli adım onayı. Dışarı dokunmak veya geri tuşu "Hayır" sayılır; yanlışlıkla
 * onay verilemez. Faz 2'de aynı içerik diğer uygulamaların üstünde overlay olarak da gösterilir.
 */
@Composable
fun ConsentDialog(request: ConsentRequest, onDecision: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onDecision(false) },
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(painterResource(R.drawable.ic_warning), contentDescription = null) },
        title = { Text(stringResource(R.string.consent_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(request.questionTr, style = MaterialTheme.typography.bodyLarge)
                Text(request.detailTr, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.consent_timeout, (request.timeoutSeconds / 60).coerceAtLeast(1)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(stringResource(R.string.consent_approve), onClick = { onDecision(true) })
                BigOutlinedButton(stringResource(R.string.consent_deny), onClick = { onDecision(false) })
            }
        },
    )
}
