package tr.tubitak.tagent.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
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
fun ConsentDialog(request: ConsentRequest, onDecision: (Boolean) -> Unit, onDraft: (() -> Unit)? = null) {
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
                // Eşit boyda: "Hayır" da "Evet" kadar kolay bulunur.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigOutlinedButton(stringResource(R.string.consent_deny), onClick = { onDecision(false) }, modifier = Modifier.weight(1f))
                    BigButton(stringResource(R.string.consent_approve), onClick = { onDecision(true) }, modifier = Modifier.weight(1f))
                }
                // Mesaj yazıldıysa gönderme kullanıcıda kalsın: onay reddedilir, görev durur, taslak ekranda kalır.
                if (onDraft != null && Regex("mesaj|gönder", RegexOption.IGNORE_CASE).containsMatchIn("${request.questionTr} ${request.detailTr}")) {
                    TextButton(onClick = onDraft, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.consent_draft), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
    )
}
