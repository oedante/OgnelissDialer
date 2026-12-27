package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.components.listCard
import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.JournalDays
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.sms.MessageStore
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups
import com.ogneliss.dialer.sms.SmsRole
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.components.CallLogRowState
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.combinedClickableCompat
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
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
 */
@Immutable
internal data class JournalGroup(
    val summary: GroupSummary,
    /** Ключ участника (smsPinKey) → адрес, как его хранит переписка («Bank», а не «bank»). */
    val addresses: Map<String, String>
)

internal object JournalGroups {

    private const val TAG = "JournalGroups"

    /** Пауза после изменения хранилища: одно SMS — несколько уведомлений подряд. */
    private const val CHANGE_DELAY_MS = 400L

    /**
     * Последний прочитанный набор — начальное значение при возврате в журнал. Без него
     * группы появлялись бы кадром позже строк и сдвигали ленту, сохранённую по ключу.
     */
    @Volatile
    private var cached: List<JournalGroup> = emptyList()

    /** Строки групп — от последнего сообщения к давним; по дням их раскладывает [rememberDays]. */
    fun load(context: Context, groups: List<SmsGroup>): List<JournalGroup> {
        val shown = groups.filterNot { it.hidden }
        if (shown.isEmpty() || !SmsRole.canRead(context)) return emptyList()
        val index = SmsGroups.index(shown)
        val threads = MessageStore.threadSummaries(context).filter { smsPinKey(it.address) in index }
        val unread = MessageStore.unreadCounts(context).orEmpty()
        val byGroup = threads.groupBy { index.getValue(smsPinKey(it.address)).id }
        return shown.map { g ->
            val list = byGroup[g.id].orEmpty()
            val last = list.maxByOrNull { it.date }
                ?.let { MessageStore.thread(context, it.threadId, limit = 1).lastOrNull() }
            JournalGroup(
                summary = GroupSummary(g, last, list.sumOf { unread[it.threadId] ?: 0 }),
                addresses = list.associate { smsPinKey(it.address) to it.address }
            )
        }.sortedByDescending { it.summary.date }
    }

    /** Строки групп для журнала; [enabled] = false — пусто (классический журнал). */
    @Composable
    fun rememberRows(enabled: Boolean, groups: List<SmsGroup>): List<JournalGroup> {
        val context = LocalContext.current.applicationContext
        val loaded by produceState(if (enabled) cached else emptyList(), enabled, groups) {
            if (!enabled || groups.all { it.hidden }) {
                value = emptyList()
                return@produceState
            }
            suspend fun read(): List<JournalGroup> = withContext(Dispatchers.IO) {
                runCatching { load(context, groups) }
                    .onFailure { Logger.w(TAG, "Группы для журнала не прочитаны", it) }
                    .getOrDefault(value)
            }
            value = read().also { cached = it }
            MessageStore.changes(context).conflate().collect {
                delay(CHANGE_DELAY_MS)
                value = read().also { cached = it }
            }
        }
        return loaded
    }

