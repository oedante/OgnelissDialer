package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.PanelReachesNavBar
import com.ogneliss.dialer.ui.theme.reportsBottomPanel
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.MessageNotifications
import com.ogneliss.dialer.sms.SmsClipboard
import com.ogneliss.dialer.sms.SmsRole
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.ChoiceSheet
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.components.PhotoViewerDialog
import com.ogneliss.dialer.ui.components.READABLE_MAX_WIDTH
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.components.SheetChoiceRow
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.ui.components.scrollEdgeFade
import com.ogneliss.dialer.ui.theme.AvatarPalette
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.LocalCallAvailability
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ГРУППА SMS — ОБЩАЯ ЛЕНТА, КАК ЧАТ (2.10.4).
 *
 * Автор (снимок группы в Telegram): «все входящие смс будут отображаться именно там. Ответ
 * на смс через сдвиг влево сообщения в чате. Ответ высылается только одному конкретному
 * абоненту, которого выбрал пользователь, а не всей группе как в чате».
 *
 * • Лента — сообщения всех участников по времени (GroupChatViewModel). У входящих — кто
 *   прислал: имя цветом его тона над первым сообщением подряд и портрет у последнего;
 *   у своих — «Кому: Имя». Касание имени или портрета — переписка с ним.
 * • Сдвиг сообщения влево — ответ его отправителю: цитата над полем, «Кому» — он.
 *   Для TalkBack — то же действием «Ответить» у сообщения.
 * • «Кому» над полем — всегда виден: ответ уходит одному, и человек видит кому; касание —
 *   выбор участника. По умолчанию — кто прислал последнее.
 * • Шапка: значок группы, название и участники; касание — редактор. «⋮» — те же действия,
 *   что по долгому нажатию в списке: закрепить, скрыть, изменить, удалить.
 */
