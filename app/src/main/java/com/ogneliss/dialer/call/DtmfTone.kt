package com.ogneliss.dialer.call

import androidx.compose.runtime.Stable

/**
 * ТОН КЛАВИШИ ВО ВРЕМЯ РАЗГОВОРА (2.12.4, ревью 09).
 *
 * Было: «начать тон» и «закончить» подряд, без паузы, — сколько он длился, решала прошивка,
 * и часть голосовых меню такой короткий тон не распознаёт. Стало: тон идёт, пока клавиша
 * нажата, но не короче [MIN_MS] — короткого касания хватает и TalkBack, где «отпускания» нет.
 *
 * Тон принадлежит одной линии: новая клавиша обрывает прежний, а вызов ушёл — [drop].
 * Без Telecom внутри, поэтому проверяется обычным тестом (DtmfToneTest).
 */
// Наружу изменяемых полей нет: для Compose класс стабилен (порог compose_stability_check)
@Stable
internal class DtmfTone<K>(
    private val start: (K, Char) -> Unit,
    private val stop: (K) -> Unit,
    private val now: () -> Long,
    private val later: (Long, () -> Unit) -> Unit
) {
    private class Playing<K>(val line: K, val digit: Char, val since: Long)

    private var playing: Playing<K>? = null

    fun press(line: K, digit: Char) {
        finish(playing)
        playing = Playing(line, digit, now())
        start(line, digit)
    }

    /** Отпущена [digit]: играет уже другая клавиша (нажали двумя пальцами) — её не трогаем. */
    fun release(digit: Char) {
        val tone = playing?.takeIf { it.digit == digit } ?: return
        val left = MIN_MS - (now() - tone.since)
        if (left <= 0) finish(tone) else later(left) { finish(tone) }
    }

    fun drop(line: K) = finish(playing?.takeIf { it.line == line })

    private fun finish(tone: Playing<K>?) {
        if (tone == null || playing !== tone) return
        playing = null
        stop(tone.line)
    }

    companion object {
        /** Дольше нижнего предела для распознавания (40–50 мс) с запасом на сеть. */
        const val MIN_MS = 120L
    }
}
