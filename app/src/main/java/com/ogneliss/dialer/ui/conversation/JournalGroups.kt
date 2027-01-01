package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.components.listCard
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.JournalDays
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.components.CallLogRowState
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.combinedClickableCompat
import com.ogneliss.dialer.ui.isOpenedBeside
import com.ogneliss.dialer.ui.screens.JournalRows
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * ГРУППЫ SMS В ЖУРНАЛЕ (2.11.2).
 *
 * Владелец, 20.12.2026: «группы при новом дизайне должны быть в журнале». В журнале-беседе
 * (настройка «Журнал как мессенджер») переписка с человеком открывается из журнала, а группы
 * были только в разделе SMS. Строка группы — та же, что в списке SMS (значок группы, название,
 * «Имя: последнее сообщение», непрочитанные), касание — общая лента группы (GroupChatScreen).
 *
 * ── 2.11.3: по времени, а не блоком ────────────────────────────────────────
 * В 2.11.2 группы стояли блоком «Группы» над звонками. Владелец, 20.12.2026: «группы SMS
 * в журнале, как и в SMS, должны отображаться по времени последнего звонка или SMS». Теперь
 * группа — в своём дне среди звонков, по времени последнего сообщения (JournalDays.interleave);
 * день, где были только SMS группы, получает свой заголовок, как в списке SMS.
 *
 * ── 2.11.4: закреплённые — сверху, как в SMS ───────────────────────────────
 * Владелец, 20.12.2026: «по умолчанию они по времени, но пользователь может их закрепить.
 * Так в SMS, и хотелось бы так же в журнале». Закреплённая группа — в «Закреплённых» журнала,
 * над закреплёнными звонками (в SMS закреплённые группы тоже над закреплёнными переписками),
 * с булавкой и датой. Долгое нажатие на группу в журнале — её действия, как в SMS
 * (GroupActionsSheet): закрепить, скрыть, изменить, удалить.
 *
 * Скрытые группы («Скрыть из списка») в журнале тоже не видны. В классическом журнале
 * групп нет: там всё как до 2.11.0. При поиске и отборе звонков — тоже: это выдача
 * по звонкам.
 *
 * ── 2.12.4: и переписки без звонков ────────────────────────────────────────
 * Рядом с группами — строки переписок ([JournalChats], разбор там же).
 */
@Immutable
internal data class JournalGroup(
    val summary: GroupSummary,
    /** Название, а без него — участники через запятую. */
    val title: String,
    /** Участники — вместо последнего сообщения, пока переписок нет. */
    val members: String,
    /** Кто прислал последнее: имя (первое слово) или номер; null — мы сами или сообщений нет. */
    val sender: String?
) : JournalSms {
    override val key: String get() = summary.key
    override val date: Long get() = summary.date
    override val pinned: Boolean get() = summary.group.pinned
    override val unread: Int get() = summary.unread
}

/** Строка SMS в журнале-беседе: группа (2.11.2) или переписка (2.12.4). */
@Immutable
internal sealed interface JournalSms {
    val key: String
    val date: Long
    val pinned: Boolean

    /** Непрочитанных сообщений — для «↑ N новых» (2.12.4). */
    val unread: Int

    /** Ключ закреплённой строки — с приставкой, как у закреплённых звонков. */
    val pinnedKey: String get() = "pin_$key"
}

internal object JournalGroups {

    /** Строки групп — от последнего сообщения к давним; скрытых («Скрыть из списка») нет. */
    fun select(
        groups: List<SmsGroup>,
        threads: List<MessagesViewModel.Thread>,
        contacts: Map<String, Contact>
    ): List<JournalGroup> {
        val shown = groups.filterNot { it.hidden }
        if (shown.isEmpty()) return emptyList()
        val index = SmsGroups.index(shown)
        val byGroup = threads.mapNotNull { t -> index[smsPinKey(t.address)]?.let { it.id to t } }
            .groupBy({ it.first }, { it.second })
        fun nameOf(address: String): String? = contactIn(contacts, address)?.displayName
        return shown.map { g ->
            val list = byGroup[g.id].orEmpty()
            val last = list.maxByOrNull { it.last.date }?.last
            // Адрес, как его хранит переписка («Bank», а не ключ «bank»)
            val addresses = list.associate { smsPinKey(it.address) to it.address }
            val members = g.members.joinToString(", ") { k ->
                val address = addresses[k] ?: k
                nameOf(address) ?: PhoneFormatter.format(address)
            }
            JournalGroup(
                summary = GroupSummary(g, last, list.sumOf { it.unread }),
                title = g.name.ifBlank { members },
                members = members,
                sender = last?.takeUnless { it.outgoing }?.let { m ->
                    nameOf(m.address)?.substringBefore(' ') ?: PhoneFormatter.format(m.address)
                }
            )
        }.sortedByDescending { it.date }
    }
}

