package com.ogneliss.dialer.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences

/**
 * РЕЖИМ ДЛЯ СЛАБОГО ЗРЕНИЯ (27.12.2026, просьба с форума: «зрение не очень, то, что есть,
 * мелковато»; владелец: «может, сделать спецрежим для людей с плохим зрением»).
 *
 * Крупный текст, имена, фото, кнопки и высокий контраст были и раньше — восемью пунктами
 * в трёх разделах, часть в «Расширенных». Тот, кому они нужны, мелкие пункты и не прочтёт.
 *
 * ── Как устроен ───────────────────────────────────────────────────────────
 * Не слой поверх настроек, а набор обычных: включили — нужные значения записаны, прежние
 * запомнены ([snapshot]); выключили — прежние возвращаются ([restore]). Поэтому каждый
 * ползунок в режиме работает как всегда: мало — можно крупнее, много — мельче.
 *
 * ── Чего режим не делает ──────────────────────────────────────────────────
 * • Не уменьшает: у кого уже крупнее, так и остаётся (везде — «не меньше»).
 * • Не удваивает системный шрифт: крупный в Android уже выбран — свой не прибавляется.
 * • Не меняет светлое на тёмное и обратно: высокий контраст светлый или тёмный вслед
 *   за телефоном, и тёмную тему у того, кто бережёт глаза от света, режим не тронет.
 */
object VisionMode {
    /** Итоговый размер текста, система × приложение: «Крупный» в Android. */
    const val TEXT = 1.3f
    /** Имена в списках — поверх [TEXT]. */
    const val NAMES = 1.2f
    /** Портреты избранных: на телефоне — по два в ряд. */
    const val FAVOURITES = 2f

    /** Всё, что меняет режим, — ровно это запоминается и возвращается. */
    private val STRINGS = listOf(PrefsKeys.THEME, PrefsKeys.UI_SCALE)
    private val FLOATS = listOf(PrefsKeys.FONT_SCALE, PrefsKeys.LIST_NAME_SCALE, PrefsKeys.FAVOURITE_PHOTO_SCALE)
    private val SWITCHES = listOf(
        SwitchSetting.LARGE_BUTTONS, SwitchSetting.BUTTON_LABELS, SwitchSetting.LIST_NAME_TWO_LINES
    ).map { it.prefKey }

    /** Включить: [systemFont] и [systemDark] — размер шрифта и тёмная тема самого телефона. */
    fun enable(p: MutablePreferences, systemFont: Float, systemDark: Boolean) {
        p[SwitchSetting.VISION_MODE.prefKey] = true
        // Уже включён — второй снимок запомнил бы крупное как «прежнее»
        if (p[PrefsKeys.VISION_MODE_BEFORE] != null) return
        p[PrefsKeys.VISION_MODE_BEFORE] = snapshot(p)

        val dark = when (ThemeMode.entries.firstOrNull { it.name == p[PrefsKeys.THEME] } ?: ThemeMode.SYSTEM) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK, ThemeMode.BLACK_AMOLED -> true
            ThemeMode.SYSTEM, ThemeMode.HIGH_CONTRAST -> systemDark
        }
        if (dark == systemDark) p[PrefsKeys.THEME] = ThemeMode.HIGH_CONTRAST.name

        raise(p, PrefsKeys.FONT_SCALE, FontScale.clamp(TEXT / systemFont.coerceAtLeast(FontScale.MIN)))
        raise(p, PrefsKeys.LIST_NAME_SCALE, NAMES)
        raise(p, PrefsKeys.FAVOURITE_PHOTO_SCALE, FAVOURITES)
        // Масштаб, уменьшенный вручную, спорил бы с крупным текстом
        if ((UiScale.from(p[PrefsKeys.UI_SCALE]).fixed ?: 1f) < 1f) p[PrefsKeys.UI_SCALE] = UiScale.DEFAULT.name
        SWITCHES.forEach { p[it] = true }
    }

    /** Выключить: каждое значение — каким было; не было вовсе — снова умолчание. */
    fun disable(p: MutablePreferences) {
        p[SwitchSetting.VISION_MODE.prefKey] = false
        p[PrefsKeys.VISION_MODE_BEFORE]?.let { restore(p, it) }
        p.remove(PrefsKeys.VISION_MODE_BEFORE)
    }

    /** Умолчание у всех трёх размеров — 1. */
    private fun raise(p: MutablePreferences, key: Preferences.Key<Float>, atLeast: Float) {
        p[key] = maxOf(atLeast, p[key] ?: 1f)
    }

    /** Прежние значения строками «ключ=значение»; нет строки — настройку не трогали. */
    private fun snapshot(p: Preferences): String =
        (STRINGS + FLOATS + SWITCHES).mapNotNull { key -> p[key]?.let { "${key.name}=$it" } }.joinToString("\n")

    private fun restore(p: MutablePreferences, saved: String) {
        val was = saved.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        STRINGS.forEach { put(p, it, was[it.name]) }
        FLOATS.forEach { put(p, it, was[it.name]?.toFloatOrNull()) }
        SWITCHES.forEach { put(p, it, was[it.name]?.toBooleanStrictOrNull()) }
    }

    private fun <T> put(p: MutablePreferences, key: Preferences.Key<T>, value: T?) {
        if (value == null) p.remove(key) else p[key] = value
    }
}
