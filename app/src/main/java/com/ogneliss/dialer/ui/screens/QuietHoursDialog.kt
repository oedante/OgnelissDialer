package com.ogneliss.dialer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.ui.components.ClockPickerDialog
import com.ogneliss.dialer.ui.components.DialogConfirmButton
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.ui.theme.Space

/**
 * СВОЁ ВРЕМЯ ТИХИХ ЧАСОВ (2.11.5).
 *
 * Пользователи просили настраиваемые тихие часы (разбор в call/QuietHours.kt).
 * Окно — как время правила списка: два поля «С» и «До», касание поля открывает
 * часы (ClockPickerDialog), «Сохранить» включает вариант «Своё время» вместе
 * с промежутком. Начало, равное концу, не сохраняется: это «Круглосуточно»,
 * и для него есть свой вариант.
 *
 * Одно окно — для общих тихих часов (шторка настройки) и для SIM 2 (SpamSim2Screen).
 */
@Composable
internal fun QuietHoursDialog(
    initial: RuleTime,
    onSave: (RuleTime) -> Unit,
    onDismiss: () -> Unit
) {
    var time by remember { mutableStateOf(initial) }
    // Какой конец выбирается в часах: true — начало, false — конец; null — часы закрыты
    var pickingFrom by remember { mutableStateOf<Boolean?>(null) }

    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_quiet_hours),
        confirmButton = {
            DialogConfirmButton(
                stringResource(R.string.nav_save),
                enabled = time.fromMinute != time.toMinute,
                onClick = { onSave(time) }
            )
        },
        dismissButton = {
            DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TimeField(
                label = stringResource(R.string.rule_time_from),
                value = ruleMinuteLabel(time.fromMinute),
                onClick = { pickingFrom = true },
                modifier = Modifier.weight(1f)
            )
            TimeField(
                label = stringResource(R.string.rule_time_to),
                value = ruleMinuteLabel(time.toMinute),
                onClick = { pickingFrom = false },
                modifier = Modifier.weight(1f)
            )
        }
    }

    val from = pickingFrom
    if (from != null) {
        val minute = if (from) time.fromMinute else time.toMinute
        ClockPickerDialog(
            initialHour = minute / 60,
            initialMinute = minute % 60,
            onPick = { h, m ->
                time = if (from) time.copy(fromMinute = h * 60 + m) else time.copy(toMinute = h * 60 + m)
                pickingFrom = null
            },
            onDismiss = { pickingFrom = null }
        )
    }
}