/**
 * Дни журнала с SMS (2.11.3): в строках дня — [CallLogRowState] и [JournalSms] вперемешку, по
 * времени; [pinned] — закреплённые группы и переписки для «Закреплённых» (2.11.4).
 */
@Immutable
internal class JournalSmsDays(
    val days: List<Pair<Long, List<Any>>>,
    val pinned: List<JournalSms>,
    val dayLabels: Map<Long, String>,
    val dayLabelForKey: (Any) -> String?
) {
    private val sms: List<JournalSms> = pinned + days.flatMap { (_, rows) -> rows.filterIsInstance<JournalSms>() }

    /** Есть ли в журнале хоть одна строка SMS: «звонков пока нет» рядом с ней не нужно. */
    val hasSms: Boolean = sms.isNotEmpty()

    /** Время самого свежего сообщения и сколько непрочитанных строк позже [time] — для «↑ N новых». */
    val newestSms: Long = sms.maxOfOrNull { it.date } ?: 0L
    fun unreadSince(time: Long): Int = sms.count { it.unread > 0 && it.date > time }
}

/**
 * SMS — в дни журнала: группы (2.11.3) и переписки (2.12.4, [JournalChats]).
 *
 * Источник — [MessagesViewModel], тот же, что у раздела SMS: одни и те же последние сообщения,
 * непрочитанные, черновики и «удалено · Отменить». Было: группы читали хранилище сами, по
 * запросу на каждую. [messages] = null — классический журнал: дни и подписи как есть.
 *
 * [whole] — журнал показан целиком: при поиске и отборе звонков SMS нет — это выдача по звонкам.
 * И не раньше звонков: дни журнала разбиваются в фоне и приходят кадром позже — SMS без них
 * на миг стояли бы одни и съезжали вниз (журнал без звонков дождался — [whole] уже true).
 */
@Composable
internal fun rememberJournalSms(
    vm: DialerViewModel,
    messages: MessagesViewModel?,
    rows: JournalRows,
    state: UiState,
    whole: Boolean
): JournalSmsDays {
    if (messages == null) {
        return remember(rows.dateGroups, rows.dayLabels, rows.dayLabelForKey) {
            JournalSmsDays(rows.dateGroups, emptyList(), rows.dayLabels, rows.dayLabelForKey)
        }
    }
    val sms by messages.state.collectAsStateWithLifecycle()
    val deleting by messages.pendingDeletion.collectAsStateWithLifecycle()
    val groups by vm.smsGroups.collectAsStateWithLifecycle()
    val archive by vm.smsArchived.collectAsStateWithLifecycle()
    val pinnedSms by vm.smsPinned.collectAsStateWithLifecycle()
    val rules by vm.numberRules.collectAsStateWithLifecycle()
    // Страница подгружена — последней или нет, узнаём по окончании подгрузки
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()

    // Начальное значение — прошлый отбор: при возврате в журнал строки SMS появлялись бы кадром
    // позже звонков и сдвигали ленту, сохранённую по ключу
    val items by produceState(
        messages.journal,
        sms.threads, sms.drafts, sms.muted, deleting, groups, archive, pinnedSms, rules,
        state.contacts, state.notes, state.sims, rows.rows, rows.pinned, loadingMore
    ) {
        value = withContext(Dispatchers.Default) {
            val contacts = contactIndex(state.contacts)
            val slots = if (state.sims.size > 1) state.sims.associate { it.subscriptionId to it.slotIndex } else emptyMap()
            val people = rows.pinned
            JournalGroups.select(groups, sms.threads, contacts) + JournalChats.select(
                JournalChats.Input(
                    threads = sms.threads,
                    deleting = deleting,
                    members = SmsGroups.index(groups).keys,
                    archive = archive,
                    rules = rules,
                    pinnedSms = pinnedSms,
                    muted = sms.muted,
                    drafts = sms.drafts,
                    contacts = contacts,
                    noteOf = { e164 -> state.notes[e164]?.note },
                    slotOf = { id -> slots[id] },
                    pinnedInJournal = { e164, contactId -> people.indexOf(e164, contactId) >= 0 },
                    calls = LastCalls.from(rows.rows.map { it.group }),
                    since = if (vm.canLoadMore) rows.rows.minOfOrNull { it.group.lastDate } ?: 0L else 0L,
                    now = System.currentTimeMillis()
                )
            )
        }
        messages.journal = value
    }

    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val todayText = stringResource(R.string.date_group_today)
    val yesterdayText = stringResource(R.string.date_group_yesterday)
    val pinnedHeader = stringResource(R.string.pinned_header)
    val shown = if (whole) items else emptyList()
    return remember(rows.dateGroups, shown, rows.dayLabels, rows.dayLabelForKey, locale, todayText, yesterdayText, pinnedHeader) {
        if (shown.isEmpty()) return@remember JournalSmsDays(rows.dateGroups, emptyList(), rows.dayLabels, rows.dayLabelForKey)
        val now = System.currentTimeMillis()
        val (pinned, loose) = shown.partition { it.pinned }
        val days = JournalDays.interleave(rows.dateGroups, loose, { it.group.lastDate }, { it.date }, now)
        val dayMonth = DateFormat.getBestDateTimePattern(locale, "dMMMM")
        val dayMonthYear = DateFormat.getBestDateTimePattern(locale, "dMMMMy")
        val labels = rows.dayLabels + days.filter { it.first !in rows.dayLabels }.associate { (day, _) ->
            day to JournalDays.label(day, now, locale, todayText, yesterdayText, dayMonth, dayMonthYear)
        }
        val dayOfKey = loose.associate { it.key to JournalDays.dayStart(it.date, now) }
        val pinnedKeys = pinned.mapTo(HashSet()) { it.pinnedKey }
        JournalSmsDays(days, pinned, labels) { key ->
            if (key in pinnedKeys) pinnedHeader else dayOfKey[key]?.let { labels[it] } ?: rows.dayLabelForKey(key)
        }
    }
}

