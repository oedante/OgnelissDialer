package com.ogneliss.dialer.ui

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.AnswerControls
import com.ogneliss.dialer.settings.AnimationSpeed
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.MotionScale
import com.ogneliss.dialer.ui.components.setMotionContent
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** «Скорость анимаций» (2.12.4): одна настройка меняет длительность каждого движения. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w393dp-h873dp-mdpi")
class MotionSpeedTest {

    @get:Rule val rule = createComposeRule(MotionScale(ApplicationProvider.getApplicationContext()))

    @After
    fun back() {
        Motion.speed = AnimationSpeed.NORMAL
        MotionScale.installed = false
    }

    @Test
    fun `быстро короче, медленно длиннее, без анимаций — сразу`() {
        rule.mainClock.autoAdvance = false
        var run by mutableIntStateOf(0)
        val value = Animatable(0f)
        var done = false
        rule.setContent {
            LaunchedEffect(run) {
                if (run == 0) return@LaunchedEffect
                value.snapTo(0f)
                value.animateTo(1f, Motion.light())
                done = true
            }
        }
        val took = AnimationSpeed.entries.associateWith { speed ->
            Motion.speed = speed
            done = false
            rule.runOnUiThread { run++ }
            var ms = 0
            while (!done && ms < 5_000) { rule.mainClock.advanceTimeBy(16); rule.waitForIdle(); ms += 16 }
            ms
        }
        assertTrue("$took", took.getValue(AnimationSpeed.OFF) <= 64)
        assertEquals("$took", 450.0, took.getValue(AnimationSpeed.FAST).toDouble(), 64.0)
        assertEquals("$took", 750.0, took.getValue(AnimationSpeed.NORMAL).toDouble(), 64.0)
        assertEquals("$took", 1275.0, took.getValue(AnimationSpeed.SLOW).toDouble(), 64.0)
    }

    @Test
    fun `без анимаций бесконечного движения нет`() {
        Motion.speed = AnimationSpeed.OFF
        assertFalse(Motion.allowed)
    }

    /** Команда уходит на отпускании и движения не ждёт — на любой скорости. */
    @Test
    fun `ответ не зависит от скорости анимаций`() {
        rule.mainClock.autoAdvance = false
        var id by mutableIntStateOf(0)
        val log = mutableListOf<Int>()
        rule.setContent {
            OgnelissDialerTheme {
                val shown = id
                Box(Modifier.width(360.dp)) {
                    AnswerControls({ log += shown }, {}, callId = shown.toLong(), slide = true, vertical = false, swapped = false)
                }
            }
        }
        val label = ApplicationProvider.getApplicationContext<android.content.Context>().getString(R.string.incall_answer)
        AnimationSpeed.entries.forEachIndexed { i, speed ->
            Motion.speed = speed
            rule.runOnUiThread { id = i }
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(100)
            rule.waitForIdle()
            rule.onNode(hasContentDescription(label)).performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(0f, -12f)) }
                up()
            }
            rule.mainClock.advanceTimeBy(20)
            rule.waitForIdle()
        }
        assertEquals(listOf(0, 1, 2, 3), log)
    }

    /**
     * Настоящая активность: экран живёт, и скорость до него доходит. Читается в самой композиции, а не
     * эффектом: эффекты запускает диспетчер кадров, один на процесс, и соседний тест, оборванный
     * посреди кадра, оставлял его занятым навсегда — полный прогон падал, а отдельный проходил.
     */
    @Test
    fun `в активности действует скорость из настроек`() {
        MotionScale.installed = true
        Motion.speed = AnimationSpeed.SLOW
        var scale: Float? = null
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        controller.create()
        controller.get().setMotionContent {
            scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
        }
        controller.start().resume().visible()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(AnimationSpeed.SLOW.scale, scale)
        controller.pause().stop().destroy()
    }
}
