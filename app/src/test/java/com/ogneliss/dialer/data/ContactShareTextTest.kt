package com.ogneliss.dialer.data

import com.ogneliss.dialer.util.RussianNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ContactShareTextTest {

    @get:Rule val russianNumbers = RussianNumbers()

    @Test
    fun `имя и номера строками, повторы одного номера убираются`() {
        val text = ContactShareText.format("Иван Петров", listOf("+79001234567", "8 900 123-45-67", "+79007654321"))!!
        val lines = text.lines()
        assertEquals("Иван Петров", lines.first())
        assertEquals(3, lines.size)
        assertTrue(lines.drop(1).all { it.any(Char::isDigit) })
    }

    @Test
    fun `без номеров — нечего отправлять`() {
        assertNull(ContactShareText.format("Иван", emptyList()))
        assertNull(ContactShareText.format("Иван", listOf("  ")))
    }

    @Test
    fun `без имени — только номера`() {
        assertEquals(1, ContactShareText.format(null, listOf("+79001234567"))!!.lines().size)
    }
}
