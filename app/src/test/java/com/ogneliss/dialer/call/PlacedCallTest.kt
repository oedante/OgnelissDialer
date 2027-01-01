package com.ogneliss.dialer.call

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ДВОЙНОЕ КАСАНИЕ — ОДИН ЗВОНОК (2.12.4, PlacedCall). */
class PlacedCallTest {

    @Test
    fun `тот же номер сразу — повтор, позже или другой — нет`() {
        val placed = PlacedCall("112233", 1_000)
        assertTrue(placed.isRepeatedBy("112233", 1_300))
        assertFalse(placed.isRepeatedBy("445566", 1_300))
        assertFalse(placed.isRepeatedBy("112233", 1_000 + PlacedCall.WINDOW_MS))
    }
}
