package com.ogneliss.dialer.gallery

import org.robolectric.RuntimeEnvironment
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.AnswerMode
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.GatewayInfo
import android.telecom.PhoneAccountHandle
import android.telecom.StatusHints
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.AudioOutput
import com.ogneliss.dialer.call.CallAudio
import com.ogneliss.dialer.call.CallManager
import com.ogneliss.dialer.call.InCallActivity
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.io.File

/**
 * НАСТОЯЩИЙ ЭКРАН ВЫЗОВА В РАЗНЫХ СОСТОЯНИЯХ (2.9.19, техдолг, этап 5).
 *
 * Галерея (ScreenGalleryTest) рисует только псевдозвонок: InCallScreen ждёт
 * объекты Telecom, и в снимки он не попадал. Перед разбиением InCallActivity
 * на файлы нужен способ доказать, что ничего не сдвинулось: тест запускает
 * саму InCallActivity с вызовами в CallManager — входящий, исходящий,
 * разговор, удержание, вторая линия, конференция, завершение, панели —
 * и снимает окно (incall_<состояние>.png в build/gallery, шторка — _sheet). До и после
 * разбиения снимки сравниваются побайтно.
 *
 * Вызовы — настоящие android.telecom.Call без Telecom: скрытый конструктор
 * и поля через отражение (Robolectric исполняет код платформы как есть).
 * Время соединения — в будущем: таймер разговора показывает 00:00, снимок
 * не зависит от того, сколько шёл тест.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class InCallScreenGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createEmptyComposeRule()

    private val out = File("build/gallery").apply { mkdirs() }
    private val added = mutableListOf<Call>()
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After
    fun clearCalls() {
        added.forEach { CallManager.remove(it) }
        added.clear()
        CallManager.updateAudio(null)
    }

    private fun settle(ms: Long = 800) {
        rule.mainClock.autoAdvance = false
        var t = 0L
        while (t < ms) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(12)
            t += 50
        }
    }

    /*
     * Окно в состоянии [name]: вызовы [calls] — в CallManager до запуска (без них
     * экран закрывается сразу), потом [action] — нажатия; шторки поверх окна —
     * отдельными снимками _1, _2.
     */
    private fun shot(name: String, vararg calls: Call, audio: CallAudio? = null, action: () -> Unit = {}) {
        calls.forEach { CallManager.add(it); added += it }
        CallManager.updateAudio(audio)
        val scenario = ActivityScenario.launch(InCallActivity::class.java)
        try {
            settle()
            action()
            settle()
            assertTrue("$name: окно не собралось", rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty())
            save(rule.onAllNodes(isRoot())[0], "incall_$name.png")
            // Шторка — своё окно (диалог): снимок корня его не видит
            if (rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()) {
                save(rule.onNode(isDialog()), "incall_${name}_sheet.png")
            }
            // Меню — всплывающее окно (2.9.30: меню «куда идёт звук»)
            if (rule.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty()) {
                save(rule.onAllNodes(isPopup())[0], "incall_${name}_popup.png")
            }
        } finally {
            scenario.close()
            clearCalls()
        }
    }

    private fun save(node: SemanticsNodeInteraction, file: String) {
        val bitmap = node.captureToImage().asAndroidBitmap()
        try {
            File(out, file).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun click(textRes: Int) {
        rule.onNodeWithText(context.getString(textRes), useUnmergedTree = true).performClick()
    }

    /*
     * Плитка управления (ToggleTile): с 2.9.30 (этап 7, Б5) нажимается вся плитка — круг
     * и подпись, — поэтому касание прямо по подписи. Было: кнопкой был только круг, и тест
     * искал переключатель над подписью.
     */
    private fun tile(textRes: Int) {
        rule.onNodeWithText(context.getString(textRes), useUnmergedTree = true).performClick()
    }

    // Звук — своя модель с 2.10.0 (CallAudio): гарнитуры по именам, одна без имени — «Гарнитура»
    private val headset = CallAudio(
        route = CallAudioState.ROUTE_BLUETOOTH,
        supportedRouteMask = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER or CallAudioState.ROUTE_BLUETOOTH,
        isMuted = false,
        bluetooth = listOf(AudioOutput("car", "Автомобиль"), AudioOutput("buds", null)),
        activeBluetoothKey = "car"
    )
    private val earpiece = CallAudio(
        route = CallAudioState.ROUTE_EARPIECE,
        supportedRouteMask = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
        isMuted = false
    )
    private val holdCaps = Call.Details.CAPABILITY_HOLD or Call.Details.CAPABILITY_SUPPORT_HOLD or
        Call.Details.CAPABILITY_MUTE

    private fun ringing(id: String = "in", number: String? = "+79001110001") =
        TestCalls.call(id, number, Call.STATE_RINGING, incoming = true, caps = Call.Details.CAPABILITY_RESPOND_VIA_TEXT)
    private fun active(id: String = "act", number: String = "+79001110001") =
        TestCalls.call(id, number, Call.STATE_ACTIVE, caps = holdCaps)
    private fun held(id: String = "held", number: String = "+79002220002") =
        TestCalls.call(id, number, Call.STATE_HOLDING, caps = holdCaps)

    @Test
    fun `экран вызова — телефон`() {
        shot("incoming", ringing())
        shot("incoming_reply", ringing()) { click(R.string.quick_reply_action) }
        shot("outgoing", TestCalls.call("out", "+74950000000", Call.STATE_DIALING))
        shot("active", active(), audio = earpiece)
        shot("active_keypad", active(), audio = earpiece) { tile(R.string.incall_keypad) }
        shot("active_note", active(), audio = earpiece) { click(R.string.incall_note_add) }
        // 2.9.30 (этап 7, Б4): гарнитура — одна кнопка «куда идёт звук» с меню вместо «Динамик» + «Гарнитура»
        shot("audio_route", active(), audio = headset)
        // 2.10.0: на кнопке — имя гарнитуры, в которую идёт звук; в меню вторая без имени — «Гарнитура»
        shot("audio_route_menu", active(), audio = headset) {
            rule.onNodeWithText("Автомобиль", useUnmergedTree = true).performClick()
        }
        shot("holding", held("hold", "+79001110001"))
        shot("waiting", active(), ringing("wait", "+79002220002"), audio = earpiece)
        // 2.12.4: текущий удержать нельзя — зелёной кнопки нет, причина словами
        shot(
            "waiting_no_hold",
            TestCalls.call("act", "+79001110001", Call.STATE_ACTIVE, caps = Call.Details.CAPABILITY_MUTE),
            ringing("wait", "+79002220002"), audio = earpiece
        )
        // 2.12.4: перед разрывом — вопрос, кто отключится и кому ответим
        shot(
            "waiting_end_confirm",
            TestCalls.call("act", "+79001110001", Call.STATE_ACTIVE, caps = Call.Details.CAPABILITY_MUTE),
            ringing("wait", "+79002220002"), audio = earpiece
        ) { click(R.string.incall_waiting_end_answer) }
        shot("two_lines", active(), held(), audio = earpiece)
        shot(
            "conference",
            TestCalls.call(
                "conf", null, Call.STATE_ACTIVE, caps = holdCaps, props = Call.Details.PROPERTY_CONFERENCE,
                children = listOf(
                    TestCalls.call("p1", "+79001110001", Call.STATE_ACTIVE),
                    TestCalls.call("p2", "+79002220002", Call.STATE_ACTIVE)
                )
            ),
            audio = earpiece
        )
        // 2.12.4 (ревью 05): вызовы внутри конференции, второй линии нет — кнопки всё равно есть
        shot(
            "conference_single",
            TestCalls.call(
                "conf1", null, Call.STATE_ACTIVE, props = Call.Details.PROPERTY_CONFERENCE,
                caps = Call.Details.CAPABILITY_MERGE_CONFERENCE or Call.Details.CAPABILITY_SWAP_CONFERENCE
            ),
            audio = earpiece
        ) {
            rule.onNodeWithText(context.getString(R.string.incall_swap), useUnmergedTree = true).assertExists()
            rule.onNodeWithText(context.getString(R.string.incall_merge), useUnmergedTree = true).assertExists()
        }
        shot("second_dialing", active(), TestCalls.call("out2", "+79002220002", Call.STATE_DIALING), audio = earpiece)
        shot("ended", TestCalls.call("end", "+79001110001", Call.STATE_DISCONNECTED))
        shot("ending", TestCalls.call("bye", "+79001110001", Call.STATE_DISCONNECTING))
        shot("hidden_number", ringing("hid", null))
    }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w873dp-h393dp-land-xxhdpi")
    fun `экран вызова — телефон боком`() {
        shot("land_incoming", ringing())
        shot("land_active", active(), audio = earpiece)
        shot("land_active_keypad", active(), audio = earpiece) { tile(R.string.incall_keypad) }
    }

    /** Настройки «Управления вызовом» на время [block] (2.12.4). */
    private fun withControls(mode: AnswerMode, hangup: Boolean = false, block: () -> Unit) {
        val prefs = Prefs(context)
        kotlinx.coroutines.runBlocking { prefs.setAnswerMode(mode); prefs.set(SwitchSetting.SLIDE_TO_HANGUP, hangup) }
        try {
            block()
        } finally {
            kotlinx.coroutines.runBlocking { prefs.setAnswerMode(AnswerMode.TAP); prefs.set(SwitchSetting.SLIDE_TO_HANGUP, false) }
        }
    }

    @Test
    fun `экран вызова — сдвигом`() {
        withControls(AnswerMode.SLIDE, hangup = true) {
            shot("slide_incoming", ringing())
            shot("slide_active", active(), audio = earpiece)
            shot("slide_outgoing", TestCalls.call("out", "+74950000000", Call.STATE_DIALING))
        }
        withControls(AnswerMode.SWIPE_VERTICAL) { shot("swipe_incoming", ringing()) }
    }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w320dp-h640dp-xhdpi")
    fun `экран вызова — узкий и шрифт 200 процентов`() {
        RuntimeEnvironment.setFontScale(2f)
        shot("narrow_incoming", ringing())
        shot("narrow_active", active(), audio = earpiece)
        withControls(AnswerMode.SLIDE, hangup = true) {
            shot("narrow_slide_incoming", ringing())
            // Таймер обрезался целиком (2.12.4): он должен быть на виду и с одной линией, и с двумя
            val timer = { rule.onNodeWithText("00:0", substring = true, useUnmergedTree = true).assertIsDisplayed(); Unit }
            shot("narrow_slide_active", active(), audio = earpiece, action = timer)
            shot("narrow_slide_two_lines", active(), held(), audio = earpiece) {
                timer()
                // Кто ждёт на удержании — тоже на виду
                rule.onNodeWithText("+7 900 222-00-02", useUnmergedTree = true).assertIsDisplayed()
            }
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w873dp-h393dp-land-xxhdpi")
    fun `экран вызова — боком и сдвигом`() = withControls(AnswerMode.SLIDE, hangup = true) {
        shot("land_slide_incoming", ringing())
        shot("land_slide_active", active(), audio = earpiece)
    }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w673dp-h841dp-xhdpi")
    fun `экран вызова — планшет`() {
        shot("tablet_incoming", ringing())
        shot("tablet_two_lines", active(), held(), audio = earpiece)
    }
}

/**
 * Вызовы Telecom для тестов: скрытые конструкторы Call и Call.Details (API 35)
 * через отражение. Телефона и адаптера нет — нажимать «Ответить» у такого
 * вызова нельзя, только показывать.
 */
internal object TestCalls {

    private val int = Int::class.javaPrimitiveType!!
    private val long = Long::class.javaPrimitiveType!!

    private val callCtor = Call::class.java.getDeclaredConstructor(
        Class.forName("android.telecom.Phone"), String::class.java,
        Class.forName("android.telecom.InCallAdapter"), String::class.java, int
    ).apply { isAccessible = true }

    private val detailsCtor = Call.Details::class.java.getDeclaredConstructor(
        int, String::class.java, Uri::class.java, int, String::class.java, int,
        PhoneAccountHandle::class.java, int, int, DisconnectCause::class.java, long,
        GatewayInfo::class.java, int, StatusHints::class.java, Bundle::class.java, Bundle::class.java,
        long, String::class.java, int, int, Uri::class.java
    ).apply { isAccessible = true }

    /** Адаптер Telecom, который вместо связи с системой записывает, что и какому вызову велели (2.12.4). */
    private fun adapter(log: MutableList<String>): Any {
        val remote = Class.forName("com.android.internal.telecom.IInCallAdapter")
        val recorder = java.lang.reflect.Proxy.newProxyInstance(remote.classLoader, arrayOf(remote)) { _, method, args ->
            log += "${method.name} ${args?.firstOrNull()}"
            null
        }
        return Class.forName("android.telecom.InCallAdapter").getDeclaredConstructor(remote)
            .apply { isAccessible = true }.newInstance(recorder)
    }

    /** Время соединения в будущем: таймер показывает 00:00 (CallScreenRules.timer). */
    private val future = System.currentTimeMillis() + 86_400_000L

    fun call(
        id: String,
        number: String?,
        state: Int,
        incoming: Boolean = false,
        caps: Int = 0,
        props: Int = 0,
        children: List<Call> = emptyList(),
        /** Куда записать команды вызова («answerCall in»); null — нажимать нельзя. */
        log: MutableList<String>? = null
    ): Call {
        val call = callCtor.newInstance(null, id, log?.let(::adapter), "com.ogneliss.dialer", 35)
        val details = detailsCtor.newInstance(
            state, id,
            number?.let { Uri.fromParts("tel", it, null) },
            if (number == null) android.telecom.TelecomManager.PRESENTATION_RESTRICTED
            else android.telecom.TelecomManager.PRESENTATION_ALLOWED,
            null, android.telecom.TelecomManager.PRESENTATION_ALLOWED,
            null, caps, props,
            DisconnectCause(if (state == Call.STATE_DISCONNECTED) DisconnectCause.REMOTE else DisconnectCause.UNKNOWN),
            if (state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING) future else 0L,
            null, 0, null, Bundle(), Bundle(),
            0L, null,
            if (incoming) Call.Details.DIRECTION_INCOMING else Call.Details.DIRECTION_OUTGOING,
            0, null
        )
        ReflectionHelpers.setField(call, "mState", state)
        ReflectionHelpers.setField(call, "mDetails", details)
        if (children.isNotEmpty()) {
            ReflectionHelpers.getField<MutableList<Call>>(call, "mChildren").addAll(children)
            ReflectionHelpers.setField(call, "mChildrenCached", true)
        }
        return call
    }
}
