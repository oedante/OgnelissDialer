package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.FakeCallScreen
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberCategory
import com.ogneliss.dialer.data.NumberInfo
import com.ogneliss.dialer.data.NumberNote
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout
import com.ogneliss.dialer.ui.conversation.ConversationScreen
import com.ogneliss.dialer.ui.conversation.ConversationViewModel
import com.ogneliss.dialer.ui.conversation.GroupChatScreen
import com.ogneliss.dialer.ui.conversation.GroupChatViewModel
import com.ogneliss.dialer.ui.screens.BlockListScreen
import com.ogneliss.dialer.ui.screens.MainDialerScreen
import com.ogneliss.dialer.ui.screens.SubscriberScreen
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * СНИМКИ ДЛЯ README НА GITHUB (27.12.2026, просьба владельца: «добавить скрины»).
 *
 * Восемь экранов на русском и на английском: build/gallery/readme_<язык>_<экран>.png.
 * Дальше — `python3 scripts/readme_shots.py`: уменьшает, скругляет углы и кладёт
 * в docs/readme/. Отдельно от ScreenGalleryTest: там люди и подписи подобраны
 * под проверку вёрстки (не отправлено, скрытый номер, рамка на фото), здесь —
 * обычный день обычного телефона.
 *
 * ЛЮДИ И НОМЕРА ВЫМЫШЛЕНЫ. Русские номера — из кодов и диапазонов, которых
 * в плане нумерации нет (935, 861 0хх-хх-хх); английские — 202 555-01xx, отведённые
 * для примеров. Вместо портрета — нарисованный пейзаж: настоящих лиц нет.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadmeShotsTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    @Test
    @Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
    fun `снимки для README — русский`() = shoot(russian)

    @Test
    @Config(sdk = [35], qualifiers = "en-w393dp-h873dp-xxhdpi")
    fun `снимки для README — английский`() = shoot(english)

    /** Всё, что зависит от языка снимка. people: имя, номер, номер на экране. */
    private class Cast(
        val lang: String,
        val people: List<Triple<String, String, String>>,
        val mobile: String,
        val job: Pair<String, String>,
        /** Незнакомый: номер, на экране, страна, регион, оператор (по плану нумерации — только Россия). */
        val stranger: NumberInfo,
        /** Незнакомый с заметкой. */
        val noted: NumberInfo,
        val note: String,
        val sims: Pair<String, String>,
        /** Набранные цифры и кто по ним находится: 25 — Ан…, Бо…; 36 — Em…, Do…. */
        val t9: String,
        val found: List<Int>,
        /** Заметка в карточке контакта. */
        val contactNote: String,
        val chat: List<Pair<Boolean, String>>,
        val groupName: String,
        val groupChat: List<Pair<Int, String>>,
        val blocked: List<Pair<String, String>>,
        val carrierLine: String?
    )

    private val russian = Cast(
        lang = "ru",
        people = listOf(
            Triple("Анна Смирнова", "+79350000001", "+7 935 000-00-01"),
            Triple("Борис Кузнецов", "+79350000002", "+7 935 000-00-02"),
            Triple("Валентина Попова", "+79350000003", "+7 935 000-00-03"),
            Triple("Григорий Васильев", "+79350000004", "+7 935 000-00-04"),
            Triple("Антон Новиков", "+79350000005", "+7 935 000-00-05")
        ),
        mobile = "Мобильный",
        job = "Мастерская «Клён»" to "столяр",
        stranger = NumberInfo("+78610123456", "+7 861 012-34-56", "Россия", "Краснодарский край", "Билайн", NumberCategory.ORGANIZATION),
        noted = NumberInfo("+79350000010", "+7 935 000-00-10", "Россия", "Краснодарский край", "МТС", NumberCategory.PERSONAL),
        note = "Сантехник, после 18:00",
        contactNote = "Полка готова к пятнице",
        sims = "Личная" to "Рабочая",
        t9 = "25",
        found = listOf(0, 1, 4),
        chat = listOf(
            false to "Привет! Заедешь сегодня за книгами?",
            true to "Привет! Да, после работы, около семи.",
            false to "Отлично. Код домофона: 4821.",
            true to "Понял, спасибо. Захвачу пирог.",
            false to "Тогда ставлю чайник!"
        ),
        groupName = "Поход",
        groupChat = listOf(
            0 to "Встречаемся в субботу в девять у вокзала.",
            1 to "Беру палатку и котелок.",
            -1 to "С меня карта и термос с чаем.",
            0 to "Погоду обещают хорошую, но дождевики захватите.",
            1 to "Договорились!"
        ),
        blocked = listOf("8800*" to "Рассылки", "+79350000099" to "Мошенники"),
        carrierLine = "Билайн · Краснодарский край"
    )

    private val english = Cast(
        lang = "en",
        people = listOf(
            Triple("Emma Carter", "+12025550101", "+1 202-555-0101"),
            Triple("Oliver Grant", "+12025550102", "+1 202-555-0102"),
            Triple("Lucy Palmer", "+12025550103", "+1 202-555-0103"),
            Triple("Dora Walsh", "+12025550104", "+1 202-555-0104"),
            Triple("Dominic Miller", "+12025550105", "+1 202-555-0105")
        ),
        mobile = "Mobile",
        job = "Maple Workshop" to "carpenter",
        stranger = NumberInfo("+12025550123", "+1 202-555-0123", null, null, null, NumberCategory.PERSONAL),
        noted = NumberInfo("+12025550110", "+1 202-555-0110", null, null, null, NumberCategory.PERSONAL),
        note = "Plumber, after 6 pm",
        contactNote = "The shelf is ready by Friday",
        sims = "Personal" to "Work",
        t9 = "36",
        found = listOf(0, 3, 4),
        chat = listOf(
            false to "Hi! Are you picking up the books today?",
            true to "Hi! Yes, after work, around seven.",
            false to "Great. The door code is 4821.",
            true to "Got it, thanks. I'll bring a pie.",
            false to "Then I'll put the kettle on!"
        ),
        groupName = "Hiking trip",
        groupChat = listOf(
            0 to "Let's meet on Saturday at nine, at the station.",
            1 to "I'll take the tent and the pot.",
            -1 to "I'll bring the map and a flask of tea.",
            0 to "The forecast is good, but pack a raincoat.",
            1 to "Deal!"
        ),
        blocked = listOf("+1202555019*" to "Telemarketing", "+12025550199" to "Scam"),
        carrierLine = null
    )

    /** Сегодня, 19:40 — вечер: вызовы дня уже в журнале, время на снимках не зависит от часа запуска. */
    private val now = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, 19); set(java.util.Calendar.MINUTE, 40)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun at(day: Int, hour: Int, minute: Int) = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        add(java.util.Calendar.DAY_OF_YEAR, -day)
        set(java.util.Calendar.HOUR_OF_DAY, hour); set(java.util.Calendar.MINUTE, minute)
    }.timeInMillis

    /** «Фото» контакта: рассвет в горах — нарисовано здесь же, ни чьих прав и ни чьего лица. */
    private fun landscape(): String {
        val side = 900
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(
            0f, 0f, 0f, side * 0.75f,
            intArrayOf(0xFF3D5A80.toInt(), 0xFF98A8C8.toInt(), 0xFFF4C095.toInt()), null, Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, side.toFloat(), side.toFloat(), p)
        p.shader = null
        p.color = 0xFFFFE8C2.toInt()
        c.drawCircle(side * 0.62f, side * 0.42f, side * 0.085f, p)
        fun ridge(color: Long, vararg y: Float) {
            val path = Path().apply {
                moveTo(0f, side.toFloat())
                y.forEachIndexed { i, v -> lineTo(side * i / (y.size - 1f), side * v) }
                lineTo(side.toFloat(), side.toFloat())
                close()
            }
            p.color = color.toInt()
            c.drawPath(path, p)
        }
        ridge(0xFF8D99B8, 0.60f, 0.46f, 0.55f, 0.40f, 0.54f, 0.49f, 0.58f)
        ridge(0xFF5F7396, 0.66f, 0.60f, 0.52f, 0.63f, 0.57f, 0.66f, 0.56f)
        ridge(0xFF34506F, 0.74f, 0.70f, 0.76f, 0.66f, 0.74f, 0.69f, 0.75f)
        ridge(0xFF1F3550, 0.86f, 0.82f, 0.88f, 0.84f, 0.80f, 0.87f, 0.83f)
        val f = File(out, "_readme_photo.png")
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        return "file://" + f.absolutePath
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

    /** Подставить состояние в приватное поле _state ViewModel, как в ScreenGalleryTest. */
    @Suppress("UNCHECKED_CAST")
    private fun <T> mutate(vm: Any, update: (T) -> T) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<T>
        flow.value = update(flow.value)
    }

    private fun show(mode: ThemeMode = ThemeMode.LIGHT, content: @Composable () -> Unit) {
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme(themeMode = mode) { ProvideWindowLayout(rule.activity) { content() } }
            }
        }
        settle()
    }

    private fun save(cast: Cast, name: String) {
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(out, "readme_${cast.lang}_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        // Экран убран до следующего: его ViewModel и шторки не мешают новому
        rule.activity.runOnUiThread { rule.activity.setContent { } }
        settle(200)
    }

    private fun shoot(cast: Cast) {
        rule.mainClock.autoAdvance = false
        val vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        // Подсказки первого запуска — не для снимка
        runBlocking {
            val prefs = Prefs(rule.activity.applicationContext)
            prefs.setSwipeHintDone()
            prefs.setHoldHintDone()
        }
        settle(1200)

        val sky = landscape()
        val contacts = cast.people.mapIndexed { i, (name, number, _) ->
            val withPhoto = i == 1
            Contact(
                i + 1L, "k$i", name, if (withPhoto) sky else null, i == 0,
                listOf(PhoneNumber(number, cast.mobile, number)),
                emails = if (withPhoto) listOf("workshop@example.com") else emptyList(),
                company = if (withPhoto) cast.job.first else "", jobTitle = if (withPhoto) cast.job.second else ""
            )
        }
        val sims = listOf(SimSlot(1, 0, cast.sims.first, null, null), SimSlot(2, 1, cast.sims.second, null, null))

        var id = 0L
        fun call(person: Int?, type: CallType, date: Long, count: Int = 1, sim: Int = 1, info: NumberInfo? = null): CallLogGroup {
            val who = person?.let { contacts[it] }
            val number = who?.let { cast.people[person].second } ?: info!!.e164
            id++
            val entry = CallLogEntry(id, number, number, who?.displayName, null, type, date, 194, sim.toString(), who?.id)
            return CallLogGroup(
                key = (who?.let { "contact:${it.id}" } ?: "number:$number") + "#$id", lastCallId = id, number = number, e164 = number,
                displayName = who?.displayName, photoUri = who?.photoUri, contactId = who?.id, lastType = type, lastDate = date,
                durationSec = 194, count = count,
                incomingCount = if (type == CallType.INCOMING) count else 0, outgoingCount = if (type == CallType.OUTGOING) count else 0,
                missedCount = if (type == CallType.MISSED) count else 0, rejectedCount = 0, totalDurationSec = 194L * count,
                numbers = listOf(number), subscriptionLabel = if (sim == 1) cast.sims.first else cast.sims.second,
                subscriptionId = sim.toString(), entries = listOf(entry)
            )
        }
        val log = listOf(
            call(0, CallType.INCOMING, at(0, 19, 5), count = 2),
            call(null, CallType.MISSED, at(0, 17, 48), info = cast.stranger),
            call(1, CallType.OUTGOING, at(0, 14, 20), sim = 2),
            call(null, CallType.OUTGOING, at(0, 11, 30), info = cast.noted),
            call(2, CallType.INCOMING, at(1, 20, 40)),
            call(3, CallType.OUTGOING, at(1, 16, 12), count = 3, sim = 2),
            call(4, CallType.MISSED, at(1, 10, 15)),
            call(1, CallType.INCOMING, at(3, 12, 0))
        )
        val notes = listOf(cast.noted.e164 to cast.note, cast.people[1].second to cast.contactNote)
            .associate { (number, text) -> number to NumberNote(number, text, emptyList(), updatedAt = now) }
        fun base() {
            mutate<UiState>(vm) {
                it.copy(
                    query = "", contacts = contacts, callLog = log, filteredLog = log, filteredContacts = emptyList(), loading = false,
                    hasContactsPermission = true, hasCallLogPermission = true, sims = sims,
                    numberInfo = listOf(cast.stranger, cast.noted).associateBy { n -> n.e164 },
                    notes = notes
                )
            }
            settle(300)
        }

        journal(cast, vm, ::base)
        dialpad(cast, vm, contacts, log, ::base)

        base()
        show { SubscriberScreen(groupKey = "contact:2", vm = vm, onOpenBlockLists = {}, onBack = {}) }
        save(cast, "3_contact")

        show {
            val (name, _, shown) = cast.people[1]
            FakeCallScreen(
                name = name, number = shown, photoUri = sky, ambientBackground = true, bareControls = true,
                onAnswer = {}, onHangUp = {}
            )
        }
        save(cast, "4_call")

        // Без роли SMS переписку ведёт другое приложение — экран показал бы предложение включить её
        val roles = rule.activity.getSystemService(android.app.role.RoleManager::class.java)
        org.robolectric.Shadows.shadowOf(roles).addHeldRole(android.app.role.RoleManager.ROLE_SMS)
        talk(cast, sims)
        group(cast, vm, sims)

        base()
        cast.blocked.forEach { (mask, label) -> vm.addRule(mask, RuleKind.BLOCK, label) }
        vm.addRule(cast.people[0].second, RuleKind.ALLOW, null)
        vm.addRule(cast.stranger.e164, RuleKind.BLOCK, null, time = RuleTime(22 * 60, 7 * 60))
        settle()
        show { BlockListScreen(vm = vm, onBack = {}) }
        save(cast, "7_rules")
        vm.removeRules(cast.blocked.map { it.first } + cast.people[0].second + cast.stranger.e164)

        base()
        show(ThemeMode.DARK) { Journal(vm) }
        save(cast, "8_dark")
    }

    @Composable
    private fun Journal(vm: DialerViewModel) = MainDialerScreen(
        vm = vm, prefilledNumber = null, onOpenContacts = {}, onOpenSettings = {}, onOpenFakeCallPicker = {},
        onOpenNotes = {}, onOpenReminders = {}, onOpenSubscriber = {}, onOpenBlockLists = {}
    )

    private fun journal(cast: Cast, vm: DialerViewModel, base: () -> Unit) {
        base()
        show { Journal(vm) }
        save(cast, "1_journal")
    }

    /** Набор: люди найдены по буквам на клавишах. */
    private fun dialpad(cast: Cast, vm: DialerViewModel, contacts: List<Contact>, log: List<CallLogGroup>, base: () -> Unit) {
        base()
        show { Journal(vm) }
        rule.onAllNodesWithContentDescription(rule.activity.getString(R.string.dialpad_show))[0].performClick()
        settle(500)
        mutate<UiState>(vm) {
            val found = cast.found.map { i -> contacts[i] }
            it.copy(query = cast.t9, filteredContacts = found, filteredLog = log.filter { g -> found.any { c -> c.id == g.contactId } })
        }
        settle(500)
        save(cast, "2_dialpad")
    }

    private fun message(id: Long, address: String, body: String, date: Long, outgoing: Boolean) = Message(
        id, false, 1, address, body, date, outgoing, if (outgoing) Message.Status.DELIVERED else Message.Status.RECEIVED, true, null
    )

    /** Беседа: SMS и звонки человека одной лентой. */
    private fun talk(cast: Cast, sims: List<SimSlot>) {
        show {
            ConversationScreen(
                onBack = {}, onOpenCard = {}, onCall = { _, _ -> }, threadActions = { _, _ -> }, infoPanel = { _ -> },
                numberInfo = { _, _ -> cast.carrierLine }
            )
        }
        val (name, number, shown) = cast.people[0]
        val state = ViewModelProvider(rule.activity)[ConversationViewModel::class.java]
        mutate<ConversationViewModel.UiState>(state) {
            it.copy(
                title = name, subtitle = shown, dialable = true,
                messages = cast.chat.mapIndexed { i, (mine, text) -> message(i + 1L, number, text, at(0, 17, 10 + i * 4), mine) },
                calls = listOf(
                    ConversationViewModel.CallEvent(1, CallType.OUTGOING, at(0, 12, 5), 194, 0, number),
                    ConversationViewModel.CallEvent(2, CallType.INCOMING, at(0, 19, 5), 72, 0, number)
                ),
                numbers = listOf(ConversationViewModel.PersonNumber(number, cast.mobile, smsPinKey(number), 2, true)),
                target = number, contactId = 1L, loading = false, isDefaultSms = true, sims = sims,
                subId = sims.first().subscriptionId, draft = "", parts = 1
            )
        }
        settle(600)
        save(cast, "5_talk")
    }

    /** Группа SMS: сообщения участников одной лентой. */
    private fun group(cast: Cast, vm: DialerViewModel, sims: List<SimSlot>) {
        show { GroupChatScreen(vm = vm, onBack = {}, onOpenConversation = {}, onCall = { _, _ -> }, onEdit = {}) }
        val members = listOf(cast.people[0].second, cast.people[1].second)
        val group = SmsGroup("readme", cast.groupName, members, color = 3, icon = 1, created = now)
        val state = ViewModelProvider(rule.activity)[GroupChatViewModel::class.java]
        // Сначала группа: экран перечитывает её ленту (здесь она пустая), затем — сообщения
        mutate<GroupChatViewModel.UiState>(state) { it.copy(group = group, loading = false, isDefaultSms = true) }
        settle(600)
        mutate<GroupChatViewModel.UiState>(state) {
            it.copy(
                group = group,
                messages = cast.groupChat.mapIndexed { i, (who, text) ->
                    message(i + 1L, members[maxOf(who, 0)], text, at(0, 18, 2 + i * 6), who < 0)
                },
                loading = false, isDefaultSms = true, to = members[0], sims = sims, subId = sims.first().subscriptionId
            )
        }
        settle(600)
        save(cast, "6_group")
    }
}
