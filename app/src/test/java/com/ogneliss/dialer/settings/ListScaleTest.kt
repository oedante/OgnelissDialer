package com.ogneliss.dialer.settings

import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.ui.settings.SettingKind
import com.ogneliss.dialer.ui.settings.SettingsCategory
import com.ogneliss.dialer.ui.settings.SettingsRegistry
import com.ogneliss.dialer.ui.theme.Appearance
import com.ogneliss.dialer.ui.theme.Dimens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * РАЗМЕР ИМЁН И ФОТО В СПИСКАХ, «ИЗБРАННЫЕ» В КОНТАКТАХ, ПРОПУЩЕННЫЕ ЖИРНЫМ (2.10.3; форум:
 * ismailoff1984, oleg_p, qwertuk). Не трогал настройки — всё как было.
 */
class ListScaleTest {

    private val defaults = SettingsState()

    @Test
    fun `по умолчанию — прежний вид`() {
        assertEquals(1f, defaults.listNameScale)
        assertEquals(1f, defaults.listPhotoScale)
        assertTrue(defaults[SwitchSetting.CONTACTS_FAVOURITES])
        val appearance = Appearance()
        assertEquals(1f, appearance.nameScale)
        assertEquals(Dimens.avatarSize, appearance.avatarSize)
    }

    @Test
    fun `фото — множителем поверх плотности и крупных кнопок`() {
        assertEquals(72f, Appearance(photoScale = 1.5f).avatarSize.value, DELTA)
        assertEquals(38.4f, Appearance(photoScale = 0.8f).avatarSize.value, DELTA)
        assertEquals(54f, Appearance(listDensity = ListDensity.COMPACT, photoScale = 1.5f).avatarSize.value, DELTA)
        assertEquals(96f, Appearance(largeButtons = true, photoScale = 1.6f).avatarSize.value, DELTA)
    }

    @Test
    fun `ползунки — в пределах размера шрифта, с шагом 0,1`() {
        assertEquals(FontScale.MAX, FontScale.clamp(3f))
        assertEquals(FontScale.MIN, FontScale.clamp(0.1f))
        assertEquals(1.3f, FontScale.clamp(1.27f))
        assertNotEquals(ListNameScale.KEY, ListPhotoScale.KEY)
    }

    @Test
    fun `фото избранных — без шагов, в своих пределах`() {
        assertEquals(1f, defaults.favouritePhotoScale)
        assertEquals(1f, Appearance().favouriteScale)
        assertEquals(FavouritePhotoScale.MAX, FavouritePhotoScale.clamp(9f))
        assertEquals(FavouritePhotoScale.MIN, FavouritePhotoScale.clamp(0.1f))
        assertEquals(1.33f, FavouritePhotoScale.clamp(1.3333f))
    }

    @Test
    fun `пункты на виду — в основных разделах`() {
        // Имена — в «Оформлении» рядом с «Размером шрифта», фото и «Избранные» — в «Контактах»,
        // пропущенные жирным — в «Журнале»: их ищут там, а не в «Расширенных»
        fun check(id: String, category: SettingsCategory) {
            val entry = SettingsRegistry.byId(id)
            assertEquals(id, category, entry?.category)
            assertFalse(id, entry!!.advanced)
        }
        check(ListNameScale.KEY, SettingsCategory.APPEARANCE)
        check(ListPhotoScale.KEY, SettingsCategory.CONTACTS)
        check("contacts_favourites", SettingsCategory.CONTACTS)
        check(FavouritePhotoScale.KEY, SettingsCategory.CONTACTS)
        // «Пропущенные — жирным» убрана в 2.10.9
        assertEquals(null, SettingsRegistry.byId("call_log_missed_bold"))
        assertEquals(ListNameScale.KEY, (SettingsRegistry.byId(ListNameScale.KEY)?.kind as SettingKind.Slider).key)
        assertEquals(ListPhotoScale.KEY, (SettingsRegistry.byId(ListPhotoScale.KEY)?.kind as SettingKind.Slider).key)
    }

    private companion object {
        const val DELTA = 0.01f
    }
}
