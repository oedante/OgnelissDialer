package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.theme.PageTintsNavBar
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.components.ListCards
import com.ogneliss.dialer.ui.components.listCard
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ogneliss.dialer.ui.components.rememberListSearch
import com.ogneliss.dialer.ui.components.EmptyReason
import com.ogneliss.dialer.ui.components.EmptyState
import com.ogneliss.dialer.ui.components.swipe.swipeA11yActions
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.components.SectionTopBar
import com.ogneliss.dialer.ui.components.TopBarMenuItem
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups
import com.ogneliss.dialer.ui.components.scrollEdgeFade
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.ui.platform.LocalConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import com.ogneliss.dialer.data.ArchiveRules
import com.ogneliss.dialer.data.JournalDays
import com.ogneliss.dialer.ui.components.PanelCenter
import com.ogneliss.dialer.ui.components.dragSelect
import com.ogneliss.dialer.ui.components.SelectionBottomBar
import com.ogneliss.dialer.ui.components.rememberSelectionState
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.sms.SmsFolder
import com.ogneliss.dialer.sms.SmsFolders
import com.ogneliss.dialer.ui.components.FloatingDatePill
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import com.ogneliss.dialer.ui.components.withoutBottom
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.components.SimBadge
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.screens.LetterHeader
import com.ogneliss.dialer.ui.theme.LocalAppearance
import java.util.Locale
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallLogGrouper
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NoteDisplay
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.ListPanel
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.components.RoleHelpDialog
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.rememberSmsRoleRequest
import com.ogneliss.dialer.ui.components.rememberTouchAnchor
import com.ogneliss.dialer.ui.components.trackTouch
import com.ogneliss.dialer.ui.screens.CardsOrigin
import com.ogneliss.dialer.ui.screens.RecordActionCards
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealRow
import com.ogneliss.dialer.ui.components.swipe.rememberSwipeRevealController
import com.ogneliss.dialer.ui.screens.OverflowMenu
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.listName
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.util.RoleAccess

