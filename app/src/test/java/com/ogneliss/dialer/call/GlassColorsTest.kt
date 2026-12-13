package com.ogneliss.dialer.call

import com.ogneliss.dialer.ui.theme.PhotoPalette
import com.ogneliss.dialer.ui.theme.ThemePresetMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «Стекло и свет» (2.10.5): цвета из обоев и такт колец вместе с вибрацией.
 * Разбор — GlassAmbient.kt.
 */
class GlassColorsTest {

    private fun c(hex: Long) = hex.toInt()

    private val lightTexts = intArrayOf(c(0xFF22252B), c(0xFF5B636E))
    private val darkTexts = intArrayOf(c(0xFFE2E4E9), c(0xFFC3C7CF))
    /** Обои: синий, бирюзовый, сиреневый — как палитры Material You. */
    private val wallpaper = listOf(c(0xFF3F6CB0), c(0xFF3E8C8A), c(0xFF8A6FB2))

    @Test
    fun `нет цветов обоев — акцент темы`() {
        val accent = c(0xFFE0612B)
        assertEquals(PhotoPalette.themeSwatches(accent), GlassColors.swatches(emptyList(), accent))
    }

    @Test
    fun `тон света — тон обоев`() {
        val tones = GlassColors.of(wallpaper, c(0xFFE0612B), dark = false, lightTexts, AmbientMood.INCOMING)
        val hue = ThemePresetMath.toHsl(tones.lights[0]).h
        val wallHue = ThemePresetMath.toHsl(wallpaper[0]).h
        assertTrue("тон $hue вместо $wallHue", kotlin.math.abs(hue - wallHue) < 6.0)
    }

    @Test
    fun `подписи читаются на странице и на каждом тоне — светлая и тёмная`() {
        listOf(false to lightTexts, true to darkTexts).forEach { (dark, texts) ->
            AmbientMood.entries.forEach { mood ->
                val tones = GlassColors.of(wallpaper, c(0xFFE0612B), dark, texts, mood)
                (tones.lights.toList() + tones.page).forEach { tone ->
                    texts.forEach { text ->
                        val k = ThemePresetMath.contrast(text, tone)
                        assertTrue("dark=$dark $mood: контраст $k", k >= ThemePresetMath.TARGET)
                    }
                }
            }
        }
    }

    @Test
    fun `удержание — почти серое`() {
        val tones = GlassColors.of(wallpaper, c(0xFFE0612B), dark = false, lightTexts, AmbientMood.HOLDING)
        tones.lights.forEach { assertTrue(ThemePresetMath.toHsl(it).s < 0.15) }
    }

    @Test
    fun `входящий — вспышка во время вибрации, тишина в паузе`() {
        val beat = GlassBeat.of(AmbientMood.INCOMING)!!
        assertEquals(GlassBeat.RING_PERIOD_S, beat.periodS, 0f)
        // Вибрация — первая секунда такта, пауза — вторая
        assertTrue(beat.envelope(0.3f) > 0.9f)
        assertTrue(beat.envelope(2.3f) > 0.9f)
        assertEquals(0f, beat.envelope(1.5f), 0f)
        assertEquals(0f, beat.envelope(3.5f), 0f)
    }

    @Test
    fun `входящий — кольцо рождается на каждом такте`() {
        val beat = GlassBeat.of(AmbientMood.INCOMING)!!
        val ages = mutableListOf<Float>()
        beat.rings(4.5f) { _, age, _ -> ages += age }
        // Рождены в 2 и 4 с; родившееся в 0 с уже растаяло (живёт 3,2 с)
        assertEquals(listOf(2.5f, 0.5f), ages)
    }

    @Test
    fun `разговор — вспышка в миг ответа, дальше тихо`() {
        val beat = GlassBeat.of(AmbientMood.ACTIVE)!!
        assertTrue(beat.envelope(0.3f) > 0.9f)
        assertTrue(beat.envelope(8.3f) < 0.35f)
    }

    @Test
    fun `удержание — без колец`() {
        assertNull(GlassBeat.of(AmbientMood.HOLDING))
    }
}
