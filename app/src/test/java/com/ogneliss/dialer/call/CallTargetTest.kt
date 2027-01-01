package com.ogneliss.dialer.call

import android.app.Application
import android.app.Notification
import android.telecom.Call
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.gallery.TestCalls
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * КНОПКА — ДЛЯ СВОЕГО ВЫЗОВА (2.12.4, ревью 06). Настоящие CallManager и уведомления;
 * вместо Telecom — запись команд (TestCalls.adapter).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CallTargetTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val log = mutableListOf<String>()
    private val text = Call.Details.CAPABILITY_RESPOND_VIA_TEXT
    private val hold = Call.Details.CAPABILITY_HOLD

    private fun add(id: String, state: Int, caps: Int = 0, number: String = "+79001110001"): Call =
        TestCalls.call(id, number, state, caps = caps, log = log).also { CallManager.add(it) }

    @After
    fun tearDown() = CallManager.calls.value.toList().forEach { CallManager.remove(it) }

    @Test
    fun `Борис сбросил, звонит Анна — ни одна его кнопка её не трогает`() {
        add("мама", Call.STATE_ACTIVE, hold)
        val boris = add("Борис", Call.STATE_RINGING, text)
        val id = CallManager.idOf(boris)
        CallManager.remove(boris)
        // Тот же номер: различает не он
        val anna = add("Анна", Call.STATE_RINGING, text)
        assertNotEquals(id, CallManager.idOf(anna))

        CallManager.answer(id)
        assertTrue("выбирать не из чего", CallManager.answerFromNotice(id))
        CallManager.reject(id)
        CallManager.hangup(id)
        QuickReply.rejectWith(id, "Перезвоню")
        assertFalse(QuickReply.isAvailable(id))
        assertEquals(emptyList<String>(), log)

        QuickReply.rejectWith(CallManager.idOf(anna), "Перезвоню")
        assertEquals(listOf("rejectCall Анна"), log)
    }

    @Test
    fun `скрытый номер — ответить сообщением нечем, хотя сеть и разрешила`() {
        assertFalse(QuickReply.isAvailable(CallManager.idOf(add("скрытый", Call.STATE_RINGING, text, number = ""))))
    }

    @Test
    fun `тот же вызов второй раз линию не добавляет`() {
        val mama = add("мама", Call.STATE_ACTIVE, hold)
        CallManager.add(mama)
        assertEquals(1, CallManager.calls.value.size)
    }

    @Test
    fun `«Завершить» — линия с экрана, даже если текущей стала другая`() {
        val mama = add("мама", Call.STATE_HOLDING)
        add("работа", Call.STATE_ACTIVE)
        CallManager.hangup(CallManager.idOf(mama))
        assertEquals(listOf("disconnectCall мама"), log)
    }

    @Test
    fun `тон — в линию, для которой открыты клавиши, и нет её — нет тона`() {
        val bank = add("банк", Call.STATE_ACTIVE)
        val id = CallManager.idOf(bank)
        assertTrue(CallManager.pressDtmf(id, '5'))
        CallManager.remove(bank)
        assertEquals(listOf("playDtmfTone банк", "stopDtmfTone банк"), log)
        add("Анна", Call.STATE_ACTIVE)
        assertFalse(CallManager.pressDtmf(id, '6'))
        assertEquals(2, log.size)
    }

    @Test
    fun `участник вышел из конференции — «Отключить» его отдельный разговор не обрывает`() {
        add("конференция", Call.STATE_ACTIVE)
        val boris = add("Борис", Call.STATE_HOLDING, Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)
        CallManager.dropParticipant(boris)
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun `кнопки уведомлений двух вызовов — разные, новое уведомление старое не переписывает`() {
        fun hangup(id: Long): Notification.Action = CallNotifications
            .forCall(app, CallNotice("Борис", "+79001110001", incoming = false, callId = id), null, plain = true).actions.first()
        fun target(a: Notification.Action) =
            shadowOf(a.actionIntent).savedIntent.getLongExtra(CallControlReceiver.EXTRA_CALL, -1L)
        val first = hangup(7L)
        val second = hangup(8L)
        assertEquals(7L, target(first))
        assertEquals(8L, target(second))
        assertNotEquals(first.actionIntent, second.actionIntent)
    }
}