/**
 * РАЗДЕЛ «SMS» (2.0.0) — список переписок.
 *
 * ── 2.1.0: как журнал (автор, 07.11.2026: «окно SMS не доделано») ──────────
 * • Каркас журнала и контактов: без верхней строки с заголовком — было
 *   «Сообщения» крупно и карандаш сверху, единственный такой раздел;
 *   «Написать» — круглой кнопкой справа внизу, как «Написать» в почте.
 * • По дням: «Сегодня», «Вчера», «29 октября · четверг» и плавающая дата
 *   при прокрутке (JournalDays, FloatingDatePill) — как журнал.
 * • Закреплённые переписки — сверху, своим списком (Prefs.smsPinned),
 *   отдельно от закреплённых журнала. Закрепить — карточки долгого нажатия.
 * • Свайпы — свои (Настройки → SMS): по умолчанию вправо «SMS» (открыть
 *   переписку), влево «Удалить».
 * • Перелистывание по нижней панели: вправо — журнал, влево — контакты.
 * • Строка — как строка журнала: те же поля, фон, линии внутри дня.
 *
 * ── 2.1.0: тихо (правило автора: выполнять или пропускать, не объяснять) ────
 * • Без роли SMS — только «Открыть «Сообщения»» (приложение SMS человека)
 *   и «Вести SMS в Ogneliss» (роль по просьбе); у приложения с RCS — одна
 *   строка, что чаты RCS останутся там и выключатся. Было: абзац
 *   объяснения и кнопка «Приложение SMS по умолчанию».
 * • Удаление — сразу, с «Отменить» (было — окно подтверждения);
 *   из хранилища — когда сообщение погаснет (MessagesViewModel.deleteWithUndo).
 * • Сверху — полоса только о критичном: уведомления о SMS выключены,
 *   автозапуск MIUI запрещён (SmsHealth); на прошивках, где автозапуск
 *   не проверить, — один раз «разрешите автозапуск».
 * • Пусто — значок и «Сообщений пока нет», без пояснений; пояснение
 *   архива убрано.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    vm: DialerViewModel,
    onOpenConversation: (String) -> Unit,
    onOpenSection: (MainSection) -> Unit,
    onOpenDialpad: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenHelp: () -> Unit,
    onFakeCall: () -> Unit,
    /** Карточка абонента по ключу (contact:… / number:…) — из карточек действий. */
    onOpenCard: (String) -> Unit,
    onOpenBlockLists: () -> Unit,
    /** Найденное поиском сообщение (2.2.0): адрес и Message.key. */
    onOpenMessage: (String, String) -> Unit = { address, _ -> onOpenConversation(address) },
    /** Группа SMS (2.10.4) — её общая лента, по id. */
    onOpenGroup: (String) -> Unit = {},
    /** Редактор группы: id — изменить, null — новая. */
    onEditGroup: (String?) -> Unit = {},
    /** «В группу SMS» в карточках строки → «Новая группа» с этим номером (2.10.5). */
    onNewGroupWith: ((String) -> Unit)? = null,
    messagesVm: MessagesViewModel = hiltViewModel()
) {
    // Переписки — свой ViewModel; книга и настройки — общие с журналом
    val state by messagesVm.state.collectAsStateWithLifecycle()
    val dialer by vm.state.collectAsStateWithLifecycle()
    // «Мой контакт» в меню — как в журнале и контактах (2.4.0)
    val ownContact = com.ogneliss.dialer.ui.screens.rememberOwnContactEntry(vm, dialer.contacts) {
        onOpenCard(com.ogneliss.dialer.ui.screens.OWN_CARD_KEY)
    }
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val pinnedKeys by vm.smsPinned.collectAsStateWithLifecycle()
    /*
     * ВЫБОР И АРХИВ (2.1.0, автор: «долгое нажатие на портрет — режим выбора
     * с удалением и архивом»). Было: переписку можно было только удалить,
     * по одной. Стало: долгое нажатие на портрет включает выбор с этой
     * строкой; сверху — «Выбрать все», «В архив», «Удалить». Тело строки
     * по долгому нажатию — карточки, как раньше.
     *
     * Архив — тем же экраном: showArchive переключает список на архивные
     * переписки («Вернуть из архива» и «Удалить»). Отдельный маршрут не
     * нужен — строки, свайпы и подписи дней те же.
     */
    val archive by vm.smsArchived.collectAsStateWithLifecycle()
    val selection = rememberSelectionState<String>()
    var showArchive by rememberSaveable { mutableStateOf(false) }
    val pendingDeletion by messagesVm.pendingDeletion.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var menuOpen by remember { mutableStateOf(false) }
    /*
     * Поиск — полем на месте строки кнопок панели (ListPanel), как
     * в контактах; включается из «Ещё». Ищет по имени из книги, номеру
     * и тексту последнего сообщения.
     */
    val listSearch = rememberListSearch()
    val searching = listSearch.open
    val query = listSearch.query
    // «Новое сообщение» (2.1.3: поле «Кому» на месте панели, NewMessagePicker.kt)
    // переживает поворот: человек мог начать набирать
    var composeNew by rememberSaveable { mutableStateOf(false) }
    var composeQuery by rememberSaveable { mutableStateOf("") }
    val closeCompose = { composeNew = false; composeQuery = "" }
    // Папка (2.2.0): скрытая в настройках — снова «Все»
    var folderName by rememberSaveable { mutableStateOf(SmsFolder.ALL.name) }
    val visibleFolders = remember(state.folders) { state.folders.filter { it.second }.map { it.first } }
    val folder = SmsFolder.entries.firstOrNull { it.name == folderName }?.takeIf { it in visibleFolders } ?: SmsFolder.ALL
    // Поиск по тексту всех SMS (2.2.0) — модель ищет сообщения, экран — переписки
    LaunchedEffect(query) { messagesVm.search(query) }
    // Закрыли «Кому» сами — и пересылка отменена (2.2.0, SmsForward)
    val cancelCompose = { closeCompose(); SmsForward.pending = null }
    // «Переслать» из переписки — сразу «Кому» с текстом пересылки
    val forwarding = SmsForward.pending
    LaunchedEffect(forwarding, state.isDefaultSms) {
        if (forwarding != null && state.isDefaultSms) composeNew = true
    }
    /*
     * Удаление (2.1.0): сразу из списка, «Отменить» — в общем поле с кольцом
     * (DialerViewModel.notifyWithUndo), из хранилища — когда оно погаснет.
     * Закрепление и архив снимаются только у удалённых на самом деле.
     */
    fun deleteThreads(threads: List<MessagesViewModel.Thread>) = deleteThreadsWithUndo(vm, messagesVm, threads)
    // «Удалить переписку» из «⋮» переписки (Б14): тем же путём, с «Отменить»
    val deleteRequest = SmsThreadDelete.pending
    LaunchedEffect(deleteRequest, state.threads) {
        val address = deleteRequest ?: return@LaunchedEffect
        val thread = state.threads.firstOrNull { it.address == address } ?: return@LaunchedEffect
        SmsThreadDelete.pending = null
        deleteThreads(listOf(thread))
    }
    /*
     * Долгое нажатие — те же карточки действий, что в журнале (2.0.2):
     * номера с вызовом и SMS, «Позвонить», «Закрепить», «Блок», «Ещё».
     * Карточки встают у места касания (TouchAnchor).
     */
    var cardsFor by remember { mutableStateOf<MessagesViewModel.Thread?>(null) }
    // Действия с группой — шторкой по долгому нажатию (2.10.4)
    var groupActionsFor by remember { mutableStateOf<SmsGroup?>(null) }
    var cardsAnchorY by remember { mutableStateOf<Float?>(null) }
    val touchAnchor = rememberTouchAnchor()
    // Роль по просьбе человека («Вести SMS в Ogneliss») — отказ объясняется окном
    var roleHelp by remember { mutableStateOf<RoleAccess.Help?>(null) }
    val requestRole = rememberSmsRoleRequest { help ->
        messagesVm.refresh()
        roleHelp = help
    }

    // Вернулись из системного окна роли или настроек — перечитать
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) messagesVm.refresh()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Номер → контакт: точное E.164 и последние 10 цифр (как журнал)
    val byNumber = remember(dialer.contacts) { contactIndex(dialer.contacts) }
    fun contactOf(address: String): Contact? = contactIn(byNumber, address)

    /*
     * ЗАГОЛОВОК ПЕРЕПИСКИ — КАК В ЖУРНАЛЕ (2.11.8, 4PDA: «в журнале сразу видно, кто
     * звонил, а в SMS приходится сопоставлять номер»). Правила NoteDisplay: имя есть —
     * заметка второй строкой; имени нет — заметка вместо номера; нет ничего — номер.
     */
    val notes = dialer.notes
    fun rowDisplay(address: String, contact: Contact?): NoteDisplay.Result = NoteDisplay.resolve(
        displayName = contact?.displayName,
        note = notes[PhoneFormatter.toE164(address)]?.note,
        formattedNumber = PhoneFormatter.format(address)
    )
    fun rowTitle(address: String): String = rowDisplay(address, contactOf(address)).title

    /*
     * СВАЙПЫ (2.1.0) — свои, из «Настройки → SMS»: smsSwipeRight /
     * smsSwipeLeft и их дополнительные действия (до трёх — панель кнопок,
     * как в журнале). Порог, подсказка-иконка и выбор SIM — общие.
     *
     * «SMS» здесь открывает переписку сразу, не через выбор номера:
     * номер у переписки один. «Удалить» удаляет переписку (2.1.0 — сразу,
     * с «Отменить»): журнала у сообщений нет, а смысл жеста тот же.
     */
    val swipeController = rememberSwipeRevealController()
    val swipeTuning by vm.swipeTuning.collectAsStateWithLifecycle()
    val rightExtra by vm.smsSwipeRightExtra.collectAsStateWithLifecycle()
    val leftExtra by vm.smsSwipeLeftExtra.collectAsStateWithLifecycle()
    val swipeRight = settings.smsSwipeRight
    val swipeLeft = settings.smsSwipeLeft
    val rightMulti = swipeRight != SwipeAction.NONE && rightExtra.isNotEmpty()
    val leftMulti = swipeLeft != SwipeAction.NONE && leftExtra.isNotEmpty()
    val deleteLabel = stringResource(R.string.action_delete_thread)
    // Подпись «Удалить» вместо «Удалить из журнала» — у подсказки и кнопок панели
    val relabel: (RevealAction) -> RevealAction = { a ->
        if (a.icon == OgnelissIcons.Delete) a.copy(label = deleteLabel, description = deleteLabel) else a
    }
    val startHint = remember(swipeRight, deleteLabel) { vm.directActionAppearance(swipeRight)?.let(relabel) }
    val endHint = remember(swipeLeft, deleteLabel) { vm.directActionAppearance(swipeLeft)?.let(relabel) }
    val closeSwipesToken by vm.closeSwipes.collectAsStateWithLifecycle()
    LaunchedEffect(closeSwipesToken) { if (closeSwipesToken > 0) swipeController.closeAll() }
    // Из другого раздела — с начала, из переписки — где были (SectionScroll.kt)
    val listState = com.ogneliss.dialer.ui.components.rememberSectionListState()

    fun swipe(action: SwipeAction, thread: MessagesViewModel.Thread) {
        val dialable = thread.address.any { it.isDigit() } && thread.address.none { it.isLetter() }
        when {
            action == SwipeAction.NONE -> Unit
            action == SwipeAction.DELETE_FROM_LOG -> {
                swipeController.close()
                deleteThreads(listOf(thread))
            }
            // «SMS» по переписке — она сама; у буквенного отправителя тоже
            action == SwipeAction.SMS -> {
                swipeController.close()
                onOpenConversation(thread.address)
            }
            // Буквенный отправитель («Bank»): звонить и писать в мессенджер некуда
            !dialable -> swipeController.close()
            else -> vm.performSwipe(action, threadAsGroup(thread.address, contactOf(thread.address))) {
                swipeController.close()
            }
        }
    }

    // Удалённые с «Отменить» — не видны; пришло новое сообщение — переписка снова видна
    val visibleThreads = remember(state.threads, pendingDeletion) {
        if (pendingDeletion.isEmpty()) state.threads
        else state.threads.filterNot { t -> pendingDeletion[t.key]?.let { t.last.date <= it } == true }
    }
    /*
     * ГРУППЫ (2.10.4, SmsGroups): переписки участников — в своей группе, а в общем списке
     * вместо них одна строка группы. Архив, чёрный список и папки — только у остальных.
     */
    val groups by vm.smsGroups.collectAsStateWithLifecycle()
    // Полоса «Группы SMS» — один раз (2.11.14): несколько переписок, групп нет
    var groupsHintDone by remember { mutableStateOf(com.ogneliss.dialer.sms.SmsSettings.groupsHintDone(context)) }
    LaunchedEffect(groups.isNotEmpty()) {
        if (groups.isNotEmpty() && !groupsHintDone) {
            groupsHintDone = true
            com.ogneliss.dialer.sms.SmsSettings.markGroupsHintDone(context)
        }
    }
    // Одна полоса за раз: сверху уже просят стать телефоном по умолчанию — подождёт (2.11.14)
    val showGroupsHint = !groupsHintDone && !com.ogneliss.dialer.ui.LocalTopStripShown.current && groups.isEmpty() && query.isBlank() &&
        folder == SmsFolder.ALL && state.threads.size >= GROUPS_HINT_MIN_THREADS
    val memberIndex = remember(groups) { SmsGroups.index(groups) }
    val (groupedThreads, freeThreads) = remember(visibleThreads, memberIndex) {
        if (memberIndex.isEmpty()) emptyList<MessagesViewModel.Thread>() to visibleThreads
        else visibleThreads.partition { smsPinKey(it.address) in memberIndex }
    }
    // Адрес участника, как его хранит переписка («Bank», а не ключ «bank»)
    val memberAddress = remember(groupedThreads) { groupedThreads.associate { smsPinKey(it.address) to it.address } }
    val groupSummaries = remember(groups, groupedThreads, memberIndex) {
        val byGroup = groupedThreads.groupBy { memberIndex.getValue(smsPinKey(it.address)).id }
        groups.map { g ->
            val list = byGroup[g.id].orEmpty()
            GroupSummary(g, list.maxByOrNull { it.last.date }?.last, list.sumOf { it.unread })
        }
    }
    // Архивные — отдельно; новое сообщение возвращает переписку само (ArchiveRules)
    val (archivedThreads, unarchivedThreads) = remember(freeThreads, archive) {
        freeThreads.partition { ArchiveRules.isSmsArchived(smsPinKey(it.address), it.last.date, archive) }
    }
    /*
     * Чёрный список (2.8.5, SmsFolder.BLOCKED): переписки с заблокированными
     * номерами — только в папке «Заблокированные», в «Все», остальных папках
     * и поиске их нет.
     */
    val numberRules by vm.numberRules.collectAsStateWithLifecycle()
    // 2.9.22: правило одной SIM и правило со временем — по карте и времени последнего
    // сообщения переписки (RuleSim, RuleTime)
    val (blockedThreads, activeThreads) = remember(unarchivedThreads, numberRules, dialer.sims) {
        unarchivedThreads.partition { thread ->
            val slot = thread.last.subId?.let { id -> dialer.sims.firstOrNull { it.subscriptionId == id }?.slotIndex }
            val minute = com.ogneliss.dialer.data.RuleTime.minuteOf(thread.last.date)
            SmsFolders.isBlocked(thread.address, numberRules, slot, minute)
        }
    }
    // Непрочитанные по папкам — числом справа в списке папок (2.2.0)
    val folderUnread = remember(activeThreads, visibleFolders, byNumber, groupSummaries) {
        visibleFolders.associateWith { f ->
            if (f == SmsFolder.STARRED || f == SmsFolder.ALL || f == SmsFolder.BLOCKED) 0
            else activeThreads.count { t -> t.unread > 0 && SmsFolders.matches(f, t.address, contactOf(t.address) != null, t.unread) } +
                // Группа с непрочитанными — в «Непрочитанных» одной строкой
                (if (f == SmsFolder.UNREAD) groupSummaries.count { !it.group.hidden && it.unread > 0 } else 0)
        }
    }
    // Папки — шторкой «Фильтры» из меню (2.9.36; были «Папками» меню, разбор у SmsFolderSheet)
    var foldersOpen by remember { mutableStateOf(false) }
    if (foldersOpen) {
        SmsFolderSheet(
            folders = visibleFolders,
            current = folder,
            unread = folderUnread,
            onSelect = { selection.clear(); folderName = it.name },
            onDismiss = { foldersOpen = false },
            // Группы — все, со скрытыми (2.10.4): скрытую открывают отсюда
            groups = if (state.isDefaultSms) groupSummaries else emptyList(),
            onOpenGroup = { foldersOpen = false; onOpenGroup(it.id) },
            onNewGroup = if (state.isDefaultSms) { { foldersOpen = false; onEditGroup(null) } } else null
        )
    }
    // Папка — только у общего списка; в архиве и при поиске — все переписки
    val inFolder = if (showArchive || query.isNotBlank() || folder == SmsFolder.ALL) null else folder
    val source = remember(showArchive, archivedThreads, activeThreads, blockedThreads, inFolder, byNumber) {
        val base = if (showArchive) archivedThreads else activeThreads
        when (inFolder) {
            null -> base
            SmsFolder.BLOCKED -> blockedThreads
            else -> base.filter { SmsFolders.matches(inFolder, it.address, contactOf(it.address) != null, it.unread) }
        }
    }
    val shown = remember(source, query, byNumber) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) source
        else source.filter { t ->
            val name = contactOf(t.address)?.displayName.orEmpty()
            name.lowercase().contains(q) || t.address.contains(q) || t.last.body.lowercase().contains(q)
        }
    }
    // Закреплённые — в порядке закрепления; остальные — по дням
    /*
     * Все переписки закреплённого номера, а не одна: «8 912…» и «+7 912…»
     * хранилище может держать двумя разговорами, а ключ закрепления у них
     * один. associateBy оставлял последний, и второй пропадал отовсюду.
     */
    val pinnedThreads = remember(shown, pinnedKeys, showArchive) {
        // В архиве закреплённых сверху нет: там всё — по дням
        if (showArchive) emptyList()
        else {
            val order = pinnedKeys.withIndex().associate { (i, k) -> k to i }
            shown.filter { smsPinKey(it.address) in order }
                .sortedBy { order.getValue(smsPinKey(it.address)) }
        }
    }
    val pinnedSet = remember(pinnedKeys) { pinnedKeys.toSet() }
    // Переписки без уведомлений (2.11.13); с 2.12.4 — в модели: те же строки есть в журнале-беседе
    val mutedSet = state.muted
    /*
     * Группы в общем списке (2.10.4): не в архиве и не в папках — кроме «Непрочитанных»;
     * скрытые — только в «Фильтрах». Поиск находит группу по названию и по участникам.
     */
    val shownGroups = remember(groupSummaries, showArchive, inFolder, folder, query, byNumber, memberAddress) {
        val q = query.trim().lowercase()
        when {
            showArchive -> emptyList()
            q.isNotEmpty() -> groupSummaries.filter { s ->
                s.group.name.lowercase().contains(q) || s.group.members.any { k ->
                    val address = memberAddress[k] ?: k
                    contactOf(address)?.displayName.orEmpty().lowercase().contains(q) || address.lowercase().contains(q)
                }
            }
            inFolder == null && folder == SmsFolder.ALL -> groupSummaries.filterNot { it.group.hidden }
            inFolder == SmsFolder.UNREAD -> groupSummaries.filter { !it.group.hidden && it.unread > 0 }
            else -> emptyList()
        }
    }
    // Закреплённые группы — над закреплёнными переписками
    val pinnedEntries: List<SmsListEntry> = remember(pinnedThreads, shownGroups) {
        shownGroups.filter { it.group.pinned }.map { SmsListEntry.Group(it) } + pinnedThreads.map { SmsListEntry.Chat(it) }
    }
    val days = remember(shown, pinnedSet, showArchive, shownGroups) {
        val now = System.currentTimeMillis()
        val chats = shown.filterNot { !showArchive && smsPinKey(it.address) in pinnedSet }.map { SmsListEntry.Chat(it) }
        val loose = shownGroups.filterNot { it.group.pinned }.map { SmsListEntry.Group(it) }
        (chats + loose)
            .groupBy { JournalDays.dayStart(it.date, now) }
            .map { (day, list) -> day to (if (loose.isEmpty()) list else list.sortedByDescending { it.date }) }
            .sortedByDescending { it.first }
    }
    // «↑ N новых» (2.12.4): непрочитанные, пришедшие, пока список прокручен. Поиск и архив — не лента
    val feed = remember(shown, shownGroups) { SmsFeed(shown, shownGroups) }
    val seenNewest = com.ogneliss.dialer.ui.components.rememberSeenNewest(listState, feed.newest, counting = !showArchive && query.isBlank())
    val newThreads = remember(feed, seenNewest) { feed.unreadSince(seenNewest) }
    // Подписи дней — на языке приложения, как в журнале
    val dayLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val todayText = stringResource(R.string.date_group_today)
    val yesterdayText = stringResource(R.string.date_group_yesterday)
    val dayLabels = remember(days, dayLocale, todayText, yesterdayText) {
        val now = System.currentTimeMillis()
        val dayMonth = android.text.format.DateFormat.getBestDateTimePattern(dayLocale, "dMMMM")
        val dayMonthYear = android.text.format.DateFormat.getBestDateTimePattern(dayLocale, "dMMMMy")
        days.associate { (day, _) ->
            day to JournalDays.label(day, now, dayLocale, todayText, yesterdayText, dayMonth, dayMonthYear)
        }
    }
    val pinnedHeader = stringResource(R.string.pinned_header)
    val dayOfKey = remember(days) {
        buildMap { days.forEach { (day, list) -> list.forEach { put(it.key, day) } } }
    }
    val labelForKey: (Any) -> String? = remember(dayOfKey, dayLabels, pinnedHeader) {
        { key ->
            val k = key as? String
            when {
                k == null -> null
                k.startsWith("pin_") -> pinnedHeader
                else -> dayOfKey[k]?.let { dayLabels[it] }
            }
        }
    }

    // Перелистывание по панели (настройка): вправо — журнал, влево — контакты
    val swipeNav = settings[SwitchSetting.PANEL_SWIPE_NAV]

    fun selectedThreads(): List<MessagesViewModel.Thread> = shown.filter { threadKey(it) in selection.selected }
    /*
     * «Назад»: сперва снять выбор, потом выйти из архива. Объявленный позже спрашивается
     * первым, поэтому порядок здесь — от последнего шага к первому.
     *
     * 2.9.26 (обзор порядка «Назад», техдолг, этап 6):
     *  - поиск — самым нижним: раньше у него обработчика не было вовсе, и «Назад» при
     *    открытом поиске сворачивало приложение (SMS — корень раздела), а поиск оставался
     *    открытым до следующего раза. В архиве поля поиска нет — выход из архива раньше;
     *  - новое сообщение — только когда нет выбора: панель показывает выбор поверх поля
     *    «Кому», и «Назад» не должно отменять то, чего на экране не видно (с черновиком
     *    пересылки).
     */
    BackHandler(enabled = searching, onBack = listSearch::close)
    BackHandler(enabled = showArchive && !selection.isActive) { showArchive = false }
    BackHandler(enabled = selection.isActive) { selection.clear() }
    BackHandler(enabled = composeNew && !selection.isActive) { cancelCompose() }

    // Подсказки «Кому»: недавние переписки и контакты под запрос (NewMessage)
    val composeRecents = remember(composeNew, state.threads, byNumber) {
        if (!composeNew) emptyList()
        else NewMessage.recents(
            state.threads.sortedByDescending { it.last.date }.map { it.address },
            contactOf = { contactOf(it) }
        )
    }
    val composeMatches = remember(composeNew, composeQuery, dialer.contacts) {
        if (!composeNew) emptyList() else NewMessage.suggestions(composeQuery, dialer.contacts)
    }
    val pickRecipient: (String) -> Unit = { number ->
        closeCompose()
        onOpenConversation(number)
    }

    // Лента под островом нижней панели — для размытия под ним (PanelIsland.kt)
    val panelBackdrop = rememberPanelBackdrop(OgnelissTheme.pageColor(PageTone.TINTED))
    // Полоса под системной навигацией — цвета страницы, как у настроек
    PageTintsNavBar()
    Scaffold(
        containerColor = OgnelissTheme.pageColor(PageTone.TINTED),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            when {
                /*
                 * Шапка раздела — как в Ogneliss Mail (2.2.1, SectionTopBar):
                 * название открытой папки («SMS» — все), поиск и действия над
                 * списком. Папку меняют в «Меню» — как в почте. В режиме
                 * «Кому» шапки нет: экран занят подсказками.
                 */
                !showArchive && !composeNew -> SectionTopBar(
                    title = stringResource(if (folder == SmsFolder.ALL) R.string.nav_messages else smsFolderLabel(folder)),
                    subtitle = if (folder == SmsFolder.ALL) null else stringResource(R.string.nav_messages),
                    // Поиск — в меню (2.4.0, как в журнале и контактах)
                    menu = if (state.isDefaultSms) listOf(
                        TopBarMenuItem(
                            if (selection.isActive) OgnelissIcons.Close else OgnelissIcons.Checklist,
                            stringResource(if (selection.isActive) R.string.selection_exit else R.string.selection_start)
                        ) { if (selection.isActive) selection.clear() else selection.startEmpty() },
                        TopBarMenuItem(OgnelissIcons.Archive, stringResource(R.string.archive_title)) {
                            selection.clear(); showArchive = true
                        },
                        // 2.10.4: группа SMS — как чат (SmsGroups)
                        TopBarMenuItem(OgnelissIcons.Groups, stringResource(R.string.sms_group_new)) {
                            selection.clear(); onEditGroup(null)
                        }
                    ) else emptyList(),
                    // 2.9.2: «Меню» и в «⋮» — его можно убрать с панели (PanelSlots)
                    onOpenMenu = { menuOpen = true }
                )
                // Архив — своей строкой заголовка со стрелкой назад
                showArchive -> com.ogneliss.dialer.ui.components.ScreenTopBar(
                    title = stringResource(R.string.archive_title),
                    onBack = { showArchive = false }
                )
            }
        },
        /*
         * Плавающей «Написать» больше нет (2.1.3, автор: «кнопку „Написать“
         * лучше менять на клавиатуру, а не сбоку»): она в центре панели
         * (PanelCenter) и не закрывает время последней строки.
         */
        /*
         * Та же панель, что у журнала и контактов: Журнал · SMS ·
         * клавиатура · Контакты · Ещё. Клавиатура набора живёт в журнале —
         * кнопка открывает её там.
         */
        bottomBar = {
            WithPanelBackdrop(panelBackdrop) {
                // Режим выбора (2.1.1): действия внизу, на месте панели разделов —
                // сверху панель сдвигала список (автор, 09.11.2026; Д2)
                if (selection.isActive) SelectionBottomBar(
                    count = selection.count,
                    onClose = { selection.clear() },
                    onSelectAll = { selection.selectAll(shown.map { threadKey(it) }) },
                    // В списке — «В архив», в архиве — «Вернуть из архива»
                    onArchive = if (showArchive) null else {
                        {
                            vm.archiveSms(selectedThreads().associate { it.address to it.last.date })
                            selection.clear()
                        }
                    },
                    onUnarchive = if (!showArchive) null else {
                        {
                            vm.unarchiveSms(selectedThreads().map { it.address })
                            selection.clear()
                        }
                    },
                    onDelete = {
                        val chosen = selectedThreads()
                        selection.clear()
                        deleteThreads(chosen)
                    }
                )
                // Новое сообщение: поле «Кому» на месте панели, над клавиатурой
                else if (composeNew) NewMessageBar(
                    value = composeQuery,
                    onValueChange = { composeQuery = it },
                    canGo = NewMessage.target(composeQuery, composeMatches) != null,
                    onGo = { NewMessage.target(composeQuery, composeMatches)?.let(pickRecipient) },
                    onClose = cancelCompose
                )
                // В архиве панели разделов нет: из него возвращаются стрелкой
                else if (!showArchive) ListPanel(
                    section = MainSection.MESSAGES,
                    // «Написать» — в центре панели (2.1.3). Без роли SMS пишут
                    // в приложении SMS человека — открываем его
                    center = PanelCenter(OgnelissIcons.Edit, R.string.messages_new, R.string.bar_center_write) {
                        if (state.isDefaultSms) composeNew = true
                        else com.ogneliss.dialer.sms.SmsRole.openCompanionApp(context)
                    },
                    onOpenSection = onOpenSection,
                    // Открыта папка — метка на «Меню», как у фильтра журнала и контактов (2.9.36)
                    filterActive = folder != SmsFolder.ALL,
                    onDialpad = onOpenDialpad,
                    searching = searching,
                    searchQuery = query,
                    searchHint = stringResource(R.string.messages_search_hint),
                    onSearchChange = { listSearch.query = it },
                    onCloseSearch = listSearch::close,
                    onMenu = { menuOpen = true },
                    onSwipeRight = if (swipeNav) { { onOpenSection(MainSection.JOURNAL) } } else null,
                    onSwipeLeft = if (swipeNav) { { onOpenSection(MainSection.CONTACTS) } } else null,
                    menuContent = {
                        // Пункты — как у журнала и контактов, тем же окном (OverflowMenu)
                        val pinContext = androidx.compose.ui.platform.LocalContext.current
                        val pinToHome: (() -> Unit)? = if (com.ogneliss.dialer.widget.SectionWidgets.pinSupported(pinContext)) {
                            { menuOpen = false; com.ogneliss.dialer.widget.SectionWidgets.requestPin(pinContext, com.ogneliss.dialer.ui.components.MainSection.MESSAGES) }
                        } else null
                        OverflowMenu(
                            expanded = menuOpen,
                            onDismiss = { menuOpen = false },
                            settings = settings,
                            // «Мой контакт» — как в журнале и контактах (2.4.0): плитки одни во всех разделах
                            ownNumber = ownContact.number,
                            ownPhotoUri = ownContact.photoUri,
                            onOwnNumber = { menuOpen = false; ownContact.open() },
                            onThemeToggle = {
                                vm.setChoice(
                                    "theme",
                                    if (settings.theme == ThemeMode.DARK) ThemeMode.LIGHT.name else ThemeMode.DARK.name
                                )
                                menuOpen = false
                            },
                            onSettings = { menuOpen = false; onOpenSettings() },
                            onFakeCall = { menuOpen = false; onFakeCall() },
                            onNotes = { menuOpen = false; onOpenNotes() },
                            onReminders = { menuOpen = false; onOpenReminders() },
                            // 2.9.2: «Контакты» строкой меню, если их убрали с панели
                            onContacts = { menuOpen = false; onOpenSection(MainSection.CONTACTS) },
                            onHelp = { menuOpen = false; onOpenHelp() },
                            // 2.1.0: значок «SMS» со счётчиком на главный экран (SectionWidgets)
                            onPinToHome = pinToHome,
                            /*
                             * Папки — шторкой «Фильтры» у поиска (2.9.36; были «Папками» меню
                             * с 2.2.0), «Архив» — строкой «Инструментов» (2.8.7 — последней папкой).
                             * Без роли SMS списка нет — нет ни фильтров, ни архива.
                             */
                            onArchive = if (state.isDefaultSms) {
                                { menuOpen = false; selection.clear(); showArchive = true }
                            } else null,
                            onFilters = if (state.isDefaultSms) { { menuOpen = false; foldersOpen = true } } else null,
                            filtersCount = if (folder != SmsFolder.ALL) 1 else 0,
                            onSearch = if (state.isDefaultSms) { { menuOpen = false; listSearch.start() } } else null
                        )
                    }
                )
            }
        }
    ) { pad ->
        if (composeNew) {
            Column(Modifier.fillMaxSize().padding(pad)) {
                // Что пересылается — строкой сверху (2.2.0)
                forwarding?.let { ForwardPreview(it) }
                // Подсказки — снизу вверх, первая — у поля (NewMessagePicker.kt)
                NewMessageSuggestions(
                    query = composeQuery,
                    suggestions = composeMatches,
                    recents = composeRecents,
                    onPick = pickRecipient,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        } else {
            // Снизу — без поля: лента уходит под остров панели и берёт его высоту
            // внутренним отступом (PanelIsland.kt, 13.12.2026)
            val clearance = pad.calculateBottomPadding()
            Column(Modifier.fillMaxSize().padding(pad.withoutBottom())) {
                /*
                 * Полоса сверху (2.1.0) — только критичное, что исправит лишь
                 * человек (SmsHealth): уведомления о SMS выключены, автозапуск
                 * MIUI запрещён. Иначе — один раз «разрешите автозапуск» там,
                 * где его не проверить. В архиве и при выборе — без полос.
                 */
                if (state.isDefaultSms && !showArchive && !selection.isActive) {
                    state.problem?.let { problem ->
                        SmsProblemStrip(problem) {
                            com.ogneliss.dialer.sms.SmsHealth.fix(context, problem)
                        }
                    } ?: run {
                        if (state.autostartHint) {
                            AutostartHintStrip(
                                onOpen = {
                                    messagesVm.dismissAutostartHint()
                                    com.ogneliss.dialer.util.AutoStart.open(context)
                                },
                                onDismiss = messagesVm::dismissAutostartHint
                            )
                        } else if (showGroupsHint) {
                            /*
                             * ГРУППЫ SMS — ОДИН РАЗ (2.11.14). Про группы знали только те, кто
                             * заглянул в «⋮» или в карточки действий. Полоса — когда переписок
                             * уже несколько, а групп нет; по одной за раз с полосой автозапуска.
                             */
                            Strip(
                                text = stringResource(R.string.sms_groups_hint),
                                icon = OgnelissIcons.Groups,
                                action = stringResource(R.string.sms_group_new),
                                onAction = {
                                    groupsHintDone = true
                                    com.ogneliss.dialer.sms.SmsSettings.markGroupsHintDone(context)
                                    onEditGroup(null)
                                },
                                critical = false,
                                onDismiss = {
                                    groupsHintDone = true
                                    com.ogneliss.dialer.sms.SmsSettings.markGroupsHintDone(context)
                                }
                            )
                        }
                    }
                }
            Box(Modifier.weight(1f).fillMaxWidth().panelBackdropSource(panelBackdrop)) {
                /*
                 * Три состояния: нет роли SMS — приложение SMS человека и роль
                 * по просьбе; роль есть, переписок нет — значок и строка по центру
                 * (поиск ничего не нашёл — пусто); иначе список. Пока идёт первое
                 * чтение — пусто, без мигания «сообщений нет».
                 */
                if (!state.isDefaultSms && !state.loading) {
                    Box(Modifier.padding(bottom = clearance)) {
                        CompanionBlock(
                            companion = state.companion,
                            onOpenCompanion = { com.ogneliss.dialer.sms.SmsRole.openCompanionApp(context) },
                            onUseHere = requestRole
                        )
                    }
                } else if (folder == SmsFolder.STARRED && !showArchive && query.isBlank()) {
                    // Избранное (2.2.0): не переписки, а отмеченные сообщения
                    StarredList(
                        starred = state.starred,
                        titleOf = { address -> rowTitle(address) },
                        onOpen = { e -> onOpenMessage(e.address, e.msgKey) },
                        onUnstar = { e -> messagesVm.unstar(e.msgKey) },
                        bottomPadding = clearance
                    )
                } else if (shown.isEmpty() && shownGroups.isEmpty() && state.found.isEmpty() && !state.loading &&
                    (showArchive || archivedThreads.isEmpty() || query.isNotBlank() || inFolder != null)
                ) {
                    // Пустой общий список при непустом архиве — не «пусто»: сверху строка «Архив · N»
                    // 2.11.14: и папка, и поиск без результата — словами: белый экран читался как
                    // «ещё грузится» или «сломалось»
                    Box(Modifier.padding(bottom = clearance)) {
                        if (query.isBlank()) MessagesEmpty(archive = showArchive)
                        else if (!state.searching) EmptyState(EmptyReason.NoSearchResults(query.trim()))
                    }
                } else {
                    @Composable
                    fun ThreadItem(thread: MessagesViewModel.Thread, rowKey: String, position: GroupPosition) {
                        val contact = contactOf(thread.address)
                        val pinned = smsPinKey(thread.address) in pinnedSet
                        // Номер переписки как запись журнала — для кнопок панели
                        val group = remember(thread.address, contact) { threadAsGroup(thread.address, contact) }
                        val slot = thread.last.subId?.let { id -> dialer.sims.firstOrNull { it.subscriptionId == id }?.slotIndex }
                        val selected = if (selection.isActive) selection.isSelected(threadKey(thread))
                            else com.ogneliss.dialer.ui.isOpenedBeside(com.ogneliss.dialer.ui.smsRowKey(thread.address))
                        // В режиме выбора касание отмечает строку (2.1.0)
                        val onRowClick: () -> Unit = {
                            when {
                                selection.isActive -> selection.toggle(threadKey(thread))
                                swipeController.isOpen(rowKey) -> swipeController.close()
                                else -> onOpenConversation(thread.address)
                            }
                        }
                        Column(Modifier.listCard(position)) {
                            if (position == GroupPosition.MIDDLE || position == GroupPosition.LAST) {
                                Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                                    RowDivider(Modifier.padding(start = Space.l + LocalAppearance.current.avatarSize + Space.m))
                                }
                            }
                            SwipeRevealRow(
                                key = rowKey,
                                controller = swipeController,
                                startActions = if (rightMulti) {
                                    remember(rowKey, swipeRight, rightExtra, dialer.sims, group, deleteLabel) {
                                        vm.revealActionsFor(swipeRight, rightExtra, group, dialer.sims) { swipe(it, thread) }
                                            .map(relabel)
                                    }
                                } else emptyList(),
                                endActions = if (leftMulti) {
                                    remember(rowKey, swipeLeft, leftExtra, dialer.sims, group, deleteLabel) {
                                        vm.revealActionsFor(swipeLeft, leftExtra, group, dialer.sims) { swipe(it, thread) }
                                            .map(relabel)
                                    }
                                } else emptyList(),
                                // «Нет действия» или панель — прямого действия в эту сторону нет
                                onDirectStart = if (swipeRight == SwipeAction.NONE || rightMulti) null
                                else { { swipe(swipeRight, thread) } },
                                onDirectEnd = if (swipeLeft == SwipeAction.NONE || leftMulti) null
                                else { { swipe(swipeLeft, thread) } },
                                directStartAction = startHint,
                                directEndAction = endHint,
                                tuning = swipeTuning,
                                listScrolling = listState.isScrollInProgress
                            ) {
                                val display = rowDisplay(thread.address, contact)
                                ThreadRow(
                                    thread = thread,
                                    draft = state.drafts[smsPinKey(thread.address)],
                                    title = display.title,
                                    note = display.subtitle?.takeUnless { display.titleFromNote },
                                    titleFromNote = display.titleFromNote,
                                    photoUri = contact?.photoUri,
                                    initialsFrom = contact?.displayName,
                                    pinned = pinned,
                                    muted = smsPinKey(thread.address) in mutedSet,
                                    // Карта — только при двух и больше: с одной выбирать не из чего
                                    simSlot = slot.takeIf { dialer.sims.size > 1 },
                                    selectionActive = selection.isActive,
                                    selected = selected,
                                    // Портрет: короткое — как строка, долгое — выбор с этой строкой (2.1.0)
                                    onAvatarClick = onRowClick,
                                    onAvatarLongClick = {
                                        swipeController.close()
                                        selection.start(threadKey(thread))
                                    },
                                    // Касание — переписка (раскрытая строка — закрыть); долгое — карточки.
                                    // В режиме выбора оба отмечают строку
                                    modifier = Modifier
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.secondaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .combinedClickable(
                                            onClick = onRowClick,
                                            onLongClick = {
                                                if (selection.isActive) selection.toggle(threadKey(thread))
                                                else {
                                                    swipeController.close()
                                                    cardsAnchorY = touchAnchor.screenY
                                                    cardsFor = thread
                                                }
                                            },
                                            onLongClickLabel = if (selection.isActive) null else stringResource(R.string.a11y_record_actions)
                                        )
                                        .then(
                                            if (selection.isActive) Modifier else Modifier.swipeA11yActions(
                                                listOf(
                                                    CustomAccessibilityAction(stringResource(R.string.a11y_avatar_select)) {
                                                        selection.start(threadKey(thread))
                                                        true
                                                    }
                                                )
                                            )
                                        )
                                        .semantics { if (selection.isActive || selected) this.selected = selected }
                                )
                            }
                        }
                    }

                    /*
                     * Строка группы (2.10.4) — как строка переписки: значок группы, название,
                     * «Имя: последнее сообщение», время и непрочитанные. Касание — общая лента
                     * группы, долгое — её действия. Свайпов нет: номера у группы нет.
                     */
                    @Composable
                    fun GroupItem(summary: GroupSummary, position: GroupPosition) {
                        val group = summary.group
                        val row = remember(summary) { summary.asThread() }
                        val last = summary.last
                        val memberNames = remember(group.members, memberAddress, byNumber, notes) {
                            group.members.joinToString(", ") { k -> rowTitle(memberAddress[k] ?: k) }
                        }
                        // Кто прислал последнее: имя из книги (первое слово), заметка или номер
                        val sender = last?.takeUnless { it.outgoing }?.let { m ->
                            contactOf(m.address)?.displayName?.substringBefore(' ') ?: rowTitle(m.address)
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
                                    .background(
                                        // Открыта справа от списка (2.12.0, планшет)
                                        if (com.ogneliss.dialer.ui.isOpenedBeside(com.ogneliss.dialer.ui.smsGroupRowKey(group.id)))
                                            MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .combinedClickable(
                                        // В режиме выбора группа не отмечается: выбор — у переписок
                                        onClick = { if (!selection.isActive) onOpenGroup(group.id) },
                                        onLongClick = { if (!selection.isActive) groupActionsFor = group },
                                        onLongClickLabel = if (selection.isActive) null else stringResource(R.string.sms_message_actions)
                                    )
                            )
                        }
                    }

                    @Composable
                    fun EntryItem(entry: SmsListEntry, rowKey: String, position: GroupPosition) = when (entry) {
                        is SmsListEntry.Chat -> ThreadItem(entry.thread, rowKey, position)
                        is SmsListEntry.Group -> GroupItem(entry.summary, position)
                    }

                    /*
                     * Щипок (2.11.13, как в Mail): свести — «Непрочитанные», развести — «Все».
                     * Папка «Непрочитанные» скрыта в настройках — сведение ничего не делает.
                     */
                    val pinchFilter = com.ogneliss.dialer.ui.components.rememberPinchFilter(
                        onPinchIn = {
                            (SmsFolder.UNREAD in visibleFolders && folder != SmsFolder.UNREAD)
                                .also { if (it) folderName = SmsFolder.UNREAD.name }
                        },
                        onPinchOut = {
                            (folder != SmsFolder.ALL).also { if (it) folderName = SmsFolder.ALL.name }
                        }
                    )
                    ListCards {
                    LazyColumn(
                        // Тень у края прокрутки (2.1.2, Д7 — как в Mail)
                        // Снизу тени нет: лента уходит под остров (PanelIsland)
                        Modifier.fillMaxSize().trackTouch(touchAnchor).scrollEdgeFade(listState, bottomEdge = false)
                            .then(pinchFilter)
                            // Выбор протягиванием по кружкам (2.1.3, DragSelect)
                            .dragSelect(selection, listState) { key ->
                                (key as? String)?.removePrefix("pin_")?.takeIf { it.startsWith("thread:") }
                            },
                        state = listState,
                        contentPadding = PaddingValues(top = Space.xs, bottom = clearance + Space.l)
                    ) {
                        // «Архив · N» — первой строкой, только когда архив не пуст (2.1.0)
                        if (!showArchive && !selection.isActive && query.isBlank() && inFolder == null && archivedThreads.isNotEmpty()) {
                            item(key = "archive_row", contentType = "archive_row") {
                                ArchiveEntryRow(archivedThreads.size) { showArchive = true }
                            }
                        }
                        // 2.1.0: пояснение «новое сообщение вернёт переписку» над архивом убрано
                        if (pinnedEntries.isNotEmpty()) {
                            item(key = "pinned_header", contentType = "date_header") {
                                LetterHeader(pinnedHeader)
                            }
                            itemsIndexed(pinnedEntries, key = { _, e -> "pin_" + e.key }, contentType = { _, e -> entryType(e) }) { i, e ->
                                EntryItem(e, "pin_" + e.key, GroupPosition.of(i, pinnedEntries.size))
                            }
                        }
                        days.forEach { (day, list) ->
                            item(key = "day_$day", contentType = "date_header") {
                                val dayText = dayLabels[day].orEmpty()
                                SectionBand(dayText, description = dayText.replace(" · ", ", "))
                            }
                            itemsIndexed(list, key = { _, e -> e.key }, contentType = { _, e -> entryType(e) }) { i, e ->
                                EntryItem(e, e.key, GroupPosition.of(i, list.size))
                            }
                        }
                        // Поиск по тексту (2.2.0): найденные сообщения — под переписками
                        if (query.isNotBlank() && state.found.isNotEmpty() && !selection.isActive) {
                            item(key = "found_header", contentType = "date_header") {
                                LetterHeader(stringResource(R.string.messages_found_header))
                            }
                            itemsIndexed(state.found, key = { _, m -> "found_" + m.key }, contentType = { _, _ -> "found" }) { i, m ->
                                FoundMessageRow(
                                    position = GroupPosition.of(i, state.found.size),
                                    message = m,
                                    title = rowTitle(m.address),
                                    query = query,
                                    onClick = { onOpenMessage(m.address, m.key) }
                                )
                            }
                        }
                    }
                    }

                    // Плавающая дата — как в журнале: день верхней строки при прокрутке
                    FloatingDatePill(
                        listState = listState,
                        labelForKey = labelForKey,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.s)
                    )
                    // «Наверх» и «↑ N новых» — как в журнале, под плавающей датой (2.12.4)
                    com.ogneliss.dialer.ui.components.ScrollToTopPill(
                        listState,
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = (Space.xxl + Space.m) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)),
                        newCount = newThreads
                    )
                }
            }
        }
        }
    }

    cardsFor?.let { thread ->
        ThreadActionCards(
            thread = thread,
            contact = contactOf(thread.address),
            vm = vm,
            messagesVm = messagesVm,
            anchorY = cardsAnchorY,
            onOpenCard = onOpenCard,
            onOpenBlockLists = onOpenBlockLists,
            onNewSmsGroup = onNewGroupWith,
            onDismiss = { cardsFor = null }
        )
    }

    groupActionsFor?.let { g ->
        GroupActionsSheet(
            group = g,
            onPin = { vm.setSmsGroupPinned(g.id, !g.pinned) },
            onHide = { vm.setSmsGroupHidden(g.id, !g.hidden) },
            onEdit = { onEditGroup(g.id) },
            // Удалить — сразу, с «Отменить» (ArchivePart.deleteSmsGroup)
            onDelete = { vm.deleteSmsGroup(g.id) },
            onDismiss = { groupActionsFor = null }
        )
    }

    roleHelp?.let { help -> RoleHelpDialog(help) { roleHelp = null } }
}

