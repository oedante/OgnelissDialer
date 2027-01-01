package com.ogneliss.dialer.ui.screens

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallLogGrouper
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.DialString
import com.ogneliss.dialer.util.PhoneFormatter

/*
 * КУДА ПОЙДЁТ ЗВОНОК ИЗ КАРТОЧКИ (2.12.4, ревью: «Карточка абонента»).
 *
 * Было: касание строки номера звонило, «Позвонить» открывало выбор номера, долгое нажатие —
 * выбор SIM для номера из журнала, «Написать» — SMS на него же. Четыре пути к одному человеку,
 * и ни один не говорил заранее, на какой номер и с какой карты.
 *
 * Стало: у карточки один выбранный номер. Он отмечен в списке и написан над кнопками вместе
 * с картой; звонок, SMS, напоминание, заметка и блокировка — для него. Номер один — всё как было:
 * касание строки звонит.
 */

/** Что выбрали в карточке: номер и отбор истории. Переживает поворот (одной записью на карточку). */
@Stable
internal class CardChoices(key: String) {
    var cardKey: String = key
        private set
    val number: MutableState<String?> = mutableStateOf(null)
    val historyKind: MutableState<HistoryFilter> = mutableStateOf(HistoryFilter.ALL)
    val historyOneNumber: MutableState<Boolean> = mutableStateOf(false)

    fun startOver(key: String) {
        cardKey = key
        number.value = null
        historyKind.value = HistoryFilter.ALL
        historyOneNumber.value = false
    }

    companion object {
        val Saver = listSaver<CardChoices, Any?>(
            save = { listOf(it.cardKey, it.number.value, it.historyKind.value.name, it.historyOneNumber.value) },
            restore = { saved ->
                CardChoices(saved[0] as String).apply {
                    number.value = saved[1] as String?
                    historyKind.value = HistoryFilter.valueOf(saved[2] as String)
                    historyOneNumber.value = saved[3] as Boolean
                }
            }
        )
    }
}

/** Группа карточки, но для номера [number]; null — как есть. */
internal fun CallLogGroup.forNumber(number: String?): CallLogGroup =
    if (number == null || number == this.number) this
    else copy(number = number, e164 = PhoneFormatter.toE164(number))

/** Тот же номер: по последним цифрам и добавочному — как строки в «Номерах» (cardNumbersOf). */
internal fun sameCardNumber(a: String, b: String): Boolean = a == b || cardNumberKey(a) == cardNumberKey(b)

internal fun cardNumberKey(number: String): String {
    val e164 = PhoneFormatter.toE164(number)
    return (CallLogGrouper.tailKey(e164) ?: e164.ifBlank { number }) + DialString.postDialSequence(number)
}

/**
 * Понятно ли, на какой номер звонить, без вопроса. Открыли из журнала, по номеру или номер
 * один — понятно. Открыли из контактов — только если номер выбрали или в книге есть основной:
 * первый по порядку — не выбор человека.
 */
internal fun isTargetClear(picked: Boolean, numbers: Int, fromContacts: Boolean, hasPrimary: Boolean): Boolean =
    picked || numbers < 2 || !fromContacts || hasPrimary

/** «SIM 2 · Работа» — карта, с которой уйдёт звонок; null — решит система или карты нет. */
internal fun routeSimLabel(route: SimRouter.Route?, sims: List<SimSlot>, labels: Map<Int, String>): String? {
    val slot = (route as? SimRouter.Route.Card)?.slot ?: return null
    val name = labels[slot]?.takeIf { it.isNotBlank() } ?: sims.firstOrNull { it.slotIndex == slot }?.label
    val ordinal = "SIM ${slot + 1}"
    return if (name.isNullOrBlank() || name == ordinal) ordinal else "$ordinal · $name"
}

/** Строка над кнопками карточки: номер и карта; касание — сменить, без долгого нажатия. */
@Composable
internal fun CallTargetLine(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = stringResource(R.string.card_target_change), role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.l),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            OgnelissIcons.ExpandMore, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Space.xs).size(20.dp)
        )
    }
}
