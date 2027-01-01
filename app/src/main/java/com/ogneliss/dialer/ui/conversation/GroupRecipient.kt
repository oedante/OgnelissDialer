package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.sms.smsPinKey

/**
 * КОМУ УЙДЁТ ОТВЕТ В ГРУППЕ (2.12.4) — правило без Android.
 *
 * Было: получатель, взятый сам («кто прислал последнее»), нигде не запоминался. Начали
 * писать Анне, Android выгрузил приложение, тем временем написал Борис — при возврате
 * в поле был прежний текст, а в «Кому» стоял Борис. Стало: с первой буквой получатель
 * закрепляется за черновиком. Если закреплённого в группе больше нет, другого не
 * подставляем: null — «Отправить» погашена, пока человек не выберет сам.
 */
internal object GroupRecipient {

    /**
     * @param pinned выбранный человеком или закреплённый за черновиком
     * @param current кто в «Кому» сейчас
     * @param members ключи участников ([smsPinKey])
     * @param lastFrom кто прислал последнее сообщение
     * @param first первый участник — когда сообщений нет
     */
    fun resolve(
        pinned: String?,
        current: String?,
        hasDraft: Boolean,
        members: Set<String>,
        lastFrom: String?,
        first: String?
    ): String? {
        val wanted = pinned ?: current
        return when {
            pinned != null && smsPinKey(pinned) in members -> pinned
            hasDraft && wanted != null && smsPinKey(wanted) !in members -> null
            current != null && smsPinKey(current) in members -> current
            else -> lastFrom?.takeIf { smsPinKey(it) in members } ?: first
        }
    }
}
