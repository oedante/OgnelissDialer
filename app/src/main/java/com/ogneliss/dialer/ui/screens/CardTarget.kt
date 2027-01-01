package com.ogneliss.dialer.ui.screens

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.MutableIntState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.DialTarget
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
 *
 * Повторная ревью (P0·1, P0·2): строка «Рабочий · +7 … | SIM 2» ТОЛЬКО ВЫБИРАЕТ. Было: касание
 * карты открывало окно, которое после выбора звонило. Звонит одна кнопка — «Позвонить», на тот
 * номер и с той карты, что написаны над ней.
 */

/** Что выбрали в карточке: номер и отбор истории. Переживает поворот (одной записью на карточку). */
@Stable
internal class CardChoices(key: String) {
    var cardKey: String = key
        private set
    val number: MutableState<String?> = mutableStateOf(null)
    /** Карта для звонка отсюда; −1 — как обычно. Выбрана для номера: сменили номер — сброшена. */
    val sim: MutableIntState = mutableIntStateOf(-1)
    val historyKind: MutableState<HistoryFilter> = mutableStateOf(HistoryFilter.ALL)
    val historyOneNumber: MutableState<Boolean> = mutableStateOf(false)

    fun startOver(key: String) {
        cardKey = key
        number.value = null
        sim.intValue = -1
        historyKind.value = HistoryFilter.ALL
        historyOneNumber.value = false
    }

    fun unpick() {
        number.value = null
        sim.intValue = -1
    }

    fun pick(value: String) {
        if (number.value?.let { sameCardNumber(it, value) } != true) sim.intValue = -1
        number.value = value
    }

    companion object {
        val Saver = listSaver<CardChoices, Any?>(
            save = { listOf(it.cardKey, it.number.value, it.historyKind.value.name, it.historyOneNumber.value, it.sim.intValue) },
            restore = { saved ->
                CardChoices(saved[0] as String).apply {
                    number.value = saved[1] as String?
                    historyKind.value = HistoryFilter.valueOf(saved[2] as String)
                    historyOneNumber.value = saved[3] as Boolean
                    sim.intValue = saved[4] as Int
                }
            }
        )
    }
}

/** Группа карточки, но для номера [number]; null — как есть. */
internal fun CallLogGroup.forNumber(number: String?): CallLogGroup =
    if (number == null || number == this.number) this
    else copy(number = number, e164 = PhoneFormatter.toE164(number))

/** Тот же номер — целиком, с кодом страны и добавочным (2.12.4, DialTarget). */
internal fun sameCardNumber(a: String, b: String): Boolean = DialTarget.same(a, b)

/** Зачем спрашивают номер: сам вопрос один, а после ответа — то, что нажимали. */
internal enum class PickFor { CALL, WRITE, REMIND }

/** Что сделает «Позвонить»: понятен ли номер и выбранная карта (−1 — как обычно). */
@Immutable
internal data class CardCall(val clear: Boolean, val slot: Int)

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

/**
 * Строка над кнопками карточки: номер и карта — каждый своей кнопкой. Без действия — просто
 * подпись, без стрелки: «Исходящие с SIM 2», когда карта задана настройкой.
 */
@Immutable
internal data class TargetLine(
    val number: String?,
    val onNumber: (() -> Unit)?,
    val sim: String?,
    val onSim: (() -> Unit)?
)

@Composable
internal fun CallTargetLine(line: TargetLine) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.s),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        line.number?.let { TargetPart(it, line.onNumber, R.string.card_target_change, Modifier.weight(1f, fill = false)) }
        line.sim?.let { TargetPart(it, line.onSim, R.string.card_target_pick_sim, Modifier.weight(1f, fill = false)) }
    }
}

@Composable
private fun TargetPart(text: String, onClick: (() -> Unit)?, actionRes: Int, modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .then(
                if (onClick == null) Modifier
                else Modifier.clickable(onClickLabel = stringResource(actionRes), role = Role.Button, onClick = onClick)
            )
            .padding(horizontal = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (onClick != null) Icon(
            OgnelissIcons.ExpandMore, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Space.xxs).size(20.dp)
        )
    }
}
