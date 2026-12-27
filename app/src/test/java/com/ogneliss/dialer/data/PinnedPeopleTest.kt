package com.ogneliss.dialer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Закреплённый и журнал не расходятся (28.12.2026): звонок с любого номера
 * человека — в его закреплённой строке, и после правки контакта — тоже.
 */
class PinnedPeopleTest {

    private val mobile = "+79104445566"
    private val work = "+79671112233"
    private val stranger = "+79001112233"

    private fun contact(id: Long, key: String, name: String, vararg numbers: String, photo: String? = null) = Contact(
        id = id, lookupKey = key, displayName = name, photoUri = photo, starred = false,
        numbers = numbers.map { PhoneNumber(it, "Mobile", it) }
    )

    private val anna = contact(1, "0r12-ANNA", "Анна Петрова", mobile, work)
    private val pin = PinnedContacts.contactKey("0r12-ANNA", mobile)

    @Test
    fun `звонок с любого номера контакта — его закреплённая строка`() {
        val pinned = PinnedPeople.of(listOf(pin), listOf(anna))
        assertEquals(0, pinned.indexOf(mobile, 1))
        assertEquals(0, pinned.indexOf(work, 1))
        // Журнал сгруппирован раньше, чем прочитана книга, — контакта у строки ещё нет
        assertEquals(0, pinned.indexOf(work, null))
        assertEquals(-1, pinned.indexOf(stranger, null))
        assertEquals(-1, pinned.indexOf("", null))
    }

    @Test
    fun `ключ контакта сменился после правки — звонок с другого номера не отделяется`() {
        val renamed = anna.copy(lookupKey = "0r12-ANNA-NEW", displayName = "Анна Сидорова")
        val pinned = PinnedPeople.of(listOf(pin), listOf(renamed))
        assertEquals(0, pinned.indexOf(work, 1))
        assertEquals(renamed, pinned.people.single().contact)
    }

    @Test
    fun `первые секунды — книга из кэша без ключей`() {
        val pinned = PinnedPeople.of(listOf(pin, stranger), listOf(anna.copy(lookupKey = "")))
        assertEquals(0, pinned.indexOf(work, 1))
        assertEquals(1, pinned.indexOf(stranger, null))
    }

    @Test
    fun `номер в книге записан через восьмёрку`() {
        val local = anna.copy(
            numbers = listOf(PhoneNumber(mobile, "", mobile), PhoneNumber("89671112233", "", "89671112233"))
        )
        assertEquals(0, PinnedPeople.of(listOf(pin), listOf(local)).indexOf(work, null))
    }

    @Test
    fun `вторая карточка того же человека не отделяется, чужая — да`() {
        val copy = contact(2, "sim2", "анна петрова", work)
        val father = contact(3, "k3", "Пётр Петров", work)
        val pinned = PinnedPeople.of(listOf(pin), listOf(anna, copy, father))
        assertEquals(0, pinned.indexOf(work, 2))
        // Общий номер подписан другим человеком — его звонок не встаёт на место Анны
        assertEquals(-1, pinned.indexOf(work, 3))
    }

    @Test
    fun `оба закреплены с общим номером — решает контакт строки`() {
        val father = contact(3, "k3", "Пётр Петров", work)
        val pinned = PinnedPeople.of(listOf(pin, PinnedContacts.contactKey("k3", work)), listOf(anna, father))
        assertEquals(0, pinned.indexOf(work, 1))
        assertEquals(1, pinned.indexOf(work, 3))
    }

    @Test
    fun `свои номера в разных карточках — один закреплённый`() {
        val me = contact(5, "me1", "Иван Орлов", "+79120000001", photo = "content://photo/5")
        val meWork = contact(6, "me2", "Орлов, работа", "+79120000002")
        val contacts = listOf(meWork, me, anna)
        val own = ContactMatch.ownCards(contacts, listOf("+79120000001", "+79120000002"))
        assertEquals(listOf(5L, 6L), own.map { it.id })
        val pins = listOf(PinnedContacts.contactKey("me1", "+79120000001"))
        val pinned = PinnedPeople.of(pins, contacts, own)
        assertEquals(0, pinned.indexOf("+79120000002", 6))
        assertEquals(0, pinned.indexOf("+79120000002", null))
        assertEquals(-1, pinned.indexOf(mobile, 1))
    }

