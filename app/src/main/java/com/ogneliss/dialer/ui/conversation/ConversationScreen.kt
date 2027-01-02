package com.ogneliss.dialer.ui.conversation

import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.ogneliss.dialer.ui.components.holdScale
import com.ogneliss.dialer.ui.components.pressScale
import com.ogneliss.dialer.ui.components.Motion
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.components.SheetRow
import com.ogneliss.dialer.ui.components.SheetGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.selected
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Stable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import com.ogneliss.dialer.R
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.OtpDetector
import com.ogneliss.dialer.sms.MessageNotifications
import com.ogneliss.dialer.sms.SmsClipboard
import com.ogneliss.dialer.ui.components.scrollEdgeFade
import com.ogneliss.dialer.ui.components.PhotoViewerDialog
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.components.sheetContainerColor
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ogneliss.dialer.ui.components.cappedAt
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.withoutBottom
import androidx.compose.foundation.background
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.NoteDisplay
import com.ogneliss.dialer.ui.components.SelectionAction
import com.ogneliss.dialer.ui.components.SelectionBottomBar
import com.ogneliss.dialer.ui.components.SelectionMark
import com.ogneliss.dialer.ui.components.SelectionState
import com.ogneliss.dialer.ui.components.dragSelect
import com.ogneliss.dialer.ui.components.rememberSelectionState

