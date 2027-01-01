package com.ogneliss.dialer.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberPresentation
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.ui.conversation.MessagesScreen
import com.ogneliss.dialer.ui.conversation.MessagesViewModel
import com.ogneliss.dialer.ui.screens.ContactsScreen
import com.ogneliss.dialer.ui.screens.MainDialerScreen
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import com.ogneliss.dialer.util.RussianNumbers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * СВЕРНУЛИ И ВЕРНУЛИСЬ — НА НАСТОЯЩИХ ЭКРАНАХ (2.12.4, владелец: «если промотать журнал, контакты или
 * смс, свернуть приложение и вернуться, то позиция сохраняется»). Сворачивание — настоящим окном:
 * MainActivity останавливается и возобновляется. Правила по частям — ListReturnTest.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class ListReturnScreensTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()
    @get:Rule val russianNumbers = RussianNumbers()

    private val now = System.currentTimeMillis()
    private val day = 86_400_000L

    private fun settle(ms: Long = 800) {
        rule.mainClock.autoAdvance = false
        var t = 0L
        while (t < ms) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(8)
            t += 50
        }
    }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.activity.runOnUiThread { rule.activity.setContent { OgnelissDialerTheme { content() } } }
        settle()
    }

    private fun vm() = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
    private fun messages() = ViewModelProvider(rule.activity)[MessagesViewModel::class.java]

    @Suppress("UNCHECKED_CAST")
    private fun <T> state(vm: Any) = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(vm) as MutableStateFlow<T>

    private fun scrollTo(index: Int) { rule.onNode(hasScrollToIndexAction()).performScrollToIndex(index); settle() }
    private fun shown(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun minimizeAndReturn() {
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
    }

    private fun shot(name: String) {
        val file = File("build/gallery").apply { mkdirs() }.resolve("return_$name.png")
        file.outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun thread(n: Int, date: Long, unread: Int = 0) = MessagesViewModel.Thread(
        threadId = n.toLong(), address = "Sender$n", unread = unread,
        last = Message(
            id = n.toLong(), isMms = false, threadId = n.toLong(), address = "Sender$n", body = "Сообщение $n", date = date,
            outgoing = false, status = Message.Status.RECEIVED, read = unread == 0, subId = null
        )
    )

    private fun call(n: Int, date: Long): CallLogGroup {
        val number = "+790011100" + n.toString().padStart(2, '0')
        val entry = CallLogEntry(n.toLong(), number, number, "Абонент $n", null, CallType.INCOMING, date, 75, "1", null, NumberPresentation.ALLOWED)
        return CallLogGroup(
            key = "number:$number#$n", lastCallId = n.toLong(), number = number, e164 = number, displayName = "Абонент $n",
            photoUri = null, contactId = null, lastType = CallType.INCOMING, lastDate = date, durationSec = 75, count = 1,
            incomingCount = 1, outgoingCount = 0, missedCount = 0, rejectedCount = 0, totalDurationSec = 75, numbers = listOf(number),
            subscriptionLabel = null, subscriptionId = "1", presentation = NumberPresentation.ALLOWED, entries = listOf(entry)
        )
    }

    @Test
    fun `журнал — свернули, с начала, новые звонок и SMS — отметкой`() {
        val vm = vm()
        val sms = messages()
        show {
            MainDialerScreen(
                vm = vm, prefilledNumber = null, onOpenContacts = {}, onOpenSettings = {}, onOpenFakeCallPicker = {}, onOpenNotes = {},
                onOpenReminders = {}, onOpenSubscriber = {}, onOpenBlockLists = {}, messagesVm = sms
            )
        }
        val calls = (1..40).map { call(it, now - it * day) }
        fun put(log: List<CallLogGroup>, threads: List<MessagesViewModel.Thread> = emptyList()) {
            settle(1500) // перечитывание журнала при открытии и возврате — закончилось
            state<MessagesViewModel.UiState>(sms).let { it.value = it.value.copy(loading = false, threads = threads) }
            state<UiState>(vm).let { it.value = it.value.copy(callLog = log, filteredLog = log, loading = false, hasCallLogPermission = true, hasContactsPermission = true) }
            settle(1500)
        }
        put(calls)
        assertTrue(shown("Абонент 1"))

        scrollTo(50)
        assertFalse(shown("Абонент 1"))
        put(listOf(call(90, now - 60_000)) + calls, listOf(thread(91, now - 30_000, unread = 2)))
        assertFalse("Список сдвинулся сам", shown("Абонент 90"))
        assertTrue("Звонок и SMS — две новые строки", shown("2 новых"))
        shot("log_new")

        minimizeAndReturn()
        put(listOf(call(92, now - 10_000), call(90, now - 60_000)) + calls)
        assertTrue("После сворачивания журнал не с начала", shown("Абонент 92"))
    }

    @Test
    fun `SMS — свернули, с начала, новое — отметкой`() {
        shadowOf(rule.activity.getSystemService(android.app.role.RoleManager::class.java)).addHeldRole(android.app.role.RoleManager.ROLE_SMS)
        val vm = vm()
        show {
            MessagesScreen(
                vm = vm, onOpenConversation = {}, onOpenSection = {}, onOpenDialpad = {}, onOpenSettings = {}, onOpenNotes = {},
                onOpenReminders = {}, onOpenHelp = {}, onFakeCall = {}, onOpenCard = {}, onOpenBlockLists = {}
            )
        }
        val flow = state<MessagesViewModel.UiState>(messages())
        val threads = (1..40).map { thread(it, now - it * day) }
        fun put(list: List<MessagesViewModel.Thread>) {
            flow.value = flow.value.copy(loading = false, isDefaultSms = true, problem = null, autostartHint = false, threads = list)
            settle()
        }
        put(threads)
        assertTrue(shown("Сообщение 1"))

        scrollTo(50)
        assertFalse(shown("Сообщение 1"))
        put(listOf(thread(90, now - 60_000, unread = 1)) + threads)
        assertFalse("Список сдвинулся сам", shown("Сообщение 90"))
        assertTrue(shown("1 новое"))
        shot("sms_new")

        rule.onAllNodesWithText("1 новое", useUnmergedTree = true)[0].performClick(); settle(1500)
        assertTrue(shown("Сообщение 90"))
        assertFalse(shown("1 новое"))

        scrollTo(50)
        minimizeAndReturn()
        put(listOf(thread(90, now - 60_000, unread = 1)) + threads)
        assertTrue("После сворачивания список не с начала", shown("Сообщение 90"))
    }

    @Test
    fun `контакты — свернули, с начала`() {
        val vm = vm()
        val people = (10..60).map { n ->
            Contact(n.toLong(), "k$n", "Контакт $n", null, false, listOf(PhoneNumber("+790011100$n", "Мобильный", "+790011100$n")))
        }
        show { ContactsScreen(vm = vm, onBack = {}) }
        fun put() { state<UiState>(vm).let { it.value = it.value.copy(contacts = people, loading = false, hasContactsPermission = true) }; settle() }
        put()
        assertTrue(shown("Контакт 10"))
        scrollTo(40)
        assertFalse(shown("Контакт 10"))
        minimizeAndReturn()
        put()
        assertTrue("После сворачивания список не с начала", shown("Контакт 10"))
    }

    /** Окно само открыло другой экран — место остаётся; сворачивание — нет. */
    @Test
    fun `главное окно отличает сворачивание от открытого отсюда`() {
        settle()
        val before = AppReturns.count
        rule.activity.runOnUiThread { rule.activity.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) }
        minimizeAndReturn()
        assertEquals(before, AppReturns.count)
        minimizeAndReturn()
        assertEquals(before + 1, AppReturns.count)
    }
}