    @Test
    fun `номер в контакте исправлен — показывается и набирается новый`() {
        val changed = contact(1, "0r12-ANNA", "Анна Петрова", "+79105550000", work)
        assertEquals("+79105550000", PinnedPeople.of(listOf(pin), listOf(changed)).people.single().e164)
        assertEquals(mobile, PinnedPeople.of(listOf(pin), listOf(anna)).people.single().e164)
        // Контакта нет — запасной номер
        assertEquals(mobile, PinnedPeople.of(listOf(pin), emptyList()).people.single().e164)
    }

    @Test
    fun `открепляется человек целиком, другие закрепления остаются`() {
        val pins = listOf(pin, work, stranger)
        assertEquals(setOf(pin, work), PinnedPeople.of(pins, listOf(anna)).keysToUnpin(work, 1))
        assertEquals(emptySet<String>(), PinnedPeople.of(listOf(pin), listOf(anna)).keysToUnpin(stranger, null))
    }

    // ── Запись закрепления — вслед за книгой ─────────────────────────────────

    @Test
    fun `после правки ключ и номер в записи обновляются`() {
        val edited = contact(1, "0r12-NEW", "Анна Сидорова", "+79105550000", work)
        assertEquals(listOf("0r12-ANNA"), PinnedController.staleKeys(listOf(pin), listOf(edited)))
        // Книга узнала контакт по прежнему ключу
        val migrated = PinnedController.migrate(listOf(pin), listOf(edited), mapOf("0r12-ANNA" to "0r12-NEW"))!!
        assertEquals(listOf(PinnedContacts.contactKey("0r12-NEW", "+79105550000")), migrated)
        // Второй раз менять нечего — в настройки не пишем
        assertNull(PinnedController.migrate(migrated, listOf(edited)))
        assertTrue(PinnedController.staleKeys(migrated, listOf(edited)).isEmpty())
    }

    @Test
    fun `книга прежний ключ не узнала — контакт находится по номеру`() {
        val restored = contact(9, "k9", "Анна Петрова", mobile, work)
        assertEquals(
            listOf(PinnedContacts.contactKey("k9", mobile)),
            PinnedController.migrate(listOf(pin), listOf(restored))
        )
    }

    @Test
    fun `по кэшу книги без ключей записи не меняются`() {
        assertNull(PinnedController.migrate(listOf(mobile, stranger), listOf(anna.copy(lookupKey = ""))))
    }

    @Test
    fun `запись с пустым ключом чинится`() {
        val broken = PinnedContacts.contactKey("", mobile)
        assertEquals(listOf(pin), PinnedController.migrate(listOf(broken), listOf(anna)))
        // Номера в книге нет — остаётся номером
        assertEquals(
            listOf(stranger),
            PinnedController.migrate(listOf(PinnedContacts.contactKey("", stranger)), listOf(anna))
        )
    }

    @Test
    fun `контакт из скрытой книги другим с тем же номером не подменяется`() {
        val other = contact(4, "k4", "Пётр Петров", mobile)
        assertNull(PinnedController.migrate(listOf(pin), listOf(other), mapOf("0r12-ANNA" to "0r12-ANNA")))
    }

    // ── «Мой контакт»: журнал и редактор ─────────────────────────────────────

    @Test
    fun `звонки на свои номера из разных карточек ведут к одной`() {
        val me = contact(5, "me1", "Иван Орлов", "+79120000001", "+74950000009", photo = "content://photo/5")
        val meWork = contact(6, "me2", "Орлов, работа", "+79120000002")
        val wife = contact(7, "k7", "Вера Орлова", "+74950000009")
        val own = ContactMatch.ownNumbers("8 912 000-00-01", listOf("+79120000002", null, ""))
        val ids = ContactMatch.idsByNumber(listOf(meWork, me, wife), own)
        assertEquals(5L, ids["+79120000001"])
        assertEquals(5L, ids["+79120000002"])
        // Домашний номер записан и у жены: остаётся за первым по алфавиту, как и раньше
        assertEquals(7L, ids["+74950000009"])
    }

    @Test
    fun `в редакторе — все номера карточки, без повторов`() {
        var key = 100L
        val draft = ContactDraft(given = "Иван", phones = listOf(EditableValue(1, "8 912 000-00-01", 2)))
        val shown = draft.withPhones(listOf("+79120000001", "+79120000002", "", "+7 912 000-00-02")) { key++ }
        assertEquals(listOf("8 912 000-00-01", "+79120000002"), shown.phones.map { it.value })
        // Добавлять нечего — тот же черновик, «Сохранить изменения?» не спросится
        assertTrue(draft.withPhones(listOf("+79120000001")) { key++ } === draft)
        // Короткий номер — не хвост длинного
        assertEquals(2, draft.withPhones(listOf("001")) { key++ }.phones.size)
    }
}