/**
 * ЭКРАН ПЕРЕПИСКИ SMS (2.0.0).
 *
 * ── Вид ─────────────────────────────────────────────────────────────────────
 * Как переписка в Ogneliss Mail и принятые правила UI диалера:
 * • свои сообщения — справа на primaryContainer, чужие — слева
 *   в тоне собеседника (2.1.3); скругление — shapes.large (настройка
 *   «Углы» его масштабирует);
 * • над первым сообщением дня — подпись дня, как в журнале;
 * • под сообщением — время и состояние («Не отправлено» — цветом ошибки,
 *   касание — повторить);
 * • строка ввода — панель внизу: картинка (MMS), поле, карта, отправка.
 *
 * ── Коды и номера ──────────────────────────────────────────────────────────
 * Во входящем с кодом подтверждения под пузырём — чип «Копировать 482913».
 * Долгое нажатие — шторка: копировать текст, код, номер из текста;
 * выделить часть текста; повторить; удалить. Разбор — OtpDetector,
 * только на устройстве.
 *
 * ── 2.1.0: тихо ────────────────────────────────────────────────────────────
 * • Без роли SMS экран не открывается: переписка передаётся приложению SMS
 *   человека (SmsRole.handOff — ссылка sms: выбрана в «Открыть с помощью»,
 *   роль ушла другому) и экран закрывается. Было: «только отправка»,
 *   плашка «сделать приложением SMS», окно SEND_SMS.
 * • Не отправлено — без сообщения внизу: пузырь «Не отправлено» с повтором
 *   и черновик в поле остаются. Уведомление о неотправленном, пока
 *   переписка на экране, не показывается (MessageNotifications).
 * • Подсказки «разрешите автозапуск» здесь нет — она в списке SMS
 *   и только там, где нужна (SmsHealth).
 * • «MMS не загружено» — касание скачивает (MmsDownloads).
 *
 * ── 2.2.0 ──────────────────────────────────────────────────────────────────
 * • Долгое нажатие — выбор сообщений (как в журнале и списке SMS):
 *   касания отмечают, протягивание по кружкам слева — подряд. Внизу —
 *   копировать, переслать, в избранное, удалить. Копировать одно —
 *   прежняя шторка: код, номера из текста. Часть текста (2.11.2) — в самом
 *   пузыре: выбрано одно сообщение — долгое нажатие по тексту выделяет.
 * • Избранное — звёздочка у времени.
 * • Звонки с собеседником — строками между сообщениями, с SIM.
 * • Очередь: пузырь «Отправляется · Отменить» на время окна отмены,
 *   «Запланировано на …» — для отложенного. Ничего не всплывает поверх.
 * • Долгое нажатие на «Отправить» — «Отправить позже» (время — то же
 *   окно, что у напоминаний).
 *
 * ── 2.11.0: БЕСЕДА (docs/CONVERSATION_CONCEPT.md) ──────────────────────────
 * Автор: «диалер превратим в мессенджер, но оставим упор на звонок и выбор
 * номера и собственной SIM». Сюда ведут журнал, контакты, поиск, заметки,
 * напоминания и SMS:
 * • шапка — портрет, имя, подпись и номер, на который звоним и пишем, оператор
 *   и регион; касание — панель «Сведения» снизу (карточка без ленты истории);
 * • лента — SMS всех номеров человека и звонки пузырями по сторонам (CallBubble):
 *   касание пузыря звонка — перезвонить на его номер;
 * • низ — остров, как на главном экране (2.12.0, ComposeBar): поле со скрепкой
 *   и «Отправить», под ним — SIM, номер, «Позвонить», «Сведения», «Ещё» (ChatActions);
 * • без роли SMS экран не закрывается: лента звонков и «Написать» — приложению
 *   SMS человека (ConversationViewModel.handOff).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ConversationScreen(
    onBack: () -> Unit,
    onOpenCard: (String) -> Unit,
    /** Звонок (2.11.0): номер и слот SIM; −1 — карту выбирает обычный путь (SimRouter). */
    onCall: (number: String, slotIndex: Int) -> Unit,
    /** Переслать текст (2.2.0): выбор получателя — в разделе SMS. */
    onForward: (String) -> Unit = {},
    /**
     * «Ещё» под полем (2.12.0; было «⋮» в шапке — Б14, обзор UI; осталась у буквенных): те же карточки действий, что у строки списка SMS — закрепить,
     * блок, удалить переписку. Было: у буквенного отправителя («Sber») изнутри переписки — ни одного
     * действия. null — кнопки нет (галерея без разделов).
     */
    threadActions: (@Composable (address: String, dismiss: () -> Unit) -> Unit)? = null,
    /** Показать «Сообщение удалено · Отменить» (2.11.14); по умолчанию — удалить сразу. */
    onDeleted: (count: Int, commit: () -> Unit, undo: () -> Unit) -> Unit = { _, commit, _ -> commit() },
    /**
     * Панель «Сведения» (2.11.0): карточка абонента без ленты истории — шторкой снизу
     * по касанию шапки и «Сведений». null — они открывают карточку экраном ([onOpenCard]).
     */
    infoPanel: (@Composable (onClose: () -> Unit) -> Unit)? = null,
    /** Открыть сразу с панелью «Сведения» (2.11.14: двойное касание строки журнала, портрет). */
    openInfoAtStart: Boolean = false,
    /** Оператор и регион номера под именем (2.11.0) — по настройке журнала; null — строки нет. */
    numberInfo: @Composable (e164: String, known: Boolean) -> String? = { _, _ -> null },
    /**
     * Заметка номера (2.11.8, 4PDA): имя есть — строкой под ним, курсивом; имени нет —
     * заметка вместо номера, номер ниже (NoteDisplay, как в журнале). null — заметки нет.
     */
    noteOf: @Composable (e164: String) -> String? = { null },
    /** Стрелка «назад»: нет — беседа правой панелью рядом со списком (планшет, 2.11.0). */
    showBack: Boolean = true,
    /**
     * Классическая переписка (2.11.2, по умолчанию; автор: «новую версию журнала сделаем
     * для начала опциональной… классическая версия журнала и SMS, как раньше»): как до
     * 2.11.0 — шапка с именем и номером, звонки строками по настройке «Звонки в переписке»;
     * без роли SMS переписка уходит приложению SMS.
     * false — беседа (настройка «Журнал как мессенджер»).
     */
    classic: Boolean = false,
    vm: ConversationViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    /*
     * Классическая переписка без роли SMS (2.1.0–2.10.10, 2.11.2) — передать её приложению
     * SMS и закрыть экран. Решается один раз при входе: роль на глазах не меняется.
     */
    if (classic) {
        val ownsSms = remember { com.ogneliss.dialer.sms.SmsRole.isDefault(context) }
        if (!ownsSms) {
            LaunchedEffect(Unit) {
                com.ogneliss.dialer.sms.SmsRole.handOff(context, vm.address, vm.initialBody, vm.requestedSubId)
                onBack()
            }
            return
        }
    }
    /*
     * Без роли SMS (2.11.0): беседа открывается — звонки в ленте, «Написать» —
     * приложению SMS человека. Было (2.1.0): переписка сразу передавалась
     * приложению SMS, а экран закрывался — из журнала так в беседу не попасть.
     */
    val state by vm.state.collectAsStateWithLifecycle()
    val recentEmoji by vm.recentEmoji.collectAsStateWithLifecycle()
    // Заметка выбранного номера (2.11.8): у буквенного отправителя номера нет — и заметки
    val shownNumber = state.target.ifBlank { vm.address }
    val note = if (state.dialable) noteOf(com.ogneliss.dialer.util.PhoneFormatter.toE164(shownNumber)) else null
    val heading = remember(state.title, state.subtitle, note, shownNumber) {
        headingWithNote(state, note, shownNumber)
    }
    val shownTitle = heading?.title ?: state.title
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    /*
     * Из журнала двойным касанием или касанием портрета (2.11.14) — сразу со «Сведениями».
     * Один раз на запрос: после поворота закрытая панель не открывается снова; на планшете
     * повторное двойное касание той же строки (запрос меняется) — открывает.
     */
    var startInfoShown by rememberSaveable(openInfoAtStart) { mutableStateOf(false) }
    LaunchedEffect(openInfoAtStart) {
        if (openInfoAtStart && !startInfoShown && infoPanel != null) infoOpen = true
        startInfoShown = true
    }
    val openInfo: () -> Unit = { if (infoPanel != null) infoOpen = true else onOpenCard(vm.address) }
    // Закрыли «Сведения» — там могли отметить основной номер (2.12.0): галочка на панели
    LaunchedEffect(infoOpen) { if (!infoOpen) vm.refreshNumbers() }
    // Звонок из беседы — на выбранный номер; карта — выбранная явно, иначе обычный путь
    val callTarget: (String) -> Unit = { number -> onCall(number, vm.callSlot()) }
    // «Позвонить» на панели (2.12.0) — на выбранный номер и карту; не выбирали — по правилам
    val callNow: () -> Unit = { callTarget(state.target.ifBlank { vm.address }) }
    val callWithSim: (com.ogneliss.dialer.data.SimSlot) -> Unit = { sim ->
        vm.selectSim(sim.subscriptionId)
        onCall(state.target.ifBlank { vm.address }, sim.slotIndex)
    }
    val callFill = when {
        state.simChosen -> state.sims.firstOrNull { it.subscriptionId == state.subId }
        else -> state.sims.singleOrNull()
    }?.slotIndex?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
    // Шторка действий, выделение текста и просмотр картинки — по одному окну за раз
    var actionsFor by remember { mutableStateOf<Message?>(null) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var threadActionsOpen by remember { mutableStateOf(false) }
    // 2.2.0: выбор сообщений и «Отправить позже»
    val selection = rememberSelectionState<String>()
    var scheduling by remember { mutableStateOf(false) }
    BackHandler(enabled = selection.isActive) { selection.clear() }
    val selected = { state.messages.filter { selection.isSelected(it.key) } }
    // Удаление — сразу из ленты, из хранилища — когда погаснет «Отменить» (2.11.14, MessageDeletes)
    val deleteMessages: (List<Message>) -> Unit = { list ->
        vm.deleteWithUndo(list)?.let { (commit, undo) -> onDeleted(list.size, commit, undo) }
    }

    // Вернулись на экран — перечитать; на экране — без уведомлений о неотправленном здесь
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    MessageNotifications.setConversationVisible(vm.address, true)
                    vm.refresh()
                    vm.refreshNumbers()
                }
                Lifecycle.Event.ON_PAUSE -> MessageNotifications.setConversationVisible(vm.address, false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            MessageNotifications.setConversationVisible(vm.address, false)
        }
    }

    /*
     * Системное окно экрана одно — выбор картинок (Photo Picker): без доступа
     * ко всей галерее, только к выбранным снимкам. Роль SMS и SEND_SMS
     * здесь больше не спрашиваются (2.1.0): без роли экрана нет, роль
     * выдаёт SEND_SMS сама.
     */
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(3)) { uris ->
        vm.addImages(uris)
    }

    // Лента уходит под остров, как на главном экране (2.12.0, PanelIsland)
    val panelBackdrop = com.ogneliss.dialer.ui.components.rememberPanelBackdrop(
        com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor(PageTone.LIST)
    )
    ScreenScaffold(
        title = shownTitle,
        onBack = onBack,
        showBack = showBack,
        pinnedTopBar = true,
        // Переписка — белая страница: пузыри, а не строки списка
        tone = PageTone.LIST,
        /*
         * ШАПКА БЕСЕДЫ (2.1.3: портрет и имя, как в мессенджерах; 2.11.0 — «сверху как
         * шапка основная информация контакта»): портрет, имя, подпись и номер, на который
         * звоним и пишем, оператор и регион. Касание — панель «Сведения».
         */
        titleContent = {
            // 2.11.2: классическая переписка — прежняя шапка (портрет, имя, номер; касание — карточка)
            if (classic) ClassicHeader(state, heading, onClick = if (state.dialable) ({ onOpenCard(vm.address) }) else null)
            else ConversationHeader(
                state = state,
                heading = heading,
                info = if (state.dialable) numberInfo(
                    com.ogneliss.dialer.util.PhoneFormatter.toE164(state.target.ifBlank { vm.address }),
                    state.contactId != null
                ) else null,
                onClick = if (state.dialable) openInfo else null
            )
        },
        actions = {
            /*
             * УПРАВЛЕНИЕ — ВНИЗУ (2.12.0, автор: «чтобы не тянуться наверх постоянно»): звонок,
             * «Сведения» и «Ещё» — на острове под полем (ChatActions). В шапке «⋮» остаётся
             * только у буквенных отправителей: звонить некуда, номера нет, и панели у них нет.
             */
            if (threadActions != null && !state.dialable) {
                IconButton(onClick = { threadActionsOpen = true }) {
                    Icon(OgnelissIcons.MoreVert, contentDescription = stringResource(R.string.action_more))
                }
            }
        },
        bottomBar = { com.ogneliss.dialer.ui.components.WithPanelBackdrop(panelBackdrop) {
            if (selection.isActive) {
                val allStarred = selection.selected.isNotEmpty() && selection.selected.all { it in state.starred }
                SelectionBottomBar(
                    count = selection.count,
                    onClose = { selection.clear() },
                    onSelectAll = null,
                    extra = {
                        SelectionAction(
                            OgnelissIcons.ContentCopy, stringResource(R.string.action_copy), selection.count > 0,
                            {
                                val chosen = selected()
                                // Одно — шторка: код, номера из текста; несколько — текстом подряд
                                if (chosen.size == 1) actionsFor = chosen.first()
                                else SmsClipboard.copy(context, joinForCopy(chosen), SmsClipboard.Kind.TEXT)
                                if (chosen.size != 1) selection.clear()
                            }
                        )
                        /*
                         * «Выделить текст» в панели выбора (2.9.1–2.11.1) — окном. С 2.11.2 (письмо
                         * пользователя: «текст отдельный выделить нельзя — только всё SMS
                         * скопировать») выделение — в самом пузыре: выбрано одно сообщение —
                         * долгое нажатие по его тексту выделяет часть (Bubble.textSelectable).
                         */
                        SelectionAction(
                            OgnelissIcons.Forward, stringResource(R.string.sms_forward), selection.count > 0,
                            {
                                val text = joinForCopy(selected())
                                selection.clear()
                                if (text.isNotBlank()) onForward(text)
                            }
                        )
                        SelectionAction(
                            if (allStarred) OgnelissIcons.StarBorder else OgnelissIcons.Star,
                            stringResource(if (allStarred) R.string.sms_unstar else R.string.sms_star),
                            selection.count > 0,
                            {
                                vm.star(selected(), on = !allStarred)
                                selection.clear()
                            }
                        )
                    },
                    onDelete = {
                        deleteMessages(selected())
                        selection.clear()
                    }
                )
            } else ComposeBar(
                state = state,
                address = vm.address,
                onDraft = vm::onDraft,
                onPickImages = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemoveImage = vm::removeImage,
                onSelectSim = vm::selectSim,
                onSend = vm::send,
                onSendLater = { scheduling = true },
                onSelectNumber = vm::selectNumber,
                onCall = callNow,
                onCallWithSim = callWithSim,
                callFill = callFill,
                // Классическая — карточка, беседа — панель «Сведения», как по касанию шапки
                onInfo = { if (classic) onOpenCard(vm.address) else openInfo() },
                onMore = if (threadActions != null) ({ threadActionsOpen = true }) else null,
                onHandOff = { vm.handOff() },
                recentEmoji = recentEmoji,
                onEmojiPicked = vm::rememberEmoji
            )
        } }
    ) { pad ->
        val underPanel = pad.calculateBottomPadding()
        Column(Modifier.fillMaxSize().padding(pad.withoutBottom()).panelBackdropSource(panelBackdrop)) {
            if (classic && state.messages.isEmpty() && state.queued.isEmpty() && !state.loading) {
                // Классическая переписка (2.11.2): пустая — «Сообщений нет», общим видом (2.11.14)
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(bottom = underPanel), contentAlignment = Alignment.Center
                ) { MessagesEmpty(archive = false) }
            } else if (!classic && state.messages.isEmpty() && state.calls.isEmpty() && state.queued.isEmpty() && !state.loading) {
                /*
                 * ПУСТАЯ БЕСЕДА (2.11.0): человеку не звонили и не писали — крупный
                 * портрет и имя посередине, без пояснений (правило автора 07.11.2026);
                 * остров с полем и действиями — на месте. Было: «Сообщений нет».
                 */
                EmptyConversation(state, heading, Modifier.weight(1f).fillMaxWidth().padding(bottom = underPanel))
            } else {
                // Входящие — в тоне собеседника (2.1.3, AvatarPalette.bubble):
                // имя из книги есть, когда под заголовком стоит номер (subtitle)
                val scheme = MaterialTheme.colorScheme
                val highContrast = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.outlined
                val pastel = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.pastelPortraits
                val incomingColor = remember(state.title, state.subtitle, scheme, highContrast, pastel) {
                    com.ogneliss.dialer.ui.theme.AvatarPalette.bubble(
                        key = state.title.takeIf { state.subtitle != null },
                        dark = scheme.surface.luminance() < 0.5f,
                        highContrast = highContrast,
                        pastel = pastel,
                        surface = scheme.surface,
                        // В светлой теме surfaceContainerHigh белый, как страница, — берём серый.
                        // 2.9.29 (этап 7, обзор окон А10): серый — без оттенка. Он подкрашен под
                        // акцент, и чужой пузырь (#E8EBF0) почти не отличался от своего
                        // (#DCE4F3, контраст 1,07 : 1) — у всех незнакомых номеров и сервисов
                        neutral = when {
                            highContrast -> scheme.surfaceContainerHigh
                            scheme.surface.luminance() < 0.5f -> scheme.surfaceContainerHighest
                            else -> scheme.surfaceContainerHighest.let { c ->
                                val g = c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f
                                Color(g, g, g)
                            }
                        },
                        own = scheme.primary
                    )
                }
                // Размер текста SMS (2.8.5) — только текст сообщений (LinkedBody)
                val smsTextScale by vm.smsTextScale.collectAsStateWithLifecycle()
                androidx.compose.runtime.CompositionLocalProvider(LocalSmsTextScale provides smsTextScale) {
                MessageList(
                    state = state,
                    focusKey = vm.focusKey,
                    incomingColor = incomingColor,
                    selection = selection,
                    modifier = Modifier.weight(1f),
                    bottomInset = underPanel,
                    onRetry = vm::retry,
                    onDownload = vm::downloadMms,
                    onOpenImage = { viewing = it },
                    onCancelQueued = vm::cancelQueued,
                    onSendQueuedNow = vm::sendQueuedNow,
                    onCallBack = callTarget,
                    classic = classic
                )
                }
            }
        }
    }

    state.askSim?.let { SmsSimDialog(it, onPick = vm::answerSim, onDismiss = vm::dismissSim) }

    if (scheduling) {
        com.ogneliss.dialer.ui.components.ReminderTimeDialog(
            displayName = shownTitle,
            initialMillis = System.currentTimeMillis() + SCHEDULE_DEFAULT_MS,
            onSave = { at -> vm.sendLater(at); scheduling = false },
            onDismiss = { scheduling = false },
            title = stringResource(R.string.sms_send_later),
            icon = OgnelissIcons.Schedule
        )
    }

    actionsFor?.let { message ->
        MessageActionsSheet(
            message = message,
            canDelete = state.isDefaultSms || message.id < 0,
            onCopy = { value, kind -> SmsClipboard.copy(context, value, kind) },
            // Выделение — в пузыре (2.11.2): одно выбранное сообщение, долгое нажатие по тексту
            onSelectText = null,
            onRetry = { vm.retry(message) },
            onDelete = { deleteMessages(listOf(message)) },
            onDismiss = { actionsFor = null; selection.clear() }
        )
    }

    viewing?.let { uri ->
        PhotoViewerDialog(uri = uri, title = shownTitle, onDismiss = { viewing = null })
    }

    if (threadActionsOpen) threadActions?.invoke(vm.address) { threadActionsOpen = false }

    /*
     * ПАНЕЛЬ «СВЕДЕНИЯ» (2.11.0, автор: «расширенную информацию контакта можно выводить
     * отдельно панелью»): шторка снизу почти во всю высоту — беседа видна над ней; внутри —
     * карточка абонента без ленты истории (она здесь). Смахнуть вниз — назад к беседе.
     * Сразу во всю высоту: у карточки внизу остров действий, на половине он был бы
     * за краем экрана.
     */
    if (infoOpen && infoPanel != null) {
        val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetScope = androidx.compose.runtime.rememberCoroutineScope()
        val close: () -> Unit = {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion { infoOpen = false }
        }
        /*
         * ВЫСОТА И ОТСТУПЫ НЕ ЗАВИСЯТ ОТ ПОЛОЖЕНИЯ (2.12.4, владелец: «если информацию о контакте
         * потянуть наверх, она начинает дёргаться»). Было: высота — доля места за вычетом отступа
         * под строку состояния, а его шторка Material добавляет, только когда касается её. Отступ
         * менял высоту, высота — положение, положение — отступ, и так каждый кадр. Стало: место
         * считается один раз от окна, шторка никогда не доходит до строки состояния.
         */
        val panelHeight = with(LocalDensity.current) {
            val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
            window - WindowInsets.statusBars.getTop(this) - INFO_PANEL_ABOVE.roundToPx()
        }
        val navigation = WindowInsets.navigationBars.getBottom(LocalDensity.current)
        ModalBottomSheet(
            onDismissRequest = { infoOpen = false },
            sheetState = sheetState,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            containerColor = com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor(com.ogneliss.dialer.ui.theme.PageTone.TINTED)
        ) {
            // Шторка — своё окно: масштаб приложения — как у остальных шторок
            ScaledSheetContent {
                val height = with(LocalDensity.current) { panelHeight.toDp() }
                val bottom = with(LocalDensity.current) { navigation.toDp() }
                Box(
                    Modifier.fillMaxWidth().height(height).padding(bottom = bottom).nestedScroll(StayDown)
                ) { infoPanel(close) }
            }
        }
    }
}

/**
 * Шапка беседы (2.11.0): портрет, имя, «Мобильный · +7 900 …» — номер, на который
 * звоним и пишем, ниже — оператор и регион. У номера вне книги имени нет: заголовок —
 * сам номер, ниже — оператор. Касание — панель «Сведения».
 */
