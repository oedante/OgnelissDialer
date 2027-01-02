package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
 * С какой карты: «SIM 1» словом на спокойной подложке цвета карты (2.12.4, концепция «Малахит»).
 *
 * Было: значок 12 dp и цифра цветом карты (1.3.4, 2.1.0) — мельче всего в строке, и карты
 * различал цвет, а не надпись. Стало: слово целиком, 11 sp Medium; подложка тихая, чтобы метка
 * не читалась кнопкой, — этим не понравилась заливка 1.3.2.
 */
@Composable
fun SimBadge(slotIndex: Int) {
    val name = "SIM ${slotIndex + 1}"
    Text(
        name,
        style = MaterialTheme.typography.labelSmall,
        color = com.ogneliss.dialer.ui.theme.SimColors.of(slotIndex),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = name }
            .background(com.ogneliss.dialer.ui.theme.SimColors.container(slotIndex), RoundedCornerShape(SIM_BADGE_CORNER))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

private val SIM_BADGE_CORNER = 6.dp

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
