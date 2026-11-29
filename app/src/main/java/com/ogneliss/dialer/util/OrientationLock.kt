package com.ogneliss.dialer.util

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.core.content.edit

/**
 * «НЕ ПОВОРАЧИВАТЬ ЭКРАН» (2.9.16).
 *
 * Форум 4PDA, 28.11.2026, lir44: «сделайте, пожалуйста, отключение автоповорота
 * экрана… Я хочу, чтобы одно конкретное приложение содержало настройку не
 * поворачивать экран» — со снимком: экран вызова лёг набок, пока человек
 * говорил. Отключить автоповорот в системе — значит отключить его везде;
 * ему нужно только здесь. valer4ik123 там же: так сделано в «Тут Фон».
 *
 * ── Как устроено ───────────────────────────────────────────────────────────
 * Включено — каждое окно приложения с интерфейсом (главное, экран вызова,
 * псевдозвонок) просит у системы вертикальную ориентацию; выключено — «как
 * в системе» (UNSPECIFIED), как было всегда.
 *
 * Значение нужно ДО первого кадра: экран вызова должен сразу появиться
 * вертикальным, а не повернуться у человека на глазах. Поэтому переключатель
 * копирует себя сюда, в SharedPreferences (SwitchSetting.mirror), — как
 * копии для приёмника SMS: чтение синхронное, без ожидания DataStore.
 *
 * На больших экранах (планшет, раскрытая раскладушка) Android 16+ просьбу
 * приложения о повороте не выполняет — там решает система (targetSdk 37).
 */
object OrientationLock {

    private const val PREFS = "orientation_lock"
    private const val KEY_PORTRAIT = "portrait"

    /** Копия переключателя — пишет Prefs.set и сброс настроек (SwitchSetting.mirror). */
    fun put(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean(KEY_PORTRAIT, on) }
    }

    /** Включено ли; сбой чтения — «как в системе», как до 2.9.16. */
    fun isOn(context: Context): Boolean = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PORTRAIT, false)
    }.getOrDefault(false)

    /** Что просить у системы. */
    fun orientation(on: Boolean): Int =
        if (on) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    /**
     * Применить к окну. Просьба — только когда она другая: каждая смена у окна
     * без своей обработки поворота (MainActivity) пересоздаёт его.
     *
     * Lint предупреждает о закреплённой вертикали (SourceLockedOrientationActivity):
     * на больших экранах и в многооконном режиме это мешает. Здесь это выбор
     * человека, а не приложения, и на больших экранах система его не выполняет.
     */
    @SuppressLint("SourceLockedOrientationActivity")
    fun apply(activity: Activity, on: Boolean = isOn(activity)) {
        val wanted = orientation(on)
        if (activity.requestedOrientation != wanted) activity.requestedOrientation = wanted
    }
}