@Composable
private fun ConversationHeader(
    state: ConversationViewModel.UiState,
    /** Заголовок с заметкой (2.11.8); null — заметки нет. */
    heading: NoteDisplay.Result?,
    info: String?,
    onClick: (() -> Unit)?
) {
    val targetKey = remember(state.target) { com.ogneliss.dialer.sms.smsPinKey(state.target) }
    // Крупный шрифт (2.11.14): строка обрывалась на «Мобильный · +7 900 …» — остаётся главное,
    // сам номер; подпись номера и оператор с регионом — в «Сведениях»
    val large = com.ogneliss.dialer.ui.theme.isLargeFont()
    val numberLine = when {
        !state.dialable -> null
        // Имени нет, заголовок — заметка: номер строкой под ней
        state.subtitle == null -> heading?.numberUnderNote()
        else -> listOfNotNull(
            state.numbers.firstOrNull { it.key == targetKey }?.label.takeIf { !large },
            com.ogneliss.dialer.util.PhoneFormatter.format(state.target)
        ).joinToString(" · ")
    }
    Row(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (onClick != null) Modifier.clickable(
                    // Беседа открывает «Сведения», а не карточку (2.11.14: подпись для TalkBack)
                    onClickLabel = stringResource(R.string.a11y_open_details),
                    onClick = onClick
                ) else Modifier
            )
            .padding(end = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.ogneliss.dialer.ui.components.RowAvatar(
            state.photoUri,
            size = HEADER_AVATAR,
            name = state.title.takeIf { state.subtitle != null }
        )
        Spacer(Modifier.width(Space.m))
        Column {
            // Имя — titleMedium, как заголовок беседы в почте (не крупный заголовок экрана)
            Text(
                heading?.title ?: state.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            heading?.noteUnderName()?.let { HeaderNoteLine(it) }
            listOfNotNull(numberLine, info.takeIf { !large || numberLine == null }).forEach { HeaderLine(it) }
        }
    }
}

/** Пустая беседа (2.11.0): портрет и имя посередине, без пояснений. */
@Composable
private fun EmptyConversation(state: ConversationViewModel.UiState, heading: NoteDisplay.Result?, modifier: Modifier) {
    Column(
        modifier.padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        com.ogneliss.dialer.ui.components.RowAvatar(
            state.photoUri,
            size = EMPTY_AVATAR,
            name = state.title.takeIf { state.subtitle != null }
        )
        Spacer(Modifier.height(Space.l))
        // ui-roles: содержимое — имя человека крупно под портретом, как в пустой беседе мессенджеров
        Text(
            heading?.title ?: state.title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        heading?.noteUnderName()?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        (state.subtitle ?: heading?.numberUnderNote())?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ── Список ───────────────────────────────────────────────────────────────────

/**
 * Лента сообщений снизу вверх (reverseLayout): новое — у строки ввода,
 * как в любой переписке, и клавиатура не прячет последнее сообщение.
 * Подпись дня ставится над первым сообщением дня; в перевёрнутом списке
 * это значит — следующим элементом после него.
 *
 * 2.2.0: в ленте и звонки (по дате, между сообщениями), а ниже всех —
 * очередь отправки. В режиме выбора слева у сообщений — кружки,
 * протягивание по ним отмечает подряд (dragSelect).
 */
@Composable
private fun MessageList(
    state: ConversationViewModel.UiState,
    /** Прокрутить к этому сообщению и подсветить (2.2.0: поиск, избранное). */
    focusKey: String?,
    /** Заливка входящих — тон собеседника (2.1.3). */
    incomingColor: Color,
    selection: SelectionState<String>,
    modifier: Modifier,
    /** Высота острова снизу (2.12.0): последнее сообщение поднимается над ним. */
    bottomInset: androidx.compose.ui.unit.Dp,
    onRetry: (Message) -> Unit,
    onDownload: (Message) -> Unit,
    onOpenImage: (String) -> Unit,
    onCancelQueued: (Long) -> Unit,
    onSendQueuedNow: (Long) -> Unit,
    /** Касание пузыря звонка — перезвонить на его номер (2.11.0). */
    onCallBack: (String) -> Unit,
    /** Классическая переписка (2.11.2): звонки — строками, как до 2.11.0 (CallLine). */
    classic: Boolean = false
) {
    val messages = state.messages
    /*
     * НОМЕР У ЗВОНКА И СООБЩЕНИЯ (2.11.0): у человека с несколькими номерами под
     * пузырём — подпись номера («Мобильный», «Рабочий»; без подписи в книге — номер):
     * лента по всем его номерам, и видно, куда звонили и писали. Один номер — без неё.
     */
    val numberLabels = remember(state.numbers) {
        if (state.numbers.size < 2) emptyMap()
        else state.numbers.associate { it.key to (it.label ?: com.ogneliss.dialer.util.PhoneFormatter.format(it.value)) }
    }
    val labelOf: (String) -> String? = { number ->
        if (numberLabels.isEmpty() || number.isBlank()) null else numberLabels[com.ogneliss.dialer.sms.smsPinKey(number)]
    }
    // Вслух — имя; у номера без имени диктовать цифры перед каждым сообщением долго
    val author = state.title.takeIf { t -> t.any(Char::isLetter) } ?: stringResource(R.string.history_sms_in)
    val listState = rememberLazyListState()
    // К найденному — один раз, после первого чтения; до того список не дёргается к низу
    var focusDone by rememberSaveable { mutableStateOf(focusKey == null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    // Новое сообщение — список у нижнего края (reverseLayout: нулевой — самый новый)
    LaunchedEffect(messages.size, state.queued.size) {
        if (focusDone && (messages.isNotEmpty() || state.queued.isNotEmpty())) listState.animateScrollToItem(0)
    }
    // Сообщения и звонки — одной лентой по времени, новые первыми
    val newestFirst: List<Any> = remember(messages, state.calls) {
        if (state.calls.isEmpty()) messages.asReversed()
        else (messages + state.calls).sortedByDescending { if (it is Message) it.date else (it as ConversationViewModel.CallEvent).date }
    }
    /*
     * НОМЕР — ТАМ, ГДЕ ОН СМЕНИЛСЯ (2.11.14). Было: «Мобильный» под каждым пузырём — одно
     * и то же слово по всей ленте. Стало: у первого сообщения дня и там, где номер другой.
     */
    val captioned: Set<String> = remember(newestFirst, numberLabels) {
        if (numberLabels.isEmpty()) emptySet() else buildSet {
            var last: String? = null
            var day = 0L
            for (at in newestFirst.indices.reversed()) {
                val entry = newestFirst[at]
                val message = entry as? Message
                val call = entry as? ConversationViewModel.CallEvent
                val date = message?.date ?: call?.date ?: continue
                val label = labelOf(message?.address ?: call?.number.orEmpty()) ?: continue
                if (day == 0L || !sameDay(day, date)) last = null
                day = date
                // Подпись видна только у пузырей со временем — в середине цепочки её не показать
                if (label != last && (message == null || showsTime(newestFirst, at))) {
                    (message?.key ?: call?.key)?.let(::add)
                    last = label
                }
            }
        }
    }
    val messageKeys = remember(messages) { messages.mapTo(HashSet()) { it.key } }
    LaunchedEffect(messages, focusKey) {
        if (focusDone || focusKey == null || messages.isEmpty()) return@LaunchedEffect
        focusDone = true
        val index = orderedKeys(state.queued, newestFirst).indexOf(focusKey)
        if (index < 0) return@LaunchedEffect
        listState.scrollToItem(index)
        highlighted = focusKey
        kotlinx.coroutines.delay(HIGHLIGHT_MS)
        highlighted = null
    }
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            /*
             * Выбрано одно сообщение — его текст выделяется в пузыре (2.11.2): протягивание по
             * левому краю тогда не начинается, иначе ручки выделения у входящих (они слева)
             * отмечали бы сообщения. Отметить ещё — касанием, дальше протягивание снова работает.
             */
            .dragSelect(selection, listState, startAllowed = { selection.count != 1 }) { key ->
                (key as? String)?.takeIf { it in messageKeys }
            }
            /*
             * Тень у края (2.9.0, автор: «в окне смс… под шапкой нужна тень, чтобы
             * понимать, что выше что-то есть»): сверху — когда выше есть старые
             * сообщения. Как у списков журнала, контактов и SMS (scrollEdgeFade); лента
             * перевёрнута — reverse. Снизу тени нет (2.12.0): лента уходит под остров.
             */
            .scrollEdgeFade(listState, reverse = true, bottomEdge = false),
        state = listState,
        reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = FlowUi.screenPadding, end = FlowUi.screenPadding, top = Space.m, bottom = Space.m + bottomInset
        )
    ) {
        // Очередь — ниже всего: позже последнего сообщения (в перевёрнутом списке — первой)
        state.queued.asReversed().forEach { queued ->
            item(key = "queued:" + queued.id) {
                Box(Modifier.feedItem(this)) { QueuedBubble(queued, onCancelQueued, onSendQueuedNow) }
            }
        }
        // «Доставлено» — только под последним своим (Б12, 2.9.33); у прочих — по касанию пузыря
        val lastOwnKey = newestFirst.firstOrNull { it is Message && it.outgoing }?.let { (it as Message).key }
        newestFirst.forEachIndexed { index, entry ->
            val date = if (entry is Message) entry.date else (entry as ConversationViewModel.CallEvent).date
            if (entry is Message) {
                /*
                 * ВРЕМЯ — ОДНО НА СООБЩЕНИЯ ПОДРЯД (2.1.3, обзор интерфейса).
                 * Было: строка времени под каждым пузырём — три сообщения за
                 * минуту давали три одинаковых «05:37», и лента наполовину
                 * состояла из подписей. Стало: время — под последним из идущих
                 * подряд (та же сторона, тот же день, не дальше [TIME_GROUP_MS]
                 * от следующего); состояние («Не отправлено», «Доставлено»)
                 * показывается всегда.
                 */
                val showTime = showsTime(newestFirst, index)
                // Б15: сообщения подряд — группой; тот же признак «подряд», что у времени
                val olderMsg = newestFirst.getOrNull(index + 1) as? Message
                val joinsOlder = olderMsg != null && olderMsg.outgoing == entry.outgoing &&
                    entry.date - olderMsg.date <= TIME_GROUP_MS && sameDay(olderMsg.date, entry.date)
                item(key = entry.key) {
                    SelectableRow(selection, entry.key, Modifier.feedItem(this), highlighted = entry.key == highlighted) {
                        Bubble(
                            message = entry,
                            incomingColor = incomingColor,
                            author = author,
                            showTime = showTime,
                            joinsOlder = joinsOlder,
                            lastOwn = entry.key == lastOwnKey,
                            starred = entry.key in state.starred,
                            numberLabel = labelOf(entry.address).takeIf { entry.key in captioned },
                            onLongPress = { m ->
                                if (selection.isActive) selection.toggle(m.key) else selection.start(m.key)
                            },
                            onClick = if (selection.isActive) { m -> selection.toggle(m.key) } else null,
                            checked = if (selection.isActive) selection.isSelected(entry.key) else null,
                            onRetry = onRetry,
                            onDownload = onDownload,
                            onOpenImage = onOpenImage,
                            textSelectable = selection.count == 1 && selection.isSelected(entry.key),
                            rhythm = !classic
                        )
                    }
                }
            } else if (entry is ConversationViewModel.CallEvent) {
                if (classic) item(key = entry.key) { CallLine(entry) }
                else item(key = entry.key) {
                    CallBubble(
                        event = entry,
                        incomingColor = incomingColor,
                        numberLabel = labelOf(entry.number).takeIf { entry.key in captioned },
                        // В режиме выбора звонки не выбираются — и не звонят
                        onClick = if (selection.isActive || !state.dialable) null
                        else ({ onCallBack(entry.number.ifBlank { state.target }) })
                    )
                }
            }
            // Подпись дня — над первым сообщением дня (в перевёрнутом списке — после)
            val older = newestFirst.getOrNull(index + 1)
            val olderDate = when (older) {
                is Message -> older.date
                is ConversationViewModel.CallEvent -> older.date
                else -> null
            }
            if (olderDate == null || !sameDay(olderDate, date)) {
                val key = if (entry is Message) entry.key else (entry as ConversationViewModel.CallEvent).key
                item(key = "day:$key") { DayCaption(date) }
            }
        }
    }
}

/**
 * ОТПРАВКА (2.12.4, Motion): новое сообщение проявляется на своём месте, остальные сдвигаются к
 * нему пружиной. Открыли переписку — лента стоит: первые строки список не проигрывает.
 */
private fun Modifier.feedItem(scope: androidx.compose.foundation.lazy.LazyItemScope): Modifier = with(scope) {
    animateItem(
        fadeInSpec = Motion.fadeSlow(), placementSpec = Motion.move(androidx.compose.ui.unit.IntOffset.VisibilityThreshold),
        fadeOutSpec = Motion.fadeFast()
    )
}

/**
 * Строка ленты в режиме выбора (2.2.0): кружок слева, отмеченное — подсветкой.
 * Вне режима — только содержимое, без отступа под кружок.
 */
@Composable
private fun SelectableRow(
    selection: SelectionState<String>,
    key: String,
    modifier: Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!selection.isActive) {
        // Найденное (2.2.0) — на пару секунд подсвечено: глаз сразу находит его в ленте
        Box(
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
        ) { content() }
        return
    }
    val on = selection.isSelected(key)
    Box(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent)
    ) {
        /*
         * Касание мимо пузыря отмечает тоже, но для TalkBack остановка одна — сам пузырь:
         * он говорит, кто написал, «отмечено» и текст (27.12.2026). Было: перед каждым
         * сообщением — ещё и безымянный флажок.
         */
        Box(Modifier.matchParentSize().clearAndSetSemantics { }.clickable { selection.toggle(key) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionMark(on, Modifier.clearAndSetSemantics { })
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

/**
 * Шапка классической переписки (2.1.3–2.10.10, 2.11.2): портрет собеседника — фото
 * или буквы в его тоне, под именем — номер. Касание — карточка абонента.
 */
@Composable
private fun ClassicHeader(state: ConversationViewModel.UiState, heading: NoteDisplay.Result?, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(
                enabled = onClick != null,
                onClickLabel = stringResource(R.string.sms_open_card)
            ) { onClick?.invoke() }
            .padding(end = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.ogneliss.dialer.ui.components.RowAvatar(
            state.photoUri,
            size = CLASSIC_HEADER_AVATAR,
            name = state.title.takeIf { state.subtitle != null }
        )
        Spacer(Modifier.width(Space.m))
        Column {
            // Имя — titleMedium, как заголовок беседы в почте (не крупный заголовок экрана)
            Text(
                heading?.title ?: state.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            heading?.noteUnderName()?.let { HeaderNoteLine(it) }
            (state.subtitle ?: heading?.numberUnderNote())?.let { HeaderLine(it) }
        }
    }
}

/**
 * Заголовок шапки с заметкой номера (2.11.8, 4PDA): правила журнала (NoteDisplay) —
 * имя есть, заметка строкой под ним; имени нет — заметка вместо номера, номер ниже.
 * null — заметки нет: шапка как была.
 */
private fun headingWithNote(state: ConversationViewModel.UiState, note: String?, number: String): NoteDisplay.Result? {
    if (note.isNullOrBlank()) return null
    return NoteDisplay.resolve(
        // Имя из книги есть, когда под заголовком стоит номер (subtitle)
        displayName = state.title.takeIf { state.subtitle != null },
        note = note,
        formattedNumber = com.ogneliss.dialer.util.PhoneFormatter.format(number)
    )
}

/** Заметка строкой под именем; у заголовка из заметки — null. */
private fun NoteDisplay.Result.noteUnderName(): String? = subtitle?.takeUnless { titleFromNote }

/** Номер под заметкой, когда заметка стоит заголовком. */
private fun NoteDisplay.Result.numberUnderNote(): String? = subtitle?.takeIf { titleFromNote }

/**
 * Строка под именем в шапке переписки: номер, оператор, участники группы. Не помещается —
 * сначала чуть мельче (2.12.0): у номера важны последние цифры, а их и съедало многоточие.
 */
@Composable
internal fun HeaderLine(text: String) {
    com.ogneliss.dialer.ui.components.FitText(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        minScale = 0.65f
    )
}

/** Заметка под именем в шапке — курсивом, как в журнале: пометка человека, а не имя из книги. */
@Composable
private fun HeaderNoteLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontStyle = FontStyle.Italic,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Портрет в шапке классической переписки — меньше строки списка: шапка ниже. */
private val CLASSIC_HEADER_AVATAR = 36.dp

/**
 * Звонок в ленте переписки (2.2.0): тип значком (пропущенный — красным),
 * словом, длительность, время и SIM при двух картах. Строкой мельче
 * сообщений: это контекст переписки, а не её часть.
 *
 * ── По сторонам, как сообщения (2.4.5) ─────────────────────────────────────
 * Автор, по снимку переписки: «может входящий и исходящий, как и текст,
 * по разным сторонам экрана разнести?». Было: все звонки по центру —
 * столбик «Исходящий · 10:18» посередине, и кто кому звонил, видно только
 * по слову. Стало: исходящий — справа, как свои сообщения; входящий,
 * пропущенный, отклонённый — слева, как сообщения собеседника. Поля —
 * как у строки времени под пузырём: края звонков и пузырей на одной линии.
 *
 * 2.11.2: только в классической переписке; в беседе — пузырём (CallBubble).
 */
@Composable
private fun CallLine(event: ConversationViewModel.CallEvent) {
    val context = LocalContext.current
    val typeRes = when (event.type) {
        CallType.INCOMING -> R.string.call_incoming
        CallType.OUTGOING -> R.string.call_outgoing
        CallType.MISSED -> R.string.call_missed
        CallType.REJECTED -> R.string.call_rejected
        CallType.BLOCKED -> R.string.call_blocked
        CallType.VOICEMAIL -> R.string.call_voicemail
    }
    val icon = when (event.type) {
        CallType.OUTGOING -> OgnelissIcons.CallMade
        CallType.MISSED -> OgnelissIcons.CallMissed
        // «Отклонён» — трубкой «положить», а не ⊘: ⊘ — только у заблокированных, иначе
        // человек решит, что номер в чёрном списке (2.9.29, этап 7, обзор окон А9)
        CallType.REJECTED -> OgnelissIcons.CallEnd
        CallType.BLOCKED -> OgnelissIcons.Block
        else -> OgnelissIcons.CallReceived
    }
    val missed = event.type == CallType.MISSED
    val color = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    // 2.7.0: у стрелки свой цвет по настройке «Цветные стрелки вызовов»; подпись — как была
    val arrowColor = com.ogneliss.dialer.ui.theme.callArrowTint(event.type, color)
    val time = remember(event.date) { DateUtils.formatDateTime(context, event.date, DateUtils.FORMAT_SHOW_TIME) }
    val duration = if (event.durationSec > 0) {
        String.format(java.util.Locale.ROOT, "%d:%02d", event.durationSec / 60, event.durationSec % 60)
    } else null
    // Свой звонок — справа, звонок собеседника (и пропущенный) — слева
    val mine = event.type == CallType.OUTGOING
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.xs, vertical = Space.xs),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = arrowColor, modifier = Modifier.size(FlowUi.iconSizeInline))
        Spacer(Modifier.width(Space.xs))
        Text(
            listOfNotNull(stringResource(typeRes), duration, time).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
        event.simSlot?.let { slot ->
            Spacer(Modifier.width(Space.xs))
            com.ogneliss.dialer.ui.components.SimBadge(slot)
        }
    }
}

/**
 * Звонок в ленте беседы (2.2.0: строкой; 2.11.0 — пузырём, как в мессенджерах).
 *
 * ── По сторонам, как сообщения (2.4.5) ─────────────────────────────────────
 * Исходящий — справа, как свои сообщения; входящий, пропущенный, отклонённый —
 * слева, как сообщения собеседника.
 *
 * ── Пузырём (2.11.0, автор: «диалер превратим в мессенджер, но оставим упор
 * на звонок») ───────────────────────────────────────────────────────────────
 * Было: строка мельче сообщений — «контекст переписки». Стало: звонок — такая же
 * реплика беседы, пузырём в цвет своей стороны: тип значком и словом
 * (пропущенный — цветом ошибки), длительность, ниже — время, номер (если номеров
 * несколько) и карта. Касание — перезвонить на номер этого звонка, как в Telegram
 * и WhatsApp. 2.11.6: в пузыре — одна строка, высотой как SMS в строку; время,
 * номер и карта — под пузырём, как у SMS (разбор — «Ритм высоты пузырей»).
 */
@Composable
private fun CallBubble(
    event: ConversationViewModel.CallEvent,
    incomingColor: Color,
    /** Подпись номера звонка — у человека с несколькими номерами; null — нет. */
    numberLabel: String?,
    /** Перезвонить; null — пузырь не нажимается (режим выбора, буквенный отправитель). */
    onClick: (() -> Unit)?
) {
    val context = LocalContext.current
    val typeRes = when (event.type) {
        CallType.INCOMING -> R.string.call_incoming
        CallType.OUTGOING -> R.string.call_outgoing
        CallType.MISSED -> R.string.call_missed
        CallType.REJECTED -> R.string.call_rejected
        CallType.BLOCKED -> R.string.call_blocked
        CallType.VOICEMAIL -> R.string.call_voicemail
    }
    val icon = when (event.type) {
        CallType.OUTGOING -> OgnelissIcons.CallMade
        CallType.MISSED -> OgnelissIcons.CallMissed
        // «Отклонён» — трубкой «положить», а не ⊘: ⊘ — только у заблокированных, иначе
        // человек решит, что номер в чёрном списке (2.9.29, этап 7, обзор окон А9)
        CallType.REJECTED -> OgnelissIcons.CallEnd
        CallType.BLOCKED -> OgnelissIcons.Block
        else -> OgnelissIcons.CallReceived
    }
    val missed = event.type == CallType.MISSED
    // Свой звонок — справа, звонок собеседника (и пропущенный) — слева
    val mine = event.type == CallType.OUTGOING
    val container = if (mine) MaterialTheme.colorScheme.primaryContainer else incomingColor
    val onContainer = if (mine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val titleColor = if (missed) MaterialTheme.colorScheme.error else onContainer
    val metaColor = if (mine) onContainer.copy(alpha = META_ALPHA) else MaterialTheme.colorScheme.onSurfaceVariant
    // 2.7.0: у стрелки свой цвет по настройке «Цветные стрелки вызовов»
    val arrowColor = com.ogneliss.dialer.ui.theme.callArrowTint(event.type, if (missed) titleColor else metaColor)
    val time = remember(event.date) { DateUtils.formatDateTime(context, event.date, DateUtils.FORMAT_SHOW_TIME) }
    val duration = if (event.durationSec > 0) {
        String.format(java.util.Locale.ROOT, "%d:%02d", event.durationSec / 60, event.durationSec % 60)
    } else null
    val shape = MaterialTheme.shapes.large
    Column(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = container,
            contentColor = onContainer,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .then(
                    if (onClick != null) Modifier.clickable(
                        onClickLabel = stringResource(R.string.missed_call_back),
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onClick
                    ) else Modifier
                )
        ) {
            Row(
                Modifier
                    .heightStep(bubbleStep())
                    .padding(horizontal = Space.m, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, tint = arrowColor, modifier = Modifier.size(CALL_BUBBLE_ICON))
                Spacer(Modifier.width(Space.s))
                Text(
                    listOfNotNull(stringResource(typeRes), duration).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = titleColor
                )
            }
        }
        // Время, номер и карта — под пузырём, как у SMS (2.11.6: были второй строкой в пузыре)
        Row(
            Modifier.padding(horizontal = Space.xs, vertical = Space.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                listOfNotNull(time, numberLabel).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            event.simSlot?.let { slot ->
                Spacer(Modifier.width(Space.xs))
                com.ogneliss.dialer.ui.components.SimBadge(slot)
            }
        }
    }
}

/*
 * РИТМ ВЫСОТЫ ПУЗЫРЕЙ БЕСЕДЫ (2.11.6).
 *
 * Автор: «в беседе высота постоянно разная в зависимости от наполнения. Надо сделать
 * более красивым, например взять минимальную и остальные делать кратно ей (×2, ×3)».
 * Шаг — высота пузыря SMS в одну строку (строка текста SMS с его размером из настроек
 * и отступы пузыря). Пузырь выше — растягивается до ближайшей кратной шагу, текст —
 * по середине: в одну строку — ×1, в две — ×2, в три и четыре — ×3. Звонок — в одну
 * строку (время и карта — под пузырём, как у SMS), то есть ×1, как короткое SMS.
 * Добавка не больше шага, и длинные сообщения не раздуваются.
 * Классическая переписка — как была: в ней ритма не просили.
 */

/** Шаг высоты — пузырь SMS в одну строку текста. */
@Composable
private fun bubbleStep(): androidx.compose.ui.unit.Dp {
    val style = smsBodyStyle()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val line = with(density) {
        when {
            style.lineHeight.isSp -> style.lineHeight.toDp()
            style.lineHeight.isEm && style.fontSize.isSp -> (style.fontSize * style.lineHeight.value).toDp()
            style.fontSize.isSp -> (style.fontSize * LINE_HEIGHT_FALLBACK).toDp()
            else -> Space.xl
        }
    }
    return line + Space.s * 2
}

/** Высота — ближайшая сверху кратная [step] (null — своя); содержимое — по середине. */
private fun Modifier.heightStep(step: androidx.compose.ui.unit.Dp?): Modifier =
    if (step == null) this else layout { measurable, constraints ->
        val stepPx = step.roundToPx().coerceAtLeast(1)
        val placeable = measurable.measure(constraints.copy(minHeight = 0))
        // Доли пикселя шрифта не должны давать лишний шаг: допуск STEP_SLACK
        val over = (placeable.height - STEP_SLACK.roundToPx()).coerceAtLeast(1)
        val steps = (over + stepPx - 1) / stepPx
        val height = (steps * stepPx).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
    }

/** Допуск к шагу высоты: строка шрифта бывает на пиксель выше своей высоты строки. */
private val STEP_SLACK = 2.dp

/** Высота строки, когда у стиля она не задана, — от размера шрифта. */
private const val LINE_HEIGHT_FALLBACK = 1.5f

/**
 * SMS в очереди (2.2.0): свой пузырь бледнее отправленного, под ним —
 * «Отправляется» или «Запланировано на …» и действия словами.
 * Ничего не всплывает поверх ленты и строки ввода — автор: «отмена
 * отправки, только чтобы не сильно мешало и не перекрывало интерфейс».
 */
@Composable
internal fun QueuedBubble(queued: ConversationViewModel.Queued, onCancel: (Long) -> Unit, onSendNow: (Long) -> Unit) {
    val context = LocalContext.current
    val whenText = remember(queued.atMillis) {
        DateUtils.formatDateTime(
            context, queued.atMillis,
            DateUtils.FORMAT_SHOW_TIME or (if (DateUtils.isToday(queued.atMillis)) 0 else DateUtils.FORMAT_SHOW_DATE)
        )
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = Space.xxs),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                queued.body,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (queued.scheduled) {
                Icon(
                    OgnelissIcons.Schedule, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(FlowUi.iconSizeInline)
                )
            }
            Text(
                if (queued.scheduled) stringResource(R.string.sms_scheduled_for, whenText)
                else stringResource(R.string.sms_status_sending),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.xs)
            )
            if (queued.scheduled) QueueLink(stringResource(R.string.sms_send_now)) { onSendNow(queued.id) }
            QueueLink(stringResource(R.string.sms_undo)) { onCancel(queued.id) }
        }
    }
}

/** Действие под пузырём очереди — словом, цветом действия; касание не меньше 48 dp по высоте. */
@Composable
private fun QueueLink(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = Space.s, vertical = Space.m)
    )
}

/**
 * Ключи строк ленты в порядке LazyColumn выше (очередь, затем сообщения
 * и звонки с подписями дней) — номер строки для прокрутки к найденному.
 */
private fun orderedKeys(queued: List<ConversationViewModel.Queued>, newestFirst: List<Any>): List<String> {
    val out = ArrayList<String>(newestFirst.size * 2 + queued.size)
    queued.forEach { out += "queued:" + it.id }
    newestFirst.forEachIndexed { index, entry ->
        val key = if (entry is Message) entry.key else (entry as ConversationViewModel.CallEvent).key
        val date = if (entry is Message) entry.date else (entry as ConversationViewModel.CallEvent).date
        out += key
        val older = newestFirst.getOrNull(index + 1)
        val olderDate = when (older) {
            is Message -> older.date
            is ConversationViewModel.CallEvent -> older.date
            else -> null
        }
        if (olderDate == null || !sameDay(olderDate, date)) out += "day:$key"
    }
    return out
}

/** Подсветка найденного сообщения. */
private const val HIGHLIGHT_MS = 2_500L

/** Текст выбранных для копирования и пересылки: по порядку, через пустую строку. */
private fun joinForCopy(messages: List<Message>): String =
    messages.sortedBy { it.date }.map { it.body }.filter { it.isNotBlank() }.joinToString("\n\n")

/** «Отправить позже» — по умолчанию через час: окно сразу предлагает разумное. */
private const val SCHEDULE_DEFAULT_MS = 60 * 60_000L

/** «Сегодня», «Вчера», «ср, 4 нояб.» — как группы давности в журнале. */
@Composable
internal fun DayCaption(date: Long) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val label = remember(date, resources) {
        when {
            DateUtils.isToday(date) -> resources.getString(R.string.date_group_today)
            DateUtils.isToday(date + DateUtils.DAY_IN_MILLIS) -> resources.getString(R.string.date_group_yesterday)
            else -> DateUtils.formatDateTime(
                context, date,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
            )
        }
    }
    /*
     * Подпись дня — плашкой по центру, как в беседе Ogneliss Mail (2.2.2,
     * `_DayChip`): фон surfaceContainerHighest, радиус плашки (12 dp),
     * поля 12 × 4. Было: текстом без подложки — в цветной ленте пузырей
     * терялся между сообщениями.
     */
    Box(Modifier.fillMaxWidth().padding(vertical = Space.s), contentAlignment = Alignment.Center) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.small) {
            Text(
                label,
                Modifier.padding(horizontal = Space.m, vertical = Space.xs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Пузырь сообщения.
 *
 * Своё — справа, на primaryContainer; чужое — слева, в тоне собеседника
 * (2.1.3, AvatarPalette.bubble; было — surfaceContainerHigh, в светлой
 * теме белое на белом): цвет, а не только сторона, — для тех, кто
 * читает переписку крупным шрифтом, где пузыри во всю ширину.
 * Касание неотправленного — повтор; долгое нажатие — шторка действий.
 * Картинки MMS — квадратом 220 dp, касание открывает просмотр.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Bubble(
    message: Message,
    incomingColor: Color,
    /**
     * Кто написал — вслух, перед текстом (27.12.2026): имя или «Входящее SMS»; у своих — «Вы».
     * Своё и чужое отличались только цветом и стороной, и с TalkBack было не понять, чьё это.
     */
    author: String,
    /** Время под пузырём: у идущих подряд — только под последним (2.1.3). */
    showTime: Boolean,
    /** Б15: продолжает сообщение выше (та же сторона, подряд); нижний край группы — `!showTime`. */
    joinsOlder: Boolean = false,
    /** Последнее своё сообщение в переписке: под ним «Доставлено» (Б12, 2.9.33). */
    lastOwn: Boolean,
    /** В избранном — звёздочка у времени (2.2.0). */
    starred: Boolean,
    /** Подпись номера у времени (2.11.0): у человека с несколькими номерами; null — нет. */
    numberLabel: String? = null,
    onLongPress: (Message) -> Unit,
    /** Режим выбора (2.2.0): касание отмечает; null — обычное касание. */
    onClick: ((Message) -> Unit)?,
    /** В режиме выбора — отмечено ли: TalkBack говорит вместе с текстом; null — не выбирают. */
    checked: Boolean? = null,
    onRetry: (Message) -> Unit,
    onDownload: (Message) -> Unit,
    onOpenImage: (String) -> Unit,
    /**
     * Текст выделяется прямо в пузыре (2.11.2): долгое нажатие по тексту — выделение
     * с ручками, а не действия с сообщением (у пузыря долгое нажатие на это время снято,
     * иначе они спорили бы за один жест). Разбор — у MessageList.
     */
    textSelectable: Boolean = false,
    /** Беседа (2.11.6): высота пузыря — кратная однострочному (bubbleStep); классика — как была. */
    rhythm: Boolean = false
) {
    val context = LocalContext.current
    val mine = message.outgoing
    val spokenAuthor = if (mine) stringResource(R.string.sms_me) else author
    val failed = message.status == Message.Status.FAILED
    val hold = remember { MutableInteractionSource() }
    val notDownloaded = message.status == Message.Status.NOT_DOWNLOADED
    // Код ищется только во входящих: в своём сообщении он человеку не нужен
    val code = remember(message.key, message.body) {
        if (mine) null else OtpDetector.code(message.body)
    }
    /*
     * Визитки (2.11.2): из частей MMS (text/x-vcard) и из текста SMS. Текст без блоков
     * BEGIN:VCARD… — что останется рядом с карточкой.
     */
    val bodyCards = remember(message.key, message.body) { com.ogneliss.dialer.sms.VCards.find(message.body) }
    val shownBody = remember(message.key, message.body, bodyCards) {
        com.ogneliss.dialer.sms.VCards.textWithout(message.body, bodyCards)
    }
    val cards = remember(message.key, message.attachments, bodyCards) {
        message.attachments.mapNotNull { it.text }
            .flatMap { com.ogneliss.dialer.sms.VCards.find(it) }
            .map { it.card } + bodyCards.map { it.card }
    }
    val container = if (mine) MaterialTheme.colorScheme.primaryContainer else incomingColor
    val onContainer = if (mine) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val time = remember(message.date) {
        DateUtils.formatDateTime(context, message.date, DateUtils.FORMAT_SHOW_TIME)
    }
    /*
     * «Отправлено» и «Получено» не пишем: это обычное состояние, шум под каждым пузырём.
     * «Доставлено» (Б12, 2.9.33, обзор UI) — только под последним своим, как в Google Messages:
     * раньше стояло под каждым своим. У прочих время и состояние — по касанию пузыря.
     */
    var revealed by remember(message.key) { mutableStateOf(false) }
    val statusText = when (message.status) {
        Message.Status.SENDING -> stringResource(R.string.sms_status_sending)
        Message.Status.DELIVERED -> if (lastOwn || revealed) stringResource(R.string.sms_status_delivered) else null
        Message.Status.FAILED -> stringResource(R.string.sms_status_failed)
        Message.Status.NOT_DOWNLOADED -> stringResource(R.string.sms_status_not_downloaded)
        else -> null
    }
    /*
     * СООБЩЕНИЯ ПОДРЯД — ГРУППОЙ (Б15, 2.9.34, обзор UI; как в Google Messages). Внутри группы
     * зазор 2 dp, между группами 8 dp; углы со своей стороны внутри группы малые, внешние —
     * из темы (настройка «Углы» действует). Было: все пузыри одной формы через 4 dp — подряд
     * идущие сообщения выглядели отдельными репликами.
     */
    val joinsNewer = !showTime
    val big = MaterialTheme.shapes.large
    val small = androidx.compose.foundation.shape.CornerSize(GROUP_CORNER)
    val bubbleShape = if (mine) big.copy(
        topEnd = if (joinsOlder) small else big.topEnd,
        bottomEnd = if (joinsNewer) small else big.bottomEnd
    ) else big.copy(
        topStart = if (joinsOlder) small else big.topStart,
        bottomStart = if (joinsNewer) small else big.bottomStart
    )
    Column(
        Modifier.fillMaxWidth().padding(
            top = if (joinsOlder) GROUP_GAP_HALF else Space.xs,
            bottom = if (joinsNewer) GROUP_GAP_HALF else Space.xs
        ),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start
    ) {
        /*
         * Не отправлено — красный значок у пузыря всегда (автор, 01.12.2026: «ошибки отправки SMS
         * нужно показывать значком всегда»). Подпись под пузырём остаётся: в ней «нажмите, чтобы
         * повторить»; поэтому значок для TalkBack без описания — не читать дважды.
         */
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (failed) Icon(
                OgnelissIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(end = Space.xs).size(FAILED_ICON)
            )
            Surface(
                color = container,
                contentColor = onContainer,
                shape = bubbleShape,
                modifier = Modifier
                    .holdScale(hold)
                    .widthIn(max = 320.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        interactionSource = hold,
                        // Касание: не отправлено — повтор; MMS не загружено — скачать (2.1.0)
                        onClick = {
                            when {
                                onClick != null -> onClick(message)
                                failed -> onRetry(message)
                                notDownloaded -> onDownload(message)
                                else -> revealed = !revealed
                            }
                        },
                        onLongClick = if (textSelectable) null else ({ onLongPress(message) }),
                        onLongClickLabel = if (textSelectable) null else stringResource(R.string.sms_message_actions)
                    )
                    // Описание не заменяет текст, а читается перед ним: пузырь собирает и содержимое
                    .semantics {
                        contentDescription = spokenAuthor
                        checked?.let { toggleableState = ToggleableState(it) }
                    }
            ) {
                Column(
                    Modifier
                        .heightStep(if (rhythm) bubbleStep() else null)
                        .padding(horizontal = Space.m, vertical = Space.s)
                ) {
                    message.subject?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.titleSmall)
                    }
                    message.attachments.filter { it.contentType.startsWith("image/") }.forEach { image ->
                        AsyncImage(
                            model = image.uri,
                            contentDescription = stringResource(R.string.sms_picture),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .padding(vertical = Space.xs)
                                .size(220.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenImage(image.uri) }
                        )
                    }
                    val linkColor = if (mine) onContainer else MaterialTheme.colorScheme.primary
                    // Визитки (2.11.2, VCards): карточкой; служебные строки BEGIN:VCARD… из текста убраны
                    cards.forEach { card ->
                        ContactCardInBubble(card, linkColor = linkColor, enabled = onClick == null, textStyle = smsBodyStyle())
                    }
                    if (shownBody.isNotBlank()) {
                        // Ссылки, почта, номера и даты — нажимаются (2.5.0, MessageLinks); в режиме выбора — нет
                        if (textSelectable) SelectionContainer {
                            LinkedBody(message, shownBody, linkColor = linkColor, enabled = onClick == null)
                        } else LinkedBody(message, shownBody, linkColor = linkColor, enabled = onClick == null)
                    } else if (notDownloaded && message.subject.isNullOrBlank()) {
                        // Пустой пузырь не читается — хотя бы «MMS»
                        Text(stringResource(R.string.sms_mms), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (code != null) {
            AssistChip(
                onClick = { SmsClipboard.copy(context, code, SmsClipboard.Kind.CODE) },
                label = { Text(stringResource(R.string.sms_copy_code_action, code)) },
                leadingIcon = {
                    Icon(OgnelissIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline))
                },
                modifier = Modifier.padding(top = Space.xs)
            )
        }
        if (showTime || revealed || statusText != null || starred) Row(
            Modifier.padding(horizontal = Space.xs, vertical = Space.xxs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (starred) {
                Icon(
                    OgnelissIcons.Star,
                    contentDescription = stringResource(R.string.sms_starred),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(STAR_SIZE).padding(end = Space.xxs)
                )
            }
            if (showTime || revealed || statusText != null) Text(
                listOfNotNull(time, numberLabel, statusText).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    failed -> MaterialTheme.colorScheme.error
                    notDownloaded -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

/**
 * ТЕКСТ СООБЩЕНИЯ СО ССЫЛКАМИ (2.5.0). Автор, по снимку переписки с банком:
 * «в SMS не выделены ссылки и даты». Найденное (MessageLinks) — подчёркнуто,
 * во входящих — цветом акцента; касание:
 * • ссылка — в браузер (адрес без «http» — как https);
 * • почта — в почтовое приложение;
 * • номер — шторка «Позвонить, Написать, Создать контакт, Копировать» (2.11.2,
 *   MessageLinkParts; было — в наш набор под перепиской, на экране не менялось
 *   ничего). Позвонить — ещё одно касание: номер из SMS мог прислать кто угодно;
 * • дата — новое событие в календаре на этот день, описание — текст SMS.
 * Нет приложения для действия — ничего не происходит (в журнал): это не
 * критично, и окно с ошибкой здесь лишнее (правило автора 08.11.2026).
 * Долгое нажатие по-прежнему открывает действия с сообщением.
 */
@Composable
private fun LinkedBody(message: Message, body: String, linkColor: Color, enabled: Boolean) {
    val context = LocalContext.current
    val bodyStyle = smsBodyStyle()
    // Номер — шторкой (2.11.2, MessageLinkParts); нет обработчика — в набор, как раньше
    val handler = LocalMessageLinkHandler.current
    val spans = remember(message.key, body) {
        com.ogneliss.dialer.sms.MessageLinks.find(body, message.date)
    }
    if (spans.isEmpty() || !enabled) {
        Text(body, style = bodyStyle)
        return
    }
    val styles = androidx.compose.ui.text.TextLinkStyles(
        androidx.compose.ui.text.SpanStyle(
            color = linkColor,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
        )
    )
    val text = remember(body, spans, styles, handler) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(body)
            spans.forEach { span ->
                addLink(
                    androidx.compose.ui.text.LinkAnnotation.Clickable(span.kind.name, styles) {
                        if (span.kind == com.ogneliss.dialer.sms.MessageLinks.Kind.PHONE && handler != null) {
                            handler.openPhone(span.target)
                        } else openMessageLink(context, span, message.body)
                    },
                    span.start, span.end
                )
            }
        }
    }
    Text(text, style = bodyStyle)
}

/*
 * РАЗМЕР ТЕКСТА SMS (2.8.5, форум: «увеличение шрифта только СМС, без увеличения
 * всего интерфейса»). Множитель из настроек (SMS → «Размер текста SMS») — поверх
 * размера шрифта приложения, только для текста сообщений; строки растут вместе
 * с кеглем, иначе крупный текст наезжал бы строка на строку.
 */
internal val LocalSmsTextScale = androidx.compose.runtime.staticCompositionLocalOf { 1f }

@Composable
private fun smsBodyStyle(): androidx.compose.ui.text.TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    val k = LocalSmsTextScale.current
    return if (k == 1f) base else base.copy(fontSize = base.fontSize * k, lineHeight = base.lineHeight * k)
}

/** Действие по касанию найденного в SMS (разбор у LinkedBody). */
private fun openMessageLink(context: android.content.Context, span: com.ogneliss.dialer.sms.MessageLinks.Span, body: String) {
    val intent = when (span.kind) {
        com.ogneliss.dialer.sms.MessageLinks.Kind.URL ->
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(span.target))
        com.ogneliss.dialer.sms.MessageLinks.Kind.EMAIL ->
            android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:" + span.target))
        // В свой набор, а не звонок сразу: номер в SMS мог прислать кто угодно
        com.ogneliss.dialer.sms.MessageLinks.Kind.PHONE ->
            android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", span.target, null))
                .setPackage(context.packageName)
        com.ogneliss.dialer.sms.MessageLinks.Kind.DATE -> {
            val date = span.date ?: return
            // Событие на весь день: календарь ждёт полночь по UTC (CalendarContract.Events.ALL_DAY)
            val start = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            android.content.Intent(android.content.Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start + 24 * 60 * 60_000L)
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, body)
        }
    }.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { com.ogneliss.dialer.log.Logger.w("SmsLinks", "Нечем открыть ${span.kind}", it) }
}

/** Звёздочка избранного у времени — по высоте строки времени. */
private val STAR_SIZE = 14.dp
/** Значок «не отправлено» у пузыря (2.9.33). */
private val FAILED_ICON = 20.dp
/** Б15: малый угол пузыря внутри группы и половина зазора внутри группы (2 + 2… → 2 dp). */
private val GROUP_CORNER = 4.dp
private val GROUP_GAP_HALF = 1.dp

/** Портрет в шапке беседы — меньше строки списка: шапка ниже (2.11.0: 36 → 40, в шапке три строки). */
private val HEADER_AVATAR = 40.dp

/** Портрет пустой беседы (2.11.0). */
private val EMPTY_AVATAR = 96.dp

/** Значок типа в пузыре звонка (2.11.0). */
private val CALL_BUBBLE_ICON = 20.dp

/** Стрелка своего звонка — приглушённым цветом пузыря (2.11.0; время и карта с 2.11.6 — под пузырём). */
private const val META_ALPHA = 0.72f

/**
 * Список кончился, а палец ещё идёт вверх (2.12.4): остаток движения шторке не отдаётся — она уже
 * раскрыта, и рывок только подбрасывал её. Вниз — по-прежнему: смахнуть и закрыть.
 */
private object StayDown : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) available else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y < 0f) available else Velocity.Zero
}

/** Над содержимым панели «Сведения»: её ручка (48 dp) и полоска беседы под строкой состояния. */
private val INFO_PANEL_ABOVE = 64.dp

/** Высота одной строки поля сообщения (TextField): по её середине стоят кнопки ряда (2.8.9). */
internal val COMPOSE_ROW = 56.dp

/** «Отправить» внутри поля (2.12.0; было 56 рядом с полем): цель касания 48 dp. */
private val SEND_BUTTON = 48.dp

/** Пять мест действий в одной строке с полем — телефон боком (2.12.0, ChatActionsPlace.BESIDE). */
internal fun Modifier.chatActionsBeside(): Modifier = padding(start = Space.xs).width(300.dp).height(COMPOSE_ROW)

/** Сообщения одной стороны не дальше этого друг от друга — под одним временем. */
internal const val TIME_GROUP_MS = 3 * 60_000L

// ── Строка ввода ─────────────────────────────────────────────────────────────

/**
 * Низ переписки — остров, как нижняя панель главного экрана (2.12.0, PanelIsland).
 *
 * Сверху — поле во всю ширину, до шести строк: смайлы слева, скрепка (картинки MMS —
 * только у приложения SMS по умолчанию) и «Отправить» справа. Ниже — пять мест:
 * SIM, номер, «Позвонить», «Сведения», «Ещё» (ChatActions): всё, до чего раньше
 * тянулись в шапку, — у большого пальца.
 *
 * «Позвонить» и «Отправить» стоят каждая на своём месте всегда: до 2.12.0 они менялись
 * на одном, и палец, привыкший к отправке, звонил. Долгое нажатие: у «Позвонить» —
 * звонок с другой карты, у «Отправить» — «Отправить позже».
 *
 * Без роли SMS вместо поля — «Написать»: номер и карта уходят приложению SMS человека
 * (ConversationViewModel.handOff).
 */
@OptIn(ExperimentalFoundationApi::class)
/**
 * СКРЕПКА БЕСЕДЫ (2.11.13): «Картинка» (MMS, 2.1.0) и «Контакт» — текстом имя и номера
 * (ContactShareText). Без MMS в меню один «Контакт» — касание открывает выбор сразу.
 * Было (2.11.1): скрепка только для картинок и только при MMS.
 */
@Composable
private fun AttachButton(
    pictures: Boolean,
    onPickImages: () -> Unit,
    onContactText: (String) -> Unit,
    /** «Отправить позже» (2.11.14): было только удержанием «Отправить»; null — нечего отправлять. */
    onSendLater: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.ogneliss.dialer.data.ContactShareText.read(context, uri)
            }
            // Без номеров — вставлять нечего; не критично, только журнал (ContactShareText)
            if (text != null) onContactText(text)
        }
    }
    val pickContactSafe: () -> Unit = {
        // Приложения «Контакты» нет — выбор не открыть; не критично, только журнал
        runCatching { pickContact.launch(null) }
            .onFailure { com.ogneliss.dialer.log.Logger.w("AttachButton", "Выбор контакта не открылся: ${it.javaClass.simpleName}") }
    }
    Box {
        IconButton(onClick = { if (pictures || onSendLater != null) open = true else pickContactSafe() }) {
            // Скрепка наклонена, как в мессенджерах
            Icon(
                OgnelissIcons.AttachFile,
                contentDescription = stringResource(R.string.sms_attach),
                modifier = Modifier.rotate(ATTACH_TILT)
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ScaledSheetContent {
                if (pictures) DropdownMenuItem(
                    text = { Text(stringResource(R.string.sms_attach_picture), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onPickImages() },
                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                    leadingIcon = { Icon(OgnelissIcons.Image, contentDescription = null) }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.sms_attach_contact), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; pickContactSafe() },
                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                    leadingIcon = { Icon(OgnelissIcons.Person, contentDescription = null) }
                )
                if (onSendLater != null) DropdownMenuItem(
                    text = { Text(stringResource(R.string.sms_send_later), style = MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onSendLater() },
                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                    leadingIcon = { Icon(OgnelissIcons.Schedule, contentDescription = null) }
                )
            }
        }
    }
}