    /**
     * Группы — в дни журнала (2.11.3): строки дня — звонки ([CallLogRowState]) и группы
     * ([JournalGroup]) по времени; закреплённые (2.11.4) — отдельно, для «Закреплённых».
     * Подписи дней, где есть только группы, и подпись строки группы для плавающей даты — здесь
     * же. Без групп — дни и подписи журнала как есть.
     */
    @Composable
    fun rememberDays(
        dateGroups: List<Pair<Long, List<CallLogRowState>>>,
        groups: List<JournalGroup>,
        dayLabels: Map<Long, String>,
        dayLabelForKey: (Any) -> String?
    ): JournalGroupDays {
        val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
        val todayText = stringResource(R.string.date_group_today)
        val yesterdayText = stringResource(R.string.date_group_yesterday)
        val pinnedHeader = stringResource(R.string.pinned_header)
        return remember(dateGroups, groups, dayLabels, dayLabelForKey, locale, todayText, yesterdayText, pinnedHeader) {
            if (groups.isEmpty()) JournalGroupDays(dateGroups, emptyList(), dayLabels, dayLabelForKey)
            else {
                val now = System.currentTimeMillis()
                val (pinned, loose) = groups.partition { it.summary.group.pinned }
                val days = JournalDays.interleave(dateGroups, loose, { it.group.lastDate }, { it.summary.date }, now)
                val dayMonth = DateFormat.getBestDateTimePattern(locale, "dMMMM")
                val dayMonthYear = DateFormat.getBestDateTimePattern(locale, "dMMMMy")
                val labels = dayLabels + days.filter { it.first !in dayLabels }.associate { (day, _) ->
                    day to JournalDays.label(day, now, locale, todayText, yesterdayText, dayMonth, dayMonthYear)
                }
                val dayOfGroup = loose.associate { it.summary.key to JournalDays.dayStart(it.summary.date, now) }
                val pinnedKeys = pinned.mapTo(HashSet()) { pinnedKey(it) }
                JournalGroupDays(days, pinned, labels) { key ->
                    if (key in pinnedKeys) pinnedHeader else dayOfGroup[key]?.let { labels[it] } ?: dayLabelForKey(key)
                }
            }
        }
    }

    /** Ключ строки закреплённой группы — с приставкой, как у закреплённых звонков. */
    fun pinnedKey(item: JournalGroup): String = "pin_${item.summary.key}"
}

/**
 * Дни журнала с группами SMS (2.11.3, [JournalGroups.rememberDays]): в строках дня —
 * [CallLogRowState] и [JournalGroup] вперемешку, по времени; [pinned] — закреплённые группы
 * для «Закреплённых» (2.11.4), от последнего сообщения к давним.
 */
@Immutable
internal class JournalGroupDays(
    val days: List<Pair<Long, List<Any>>>,
    val pinned: List<JournalGroup>,
    val dayLabels: Map<Long, String>,
    val dayLabelForKey: (Any) -> String?
)

/**
 * Строка группы в журнале — та же, что в списке SMS (MessagesScreen, GroupItem): в своём дне —
 * со временем последнего сообщения, в «Закреплённых» — с булавкой и датой. Касание — общая
 * лента группы, долгое — её действия (2.11.4).
 */
@Composable
internal fun JournalGroupRow(
    item: JournalGroup,
    contacts: Map<String, Contact>,
    position: GroupPosition,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    val summary = item.summary
    val group = summary.group
    val row = remember(summary) { summary.asThread() }
    val last = summary.last
    val memberNames = remember(group.members, item.addresses, contacts) {
        group.members.joinToString(", ") { k ->
            val address = item.addresses[k] ?: k
            contactIn(contacts, address)?.displayName ?: PhoneFormatter.format(address)
        }
    }
    // Кто прислал последнее: имя из книги (первое слово) или номер
    val sender = last?.takeUnless { it.outgoing }?.let { m ->
        contactIn(contacts, m.address)?.displayName?.substringBefore(' ') ?: PhoneFormatter.format(m.address)
    }
    Column(Modifier.listCard(position)) {
        if (position == GroupPosition.MIDDLE || position == GroupPosition.LAST) {
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                RowDivider(Modifier.padding(start = Space.l + LocalAppearance.current.avatarSize + Space.m))
            }
        }
        ThreadRow(
            thread = row,
            title = group.name.ifBlank { memberNames },
            photoUri = null,
            initialsFrom = null,
            pinned = group.pinned,
            simSlot = null,
            avatar = { GroupAvatar(group.color, group.icon) },
            sender = sender,
            emptyLine = if (last == null) memberNames else null,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .combinedClickableCompat(
                    onClick = onOpen,
                    onLongClick = onLongPress,
                    onLongClickLabel = stringResource(R.string.sms_message_actions)
                )
        )
    }
}
