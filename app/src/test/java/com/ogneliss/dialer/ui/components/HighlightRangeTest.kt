package com.ogneliss.dialer.ui.components

import com.ogneliss.dialer.t9.T9Engine
import com.ogneliss.dialer.util.RussianNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * ТЕСТЫ ГРАНИЦ ПОДСВЕТКИ.
 *
 * Подсветка вычисляет позиции в строке. Ошибка на единицу даёт либо
 * обрезанное совпадение, либо `StringIndexOutOfBoundsException`
 * прямо в списке результатов — то есть падение при вводе цифры,
 * самое частое действие в приложении.
 *
 * Здесь проверяется та же арифметика, что применяется в HighlightedName
 * и HighlightedNumber.
 */
class HighlightRangeTest {

    @get:Rule val russianNumbers = RussianNumbers()

    /** Повторяет вычисление диапазона из HighlightedName. */
    private fun nameRange(name: String, digits: String): IntRange? {
        val start = T9Engine.matchIndex(digits, name)
        if (start < 0) return null
        val end = (start + digits.length).coerceAtMost(name.length)
        return start until end
    }

    @Test
    fun `совпадение с начала имени подсвечивается с нуля`() {
        // "Андрей": А=2 Н=5 Д=3
        val range = nameRange("Андрей", "253")
        assertEquals(0, range?.first)
        assertEquals(2, range?.last)
    }

    @Test
    fun `совпадение по фамилии находит второе слово`() {
        val range = nameRange("Хабиров Ренат", "63")
        assertTrue("Ожидалось совпадение", range != null)
        // Подсветка должна начаться на слове «Ренат», а не в начале строки
        assertTrue("Совпадение должно быть после пробела", (range?.first ?: 0) > 0)
    }

    @Test
    fun `запрос длиннее имени не выходит за границы`() {
        // Классическая ошибка на единицу: без coerceAtMost здесь
        // было бы падение в списке результатов
        val name = "Ян"
        val range = nameRange(name, "926666")
        if (range != null) {
            assertTrue("Конец диапазона вышел за строку", range.last < name.length)
        }
    }

    @Test
    fun `отсутствие совпадения не даёт диапазона`() {
        assertEquals(null, nameRange("Андрей", "999"))
    }

    /** Подсветка номера — сама numberHighlightRange (2.9.35: вынесена из HighlightedNumber). */
    private fun numberRange(formatted: String, digits: String): IntRange? = numberHighlightRange(formatted, digits)

    @Test
    fun `подсветка в номере учитывает разделители`() {
        // Ищем "1122" в "8 (967) 111-22-33": в голых цифрах это позиция 6,
        // но в отформатированной строке — совсем другая
        val formatted = "8 (967) 111-22-33"
        val range = numberRange(formatted, "1122")
        assertTrue(range != null)

        val highlighted = formatted.substring(range!!.first, range.last + 1)
        // Подсвеченный кусок должен содержать искомые цифры
        assertEquals("1122", highlighted.filter { it.isDigit() })
    }

    @Test
    fun `поиск по началу номера подсвечивает начало`() {
        val range = numberRange("8 (967) 111-22-33", "8967")
        assertEquals(0, range?.first)
    }

    @Test
    fun `отсутствие цифр в номере не ломает подсветку`() {
        assertEquals(null, numberRange("8 (967) 111-22-33", "0000"))
    }

    @Test
    fun `совпадение в конце номера не выходит за границы`() {
        val formatted = "8 (967) 111-22-33"
        val range = numberRange(formatted, "33")
        assertTrue(range != null)
        assertTrue("Конец вышел за строку", range!!.last < formatted.length)
    }

    // ── Подсветка при поиске буквами (1.6.0) — highlightRange ──────────────

    @Test
    fun `буквы подсвечивают найденный кусок имени`() {
        val range = highlightRange("Иван Петров", "петр")
        assertEquals(5..8, range)
    }

    @Test
    fun `подсветка букв не зависит от регистра и ё`() {
        // Нашлось по «семен» — подсвечено «Семён», а не ничего
        assertEquals(0..4, highlightRange("Семён Ильич", "семен"))
    }

    @Test
    fun `цифры подсвечиваются по T9, как раньше`() {
        // Тот же расчёт, что у nameRange выше
        assertEquals(nameRange("Андрей", "253"), highlightRange("Андрей", "253"))
    }

    @Test
    fun `нет совпадения или пустой запрос — нет подсветки`() {
        assertEquals(null, highlightRange("Андрей", "борис"))
        assertEquals(null, highlightRange("Андрей", ""))
        assertEquals(null, highlightRange("Андрей", "  "))
    }

    // ── Б9 (2.9.35): номер найден по «8…», а показан как «+7…» ─────────────

    @Test
    fun `набор через 8 выделяет номер, показанный через плюс 7`() {
        val formatted = "+7 912 345-67-89"
        val range = numberHighlightRange(formatted, "8912345")
        assertTrue("Ожидалось выделение", range != null)
        assertEquals("912345", formatted.substring(range!!.first, range.last + 1).filter { it.isDigit() })
    }

    @Test
    fun `заголовок-номер выделяется по цифрам, а не по T9`() {
        // Неизвестный абонент: вместо имени — номер с пробелами и дефисами
        val title = "+7 900 111-00-01"
        val range = highlightRange(title, "1110001")
        assertEquals("1110001", title.substring(range!!.first, range.last + 1).filter { it.isDigit() })
    }

    @Test
    fun `поиск буквами номер не выделяет`() {
        assertEquals(null, numberHighlightRange("+7 900 111-00-01", "анна"))
    }

    // ── 2.10.9: имя и фамилия — двумя кусками ──────────────────────────────

    @Test
    fun `имя и фамилия подряд подсвечиваются двумя кусками`() {
        val name = "Иван Петров"
        assertEquals(listOf(0..1, 5..7), highlightRanges(name, T9Engine.toDigits("ивпет")))
        assertEquals(listOf(0..3, 5..7), highlightRanges(name, "пет иван"))
    }

    @Test
    fun `одно слово — как раньше, одним куском`() {
        assertEquals(listOfNotNull(highlightRange("Андрей", "253")), highlightRanges("Андрей", "253"))
        assertEquals(listOfNotNull(highlightRange("Иван Петров", "петр")), highlightRanges("Иван Петров", "петр"))
        assertEquals(emptyList<IntRange>(), highlightRanges("Андрей", "борис"))
    }
}