@Composable
private fun ComposeBar(
    state: ConversationViewModel.UiState,
    /** Открытый номер — пока номера человека не прочитаны. */
    address: String,
    onDraft: (String) -> Unit,
    onPickImages: () -> Unit,
    onRemoveImage: (Uri) -> Unit,
    onSelectSim: (Int) -> Unit,
    onSend: () -> Unit,
    /** Долгое нажатие на «Отправить» — «Отправить позже» (2.2.0); с картинками нет. */
    onSendLater: () -> Unit,
    /** Чип номера (2.11.0): звонить и писать на этот номер. */
    onSelectNumber: (String) -> Unit,
    /** «Позвонить» (2.12.0): на выбранный номер с выбранной карты. */
    onCall: () -> Unit,
    onCallWithSim: (com.ogneliss.dialer.data.SimSlot) -> Unit,
    /** Свой цвет карты звонка (2.11.10); null — зелёная. */
    callFill: Color?,
    /** «Сведения» и «Ещё» на панели (2.12.0); [onMore] null — действий нет. */
    onInfo: () -> Unit,
    onMore: (() -> Unit)?,
    /** «Написать» без роли SMS (2.11.0). */
    onHandOff: () -> Unit,
    /** Недавние смайлы панели (2.11.6). */
    recentEmoji: List<String> = emptyList(),
    /** Смайл выбран в панели — в недавние (2.11.6). */
    onEmojiPicked: (String) -> Unit = {}
) {
    val smsMode = state.isDefaultSms
    val hasContent = state.draft.isNotBlank() || state.images.isNotEmpty()
    val canSendNow = smsMode && !state.sending && hasContent

    /*
     * ПОЛЕ С КУРСОРОМ (2.11.6): смайл из панели встаёт в место курсора. Текст — из
     * состояния беседы, курсор и набор клавиатуры — свои, как у поля со строкой
     * (BasicTextField(String)). Текст сменился не отсюда (черновик из базы, очистка
     * после отправки) — курсор в конец.
     */
    var fieldState by remember { mutableStateOf(TextFieldValue(state.draft, TextRange(state.draft.length))) }
    val fieldValue = if (fieldState.text == state.draft) fieldState
    else TextFieldValue(state.draft, TextRange(state.draft.length))
    val onFieldChange: (TextFieldValue) -> Unit = { v ->
        fieldState = v
        if (v.text != state.draft) onDraft(v.text)
    }
    val emoji = rememberEmojiPanelState()
    val place = chatActionsPlace(shown = state.dialable, emojiOpen = emoji.open)
    val target = state.target.ifBlank { address }
    val actions: @Composable (Modifier) -> Unit = { modifier ->
        ChatActions(
            sims = state.sims,
            subId = state.subId,
            onSelectSim = onSelectSim,
            targetLabel = numberTail(target),
            target = { cell, labels -> NumberPlace(state.numbers, target, onSelectNumber, cell, labels) },
            canDial = true,
            onCall = onCall,
            onCallWithSim = onCallWithSim,
            callFill = callFill,
            // Человек, а не «i» (автор, 27.12.2026): за кнопкой — его карточка; в группе — «Участники»
            infoIcon = OgnelissIcons.Person,
            infoLabelRes = R.string.subscriber_details,
            onInfo = onInfo,
            onMore = onMore,
            modifier = modifier
        )
    }
    ComposeIsland {
        Column(
            Modifier
                .fillMaxWidth()
                // Под рядом действий своего отступа нет: он в высоте ряда
                .padding(start = Space.s, end = Space.s, top = Space.s, bottom = if (place == ChatActionsPlace.BELOW) 0.dp else Space.s)
        ) {
            if (state.images.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    modifier = Modifier.padding(start = Space.s, bottom = Space.s)
                ) {
                    items(state.images, key = { it.toString() }) { uri ->
                        Box {
                            AsyncImage(
                                model = uri,
                                contentDescription = stringResource(R.string.sms_picture),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp).clip(MaterialTheme.shapes.medium)
                            )
                            /*
                             * Касание — по квадрату 48 dp вокруг крестика, сам крестик прежний — 22 dp
                             * в углу картинки (2.9.29, этап 7, обзор окон А16: цель касания была 22 dp).
                             * Квадрат сдвинут так, что середина крестика — там же, где была.
                             */
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = REMOVE_SHIFT, y = -REMOVE_SHIFT)
                                    .size(48.dp)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { onRemoveImage(uri) },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    color = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        OgnelissIcons.Close,
                                        contentDescription = stringResource(R.string.sms_remove_picture),
                                        modifier = Modifier.padding(Space.xxs)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            /*
             * ПОЛЕ — ВО ВСЮ ШИРИНУ (2.12.0, автор выбрал вариант «Нижняя панель» 27.12.2026):
             * скрепка (2.11.1) и «Отправить» — в поле справа, у последней строки: поле растёт
             * вверх до шести строк, а кнопки остаются у пальца. Звонок, SIM и номер — рядом под
             * полем (ChatActions). Было: SIM слева от поля, справа — трубка, пока поле
             * пустое, и «Отправить» на её месте.
             */
            // 2.11.13: скрепка — и без MMS: в ней «Контакт» текстом (ContactShareText)
            Row(verticalAlignment = Alignment.Bottom) {
                if (smsMode) {
                    SmsComposeCursorField(
                        fieldValue, onFieldChange, Modifier.weight(1f),
                        focusRequester = emoji.focusRequester,
                        leading = { EmojiToggleButton(emoji) },
                        trailing = {
                            AttachButton(
                                pictures = state.mmsEnabled,
                                onPickImages = onPickImages,
                                // Картинки (MMS) уходят сразу — отложить можно только текст
                                onSendLater = onSendLater.takeIf { canSendNow && state.images.isEmpty() },
                                onContactText = { text ->
                                    // Контакт — с новой строки, если в поле уже есть текст
                                    val before = fieldValue.text.substring(0, fieldValue.selection.min.coerceIn(0, fieldValue.text.length))
                                    val insert = if (before.isNotEmpty() && !before.endsWith("\n")) "\n$text" else text
                                    val edit = EmojiEditing.insert(fieldValue.text, fieldValue.selection.start, fieldValue.selection.end, insert)
                                    onFieldChange(TextFieldValue(edit.text, TextRange(edit.cursor)))
                                }
                            )
                            // 2.11.10: свой цвет карты (SimFill) — заливкой: карты, с которой уйдёт SMS
                            val smsSlot = state.sims.firstOrNull { it.subscriptionId == state.subId }?.slotIndex
                                ?: state.sims.singleOrNull()?.slotIndex
                            ComposeSendButton(
                                enabled = canSendNow,
                                // С картинкой уйдёт одно MMS, сколько бы ни было текста
                                parts = if (state.images.isEmpty()) state.parts else 1,
                                onSend = onSend,
                                onSendLater = if (state.images.isEmpty()) onSendLater else null,
                                fill = smsSlot?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
                            )
                        }
                    )
                } else {
                    HandOffButton(enabled = state.dialable, onClick = onHandOff, modifier = Modifier.weight(1f))
                }
                if (place == ChatActionsPlace.BESIDE) actions(Modifier.chatActionsBeside())
            }
            if (place == ChatActionsPlace.BELOW) actions(Modifier.fillMaxWidth().height(FlowUi.panelRowHeight()))
            if (smsMode) {
                EmojiPanelSlot(
                    emoji,
                    recent = recentEmoji,
                    onPick = { e ->
                        val edit = EmojiEditing.insert(fieldValue.text, fieldValue.selection.start, fieldValue.selection.end, e)
                        onFieldChange(TextFieldValue(edit.text, TextRange(edit.cursor)))
                        onEmojiPicked(e)
                    },
                    onBackspace = {
                        val edit = EmojiEditing.deleteBefore(fieldValue.text, fieldValue.selection.start, fieldValue.selection.end)
                        onFieldChange(TextFieldValue(edit.text, TextRange(edit.cursor)))
                    }
                )
            }
        }
    }
}

/** Остров поля — в переписке и в группе (2.12.0): шириной с ленту (ReadableWidth), по центру. */
@Composable
internal fun ComposeIsland(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = com.ogneliss.dialer.ui.components.READABLE_MAX_WIDTH)
    ) {
        com.ogneliss.dialer.ui.components.PanelIsland(content = content)
    }
}

