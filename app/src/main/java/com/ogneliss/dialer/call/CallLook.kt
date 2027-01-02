package com.ogneliss.dialer.call

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.ogneliss.dialer.settings.ThemeLook
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.settings.ThemePreset
import com.ogneliss.dialer.settings.UiScale
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.Malachite
import com.ogneliss.dialer.ui.theme.MalachiteCallTones
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme

/**
 * Цвета телефонных кнопок и плашки состояния экрана вызова (2.12.4). Было: CallGreen
 * и DeclineRed напрямую в девяти местах — на тёмном «Малахите» они тяжелы, а ответ и отбой
 * должны быть самыми заметными пятнами экрана.
 */
@Immutable
internal class CallInks(
    val answer: Color,
    private val onAnswer: Color,
    val decline: Color,
    /** Плашка со временем разговора. */
    val live: Color,
    val onLive: Color,
    /** Плашка остальных состояний; Unspecified — цвет темы. */
    val idle: Color = Color.Unspecified
) {
    /** Слово и знак на заливке [fill]: на мятной «Ответить» белое не читалось бы. */
    fun on(fill: Color): Color = if (fill == answer) onAnswer else Color.White

    companion object {
        val Classic = CallInks(
            answer = CallGreen, onAnswer = Color.White, decline = DeclineRed,
            live = CallGreen, onLive = Color.White
        )
        val Malachite = CallInks(
            answer = MalachiteCallTones.answer, onAnswer = MalachiteCallTones.onAnswer, decline = MalachiteCallTones.decline,
            live = MalachiteCallTones.live, onLive = MalachiteCallTones.onLive, idle = MalachiteCallTones.idle
        )
    }
}

internal val LocalCallInks = staticCompositionLocalOf { CallInks.Classic }

/** «Малахит» на экране вызова: выбран его фон, живой фон включён и не высокий контраст. */
internal fun isMalachiteCall(style: AmbientStyle, callAnimation: Boolean, highContrast: Boolean): Boolean =
    style == AmbientStyle.MALACHITE && callAnimation && !highContrast

/**
 * ТЕМА ЭКРАНА ВЫЗОВА (2.12.4) — общая у настоящего и пробного вызова.
 *
 * С фоном «Малахит» экран тёмный и днём, и ночью: светлые имя и кнопки лежат на тёмной
 * сцене. Со светлой темой приложения они были бы тёмными на тёмном, поэтому режим здесь свой.
 * С любым другим фоном — тема приложения, как раньше.
 */
@Composable
internal fun CallScreenTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    uiScale: UiScale,
    fontScale: Float,
    look: ThemeLook,
    malachite: Boolean,
    content: @Composable () -> Unit
) {
    if (!malachite) {
        OgnelissDialerTheme(themeMode, dynamicColor, uiScale, fontScale, look, content)
        return
    }
    OgnelissDialerTheme(
        ThemeMode.DARK, dynamicColor = false, uiScale = uiScale, fontScale = fontScale,
        look = look.copy(preset = ThemePreset.MALACHITE, accent = null)
    ) {
        MaterialTheme(Malachite.call, MaterialTheme.shapes, MaterialTheme.typography) {
            CompositionLocalProvider(LocalCallInks provides CallInks.Malachite, content = content)
        }
    }
}
