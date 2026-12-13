package com.ogneliss.dialer.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Группы SMS (2.10.4): строка настройки, один абонент — одна группа. */
class SmsGroupsTest {

    private val family = SmsGroup(
        id = "g1", name = "Семья", members = listOf("+79001110001", "+79001110002"),
        color = 3, icon = 2, pinned = true, hidden = false, created = 1_000L
    )
    private val work = SmsGroup(
        id = "g2", name = "Работа", members = listOf("+79001110003", "bank"),
        color = 0, icon = 5, pinned = false, hidden = true, created = 2_000L
    )

    @Test
    fun пустаяСтрока_группНет() {
        assertEquals(emptyList<SmsGroup>(), SmsGroups.parse(null))
        assertEquals(emptyList<SmsGroup>(), SmsGroups.parse(""))
    }

    @Test
    fun записьИЧтение_тоЖеСамое() {
        val list = listOf(family, work)
        assertEquals(list, SmsGroups.parse(SmsGroups.encode(list)))
    }

    @Test
    fun особыеЗнакиВНазванииИКлюче_неЛомаютСтроку() {
        val odd = family.copy(name = "Дача,\tгараж 100%\nи баня", members = listOf("shop, inc", "+79001110001"))
        val back = SmsGroups.parse(SmsGroups.encode(listOf(odd, work))).first()
        assertEquals("Дача,\tгараж 100%\nи баня".trim(), back.name)
        assertEquals(listOf("shop, inc", "+79001110001"), back.members)
    }

    @Test
    fun битыеСтроки_пропускаются() {
        val raw = SmsGroups.encode(listOf(family)) + "\nмусор\n\tбез\tid\t0\t0\t\t0\t+79005550000"
        assertEquals(listOf(family), SmsGroups.parse(raw))
    }

    @Test
    fun абонентВДвухГруппах_остаётсяВПервой() {
        val raw = SmsGroups.encode(listOf(family)) + "\n" +
            SmsGroups.encode(listOf(work.copy(members = listOf("+79001110001", "+79001110003"))))
        val list = SmsGroups.parse(raw)
        assertEquals(listOf("+79001110003"), list[1].members)
    }

    @Test
    fun сохранение_забираетУчастникаИзДругойГруппы() {
        val moved = work.copy(members = work.members + "+79001110002")
        val list = SmsGroups.save(listOf(family, work), moved)
        assertEquals(listOf("+79001110001"), list.first { it.id == "g1" }.members)
        assertTrue("+79001110002" in list.first { it.id == "g2" }.members)
        // Порядок групп прежний
        assertEquals(listOf("g1", "g2"), list.map { it.id })
    }

    @Test
    fun опустевшаяГруппа_удаляется() {
        val takeAll = work.copy(members = work.members + family.members)
        val list = SmsGroups.save(listOf(family, work), takeAll)
        assertEquals(listOf("g2"), list.map { it.id })
    }

    @Test
    fun новаяГруппа_вКонце() {
        val fresh = SmsGroup(id = "g3", name = "  Друзья  ", members = listOf("+79001110009", "+79001110009"))
        val list = SmsGroups.save(listOf(family, work), fresh)
        assertEquals(listOf("g1", "g2", "g3"), list.map { it.id })
        assertEquals("Друзья", list.last().name)
        assertEquals(listOf("+79001110009"), list.last().members)
    }

    @Test
    fun индекс_абонентКГруппе() {
        val index = SmsGroups.index(listOf(family, work))
        assertEquals("g1", index["+79001110002"]?.id)
        assertEquals("g2", index["bank"]?.id)
        assertNull(index["+79009999999"])
    }

    @Test
    fun удаление_группы() {
        assertEquals(listOf("g2"), SmsGroups.remove(listOf(family, work), "g1").map { it.id })
    }

    @Test
    fun новыйId_неПовторяется() {
        val id = SmsGroups.newId(36L, emptyList())
        assertEquals("g10", id)
        val again = SmsGroups.newId(36L, listOf(family.copy(id = id)))
        assertFalse(again == id)
    }

    @Test
    fun длинноеНазвание_обрезается() {
        val long = family.copy(name = "А".repeat(SmsGroups.NAME_MAX + 10))
        assertEquals(SmsGroups.NAME_MAX, SmsGroups.parse(SmsGroups.encode(listOf(long))).first().name.length)
    }
}