// ── Панель смайлов в строке ввода (2.11.6) ────────────────────────────────────

/**
 * Панель смайлов на месте клавиатуры (2.11.6, разбор — EmojiPanel).
 *
 * ── Высота — клавиатуры ────────────────────────────────────────────────────
 * Панель встаёт ровно туда, где была клавиатура, и той же высоты (последняя
 * увиденная; пока клавиатуры не было — EMOJI_PANEL_DEFAULT): лента и строка
 * ввода не прыгают. Пока клавиатура уезжает или выезжает, панель занимает
 * остаток — вместе они всегда одной высоты.
 *
 * ── Переключение ───────────────────────────────────────────────────────────
 * Кнопка в поле: смайл — спрятать клавиатуру и открыть панель (поле остаётся
 * в фокусе, курсор на месте), клавиатура — обратно. Касание поля при открытой
 * панели открывает клавиатуру, и панель уходит, когда та поднялась. «Назад» —
 * закрыть панель.
 */
@Stable
internal class EmojiPanelState(
    val focusRequester: FocusRequester,
    private val keyboard: androidx.compose.ui.platform.SoftwareKeyboardController?
) {
    var open by mutableStateOf(false)

    fun toggle() {
        if (open) {
            // Панель уйдёт сама, когда клавиатура встанет (EmojiPanelSlot)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
            open = true
        }
    }
}

