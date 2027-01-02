package com.ogneliss.dialer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ogneliss.dialer.settings.SimFill

/**
 * ЦВЕТА SIM-КАРТ (2.1.0).
 *
 * Было: «▯1» и «▯2» одним серым — с двумя картами глазом их не различить,
 * пока не вчитаешься в цифру. Автор, 07.11.2026: «можно взять отдельные
 * цвета для разных SIM». Так же Ogneliss Mail красит ящики
 * (account_color_indicator): цвет — второй признак, цифра остаётся.
 *
 * Палитра — без зелёного (он только у звонка) и без синего акцента
 * (управление): фиолетовый у первой карты, янтарный у второй, бирюзовый
 * и розовый у третьей-четвёртой (редкие телефоны с тремя-четырьмя).
 * Тёмной теме — светлые варианты: контраст с фоном не ниже 4.5.
 *
 * 2.11.10 — СВОЙ ЦВЕТ КАРТЫ (SimFill, «Названия и цвета SIM-карт»). Выбран — пометки
 * этой карты им ([of], [container]) и заливка её кнопок вызова и SMS ([fill]).
 * Не выбран (AUTO) — всё как раньше: палитра по слоту, кнопки зелёные и цвета
 * оформления. Зелёный и синий здесь можно: человек выбирает их сам, знает, что
 * это его карта. У каждого оттенка два варианта: [fill] — насыщенный, под белый
 * текст (контраст 5.0–6.0 к белому), и мягкий для пометок в тёмной теме
 * (7.8–10.6 к фону #121212).
 */
object SimColors {
    private val light = listOf(Color(0xFF6E56CF), Color(0xFFB45309), Color(0xFF0E7490), Color(0xFFBE185D))
    private val dark = listOf(Color(0xFFB4A5F5), Color(0xFFF6B85C), Color(0xFF67D0E4), Color(0xFFF59AC4))

    /** Насыщенный вариант оттенка — заливка кнопок и пометки в светлой теме. */
    fun strong(fill: SimFill): Color? = when (fill) {
        SimFill.AUTO -> null
        SimFill.GREEN -> Color(0xFF2E7D32)
        SimFill.BLUE -> Color(0xFF1565C0)
        SimFill.VIOLET -> Color(0xFF6E56CF)
        SimFill.AMBER -> Color(0xFFB45309)
        SimFill.TEAL -> Color(0xFF0E7490)
        SimFill.PINK -> Color(0xFFBE185D)
        SimFill.RED -> Color(0xFFC62828)
        SimFill.GREY -> Color(0xFF546E7A)
    }

    /** Мягкий вариант — пометки карты в тёмной теме. */
    private fun soft(fill: SimFill): Color? = when (fill) {
        SimFill.AUTO -> null
        SimFill.GREEN -> Color(0xFF81C995)
        SimFill.BLUE -> Color(0xFF8AB4F8)
        SimFill.VIOLET -> Color(0xFFB4A5F5)
        SimFill.AMBER -> Color(0xFFF6B85C)
        SimFill.TEAL -> Color(0xFF67D0E4)
        SimFill.PINK -> Color(0xFFF59AC4)
        SimFill.RED -> Color(0xFFF28B82)
        SimFill.GREY -> Color(0xFFB0BEC5)
    }

    /** Цвет карты по слоту (0 — SIM 1): свой, если выбран, иначе палитра. */
    @Composable
    fun of(slotIndex: Int): Color {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        LocalSimFills.current[slotIndex]?.let { fill ->
            (if (isDark) soft(fill) else strong(fill))?.let { return it }
        }
        return autoOf(slotIndex)
    }

    /** Цвет слота без своего выбора — палитра (для кружка «Авто» в выборе цвета). */
    @Composable
    fun autoOf(slotIndex: Int): Color {
        OgnelissTheme.surfaces.simMarks?.text(slotIndex)?.let { return it }
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val palette = if (isDark) dark else light
        return palette[Math.floorMod(slotIndex, palette.size)]
    }

    /** Подложка плашки — тот же цвет, приглушённый. */
    @Composable
    fun container(slotIndex: Int): Color {
        if (slotIndex !in LocalSimFills.current) OgnelissTheme.surfaces.simMarks?.fill(slotIndex)?.let { return it }
        return of(slotIndex).copy(alpha = 0.14f)
    }

    /**
     * Заливка кнопок вызова и SMS этой карты (2.11.10): цвет выбран — насыщенный,
     * под белый текст, в обеих темах; не выбран — null, у кнопки прежний цвет.
     */
    @Composable
    fun fill(slotIndex: Int): Color? = LocalSimFills.current[slotIndex]?.let(::strong)
}

/**
 * Свои цвета карт (2.11.10): слот → SimFill, только выбранные. Задаётся в корне
 * экранов (RootScreen, InCallActivity) из настроек; где не задан — палитра по слоту.
 */
val LocalSimFills = staticCompositionLocalOf<Map<Int, SimFill>> { emptyMap() }
