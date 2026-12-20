package com.ogneliss.dialer.ui.conversation

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.sms.MessageStore
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups
import com.ogneliss.dialer.sms.SmsRole
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/**
 * ГРУППЫ SMS В ЖУРНАЛЕ (2.11.2).
 *
 * Владелец, 20.12.2026: «группы при новом дизайне должны быть в журнале». В журнале-беседе
 * (настройка «Журнал как мессенджер») переписка с человеком открывается из журнала, а группы
 * были только в разделе SMS. Теперь они — блоком «Группы» над звонками, после закреплённых:
 * та же строка, что в списке SMS (значок группы, название, «Имя: последнее сообщение»,
 * непрочитанные), касание — общая лента группы (GroupChatScreen).
 *
 * Блоком, а не между звонками по времени: строки журнала — звонки по дням, а группа
 * со вчерашним SMS в дне без звонков потребовала бы своего заголовка дня. Групп мало
 * (их заводит сам человек), и сверху они всегда под рукой, как закреплённые.
 *
 * Скрытые группы («Скрыть из списка») в журнале тоже не видны. В классическом журнале
 * блока нет: там всё как до 2.11.0.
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
     * блок появлялся бы кадром позже строк и сдвигал ленту, сохранённую по ключу.
     */
    @Volatile
    private var cached: List<JournalGroup> = emptyList()

    /** Строки групп: закреплённые сверху, остальные — по последнему сообщению. */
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
        }.sortedWith(
            compareByDescending<JournalGroup> { it.summary.group.pinned }.thenByDescending { it.summary.date }
        )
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
}

/**
 * Строка группы в журнале — та же, что в списке SMS (MessagesScreen, GroupItem), с датой
 * у вчерашних: заголовков дней над блоком нет.
 */
@Composable
internal fun JournalGroupRow(
    item: JournalGroup,
    contacts: Map<String, Contact>,
    position: GroupPosition,
    onOpen: () -> Unit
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
    Column {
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
            fullDate = true,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(onClick = onOpen)
        )
    }
}
