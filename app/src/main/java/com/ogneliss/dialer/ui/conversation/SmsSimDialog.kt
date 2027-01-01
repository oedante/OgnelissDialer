package com.ogneliss.dialer.ui.conversation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.components.SheetRow
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/** Вопрос о карте перед отправкой; [missing] — выбранной карты в телефоне нет. */
@Immutable
data class SimAsk(val sims: List<SimSlot>, val missing: Boolean)

/** «С какой SIM написать?» (2.12.4, SmsCard): касание карты отправляет, «Отмена» оставляет текст в поле. */
@Composable
internal fun SmsSimDialog(ask: SimAsk, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.sim_chooser_title_sms),
        confirmButton = { DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss) }
    ) {
        if (ask.missing) Text(stringResource(R.string.sim_chooser_missing_sms))
        SheetGroup {
            ask.sims.forEachIndexed { index, sim ->
                SheetRow(OgnelissIcons.SimCard, sim.label, onClick = { onPick(sim.subscriptionId) })
                if (index < ask.sims.lastIndex) SheetDivider()
            }
        }
    }
}
