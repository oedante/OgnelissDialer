package com.ogneliss.dialer.ui

import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.screens.isTargetClear
import com.ogneliss.dialer.ui.screens.routeSimLabel
import com.ogneliss.dialer.ui.screens.sameCardNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** На какой номер и с какой карты звонит карточка (2.12.4, CardTarget.kt). */
class CardTargetTest {

    @Test
    fun `из контактов с двумя номерами без основного — сначала спросить`() {
        assertFalse(isTargetClear(picked = false, numbers = 2, fromContacts = true, hasPrimary = false))
        assertTrue(isTargetClear(picked = true, numbers = 2, fromContacts = true, hasPrimary = false))
        assertTrue(isTargetClear(picked = false, numbers = 2, fromContacts = true, hasPrimary = true))
        // Из журнала — номер, с которого звонили
        assertTrue(isTargetClear(picked = false, numbers = 2, fromContacts = false, hasPrimary = false))
        assertTrue(isTargetClear(picked = false, numbers = 1, fromContacts = true, hasPrimary = false))
    }

    @Test
    fun `добавочный — другой номер, запись через 8 — тот же`() {
        assertTrue(sameCardNumber("+74951234715", "84951234715"))
        assertFalse(sameCardNumber("+74951234715", "+74951234715,12"))
        assertFalse(sameCardNumber("+74951234715", "+74991234715"))
    }

    @Test
    fun `карта — только когда она известна`() {
        val sims = listOf(SimSlot(1, 0, "SIM 1", null, "Beeline"), SimSlot(2, 1, "SIM 2", null, "MTS"))
        assertEquals("SIM 2 · Работа", routeSimLabel(SimRouter.Route.Card(1), sims, mapOf(1 to "Работа")))
        assertEquals("SIM 1", routeSimLabel(SimRouter.Route.Card(0), sims, emptyMap()))
        assertNull(routeSimLabel(SimRouter.Route.System, sims, emptyMap()))
        assertNull(routeSimLabel(SimRouter.Route.Ask(sims), sims, emptyMap()))
    }
}
