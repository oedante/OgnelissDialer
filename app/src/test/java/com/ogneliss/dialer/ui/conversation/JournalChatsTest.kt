package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberRule
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.util.RussianNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Какие переписки встают строкой в журнал-беседу (2.12.4, JournalChats). Владелец, 01.01.2027:
 * «не показываются смс, если они только как смс были без звонков и сохранённых контактов».
 */
class JournalChatsTest {

    @get:Rule val russianNumbers = RussianNumbers()

    private val hour = 3_600_000L
    private val day = 24 * hour

    /** Полдень: «несколько часов назад» — тот же день в любом поясе. */
    private val now = java.util.Calendar.getInstance().apply {
        set(2027, 0, 1, 12, 0, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val sergey = contact(7, "Сергей", "+79054445566")

    private fun contact(id: Long, name: String, number: String) = Contact(
        id = id, lookupKey = "k$id", displayName = name, photoUri = null, starred = false,
        numbers = listOf(PhoneNumber(value = number, e164 = number, label = ""))
    )

    private fun thread(id: Long, address: String, date: Long, unread: Int = 0) = MessagesViewModel.Thread(
        threadId = id, address = address, unread = unread,
        last = Message(
            id = id, isMms = false, threadId = id, address = address, body = "Текст", date = date,
            outgoing = false, status = Message.Status.RECEIVED, read = unread == 0, subId = null
        )
    )

    private fun call(number: String, date: Long, contactId: Long? = null) = CallLogGroup(
        key = "number:$number", lastCallId = 1, number = number, e164 = number, displayName = null, photoUri = null,
        contactId = contactId, lastType = CallType.MISSED, lastDate = date, durationSec = 0, count = 1,
        incomingCount = 0, outgoingCount = 0, missedCount = 1, rejectedCount = 0, totalDurationSec = 0,
        numbers = listOf(number), subscriptionLabel = null, subscriptionId = null
    )

    private fun select(
        threads: List<MessagesViewModel.Thread>,
        calls: List<CallLogGroup> = emptyList(),
        members: Set<String> = emptySet(),
        archive: Map<String, Long> = emptyMap(),
        rules: List<NumberRule> = emptyList(),
        pinnedSms: List<String> = emptyList(),
        pinnedInJournal: (String, Long?) -> Boolean = { _, _ -> false },
        deleting: Map<String, Long> = emptyMap(),
        since: Long = 0L
    ) = JournalChats.select(
        JournalChats.Input(
            threads = threads, deleting = deleting, members = members, archive = archive, rules = rules,
            pinnedSms = pinnedSms, muted = emptySet(), drafts = emptyMap(), contacts = contactIndex(listOf(sergey)),
            noteOf = { null }, slotOf = { null }, pinnedInJournal = pinnedInJournal,
            calls = LastCalls.from(calls), since = since, now = now
        )
    )

    @Test fun `только SMS — магазин и контакт без звонков получают свои строки`() {
        val rows = select(listOf(thread(1, "Sunlight", now - 2 * day), thread(2, "+79054445566", now - day)))
        assertEquals(listOf("Сергей", "Sunlight"), rows.map { it.title })
        // Касание открывает переписку именно с этим номером и отправителем
        assertEquals(listOf("number:+79054445566", "number:Sunlight"), rows.map { it.openKey })
    }

    @Test fun `звонок в тот же день — одна строка, звонка`() {
        val sms = thread(1, "+79627129188", now - hour)
        assertTrue(select(listOf(sms), listOf(call("+79627129188", now - 2 * hour))).isEmpty())
        // И тот же номер, записанный оператором иначе
        assertTrue(select(listOf(thread(1, "89627129188", now - hour)), listOf(call("+79627129188", now - 2 * hour))).isEmpty())
    }

    @Test fun `звонил давно, написал сегодня — SMS видно в сегодняшнем дне`() {
        val sms = thread(1, "+79054445566", now - hour)
        val rows = select(listOf(sms), listOf(call("+79054445566", now - 30 * day, contactId = 7)))
        assertEquals(1, rows.size)
        // Звонок с другого номера того же контакта — тот же человек
        assertTrue(select(listOf(sms), listOf(call("+79990001122", now - hour, contactId = 7))).isEmpty())
    }

    @Test fun `SMS раньше последнего звонка — строки нет`() {
        assertTrue(select(listOf(thread(1, "+79054445566", now - 3 * day)), listOf(call("+79054445566", now - day))).isEmpty())
    }

    @Test fun `группа, архив, чёрный список, удаление и закреплённый в журнале — без строки`() {
        val t = thread(1, "+79627129188", now - day)
        val key = smsPinKey(t.address)
        assertEquals(1, select(listOf(t)).size)
        assertTrue("участник группы", select(listOf(t), members = setOf(key)).isEmpty())
        assertTrue("архив", select(listOf(t), archive = mapOf(key to now)).isEmpty())
        assertTrue(
            "чёрный список",
            select(listOf(t), rules = listOf(NumberRule("+79627129188", RuleKind.BLOCK.key))).isEmpty()
        )
        assertTrue("удаляется", select(listOf(t), deleting = mapOf(t.key to t.last.date)).isEmpty())
        assertTrue("закреплён", select(listOf(t), pinnedInJournal = { n, _ -> n == "+79627129188" }).isEmpty())
        // Новое сообщение во время «Отменить» — переписка снова видна
        assertEquals(1, select(listOf(t), deleting = mapOf(t.key to t.last.date - 1)).size)
    }

    @Test fun `закреплённые в SMS — первыми и в порядке закрепления, даже если звонили позже`() {
        val a = thread(1, "+79627129188", now - 5 * day)
        val b = thread(2, "Bank", now - 9 * day)
        val c = thread(3, "Sunlight", now - hour)
        val rows = select(
            listOf(c, a, b), listOf(call("+79627129188", now - hour)),
            pinnedSms = listOf(smsPinKey("Bank"), smsPinKey("+79627129188"))
        )
        assertEquals(listOf("Bank", "+79627129188", "Sunlight"), rows.map { it.thread.address })
        assertEquals(listOf(true, true, false), rows.map { it.pinned })
    }

    @Test fun `журнал подгружен не весь — SMS старше него ждут своей страницы`() {
        val old = thread(1, "Sunlight", now - 90 * day)
        assertTrue(select(listOf(old), since = now - 30 * day).isEmpty())
        assertEquals(1, select(listOf(old), since = 0L).size)
    }
}
