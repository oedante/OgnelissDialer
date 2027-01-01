package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ogneliss.dialer.ui.AppReturns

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
 * • Приложение свернули и вернулись (2.12.4, AppReturns) — с начала, даже если свернули
 *   на карточке или переписке, открытой из списка.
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
 * (SectionNavigator, restoreState) — и прокрутку вместе с ним. Рядом сохранён номер захода вместе
 * со счётом сворачиваний (AppReturns): стал другим — список с начала. Список, который остался
 * на экране, узнаёт об этом при возврате; закрытый карточкой — когда вернутся к нему.
 * [index], [offset] — место того же захода из модели экрана.
 */
@Composable
internal fun rememberSectionListState(entry: Int = rememberSectionEntry(), index: Int = 0, offset: Int = 0): LazyListState {
    val state = rememberLazyListState(index, offset)
    // Оба счёта только растут — сумма меняется с каждым из них
    val visit = entry + AppReturns.count
    val saved = rememberSaveable { mutableIntStateOf(visit) }
    if (saved.intValue != visit) {
        saved.intValue = visit
        // До первой раскладки: прежнее место на экране не мелькает
        state.requestScrollToItem(0)
    }
    return state
}

/**
 * НОВОЕ В НАЧАЛЕ СПИСКА — НА ВИДУ ИЛИ ОТМЕТКОЙ (2.12.4, владелец: «при прокрутке показывать, что
 * появилось новое»; отсчёт — с 1.5.8, обзор интерфейса, У4, был только в журнале).
 *
 * [newest] — время самой свежей строки списка.
 * • Список в самом начале — и остаётся в начале. Было: он держит на месте первую видимую строку, и первый
 *   за сегодня звонок вставал вместе со своей датой выше края экрана.
 * • Список прокручен — возвращает время, после которого всё — новое: сколько таких строк, считает экран
 *   и показывает «↑ N новых» (ScrollToTopPill). Нечего отмечать — Long.MAX_VALUE.
 *
 * По времени, а не по месту строки: повторный звонок того же человека поднимает его строку, а не
 * добавляет новую. [counting] = false — на экране не список, а выдача поиска или архив.
 */
@Composable
internal fun rememberSeenNewest(listState: LazyListState, newest: Long, counting: Boolean = true): Long {
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    // Сохраняемое: пока открыта переписка, приходят другие — их и надо отметить
    var seen by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(atTop, newest, counting) {
        if (counting && (atTop || seen == 0L) && newest > seen) seen = newest
    }
    val drawn = remember(listState) { longArrayOf(newest) }
    SideEffect {
        if (drawn[0] != newest) {
            drawn[0] = newest
            // До раскладки с новой строкой: место ещё прежнее
            val still = !listState.isScrollInProgress && listState.firstVisibleItemScrollOffset == 0
            if (still && listState.firstVisibleItemIndex == 0) listState.requestScrollToItem(0)
        }
    }
    return if (atTop || !counting || seen == 0L) Long.MAX_VALUE else seen
}
