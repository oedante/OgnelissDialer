package com.ogneliss.dialer.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences

/**
 * ПЕРЕВОД ВСЕХ НА «МАЛАХИТ» — ОДИН РАЗ (2.12.4, решение владельца 02.01.2027).
 *
 * Было: «Малахит» доставался тем, кто тему не выбирал. Стало: при первом запуске после
 * обновления он у всех, и в приложении, и на экране вызова. Сохранённый выбор, который его
 * заслонял бы, стирается: цветовая тема, свой акцент, цвета обоев и фон вызова. Прежнее
 * человек возвращает в «Оформлении» и в «Экране вызова» — второй раз перенос не тронет.
 *
 * НЕ МЕНЯЮТСЯ: светлая, тёмная, чёрная и высокий контраст — это выбор для глаз; выключенный
 * живой фон вызова; свои картинки вызова; размеры, шрифт и скругление.
 *
 * Отметка [PrefsKeys.MALACHITE_MOVED] остаётся и после «Сбросить настройки» (PrefsKeys.DATA):
 * иначе тема, выбранная после сброса, слетела бы при следующем запуске.
 *
 * Механизм — как у SwipeSimMigration: до первого чтения, прежняя тема не мелькнёт.
 */
internal object MalachiteMigration : DataMigration<Preferences> {

    private val COVERS = listOf(
        PrefsKeys.THEME_PRESET, PrefsKeys.ACCENT_COLOR, PrefsKeys.CALL_AMBIENT_STYLE,
        SwitchSetting.DYNAMIC_COLOR.prefKey
    )

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData[PrefsKeys.MALACHITE_MOVED] != true

    override suspend fun migrate(currentData: Preferences): Preferences {
        val out = currentData.toMutablePreferences()
        COVERS.forEach { out.remove(it) }
        out[PrefsKeys.MALACHITE_MOVED] = true
        return out.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}
