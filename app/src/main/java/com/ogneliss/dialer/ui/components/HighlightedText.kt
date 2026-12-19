package com.ogneliss.dialer.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.ogneliss.dialer.t9.T9Engine
import com.ogneliss.dialer.util.DialDigits
import com.ogneliss.dialer.util.TextFold

/**
 * ПОДСВЕТКА СОВПАДЕНИЯ В РЕЗУЛЬТАТАХ ПОИСКА.
 *
 * ── Зачем ──────────────────────────────────────────────────────────────────
 * При T9-поиске связь между введёнными цифрами и найденным именем
 * неочевидна: пользователь набрал «5626», а видит «Клинов Андрей».
 * Почему нашлось именно это — непонятно, и результат выглядит случайным.
 *
 * Подсветка отвечает на вопрос без слов: видно, что «Клин» соответствует
 * набранным цифрам. Это же помогает понять, почему НЕ нашлось нужное:
 * подсвечено не то место — значит, ошибся в цифре.
 *
 * ── Почему подсветка жирным, а не цветом ───────────────────────────────────
 * Цветом уже закодирован смысл: оранжевый — фирменный акцент, красный —
 * пропущенные и опасные действия. Добавлять третье значение цвета
 * означало бы размыть систему.
 *
 * Жирное начертание работает и при цветовой слепоте, и в монохромном
 * режиме доступности.
 */
