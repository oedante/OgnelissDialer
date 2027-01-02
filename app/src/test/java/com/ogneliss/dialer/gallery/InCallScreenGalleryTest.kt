package com.ogneliss.dialer.gallery

import androidx.compose.ui.test.onAllNodesWithText
import com.ogneliss.dialer.call.CallBackgrounds
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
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
            // Часы телефона в тесте стоят: человек касается не в тот же миг, что кнопки появились (isStale)
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(1))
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
        shot("active_note", active(), audio = earpiece) {
            click(R.string.incall_note)
            settle()
            rule.onNodeWithText(context.getString(R.string.incall_note_hide), useUnmergedTree = true).fetchSemanticsNode()
        }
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

    /*
     * ДЛИННОЕ ИМЯ (2.12.4, проверка макета «Малахит»). Сначала уступает волна, потом отступы, потом
     * портрет; имя, номер и кнопки — целиком на любом телефоне.
     */
    private fun longName(tag: String) {
        val name = "Александра Константиновна Преображенская"
        val number = "+79001110001"
        fun check(shot: String, vararg calls: Call, text: Int) = shot("long_${tag}_$shot", *calls, audio = earpiece) {
            (listOf(name, "+7 900 111-00-01", context.getString(text))).forEach { part ->
                val nodes = rule.onAllNodesWithText(part, substring = true, useUnmergedTree = true).fetchSemanticsNodes()
                assertTrue("$tag, $shot: «$part» нет на экране", nodes.isNotEmpty())
                val best = nodes.maxOf { it.boundsInRoot.height / it.size.height }
                assertTrue("$tag, $shot: «$part» видно на ${(best * 100).toInt()} %", best > 0.99f)
            }
        }
        check("incoming", TestCalls.call("in", number, Call.STATE_RINGING, incoming = true, name = name), text = R.string.incall_answer)
        check("active", TestCalls.call("act", number, Call.STATE_ACTIVE, caps = holdCaps, name = name), text = R.string.incall_keypad)
        check("two_lines", TestCalls.call("act", number, Call.STATE_ACTIVE, caps = holdCaps, name = name), held(), text = R.string.incall_keypad)
    }

    @Test
    fun `длинное имя — обычный телефон`() = longName("phone")

    @Test
    @Config(sdk = [35], qualifiers = "ru-w360dp-h640dp-xhdpi")
    fun `длинное имя — короткий экран`() = longName("short")

    @Test
    @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xhdpi")
    fun `длинное имя — шрифт 150 процентов`() {
        RuntimeEnvironment.setFontScale(1.5f)
        longName("font150")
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
            /*
             * Таймер обрезался целиком (2.12.4): он, имя и тот, кто ждёт на удержании, — на виду, и с
             * включённым микрофоном, и с выключенным. «На виду» — каждая буква целиком: assertIsDisplayed
             * хватает и верхней половины.
             */
            fun whole(text: String) {
                val nodes = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes()
                assertTrue("$text: нет на экране", nodes.isNotEmpty())
                val best = nodes.maxOf { it.boundsInRoot.height / it.size.height }
                assertTrue("$text: видно ${(best * 100).toInt()} %", best > 0.99f)
            }
            shot("narrow_slide_active", active(), audio = earpiece) { whole("00:0"); whole("+7 900 111-00-01") }
            listOf("narrow_slide_two_lines" to earpiece, "narrow_slide_two_lines_muted" to earpiece.copy(isMuted = true)).forEach { (name, audio) ->
                shot(name, active(), held(), audio = audio) { whole("00:0"); whole("+7 900 222-00-02") }
            }
        }
    }

    /*
     * СВОИ КАРТИНКИ НА РАЗНЫХ ТЕЛЕФОНАХ (2.12.4, владелец: «проверь размещение на телефонах с разными
     * диагоналями и разрешениями»). Фон входящего — снимок стоя (человек в верхней половине), фон
     * исходящего — лёжа, картинки «без фото» и «неизвестный» — квадрат и прямоугольник.
     */
    private fun picture(kind: CallBackgrounds.Kind, w: Int, h: Int, sky: Int, ground: Int, coat: Int) {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), sky, ground, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        val head = minOf(w, h) * 0.14f
        val cy = h * 0.36f
        paint.color = coat
        canvas.drawOval(w / 2f - head * 2.2f, cy + head * 1.1f, w / 2f + head * 2.2f, h * 1.4f, paint)
        paint.color = 0xFFF1C9A5.toInt()
        canvas.drawCircle(w / 2f, cy, head, paint)
        paint.color = 0xFF30343A.toInt()
        canvas.drawCircle(w / 2f - head * 0.35f, cy, head * 0.1f, paint)
        canvas.drawCircle(w / 2f + head * 0.35f, cy, head * 0.1f, paint)
        canvas.drawRect(w / 2f - head * 0.35f, cy + head * 0.45f, w / 2f + head * 0.35f, cy + head * 0.52f, paint)
        // Рамка у самого края: видно, сколько срезано
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = minOf(w, h) * 0.02f
        paint.color = 0xFFFF3D00.toInt()
        canvas.drawRect(paint.strokeWidth, paint.strokeWidth, w - paint.strokeWidth, h - paint.strokeWidth, paint)
        val file = CallBackgrounds.file(context, kind)
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
    }

    private fun pictures(tag: String, calls: Boolean = true) {
        picture(CallBackgrounds.Kind.INCOMING, 1536, 2048, 0xFF9CC9F2.toInt(), 0xFF2B3A2E.toInt(), 0xFF7A2E4D.toInt())
        picture(CallBackgrounds.Kind.OUTGOING, 2048, 1152, 0xFF1B2440.toInt(), 0xFFE7C58A.toInt(), 0xFF2F6F5E.toInt())
        picture(CallBackgrounds.Kind.AVATAR_NO_PHOTO, 1024, 1024, 0xFFF7E3B0.toInt(), 0xFFE39A6B.toInt(), 0xFF35507A.toInt())
        picture(CallBackgrounds.Kind.AVATAR_UNKNOWN, 900, 1600, 0xFFB9B9C9.toInt(), 0xFF5A5A70.toInt(), 0xFF2A2A35.toInt())
        val prefs = Prefs(context)
        fun marks(bg: Long, avatar: Long) = kotlinx.coroutines.runBlocking {
            prefs.setCallBgIncoming(bg); prefs.setCallBgOutgoing(bg)
            prefs.setAvatarNoPhoto(avatar); prefs.setAvatarUnknown(avatar)
        }
        val out = TestCalls.call("out", "+74950000000", Call.STATE_DIALING)
        try {
            marks(bg = 1L, avatar = 0L)
            shot("pic_${tag}_in_bg", ringing())
            shot("pic_${tag}_out_bg", out, audio = earpiece)
            marks(bg = 1L, avatar = 1L)
            shot("pic_${tag}_in_unknown", ringing())
            shot("pic_${tag}_out_unknown", out, audio = earpiece)
            shot("pic_${tag}_talk", active(), audio = earpiece)
        } finally {
            marks(0L, 0L)
            CallBackgrounds.deleteAllBlocking(context)
        }
    }

    @Test @Config(sdk = [35], qualifiers = "ru-w320dp-h533dp-hdpi")
    fun `свои картинки — 4 дюйма, 480 на 800`() = pictures("a320x533")

    @Test @Config(sdk = [35], qualifiers = "ru-w360dp-h640dp-xhdpi")
    fun `свои картинки — 5 дюймов, 720 на 1280`() = pictures("b360x640")

    @Test @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi")
    fun `свои картинки — 6,5 дюйма, 1080 на 2400`() = pictures("c360x800")

    @Test @Config(sdk = [35], qualifiers = "ru-w412dp-h915dp-xxxhdpi")
    fun `свои картинки — 6,8 дюйма, 1440 на 3200`() = pictures("d412x915")

    @Test @Config(sdk = [35], qualifiers = "ru-w411dp-h960dp-xxhdpi")
    fun `свои картинки — 21 на 9`() = pictures("e411x960")

    @Test @Config(sdk = [35], qualifiers = "ru-w673dp-h841dp-xhdpi")
    fun `свои картинки — раскладушка`() = pictures("f673x841")

    @Test @Config(sdk = [35], qualifiers = "ru-w800dp-h1280dp-xhdpi")
    fun `свои картинки — планшет`() = pictures("g800x1280")

    @Test @Config(sdk = [35], qualifiers = "ru-w800dp-h360dp-land-xhdpi")
    fun `свои картинки — телефон боком`() = pictures("h800x360")

    /*
     * ЯЗЫКИ (2.12.4, TextFit). Подписи экрана вызова целы на всех четырёх языках, а кнопки стоят на
     * месте, когда подпись под ними меняется: «Микрофон» → «Микрофон выключен», «Динамик» включён,
     * вызов на удержании.
     */
    private fun languages(tag: String) {
        val fit = TextFit(context)
        val misfits = mutableListOf<String>()
        fun check(name: String, vararg calls: Call, audio: CallAudio? = null, action: () -> Unit = {}) =
            shot("${name}_$tag", *calls, audio = audio) {
                action()
                settle(300)
                fit.problems(rule).forEach { misfits += "$name: $it" }
            }
        check("incoming", ringing())
        // Гудки → разговор → удержание: микрофон, звук и клавиши там же
        val rows = mutableMapOf<String, Rect>()
        val holds = mutableMapOf<String, Float>()
        fun row(name: String, hold: Int = R.string.incall_hold) {
            fun at(text: Int) = rule.onNodeWithText(context.getString(text), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            rows[name] = at(R.string.incall_keypad)
            holds[name] = at(hold).center.x
        }
        check("outgoing", TestCalls.call("out", "+74950000000", Call.STATE_DIALING), audio = earpiece) { row("гудки") }
        check("holding", held("hold", "+79001110001"), audio = earpiece) { row("удержание", R.string.incall_unhold) }
        check("waiting", active(), ringing("wait", "+79002220002"), audio = earpiece)
        check(
            "waiting_no_hold",
            TestCalls.call("act", "+79001110001", Call.STATE_ACTIVE, caps = Call.Details.CAPABILITY_MUTE),
            ringing("wait", "+79002220002"), audio = earpiece
        )
        check("two_lines", active(), held(), audio = earpiece)
        check("ended", TestCalls.call("end", "+79001110001", Call.STATE_DISCONNECTED))
        check("active", active(), audio = earpiece) {
            row("разговор")
            val tiles = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
            fun places() = rule.onAllNodes(tiles).fetchSemanticsNodes().map { it.boundsInRoot } +
                rule.onNodeWithText(context.getString(R.string.incall_hangup), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val rest = places()
            assertTrue("$tag: кнопок разговора нет", rest.size > 2)
            listOf(
                earpiece.copy(isMuted = true), earpiece.copy(route = CallAudioState.ROUTE_SPEAKER),
                earpiece.copy(isMuted = true, route = CallAudioState.ROUTE_SPEAKER)
            ).forEach {
                CallManager.updateAudio(it)
                settle(600)
                assertEquals("$tag: кнопки сдвинулись при $it", rest, places())
                fit.problems(rule).forEach { p -> misfits += "active_toggled: $p" }
            }
        }
        withControls(AnswerMode.SLIDE, hangup = true) {
            check("pull_incoming", ringing())
            check("pull_outgoing", TestCalls.call("out", "+74950000000", Call.STATE_DIALING))
            check("pull_active", active(), audio = earpiece)
        }
        withControls(AnswerMode.SWIPE_VERTICAL) { check("swipe_incoming", ringing()) }
        assertEquals("$tag: ряд кнопок прыгает: $rows", 1, rows.values.toSet().size)
        assertTrue("$tag: «Удержать» переезжает: $holds", holds.values.max() - holds.values.min() <= 1f)
        assertTrue("Подписи не поместились ($tag):\n" + misfits.distinct().joinToString("\n"), misfits.isEmpty())
    }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xhdpi")
    fun `подписи вызова — русский`() = languages("ru")

    @Test
    @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xhdpi")
    fun `подписи вызова — английский`() = languages("en")

    @Test
    @Config(sdk = [35], qualifiers = "de-w360dp-h800dp-xhdpi")
    fun `подписи вызова — немецкий`() = languages("de")

    @Test
    @Config(sdk = [35], qualifiers = "fr-w360dp-h800dp-xhdpi")
    fun `подписи вызова — французский`() = languages("fr")

    @Test
    @Config(sdk = [35], qualifiers = "de-w360dp-h800dp-xhdpi")
    fun `подписи вызова — немецкий, шрифт 130 процентов`() {
        RuntimeEnvironment.setFontScale(1.3f)
        languages("de130")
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
        log: MutableList<String>? = null,
        /** Имя и фото из книги — их сообщает сама система (Android 11+). */
        name: String? = null,
        photo: Uri? = null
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
            0L, name,
            if (incoming) Call.Details.DIRECTION_INCOMING else Call.Details.DIRECTION_OUTGOING,
            0, photo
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
