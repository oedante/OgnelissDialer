package com.ogneliss.dialer.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.ogneliss.dialer.settings.ThemeMode

/**
 * КОНТРАСТ ИЗ НАСТРОЕК ANDROID (27.12.2026, проверка доступности).
 *
 * На Android 14 и новее человек выбирает контраст для всего телефона: «Обычный», «Средний»,
 * «Высокий». Приложение этого не слышало: «Высокий контраст» надо было включить ещё раз —
 * в «Теме». Теперь «Высокий» в системе включает ту же палитру сам, светлую или тёмную по
 * выбранной теме. «Средний» ничего не меняет: наш обычный текст и так не бледнее 4,5 : 1.
 *
 * С «Цветами системы» палитра остаётся из обоев: её контраст Android поднимает сам.
 */
internal object SystemContrast {
    /** Граница «Высокого»: Android отдаёт 0 — обычный, 0,5 — средний, 1 — высокий. */
    const val HIGH = 0.66f

    fun isHigh(contrast: Float): Boolean = contrast >= HIGH

    /** Высокий ли контраст: выбран в приложении — всегда, в системе — если цвета не из обоев. */
    fun applies(themeMode: ThemeMode, wallpaperColors: Boolean, systemHigh: Boolean): Boolean =
        themeMode == ThemeMode.HIGH_CONTRAST || (systemHigh && !wallpaperColors)

    fun systemHigh(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isHigh(contrastOf(context))

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun contrastOf(context: Context): Float =
        context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f
}

/** Цвета из обоев действуют только с Android 12. */
internal fun wallpaperColors(dynamicColor: Boolean): Boolean =
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Рисовать ли в высоком контрасте сейчас: по теме приложения и по настройке Android. */
@Composable
internal fun rememberHighContrast(themeMode: ThemeMode, dynamicColor: Boolean): Boolean =
    SystemContrast.applies(themeMode, wallpaperColors(dynamicColor), rememberSystemHighContrast())

@Composable
private fun rememberSystemHighContrast(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val context = LocalContext.current
    var high by remember(context) { mutableStateOf(SystemContrast.systemHigh(context)) }
    // Поменяли в настройках Android при открытом приложении — цвета меняются сразу
    DisposableEffect(context) {
        val manager = context.getSystemService(UiModeManager::class.java)
        val listener = UiModeManager.ContrastChangeListener { high = SystemContrast.isHigh(it) }
        manager?.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { manager?.removeContrastChangeListener(listener) }
    }
    return high
}
