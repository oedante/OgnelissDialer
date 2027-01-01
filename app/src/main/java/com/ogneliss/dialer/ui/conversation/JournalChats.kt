package com.ogneliss.dialer.ui.conversation

import androidx.compose.runtime.Immutable
import com.ogneliss.dialer.data.ArchiveRules
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallLogGrouper
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.JournalDays
import com.ogneliss.dialer.data.NoteDisplay
import com.ogneliss.dialer.data.NumberRule
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.sms.SmsFolders
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ПЕРЕПИСКИ В ЖУРНАЛЕ-БЕСЕДЕ (2.12.4).
 *
 * Владелец, 01.01.2027: «в режиме журнала как мессенджер не показываются смс, если они только
 * как смс были без звонков и сохранённых контактов».
 *
 * Было: строки журнала складывались из звонков и групп SMS (JournalGroups). Человек, с которым
 * только переписывались, строки не получал — его беседа была лишь в разделе SMS. То же с тем,
 * кто звонил давно, а написал вчера: его строка стояла в дне старого звонка.
 * Стало: переписка встаёт своей строкой в день последнего сообщения, если человека в этом дне
 * и позже ещё нет звонком. Строки звонков остаются на своих местах: журнал не теряет ни одного
 * вызова, в том числе пропущенного.
 *
 * Кого здесь нет — те же правила, что у списка SMS (MessagesScreen): участники групп (у них строка
 * группы), архив, заблокированные, удалённые с «Отменить». Закреплённый в журнале человек уже
 * стоит сверху — второй строки ему не нужно.
 */
@Immutable
internal data class JournalChat(
    val thread: MessagesViewModel.Thread,
    val contact: Contact?,
    val title: String,
    val note: String?,
    val titleFromNote: Boolean,
    override val pinned: Boolean,
    val muted: Boolean,
    /** Карта последнего сообщения; null — неизвестна или карта одна. */
    val simSlot: Int?,
    val draft: String?
) : JournalSms {
    override val key: String get() = "chat:" + thread.key
    override val date: Long get() = thread.last.date
    override val unread: Int get() = thread.unread

    /** Ключ беседы для ListDetailHost: номер переписки, а не последний номер контакта. */
    val openKey: String get() = "number:" + thread.address
}

/** Когда с человеком последний раз был звонок: по контакту и по номеру. */
internal class LastCalls private constructor(
    private val byContact: Map<Long, Long>,
    private val byNumber: Map<String, Long>
) {
    fun of(address: String, contact: Contact?): Long? = listOfNotNull(
        contact?.let { byContact[it.id] },
        numberKey(address)?.let { byNumber[it] }
    ).maxOrNull()

    companion object {
        fun from(calls: List<CallLogGroup>): LastCalls {
            val byContact = HashMap<Long, Long>()
            val byNumber = HashMap<String, Long>()
            calls.forEach { call ->
                call.contactId?.let { byContact.merge(it, call.lastDate, ::maxOf) }
                numberKey(call.e164)?.let { byNumber.merge(it, call.lastDate, ::maxOf) }
            }
            return LastCalls(byContact, byNumber)
        }

        /** «8 912…» и «+7 912…» — один номер; у буквенного отправителя («Bank») звонков не бывает. */
        private fun numberKey(address: String): String? {
            if (address.none { it.isDigit() } || address.any { it.isLetter() }) return null
            val e164 = PhoneFormatter.toE164(address).ifBlank { return null }
            return CallLogGrouper.tailKey(e164) ?: e164
        }
    }
}

internal object JournalChats {

    /** Всё, от чего зависит отбор, — одним снимком: считается в фоне. */
    class Input(
        val threads: List<MessagesViewModel.Thread>,
        /** Удалённые с «Отменить»: ключ → дата последнего виденного сообщения. */
        val deleting: Map<String, Long>,
        /** Ключи участников всех групп SMS, и скрытых тоже. */
        val members: Set<String>,
        val archive: Map<String, Long>,
        val rules: List<NumberRule>,
        /** Закреплённые в SMS (smsPinKey), по порядку. */
        val pinnedSms: List<String>,
        val muted: Set<String>,
        val drafts: Map<String, String>,
        /** Контакты по номеру (contactIndex). */
        val contacts: Map<String, Contact>,
        val noteOf: (e164: String) -> String?,
        val slotOf: (subId: Int) -> Int?,
        /** Закреплён ли человек в самом журнале. */
        val pinnedInJournal: (e164: String, contactId: Long?) -> Boolean,
        val calls: LastCalls,
        /** Старше этого журнал ещё не подгружен; 0 — загружен весь. */
        val since: Long,
        val now: Long
    )

    /** Строки переписок для журнала: закреплённые — по порядку закрепления, за ними остальные. */
    fun select(input: Input): List<JournalChat> = with(input) {
        val order = pinnedSms.withIndex().associate { (i, k) -> k to i }
        threads.mapNotNull { thread ->
            val last = thread.last
            val address = thread.address
            val pinKey = smsPinKey(address)
            if (pinKey in members) return@mapNotNull null
            if (deleting[thread.key]?.let { last.date <= it } == true) return@mapNotNull null
            if (ArchiveRules.isSmsArchived(pinKey, last.date, archive)) return@mapNotNull null
            val slot = last.subId?.let(slotOf)
            if (SmsFolders.isBlocked(address, rules, slot, RuleTime.minuteOf(last.date))) return@mapNotNull null

            val contact = contactIn(contacts, address)
            val e164 = PhoneFormatter.toE164(address)
            if (pinnedInJournal(e164, contact?.id)) return@mapNotNull null
            val pinned = pinKey in order
            if (!pinned && !hasOwnRow(last.date, calls.of(address, contact), since, now)) return@mapNotNull null

            val display = NoteDisplay.resolve(contact?.displayName, noteOf(e164), PhoneFormatter.format(address))
            JournalChat(
                thread = thread,
                contact = contact,
                title = display.title,
                note = display.subtitle?.takeUnless { display.titleFromNote },
                titleFromNote = display.titleFromNote,
                pinned = pinned,
                muted = pinKey in muted,
                simSlot = slot,
                draft = drafts[pinKey]
            )
        }.sortedWith(
            compareBy<JournalChat> { order[smsPinKey(it.thread.address)] ?: Int.MAX_VALUE }.thenByDescending { it.date }
        )
    }

    /**
     * Нужна ли переписке своя строка: звонка с человеком нет или он был в более ранний день.
     * В один день — одна строка: касание звонка открывает ту же беседу с сообщениями.
     */
    fun hasOwnRow(smsDate: Long, lastCall: Long?, since: Long, now: Long): Boolean =
        smsDate >= since &&
            (lastCall == null || JournalDays.dayStart(smsDate, now) > JournalDays.dayStart(lastCall, now))
}