/**
 * Строка SMS в журнале — та же, что в списке SMS (MessagesScreen): в своём дне — со временем
 * последнего сообщения, в «Закреплённых» — с булавкой и датой. Касание — беседа или общая лента
 * группы, долгое — действия (2.11.4).
 */
@Composable
internal fun JournalSmsRow(
    item: JournalSms,
    position: GroupPosition,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    // Беседа открыта справа от журнала (планшет) — строка отмечена, как строка звонка
    val opened = item is JournalChat && isOpenedBeside(item.openKey)
    val background = if (opened) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val row = Modifier
        .background(background)
        .combinedClickableCompat(
            onClick = onOpen,
            onLongClick = onLongPress,
            onLongClickLabel = stringResource(
                if (item is JournalGroup) R.string.sms_message_actions else R.string.a11y_record_actions
            )
        )
    Column(Modifier.listCard(position)) {
        if (position == GroupPosition.MIDDLE || position == GroupPosition.LAST) {
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                RowDivider(Modifier.padding(start = Space.l + LocalAppearance.current.avatarSize + Space.m))
            }
        }
        when (item) {
            is JournalGroup -> ThreadRow(
                thread = remember(item.summary) { item.summary.asThread() },
                title = item.title,
                photoUri = null,
                initialsFrom = null,
                pinned = item.pinned,
                simSlot = null,
                avatar = { GroupAvatar(item.summary.group.color, item.summary.group.icon) },
                sender = item.sender,
                emptyLine = item.members.takeIf { item.summary.last == null },
                modifier = row
            )
            is JournalChat -> ThreadRow(
                thread = item.thread,
                draft = item.draft,
                title = item.title,
                note = item.note,
                titleFromNote = item.titleFromNote,
                photoUri = item.contact?.photoUri,
                initialsFrom = item.contact?.displayName,
                pinned = item.pinned,
                muted = item.muted,
                simSlot = item.simSlot,
                // Портрет — как вся строка: режим выбора журнала — только для звонков
                onAvatarClick = onOpen,
                onAvatarLongClick = onLongPress,
                modifier = row
            )
        }
    }
}

/** Действия строки SMS журнала по долгому нажатию — те же, что в списке SMS. */
@Composable
internal fun JournalSmsActions(
    item: JournalSms,
    vm: DialerViewModel,
    messagesVm: MessagesViewModel?,
    anchorY: Float?,
    onOpenCard: (String) -> Unit,
    onOpenBlockLists: () -> Unit,
    onNewSmsGroup: ((String) -> Unit)?,
    onEditGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    when (item) {
        is JournalGroup -> {
            val group = item.summary.group
            GroupActionsSheet(
                group = group,
                onPin = { vm.setSmsGroupPinned(group.id, !group.pinned) },
                onHide = { vm.setSmsGroupHidden(group.id, !group.hidden) },
                onEdit = { onEditGroup(group.id) },
                // Удалить — сразу, с «Отменить» (ArchivePart.deleteSmsGroup)
                onDelete = { vm.deleteSmsGroup(group.id) },
                onDismiss = onDismiss
            )
        }
        is JournalChat -> if (messagesVm != null) ThreadActionCards(
            thread = item.thread,
            contact = item.contact,
            vm = vm,
            messagesVm = messagesVm,
            anchorY = anchorY,
            onOpenCard = onOpenCard,
            onOpenBlockLists = onOpenBlockLists,
            onNewSmsGroup = onNewSmsGroup,
            onDismiss = onDismiss
        )
    }
}
