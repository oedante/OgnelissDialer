package com.ogneliss.dialer.data

import com.ogneliss.dialer.settings.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * МЕССЕНДЖЕРЫ ПО НОМЕРАМ КОНТАКТА (2.11.8, NumberMessengers).
 *
 * Вопрос пользователя с 4PDA: у человека несколько номеров, на каждом свой
 * WhatsApp или Telegram, — по какому номеру откроется чат из «Ещё», и почему
 * у номера в карточке мессенджеров нет. Номера здесь выдуманные.
 */
class NumberMessengersTest {

    private fun link(kind: SwipeAction, id: Long, e164: String?) =
        ContactMessengers.Link(kind, id, "mime/$kind", e164, e164)

    private val waFirst = link(SwipeAction.WHATSAPP, 1, "+79000000001")
    private val waSecond = link(SwipeAction.WHATSAPP, 2, "+79000000002")
    private val tgFirst = link(SwipeAction.TELEGRAM, 3, "+79000000001")
    private val tgUnknown = link(SwipeAction.TELEGRAM, 4, null)

    @Test
    fun `ключ — последние десять цифр, 8 и +7 — один номер`() {
        assertEquals(NumberMessengers.key("8 900 000-00-01"), NumberMessengers.key("+7 (900) 000-00-01"))
        assertEquals("9000000001", NumberMessengers.key("79000000001@s.whatsapp.net"))
    }

    @Test
    fun `короткое и пустое — не номер`() {
        assertNull(NumberMessengers.key("123456"))
        assertNull(NumberMessengers.key(null))
        assertNull(NumberMessengers.key("Telegram"))
    }

    @Test
    fun `у номера — только его мессенджеры`() {
        val links = listOf(tgFirst, waFirst, waSecond)
        assertEquals(listOf(tgFirst, waFirst), NumberMessengers.forNumber(links, "8 900 000-00-01", 2))
        assertEquals(listOf(waSecond), NumberMessengers.forNumber(links, "+79000000002", 2))
        assertTrue(NumberMessengers.forNumber(links, "+79000000003", 3).isEmpty())
    }

    @Test
    fun `строка без номера — только у единственного номера`() {
        assertEquals(listOf(tgUnknown), NumberMessengers.forNumber(listOf(tgUnknown), "+79000000001", 1))
        assertTrue(NumberMessengers.forNumber(listOf(tgUnknown), "+79000000001", 2).isEmpty())
    }

    @Test
    fun `один мессенджер на номере — одна кнопка`() {
        val dup = link(SwipeAction.WHATSAPP, 5, "+79000000001")
        assertEquals(listOf(waFirst), NumberMessengers.forNumber(listOf(waFirst, dup), "+79000000001", 1))
    }

    @Test
    fun `в «Ещё» мессенджер на одном номере — кнопка без цифр`() {
        val choices = NumberMessengers.choices(listOf(tgFirst, waFirst), "+79000000001")
        assertEquals(listOf(tgFirst, waFirst), choices.map { it.link })
        assertFalse(choices.any { it.showNumber })
    }

    @Test
    fun `на нескольких номерах — по кнопке на номер, номер записи первым`() {
        val choices = NumberMessengers.choices(listOf(waFirst, waSecond), "8 900 000-00-02")
        assertEquals(listOf(waSecond, waFirst), choices.map { it.link })
        assertTrue(choices.all { it.showNumber })
    }

    @Test
    fun `без номера записи — порядок книги`() {
        val choices = NumberMessengers.choices(listOf(waFirst, waSecond), null)
        assertEquals(listOf(waFirst, waSecond), choices.map { it.link })
    }

    @Test
    fun `строка без номера рядом с номерными — не отдельной кнопкой`() {
        val choices = NumberMessengers.choices(listOf(tgUnknown, tgFirst), null)
        assertEquals(listOf(tgFirst), choices.map { it.link })
        assertFalse(choices.single().showNumber)
    }

    @Test
    fun `только строка без номера — одна кнопка, как раньше`() {
        val other = link(SwipeAction.TELEGRAM, 6, null)
        val choices = NumberMessengers.choices(listOf(tgUnknown, other), "+79000000001")
        assertEquals(listOf(tgUnknown), choices.map { it.link })
        assertFalse(choices.single().showNumber)
    }
}
