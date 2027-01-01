package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Клавиша тонового набора (2.12.4, ревью 09): нажата и отпущена — ровно по разу, любым способом. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h873dp")
class KeyHoldTest {

    @get:Rule val rule = createComposeRule()
    private val log = mutableListOf<String>()

    private fun key(c: Char) = rule.onNode(
        hasContentDescription(
            ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.a11y_dial_key, c.toString())
        )
    )

    @Before
    fun setUp() = rule.setContent {
        Box(Modifier.width(360.dp).height(200.dp).verticalScroll(rememberScrollState())) {
            Dialpad(onDigit = {}, onLongDigit = {}, onKeyDown = { log += "+$it" }, onKeyUp = { log += "-$it" })
        }
    }

    @Test
    fun `короткое касание`() {
        key('5').performTouchInput { down(center); advanceEventTime(20); up() }
        rule.waitForIdle()
        assertEquals(listOf("+5", "-5"), log)
    }

    @Test
    fun `удержание дольше долгого нажатия — один тон до отпускания`() {
        key('5').performTouchInput { down(center); advanceEventTime(1500); move() }
        rule.waitForIdle()
        assertEquals(listOf("+5"), log)
        key('5').performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("+5", "-5"), log)
    }

    @Test
    fun `TalkBack нажимает без касания`() {
        key('5').performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(listOf("+5", "-5"), log)
        // И после касания тоже: отметка «пальцем» не залипает
        key('5').performTouchInput { down(center); advanceEventTime(20); up() }
        rule.waitForIdle()
        key('5').performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(listOf("+5", "-5", "+5", "-5", "+5", "-5"), log)
    }

    @Test
    fun `палец поехал прокручивать — клавиша не нажата`() {
        key('5').performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, -20f), delayMillis = 8) }
            up()
        }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), log)
    }
}