@Composable
internal fun rememberEmojiPanelState(): EmojiPanelState {
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    return remember(keyboard) { EmojiPanelState(FocusRequester(), keyboard) }
}

/** Кнопка в поле: смайл — открыть панель, клавиатура — вернуть клавиатуру. */
@Composable
private fun EmojiToggleButton(state: EmojiPanelState) {
    IconButton(onClick = { state.toggle() }) {
        Icon(
            if (state.open) OgnelissIcons.Keyboard else OgnelissIcons.Mood,
            contentDescription = stringResource(if (state.open) R.string.emoji_keyboard else R.string.emoji_open)
        )
    }
}

/**
 * Место панели под строкой ввода. Высота — клавиатуры за вычетом того, что
 * клавиатура занимает сейчас (см. EmojiPanelState).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EmojiPanelSlot(
    state: EmojiPanelState,
    recent: List<String>,
    onPick: (String) -> Unit,
    onBackspace: () -> Unit
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navPx = WindowInsets.navigationBars.getBottom(density)
    // Клавиатура сейчас и куда она движется (выезжает — её полная высота, уезжает — 0)
    val keyboardPx = (WindowInsets.ime.getBottom(density) - navPx).coerceAtLeast(0)
    val keyboardTargetPx = (WindowInsets.imeAnimationTarget.getBottom(density) - navPx).coerceAtLeast(0)
    // Высота панели — последняя полная высота клавиатуры
    var panelPx by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(keyboardTargetPx) { if (keyboardTargetPx > 0) panelPx = keyboardTargetPx }
    val targetPx = if (panelPx > 0) panelPx else with(density) { EMOJI_PANEL_DEFAULT.roundToPx() }
    // Касание поля или кнопка «Клавиатура»: клавиатура встала — панель уходит
    val keyboardUp = keyboardTargetPx > 0 && keyboardPx >= keyboardTargetPx
    LaunchedEffect(keyboardUp) { if (keyboardUp) state.open = false }
    androidx.activity.compose.BackHandler(enabled = state.open) { state.open = false }
    if (!state.open) return
    val shownPx = (targetPx - keyboardPx).coerceAtLeast(0)
    if (shownPx == 0) return
    EmojiPanel(
        recent = recent,
        onPick = onPick,
        onBackspace = onBackspace,
        modifier = Modifier.height(with(density) { shownPx.toDp() })
    )
}

/**
 * «Написать» без роли SMS (2.11.0): на месте поля — кнопка той же высоты и формы;
 * номер и карта уходят приложению SMS человека.
 */
