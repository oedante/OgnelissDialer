package com.ogneliss.dialer.ui.components

import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.SimSlot

/**
 * ВЫБОР НОМЕРА И SIM ПЕРЕД ДЕЙСТВИЕМ: у абонента несколько номеров, и какой нужен — неизвестно.
 *
 * Карточками, как по долгому нажатию (1.8.0): «кому» и под ней номера (CardsOverlay).
 *
 * 2.12.4: строки — общие с карточками по удержанию ([NumbersActionsCard]): под номером «SIM 1 ·
 * оператор» с конвертом и трубкой. Было: свой вид — круги без названия карты и мессенджер четвёртой
 * кнопкой, который открывал не этот номер. Один вопрос выглядел двумя способами.
 */
@Composable
fun NumberPickerSheet(
    title: String,
    numbers: List<CardNumber>,
    /** Карты для исходящих (SimCallPlan.outgoing). */
    sims: List<SimSlot>,
    /** Карта — со строки; null — карта одна, решает обычный путь. */
    onCall: (number: String, sim: SimSlot?) -> Unit,
    onSms: (number: String, sim: SimSlot?) -> Unit,
    /** Касание самого номера — выбрать его без звонка (2.12.4, карточка); null — не нажимается. */
    onPick: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    CardsOverlay(anchorY = LocalTouchAnchor.current?.screenY, onDismiss = onDismiss) { close ->
        ActionCard {
            Column(Modifier.padding(Space.l)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.number_picker_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        // Действие — сразу, карточки гаснут после: звонок не ждёт анимации
        NumbersActionsCard(
            numbers = numbers,
            showNumbers = true,
            sims = sims,
            canSms = com.ogneliss.dialer.util.LocalCallAvailability.current.canSms,
            onCall = { number, sim -> onCall(number, sim); close() },
            onSms = { number, sim -> onSms(number, sim); close() },
            onChooseSim = null,
            onPick = onPick?.let { pick -> { number -> pick(number); close() } }
        )
    }
}

/**
 * Компактный индикатор SIM: значок карты и номер слота её цветом.
 *
 * 2.1.0, по снимку автора: «заливка SIM смотрится странно». Была плашка —
 * тот же цвет на 14 % подложкой: в каждой строке журнала и SMS лиловый
 * прямоугольник, который читался как выделение или кнопка. Стало: без
 * подложки — значок и цифра цветом карты (SimColors), как прочие пометки
 * строки (стрелка направления, время). Цвет различает карты и так.
 */
@Composable
fun SimBadge(slotIndex: Int) {
    // Описание для TalkBack (1.3.2): без него пометка читалась как «1»,
    // похоже на счётчик звонков
    val description = "SIM ${slotIndex + 1}"
    val simColor = com.ogneliss.dialer.ui.theme.SimColors.of(slotIndex)
    /*
     * Значок SIM перед цифрой (1.3.4, 04.10.2026, дизайн-система).
     * Было: одна цифра — глазом её принимали за число звонков (у строки
     * журнала рядом и правда есть счётчик). Стало: «▯1» — значок SIM-карты
     * 12 dp и номер слота; читается однозначно.
     */
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            OgnelissIcons.SimCard,
            contentDescription = null,
            tint = simColor,
            modifier = Modifier.size(12.dp)
        )
        Spacer(Modifier.width(1.dp))
        Text(
            (slotIndex + 1).toString(),
            // labelSmall: пометка в строке — самый тихий текст
            style = MaterialTheme.typography.labelSmall,
            color = simColor
        )
    }
}

/** Значок карты её цветом — где номер уже написан словами («SIM 1»). */
@Composable
fun SimIcon(slotIndex: Int, modifier: Modifier = Modifier) {
    Icon(
        OgnelissIcons.SimCard,
        contentDescription = null,
        tint = com.ogneliss.dialer.ui.theme.SimColors.of(slotIndex),
        modifier = modifier
    )
}
