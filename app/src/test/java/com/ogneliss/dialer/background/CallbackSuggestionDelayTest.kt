package com.ogneliss.dialer.background

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/**
 * Срок «Напомнить…» из предложения перезвонить (2.10.8) считается при
 * нажатии, а не при показе уведомления.
 */
class CallbackSuggestionDelayTest {

    private fun at(hour: Int, minute: Int): Calendar = Calendar.getInstance().apply {
        set(2026, Calendar.MARCH, 10, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test fun `вечером — от времени нажатия`() {
        // Предложение пришло в 18:50, нажали в 21:00 — завтра в 19:00, а не через 10 минут
        assertEquals(22 * 60L, CallbackSuggestion.minutesFor("EVENING", legacyMinutes = 10, now = at(21, 0)))
        assertEquals(10L, CallbackSuggestion.minutesFor("EVENING", legacyMinutes = 999, now = at(18, 50)))
    }

    @Test fun `через полчаса и два часа — как написано на кнопке`() {
        assertEquals(30L, CallbackSuggestion.minutesFor("IN_30_MIN", legacyMinutes = 999, now = at(12, 0)))
        assertEquals(120L, CallbackSuggestion.minutesFor("IN_2_HOURS", legacyMinutes = 999, now = at(12, 0)))
    }

    @Test fun `кнопка прежней версии — записанные минуты`() {
        assertEquals(45L, CallbackSuggestion.minutesFor(null, legacyMinutes = 45, now = at(12, 0)))
        assertEquals(45L, CallbackSuggestion.minutesFor("LATER", legacyMinutes = 45, now = at(12, 0)))
    }
}