@Composable
fun HighlightedName(
    name: String,
    /**
     * Запрос: цифры — совпадение по T9, буквы — подстрокой (1.6.0, поиск
     * в панели и в контактах). Пусто — подсветки нет.
     */
    query: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    /*
     * ИМЯ — В ОДНУ СТРОКУ (1.5.7).
     *
     * Ограничения не было, и длинное имя переносилось: «Служба /
     * спасения», «Константин Сергеевич / Иванов» — строки списка выходили
     * разной высоты; при крупном шрифте это видно на снимке автора.
     * В журнале комментарий так и обещал: «длинное имя обрежется, значок
     * останется виден», — а оно переносилось. Полное имя — в карточке.
     * 2.10.5: две строки — по настройке «Имена в две строки» (Appearance.nameLines).
     */
    maxLines: Int = 1
) {
    /*
     * Имя и так полужирное («Пропущенные — жирным», 2.10.3) — совпадение ещё толще,
     * иначе в такой строке его не видно.
     */
    val weight = if ((style.fontWeight ?: FontWeight.Normal) >= FontWeight.Bold) FontWeight.Black else FontWeight.Bold
    val text: AnnotatedString = remember(name, query, weight) { boldRanges(name, highlightRanges(name, query), weight) }

    Text(
        text,
        modifier = modifier,
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Какую часть имени подсветить; null — ничего.
 *
 * Цифры — совпадение по T9: длина равна числу цифр (каждая цифра —
 * одна буква), не дальше конца имени — иначе выход за границы строки
 * при частичном совпадении. Буквы (1.6.0) — подстрока без учёта
 * регистра и с «ё» = «е», как ищет поиск (TextFold): подсвечено то же,
 * по чему нашлось.
 */
internal fun highlightRange(name: String, query: String): IntRange? {
    if (TextFold.isTextQuery(query)) {
        val text = query.trim()
        val start = TextFold.indexOf(name, text)
        if (start < 0) return null
        return start until (start + text.length).coerceAtMost(name.length)
    }
    val digits = query.filter { it.isDigit() }
    if (digits.isEmpty()) return null
    // 2.9.35 (Б9): заголовок без букв — это номер (неизвестный абонент): T9 считал
    // конец по числу цифр, не пропуская пробелы и дефисы, и выделял не тот кусок
    if (name.none { it.isLetter() }) return numberHighlightRange(name, query)
    val start = T9Engine.matchIndex(digits, name)
    if (start < 0) return null
    val end = (start + digits.length).coerceAtMost(name.length)
    return if (end > start) start until end else null
}

/**
 * Какие части имени подсветить (2.10.9): одна, как в highlightRange, или
 * несколько — когда нашлось по имени и фамилии вместе (T9Engine и TextFold,
 * wordPrefixRanges): «Ив Пет» выделяет «Ив» и «Пет» в «Иван Петров», а не
 * ничего. Пусто — ничего.
 *
 * Порядок тот же, что у поиска (SearchRanker.t9Quality): совпадение с начала
 * слова — одним куском; иначе, если сложилось из нескольких слов, — по
 * кускам; иначе — середина слова.
 */
internal fun highlightRanges(name: String, query: String): List<IntRange> {
    if (TextFold.isTextQuery(query)) {
        highlightRange(name, query)?.let { return listOf(it) }
        return TextFold.wordPrefixRanges(name, query.trim()).orEmpty()
    }
    val single = highlightRange(name, query)
    val digits = query.filter { it.isDigit() }
    if (single != null) {
        val wordStart = single.first == 0 || !name[single.first - 1].isLetterOrDigit()
        if (wordStart || name.none { it.isLetter() }) return listOf(single)
    }
    if (digits.isNotEmpty()) T9Engine.wordPrefixRanges(digits, name)?.let { return it }
    return listOfNotNull(single)
}

/**
 * Подсветка совпадения в номере телефона.
 *
 * Отличается от имени: в номере ищется подстрока цифр, а не соответствие
 * буквам. Пользователь может искать по середине номера — «1122» найдёт
 * 8 (967) 111-22-33, и подсветить нужно именно эту часть.
 *
 * 2.9.35 (Б9, обзор журнала п. 8): функция была, но строка номера в журнале
 * оставалась обычным Text — набор «90011100» находил контакт по номеру, а что
 * совпало, видно не было. Теперь номер найденного контакта выделяется ею.
 */
@Composable
fun HighlightedNumber(
    formatted: String,
    query: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified
) {
    val text: AnnotatedString = remember(formatted, query) {
        boldRange(formatted, numberHighlightRange(formatted, query))
    }

    Text(
        text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * Какие знаки номера подсветить; null — ничего (2.9.35, Б9: вынесено
 * из HighlightedNumber, чтобы проверять тестом и звать из highlightRange).
 *
 * Ищем в «голых» цифрах, а подсвечиваем в отформатированной строке:
 * разделители сдвигают позиции, поэтому они сопоставляются.
 *
 * Не нашлось как набрано — ищем значащую часть (DialDigits.significant):
 * поиск считает «8 961…» и «+7 961…» одним номером (DialDigits.matches),
 * и подсветка обязана находить то же, по чему строка попала в выдачу.
 */
internal fun numberHighlightRange(formatted: String, query: String): IntRange? {
    if (TextFold.isTextQuery(query)) return null
    val digits = DialDigits.digits(query)
    if (digits.isEmpty()) return null

    val bare = StringBuilder()
    val positions = ArrayList<Int>(formatted.length)
    formatted.forEachIndexed { index, ch ->
        if (ch.isDigit()) {
            bare.append(ch)
            positions.add(index)
        }
    }

    var found = digits
    var start = bare.indexOf(found)
    if (start < 0) {
        found = DialDigits.significant(digits)
        if (found.isEmpty()) return null
        start = bare.indexOf(found)
    }
    if (start < 0) return null
    return positions[start]..positions[start + found.length - 1]
}

/** Строка с выделенным куском; без куска — как есть. */
private fun boldRange(text: String, range: IntRange?, weight: FontWeight = FontWeight.Bold): AnnotatedString =
    boldRanges(text, listOfNotNull(range), weight)

/** Строка с выделенными кусками (2.10.9: имя и фамилия — два куска). */
private fun boldRanges(text: String, ranges: List<IntRange>, weight: FontWeight = FontWeight.Bold): AnnotatedString {
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (range in ranges) {
            val start = range.first.coerceIn(0, text.length)
            val end = (range.last + 1).coerceIn(start, text.length)
            if (end > start) addStyle(SpanStyle(fontWeight = weight), start, end)
        }
    }
}
