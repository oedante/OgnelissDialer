package com.ogneliss.dialer.fake

import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.config.ConfigurationRegistry
import org.robolectric.nativeruntime.DefaultNativeRuntimeLoader
import org.robolectric.pluginapi.TestEnvironmentLifecyclePlugin

/**
 * НАТИВНАЯ ЧАСТЬ ROBOLECTRIC — СРАЗУ, В ГЛАВНОМ ПОТОКЕ (2.9.36, CI: шесть
 * тестов BackPressTest и DialerViewModelJournalTest падали при каждом прогоне).
 *
 * ── Что ломалось ───────────────────────────────────────────────────────────
 * У каждой песочницы Robolectric (своя SDK, свой режим графики) своя копия
 * нативной части: SQLite, графика. Для SDK 35 Robolectric грузит её при
 * подготовке песочницы, для SDK 34 — лениво, при первом открытии базы.
 * А первое открытие у нас — в фоне: OgnelissApp.onCreate ставит задачи
 * WorkManager в Dispatchers.IO, и WorkManager открывает свою базу.
 *
 * Тест SDK 34 кончился быстро, его фоновый поток ещё грузит нативную часть,
 * а главный уже готовит песочницу SDK 35 для следующего класса. Обе в один
 * момент открывают jar со шрифтами как файловую систему —
 * FileSystemAlreadyExistsException. Песочница SDK 35 при этом считает себя
 * загруженной (флаг ставится до загрузки), и все её тесты дальше падают
 * с UnsatisfiedLinkError в SQLite. Какие классы окажутся рядом в одном
 * процессе, решает Gradle, поэтому сбой появился с новыми тестами 2.9.36,
 * хотя сами они ни при чём.
 *
 * ── Что делаем ─────────────────────────────────────────────────────────────
 * Грузим нативную часть в начале подготовки любой песочницы — в главном
 * потоке и до создания приложения, при тех же условиях, что Robolectric для
 * SDK 35 (графика или SQLite в режиме NATIVE). Тогда загрузки идут строго
 * по очереди, а фоновые потоки находят всё готовым. Повторный вызов в той же
 * песочнице ничего не делает.
 *
 * Подключается через META-INF/services (тестовые ресурсы).
 */
class NativeRuntimeUpFront : TestEnvironmentLifecyclePlugin {
    override fun onSetupApplicationState() {
        val graphics = ConfigurationRegistry.get(GraphicsMode.Mode::class.java)
        val sqlite = ConfigurationRegistry.get(SQLiteMode.Mode::class.java)
        if (graphics == GraphicsMode.Mode.NATIVE || sqlite == SQLiteMode.Mode.NATIVE) {
            DefaultNativeRuntimeLoader.injectAndLoad()
        }
    }
}
