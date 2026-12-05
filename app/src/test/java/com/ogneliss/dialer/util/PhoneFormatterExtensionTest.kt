package com.ogneliss.dialer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Добавочный номер (2.9.34, автор: «контакт 89123456789,4567 из книги звонит нормально,
 * а в истории без ,4567»). Журнал теперь читает POST_DIAL_DIGITS и хранит номер с хвостом:
 * ключ абонента — основной номер, показ — основной номер в обычной записи и хвост как есть.
 */
class PhoneFormatterExtensionTest {

    @Test
    fun `ключ номера с добавочным — основной номер`() {
        assertEquals(PhoneFormatter.toE164("89123456789", "RU"), PhoneFormatter.toE164("89123456789,4567", "RU"))
        assertEquals("+79123456789", PhoneFormatter.toE164("89123456789;4567", "RU"))
    }

    @Test
    fun `показ — основной номер как обычно и хвост донабора`() {
        val plain = PhoneFormatter.format("89123456789", "RU")
        assertEquals("$plain,4567", PhoneFormatter.format("89123456789,4567", "RU"))
        assertEquals("$plain,,1;2", PhoneFormatter.format("89123456789,,1;2", "RU"))
    }

    @Test
    fun `номер без добавочного — как раньше`() {
        assertEquals("+79123456789", PhoneFormatter.toE164("8 912 345-67-89", "RU"))
        assertTrue(PhoneFormatter.format("89123456789", "RU").none { it == ',' })
    }
}
