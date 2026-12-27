package com.ogneliss.dialer.ui.theme

import com.ogneliss.dialer.settings.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Контраст из настроек Android 14+ (SystemContrast): 0 — обычный, 0,5 — средний, 1 — высокий. */
class SystemContrastTest {
    @Test
    fun `высоким считается только «Высокий»`() {
        assertFalse(SystemContrast.isHigh(-1f))
        assertFalse(SystemContrast.isHigh(0f))
        assertFalse(SystemContrast.isHigh(0.5f))
        assertTrue(SystemContrast.isHigh(1f))
    }

    @Test
    fun `системный включает палитру при любой теме, кроме цветов из обоев`() {
        assertTrue(SystemContrast.applies(ThemeMode.LIGHT, wallpaperColors = false, systemHigh = true))
        assertTrue(SystemContrast.applies(ThemeMode.DARK, wallpaperColors = false, systemHigh = true))
        assertFalse(SystemContrast.applies(ThemeMode.LIGHT, wallpaperColors = true, systemHigh = true))
        assertFalse(SystemContrast.applies(ThemeMode.LIGHT, wallpaperColors = false, systemHigh = false))
    }

    @Test
    fun `выбранный в приложении — главнее цветов из обоев`() {
        assertTrue(SystemContrast.applies(ThemeMode.HIGH_CONTRAST, wallpaperColors = true, systemHigh = false))
    }
}
