package com.ogneliss.dialer.call

/**
 * ДВОЙНОЕ КАСАНИЕ — ОДИН ЗВОНОК (2.12.4, ревью 07): какой номер и когда передан системе.
 *
 * Между просьбой позвонить и появлением вызова проходят доли секунды, и всё это время кнопка
 * на экране прежняя: второе касание просило Telecom о втором вызове на тот же номер. Тот же
 * номер раньше чем через [WINDOW_MS] — повтор. Другой номер — новое решение, его не трогаем.
 */
internal data class PlacedCall(val number: String, val atMillis: Long) {

    fun isRepeatedBy(number: String, now: Long): Boolean = number == this.number && now - atMillis in 0 until WINDOW_MS

    companion object { const val WINDOW_MS = 1_500L }
}
