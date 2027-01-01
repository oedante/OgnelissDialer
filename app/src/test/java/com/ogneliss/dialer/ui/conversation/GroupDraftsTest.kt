package com.ogneliss.dialer.ui.conversation

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.data.SimRepository
import com.ogneliss.dialer.data.db.AppDatabase
import com.ogneliss.dialer.data.db.SmsDraftEntity
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** ЧЕРНОВИК — У ЧЕЛОВЕКА, А НЕ У ГРУППЫ (2.12.4, ревью 19). Настоящие GroupChatViewModel и база. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class GroupDraftsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = Prefs(app)
    private val saved = SavedStateHandle(mapOf(GroupChatViewModel.ARG_ID to "g1"))
    private lateinit var vm: GroupChatViewModel

    private fun create() = GroupChatViewModel(
        saved, app, SimRepository(app, Dispatchers.IO), Dispatchers.IO, prefs,
        SmsQueue(app, db.scheduledSms(), db.smsDrafts(), scope, Dispatchers.IO), db.smsDrafts(), scope
    )

    @Before
    fun setUp() {
        com.ogneliss.dialer.util.PhoneFormatter.setDefaultRegion("RU")
        runBlocking { prefs.updateSmsGroups { listOf(SmsGroup("g1", "Семья", listOf(ANNA, BORIS))) } }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun await(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!ok()) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10))
            if (System.currentTimeMillis() > end) fail("не дождались: $what")
            Thread.sleep(5)
        }
    }

    private fun draftOf(who: String): String? = runBlocking { db.smsDrafts().get(who) }?.body
    private val s get() = vm.state.value

    private fun open() {
        vm = create()
        await("получатель") { s.to != null }
    }

    @Test
    fun `оставить черновик Анне — у Бориса пусто, вернулись к Анне — текст на месте`() {
        open()
        assertEquals(ANNA, s.to)
        vm.onDraft("Анна, жду")
        vm.chooseRecipient(BORIS)
        assertEquals("без ответа ничего не меняется", ANNA, s.to)
        assertEquals(GroupChatViewModel.Move(ANNA, BORIS), s.askMove)

        vm.answerMove(carry = false)
        assertNull(s.askMove)
        assertEquals(BORIS, s.to)
        assertEquals("", s.draft)
        await("черновик Анны в базе") { draftOf(ANNA) == "Анна, жду" }
        await("отметка в списке участников") { ANNA in s.withDraft }

        vm.onDraft("Борис, еду")
        vm.chooseRecipient(ANNA)
        vm.answerMove(carry = false)
        await("текст Анны") { s.draft == "Анна, жду" }
        await("черновик Бориса в базе") { draftOf(BORIS) == "Борис, еду" }
    }

    @Test
    fun `перенести текст — к черновику Бориса дописан, у Анны не остался`() {
        runBlocking { db.smsDrafts().upsert(SmsDraftEntity(BORIS, "Начато раньше", 1)) }
        open()
        vm.onDraft("Буду в шесть")
        await("черновик Анны в базе") { draftOf(ANNA) == "Буду в шесть" }
        vm.replyTo(Message(id = 7, isMms = false, threadId = 1, address = BORIS, body = "Когда?", date = 1, outgoing = false, status = Message.Status.RECEIVED, read = true, subId = null))
        vm.answerMove(carry = true)
        assertEquals(7L, s.replyTo?.id)
        await("оба текста") { s.draft == "Начато раньше\nБуду в шесть" }
        await("у Анны пусто") { draftOf(ANNA) == null }
        await("у Бориса оба") { draftOf(BORIS) == "Начато раньше\nБуду в шесть" }
    }

    @Test
    fun `отменили вопрос — прежний получатель и текст`() {
        open()
        vm.onDraft("Анна, жду")
        vm.chooseRecipient(BORIS)
        vm.dismissMove()
        assertEquals(ANNA, s.to)
        assertEquals("Анна, жду", s.draft)
    }

    @Test
    fun `текст отправили в переписке — в группе он не остаётся`() {
        runBlocking { db.smsDrafts().upsert(SmsDraftEntity(ANNA, "Анна, жду", 1)) }
        open()
        await("черновик из переписки") { s.draft == "Анна, жду" }
        // Перечитанный черновик ещё раз уходит в базу после паузы — дождаться её
        Thread.sleep(800)
        runBlocking { db.smsDrafts().delete(ANNA) }
        vm.refresh()
        await("поле пустое") { s.draft.isEmpty() }
    }

    private companion object {
        const val ANNA = "+79001110001"
        const val BORIS = "+79001110002"
    }
}
