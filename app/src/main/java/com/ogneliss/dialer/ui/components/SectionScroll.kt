package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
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
 * пока экран растворяется. [onEntry] — до того, как экран прочитает своё место.
 */
@Composable
internal fun rememberSectionEntry(onEntry: (Int) -> Unit = {}): Int {
    val entry = LocalSectionEntry.current
    return remember { entry.also(onEntry) }
}

/** Прокрутка и заход, к которому она относится: сохраняются одной записью. */
private class SectionList(var entry: Int, var state: LazyListState)

/**
 * Прокрутка списка раздела. Навигация возвращает разделу его сохранённое состояние
 * (SectionNavigator, restoreState) — и прокрутку вместе с ним; здесь она остаётся,
 * только если заход тот же, иначе список начинается с [index] и [offset].
 */
@Composable
internal fun rememberSectionListState(entry: Int = rememberSectionEntry(), index: Int = 0, offset: Int = 0): LazyListState {
    val list = rememberSaveable(
        saver = listSaver(
            save = { listOf(it.entry, it.state.firstVisibleItemIndex, it.state.firstVisibleItemScrollOffset) },
            restore = { SectionList(it[0], LazyListState(it[1], it[2])) }
        )
    ) { SectionList(entry, LazyListState(index, offset)) }
    return remember(list, entry) {
        if (list.entry != entry) {
            list.entry = entry
            list.state = LazyListState(index, offset)
        }
        list.state
    }
}