/**
 * Удалить переписки: сразу из списка, с «Отменить»; закрепление и место в архиве снимаются только
 * у удалённых на самом деле. Общее у раздела SMS и журнала-беседы (2.12.4).
 */
internal fun deleteThreadsWithUndo(
    vm: DialerViewModel,
    messagesVm: MessagesViewModel,
    threads: List<MessagesViewModel.Thread>
) {
    if (threads.isEmpty()) return
    val (commit, undo) = messagesVm.deleteWithUndo(threads) { deleted ->
        vm.forgetSmsThreads(deleted.map { it.address })
    }
    vm.notifyWithUndo(
        textRes = if (threads.size == 1) R.string.msg_sms_thread_deleted else R.string.msg_sms_threads_deleted,
        arg = if (threads.size == 1) null else threads.size.toString(),
        onTimeout = commit,
        undo = undo
    )
}

/**
 * Действия переписки по долгому нажатию — те же карточки, что у строки журнала. 2.12.4: отдельно
 * от экрана — строка переписки есть и в журнале-беседе.
 */
@Composable
internal fun ThreadActionCards(
    thread: MessagesViewModel.Thread,
    contact: Contact?,
    vm: DialerViewModel,
    messagesVm: MessagesViewModel,
    anchorY: Float?,
    onOpenCard: (String) -> Unit,
    onOpenBlockLists: () -> Unit,
    onNewSmsGroup: ((String) -> Unit)?,
    onDismiss: () -> Unit
) {
    val sms by messagesVm.state.collectAsStateWithLifecycle()
    val pinnedSms by vm.smsPinned.collectAsStateWithLifecycle()
    val key = smsPinKey(thread.address)
    RecordActionCards(
        group = remember(thread.address, contact) { threadAsGroup(thread.address, contact) },
        vm = vm,
        anchorY = anchorY,
        origin = CardsOrigin.MESSAGES,
        onOpenCard = {
            onDismiss()
            onOpenCard(contact?.let { "contact:${it.id}" } ?: "number:${thread.address}")
        },
        onOpenBlockLists = { onDismiss(); onOpenBlockLists() },
        onDeleteThread = { onDismiss(); deleteThreadsWithUndo(vm, messagesVm, listOf(thread)) },
        smsPinned = key in pinnedSms,
        onToggleSmsPin = { vm.toggleSmsPin(thread.address) },
        smsMuted = key in sms.muted,
        onToggleSmsMute = { messagesVm.setMuted(thread.address, key !in sms.muted) },
        onNewSmsGroup = onNewSmsGroup,
        onDismiss = onDismiss
    )
}