@Composable
private fun HandOffButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.heightIn(min = COMPOSE_ROW)
    ) {
        Row(
            Modifier.padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(OgnelissIcons.Textsms, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline))
            Spacer(Modifier.width(Space.s))
            Text(stringResource(R.string.action_write), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/**
 * «Отправить» — касание; долгое нажатие — «Отправить позже» (2.2.0, как в
 * мессенджерах). Своей кнопкой, а не FilledIconButton: у той нет долгого нажатия.
 * 2.8.9: не круг, а скруглённый квадрат — форма темы, как у кнопок вызова на
 * клавиатуре («Скругление углов» в настройках). 2.12.0: внутри поля справа, 48 dp —
 * одна и та же в переписке и в группе.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComposeSendButton(
    enabled: Boolean,
    onSend: () -> Unit,
    onSendLater: (() -> Unit)?,
    /** Свой цвет карты, с которой уйдёт SMS (2.11.10, SimColors.fill); null — цвет оформления. */
    fill: Color? = null,
    /**
     * Сколько SMS уйдёт (2.12.0): больше одной — «×2» в углу кнопки, человек видит, что платит
     * за две. Было — строкой «2 · 35» под полем; автор, 27.12.2026: «сколько осталось СМС
     * поднимает всё, может, уберём эту строку?» — остров подрастал посреди набора.
     */
    parts: Int = 1,
    /** Кому и с какой карты (2.12.4, группа) — для TalkBack: сама кнопка этого не показывает. */
    target: String? = null
) {
    // 2.1.0: отправить нельзя (нет SIM, режим полёта) — кнопка серая
    val canSms = com.ogneliss.dialer.util.LocalCallAvailability.current.canSms
    val container = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        canSms -> fill ?: MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        canSms -> if (fill != null) Color.White else MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.outline
    }
    val press = remember { MutableInteractionSource() }
    val fillShown by animateColorAsState(container, Motion.fade(), label = "sendFill")
    Box(
        Modifier
            // Зазор до края поля одинаков со всех сторон
            .padding(end = (COMPOSE_ROW - SEND_BUTTON) / 2)
            .pressScale(press)
            .size(SEND_BUTTON)
            .clip(MaterialTheme.shapes.medium)
            .background(fillShown)
            .combinedClickable(
                interactionSource = press,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onSend,
                onLongClick = onSendLater,
                onLongClickLabel = stringResource(R.string.sms_send_later)
            ),
        contentAlignment = Alignment.Center
    ) {
        val label = stringResource(R.string.sms_send)
        Icon(OgnelissIcons.Send, contentDescription = listOfNotNull(label, target, "$parts SMS".takeIf { parts > 1 || target != null }).joinToString(), tint = content)
        if (parts > 1) Text(
            "×$parts",
            style = MaterialTheme.typography.labelSmall.cappedAt(PARTS_MAX),
            color = content,
            // Кнопка уже сказала «2 SMS» — отдельно «×2» TalkBack не читает
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = Space.xs, bottom = Space.xxs).clearAndSetSemantics {}
        )
    }
}

