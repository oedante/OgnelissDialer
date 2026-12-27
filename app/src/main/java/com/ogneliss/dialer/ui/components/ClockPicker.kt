package com.ogneliss.dialer.ui.components

import androidx.compose.material3.TimePickerLayoutType
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import android.text.format.DateFormat
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space

/**
 * ЧАСЫ — ЦИФЕРБЛАТОМ ИЛИ ЦИФРАМИ (2.9.37, обзор окон Б19).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * До 2.9.37 у напоминания и у правила номера был только циферблат
 * (TimePicker): «7:05» или «23:55» надо было ловить стрелкой, с крупным
 * шрифтом и на маленьком экране — с нескольких попыток.
 *
 * Стало: кнопка слева внизу переключает циферблат и ввод цифрами
 * (TimeInput) — оба Material, у них одно состояние, и переключение
 * не теряет выбранное время. Начинаем с циферблата, как окно часов
 * Material; выбранный вид держится, пока окно открыто (и при повороте).
 *
 * Одно окно на оба места — напоминание (ReminderTimeDialog) и время
 * правила номера (AddRuleDialog): до 2.9.37 там было по своей копии.
 * 12 или 24 часа — как в настройках телефона.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClockPickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onPick: (hour: Int, minute: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = DateFormat.is24HourFormat(context)
    )
    // Низкое окно (телефон лёжа) — сразу цифрами (2.11.14): циферблат в нём не помещается
    val short = LocalWindowLayout.current.isShort
    var typing by rememberSaveable { mutableStateOf(short) }
    PickerDialog(
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(R.string.contact_edit_pick),
        onConfirm = { onPick(state.hour, state.minute) },
        dismissLabel = stringResource(R.string.nav_cancel),
        leadingAction = {
            IconButton(onClick = { typing = !typing }) {
                Icon(
                    if (typing) OgnelissIcons.Schedule else OgnelissIcons.Keyboard,
                    contentDescription = stringResource(
                        if (typing) R.string.clock_mode_dial else R.string.clock_mode_input
                    )
                )
            }
        }
    ) {
        // Часы уже календаря: по краям — воздух, как в окне часов Material
        val pad = Modifier.padding(start = Space.l, end = Space.l, top = Space.l)
        if (typing) TimeInput(state = state, modifier = pad) else TimePicker(
            state = state,
            modifier = pad,
            // Столбиком: в ряд циферблат шире окна (360 dp) и обрезался справа (2.11.14)
            layoutType = TimePickerLayoutType.Vertical
        )
    }
}
