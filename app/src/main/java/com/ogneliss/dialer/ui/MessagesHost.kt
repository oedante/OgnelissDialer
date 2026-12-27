package com.ogneliss.dialer.ui

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavController
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.conversation.ConversationRequest
import com.ogneliss.dialer.ui.conversation.GroupChatScreen
import com.ogneliss.dialer.ui.conversation.GroupChatViewModel
import com.ogneliss.dialer.ui.navigation.ConversationPane
import com.ogneliss.dialer.ui.navigation.paneViewModel
import com.ogneliss.dialer.ui.navigation.smsGroupEditRoute
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * РАЗДЕЛ «SMS» НА ПЛАНШЕТЕ: СПИСОК СЛЕВА, ПЕРЕПИСКА СПРАВА (2.11.15, решение владельца
 * 27.12.2026).
 *
 * Было: журнал, контакты, заметки и напоминания на планшете открывали человека рядом
 * со списком (ListDetailHost), а SMS — переписку во весь экран: строка «Жду!» растягивалась
 * на 1280 dp, и чтобы ответить следующему, надо было возвращаться к списку.
 *
 * Та же раскладка ([TwoPaneHost]); справа — переписка ([ConversationPane]) или лента группы.
 * На телефоне и в узком окне — прежние экраны (маршруты): уведомления, ссылки sms: и ярлыки
 * ведут на них же.
 *
 * [list] получает два действия: открыть переписку и открыть группу.
 */
@Composable
internal fun MessagesHost(
    vm: DialerViewModel,
    nav: NavController,
    openSection: (MainSection) -> Unit,
    list: @Composable (open: (ConversationRequest) -> Unit, openGroup: (String) -> Unit) -> Unit
) {
    val twoPanes = hasTwoPanes()
    var opened by rememberSaveable(stateSaver = OpenedSms.Saver) { mutableStateOf<OpenedSms?>(null) }
    // Номер открытия: тот же человек с новым текстом (пересылка) или сообщением — заново
    var opens by rememberSaveable { mutableIntStateOf(0) }

    fun openBeside(request: ConversationRequest, group: String? = null) {
        val current = opened
        val same = current != null && current.address == request.address && current.group == group
        if (same && request.body == null && request.messageKey == null) return
        opens++
        opened = OpenedSms(
            address = request.address,
            body = request.body,
            messageKey = request.messageKey,
            group = group,
            visit = if (request.body == null && request.messageKey == null) 0 else opens
        )
    }

    // Переписка, открытая из ленты группы, закрывается в неё; остальное — к списку
    val close = { opened = opened?.takeIf { it.address != null && it.group != null }?.let { OpenedSms(group = it.group) } }

    TwoPaneHost(
        opened = opened?.key,
        onClose = close,
        twoPanes = twoPanes,
        placeholder = OgnelissIcons.Message,
        openedRow = opened?.rowKey,
        list = {
            list(
                { request -> if (twoPanes) openBeside(request) else nav.navigate(request.route()) },
                { id -> if (twoPanes) opened = OpenedSms(group = id) else nav.navigate(GroupChatViewModel.route(id)) }
            )
        }
    ) { _, showBack ->
        val now = opened
        val address = now?.address
        val group = now?.group
        if (address != null) {
            ConversationPane(
                dialer = vm,
                nav = nav,
                openSection = openSection,
                card = "",
                number = address,
                onClose = close,
                showBack = showBack || group != null,
                body = now.body,
                messageKey = now.messageKey,
                visit = now.visit
            )
        } else if (group != null) {
            GroupChatScreen(
                vm = vm,
                onBack = close,
                onOpenConversation = { member -> openBeside(ConversationRequest(member, null, null), group = group) },
                onCall = { number, slot -> vm.call(number, slot) },
                onEdit = { id -> nav.navigate(smsGroupEditRoute(id)) },
                showBack = showBack,
                groupVm = paneViewModel("sms_group:$group", Bundle().apply { putString(GroupChatViewModel.ARG_ID, group) })
            )
        }
    }
}

/** Ключ строки переписки для подсветки открытой рядом ([LocalOpenedKey]). */
internal fun smsRowKey(address: String): String = "sms:" + com.ogneliss.dialer.sms.smsPinKey(address)

/** Ключ строки группы SMS — там же. */
internal fun smsGroupRowKey(id: String): String = "group:$id"

/** Что открыто справа от списка SMS: переписка, лента группы или переписка, открытая из неё. */
internal data class OpenedSms(
    val address: String? = null,
    val body: String? = null,
    val messageKey: String? = null,
    val group: String? = null,
    /** Различает открытия одного человека с текстом или найденным сообщением; 0 — обычное. */
    val visit: Int = 0
) {
    /** Ключ панели: сменился — справа другая переписка со своим состоянием. */
    val key: String
        get() = when {
            address == null -> smsGroupRowKey(group.orEmpty())
            visit == 0 -> smsRowKey(address)
            else -> smsRowKey(address) + "#" + visit
        }

    /** Строка списка, которая отмечена: у переписки из ленты группы — строка группы. */
    val rowKey: String get() = if (address == null || group != null) smsGroupRowKey(group.orEmpty()) else smsRowKey(address)

    companion object {
        val Saver = listSaver<OpenedSms?, Any?>(
            save = { o -> if (o == null) emptyList() else listOf(o.address, o.body, o.messageKey, o.group, o.visit) },
            restore = { l ->
                if (l.isEmpty()) null
                else OpenedSms(l[0] as String?, l[1] as String?, l[2] as String?, l[3] as String?, l[4] as Int)
            }
        )
    }
}
