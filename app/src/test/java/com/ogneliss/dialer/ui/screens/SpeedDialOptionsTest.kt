package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.PhoneNumber
import org.junit.Assert.assertEquals
import org.junit.Test

/** Выбор контакта для быстрого набора (2.11.14): поиск по имени и номеру, без повторов. */
class SpeedDialOptionsTest {

    private fun contact(id: Long, name: String, vararg numbers: String) = Contact(
        id = id, lookupKey = "k$id", displayName = name, photoUri = null, starred = false,
        numbers = numbers.map { PhoneNumber(value = it, label = "", e164 = it) }
    )

    private val book = listOf(
        contact(1, "Семён Петров", "+79001112233", "+79001112244"),
        contact(2, "Семён Петров", "+79001112233"),
        contact(3, "Анна", "+74951234567")
    )

    private fun numbers(search: String) = speedDialOptions(book, search).map { it.first }

    @Test
    fun `один номер у двух одинаковых контактов — одна строка`() {
        // Две строки с одним ключом роняли список
        assertEquals(listOf("+79001112233", "+79001112244", "+74951234567"), numbers(""))
    }

    @Test
    fun `имя — без ё и в любом порядке слов`() {
        assertEquals(listOf("+79001112233", "+79001112244"), numbers("петров семен"))
    }

    @Test
    fun `номер — цифрами, как его пишут`() {
        assertEquals(listOf("+74951234567"), numbers("8 (495) 123"))
        assertEquals(listOf("+79001112244"), numbers("22-44"))
    }

    @Test
    fun `контакт из конца большой книги находится`() {
        val many = List(500) { contact(it + 10L, "Человек $it", "+7900000${1000 + it}") } + book
        assertEquals(listOf("+74951234567"), speedDialOptions(many, "анна").map { it.first })
    }
}
