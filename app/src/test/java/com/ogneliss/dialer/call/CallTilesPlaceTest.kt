package com.ogneliss.dialer.call

import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.gallery.TestCalls
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.SwitchSetting
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.util.ReflectionHelpers

/**
 * «МИКРОФОН», «ДИНАМИК» И «КЛАВИШИ» НЕ ПЕРЕЕЗЖАЮТ (2.12.4, проверка макета «Малахит»).
 *
 * Было: вторая линия сдвигала их на 14 dp, второй входящий и конференция — на 48. И ещё: команда,
 * появившаяся на месте другой, не достаётся касанию, нацеленному в прежнюю.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class CallTilesPlaceTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val log = mutableListOf<String>()
    private val caps = Call.Details.CAPABILITY_HOLD or Call.Details.CAPABILITY_SUPPORT_HOLD or Call.Details.CAPABILITY_MUTE
    private val merge = Call.Details.CAPABILITY_MERGE_CONFERENCE or Call.Details.CAPABILITY_SWAP_CONFERENCE
    private val ear = CallAudio(CallAudioState.ROUTE_EARPIECE, CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER, false)

    private fun line(id: String, number: String?, state: Int, caps: Int = this.caps, incoming: Boolean = false) =
        TestCalls.call(id, number, state, incoming = incoming, caps = caps, log = log)

    private fun talk() = line("разговор", A, Call.STATE_ACTIVE)
    private fun second() = line("второй", B, Call.STATE_RINGING, incoming = true)

    @After
    fun tearDown() {
        CallManager.calls.value.toList().forEach { CallManager.remove(it) }
        CallManager.updateAudio(null)
    }

    private fun settle(ms: Long = 800) {
        rule.mainClock.autoAdvance = false
        repeat((ms / 50).toInt()) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(5)
        }
    }

    private fun on(vararg calls: Call, audio: CallAudio = ear, block: () -> Unit) {
        calls.forEach { CallManager.add(it) }
        CallManager.updateAudio(audio)
        ActivityScenario.launch(InCallActivity::class.java).use {
            settle()
            block()
        }
        tearDown()
    }

    private fun place(text: Int): Rect =
        rule.onNodeWithText(context.getString(text), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** Верх подписей главного ряда — по нему видно и круг: он стоит над подписью. */
    private fun row(mic: Int = R.string.incall_mic) = listOf(mic, R.string.incall_speaker, R.string.incall_keypad).map { place(it).run { center.x to top } }

    private fun states() {
        val conference = TestCalls.call(
            "конференция", null, Call.STATE_ACTIVE, caps = caps, props = Call.Details.PROPERTY_CONFERENCE,
            children = listOf(line("п1", A, Call.STATE_ACTIVE), line("п2", B, Call.STATE_ACTIVE))
        )
        val rows = linkedMapOf<String, List<Pair<Float, Float>>>()
        on(line("гудки", A, Call.STATE_DIALING)) { rows["исходящий"] = row() }
        on(talk()) { rows["разговор"] = row() }
        on(talk(), audio = ear.copy(isMuted = true)) { rows["микрофон выключен"] = row(R.string.incall_mic_off) }
        on(talk(), second()) { rows["второй входящий"] = row() }
        on(talk(), line("ждёт", B, Call.STATE_HOLDING)) { rows["две линии"] = row() }
        on(line("разговор", A, Call.STATE_ACTIVE, caps or merge), line("ждёт", B, Call.STATE_HOLDING, caps or merge)) { rows["объединить"] = row() }
        on(conference) { rows["конференция"] = row() }
        val first = rows.values.first()
        rows.forEach { (state, places) ->
            places.zip(first).forEach { (a, b) ->
                assertTrue("$state: ряд сдвинулся — $a вместо $b", kotlin.math.abs(a.first - b.first) <= 1f && kotlin.math.abs(a.second - b.second) <= 1f)
            }
        }
    }

    @Test fun `ряд на месте — обычный телефон`() = states()

    @Test @Config(sdk = [35], qualifiers = "ru-w360dp-h640dp-xhdpi")
    fun `ряд на месте — короткий экран`() = states()

    @Test @Config(sdk = [35], qualifiers = "ru-w873dp-h393dp-land-xhdpi")
    fun `ряд на месте — боком`() = states()

    @Test
    fun `ряд на месте — отбой сдвигом`() {
        val prefs = Prefs(context)
        runBlocking { prefs.set(SwitchSetting.SLIDE_TO_HANGUP, true) }
        try { states() } finally { runBlocking { prefs.set(SwitchSetting.SLIDE_TO_HANGUP, false) } }
    }

    private fun down(at: Offset) { rule.onNode(isRoot()).performTouchInput { down(at) } }
    private fun up() { rule.onNode(isRoot()).performTouchInput { up() } }

    @Test
    fun `палец на «Удержать», а на её место встал второй входящий — ничего не случилось`() = on(talk()) {
        ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
        val hold = place(R.string.incall_hold).center
        down(hold)
        CallManager.add(second())
        settle()
        up()
        settle(200)
        assertEquals("начатое касание", emptyList<String>(), log)

        // Нацелился в «Удержать», а коснулся уже плашки — полсекунды она молчит
        val end = place(R.string.incall_waiting_end_answer).center
        down(end); up(); settle(200)
        assertEquals("плашка только что появилась", emptyList<String>(), log)

        ShadowSystemClock.advanceBy(Duration.ofMillis(600))
        down(end); up(); settle(200)
        assertEquals(listOf("disconnectCall разговор"), log)
    }

    @Test
    fun `«Объединить» ждёт сеть, а отказ сети сказан словами`() {
        val talk = line("разговор", A, Call.STATE_ACTIVE, caps or merge)
        on(talk, line("ждёт", B, Call.STATE_HOLDING, caps or merge)) {
            ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
            val at = place(R.string.incall_merge).center
            down(at); up(); settle(300)
            val sent = log.size
            assertTrue("команда ушла: $log", sent > 0)
            place(R.string.incall_merging)
            down(at); up(); settle(300)
            assertEquals("второй раз не просим", sent, log.size)

            val events = ReflectionHelpers.getField<Call.Callback>(CallManager, "callback")
            events.onConnectionEvent(talk, android.telecom.Connection.EVENT_CALL_MERGE_FAILED, null)
            settle(600)
            place(R.string.incall_merge_refused)
            place(R.string.incall_merge)
        }
    }

    private companion object {
        const val A = "+79001110001"
        const val B = "+79002220002"
    }
}