/** Ключ строки ленты (MessagesViewModel.Thread.key). */
private fun threadKey(t: MessagesViewModel.Thread): String = t.key

/** Вид строки для переиспользования в LazyColumn: переписка и группа — разные. */
private fun entryType(e: SmsListEntry): String = when (e) {
    is SmsListEntry.Chat -> "thread"
    is SmsListEntry.Group -> "group"
}

private val UNREAD_DOT = 10.dp
/** Точка ложится на край круга портрета, а не висит в углу квадрата. */
private val UNREAD_DOT_INSET = 3.dp
/** Значок «не отправлено» в строке списка (2.9.33). */
private val FAILED_ICON = 18.dp

/**
 * Строка переписки — как строка журнала (2.1.0): те же поля по плотности
 * списков, фон строки и размеры. Было: своя высота 72 dp и поля экрана —
 * строки SMS выглядели крупнее и «другими» рядом с журналом.
 */
@Composable
internal fun ThreadRow(
    thread: MessagesViewModel.Thread,
    /** Недописанное (2.2.0): «Черновик: …» вместо последнего сообщения. */
    draft: String? = null,
    title: String,
    photoUri: String?,
    initialsFrom: String?,
    pinned: Boolean,
    simSlot: Int?,
    modifier: Modifier,
    /** Без уведомлений (2.11.13): перечёркнутый колокольчик у имени. */
    muted: Boolean = false,
    /** Режим выбора (2.1.0): кружок вместо портрета, как в журнале. */
    selectionActive: Boolean = false,
    selected: Boolean = false,
    onAvatarClick: () -> Unit = {},
    /** Долгое нажатие на портрет — режим выбора с этой строкой (2.1.0). */
    onAvatarLongClick: (() -> Unit)? = null,
    /** Свой портрет вместо фото (2.10.4: значок группы). */
    avatar: (@Composable () -> Unit)? = null,
    /** Кто прислал последнее (группа, 2.10.4): строка «Имя: текст». */
    sender: String? = null,
    /** Строка вместо последнего сообщения: у группы без переписок — участники. */
    emptyLine: String? = null,
    /**
     * Заметка номера (2.11.8, 4PDA: «в SMS видеть заметки, как в журнале») — строкой
     * под именем, курсивом. Имени нет — заметка уже в заголовке, здесь null.
     */
    note: String? = null,
    /** Заголовок — заметка, а не имя из книги: портрет — «i», как в журнале. */
    titleFromNote: Boolean = false
) {
    val context = LocalContext.current
    val unread = thread.unread > 0
    // Пустой текст — MMS: «Картинка» или «MMS», как в журнале; визитка — «Контакт: имя» (2.11.2)
    val cardName = remember(thread.last.key, thread.last.body) { com.ogneliss.dialer.sms.VCards.previewName(thread.last) }
    val body = when {
        cardName == null -> thread.last.body.replace('\n', ' ').trim().ifEmpty {
            stringResource(if (thread.last.attachments.isNotEmpty()) R.string.sms_picture else R.string.sms_mms)
        }
        cardName.isEmpty() -> stringResource(R.string.sms_contact)
        else -> stringResource(R.string.sms_contact_card, cardName)
    }
    val line = when {
        emptyLine != null -> emptyLine
        // Не ушло — словами, а не только значком справа (2.11.14)
        thread.last.outgoing && thread.last.status == com.ogneliss.dialer.sms.Message.Status.FAILED ->
            stringResource(R.string.sms_not_sent_line, body)
        thread.last.outgoing -> stringResource(R.string.sms_you, body)
        sender != null -> stringResource(R.string.sms_group_from, sender, body)
        else -> body
    }
    /*
     * Время справа (2.1.0): в группе дня — только время, как в журнале:
     * день уже в заголовке, и «7 нояб. 2026 г.» под «Сегодня» повторял его.
     * У закреплённых заголовка дня нет — сегодня время, раньше дата.
     */
    val time = remember(thread.last.date, pinned) {
        val date = thread.last.date
        if (!pinned || DateUtils.isToday(date)) DateUtils.formatDateTime(context, date, DateUtils.FORMAT_SHOW_TIME)
        else DateUtils.formatDateTime(
            context, date,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
        )
    }
    /*
     * Непрочитанное — как в дизайн-системе (Б13, 2.9.33, обзор UI): точка 10 dp на портрете,
     * время и счётчик цветом акцента. Было: только жирное имя и красный `Badge`, который
     * читался как ошибка. Фон строки `primary` 7 % убран (2.11.14): в плашке он совпадал
     * с цветом страницы, и карточка выглядела разорванной; трёх отметок достаточно.
     */
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier
            .fillMaxWidth()
            .padding(
                horizontal = Space.l,
                vertical = LocalAppearance.current.rowPadding(OgnelissTheme.surfaces.outlined)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // В режиме выбора кружок вместо портрета — как в журнале (CallLogCard)
        if (selectionActive) {
            com.ogneliss.dialer.ui.components.SelectionMark(selected)
        } else Box {
            // Точка — снаружи круга касания: обрезка круга её прятала
            Box(
                // Портрет — своя цель касания: тело строки по долгому нажатию — карточки
                if (onAvatarLongClick != null) Modifier
                    .clip(CircleShape)
                    .combinedClickable(onClick = onAvatarClick, onLongClick = onAvatarLongClick)
                    // TalkBack: портрет без имени — лишняя остановка; «Выбрать» — в действиях строки (2.11.14)
                    .clearAndSetSemantics { }
                else Modifier
            ) {
                when {
                    avatar != null -> avatar()
                    titleFromNote -> com.ogneliss.dialer.ui.components.NoteRowAvatar(photoUri)
                    else -> RowAvatar(photoUri, name = initialsFrom)
                }
            }
            if (unread) Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = UNREAD_DOT_INSET, y = UNREAD_DOT_INSET)
                    .size(UNREAD_DOT)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(Space.xxs)
                    .background(accent, CircleShape)
            )
        }
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Имя и булавка — во всю свободную ширину; время и SIM — справа.
                // Было: два weight делили строку пополам — имя обрезалось на середине
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.listName,
                        fontWeight = if (unread) FontWeight.SemiBold else null,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (pinned) {
                        Spacer(Modifier.width(Space.xs))
                        Icon(
                            OgnelissIcons.PushPin,
                            contentDescription = stringResource(R.string.pinned_header),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (muted) {
                        Spacer(Modifier.width(Space.xs))
                        Icon(
                            OgnelissIcons.NotificationsOff,
                            contentDescription = stringResource(R.string.sms_muted_a11y),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.width(Space.s))
                if (simSlot != null) {
                    SimBadge(simSlot)
                    Spacer(Modifier.width(Space.xs))
                }
                Text(
                    time,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (unread) FontWeight.SemiBold else null,
                    color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Заметка — под именем, курсивом, как в журнале (CallLogCard): пометка человека,
            // а не имя из книги. Одна строка: ниже ещё последнее сообщение
            note?.let { noteText ->
                Text(
                    noteText,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(Space.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val draftLabel = stringResource(R.string.sms_draft_label)
                val shownLine: androidx.compose.ui.text.AnnotatedString = if (!draft.isNullOrBlank()) {
                    androidx.compose.ui.text.buildAnnotatedString {
                        pushStyle(androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.error))
                        append(draftLabel)
                        pop()
                        append(" ")
                        append(draft.replace('\n', ' ').trim())
                    }
                } else androidx.compose.ui.text.AnnotatedString(line)
                Text(
                    shownLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Последнее своё не ушло — красный значок всегда (автор, 01.12.2026)
                if (thread.last.outgoing && thread.last.status == com.ogneliss.dialer.sms.Message.Status.FAILED) {
                    Spacer(Modifier.width(Space.s))
                    Icon(
                        OgnelissIcons.Warning,
                        // Сказано текстом строки
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(FAILED_ICON)
                    )
                }
                if (unread) {
                    Spacer(Modifier.width(Space.s))
                    val unreadText = stringResource(R.string.a11y_unread_messages, thread.unread)
                    Badge(
                        containerColor = accent, contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = unreadText }
                    ) {
                        Text(thread.unread.toString())
                    }
                }
            }
        }
    }
}

/**
 * Строка «Архив · N» над списком (2.1.0): архив виден, только когда
 * в нём что-то есть, — пустой пункт сверху занимал бы место зря.
 */
@Composable
private fun ArchiveEntryRow(count: Int, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().listCard(GroupPosition.SINGLE)
    ) {
        Row(
            Modifier.padding(horizontal = Space.l, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Значок — по ширине портрета: подпись встаёт в колонку имён
            Box(Modifier.width(LocalAppearance.current.avatarSize), contentAlignment = Alignment.Center) {
                Icon(OgnelissIcons.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(Space.m))
            Text(
                stringResource(R.string.archive_row, count),
                style = MaterialTheme.typography.listName,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Переписка как запись журнала по списку контактов — для «⋮» в шапке переписки (Б14).
 * Своё имя, а не перегрузка threadAsGroup (2.9.36): prebuild_check считает одноимённые
 * функции файла возможным дубликатом.
 */
internal fun threadAsGroupInBook(address: String, contacts: List<Contact>): CallLogGroup {
    val e164 = PhoneFormatter.toE164(address)
    val contact = if (e164.isBlank()) null
    else contacts.filter { c -> c.numbers.any { it.e164 == e164 } }.minByOrNull { it.displayName.lowercase() }
    return threadAsGroup(address, contact)
}

/**
 * Переписка как запись журнала — для действий свайпа (performSwipe),
 * как contactAsGroup в контактах. Номер один — номер переписки: звонок
 * и мессенджер идут на него, без выбора среди номеров контакта.
 */
private fun threadAsGroup(address: String, contact: Contact?): CallLogGroup {
    val e164 = PhoneFormatter.toE164(address).ifBlank { address }
    return CallLogGroup(
        key = contact?.let { "contact:${it.id}" } ?: "number:$e164",
        lastCallId = -1,
        number = address,
        e164 = e164,
        displayName = contact?.displayName,
        photoUri = contact?.photoUri,
        contactId = contact?.id,
        lastType = CallType.INCOMING,
        lastDate = 0, durationSec = 0, count = 0,
        incomingCount = 0, outgoingCount = 0, missedCount = 0, rejectedCount = 0,
        totalDurationSec = 0,
        numbers = listOf(address),
        subscriptionLabel = null, subscriptionId = null
    )
}

/** Контакт номера по указателю [contactIndex]: точное E.164, иначе последние 10 цифр. */
internal fun contactIn(byNumber: Map<String, Contact>, address: String): Contact? {
    val e164 = PhoneFormatter.toE164(address)
    if (e164.isBlank()) return null
    return byNumber[e164] ?: CallLogGrouper.tailKey(e164)?.let { byNumber[it] }
}

/** Номер → контакт: E.164 и последние 10 цифр; первый по алфавиту побеждает. */
internal fun contactIndex(contacts: List<Contact>): Map<String, Contact> = buildMap {
    contacts.sortedBy { it.displayName.lowercase() }.forEach { c ->
        c.numbers.forEach { n ->
            // Пустой ключ (номер из одних знаков) совпал бы с любым «пустым» адресом (2.1.3)
            if (n.e164.isBlank()) return@forEach
            putIfAbsent(n.e164, c)
            CallLogGrouper.tailKey(n.e164)?.let { putIfAbsent(it, c) }
        }
    }
}

/** С какого числа переписок показывать полосу «Группы SMS» (2.11.14): с одной-двумя группы не нужны. */
private const val GROUPS_HINT_MIN_THREADS = 5
