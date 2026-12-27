package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable

/** Который по счёту заход в раздел; даёт корень (RootScreen, SectionNavigator.entry). */
internal val LocalSectionEntry = compositionLocalOf { 0 }

/**
 * МЕСТО В СПИСКЕ РАЗДЕЛА (27.12.2026, автор: «при переходе в журнал, SMS, контакты сохраняется
 * позиция, а не прокручивается к началу… Если вошёл внутрь (диалог, карточка, переписка),
 * позиция должна сохраняться»).
 *
 * • Другой раздел нижней панели — новый заход: список с начала, там самое свежее.
 * • Карточка, переписка, настройки поверх раздела — тот же заход: место прежнее.
 *
 * Номер захода запоминается при входе: в уходящем экране список не дёргается к началу,
 * пока экран растворяется.
 */
@Composable
internal fun rememberSectionEntry(): Int {
    val entry = LocalSectionEntry.current
    return remember { entry }
}

/**
 * Прокрутка списка раздела. Навигация возвращает разделу его сохранённое состояние
 * (SectionNavigator, restoreState) — и прокрутку вместе с ним. Рядом сохранён номер захода:
 * заход уже другой — список начинается с [index] и [offset].
 */
@Composable
internal fun rememberSectionListState(entry: Int = rememberSectionEntry(), index: Int = 0, offset: Int = 0): LazyListState {
    val state = rememberLazyListState(index, offset)
    val saved = rememberSaveable { mutableIntStateOf(entry) }
    if (saved.intValue != entry) {
        saved.intValue = entry
        // До первой раскладки: прежнее место на экране не мелькает
        state.requestScrollToItem(index, offset)
    }
    return state
}