@Composable
fun GroupChatScreen(
    vm: DialerViewModel,
    onBack: () -> Unit,
    /** Переписка с участником — по касанию его имени или портрета. */
    onOpenConversation: (String) -> Unit,
    onEdit: (String) -> Unit,
    /** false — лента справа от списка SMS на планшете (2.11.15): назад — «Назад» системы. */
    showBack: Boolean = true,
    groupVm: GroupChatViewModel = hiltViewModel()
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Без роли SMS ни читать, ни отвечать нельзя — в список (там приложение SMS человека)
    val ownsSms = remember { SmsRole.isDefault(context) }
    if (!ownsSms) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val state by groupVm.state.collectAsStateWithLifecycle()
    // Группу удалили (здесь или в редакторе) — ленты больше нет
    LaunchedEffect(state.loading, state.group) {
        if (!state.loading && state.group == null) onBack()
    }
    // Шапка и поле — сразу (2.11.14): пока лента читается, название и участники — из списка
    // групп. Было: на это время — пустой белый экран
    val known by vm.smsGroups.collectAsStateWithLifecycle()
    val group = state.group ?: known.firstOrNull { it.id == groupVm.groupId } ?: return
    /*
     * Имена и фото — из книги общего VM (как в списке SMS): у ленты своей книги нет,
     * а читать контакты заново на каждое открытие группы незачем.
     */
    val dialer by vm.state.collectAsStateWithLifecycle()
    val byNumber = remember(dialer.contacts) { contactIndex(dialer.contacts) }
    val contactOf: (String) -> Contact? = remember(byNumber) { { address -> contactIn(byNumber, address) } }
    val nameOf: (String) -> String = remember(contactOf) {
        { address -> contactOf(address)?.displayName ?: PhoneFormatter.format(address) }
    }

    // Окна экрана — по одному за раз: действия группы, выбор «Кому», действия сообщения,
    // выделение текста и просмотр картинки MMS
    var actionsOpen by remember { mutableStateOf(false) }
    var pickOpen by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Message?>(null) }
    /*
     * ВЫДЕЛЕНИЕ ЧАСТИ ТЕКСТА — В САМОМ ПУЗЫРЕ (2.11.2; было — окно «Выделить текст»).
     * «Выделить текст» в действиях сообщения делает текст этого пузыря выделяемым: долгое
     * нажатие по тексту — выделение с ручками, как в любом поле. «Назад» — обычный пузырь.
     */
    var selectableKey by rememberSaveable { mutableStateOf<String?>(null) }
    androidx.activity.compose.BackHandler(enabled = selectableKey != null) { selectableKey = null }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    // На экране — уведомления о неотправленном участникам не нужны; вернулись — перечитать
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val members = remember(group.members) { group.members.toSet() }
    DisposableEffect(lifecycle, members) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    MessageNotifications.setGroupVisible(members, true)
                    groupVm.refresh()
                }
                Lifecycle.Event.ON_PAUSE -> MessageNotifications.setGroupVisible(members, false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            MessageNotifications.setGroupVisible(members, false)
        }
    }

    // Участники под названием — именами из книги, через запятую, как в шапке чата мессенджера
    val memberLine = remember(group.members, state.addresses, byNumber) {
        group.members.joinToString(", ") { k -> nameOf(state.addresses[k] ?: k) }
    }

    ScreenScaffold(
        title = group.name,
        onBack = onBack,
        showBack = showBack,
        pinnedTopBar = true,
        // Переписка — белая страница: пузыри, а не строки списка
        tone = PageTone.LIST,
        titleContent = {
            Row(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClickLabel = stringResource(R.string.sms_group_edit)) { onEdit(group.id) }
                    // Сверху и снизу — место второму кругу портрета (GroupAvatar): обрезка строки его срезала бы
                    .padding(end = Space.s, top = Space.xs, bottom = Space.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GroupAvatar(group.color, group.icon, size = HEADER_AVATAR)
                Spacer(Modifier.width(Space.m))
                Column {
                    Text(group.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        memberLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = { actionsOpen = true }) {
                Icon(OgnelissIcons.MoreVert, contentDescription = stringResource(R.string.action_more))
            }
        },
        bottomBar = {
            GroupComposeBar(
                state = state,
                toName = state.to?.let(nameOf),
                // «Кому» выбирают, только когда есть из кого
                canPick = group.members.size > 1,
                replyName = state.replyTo?.let { nameOf(it.address) },
                onDraft = groupVm::onDraft,
                onPick = { pickOpen = true },
                onClearReply = groupVm::clearReply,
                onSend = groupVm::send
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (state.messages.isEmpty() && state.queued.isEmpty() && !state.loading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { MessagesEmpty(archive = false) }
            } else {
                val smsTextScale by groupVm.smsTextScale.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalSmsTextScale provides smsTextScale) {
                    GroupMessageList(
                        state = state,
                        contactOf = contactOf,
                        nameOf = nameOf,
                        modifier = Modifier.weight(1f),
                        onReply = groupVm::replyTo,
                        onLongPress = { actionsFor = it },
                        selectableKey = selectableKey,
                        onOpenSender = onOpenConversation,
                        onRetry = groupVm::retry,
                        onDownload = groupVm::downloadMms,
                        onOpenImage = { viewing = it },
                        onCancelQueued = groupVm::cancelQueued,
                        onSendQueuedNow = groupVm::sendQueuedNow
                    )
                }
            }
        }
    }

    if (actionsOpen) {
        GroupActionsSheet(
            group = group,
            onPin = { vm.setSmsGroupPinned(group.id, !group.pinned) },
            onHide = { vm.setSmsGroupHidden(group.id, !group.hidden) },
            onEdit = { onEdit(group.id) },
            // Лента закроется сама, когда группы не станет; «Отменить» — в списке
            onDelete = { vm.deleteSmsGroup(group.id) },
            onDismiss = { actionsOpen = false }
        )
    }

    /*
     * Выбор «Кому» — шторкой, как выбор одного из нескольких везде в приложении
     * (SingleChoiceSheet): кружок у текущего получателя, портрет и номер второй строкой.
     */
    if (pickOpen) {
        ChoiceSheet(title = stringResource(R.string.sms_group_pick), onDismiss = { pickOpen = false }, scrollable = true) {
            SheetGroup {
                group.members.forEachIndexed { i, key ->
                    val address = state.addresses[key] ?: key
                    val contact = contactOf(address)
                    SheetChoiceRow(
                        selected = state.to?.let(::smsPinKey) == key,
                        label = nameOf(address),
                        // Номер — второй строкой, когда первая — имя из книги
                        supporting = if (contact != null) PhoneFormatter.format(address) else null,
                        swatch = { RowAvatar(contact?.photoUri, size = PICK_AVATAR, name = contact?.displayName) },
                        onClick = {
                            groupVm.chooseRecipient(address)
                            pickOpen = false
                        }
                    )
                    if (i < group.members.lastIndex) SheetDivider()
                }
            }
        }
    }

    // Долгое нажатие на сообщение — те же действия, что в переписке: код, текст, номера,
    // выделение, повтор неотправленного, удаление
    actionsFor?.let { message ->
        MessageActionsSheet(
            message = message,
            canDelete = state.isDefaultSms,
            onCopy = { value, kind -> SmsClipboard.copy(context, value, kind) },
            onSelectText = { selectableKey = message.key },
            onRetry = { groupVm.retry(message) },
            onDelete = {
                groupVm.deleteWithUndo(listOf(message))?.let { (commit, undo) -> vm.notifyMessagesDeleted(1, commit, undo) }
            },
            onDismiss = { actionsFor = null },
            // Сдвиг пузыря — жест без подсказки; ответ — и пунктом (2.11.14)
            onReply = if (message.outgoing) null else ({ groupVm.replyTo(message) })
        )
    }

    viewing?.let { uri -> PhotoViewerDialog(uri = uri, title = group.name, onDismiss = { viewing = null }) }
}

/**
 * Лента группы снизу вверх, как в переписке (reverseLayout). «Подряд» — та же сторона,
 * тот же собеседник и не дальше TIME_GROUP_MS: у такой цепочки имя — над первым,
 * портрет и время — у последнего.
 */
@Composable
private fun GroupMessageList(
    state: GroupChatViewModel.UiState,
    contactOf: (String) -> Contact?,
    nameOf: (String) -> String,
    modifier: Modifier,
    onReply: (Message) -> Unit,
    onLongPress: (Message) -> Unit,
    /** Сообщение, текст которого выделяется в пузыре (2.11.2); null — нет. */
    selectableKey: String?,
    onOpenSender: (String) -> Unit,
    onRetry: (Message) -> Unit,
    onDownload: (Message) -> Unit,
    onOpenImage: (String) -> Unit,
    onCancelQueued: (Long) -> Unit,
    onSendQueuedNow: (Long) -> Unit
) {
    val messages = state.messages
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, state.queued.size) {
        if (messages.isNotEmpty() || state.queued.isNotEmpty()) listState.animateScrollToItem(0)
    }
    // Перевёрнутый список: нулевой элемент — самый новый, у строки ввода
    val newestFirst = remember(messages) { messages.asReversed() }
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val highContrast = OgnelissTheme.surfaces.outlined
    // Серый без оттенка — как у незнакомых в переписке (ConversationScreen, А10)
    val neutral = remember(scheme, highContrast) {
        when {
            highContrast -> scheme.surfaceContainerHigh
            dark -> scheme.surfaceContainerHighest
            else -> scheme.surfaceContainerHighest.let { c ->
                val g = c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f
                Color(g, g, g)
            }
        }
    }
    // «Доставлено» — только под последним своим (Б12), как в переписке
    val lastOwnKey = newestFirst.firstOrNull { it.outgoing }?.key
    val replyLabel = stringResource(R.string.sms_reply)
    LazyColumn(
        modifier = modifier.fillMaxWidth().scrollEdgeFade(listState, reverse = true),
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = FlowUi.screenPadding, vertical = Space.m)
    ) {
        // Очередь «Отменить» — ниже всего, с подписью, кому уйдёт
        state.queued.asReversed().forEach { queued ->
            item(key = "queued:" + queued.id) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                    state.queuedTo[queued.id]?.let { ToLabel(nameOf(it)) }
                    QueuedBubble(queued, onCancelQueued, onSendQueuedNow)
                }
            }
        }
        newestFirst.forEachIndexed { index, entry ->
            val newer = newestFirst.getOrNull(index - 1)
            val older = newestFirst.getOrNull(index + 1)
            val showTime = newer == null || !sameRun(newer, entry)
            val joinsOlder = older != null && sameRun(older, entry)
            item(key = entry.key) {
                val contact = contactOf(entry.address)
                val name = nameOf(entry.address)
                /*
                 * Пузырь входящего — в тоне отправителя (AvatarPalette.bubble), имя — тем же
                 * тоном темнее: в общей ленте по цвету видно, кто пишет, ещё до чтения имени.
                 */
                val incomingColor = remember(contact?.displayName, scheme, highContrast) {
                    AvatarPalette.bubble(contact?.displayName, dark, highContrast, scheme.surface, neutral, own = scheme.primary)
                }
                val inkColor = remember(name, scheme, highContrast) {
                    AvatarPalette.colors(name, dark, highContrast, scheme.surface).second
                }
                val selectable = entry.key == selectableKey
                SwipeToReply(onReply = { onReply(entry) }, label = replyLabel, enabled = !selectable) {
                    if (entry.outgoing) {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                            if (!joinsOlder) ToLabel(name)
                            Bubble(
                                message = entry,
                                incomingColor = incomingColor,
                                showTime = showTime,
                                joinsOlder = joinsOlder,
                                lastOwn = entry.key == lastOwnKey,
                                starred = false,
                                onLongPress = onLongPress,
                                onClick = null,
                                textSelectable = selectable,
                                onRetry = onRetry,
                                onDownload = onDownload,
                                onOpenImage = onOpenImage
                            )
                        }
                    } else Row(verticalAlignment = Alignment.Bottom) {
                        // Портрет — у последнего сообщения цепочки; у прочих — место под него
                        Box(Modifier.width(SENDER_AVATAR).padding(bottom = Space.l)) {
                            if (showTime) Box(
                                Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                                    .clickable(onClickLabel = name) { onOpenSender(entry.address) }
                            ) {
                                RowAvatar(contact?.photoUri, size = SENDER_AVATAR, name = contact?.displayName)
                            }
                        }
                        Spacer(Modifier.width(Space.s))
                        Column(Modifier.weight(1f)) {
                            if (!joinsOlder) Text(
                                name,
                                style = MaterialTheme.typography.labelMedium,
                                color = inkColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(top = Space.xs)
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onOpenSender(entry.address) }
                                    .padding(horizontal = Space.xs)
                            )
                            Bubble(
                                message = entry,
                                incomingColor = incomingColor,
                                showTime = showTime,
                                joinsOlder = joinsOlder,
                                lastOwn = false,
                                starred = false,
                                onLongPress = onLongPress,
                                onClick = null,
                                textSelectable = selectable,
                                onRetry = onRetry,
                                onDownload = onDownload,
                                onOpenImage = onOpenImage
                            )
                        }
                    }
                }
            }
            // Подпись дня — над первым сообщением дня (в перевёрнутом списке — после него)
            if (older == null || !sameDay(older.date, entry.date)) {
                item(key = "day:" + entry.key) { DayCaption(entry.date) }
            }
        }
    }
}

