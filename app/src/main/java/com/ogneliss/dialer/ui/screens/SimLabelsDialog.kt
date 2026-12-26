package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.DialogConfirmButton
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.theme.Space

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.components.OgnelissDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.settings.SimFill
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.SimColors

/**
 * НАЗВАНИЯ SIM-КАРТ.
 *
 * Назначение: дать пользователю подписать слоты понятными именами —
 * «Рабочая», «Личная», «Для интернета».
 *
 * ── Зачем это нужно ────────────────────────────────────────────────────────
 * Системная подпись SIM — обычно название оператора. Если обе карты
 * одного оператора, обе называются одинаково («MTS», «MTS») и не различают
 * ничего. Номер телефона карты тоже не спасает: он часто не записан
 * в саму карту и Android возвращает пустую строку.
 *
 * Слот же есть всегда, поэтому подписи привязаны к нему: слот 1 и слот 2.
 * Пустое поле означает «использовать системное имя».
 *
 * 2.11.10 — И ЦВЕТ (форум: «добавить опцию в настройках сим-карт заливка цветом
 * помимо подписи»; разбор у SimFill). Под полем каждой карты — кружки: «Авто»
 * (прежние цвета) и восемь оттенков. Применяется вместе с подписью, по «Сохранить».
 */
@Composable
fun SimLabelsDialog(
    sims: List<SimSlot>,
    currentLabels: Map<Int, String>,
    onSave: (slotIndex: Int, label: String) -> Unit,
    onDismiss: () -> Unit,
    currentFills: Map<Int, SimFill> = emptyMap(),
    onSaveFill: (slotIndex: Int, fill: SimFill) -> Unit = { _, _ -> }
) {
    // Локальное состояние: правки применяются при сохранении, а не посимвольно
    val drafts = remember(sims, currentLabels) {
        mutableStateMapOf<Int, String>().apply {
            sims.forEach { put(it.slotIndex, currentLabels[it.slotIndex].orEmpty()) }
        }
    }
    val fillDrafts = remember(sims, currentFills) {
        mutableStateMapOf<Int, SimFill>().apply {
            sims.forEach { put(it.slotIndex, currentFills[it.slotIndex] ?: SimFill.AUTO) }
        }
    }

    // Общий контейнер приложения вместо AlertDialog
    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_sim_labels),
        confirmButton = {
            // Карт нет — сохранять нечего (2.11.14): одна кнопка «Закрыть»
            if (sims.isEmpty()) DialogTextButton(stringResource(R.string.nav_close), onClick = onDismiss)
            else DialogConfirmButton(stringResource(R.string.nav_save), onClick = {
                drafts.forEach { (slot, label) -> onSave(slot, label) }
                fillDrafts.forEach { (slot, fill) ->
                    if (fill != (currentFills[slot] ?: SimFill.AUTO)) onSaveFill(slot, fill)
                }
                onDismiss()
            })
        },
        dismissButton = {
            if (sims.isNotEmpty()) DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        },
        content = {
            Column {
                // 2.1.0: без пояснения «у двух карт одного оператора одно
                // системное имя…» — правило автора 07.11.2026
                if (sims.isEmpty()) {
                    Text(stringResource(R.string.settings_sim_none))
                }

                sims.forEach { sim ->
                    com.ogneliss.dialer.ui.components.OgnelissTextField(
                        value = drafts[sim.slotIndex].orEmpty(),
                        onValueChange = { drafts[sim.slotIndex] = it },
                        label = stringResource(R.string.settings_sim_slot, sim.slotIndex + 1),
                        placeholder = sim.systemName ?: sim.label,
                        supportingText = simIdentity(sim),
                        modifier = Modifier.fillMaxWidth().padding(vertical = Space.xs)
                    )
                    // Слоты, для которых хранится цвет (Prefs.simFills): первые два, как подписи
                    if (sim.slotIndex in 0..1) {
                        SimFillRow(
                            slotIndex = sim.slotIndex,
                            selected = fillDrafts[sim.slotIndex] ?: SimFill.AUTO,
                            onSelect = { fillDrafts[sim.slotIndex] = it }
                        )
                    }
                }
            }
        }
    )
}


/**
 * Строка «что это за карта»: системное имя, оператор, номер — без повторов.
 *
 * Оператор не повторяется, если системное имя с него начинается
 * («Beeline2292» и «Beeline»). Вид карты — SIM или eSIM — есть всегда.
 */
@Composable
private fun simIdentity(sim: SimSlot): String {
    val kind = stringResource(if (sim.embedded) R.string.sim_kind_esim else R.string.sim_kind_physical)
    val parts = buildList {
        // Вид карты — первым: «eSIM» сразу отвечает на «где какая»,
        // если физический слот у телефона один
        add(kind)
        sim.systemName?.let { add(it) }
        sim.carrier?.let { carrier ->
            val dup = sim.systemName?.startsWith(carrier, ignoreCase = true) == true
            if (!dup) add(carrier)
        }
        sim.number?.let { add(com.ogneliss.dialer.util.PhoneFormatter.format(it)) }
    }
    return parts.joinToString(" · ")
}

/**
 * Кружки цвета карты (2.11.10): «Авто» — серый кружок со значком карты прежнего
 * цвета слота; дальше оттенки SimFill. Кружок 32 dp в области нажатия 48 dp;
 * выбранный — с кольцом цвета текста и галочкой. Ряд листается вбок, если окно
 * узкое.
 */
@Composable
private fun SimFillRow(slotIndex: Int, selected: SimFill, onSelect: (SimFill) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SimFill.entries.forEach { fill ->
            val label = stringResource(simFillLabel(fill))
            val color = SimColors.strong(fill)
            val ring = MaterialTheme.colorScheme.onSurface
            Box(
                Modifier
                    .size(Dimens.MIN_TOUCH_TARGET)
                    .selectable(selected = fill == selected, role = Role.RadioButton, onClick = { onSelect(fill) })
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(FILL_SWATCH)
                        .clip(CircleShape)
                        .background(color ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                        .then(if (fill == selected) Modifier.border(FILL_RING, ring, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        fill == selected -> Icon(
                            OgnelissIcons.Check, contentDescription = null,
                            tint = if (color != null) androidx.compose.ui.graphics.Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(FILL_ICON)
                        )
                        // «Авто» — значок карты прежнего цвета слота: видно, что будет без выбора
                        color == null -> Icon(
                            OgnelissIcons.SimCard, contentDescription = null,
                            tint = SimColors.autoOf(slotIndex), modifier = Modifier.size(FILL_ICON)
                        )
                    }
                }
            }
        }
    }
}

/** Подпись оттенка — для TalkBack и подсказки (2.11.10). */
private fun simFillLabel(fill: SimFill): Int = when (fill) {
    SimFill.AUTO -> R.string.sim_fill_auto
    SimFill.GREEN -> R.string.sim_fill_green
    SimFill.BLUE -> R.string.sim_fill_blue
    SimFill.VIOLET -> R.string.sim_fill_violet
    SimFill.AMBER -> R.string.sim_fill_amber
    SimFill.TEAL -> R.string.sim_fill_teal
    SimFill.PINK -> R.string.sim_fill_pink
    SimFill.RED -> R.string.sim_fill_red
    SimFill.GREY -> R.string.sim_fill_grey
}

private val FILL_SWATCH = 32.dp
private val FILL_RING = 2.dp
private val FILL_ICON = 18.dp
