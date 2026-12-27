package com.ogneliss.dialer.settings

import android.app.Application
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** РЕЖИМ ДЛЯ СЛАБОГО ЗРЕНИЯ (VisionMode): включить — крупно, выключить — ровно как было. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VisionModeTest {

    private fun MutablePreferences.on(font: Float = 1f, dark: Boolean = false) = apply { VisionMode.enable(this, font, dark) }
    private fun MutablePreferences.off() = apply { VisionMode.disable(this) }
    private fun theme(p: MutablePreferences) = p[PrefsKeys.THEME]

    @Test
    fun `включили — крупнее всё, что входит в режим`() {
        val p = mutablePreferencesOf().on()
        assertEquals(1.3f, p[PrefsKeys.FONT_SCALE])
        assertEquals(1.2f, p[PrefsKeys.LIST_NAME_SCALE])
        assertEquals(2f, p[PrefsKeys.FAVOURITE_PHOTO_SCALE])
        assertEquals(ThemeMode.HIGH_CONTRAST.name, theme(p))
        listOf(SwitchSetting.LARGE_BUTTONS, SwitchSetting.BUTTON_LABELS, SwitchSetting.LIST_NAME_TWO_LINES, SwitchSetting.VISION_MODE)
            .forEach { assertEquals(it.key, true, p[it.prefKey]) }
    }

    @Test
    fun `выключили — прежние значения, а нетронутое снова по умолчанию`() {
        val p = mutablePreferencesOf()
        p[PrefsKeys.THEME] = ThemeMode.LIGHT.name
        p[PrefsKeys.FONT_SCALE] = 1.1f
        p[PrefsKeys.UI_SCALE] = UiScale.entries.first { (it.fixed ?: 1f) < 1f }.name
        p[SwitchSetting.BUTTON_LABELS.prefKey] = false
        val before = p.toPreferences().asMap()

        p.on()
        assertEquals(1.3f, p[PrefsKeys.FONT_SCALE])
        assertEquals(UiScale.DEFAULT.name, p[PrefsKeys.UI_SCALE])
        p.off()
        assertEquals(before, p.asMap() - SwitchSetting.VISION_MODE.prefKey)
        assertEquals(false, p[SwitchSetting.VISION_MODE.prefKey])
        assertNull(p[PrefsKeys.VISION_MODE_BEFORE])
    }

    @Test
    fun `уже крупнее — не уменьшает, крупный шрифт телефона — не удваивает`() {
        val p = mutablePreferencesOf()
        p[PrefsKeys.FONT_SCALE] = 1.5f
        p[PrefsKeys.FAVOURITE_PHOTO_SCALE] = 2.4f
        p.on()
        assertEquals(1.5f, p[PrefsKeys.FONT_SCALE])
        assertEquals(2.4f, p[PrefsKeys.FAVOURITE_PHOTO_SCALE])
        assertEquals(1f, mutablePreferencesOf().on(font = 1.3f)[PrefsKeys.FONT_SCALE])
        assertEquals(1f, mutablePreferencesOf().on(font = 2f)[PrefsKeys.FONT_SCALE])
    }

    @Test
    fun `светлое не становится тёмным и обратно`() {
        fun p(mode: ThemeMode) = mutablePreferencesOf().also { it[PrefsKeys.THEME] = mode.name }
        // Тема приложения не та, что у телефона: высокий контраст пошёл бы за телефоном
        assertEquals(ThemeMode.DARK.name, theme(p(ThemeMode.DARK).on(dark = false)))
        assertEquals(ThemeMode.LIGHT.name, theme(p(ThemeMode.LIGHT).on(dark = true)))
        assertEquals(ThemeMode.HIGH_CONTRAST.name, theme(p(ThemeMode.DARK).on(dark = true)))
        assertEquals(ThemeMode.HIGH_CONTRAST.name, theme(p(ThemeMode.SYSTEM).on(dark = true)))
    }

    @Test
    fun `включили дважды — прежнее не потеряно`() {
        val p = mutablePreferencesOf()
        p[PrefsKeys.FONT_SCALE] = 0.9f
        p.on().on().off()
        assertEquals(0.9f, p[PrefsKeys.FONT_SCALE])
        assertNull(theme(p))
    }

    @Test
    fun `с экрана — одной записью, и потоки видят её`() = runBlocking {
        val prefs = Prefs(RuntimeEnvironment.getApplication())
        prefs.setVisionMode(true, systemFont = 1f, systemDark = false)
        assertTrue(prefs.flow(SwitchSetting.VISION_MODE).first())
        assertEquals(2f, prefs.favouritePhotoScale.first())
        prefs.setVisionMode(false, systemFont = 1f, systemDark = false)
        assertEquals(1f, prefs.favouritePhotoScale.first())
        prefs.resetAll(keepData = false)
    }
}