/** Одна цепочка: та же сторона, тот же собеседник, тот же день, рядом по времени. */
private fun sameRun(a: Message, b: Message): Boolean =
    a.outgoing == b.outgoing && smsPinKey(a.address) == smsPinKey(b.address) &&
        abs(a.date - b.date) <= TIME_GROUP_MS && sameDay(a.date, b.date)

/** «Кому: Имя» над своим сообщением — ответ ушёл одному, видно кому. */
@Composable
private fun ToLabel(name: String) {
    Text(
        stringResource(R.string.sms_group_to, name),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = Space.xs, start = Space.xs, end = Space.xs)
    )
}

/**
 * СДВИГ ВЛЕВО — ОТВЕТИТЬ (автор: «ответ на смс через сдвиг влево сообщения в чате»).
 * Сообщение едет за пальцем; за порогом — щелчок и значок «Ответить» в полную силу,
 * отпустили — ответ. В RTL — вправо. TalkBack — действие «Ответить».
 */
@Composable
private fun SwipeToReply(
    onReply: () -> Unit,
    label: String,
    /** false — текст пузыря выделяется (2.11.2): сдвиг вбок — ручкам выделения, не ответу. */
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val limit = with(density) { REPLY_SWIPE.toPx() }
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    var shift by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .semantics { customActions = listOf(CustomAccessibilityAction(label) { onReply(); true }) }
            .draggable(
                enabled = enabled,
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    // Только в сторону ответа и не дальше полутора порогов
                    shift = (shift + delta * sign).coerceIn(0f, limit * 1.5f)
                    val over = shift >= limit
                    if (over && !armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    armed = over
                },
                onDragStopped = {
                    if (armed) onReply()
                    armed = false
                    scope.launch { animate(shift, 0f) { v, _ -> shift = v } }
                }
            )
    ) {
        Icon(
            OgnelissIcons.Reply,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(if (sign < 0) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = Space.s)
                .alpha((shift / limit).coerceIn(0f, 1f))
        )
        Box(Modifier.offset { IntOffset((shift * sign).roundToInt(), 0) }) { content() }
    }
}

