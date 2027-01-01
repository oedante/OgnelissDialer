package com.ogneliss.dialer.util

/**
 * ОДИН НОМЕР ИЛИ ДВА (2.12.4, повторная ревью, P0·2).
 *
 * Было: в карточке номера сравнивались по последним десяти цифрам, в книге — по E.164 без
 * добавочного. «+1 415 555-26-71» и «+44 415 555-26-71» сливались в одну строку — звонок уходил
 * не туда, а «+7 495 … доб. 12» из книги пропадал рядом с тем же номером без добавочного.
 *
 * Стало: ключ — номер целиком, с кодом страны, и то, что наберётся после него (запятые и точки
 * с запятой как есть). Последние цифры — только чтобы найти, к кому отнести запись без кода
 * страны: «8 495 …» у человека за границей. Подошёл ровно один — он; два — не гадаем.
 */
object DialTarget {

    fun key(number: String): String {
        val base = DialString.primaryNumber(number)
        return PhoneFormatter.toE164(base).ifBlank { base.trim() } + DialString.postDialSequence(number)
    }

    /** Тот же номер: целиком или запись без кода страны и последние десять цифр. */
    fun same(a: String, b: String): Boolean = a == b || key(a) == key(b) || loose(a, b)

    /** Без повторов; остаётся первая запись. */
    fun distinct(numbers: List<String>): List<String> {
        val out = ArrayList<String>(numbers.size)
        numbers.forEach { number ->
            if (number.isBlank()) return@forEach
            val k = key(number)
            if (out.none { key(it) == k } && out.count { loose(it, number) } != 1) out += number
        }
        return out
    }

    private fun loose(a: String, b: String): Boolean {
        if (international(a) && international(b)) return false
        if (DialString.postDialSequence(a) != DialString.postDialSequence(b)) return false
        return tail(a)?.let { it == tail(b) } == true
    }

    private fun international(number: String) = number.trimStart().startsWith("+")

    private fun tail(number: String): String? =
        DialString.primaryNumber(number).filter { it.isDigit() }.takeIf { it.length >= 10 }?.takeLast(10)
}