/** «×2» на «Отправить» со шрифтом растёт до размера, при котором не закрывает значок. */
private val PARTS_MAX = 12.dp

/** Наклон скрепки в поле (2.11.1) — как в мессенджерах. */
private const val ATTACH_TILT = 45f

/**
 * Поле текста SMS — общее у переписки и ленты группы (2.10.4): та же форма, заливка
 * и клавиатура, чтобы строка ввода выглядела одинаково везде, где пишут SMS.
 *
 * [trailing] — кнопки внутри поля справа (2.11.1: скрепка; 2.12.0: и «Отправить»). Форма и заливка — у
 * подложки, а не у TextField: у TextField значки встают по середине высоты, и при
 * шести строках скрепка уезжала бы от пальца вверх; здесь она — у последней строки,
 * у пальца.
 */
@Composable
internal fun SmsComposeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /**
     * «Кому: Имя» у группы (2.12.0) — подписью самого поля: пока пусто — на месте подсказки,
     * с текстом — мелко над ним. Полное имя получателя видно всегда и без отдельной строки.
     */
    label: String? = null
) {
    ComposeFieldFrame(modifier, leading = null, trailing = trailing) { fieldModifier ->
        TextField(
            value = value,
            onValueChange = onValueChange,
            // Крупный шрифт — чуть мельче, а не «Кому: Анна Смир…»: важно, кому уйдёт
            label = label?.let {
                {
                    com.ogneliss.dialer.ui.components.FitText(
                        it, style = androidx.compose.material3.LocalTextStyle.current, maxLines = 1, minScale = 0.7f
                    )
                }
            },
            placeholder = { ComposeHint() },
            maxLines = 6,
            // Заглавная в начале предложения (08.12.2026): разбор у SentenceKeyboard
            keyboardOptions = com.ogneliss.dialer.ui.components.SentenceKeyboard,
            shape = MaterialTheme.shapes.medium,
            colors = composeFieldColors(),
            modifier = fieldModifier
        )
    }
}

/** Подсказка поля — одной строкой (2.11.14): при крупном шрифте «Сообщение» переносилось по слогам. */
@Composable
private fun ComposeHint() {
    com.ogneliss.dialer.ui.components.FitText(
        stringResource(R.string.sms_compose_hint),
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        minScale = 0.7f
    )
}

/**
 * Поле с курсором и выделением (2.11.6): смайл из панели встаёт в место курсора.
 * [leading] — кнопка в поле слева (смайлы), [focusRequester] — вернуть клавиатуру.
 */
@Composable
internal fun SmsComposeCursorField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    ComposeFieldFrame(modifier, leading = leading, trailing = trailing) { fieldModifier ->
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { ComposeHint() },
            maxLines = 6,
            keyboardOptions = com.ogneliss.dialer.ui.components.SentenceKeyboard,
            shape = MaterialTheme.shapes.medium,
            colors = composeFieldColors(),
            modifier = if (focusRequester != null) fieldModifier.focusRequester(focusRequester) else fieldModifier
        )
    }
}

/**
 * Подложка поля: форма и заливка, кнопки в поле — у последней строки (2.11.1).
 *
 * 2.8.9 (автор: «панель ввода текста в смс тоже должна зависеть от настроек
 * скругления»): форма темы shapes.medium, как у «Отправить» и кнопок вызова на
 * клавиатуре. Было extraLarge — 28 dp при высоте 56: «пилюля» при любом
 * скруглении, кроме «Малого».
 *
 * Кнопка слева (2.11.6: смайлы) — поверх края поля: у TextField свой отступ текста
 * 16 dp, и с кнопкой в 48 dp текст начинался бы далеко от неё. Поле заходит под
 * кнопку на LEADING_OVERLAP, кнопка — над ним и забирает касание себе.
 */
@Composable
private fun ComposeFieldFrame(
    modifier: Modifier,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    field: @Composable (Modifier) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        // Поле на острове — цвета поля поиска главного экрана (2.12.0)
        color = com.ogneliss.dialer.ui.components.islandFieldColor(),
        modifier = modifier.heightIn(min = COMPOSE_ROW)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (leading != null) {
                Box(
                    Modifier.height(COMPOSE_ROW).zIndex(1f),
                    contentAlignment = Alignment.Center
                ) { leading() }
            }
            field(
                Modifier
                    .weight(1f)
                    .heightIn(min = COMPOSE_ROW)
                    .then(if (leading != null) Modifier.pullStart(LEADING_OVERLAP) else Modifier)
            )
            if (trailing != null) {
                Row(Modifier.height(COMPOSE_ROW), verticalAlignment = Alignment.CenterVertically) { trailing() }
            }
        }
    }
}

@Composable
private fun composeFieldColors() = TextFieldDefaults.colors(
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent
)

/** Сдвинуть элемент к началу на [by], расширив на столько же: конец остаётся на месте. */
private fun Modifier.pullStart(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val wide = if (constraints.hasBoundedWidth) {
        constraints.copy(minWidth = constraints.minWidth + px, maxWidth = constraints.maxWidth + px)
    } else constraints
    val placeable = measurable.measure(wide)
    layout((placeable.width - px).coerceAtLeast(0), placeable.height) { placeable.placeRelative(-px, 0) }
}

/** На сколько поле заходит под кнопку смайлов: текст ближе к ней (2.11.6). */
private val LEADING_OVERLAP = Space.s

/** Кнопка смайлов в поле — стандартная кнопка-значок (2.11.6). */
private val EMOJI_BUTTON = 48.dp

// ── Действия с сообщением ────────────────────────────────────────────────────

/**
 * Действия с сообщением — шторкой, как действия с записью журнала.
 *
 * Порядок — по частоте: код (ради него чаще всего и открывают),
 * весь текст, номера из текста, выделение части, повтор, удаление.
 * Удалить можно только у приложения SMS по умолчанию (или своё
 * отправленное за этот раз): чужое хранилище без роли не изменить.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageActionsSheet(
    message: Message,
    canDelete: Boolean,
    onCopy: (String, SmsClipboard.Kind) -> Unit,
    /** «Выделить текст»; null — пункта нет (переписка: выделение в пузыре, 2.11.2). */
    onSelectText: (() -> Unit)?,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    /** «Ответить» (2.11.14) — в ленте группы, где иначе только сдвиг пузыря; null — пункта нет. */
    onReply: (() -> Unit)? = null
) {
    val code = remember(message.key) { if (message.outgoing) null else OtpDetector.code(message.body) }
    val phones = remember(message.key) { OtpDetector.phones(message.body).take(3) }
    /*
     * Строки — общие (SheetRow, 2.11.14): тот же размер и отступ, что в остальных шторках,
     * «Удалить» — цветом ошибки и отдельно, внизу. Было — свой ListItem, все строки
     * одинаковые; лёжа нижние не помещались и не прокручивались.
     */
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = sheetContainerColor()) {
        ScaledSheetContent {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = FlowUi.sheetBottomPadding)
            ) {
                val row: @Composable (String, androidx.compose.ui.graphics.vector.ImageVector, () -> Unit) -> Unit =
                    { label, icon, action -> SheetRow(icon, label, onClick = { action(); onDismiss() }) }
                SheetGroup {
                    if (onReply != null) row(stringResource(R.string.sms_reply), OgnelissIcons.Reply, onReply)
                    if (code != null) {
                        row(stringResource(R.string.sms_copy_code_action, code), OgnelissIcons.ContentCopy) {
                            onCopy(code, SmsClipboard.Kind.CODE)
                        }
                    }
                    if (message.body.isNotBlank()) {
                        row(stringResource(R.string.sms_copy_text), OgnelissIcons.ContentCopy) {
                            onCopy(message.body, SmsClipboard.Kind.TEXT)
                        }
                    }
                    phones.forEach { phone ->
                        row(stringResource(R.string.sms_copy_number, phone), OgnelissIcons.ContentCopy) {
                            onCopy(phone, SmsClipboard.Kind.NUMBER)
                        }
                    }
                    if (message.body.isNotBlank() && onSelectText != null) {
                        row(stringResource(R.string.sms_select_text), OgnelissIcons.SelectAll, onSelectText)
                    }
                    if (message.status == Message.Status.FAILED && !message.isMms) {
                        row(stringResource(R.string.sms_retry), OgnelissIcons.Send, onRetry)
                    }
                    if (canDelete) SheetRow(
                        OgnelissIcons.Delete,
                        stringResource(R.string.sms_delete),
                        onClick = { onDelete(); onDismiss() },
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/** Время под пузырём — у последнего из сообщений подряд (разбор в ленте, 2.1.3). */
private fun showsTime(newestFirst: List<Any>, index: Int): Boolean {
    val entry = newestFirst[index] as? Message ?: return true
    val newer = newestFirst.getOrNull(index - 1) as? Message ?: return true
    return newer.outgoing != entry.outgoing || newer.date - entry.date > TIME_GROUP_MS || !sameDay(newer.date, entry.date)
}

/** Один календарный день в часовом поясе телефона. */
internal fun sameDay(a: Long, b: Long): Boolean {
    val ca = java.util.Calendar.getInstance().apply { timeInMillis = a }
    val cb = java.util.Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR) &&
        ca.get(java.util.Calendar.DAY_OF_YEAR) == cb.get(java.util.Calendar.DAY_OF_YEAR)
}

/** Сдвиг квадрата касания крестика картинки: середина 48 dp = середина прежнего круга 22 dp с отступом 2 dp. */
private val REMOVE_SHIFT = 11.dp
