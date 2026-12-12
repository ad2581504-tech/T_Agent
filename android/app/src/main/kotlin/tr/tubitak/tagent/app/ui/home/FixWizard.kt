package tr.tubitak.tagent.app.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import tr.tubitak.tagent.app.R
import tr.tubitak.tagent.app.ui.components.BigButton
import tr.tubitak.tagent.app.ui.components.BigOutlinedButton

/** Düzeltme sihirbazının bir adımı. [open] `null` ise adım elle yapılır (düğme gösterilmez). */
data class FixStep(@StringRes val title: Int, @StringRes val body: Int, val open: (() -> Unit)? = null)

/**
 * "Yardımcı hizmet durdu" için adım adım düzeltme: her ekranda tek iş, tek büyük düğme.
 * Adımlar telefon markasına göre seçilir (Xiaomi, Samsung, OPPO/realme/OnePlus, Huawei/Honor, diğer).
 */
@Composable
fun FixWizard(steps: List<FixStep>, onClose: () -> Unit, modifier: Modifier = Modifier) {
    if (steps.isEmpty()) return
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.fix_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.fix_step, index + 1, steps.size), style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress = { (index + 1f) / steps.size }, modifier = Modifier.fillMaxWidth())
            Text(
                stringResource(step.title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(stringResource(step.body), style = MaterialTheme.typography.bodyLarge)
            step.open?.let { BigButton(stringResource(R.string.fix_open), onClick = it) }
            val last = index >= steps.lastIndex
            BigOutlinedButton(
                stringResource(if (last) R.string.fix_done else R.string.fix_next),
                onClick = { if (last) onClose() else index++ },
            )
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                if (index > 0) {
                    TextButton(onClick = { index-- }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.fix_back), style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    androidx.compose.foundation.layout.Spacer(Modifier)
                }
                TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.fix_close), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
