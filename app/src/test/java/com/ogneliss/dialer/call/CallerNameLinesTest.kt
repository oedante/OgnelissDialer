package com.ogneliss.dialer.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Имя на плашке входящего в две строки (2.11.10): разбор у CallerNameLines. */
class CallerNameLinesTest {

    @Test
    fun `короткое имя — одной строкой`() {
        val lines = CallerNameLines.split("Анна Петрова")
        assertEquals("Анна Петрова", lines.first)
        assertNull(lines.second)
    }

    @Test
    fun `ФИО делится так, чтобы обе строки были короче`() {
        val lines = CallerNameLines.split("Иванов Иван Иванович")
        assertEquals("Иванов Иван", lines.first)
        assertEquals("Иванович", lines.second)
        // Фамилия длинная — она одна сверху, имя и отчество ниже
        val long = CallerNameLines.split("Константинова Анастасия Петровна")
        assertEquals("Константинова", long.first)
        assertEquals("Анастасия Петровна", long.second)
        val other = CallerNameLines.split("Тестовый Пользователь Номер Один")
        assertEquals("Тестовый Пользователь", other.first)
        assertEquals("Номер Один", other.second)
    }

    @Test
    fun `при равной длине длиннее первая строка`() {
        val lines = CallerNameLines.split("Абвгдеёжзий Абвгдеёжзий")
        assertEquals("Абвгдеёжзий", lines.first)
        assertEquals("Абвгдеёжзий", lines.second)
    }

    @Test
    fun `одно длинное слово и номер не делятся`() {
        assertNull(CallerNameLines.split("Достопримечательностьпереулка").second)
        val number = CallerNameLines.split("+7 900 000-00-01 00 00")
        assertEquals("+7 900 000-00-01 00 00", number.first)
        assertNull(number.second)
    }

    @Test
    fun `лишние пробелы не попадают в строки`() {
        val lines = CallerNameLines.split("  Иванов   Иван  Иванович ")
        assertEquals("Иванов Иван", lines.first)
        assertEquals("Иванович", lines.second)
    }
}
