package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * ПОИСК В РАЗДЕЛЕ — ОДНО СОСТОЯНИЕ НА ВСЕ СПИСКИ (2.11.14).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО БЫЛО
 * ══════════════════════════════════════════════════════════════════════════
 * «В контактах поиск иногда застревает и не пропадает» (автор, 26.12.2026). «Открыт» и сам
 * запрос хранились порознь: у контактов «открыт» переживал уход с экрана, а запрос — нет.
 * Вернулся из карточки или из другого раздела — на панели пустая строка поиска вместо
 * кнопок, и закрыть её можно было только стрелкой.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК ТЕПЕРЬ
 * ══════════════════════════════════════════════════════════════════════════
 * • Открыт и запрос сохраняются вместе: вернулся из карточки — те же результаты.
 * • Пустой поиск не восстанавливается: вернулся — на панели кнопки.
 * • Ушёл в другой раздел — поиск закрыт ([CloseSearchOnSectionChange]).
 * • Убрал клавиатуру, ничего не набрав, — поиск закрыт (PanelSearchRow).
 */
@Stable
internal class ListSearch(open: Boolean = false, query: String = "") {
    /** Строка поиска стоит на месте кнопок панели. */
    var open by mutableStateOf(open)
        private set
    var query by mutableStateOf(query)

    fun start() {
        open = true
    }

    fun close() {
        open = false
        query = ""
    }

    companion object {
        val Saver = listSaver<ListSearch, Any>(
            save = { listOf(it.open, it.query) },
            restore = { saved -> restored(saved[0] as Boolean, saved[1] as String) }
        )

        /** Пустой поиск при возврате на экран закрыт. */
        fun restored(open: Boolean, query: String) = ListSearch(open && query.isNotBlank(), query)
    }
}

@Composable
internal fun rememberListSearch(): ListSearch {
    val search = rememberSaveable(saver = ListSearch.Saver) { ListSearch() }
    CloseSearchOnSectionChange(search.open, search::close)
    return search
}

/** Который по счёту переход между разделами; даёт корень (RootScreen). */
internal val LocalSectionVisit = compositionLocalOf { 0 }

/**
 * Ушли в другой раздел — поиск прежнего закрывается (2.11.14). Карточка и беседа поверх
 * раздела — не переход: из них возвращаются к найденному.
 */
@Composable
internal fun CloseSearchOnSectionChange(searching: Boolean, close: () -> Unit) {
    val visit = LocalSectionVisit.current
    var seen by rememberSaveable { mutableIntStateOf(visit) }
    val isOpen by rememberUpdatedState(searching)
    val onClose by rememberUpdatedState(close)
    LaunchedEffect(visit) {
        if (seen == visit) return@LaunchedEffect
        seen = visit
        if (isOpen) onClose()
    }
}
