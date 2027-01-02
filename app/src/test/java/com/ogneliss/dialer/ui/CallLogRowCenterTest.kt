package com.ogneliss.dialer.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.height
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.settings.SwipeTuning
import com.ogneliss.dialer.ui.components.CallLogCard
import com.ogneliss.dialer.ui.components.CallLogRowState
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Текст строки журнала — по середине, а строки с заметкой и без неё — одной высоты (письмо пользователя, 27.12.2026). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CallLogRowCenterTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun row(title: String, info: String?, note: String?) = CallLogRowState(
        key = title, number = "", e164 = "", contactId = null, title = title, noteLine = note,
        titleFromNote = false, formattedNumber = title, dateLabel = "12:20", infoLabel = info,
        infoIsWarning = false, photoUri = null, lastType = CallType.OUTGOING, count = 1,
        incomingCount = 0, outgoingCount = 1, missedCount = 0, hasMissed = false, simLabel = null,
        simSlotIndex = null, numbersCount = 1, accessibilityLabel = title, signature = title.hashCode(),
        group = CallLogGroup(
            key = title, lastCallId = 1, number = "", e164 = "", displayName = title, photoUri = null,
            contactId = null, lastType = CallType.OUTGOING, lastDate = 0, durationSec = 0, count = 1,
            incomingCount = 0, outgoingCount = 1, missedCount = 0, rejectedCount = 0,
            totalDurationSec = 0, numbers = emptyList(), subscriptionLabel = null, subscriptionId = null
        )
    )

    @Test
    fun `две строки текста стоят по середине записи`() {
        val rows = listOf(
            row("Анна", "Оператор А", null),
            row("Борис", "Оператор Б", "Заметка"),
            row("Вера", null, null)
        )
        rule.setContent {
            Column {
                rows.forEach { row ->
                    Box(Modifier.testTag(row.key)) {
                        CallLogCard(
                            row = row, searchQuery = "", selected = false, swipeKey = row.key,
                            swipeController = SwipeRevealController(), swipeTuning = SwipeTuning(),
                            startActions = emptyList(), endActions = emptyList(),
                            onDirectStart = null, onDirectEnd = null, onClick = {}, onLongClick = {}
                        )
                    }
                }
            }
        }
        fun card(name: String) = rule.onNodeWithTag(name).getUnclippedBoundsInRoot()
        fun text(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
        fun gaps(name: String, last: String) =
            (text(name).top - card(name).top).value to (card(name).bottom - text(last).bottom).value

        val (top, bottom) = gaps("Анна", "Оператор А")
        assertEquals("две строки", top, bottom, 1.5f)
        val (top3, bottom3) = gaps("Борис", "Оператор Б")
        assertEquals("три строки", top3, bottom3, 1.5f)
        // Сказать о номере нечего — под именем вид вызова (2.12.4)
        val (top1, bottom1) = gaps("Вера", "Исходящий")
        assertEquals("имя и вид вызова", top1, bottom1, 1.5f)
        assertEquals("строки одной высоты", card("Анна").height.value, card("Борис").height.value, 1.5f)
        assertEquals("строки одной высоты", card("Анна").height.value, card("Вера").height.value, 1.5f)
    }
}
