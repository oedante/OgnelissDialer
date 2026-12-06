package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.ContactFilter
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.settings.ContactNameFormat
import com.ogneliss.dialer.settings.ContactSort
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * КОНТАКТЫ ПО БУКВАМ (2.9.25, техдолг, этап 5д): groupContacts.
 *
 * До 2.9.25 разбор жил внутри produceState экрана контактов, и проверить его можно было
 * только снимком. Вынесенный в обычную функцию, он проверяется здесь напрямую: буквы
 * разделов, «Ё» под «Е», имена с цифры — в «#», отбор «Избранные» и поиск по имени.
 */
class ContactGroupingTest {

    private fun contact(id: Long, name: String, starred: Boolean = false) =
        Contact(id, "k$id", name, null, starred, listOf(PhoneNumber("+7900111000$id", "Мобильный", "+7900111000$id")))

    private val people = listOf(
        contact(1, "Анна Смирнова", starred = true),
        contact(2, "Борис Кузнецов"),
        contact(3, "Ёлка Ивановна"),
        contact(4, "Елена Соколова", starred = true),
        contact(5, "112 Служба"),
        contact(6, "Василий Орлов")
    )

    private fun group(
        filter: ContactFilter = ContactFilter.ALL,
        search: String = ""
    ) = groupContacts(
        contacts = people,
        contactSort = ContactSort.GIVEN,
        nameFormat = ContactNameFormat.GIVEN_FIRST,
        contactFilter = filter,
        callStats = emptyMap<String, Long>() to emptyMap(),
        search = search,
        notes = emptyMap(),
        reminderNumbers = emptySet()
    )

    @Test
    fun `буквы — в порядке списка, Ё под Е, с цифры — решётка`() {
        val grouped = group()
        assertEquals(listOf('А', 'Б', 'Е', '#', 'В'), grouped.keys.toList())
        assertEquals(listOf("Ёлка Ивановна", "Елена Соколова"), grouped.getValue('Е').map { it.displayName })
        assertEquals(listOf("112 Служба"), grouped.getValue('#').map { it.displayName })
    }

    @Test
    fun `отбор Избранные — только отмеченные`() {
        val grouped = group(filter = ContactFilter.FAVOURITES)
        assertEquals(listOf("Анна Смирнова", "Елена Соколова"), grouped.values.flatten().map { it.displayName })
    }

    @Test
    fun `поиск по имени — только совпавшие, одним разделом без буквы`() {
        val grouped = group(search = "Бор")
        assertEquals(listOf(SEARCH_SECTION), grouped.keys.toList())
        assertEquals("Борис Кузнецов", grouped.getValue(SEARCH_SECTION).single().displayName)
    }

    /** Б9 (2.9.35): «Ва» — сначала начало имени, затем начало слова, затем середина слова. */
    @Test
    fun `поиск — сначала начало имени, потом слова, потом середина`() {
        val found = group(search = "ва").getValue(SEARCH_SECTION).map { it.displayName }
        // «Василий» — начало имени, хотя в книге он последний; остальные — внутри слова, в порядке книги
        assertEquals(listOf("Василий Орлов", "Анна Смирнова", "Ёлка Ивановна", "Елена Соколова"), found)
    }

    @Test
    fun `пустой поиск из пробелов — как без поиска`() {
        assertEquals(group().values.flatten().size, group(search = "   ").values.flatten().size)
    }
}
