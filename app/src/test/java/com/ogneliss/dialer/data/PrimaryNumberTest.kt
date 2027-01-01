package com.ogneliss.dialer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ОСНОВНОЙ НОМЕР КОНТАКТА (2.11.7, PrimaryNumber).
 *
 * Просьба пользователя с 4PDA: основной номер — наверху карточки, и звонок
 * контакту из журнала идёт на него, даже если контакт звонил с другого.
 * Номера здесь выдуманные.
 */
class PrimaryNumberTest {

    private val mobile = PhoneNumber("+7 900 000-00-01", "Мобильный", "+79000000001")
    private val work = PhoneNumber("+7 900 000-00-02", "Рабочий", "+79000000002")
    private val home = PhoneNumber("+7 900 000-00-03", "Домашний", "+79000000003")

    private fun contact(id: Long, vararg numbers: PhoneNumber) = Contact(
        id = id, lookupKey = "k$id", displayName = "Контакт $id", photoUri = null,
        starred = false, numbers = numbers.toList()
    )

    private fun row(
        number: PhoneNumber,
        contactId: Long?,
        presentation: NumberPresentation = NumberPresentation.ALLOWED
    ) = CallLogGroup(
        key = "row", lastCallId = 1, number = number.value, e164 = number.e164,
        displayName = null, photoUri = null, contactId = contactId,
        lastType = CallType.MISSED, lastDate = 0, durationSec = 0, count = 1,
        incomingCount = 0, outgoingCount = 0, missedCount = 1, rejectedCount = 0,
        totalDurationSec = 0, numbers = listOf(number.value),
        subscriptionLabel = null, subscriptionId = null, presentation = presentation
    )

    @Test
    fun `основной номер встаёт первым, остальные — в порядке книги`() {
        val merged = PrimaryNumber.merge(listOf(mobile, work, home.copy(primary = true)))
        assertEquals(listOf(home.e164, mobile.e164, work.e164), merged.map { it.e164 })
        assertTrue(merged.first().primary)
        assertEquals(1, merged.count { it.primary })
    }

    @Test
    fun `без основного порядок книги не меняется`() {
        assertEquals(listOf(mobile, work, home), PrimaryNumber.merge(listOf(mobile, work, home)))
    }

    @Test
    fun `повтор номера из второй записи книги не теряет флаг основного`() {
        // Контакт собран из двух записей: флаг стоит у копии, которая пришла второй
        val merged = PrimaryNumber.merge(listOf(mobile, work, mobile.copy(primary = true)))
        assertEquals(listOf(mobile.e164, work.e164), merged.map { it.e164 })
        assertTrue(merged.first().primary)
        assertEquals(mobile.value, merged.first().value)
    }

    @Test
    fun `два основных из разных записей — остаётся первый`() {
        val merged = PrimaryNumber.merge(listOf(mobile, work.copy(primary = true), home.copy(primary = true)))
        assertEquals(work.e164, merged.first().e164)
        assertEquals(1, merged.count { it.primary })
    }

    @Test
    fun `of — основной или null`() {
        assertNull(PrimaryNumber.of(contact(1, mobile, work)))
        assertNull(PrimaryNumber.of(null))
        assertEquals(work.e164, PrimaryNumber.of(contact(1, work.copy(primary = true), mobile))?.e164)
    }

    @Test
    fun `журнал звонит на основной, когда включено`() {
        val contacts = listOf(contact(7, mobile.copy(primary = true), work))
        // Пропущенный с рабочего — перезвон на основной (мобильный)
        assertEquals(mobile.value, PrimaryNumber.callNumber(row(work, 7), contacts, enabled = true))
    }

    @Test
    fun `выключено — номер строки, как раньше`() {
        val contacts = listOf(contact(7, mobile.copy(primary = true), work))
        assertEquals(work.value, PrimaryNumber.callNumber(row(work, 7), contacts, enabled = false))
    }

    @Test
    fun `нет основного, нет контакта или номер скрыт — номер строки`() {
        val noPrimary = listOf(contact(7, mobile, work))
        assertEquals(work.value, PrimaryNumber.callNumber(row(work, 7), noPrimary, enabled = true))
        val contacts = listOf(contact(7, mobile.copy(primary = true), work))
        assertEquals(work.value, PrimaryNumber.callNumber(row(work, null), contacts, enabled = true))
        assertEquals(work.value, PrimaryNumber.callNumber(row(work, 8), contacts, enabled = true))
        assertEquals(
            work.value,
            PrimaryNumber.callNumber(row(work, 7, NumberPresentation.RESTRICTED), contacts, enabled = true)
        )
    }

    /** 2.12.4: было — запись с добавочным пропадала рядом с тем же номером без него. */
    @Test
    fun `добавочный и другая страна — отдельные номера`() {
        val office = PhoneNumber("+7 495 123-45-67", "Рабочий", "+74951234567")
        val desk = PhoneNumber("+7 495 123-45-67,12", "Стол", "+74951234567")
        assertEquals(listOf(office, desk), PrimaryNumber.merge(listOf(office, desk)))
    }
}
