package com.ogneliss.dialer.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.ScrollToTopPill
import com.ogneliss.dialer.ui.components.rememberSectionListState
import com.ogneliss.dialer.ui.components.rememberSeenNewest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * СВЕРНУЛИ И ВЕРНУЛИСЬ (2.12.4, владелец): список раздела — с начала; что пришло, пока он прокручен, —
 * отметкой «↑ N новых»; наверху новое сразу на виду. Список — как в журнале и SMS: дата и строки дня,
 * самые свежие сверху.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi", application = android.app.Application::class)
class ListReturnTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<ComponentActivity>()

    private lateinit var list: LazyListState
    private var rows by mutableStateOf((60L downTo 1L).toList())
    private var covered by mutableStateOf(false)
    private var searching by mutableStateOf(false)

    private fun show() {
        rule.setContent {
            val screens = rememberSaveableStateHolder()
            if (covered) Text("карточка")
            else screens.SaveableStateProvider("list") {
                val state = rememberSectionListState().also { list = it }
                val seen = rememberSeenNewest(state, rows.maxOrNull() ?: 0L, counting = !searching)
                val fresh = remember(rows, seen) { rows.count { it > seen } }
                // День — каждые десять строк: новая строка может прийти вместе со своей датой
                val days = remember(rows) { rows.groupBy { (it - 1) / 10 } }
                Box {
                    LazyColumn(Modifier.height(300.dp), state) {
                        days.forEach { (day, own) ->
                            item(key = "day_$day") { Text("день $day") }
                            items(own, key = { it }) { Text("строка $it", Modifier.height(40.dp)) }
                        }
                    }
                    ScrollToTopPill(state, newCount = fresh)
                }
            }
        }
    }

    private fun scrollTo(index: Int) {
        rule.runOnIdle { runBlocking { list.scrollToItem(index) } }
        rule.runOnIdle { assertEquals(index, list.firstVisibleItemIndex) }
    }

    private fun place() = rule.runOnIdle { list.firstVisibleItemIndex }
    private fun minimize() = rule.runOnIdle { AppReturns.stopped(rotating = false, screenOn = true, callScreen = false) }
    private fun shown(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun `свернули и вернулись — с начала`() {
        show(); scrollTo(40)
        minimize()
        assertEquals(0, place())
    }

    @Test fun `свернули на карточке — список под ней тоже с начала`() {
        show(); scrollTo(40)
        rule.runOnIdle { covered = true }
        minimize()
        rule.runOnIdle { covered = false }
        assertEquals(0, place())
    }

    @Test fun `карточку открыли и закрыли — место прежнее`() {
        show(); scrollTo(40)
        rule.runOnIdle { covered = true }
        rule.runOnIdle { covered = false }
        assertEquals(40, place())
    }

    @Test fun `поворот, погасший экран, вызов и экран, открытый отсюда, — место прежнее`() {
        show(); scrollTo(40)
        rule.runOnIdle {
            AppReturns.stopped(rotating = true, screenOn = true, callScreen = false)
            AppReturns.stopped(rotating = false, screenOn = false, callScreen = false)
            AppReturns.stopped(rotating = false, screenOn = true, callScreen = true)
            AppReturns.opening()
            AppReturns.stopped(rotating = false, screenOn = true, callScreen = false)
            AppReturns.resumed()
        }
        assertEquals(40, place())
        // Следующее сворачивание — уже настоящее
        minimize()
        assertEquals(0, place())
    }

    @Test fun `наверху — первая строка нового дня сразу на виду`() {
        show()
        rule.runOnIdle { rows = listOf(61L) + rows }
        assertEquals(0, place())
        assertEquals(1, shown("строка 61"))
        assertEquals(0, shown("1 новое"))
    }

    @Test fun `прокручен — место прежнее, сверху отметка о новых`() {
        show(); scrollTo(40)
        assertEquals(0, shown("2 новых"))
        rule.runOnIdle { rows = listOf(62L, 61L) + rows }
        // Две строки и дата нового дня встали выше: на экране то же самое
        assertEquals(43, place())
        assertEquals(1, shown("2 новых"))
        scrollTo(0)
        assertEquals(0, shown("2 новых"))
    }

    @Test fun `новые пришли, пока открыта карточка, — отметка при возврате`() {
        show(); scrollTo(40)
        rule.runOnIdle { covered = true }
        rule.runOnIdle { rows = listOf(61L) + rows }
        rule.runOnIdle { covered = false }
        assertEquals(1, shown("1 новое"))
    }

    @Test fun `при поиске отметки нет`() {
        show(); scrollTo(40)
        rule.runOnIdle { searching = true }
        rule.runOnIdle { rows = listOf(61L) + rows }
        assertEquals(0, shown("1 новое"))
    }
}
