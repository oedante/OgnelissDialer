package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberPresentation
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.screens.ContactsScreen
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import kotlinx.coroutines.flow.MutableStateFlow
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
 * КОНТАКТЫ (ContactsScreen) В РАЗНЫХ СОСТОЯНИЯХ (2.9.25, техдолг, этап 5д).
 *
 * Перед разбиением ContactsScreen (функция на 1050 строк и строка контакта на 265) нужен
 * способ доказать, что ничего не сдвинулось: тест рисует список контактов (избранный,
 * с организацией, с двумя номерами, буквы разделов, звонки для подписей), пустой список
 * и список без разрешения; открывает «Меню», поиск с запросом, папку «Избранные»,
 * карточки контакта по удержанию, оба режима выбора (номер для закрепления и контакт
 * целиком) — и снимает (people_<состояние>.png в build/gallery; шторка или диалог —
 * _sheet, всплывающее меню — _popup). До и после разбиения снимки сравниваются побайтно.
 *
 * Как в тестах карточки и журнала: даты звонков — март 2025 года, каждое состояние — свой
 * тест со своим окном, приставка people_ — contacts_* пишет общая галерея.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class ContactsScreenGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    /** 10.03.2025 12:00 UTC — от него отсчитываются звонки. */
    private val base = 1_741_608_000_000L
    private val day = 86_400_000L

    private fun phone(number: String, label: String = "Мобильный") = PhoneNumber(number, label, number)

    private val contacts = listOf(
        Contact(1, "k1", "Анна Смирнова", null, true, listOf(phone("+79001110001"))),
        Contact(2, "k2", "Борис Кузнецов", null, false, listOf(phone("+79001110002"), phone("+74951110002", "Рабочий")), company = "Газпромбанк"),
        Contact(3, "k3", "Валентина Попова", null, false, listOf(phone("+79001110003"))),
        Contact(4, "k4", "Василий Орлов", null, true, listOf(phone("+79001110004"))),
        Contact(5, "k5", "Галина Морозова", null, false, listOf(phone("+79001110005")), company = "Поликлиника № 3"),
        Contact(6, "k6", "Дмитрий Волков", null, false, listOf(phone("+79001110006"))),
        Contact(7, "k7", "Елена Соколова", null, false, listOf(phone("+79001110007"))),
        Contact(8, "k8", "Иван Петров", null, false, listOf(phone("+79001110008"))),
        Contact(9, "k9", "Курьер", null, false, listOf(phone("+79001110009")))
    )

    private fun group(id: Long, number: String, name: String, contactId: Long, type: CallType, agoDays: Int, count: Int = 1): CallLogGroup {
        val date = base - agoDays * day
        val entry = CallLogEntry(id, number, number, name, null, type, date, 60, "1", contactId, NumberPresentation.ALLOWED)
        return CallLogGroup(
            key = "contact:$contactId#$id", lastCallId = id, number = number, e164 = number, displayName = name, photoUri = null,
            contactId = contactId, lastType = type, lastDate = date, durationSec = 60, count = count,
            incomingCount = if (type == CallType.INCOMING) count else 0,
            outgoingCount = if (type == CallType.OUTGOING) count else 0,
            missedCount = if (type == CallType.MISSED) count else 0,
            rejectedCount = 0, totalDurationSec = 60L * count, numbers = listOf(number),
            subscriptionLabel = "Beeline", subscriptionId = "1", presentation = NumberPresentation.ALLOWED, entries = listOf(entry)
        )
    }

    private val log = listOf(
        group(1, "+79001110001", "Анна Смирнова", 1, CallType.INCOMING, 0, 12),
        group(2, "+79001110002", "Борис Кузнецов", 2, CallType.MISSED, 1, 5),
        group(3, "+79001110006", "Дмитрий Волков", 6, CallType.OUTGOING, 3, 2),
        group(4, "+79001110008", "Иван Петров", 8, CallType.OUTGOING, 9)
    )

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

    /** Данные — в состояние VM, как в галерее; книга контактов Robolectric пуста. */
    @Suppress("UNCHECKED_CAST")
    private fun applyData(vm: DialerViewModel, people: List<Contact>, permission: Boolean) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<UiState>
        flow.value = flow.value.copy(
            contacts = people, callLog = log, filteredLog = log,
            loading = false, hasContactsPermission = permission, hasCallLogPermission = true,
            sims = listOf(SimSlot(1, 0, "SIM 1", null, "Beeline"), SimSlot(2, 1, "SIM 2", null, "МТС"))
        )
    }

    /*
     * Журнал при открытии перечитывается (vm.refresh): ждём, пока перечитывание закончится,
     * и только потом кладём свои данные — разбор в SubscriberScreenGalleryTest.
     */
    private fun awaitRefresh(vm: DialerViewModel) {
        val parts = vm.javaClass.getDeclaredField("parts").apply { isAccessible = true }.get(vm)
        val part = parts.javaClass.getMethod("getJournal").invoke(parts)
        val jobField = part.javaClass.getDeclaredField("refreshJob").apply { isAccessible = true }
        val end = System.currentTimeMillis() + 5_000
        /*
         * 2.9.27: ждём, не двигая часы Compose. Раньше ожидание шло через settle(50), и число шагов
         * зависело от настоящего времени: под нагрузкой полного прогона часы уходили дальше, и курсор
         * в поле поиска попадал в другую фазу мигания — снимок people_search отличался одной полоской.
         * Перечитывание идёт в viewModelScope на главном потоке, ему нужна только очередь потока.
         */
        while ((jobField.get(part) as? kotlinx.coroutines.Job)?.isCompleted == false && System.currentTimeMillis() < end) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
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

    private fun str(id: Int) = rule.activity.getString(id)
    private fun clickText(text: String) { rule.onAllNodesWithText(text, useUnmergedTree = true)[0].performClick(); settle() }

    /** Режим экрана: обычный список, выбор номера (закрепить), выбор контакта целиком. */
    private enum class Mode { LIST, PICK_NUMBER, PICK_CONTACT }

    /** Контакты в состоянии [name]: данные — до показа, [act] — нажатия после. */
    private fun one(
        name: String,
        theme: ThemeMode = ThemeMode.LIGHT,
        people: List<Contact> = contacts,
        permission: Boolean = true,
        mode: Mode = Mode.LIST,
        /** Уборка после снимка: поле с введённым текстом оставляет клавиатуру следующему тесту. */
        cleanup: () -> Unit = {},
        /** Отбор — как выбранный в шторке «Фильтры»: настройка, а не нажатие. */
        filter: com.ogneliss.dialer.data.ContactFilter = com.ogneliss.dialer.data.ContactFilter.ALL,
        act: () -> Unit = {}
    ) {
        rule.mainClock.autoAdvance = false
        val vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        settle(300)
        applyData(vm, people, permission)
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme(themeMode = theme) {
                    com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout(rule.activity) {
                    when (mode) {
                        Mode.LIST -> ContactsScreen(vm = vm, onBack = {})
                        Mode.PICK_NUMBER -> ContactsScreen(vm = vm, onBack = {}, pickForPinning = true)
                        Mode.PICK_CONTACT -> ContactsScreen(
                            vm = vm, onBack = {}, pickForPinning = true, onPickedContact = {},
                            pickTitleRes = R.string.action_create_contact
                        )
                    }
                }
                    }
            }
        }
        settle()
        awaitRefresh(vm)
        applyData(vm, people, permission)
        settle()
        if (filter != com.ogneliss.dialer.data.ContactFilter.ALL) { vm.setContactFilter(filter); settle() }
        act()
        awaitRefresh(vm)
        applyData(vm, people, permission)
        settle(800)
        save(rule.onRoot(), "people_$name.png")
        if (rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()) save(rule.onNode(isDialog()), "people_${name}_sheet.png")
        if (rule.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty()) save(rule.onAllNodes(isPopup())[0], "people_${name}_popup.png")
        cleanup()
        if (filter != com.ogneliss.dialer.data.ContactFilter.ALL) { vm.setContactFilter(com.ogneliss.dialer.data.ContactFilter.ALL); settle() }
        assertTrue(File(out, "people_$name.png").exists())
    }

    /** «Назад», как человек: закрывает поиск и прячет клавиатуру. */
    private fun pressBack() {
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    // ── Телефон ──
    @Test fun `список`() = one("list")
    @Test fun `список — тёмная тема`() = one("list_dark", ThemeMode.DARK)
    @Test fun `контактов нет`() = one("empty", people = emptyList())
    @Test fun `без разрешения`() = one("no_permission", people = emptyList(), permission = false)
    @Test fun `меню`() = one("menu") { clickText(str(R.string.bar_menu)) }
    @Test fun `поиск с запросом`() = one("search", cleanup = { pressBack(); pressBack() }) {
        clickText(str(R.string.bar_menu)); clickText(str(R.string.nav_search))
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Ва")
        settle()
    }
    @Test fun `папка избранные`() = one("favourites", filter = com.ogneliss.dialer.data.ContactFilter.FAVOURITES)
    @Test fun `карточки контакта по удержанию`() = one("cards") {
        rule.onAllNodesWithText("Борис Кузнецов", useUnmergedTree = true)[0].performTouchInput { longClick() }
        settle()
    }
    @Test fun `выбор номера для закрепления`() = one("pick_number", mode = Mode.PICK_NUMBER)
    @Test fun `выбор контакта — тёмная тема`() = one("pick_contact_dark", ThemeMode.DARK, mode = Mode.PICK_CONTACT)

    // ── Телефон боком и планшет ──
    @Test @Config(sdk = [35], qualifiers = LAND) fun `боком — список`() = one("land_list")
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — список`() = one("tablet_list")
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — меню`() = one("tablet_menu") { clickText(str(R.string.bar_menu)) }

    private companion object {
        const val LAND = "ru-w873dp-h393dp-land-xxhdpi"
        const val TABLET = "ru-w1280dp-h800dp-land-xhdpi"
    }
}
