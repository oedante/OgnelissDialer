package com.ogneliss.dialer.call

/**
 * ИМЯ ЗВОНЯЩЕГО НА ПЛАШКЕ ВХОДЯЩЕГО — В ДВЕ СТРОКИ (2.11.10; форум: «во „Входящий
 * плашкой сверху“ сделать, чтобы ФИО было не бегущей строкой, но сразу видеть ФИО
 * полностью — можно в две строки»).
 *
 * Плашку рисует система (CallStyle), не приложение: имя — одна строка, и длинное ФИО
 * оболочка либо обрезает многоточием (Android без оболочки), либо прокручивает
 * бегущей строкой (часть оболочек). Растянуть строку имени система не даёт. Поэтому
 * длинное имя делится по словам: первая часть — строкой имени, остальное — строкой
 * текста под ней (там, где было «Входящий вызов»: что звонят, и так видно по кнопкам
 * «Ответить» и «Отклонить»). Короткое имя, одно слово и номер не делятся.
 *
 * Деление — по словам, чтобы обе строки вышли как можно короче: «Иванов Иван» и
 * «Иванович», а не «Иванов» и «Иван Иванович».
 */
object CallerNameLines {

    /** Длиннее — делим: столько знаков помещается в строку имени плашки рядом с фото. */
    const val ONE_LINE_MAX = 18

    data class Lines(val first: String, val second: String?)

    fun split(name: String, oneLineMax: Int = ONE_LINE_MAX): Lines {
        val clean = name.trim()
        val words = clean.split(WHITESPACE).filter { it.isNotEmpty() }
        // Номер («+7 900 000-00-00») и подписи без букв — как есть: номер по частям не читается
        if (clean.length <= oneLineMax || words.size < 2 || clean.none { it.isLetter() }) {
            return Lines(clean, null)
        }
        val best = (1 until words.size).minByOrNull { k ->
            val first = words.take(k).joinToString(" ").length
            val second = words.drop(k).joinToString(" ").length
            // При равной длине длинной строки — длиннее первая: имя читается сверху
            maxOf(first, second) * 2 + if (first >= second) 0 else 1
        } ?: return Lines(clean, null)
        return Lines(words.take(best).joinToString(" "), words.drop(best).joinToString(" "))
    }

    private val WHITESPACE = Regex("\\s+")
}
