package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberCategory
import com.ogneliss.dialer.data.NumberInfo
import com.ogneliss.dialer.data.NumberNote
import com.ogneliss.dialer.data.NumberPresentation
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.data.SpamMark
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.screens.MainDialerScreen
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.ui.conversation.MessagesViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * ЖУРНАЛ (MainDialerScreen) В РАЗНЫХ СОСТОЯНИЯХ (2.9.21, техдолг, этап 5в).
 *
 * Перед разбиением MainDialerScreen (функция на 2370 строк) нужен способ доказать, что
 * ничего не сдвинулось: тест рисует журнал со звонками всех видов (контакты, незнакомые
 * номера с оператором и заметкой, «мошенники», скрытый номер, две SIM), пустой журнал,
 * журнал без разрешения; открывает клавиатуру, набор с подсказками, поиск, «Меню»,
 * действия со списком, выбор нескольких, карточки записи по удержанию — и снимает
 * (dialer_<состояние>.png в build/gallery; шторка или диалог — _sheet, всплывающее
 * меню — _popup). До и после разбиения снимки сравниваются побайтно.
 *
 * Как в тесте карточки (SubscriberScreenGalleryTest): даты — март 2025 года, каждое
 * состояние — свой тест со своим окном, приставка dialer_ — journal_* пишет галерея.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class MainDialerScreenGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    /** 10.03.2025 12:00 UTC — от него отсчитываются звонки. */
    private val base = 1_741_608_000_000L
    private val day = 86_400_000L

    private val contacts = listOf(
        Contact(1, "k1", "Анна Смирнова", null, true, listOf(PhoneNumber("+79001110001", "Мобильный", "+79001110001"))),
        Contact(2, "k2", "Борис Кузнецов", null, false, listOf(PhoneNumber("+79001110002", "Мобильный", "+79001110002")), company = "Газпромбанк"),
        Contact(3, "k3", "Валентина Попова", null, false, listOf(PhoneNumber("+79001110003", "Мобильный", "+79001110003"))),
        Contact(8, "k8", "Иван Петров", null, false, listOf(PhoneNumber("+79001110008", "Мобильный", "+79001110008")))
    )

    private fun group(
        id: Long, number: String, name: String?, type: CallType, agoDays: Int, hour: Int, count: Int = 1,
        contactId: Long? = null, presentation: NumberPresentation = NumberPresentation.ALLOWED, sim: Int = 1
    ): CallLogGroup {
        val date = base - agoDays * day + hour * 3_600_000L
        val entry = CallLogEntry(id, number, number, name, null, type, date, if (type == CallType.MISSED) 0 else 75, sim.toString(), contactId, presentation)
        val subscriber = when {
            presentation.hidden -> "hidden:${presentation.name}"
            contactId != null -> "contact:$contactId"
            else -> "number:$number"
        }
        return CallLogGroup(
            key = "$subscriber#$id", lastCallId = id, number = number, e164 = number, displayName = name, photoUri = null,
            contactId = contactId, lastType = type, lastDate = date, durationSec = entry.durationSec, count = count,
            incomingCount = if (type == CallType.INCOMING) count else 0,
            outgoingCount = if (type == CallType.OUTGOING) count else 0,
            missedCount = if (type == CallType.MISSED) count else 0,
            rejectedCount = if (type == CallType.REJECTED) count else 0, totalDurationSec = entry.durationSec * count,
            numbers = if (number.isBlank()) emptyList() else listOf(number),
            subscriptionLabel = if (sim == 1) "Beeline" else "МТС", subscriptionId = sim.toString(),
            presentation = presentation, entries = listOf(entry)
        )
    }

    private val log = listOf(
        group(1, "", null, CallType.MISSED, 0, 2, presentation = NumberPresentation.RESTRICTED),
        group(2, "+79001110001", "Анна Смирнова", CallType.INCOMING, 0, 1, 3, 1),
        group(3, "+79180827805", null, CallType.OUTGOING, 0, 0, sim = 2),
        group(4, "+79001110002", "Борис Кузнецов", CallType.MISSED, 1, 6, 2, 2),
        group(5, "+78005553535", null, CallType.INCOMING, 1, 4),
        group(6, "+79001110003", "Валентина Попова", CallType.REJECTED, 2, 3, contactId = 3, sim = 2),
        group(7, "+79281234567", null, CallType.MISSED, 3, 5),
        group(8, "+79001110008", "Иван Петров", CallType.OUTGOING, 9, 2, contactId = 8)
    )

    /** Переписка без звонков: [agoDays] дней назад в [hour]:00 от [base]. */
    private fun chat(id: Long, address: String, text: String, agoDays: Int, hour: Int, unread: Int = 0) =
        MessagesViewModel.Thread(
            threadId = id, address = address, unread = unread,
            last = Message(
                id = id, isMms = false, threadId = id, address = address, body = text,
                date = base - agoDays * day + hour * 3_600_000L, outgoing = false,
                status = Message.Status.RECEIVED, read = unread == 0, subId = null
            )
        )

    @Suppress("UNCHECKED_CAST")
    private fun applySms(vm: MessagesViewModel, threads: List<MessagesViewModel.Thread>) {
        val flow = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(vm)
            as MutableStateFlow<MessagesViewModel.UiState>
        flow.value = flow.value.copy(loading = false, threads = threads)
        settle()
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

    /** Данные — в состояние VM, как в галерее; журнал Robolectric пуст. */
    @Suppress("UNCHECKED_CAST")
    private fun applyData(vm: DialerViewModel, calls: List<CallLogGroup> = log, permission: Boolean = true) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<UiState>
        // Идёт поиск (набор с подсказками) — отфильтрованное посчитал сам VM, его не трогаем
        val searching = flow.value.query.isNotEmpty()
        flow.value = flow.value.copy(
            contacts = contacts, callLog = calls,
            filteredLog = if (searching) flow.value.filteredLog else calls,
            loading = false, hasContactsPermission = true, hasCallLogPermission = permission,
            sims = listOf(SimSlot(1, 0, "SIM 1", null, "Beeline"), SimSlot(2, 1, "SIM 2", null, "МТС")),
            numberInfo = mapOf(
                "+79180827805" to NumberInfo("+79180827805", "+7 918 082-78-05", "Россия", "Краснодарский край", "МТС", NumberCategory.PERSONAL),
                "+79281234567" to NumberInfo("+79281234567", "+7 928 123-45-67", "Россия", "Ростовская область", "Билайн", NumberCategory.PERSONAL),
                "+78005553535" to NumberInfo("+78005553535", "+7 800 555-35-35", "Россия", null, null, NumberCategory.TOLL_FREE)
            ),
            notes = mapOf("+79180827805" to NumberNote("+79180827805", "Сантехник, после 18:00", listOf("ремонт"), updatedAt = base)),
            spamMarks = mapOf("+79281234567" to SpamMark("+79281234567", SpamMarkType.FRAUD, base))
        )
    }

    /*
     * Журнал при открытии перечитывается (vm.refresh): ждём, пока перечитывание закончится,
     * и только потом кладём свои данные — разбор в SubscriberScreenGalleryTest.
     */
    private fun awaitRefresh(vm: DialerViewModel) = awaitJob(vm, "getJournal", "refreshJob")

    /** Поиск по набранному (SearchPart) тоже идёт в фоне — ждём и его. */
    private fun awaitSearch(vm: DialerViewModel) = awaitJob(vm, "getSearch", "searchJob")

    private fun awaitJob(vm: DialerViewModel, partGetter: String, jobName: String) {
        val parts = vm.javaClass.getDeclaredField("parts").apply { isAccessible = true }.get(vm)
        val part = parts.javaClass.getMethod(partGetter).invoke(parts)
        val jobField = part.javaClass.getDeclaredField(jobName).apply { isAccessible = true }
        val end = System.currentTimeMillis() + 5_000
        while ((jobField.get(part) as? kotlinx.coroutines.Job)?.isCompleted == false && System.currentTimeMillis() < end) {
            settle(50)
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

    /** VM текущего теста — для действий после показа. */
    private lateinit var current: DialerViewModel

    /*
     * Результат поиска по набранному «900». Сам поиск у Robolectric ищет через загрузчик
     * журнала, а он пуст, — выдачу кладём сами: снимку важно, что через код прошли запрос,
     * отфильтрованный журнал и подсказки контактов.
     */
    @Suppress("UNCHECKED_CAST")
    private fun showSearchResult(q: String) {
        val field = current.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(current) as MutableStateFlow<UiState>
        flow.value = flow.value.copy(
            filteredLog = log.filter { q in it.number },
            filteredContacts = contacts.filter { c -> c.numbers.any { q in it.value } }
        )
        settle()
    }

    private fun str(id: Int) = rule.activity.getString(id)
    private fun clickText(text: String) { rule.onAllNodesWithText(text, useUnmergedTree = true)[0].performClick(); settle() }
    private fun clickDesc(text: String) { rule.onAllNodesWithContentDescription(text)[0].performClick(); settle() }

    /** Журнал в состоянии [name]: [prepare] — до показа (данные VM), [act] — нажатия после. */
    private fun one(
        name: String,
        mode: ThemeMode = ThemeMode.LIGHT,
        calls: List<CallLogGroup> = log,
        permission: Boolean = true,
        /** Переписки — журнал-беседа (2.12.4); null — классический журнал. */
        sms: List<MessagesViewModel.Thread>? = null,
        /** Касание строки — ключ, который журнал отдал навигации. */
        onOpen: (String) -> Unit = {},
        prepare: (DialerViewModel) -> Unit = {},
        act: () -> Unit = {}
    ) {
        rule.mainClock.autoAdvance = false
        val vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        current = vm
        val messages = sms?.let { ViewModelProvider(rule.activity)[MessagesViewModel::class.java] }
        settle(300)
        applyData(vm, calls, permission)
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme(themeMode = mode) {
                    com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout(rule.activity) {
                    MainDialerScreen(
                        vm = vm, prefilledNumber = null, onOpenContacts = {}, onOpenSettings = {}, onOpenFakeCallPicker = {},
                        onOpenNotes = {}, onOpenReminders = {}, onOpenSubscriber = onOpen, onOpenBlockLists = {},
                        messagesVm = messages
                    )
                }
                    }
            }
        }
        settle()
        awaitRefresh(vm)
        applyData(vm, calls, permission)
        if (messages != null) applySms(messages, sms)
        prepare(vm)
        settle()
        awaitSearch(vm)
        act()
        awaitRefresh(vm)
        applyData(vm, calls, permission)
        awaitSearch(vm)
        settle(600)
        save(rule.onRoot(), "dialer_$name.png")
        if (rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()) save(rule.onNode(isDialog()), "dialer_${name}_sheet.png")
        if (rule.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty()) save(rule.onAllNodes(isPopup())[0], "dialer_${name}_popup.png")
        assertTrue(File(out, "dialer_$name.png").exists())
    }

    // ── Телефон ──
    @Test fun `журнал`() = one("log")
    @Test fun `журнал — тёмная тема`() = one("log_dark", ThemeMode.DARK)

    /*
     * Журнал-беседа (2.12.4). Владелец: «не показываются смс, если они только как смс были без
     * звонков и сохранённых контактов». Магазин и контакт без звонков — строками в своих днях;
     * «Анна» звонила и писала в один день — одна строка, звонка.
     */
    private val smsThreads = listOf(
        chat(1, "+79001110001", "Уже еду", 0, 2),
        chat(2, "Sunlight", "Подарки именинникам", 0, 1, unread = 2),
        chat(3, "+79001110003", "Спасибо большое", 1, 5),
        chat(4, "+79055556677", "Заказ готов", 5, 3)
    )

    @Test fun `журнал-беседа — переписки без звонков строками`() {
        val opened = mutableListOf<String>()
        one("log_messenger", sms = smsThreads, onOpen = { opened += it }) {
            fun count(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size
            assertEquals("магазин", 1, count("Sunlight"))
            assertEquals("SMS в день звонка — без второй строки", 0, count("Уже еду"))
            assertEquals("написала позже звонка — видно в дне сообщения", 1, count("Спасибо большое"))
            assertEquals("звонки на месте", 1, count("Борис Кузнецов"))
            clickText("Sunlight")
            assertEquals(listOf("number:Sunlight"), opened)
        }
    }

    @Test fun `журнал-беседа — звонков нет, есть только SMS`() =
        one("log_messenger_sms_only", calls = emptyList(), sms = smsThreads) {
            assertEquals(1, rule.onAllNodesWithText("Sunlight", useUnmergedTree = true).fetchSemanticsNodes().size)
            assertEquals(0, rule.onAllNodesWithText(str(R.string.empty_no_calls), useUnmergedTree = true).fetchSemanticsNodes().size)
        }

    @Test fun `журнал-беседа — действия переписки по удержанию`() {
        // Свой отправитель: «удаляется, пока видно „Отменить“» — общее на процесс (MessagesViewModel.hidden)
        one("log_messenger_cards", sms = smsThreads + chat(99, "AptekiPlus", "Дарим бонусы", 0, 1)) {
            rule.onAllNodesWithText("AptekiPlus", useUnmergedTree = true)[0].performTouchInput { longClick() }
            settle()
            clickText(str(R.string.action_more))
            clickText(str(R.string.messages_delete_thread_action))
            // Удалено с «Отменить» — строки нет и в журнале, остальные на месте
            assertEquals(0, rule.onAllNodesWithText("AptekiPlus", useUnmergedTree = true).fetchSemanticsNodes().size)
            assertEquals(1, rule.onAllNodesWithText("Sunlight", useUnmergedTree = true).fetchSemanticsNodes().size)
        }
        @Suppress("UNCHECKED_CAST")
        (ViewModelProvider(rule.activity)[MessagesViewModel::class.java].pendingDeletion as MutableStateFlow<Map<String, Long>>).value = emptyMap()
    }

    @Test fun `классический журнал — только звонки`() = one("log_classic") {
        assertEquals(0, rule.onAllNodesWithText("Sunlight", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun `журнал пуст`() = one("empty", calls = emptyList())
    @Test fun `журнал без разрешения`() = one("no_permission", calls = emptyList(), permission = false)
    @Test fun `клавиатура`() = one("dialpad") { clickDesc(str(R.string.dialpad_show)) }
    @Test fun `набор с подсказками`() = one("dialpad_query", prepare = { it.onQueryChange("900") }) {
        clickDesc(str(R.string.dialpad_show)); showSearchResult("900")
    }
    @Test fun `поиск`() = one("search") { clickText(str(R.string.bar_menu)); clickText(str(R.string.nav_search)) }
    @Test fun `меню`() = one("menu") { clickText(str(R.string.bar_menu)) }
    @Test fun `действия со списком`() = one("list_actions") { clickDesc(str(R.string.topbar_list_actions)) }
    @Test fun `выбор нескольких`() = one("select") {
        clickDesc(str(R.string.topbar_list_actions)); clickText(str(R.string.selection_start))
        clickText("Анна Смирнова"); clickText("Иван Петров")
    }
    @Test fun `карточки записи по удержанию`() = one("record_cards") {
        rule.onAllNodesWithText("Борис Кузнецов", useUnmergedTree = true)[0].performTouchInput { longClick() }
        settle()
    }

    // ── Телефон боком и планшет ──
    @Test @Config(sdk = [35], qualifiers = LAND) fun `боком — журнал`() = one("land_log")
    @Test @Config(sdk = [35], qualifiers = LAND) fun `боком — клавиатура`() = one("land_dialpad") { clickDesc(str(R.string.dialpad_show)) }
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — журнал`() = one("tablet_log")
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — клавиатура`() = one("tablet_dialpad") { clickDesc(str(R.string.dialpad_show)) }

    private companion object {
        const val LAND = "ru-w873dp-h393dp-land-xxhdpi"
        const val TABLET = "ru-w1280dp-h800dp-land-xhdpi"
    }
}
