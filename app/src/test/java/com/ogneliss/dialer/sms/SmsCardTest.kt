package com.ogneliss.dialer.sms

import com.ogneliss.dialer.sms.SmsCard.GONE
import com.ogneliss.dialer.sms.SmsCard.Pick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** С какой карты уйдёт SMS (2.12.4, ревью 08, сценарии T21 и T55). */
class SmsCardTest {

    private val two = listOf(1, 2)

    @Test
    fun `выбранная на месте — с неё`() = assertEquals(Pick.Use(2), SmsCard.pick(2, two, default = 1))

    @Test
    fun `выбранной нет — вопрос, даже если карта осталась одна`() {
        assertEquals(Pick.Ask, SmsCard.pick(2, listOf(1), default = 1))
        assertEquals(Pick.Ask, SmsCard.pick(GONE, listOf(1), default = 1))
    }

    @Test
    fun `не выбирали — карта SMS из настроек или единственная`() {
        assertEquals(Pick.Use(1), SmsCard.pick(null, two, default = 1))
        assertEquals(Pick.Use(7), SmsCard.pick(-1, listOf(7), default = null))
    }

    @Test
    fun `карт две, а выбора нет — вопрос, а не первая`() {
        assertEquals(Pick.Ask, SmsCard.pick(null, two, default = null))
        assertEquals("карта из настроек вынута", Pick.Ask, SmsCard.pick(null, two, default = 9))
    }

    @Test
    fun `карт не видно — решает система`() {
        assertEquals(Pick.Use(2), SmsCard.pick(2, emptyList(), default = null))
        assertEquals(Pick.Use(null), SmsCard.pick(GONE, emptyList(), default = null))
    }

    @Test
    fun `карта последнего сообщения`() {
        assertEquals(2, SmsCard.ofLast(2, two))
        assertEquals("вынута, остались две другие", GONE, SmsCard.ofLast(9, two))
        assertNull("переписка с прежнего телефона, карта одна", SmsCard.ofLast(9, listOf(1)))
        assertNull(SmsCard.ofLast(null, two))
    }
}
