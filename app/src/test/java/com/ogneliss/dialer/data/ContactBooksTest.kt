package com.ogneliss.dialer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Фильтр «Адресные книги» (2.9.36): ключи книг, кто виден, порядок и счёт. */
class ContactBooksTest {

    private val rules = ContactAccountRules(
        readOnly = setOf("com.whatsapp"),
        synced = setOf("com.google", "at.bitfire.davdroid"),
        owned = setOf("com.google", "at.bitfire.davdroid")
    )

    private fun contact(id: Long, vararg books: String) = Contact(
        id = id, lookupKey = "k$id", displayName = "Контакт $id", photoUri = null,
        starred = false, numbers = emptyList(), books = books.toSet()
    )

    @Test
    fun `записи без аккаунта и записи прошивки — одна книга Телефон`() {
        assertEquals(ContactBooks.DEVICE, ContactBooks.keyOf(rules, null, null))
        assertEquals(ContactBooks.DEVICE, ContactBooks.keyOf(rules, "vnd.sec.contact.phone", "vnd.sec.contact.phone"))
    }

    @Test
    fun `Google и DAVx — по аккаунту, два адреса Google — две книги`() {
        val a = ContactBooks.keyOf(rules, "com.google", "a@example.com")
        val b = ContactBooks.keyOf(rules, "com.google", "b@example.com")
        assertTrue(a != b)
        assertTrue(ContactBooks.keyOf(rules, "at.bitfire.davdroid", "Nextcloud") != ContactBooks.DEVICE)
    }

    @Test
    fun `мессенджер и SIM — свои книги, а не Телефон`() {
        assertTrue(ContactBooks.keyOf(rules, "com.whatsapp", "WhatsApp") != ContactBooks.DEVICE)
        // Telegram без видимого адаптера — всё равно свой (SOURCE_NAMES)
        assertTrue(ContactBooks.keyOf(rules, "org.telegram.messenger", "1") != ContactBooks.DEVICE)
        assertTrue(ContactBooks.isSim(ContactBooks.keyOf(rules, "vnd.sec.contact.sim", "primary.sim.account_name")))
    }

    @Test
    fun `контакт виден, если хоть одна его запись в видимой книге`() {
        val onlyWa = contact(1, "wa")
        val googleAndWa = contact(2, "g", "wa")
        val unknown = contact(3)
        val shown = ContactBooks.visible(listOf(onlyWa, googleAndWa, unknown), hidden = setOf("wa"))
        assertEquals(listOf(2L, 3L), shown.map { it.id })
    }

    @Test
    fun `ничего не скрыто — список тот же`() {
        val list = listOf(contact(1, "wa"), contact(2, "g"))
        assertEquals(list, ContactBooks.visible(list, emptySet()))
    }

    @Test
    fun `книги по порядку Google, прочие, Телефон, SIM — с числом контактов`() {
        val g = "com.google\u0000a@example.com"
        val sim = ContactBooks.keyOf(rules, "vnd.sec.contact.sim", "x")
        val dav = "at.bitfire.davdroid\u0000Nextcloud"
        val contacts = listOf(
            contact(1, ContactBooks.DEVICE), contact(2, sim), contact(3, dav, g), contact(4, g)
        )
        val labels = mapOf(g to "a@example.com", sim to "SIM", dav to "DAVx⁵ · Nextcloud", ContactBooks.DEVICE to "Телефон")
        val books = ContactBooks.list(contacts, labels)
        assertEquals(listOf(g, dav, ContactBooks.DEVICE, sim), books.map { it.key })
        assertEquals(listOf(2, 1, 1, 1), books.map { it.count })
    }

    @Test
    fun `скрытая книга, которой больше нет, на кнопку не влияет`() {
        val books = listOf(ContactBook("g", "a@example.com", 3))
        assertEquals(0, ContactBooks.hiddenAmong(books, setOf("removed")))
        assertEquals(1, ContactBooks.hiddenAmong(books, setOf("g")))
    }

    @Test
    fun `список с контактом без книг не считается прочитанным`() {
        assertTrue(ContactBooks.allKnown(listOf(contact(1, "g"), contact(2, ContactBooks.DEVICE))))
        assertTrue(ContactBooks.allKnown(emptyList()))
        // Кэш или несчитанные книги: такой контакт фильтр не прячет — список перечитается
        assertFalse(ContactBooks.allKnown(listOf(contact(1, "g"), contact(2))))
    }
}
