package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.PhoneNumber
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * НОМЕРА КАРТОЧКИ (08.12.2026, жалобы пользователей): cardNumbersOf.
 *
 * Карточка, открытая из журнала, показывала только номера вызовов своей строки — при
 * группировке «Подряд идущие» один номер, с которого звонили. Теперь — все номера контакта,
 * затем номера строки, которых в контакте нет. Номера вымышленные.
 */
class CardNumbersTest {

    private fun contact(vararg numbers: String) = Contact(
        id = 1, lookupKey = "k1", displayName = "Анна Смирнова", photoUri = null, starred = false,
        numbers = numbers.map { PhoneNumber(it, "Мобильный", it) }
    )

    @Test
    fun `строка журнала с одним номером — в карточке все номера контакта`() {
        val anna = contact("+7 900 000-00-01", "+7 900 000-00-02", "+7 900 000-00-03")
        assertEquals(
            listOf("+7 900 000-00-01", "+7 900 000-00-02", "+7 900 000-00-03"),
            cardNumbersOf(anna, groupNumbers = listOf("+79000000002"))
        )
    }

    @Test
    fun `тот же номер в другой записи — одна строка, вид из книги`() {
        val anna = contact("+7 900 000-00-01")
        assertEquals(
            listOf("+7 900 000-00-01"),
            cardNumbersOf(anna, groupNumbers = listOf("89000000001", "+79000000001"))
        )
    }

    @Test
    fun `номер вызова, которого нет в контакте, — после номеров контакта`() {
        val anna = contact("+7 900 000-00-01")
        assertEquals(
            listOf("+7 900 000-00-01", "+79000000009"),
            cardNumbersOf(anna, groupNumbers = listOf("+79000000009", "+79000000001"))
        )
    }

    @Test
    fun `добавочный — отдельная строка, как в группе журнала`() {
        val office = contact("+7 900 000-00-01")
        assertEquals(
            listOf("+7 900 000-00-01", "+79000000001,123"),
            cardNumbersOf(office, groupNumbers = listOf("+79000000001,123"))
        )
    }

    @Test
    fun `без контакта — номера строки журнала, пустые пропущены`() {
        assertEquals(
            listOf("+79000000009"),
            cardNumbersOf(null, groupNumbers = listOf("+79000000009", ""))
        )
    }
}
