package com.ogneliss.dialer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ogneliss.dialer.call.AmbientStyle
import com.ogneliss.dialer.call.isMalachiteCall
import com.ogneliss.dialer.settings.ThemePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Малахит» (2.12.4): читается на каждой поверхности и достаётся тем, кто тему не выбирал. */
class MalachiteTest {

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun atLeast(min: Double, name: String, ink: Color, on: Color) {
        val c = contrast(ink, on)
        assertTrue("$name: ${"%.2f".format(c)} при норме $min", c >= min)
    }

    private val schemes = mapOf("светлая" to Malachite.light, "тёмная" to Malachite.dark, "чёрная" to Malachite.black, "вызов" to Malachite.call)

    @Test
    fun `текст читается на всех поверхностях`() = schemes.forEach { (name, s) ->
        val backs = mapOf(
            "страница" to s.background, "строка" to s.surfaceContainerLow, "панель" to s.surfaceContainer,
            "окно" to s.surfaceContainerHigh, "кнопка" to s.surfaceContainerHighest, "клавиша" to s.surfaceContainerLowest
        )
        backs.forEach { (back, on) ->
            atLeast(4.5, "$name, текст — $back", s.onSurface, on)
            atLeast(4.5, "$name, пояснение — $back", s.onSurfaceVariant, on)
            atLeast(4.5, "$name, подсказка — $back", s.outline, on)
            atLeast(4.5, "$name, акцент — $back", s.primary, on)
            atLeast(4.5, "$name, ошибка — $back", s.error, on)
        }
    }

    @Test
    fun `подписи на заливках читаются`() = schemes.forEach { (name, s) -> pairs(s).forEach { (what, ink, on) -> atLeast(4.5, "$name, $what", ink, on) } }

    private fun pairs(s: ColorScheme) = listOf(
        Triple("кнопка", s.onPrimary, s.primary),
        Triple("выбранное", s.onPrimaryContainer, s.primaryContainer),
        Triple("выбранная строка", s.onSecondaryContainer, s.secondaryContainer),
        Triple("пояснение в выбранной строке", s.onSurfaceVariant, s.secondaryContainer),
        Triple("удачно", s.onTertiaryContainer, s.tertiaryContainer),
        Triple("ошибка", s.onErrorContainer, s.errorContainer),
        Triple("сообщение снизу", s.inverseOnSurface, s.inverseSurface),
        Triple("действие в сообщении", s.inversePrimary, s.inverseSurface)
    )

    @Test
    fun `звонок, метки SIM и шапка карточки`() {
        listOf(
            Triple("светлая", Malachite.lightSurfaces, Malachite.light),
            Triple("тёмная", Malachite.darkSurfaces, Malachite.dark),
            Triple("чёрная", Malachite.blackSurfaces, Malachite.black)
        ).forEach { (name, s, scheme) ->
            atLeast(4.5, "$name, слово на «Позвонить»", Color.White, s.call)
            atLeast(4.5, "$name, трубка на карточке", s.callIcon, s.card)
            atLeast(4.5, "$name, центральная кнопка", s.onCenterButton, s.centerButton)
            atLeast(4.5, "$name, имя на шапке", scheme.onSurface, s.hero)
            atLeast(4.5, "$name, пояснение на шапке", scheme.onSurfaceVariant, s.hero)
            for (slot in 0..1) atLeast(4.5, "$name, SIM ${slot + 1}", s.simMarks!!.text(slot)!!, s.simMarks.fill(slot)!!)
        }
    }

    @Test
    fun `кнопки и плашка вызова читаются, имя - на самой светлой точке сцены`() {
        val t = MalachiteCallTones
        atLeast(4.5, "«Ответить»", t.onAnswer, t.answer)
        atLeast(4.5, "«Отклонить»", Color.White, t.decline)
        atLeast(4.5, "время разговора", t.onLive, t.live)
        atLeast(4.5, "состояние", Malachite.call.onSurface, t.idle)
        listOf(t.pageTop, t.pageBottom, t.glow, t.side).forEach { back ->
            atLeast(4.5, "имя на сцене", Malachite.call.onSurface, back)
            atLeast(4.5, "оператор на сцене", Malachite.call.onSurfaceVariant, back)
        }
    }

    @Test
    fun `буквы на портретах читаются`() = ('а'..'я').forEach {
        val look = AvatarPalette.pastel("$it")
        atLeast(4.5, "портрет «$it»", look.ink, look.to)
    }

    @Test
    fun `кто тему не выбирал, получает Малахит, остальные - своё`() {
        assertEquals(ThemePreset.MALACHITE, ThemePreset.from(null))
        // Свой акцент подбирали к «Классике»
        assertEquals(ThemePreset.CLASSIC, ThemePreset.from(null, ownAccent = true))
        ThemePreset.entries.forEach { assertEquals(it, ThemePreset.from(it.name, ownAccent = true)) }
    }

    @Test
    fun `фон вызова - по теме, обои и контраст главнее`() {
        assertEquals(AmbientStyle.MALACHITE, AmbientStyle.defaultFor(ThemePreset.MALACHITE, fromWallpaper = false))
        assertEquals(AmbientStyle.THEME, AmbientStyle.defaultFor(ThemePreset.MALACHITE, fromWallpaper = true))
        assertEquals(AmbientStyle.THEME, AmbientStyle.defaultFor(ThemePreset.SKY, fromWallpaper = false))
        assertTrue(isMalachiteCall(AmbientStyle.MALACHITE, callAnimation = true, highContrast = false))
        assertFalse(isMalachiteCall(AmbientStyle.MALACHITE, callAnimation = true, highContrast = true))
        assertFalse(isMalachiteCall(AmbientStyle.MALACHITE, callAnimation = false, highContrast = false))
        assertFalse(isMalachiteCall(AmbientStyle.THEME, callAnimation = true, highContrast = false))
    }

    @Test
    fun `свой акцент меняет акцент, а не страницы`() {
        val own = ThemePresets.scheme(Malachite.light, ThemePreset.MALACHITE, dark = false, accent = 0xFF8E24AA.toInt())
        assertEquals(Malachite.light.background, own.background)
        assertEquals(Malachite.light.onSurface, own.onSurface)
        assertNotEquals(Malachite.light.primary, own.primary)
    }
}
