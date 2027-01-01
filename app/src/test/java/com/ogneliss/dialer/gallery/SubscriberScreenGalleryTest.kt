package com.ogneliss.dialer.gallery

import androidx.compose.ui.test.onNodeWithText
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import com.ogneliss.dialer.ui.screens.SubscriberScreen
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
 * КАРТОЧКА АБОНЕНТА В РАЗНЫХ СОСТОЯНИЯХ (2.9.20, техдолг, этап 5б).
 *
 * Перед разбиением SubscriberScreen (функция на 2600 строк) нужен способ доказать,
 * что ничего не сдвинулось: тест рисует карточку контакта с фото и двумя номерами,
 * контакта без фото, незнакомого номера с заметкой и меткой «мошенники», скрытого
 * номера; открывает «Ещё», сводку, QR, выбор номера, «Написать», удаление, заметку,
 * «Показать ещё» — и снимает (subscriber_<состояние>.png в build/gallery, шторка или
 * диалог — _sheet). До и после разбиения снимки сравниваются побайтно.
 *
 * Даты звонков — март 2025 года: подписи «сегодня» и «вчера» не зависят от того,
 * когда идёт тест, и снимки повторяемы. Высокое окно (2400 dp) показывает карточку
 * целиком, без прокрутки. Приставка subscriber_, а не card_: card_* пишет галерея
 * (ScreenGalleryTest), и её card_photo_dark.png затирал бы снимок этого теста.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class SubscriberScreenGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    /** 10.03.2025 12:00 UTC — от него отсчитываются звонки. */
    private val base = 1_741_608_000_000L
    private val day = 86_400_000L

    private val photo: String by lazy {
        val f = File(out, "_card_photo.png")
        val b = Bitmap.createBitmap(720, 720, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFF6A8CAF.toInt())
        p.color = 0xFF8B5A3C.toInt(); c.drawCircle(360f, 300f, 150f, p)
        p.color = 0xFF2F4F6F.toInt(); c.drawRoundRect(140f, 470f, 580f, 900f, 160f, 160f, p)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        "file://" + f.absolutePath
    }

    private val contacts by lazy {
        listOf(
            Contact(
                2, "k2", "Борис Кузнецов", photo, true,
                listOf(PhoneNumber("+79001110002", "Мобильный", "+79001110002"), PhoneNumber("+74951234567", "Рабочий", "+74951234567")),
                emails = listOf("boris@example.com"), company = "Газпромбанк", jobTitle = "ведущий специалист"
            ),
            Contact(8, "k8", "Иван Петров", null, false, listOf(PhoneNumber("+79001110008", "Мобильный", "+79001110008")))
        )
    }

    private fun entry(id: Long, number: String, name: String?, type: CallType, agoDays: Int, hour: Int, contactId: Long?, presentation: NumberPresentation = NumberPresentation.ALLOWED, sim: Int = 1) =
        CallLogEntry(id, number, number, name, null, type, base - agoDays * day + hour * 3_600_000L, if (type == CallType.MISSED) 0 else 95, sim.toString(), contactId, presentation)

    private fun group(key: String, number: String, name: String?, contactId: Long?, entries: List<CallLogEntry>, presentation: NumberPresentation = NumberPresentation.ALLOWED, photoUri: String? = null): CallLogGroup {
        val last = entries.first()
        fun n(t: CallType) = entries.count { it.type == t }
        return CallLogGroup(
            key = key, lastCallId = last.id, number = number, e164 = number, displayName = name, photoUri = photoUri,
            contactId = contactId, lastType = last.type, lastDate = last.date, durationSec = last.durationSec, count = entries.size,
            incomingCount = n(CallType.INCOMING), outgoingCount = n(CallType.OUTGOING), missedCount = n(CallType.MISSED),
            rejectedCount = n(CallType.REJECTED), totalDurationSec = entries.sumOf { it.durationSec },
            numbers = if (number.isBlank()) emptyList() else listOf(number),
            subscriptionLabel = "Beeline", subscriptionId = "1", presentation = presentation, entries = entries
        )
    }

    private val withPhoto by lazy {
        val n = "+79001110002"
        group(
            "contact:2#1", n, "Борис Кузнецов", 2,
            listOf(
                entry(1, n, "Борис Кузнецов", CallType.MISSED, 0, 2, 2),
                entry(2, n, "Борис Кузнецов", CallType.INCOMING, 1, 6, 2),
                entry(3, n, "Борис Кузнецов", CallType.OUTGOING, 2, 3, 2, sim = 2),
                entry(4, n, "Борис Кузнецов", CallType.INCOMING, 5, 7, 2),
                entry(5, n, "Борис Кузнецов", CallType.REJECTED, 9, 1, 2),
                entry(6, n, "Борис Кузнецов", CallType.OUTGOING, 30, 4, 2)
            ),
            photoUri = photo
        )
    }
    private val plain by lazy {
        val n = "+79001110008"
        group("contact:8#11", n, "Иван Петров", 8, listOf(entry(11, n, "Иван Петров", CallType.OUTGOING, 3, 5, 8)))
    }
    private val unknown by lazy {
        val n = "+79180827805"
        group(
            "number:$n#21", n, null, null,
            listOf(entry(21, n, null, CallType.INCOMING, 0, 1, null), entry(22, n, null, CallType.MISSED, 4, 2, null))
        )
    }
    private val hidden by lazy {
        group(
            "hidden:RESTRICTED#31", "", null, null,
            listOf(entry(31, "", null, CallType.MISSED, 1, 3, null, NumberPresentation.RESTRICTED)),
            presentation = NumberPresentation.RESTRICTED
        )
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
     * Данные — в состояние VM, как в галерее. Карточка при открытии просит перечитать
     * журнал (vm.refresh), а у Robolectric журнал пуст: данные кладутся и перед
     * показом, и перед каждым снимком.
     */
    @Suppress("UNCHECKED_CAST")
    private fun applyData(vm: DialerViewModel) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<UiState>
        val log = listOf(unknown, withPhoto, hidden, plain)
        flow.value = flow.value.copy(
            query = "", contacts = contacts, callLog = log, filteredLog = log, filteredContacts = emptyList(),
            loading = false, hasContactsPermission = true, hasCallLogPermission = true,
            sims = listOf(SimSlot(1, 0, "SIM 1", null, "Beeline"), SimSlot(2, 1, "SIM 2", null, "МТС")),
            numberInfo = mapOf(
                "+79180827805" to NumberInfo("+79180827805", "+7 918 082-78-05", "Россия", "Краснодарский край", "МТС", NumberCategory.PERSONAL)
            ),
            notes = mapOf("+79180827805" to NumberNote("+79180827805", "Сантехник, после 18:00", listOf("ремонт"), updatedAt = base)),
            spamMarks = mapOf("+79180827805" to SpamMark("+79180827805", SpamMarkType.FRAUD, base))
        )
    }

    /*
     * Карточка при открытии перечитывает журнал (vm.refresh). Чтение идёт на фоновых
     * потоках и кончается когда придётся; в полном прогоне оно подставляло контакты,
     * оставшиеся от других тестов, поверх данных этого. Ждём, пока перечитывание
     * закончится, и только потом кладём свои данные.
     */
    private fun awaitRefresh(vm: DialerViewModel) {
        val parts = vm.javaClass.getDeclaredField("parts").apply { isAccessible = true }.get(vm)
        val journal = parts.javaClass.getMethod("getJournal").invoke(parts)
        val jobField = journal.javaClass.getDeclaredField("refreshJob").apply { isAccessible = true }
        val end = System.currentTimeMillis() + 5_000
        while ((jobField.get(journal) as? kotlinx.coroutines.Job)?.isCompleted == false && System.currentTimeMillis() < end) {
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

    private fun click(text: String, substring: Boolean = false, last: Boolean = false) {
        val nodes = rule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true)
        nodes[if (last) nodes.fetchSemanticsNodes().lastIndex else 0].performClick()
        settle()
    }

    private fun str(id: Int) = rule.activity.getString(id)

    /** Карточка [group] в состоянии [name]: [act] — нажатия после показа. */
    private fun shot(vm: DialerViewModel, name: String, group: CallLogGroup, mode: ThemeMode = ThemeMode.LIGHT, act: () -> Unit = {}) {
        applyData(vm)
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme(themeMode = mode) {
                    com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout(rule.activity) {
                    SubscriberScreen(groupKey = group.key, vm = vm, onOpenBlockLists = {}, onBack = {})
                }
                    }
            }
        }
        settle()
        awaitRefresh(vm)
        applyData(vm)
        settle()
        act()
        awaitRefresh(vm)
        applyData(vm)
        settle(400)
        save(rule.onRoot(), "subscriber_$name.png")
        if (rule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()) save(rule.onNode(isDialog()), "subscriber_${name}_sheet.png")
    }

    private fun viewModel(): DialerViewModel {
        rule.mainClock.autoAdvance = false
        val vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        settle(300)
        return vm
    }

    /*
     * Одно состояние — один тест: окно своё. Шторки и диалоги — отдельные окна, и при
     * смене содержимого в одном окне они оставались поверх следующих снимков.
     */
    private fun one(name: String, group: () -> CallLogGroup, mode: ThemeMode = ThemeMode.LIGHT, act: () -> Unit = {}) {
        shot(viewModel(), name, group(), mode, act)
        assertTrue(File(out, "subscriber_$name.png").exists())
    }

    // ── Телефон ──
    @Test fun `контакт с фото`() = one("photo", { withPhoto })
    @Test fun `контакт с фото — Ещё`() = one("photo_more", { withPhoto }) { click(str(R.string.action_more)) }
    @Test fun `контакт с фото — сводка`() = one("photo_stats", { withPhoto }) { click(str(R.string.action_more)); click(str(R.string.subscriber_summary)) }
    @Test fun `контакт с фото — QR`() = one("photo_qr", { withPhoto }) { click(str(R.string.action_more)); click(str(R.string.subscriber_qr)) }
    @Test fun `контакт с фото — выбор номера`() = one("photo_call_picker", { withPhoto }) { click("Мобильный · +7", substring = true) }
    /*
     * 2.12.4 (ревью, «Карточка абонента»): номеров два — касание строки только выбирает, «Позвонить»
     * звонит на выбранный, трубка строки — на номер строки. И всё это без вопросов.
     */
    @Test fun `контакт с двумя номерами — выбор строкой и звонок на выбранный`() {
        val app = org.robolectric.Shadows.shadowOf(rule.activity.application)
        app.grantPermissions(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_PHONE_STATE)
        val telecom = org.robolectric.Shadows.shadowOf(rule.activity.getSystemService(android.telecom.TelecomManager::class.java))
        fun called(): List<String> {
            settle(400)
            val started = generateSequence { app.nextStartedActivity }.mapNotNull { it.data?.schemeSpecificPart }.toList()
            return telecom.allOutgoingCalls.map { it.address.schemeSpecificPart } + started
        }
        one("photo_office_picked", { withPhoto }) {
            assertTrue("до выбора: ${called()}", called().isEmpty())
            click("+7 495 123-45-67")
            assertTrue("касание строки позвонило: ${called()}", called().isEmpty())
            rule.onNodeWithText("Рабочий · +7 495 123-45-67", substring = true, useUnmergedTree = true).assertExists()
            click(str(R.string.action_call))
            // Карт две, ни одна не выбрана: о карте спрашивает окно (2.12.4), номер — уже тот
            val calls = called() + listOfNotNull(
                androidx.lifecycle.ViewModelProvider(rule.activity)[DialerViewModel::class.java].simRequest.value?.number
            )
            assertTrue("позвонили не туда: $calls", calls.isNotEmpty() && calls.all { it.contains("4951234567") })
        }
    }

    @Test fun `контакт с фото — Написать`() = one("photo_write", { withPhoto }) { click(str(R.string.action_write)) }
    @Test fun `контакт с фото — удаление`() = one("photo_delete", { withPhoto }) { click(str(R.string.action_more)); click(str(R.string.action_delete_contact)) }
    @Test fun `контакт с фото — тёмная тема`() = one("photo_dark", { withPhoto }, ThemeMode.DARK)
    @Test fun `контакт без фото`() = one("plain", { plain })
    @Test fun `незнакомый номер`() = one("unknown", { unknown })
    @Test fun `незнакомый номер — Ещё`() = one("unknown_more", { unknown }) { click(str(R.string.action_more)) }
    @Test fun `незнакомый номер — заметка`() = one("unknown_note", { unknown }) { click("Сантехник, после 18:00", last = true) } // первый такой текст — заголовок, последний — строка заметки
    @Test fun `скрытый номер`() = one("hidden", { hidden })

    // ── Высокое окно: карточка целиком ──
    @Test @Config(sdk = [35], qualifiers = TALL) fun `целиком — контакт с фото`() = one("tall_photo", { withPhoto })
    @Test @Config(sdk = [35], qualifiers = TALL) fun `целиком — вся история`() =
        one("tall_photo_expanded", { withPhoto }) { click(str(R.string.history_expand).substringBefore('%').trim(), substring = true) }
    @Test @Config(sdk = [35], qualifiers = TALL) fun `целиком — без фото`() = one("tall_plain", { plain })
    @Test @Config(sdk = [35], qualifiers = TALL) fun `целиком — незнакомый номер`() = one("tall_unknown", { unknown })
    @Test @Config(sdk = [35], qualifiers = TALL) fun `целиком — скрытый номер`() = one("tall_hidden", { hidden })

    // ── Планшет: две колонки ──
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — контакт с фото`() = one("tablet_photo", { withPhoto })
    @Test @Config(sdk = [35], qualifiers = TABLET) fun `планшет — незнакомый номер`() = one("tablet_unknown", { unknown })

    private companion object {
        const val TALL = "ru-w393dp-h2400dp-xxhdpi"
        const val TABLET = "ru-w1280dp-h800dp-land-xhdpi"
    }
}
