package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.data.CallLogGrouper
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.screens.OWN_CARD_KEY
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * КЛЮЧ КАРТОЧКИ → НОМЕР БЕСЕДЫ (2.11.0, docs/CONVERSATION_CONCEPT.md).
 *
 * Журнал, контакты, поиск, заметки и напоминания открывают не карточку абонента,
 * а беседу с человеком: звонки и SMS одной лентой, сведения — панелью снизу.
 * Списки по-прежнему передают ключ карточки (ListDetailHost.openCard), а здесь
 * он превращается в номер, с которого беседа начнётся:
 *
 * • строка журнала («абонент#запись») — номер этой строки;
 * • «contact:id» — номер контакта, на который звонили последним, иначе первый
 *   в книге (основной номер книга отдаёт первым);
 * • «number:…» и голый номер (заметки, напоминания, старые ярлыки) — он сам.
 *
 * null — открыть карточку целиком, как раньше: «Мой контакт», скрытый номер
 * («Номер скрыт» — писать и звонить некуда), контакт без номеров, ключ, которого
 * уже нет в журнале (запись удалили, пока список был на экране).
 */
internal object ConversationTarget {

    fun numberFor(key: String, state: UiState): String? {
        if (key == OWN_CARD_KEY || key.isBlank()) return null

        // Строка журнала: точный ключ или тот же абонент с новой последней записью
        val group = state.callLog.firstOrNull { it.key == key }
            ?: key.substringBefore('#').takeIf { '#' in key }?.let { subscriber ->
                state.callLog.firstOrNull { it.key.substringBefore('#') == subscriber }
            }
        if (group != null) {
            return group.number.takeIf { !group.presentation.hidden && dialable(it) }
        }

        key.removePrefix("contact:").takeIf { key.startsWith("contact:") }?.toLongOrNull()?.let { id ->
            val contact = state.contacts.firstOrNull { it.id == id } ?: return null
            val numbers = contact.numbers.map { it.value }.filter(::dialable)
            if (numbers.isEmpty()) return null
            val tails = numbers.associateBy { tail(it) }
            // Журнал — от новых к старым: первая строка с номером контакта — последний звонок
            val recent = state.callLog
                .filter { !it.presentation.hidden }
                .maxByOrNull { g -> if (tail(g.number) in tails) g.lastDate else Long.MIN_VALUE }
                ?.takeIf { tail(it.number) in tails }
            return recent?.let { tails[tail(it.number)] } ?: numbers.first()
        }

        key.removePrefix("number:").takeIf { key.startsWith("number:") }?.let { number ->
            // 2.12.4: и буквенный отправитель («Bank») — его переписка теперь строкой журнала
            return number.takeIf { dialable(it) || it.any(Char::isLetter) }
        }
        // Голый номер — ключ из старых мест (закреплённые без звонков, ярлыки)
        return key.takeIf { BARE_NUMBER.matches(it) && dialable(it) }
    }

    private fun dialable(number: String): Boolean =
        number.any { it.isDigit() } && number.none { it.isLetter() }

    private fun tail(number: String): String {
        val e164 = PhoneFormatter.toE164(number)
        return CallLogGrouper.tailKey(e164) ?: e164.ifBlank { number.trim() }
    }

    private val BARE_NUMBER = Regex("""^\+?[\d\s()\-]{3,}$""")
}
