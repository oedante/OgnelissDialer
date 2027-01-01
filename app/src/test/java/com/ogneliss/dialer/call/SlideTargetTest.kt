package com.ogneliss.dialer.call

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

/** Сдвиг принадлежит вызову, для которого начат (2.12.4, ревью 06 и «Что исправить в реализации»). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h873dp-mdpi")
class SlideTargetTest {

    @get:Rule val rule = createComposeRule()
    private val log = mutableListOf<String>()
    private var id by mutableLongStateOf(1L)

    private fun knob(hint: Int, block: TouchInjectionScope.() -> Unit) = rule.onNode(
        hasContentDescription(ApplicationProvider.getApplicationContext<android.content.Context>().getString(hint))
    ).performTouchInput(block)

    private fun TouchInjectionScope.drag(by: Offset) = repeat(10) { moveBy(by / 10f) }

    private fun answer() = rule.setContent {
        OgnelissDialerTheme {
            val shown = id
            Box(Modifier.width(360.dp)) {
                SlideToAnswer(onAnswer = { log += "ответ $shown" }, onDecline = { log += "отказ $shown" }, callId = shown)
            }
        }
    }

    @Test
    fun `вызов сменился под пальцем — жест отменён, новый жест — новому вызову`() {
        rule.mainClock.autoAdvance = false
        answer()
        rule.mainClock.advanceTimeBy(100)
        knob(R.string.incall_slide_hint) { down(center); drag(Offset(160f, 0f)) }
        // runOnIdle — чтобы смена линии дошла до экрана раньше следующего касания
        rule.runOnIdle { id = 2L }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(100)
        knob(R.string.incall_slide_hint) { up() }
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList<String>(), log)

        knob(R.string.incall_slide_hint) { down(center); drag(Offset(160f, 0f)); up() }
        rule.mainClock.advanceTimeBy(20)
        assertEquals("команда — на отпускании, не после движения ручки", listOf("ответ 2"), log)
    }

    @Test
    fun `система не приняла — ручка возвращается, и можно повторить`() {
        rule.mainClock.autoAdvance = false
        answer()
        rule.mainClock.advanceTimeBy(100)
        knob(R.string.incall_slide_hint) { down(center); drag(Offset(-160f, 0f)); up() }
        rule.mainClock.advanceTimeBy(RETRY_MS + 2_000)
        knob(R.string.incall_slide_hint) { down(center); drag(Offset(-160f, 0f)); up() }
        rule.mainClock.advanceTimeBy(20)
        assertEquals(listOf("отказ 1", "отказ 1"), log)
    }

    @Test
    fun `отбой сдвигом — не дотянули, затем другой линии`() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            OgnelissDialerTheme {
                val shown = id
                Box(Modifier.width(360.dp)) { SlideToHangup(onHangup = { log += "отбой $shown" }, callId = shown) }
            }
        }
        rule.mainClock.advanceTimeBy(100)
        knob(R.string.incall_slide_hangup_hint) { down(center); drag(Offset(120f, 0f)); up() }
        rule.mainClock.advanceTimeBy(1_000)
        // runOnIdle — чтобы смена линии дошла до экрана раньше следующего касания
        rule.runOnIdle { id = 2L }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(100)
        knob(R.string.incall_slide_hangup_hint) { down(center); drag(Offset(300f, 0f)); up() }
        rule.mainClock.advanceTimeBy(20)
        assertEquals(listOf("отбой 2"), log)
    }
}