/**
 * Строка ввода группы: цитата (ответ сдвигом), «Кому: Имя» и поле с «Отправить».
 * Короче, чем в переписке: без картинок, карты и «Отправить позже» — это ответ в ленте.
 */
@Composable
private fun GroupComposeBar(
    state: GroupChatViewModel.UiState,
    toName: String?,
    canPick: Boolean,
    replyName: String?,
    onDraft: (String) -> Unit,
    onPick: () -> Unit,
    onClearReply: () -> Unit,
    onSend: () -> Unit
) {
    // Отправить можно, когда есть текст и получатель; пока уходит — нет (двойное касание)
    val canSend = !state.sending && state.draft.isNotBlank() && state.to != null
    // Полоса под системной навигацией — цвета строки ввода, сообщение «Отменить» — над ней (2.11.14)
    PanelReachesNavBar()
    Surface(
        color = PanelColors.panel(),
        modifier = Modifier
            .reportsBottomPanel()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = READABLE_MAX_WIDTH)
                .fillMaxWidth()
                .padding(horizontal = Space.s, vertical = Space.s)
        ) {
            // Цитата ответа — полоской акцента слева, как в мессенджерах; крестик — убрать
            val reply = state.replyTo
            if (reply != null && replyName != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Space.s, bottom = Space.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(3.dp).height(36.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small))
                    Spacer(Modifier.width(Space.s))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.sms_group_reply_to, replyName),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            reply.body.replace('\n', ' '),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onClearReply) {
                        Icon(OgnelissIcons.Close, contentDescription = stringResource(R.string.a11y_remove_item, stringResource(R.string.sms_group_reply_to, replyName)))
                    }
                }
            }
            // «Кому: Имя» — словом цвета действия; с одним участником выбирать не из кого
            if (toName != null) {
                Row(
                    Modifier
                        .padding(start = Space.xs, bottom = Space.xs)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = canPick, onClickLabel = stringResource(R.string.sms_group_pick), onClick = onPick)
                        .heightIn(min = TO_ROW)
                        .padding(horizontal = Space.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.sms_group_to, toName),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (canPick) Icon(
                        OgnelissIcons.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(FlowUi.iconSizeInline)
                    )
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Spacer(Modifier.size(Space.s))
                // Поле — то же, что в переписке (SmsComposeField): форма темы и клавиатура предложений
                SmsComposeField(state.draft, onDraft, Modifier.weight(1f))
                // Нет SIM или режим полёта — кнопка серая, как в переписке (2.1.0)
                val canSms = LocalCallAvailability.current.canSms
                val container = when {
                    !canSend -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    canSms -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }
                val tint = when {
                    !canSend -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    canSms -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.outline
                }
                Box(Modifier.height(COMPOSE_ROW), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .padding(start = Space.xs)
                            .size(SEND_BUTTON)
                            .clip(MaterialTheme.shapes.medium)
                            .background(container)
                            .clickable(enabled = canSend, role = androidx.compose.ui.semantics.Role.Button, onClick = onSend),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(OgnelissIcons.Send, contentDescription = stringResource(R.string.sms_send), tint = tint)
                    }
                }
            }
            if (state.counter != null) {
                Text(
                    state.counter,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Space.s + Space.l, top = Space.xxs)
                )
            }
        }
    }
}

/** Значок группы в шапке — как портрет в шапке переписки. */
private val HEADER_AVATAR = 36.dp
/** Портрет отправителя у входящих — меньше строки списка: ленте нужна ширина. */
private val SENDER_AVATAR = 32.dp
/** Портрет в выборе «Кому». */
private val PICK_AVATAR = 28.dp
/** Сдвиг до ответа. */
private val REPLY_SWIPE = 64.dp
/** Строка «Кому» — цель касания 48 dp (2.11.14, было 40), но не шире текста. */
private val TO_ROW = 48.dp
