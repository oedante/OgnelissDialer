package com.ogneliss.dialer.call

import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse

/** Трубка из круга принадлежит вызову, для которого её потянули (2.12.4, ревью 06 и повторная). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h873dp-mdpi")
class PullTargetTest {

    @get:Rule val rule = createComposeRule()
    private val log = mutableListOf<String>()
    private var id by mutableLongStateOf(1L)

    private fun text(res: Int) = ApplicationProvider.getApplicationContext<android.content.Context>().getString(res)

    private fun circle(label: Int, block: TouchInjectionScope.() -> Unit) =
        rule.onNode(hasContentDescription(text(label))).performTouchInput(block)

    private fun TouchInjectionScope.drag(by: Offset) = repeat(10) { moveBy(by / 10f) }

    private fun answer(swapped: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OgnelissDialerTheme {
                val shown = id
                Box(Modifier.width(360.dp)) {
                    AnswerControls(
                        onAnswer = { log += "ответ $shown" }, onDecline = { log += "отказ $shown" }, callId = shown,
                        slide = true, vertical = false, swapped = swapped
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(100)
    }

    /** Сначала — чтобы смена вызова дошла до экрана, потом часы: иначе она приходилась на середину жеста. */
    private fun settle(ms: Long = 1_000) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(ms)
        rule.waitForIdle()
    }

    @Test
    fun `вызов сменился под пальцем — жест отменён, новый жест — новому вызову`() {
        answer()
        circle(R.string.incall_answer) { down(center); drag(Offset(120f, 0f)) }
        // runOnIdle — чтобы смена линии дошла до экрана раньше следующего касания
        rule.runOnIdle { id = 2L }
        settle(100)
        circle(R.string.incall_answer) { up() }
        settle()
        assertEquals(emptyList<String>(), log)

        circle(R.string.incall_answer) { down(center); drag(Offset(120f, 0f)); up() }
        settle(50)
        assertEquals(listOf("ответ 2"), log)
    }

    /** Тянуть можно куда угодно; круг решает, что будет, а не направление. */
    @Test
    fun `направление не важно — важен круг`() {
        answer()
        listOf(Offset(0f, -120f), Offset(-120f, 0f), Offset(80f, 80f)).forEach {
            circle(R.string.incall_answer) { down(center); drag(it); up() }
            settle(RETRY_MS + 1_000)
        }
        circle(R.string.incall_decline) { down(center); drag(Offset(120f, 0f)); up() }
        settle(50)
        assertEquals(listOf("ответ 1", "ответ 1", "ответ 1", "отказ 1"), log)
    }

    @Test
    fun `не дотянули или вернули палец — ничего`() {
        answer()
        circle(R.string.incall_answer) { down(center); drag(Offset(50f, 0f)); up() }
        settle()
        circle(R.string.incall_answer) { down(center); drag(Offset(120f, 0f)); drag(Offset(-100f, 0f)); up() }
        settle()
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun `система не приняла — повторить можно, но не сразу`() {
        answer()
        circle(R.string.incall_decline) { down(center); drag(Offset(-120f, 0f)); up() }
        settle(500)
        circle(R.string.incall_decline) { down(center); drag(Offset(-120f, 0f)); up() }
        settle(500)
        assertEquals("второй раз подряд команда не уходит", listOf("отказ 1"), log)
        settle(RETRY_MS)
        circle(R.string.incall_decline) { down(center); drag(Offset(-120f, 0f)); up() }
        settle(50)
        assertEquals(listOf("отказ 1", "отказ 1"), log)
    }

    /** Коснулись и не потянули — человек ждал кнопку (2.12.4): меняется способ, сам вызов не тронут. */
    @Test
    fun `касание — показать кнопки, на один вызов и без команды`() {
        answer()
        rule.onNodeWithText(text(R.string.incall_show_buttons)).assertDoesNotExist()
        circle(R.string.incall_answer) { down(center); up() }
        settle()
        rule.onNodeWithText(text(R.string.incall_show_buttons)).performClick()
        settle()
        assertEquals(emptyList<String>(), log)
        rule.onNodeWithText(text(R.string.incall_answer)).performClick()
        settle(50)
        assertEquals(listOf("ответ 1"), log)

        rule.runOnIdle { id = 2L }
        settle()
        rule.onNode(hasContentDescription(text(R.string.incall_answer))).assertExists()
    }

    /** Круги и «Показать кнопки» стоят на месте: слова меняются, соседи — нет. */
    @Test
    fun `подсказка и «Показать кнопки» круги не двигают`() {
        answer()
        fun top() = rule.onNode(hasContentDescription(text(R.string.incall_answer))).getBoundsInRoot().top
        val rest = top()
        circle(R.string.incall_answer) { down(center); drag(Offset(120f, 0f)) }
        settle(100)
        assertEquals(rest, top())
        circle(R.string.incall_answer) { drag(Offset(-120f, 0f)); up() }
        settle()
        circle(R.string.incall_answer) { down(center); up() }
        settle()
        rule.onNodeWithText(text(R.string.incall_show_buttons)).assertExists()
        assertEquals(rest, top())
    }

    @Test
    fun `отбой — не дотянули, затем другой линии`() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OgnelissDialerTheme {
                val shown = id
                Box(Modifier.width(360.dp)) {
                    PullToHangup({ log += "отбой $shown" }, text(R.string.incall_hangup), shown, rememberPullState(shown))
                }
            }
        }
        settle(100)
        circle(R.string.incall_hangup) { down(center); drag(Offset(50f, 0f)); up() }
        settle()
        rule.runOnIdle { id = 2L }
        settle(100)
        circle(R.string.incall_hangup) { down(center); drag(Offset(0f, -120f)); up() }
        settle(50)
        assertEquals(listOf("отбой 2"), log)
    }

    @Test
    fun `вторая линия — отмена и завершение называют, кого`() {
        val seen = mutableListOf<String>()
        rule.setContent {
            OgnelissDialerTheme {
                seen += hangupLabel(HangupTarget("Борис"), dialing = true)
                seen += hangupLabel(HangupTarget("Борис"), dialing = false)
                seen += hangupLabel(HangupTarget("Конференция", conference = true), dialing = false)
            }
        }
        rule.waitForIdle()
        assertEquals(
            listOf(
                text(R.string.incall_cancel_who).format("Борис"), text(R.string.incall_hangup_who).format("Борис"),
                text(R.string.incall_hangup_conference)
            ),
            seen.take(3)
        )
    }

    /** Отбой молчит только после ответа на этот же вызов здесь — исходящий отменяется сразу. */
    @Test
    fun `второе касание «Ответить» — не отбой, остальное — сразу`() {
        assertTrue(CallScreenRules.isDoubleTap(sameCall = true, sinceAnswerMs = 200))
        assertFalse(CallScreenRules.isDoubleTap(sameCall = true, sinceAnswerMs = 600))
        assertFalse(CallScreenRules.isDoubleTap(sameCall = false, sinceAnswerMs = 200))
        assertFalse("ни разу не отвечали", CallManager.justAnswered(42L))
    }

    @Test
    fun `знак на заливке виден на любом цвете`() {
        assertEquals(androidx.compose.ui.graphics.Color.White, inkOn(com.ogneliss.dialer.ui.theme.DeclineRed))
        assertEquals(androidx.compose.ui.graphics.Color.White, inkOn(com.ogneliss.dialer.ui.theme.CallGreen))
        assertEquals(androidx.compose.ui.graphics.Color.Black, inkOn(androidx.compose.ui.graphics.Color(0xFFB9E6C9)))
    }
}
