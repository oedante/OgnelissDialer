package com.ogneliss.dialer.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ogneliss.dialer.call.AmbientStyle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Один раз на «Малахит» переходят все; что человек выберет потом — его (2.12.4). */
class MalachiteMigrationTest {

    // Строками, а не из PrefsKeys: именно так значения лежат на телефонах
    private val preset = stringPreferencesKey("theme_preset")
    private val accent = intPreferencesKey("accent_color")
    private val ambient = stringPreferencesKey("call_ambient_style")
    private val wallpaper = booleanPreferencesKey("dynamic_color")
    private val mode = stringPreferencesKey("theme")
    private val animation = booleanPreferencesKey("call_animation")
    private val corners = stringPreferencesKey("corner_size")

    @Test
    fun `выбранные тема, акцент, обои и фон вызова уступают Малахиту`() = runTest {
        val before = mutablePreferencesOf(
            preset to "SKY", accent to 0xFF8E24AA.toInt(), ambient to "FLAME", wallpaper to true
        )
        assertTrue(MalachiteMigration.shouldMigrate(before))
        val after = MalachiteMigration.migrate(before)
        assertEquals(ThemePreset.MALACHITE, ThemePreset.from(after[preset], ownAccent = after[accent] != null))
        assertEquals(AmbientStyle.MALACHITE, AmbientStyle.from(after[ambient]))
        assertNull(after[accent])
        assertFalse(SwitchSetting.DYNAMIC_COLOR.read(after))
    }

    @Test
    fun `выбор для глаз и остальное оформление — как были`() = runTest {
        val after = MalachiteMigration.migrate(
            mutablePreferencesOf(preset to "CLASSIC", mode to "HIGH_CONTRAST", animation to false, corners to "LARGE")
        )
        assertEquals("HIGH_CONTRAST", after[mode])
        assertEquals(false, after[animation])
        assertEquals("LARGE", after[corners])
    }

    @Test
    fun `второй раз не повторяется — ни после выбора темы, ни после сброса настроек`() = runTest {
        val moved = MalachiteMigration.migrate(emptyPreferences())
        val chosen = moved.toMutablePreferences().apply { this[preset] = "OCEAN" }
        assertFalse(MalachiteMigration.shouldMigrate(chosen))
        // «Сбросить настройки» стирает всё, кроме PrefsKeys.DATA
        assertTrue(PrefsKeys.MALACHITE_MOVED.name in PrefsKeys.DATA)
    }
}
