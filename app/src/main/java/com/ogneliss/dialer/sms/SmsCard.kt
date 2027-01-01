package com.ogneliss.dialer.sms

/**
 * С КАКОЙ КАРТЫ УЙДЁТ SMS — правило без Android (2.12.4, ревью 08).
 *
 * Было: карта не выбрана и система её не назвала — брали первую активную; выбранную карту вынули —
 * отправка уходила в ошибку или с другой. Стало: одна подходящая — она, иначе спрашиваем.
 */
internal object SmsCard {

    /** Карта, которую выбрали, пропала: другую не подставляем, пока человек не выберет сам. */
    const val GONE = -2

    sealed interface Pick {
        /** Отправлять с неё; null — карт система не сообщила, решает она. */
        data class Use(val subId: Int?) : Pick
        data object Ask : Pick
    }

    /**
     * @param wanted выбранная карта; null или −1 — не выбирали; [GONE] — пропала
     * @param active карты в телефоне сейчас
     * @param default карта SMS из настроек Android; null — «Спрашивать каждый раз»
     */
    fun pick(wanted: Int?, active: List<Int>, default: Int?): Pick {
        val chosen = wanted?.takeIf { it >= 0 || it == GONE }
        return when {
            active.isEmpty() -> Pick.Use(chosen?.takeIf { it != GONE } ?: default)
            chosen != null -> if (chosen in active) Pick.Use(chosen) else Pick.Ask
            default != null && default in active -> Pick.Use(default)
            active.size == 1 -> Pick.Use(active.single())
            else -> Pick.Ask
        }
    }

    /**
     * Карта последнего сообщения переписки — что показать до выбора. Её вынули, а карт две — [GONE].
     * Карта осталась одна — null: в переписке с прежнего телефона спрашивать не о чем.
     */
    fun ofLast(last: Int?, active: List<Int>): Int? = when {
        last == null || last < 0 -> null
        active.isEmpty() || last in active -> last
        active.size > 1 -> GONE
        else -> null
    }
}
