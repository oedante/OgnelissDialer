package com.ogneliss.dialer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ogneliss.dialer.settings.SimFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Свои цвета SIM-карт (2.11.10): разбор у SimFill и SimColors. */
class SimColorsTest {

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `сохранённый цвет читается по имени, неизвестный — авто`() {
        SimFill.entries.forEach { assertEquals(it, SimFill.from(it.name)) }
        assertEquals(SimFill.AUTO, SimFill.from(null))
        assertEquals(SimFill.AUTO, SimFill.from("ORANGE"))
    }

    @Test
    fun `авто — без своей заливки, у кнопок прежний цвет`() {
        assertNull(SimColors.strong(SimFill.AUTO))
    }

    @Test
    fun `белый текст на заливке любого оттенка читается`() {
        SimFill.entries.filter { it != SimFill.AUTO }.forEach { fill ->
            val tone = SimColors.strong(fill)!!
            val ratio = contrast(Color.White, tone)
            assertTrue("$fill: $ratio", ratio >= 4.5)
        }
    }

    @Test
    fun `оттенки различаются`() {
        val tones = SimFill.entries.mapNotNull { SimColors.strong(it) }
        assertEquals(tones.size, tones.distinct().size)
    }
}
