package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.components.SheetRow
import com.ogneliss.dialer.ui.components.SheetGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.PanelReachesNavBar
import com.ogneliss.dialer.ui.theme.reportsBottomPanel
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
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
 * • строка ввода: чипы номеров (если их больше одного), своя SIM, большая кнопка —
 *   пустое поле: зелёная трубка (долгое нажатие — звонок с другой SIM), есть
 *   текст — «Отправить»; трубки в шапке больше нет — она у пальца;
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
     * «⋮» в шапке (Б14, обзор UI): те же карточки действий, что у строки списка SMS — закрепить,
     * блок, удалить переписку. Было: у буквенного отправителя («Sber») изнутри переписки — ни одного
     * действия. null — кнопки нет (галерея без разделов).
     */
    threadActions: (@Composable (address: String, dismiss: () -> Unit) -> Unit)? = null,
    /** Показать «Сообщение удалено · Отменить» (2.11.14); по умолчанию — удалить сразу. */
    onDeleted: (count: Int, commit: () -> Unit, undo: () -> Unit) -> Unit = { _, commit, _ -> commit() },
    /**
     * Панель «Сведения» (2.11.0): карточка абонента без ленты истории — шторкой снизу
     * по касанию шапки. null — касание шапки открывает карточку экраном ([onOpenCard]).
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
     * 2.11.0 — шапка с трубкой, звонки строками по настройке «Звонки в переписке»,
     * справа от поля — «Отправить»; без роли SMS переписка уходит приложению SMS.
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
    // Звонок из беседы — на выбранный номер; карта — выбранная явно, иначе обычный путь
    val callTarget: (String) -> Unit = { number -> onCall(number, vm.callSlot()) }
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
            // Классическая переписка: трубка в шапке, как до 2.11.0 — звонок обычным путём (карта по правилам)
            if (classic && state.dialable) {
                IconButton(onClick = { onCall(vm.address, -1) }) {
                    // Зелёная трубка, как везде; звонить нельзя — серая (2.1.0)
                    Icon(
                        OgnelissIcons.Call,
                        contentDescription = stringResource(R.string.action_call),
                        tint = com.ogneliss.dialer.util.LocalCallAvailability.current
                            .callTint(com.ogneliss.dialer.ui.theme.CallGreen)
                    )
                }
            }
            if (threadActions != null) {
                IconButton(onClick = { threadActionsOpen = true }) {
                    Icon(OgnelissIcons.MoreVert, contentDescription = stringResource(R.string.action_more))
                }
            }
        },
        bottomBar = {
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
                onDraft = vm::onDraft,
                onPickImages = {
                    pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemoveImage = vm::removeImage,
                onSelectSim = vm::selectSim,
                onSend = vm::send,
                onSendLater = { scheduling = true },
                onSelectNumber = vm::selectNumber,
                onCall = { callTarget(state.target.ifBlank { vm.address }) },
                onCallWithSim = { sim ->
                    vm.selectSim(sim.subscriptionId)
                    onCall(state.target.ifBlank { vm.address }, sim.slotIndex)
                },
                onHandOff = { vm.handOff() },
                classic = classic,
                recentEmoji = recentEmoji,
                onEmojiPicked = vm::rememberEmoji
            )
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            if (classic && state.messages.isEmpty() && state.queued.isEmpty() && !state.loading) {
                // Классическая переписка (2.11.2): пустая — «Сообщений нет», общим видом (2.11.14)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { MessagesEmpty(archive = false) }
            } else if (!classic && state.messages.isEmpty() && state.calls.isEmpty() && state.queued.isEmpty() && !state.loading) {
                /*
                 * ПУСТАЯ БЕСЕДА (2.11.0): человеку не звонили и не писали — крупный
                 * портрет и имя посередине, без пояснений (правило автора 07.11.2026);
                 * трубка и поле — на месте. Было: «Сообщений нет».
                 */
                EmptyConversation(state, heading, Modifier.weight(1f).fillMaxWidth())
            } else {
                // Входящие — в тоне собеседника (2.1.3, AvatarPalette.bubble):
                // имя из книги есть, когда под заголовком стоит номер (subtitle)
                val scheme = MaterialTheme.colorScheme
                val highContrast = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.outlined
                val incomingColor = remember(state.title, state.subtitle, scheme, highContrast) {
                    com.ogneliss.dialer.ui.theme.AvatarPalette.bubble(
                        key = state.title.takeIf { state.subtitle != null },
                        dark = scheme.surface.luminance() < 0.5f,
                        highContrast = highContrast,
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
     * отдельно панелью»): шторка снизу на 94 % высоты — беседа видна над ней; внутри —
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
        ModalBottomSheet(
            onDismissRequest = { infoOpen = false },
            sheetState = sheetState,
            containerColor = com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor(com.ogneliss.dialer.ui.theme.PageTone.TINTED)
        ) {
            // Шторка — своё окно: масштаб приложения — как у остальных шторок
            ScaledSheetContent {
                Box(Modifier.fillMaxWidth().fillMaxHeight(INFO_PANEL_HEIGHT)) { infoPanel(close) }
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
            listOfNotNull(numberLine, info.takeIf { !large || numberLine == null }).forEach { line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
             * сообщения, снизу у поля ввода — когда ниже есть новые. Как у списков
             * журнала, контактов и SMS (scrollEdgeFade); лента перевёрнута — reverse.
             */
            .scrollEdgeFade(listState, reverse = true),
        state = listState,
        reverseLayout = true,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = FlowUi.screenPadding, vertical = Space.m
        )
    ) {
        // Очередь — ниже всего: позже последнего сообщения (в перевёрнутом списке — первой)
        state.queued.asReversed().forEach { queued ->
            item(key = "queued:" + queued.id) { QueuedBubble(queued, onCancelQueued, onSendQueuedNow) }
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
                    SelectableRow(selection, entry.key, highlighted = entry.key == highlighted) {
                        Bubble(
                            message = entry,
                            incomingColor = incomingColor,
                            showTime = showTime,
                            joinsOlder = joinsOlder,
                            lastOwn = entry.key == lastOwnKey,
                            starred = entry.key in state.starred,
                            numberLabel = labelOf(entry.address).takeIf { entry.key in captioned },
                            onLongPress = { m ->
                                if (selection.isActive) selection.toggle(m.key) else selection.start(m.key)
                            },
                            onClick = if (selection.isActive) { m -> selection.toggle(m.key) } else null,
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
 * Строка ленты в режиме выбора (2.2.0): кружок слева, отмеченное — подсветкой.
 * Вне режима — только содержимое, без отступа под кружок.
 */
@Composable
private fun SelectableRow(
    selection: SelectionState<String>,
    key: String,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!selection.isActive) {
        // Найденное (2.2.0) — на пару секунд подсвечено: глаз сразу находит его в ленте
        Box(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
        ) { content() }
        return
    }
    val on = selection.isSelected(key)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent)
            .clickable { selection.toggle(key) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        SelectionMark(on)
        Box(Modifier.weight(1f)) { content() }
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
            (state.subtitle ?: heading?.numberUnderNote())?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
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
    val failed = message.status == Message.Status.FAILED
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
                    .widthIn(max = 320.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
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

/** Панель «Сведения» — доля высоты экрана: над ней видна шапка беседы (2.11.0). */
private const val INFO_PANEL_HEIGHT = 0.94f

/** Высота одной строки поля сообщения (TextField): по её середине стоят кнопки ряда (2.8.9). */
internal val COMPOSE_ROW = 56.dp

/**
 * Кнопки строки ввода — SIM, трубка, «Отправить» — квадрат высотой в строку поля (2.11.6).
 * Автор по снимку беседы: «SIM и кнопка вызова различаются по высоте со строкой текста».
 * Было 48 dp — размер стандартной кнопки-значка — при поле в 56: кнопки стояли ниже
 * верха поля и выше его низа. Теперь верх и низ у всех трёх — одни.
 */
internal val SEND_BUTTON = COMPOSE_ROW

/** Сообщения одной стороны не дальше этого друг от друга — под одним временем. */
internal const val TIME_GROUP_MS = 3 * 60_000L

// ── Строка ввода ─────────────────────────────────────────────────────────────

/**
 * Строка ввода — панелью внизу, над клавиатурой.
 *
 * Отступ — объединение клавиатуры и навигационной панели: без клавиатуры
 * панель стоит над жестовой полоской, с клавиатурой — вплотную к ней.
 * Слева — своя SIM (при двух картах: касание — следующая, удержание — меню),
 * поле до шести строк со скрепкой внутри (картинки MMS — только у приложения
 * SMS по умолчанию), справа — большая кнопка (2.11.1).
 * Под полем при длинном тексте — «2 · 35»: сколько SMS уйдёт и сколько
 * знаков осталось в последней: человек видит, что платит за две.
 *
 * ── 2.11.0: упор на звонок, выбор номера и своей SIM ───────────────────────
 * • Большая кнопка справа: поле пустое — зелёная трубка (звонок на выбранный
 *   номер; долгое нажатие — звонок с другой карты), есть текст или картинки —
 *   «Отправить» (долгое нажатие — «Отправить позже»), как микрофон и «Отправить»
 *   в Telegram.
 * • Над полем — чипы номеров человека, если их больше одного: на выбранный идут
 *   и звонок, и SMS.
 * • Карта — одна на звонок и SMS беседы: кнопка слева от поля (SimSwitchButton).
 * • Без роли SMS вместо поля — «Написать»: номер и карта уходят приложению SMS
 *   человека (ConversationViewModel.handOff).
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
    onDraft: (String) -> Unit,
    onPickImages: () -> Unit,
    onRemoveImage: (Uri) -> Unit,
    onSelectSim: (Int) -> Unit,
    onSend: () -> Unit,
    /** Долгое нажатие на «Отправить» — «Отправить позже» (2.2.0); с картинками нет. */
    onSendLater: () -> Unit,
    /** Чип номера (2.11.0): звонить и писать на этот номер. */
    onSelectNumber: (String) -> Unit,
    /** Трубка (2.11.0): звонок на выбранный номер с выбранной картой. */
    onCall: () -> Unit,
    /** Долгое нажатие на трубку (2.11.0): звонок с этой карты. */
    onCallWithSim: (com.ogneliss.dialer.data.SimSlot) -> Unit,
    /** «Написать» без роли SMS (2.11.0). */
    onHandOff: () -> Unit,
    /** Классическая переписка (2.11.2): справа — всегда «Отправить», трубка — в шапке. */
    classic: Boolean = false,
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
    // Полоса под системной навигацией — цвета строки ввода, сообщение «Отменить» — над ней (2.11.14)
    PanelReachesNavBar()
    Surface(
        color = PanelColors.panel(),
        modifier = Modifier
            .reportsBottomPanel()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
    ) {
        // Поле — той же ширины, что лента (2.9.29, этап 7, обзор окон А11): лента на широком
        // окне не шире 720 dp по центру (ReadableWidth), а поле тянулось во всю ширину.
        // Фон панели — по-прежнему во всю ширину
        Column(
            Modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = com.ogneliss.dialer.ui.components.READABLE_MAX_WIDTH)
                .fillMaxWidth()
                .padding(horizontal = Space.s, vertical = Space.s)
        ) {
            if (state.dialable && state.numbers.size > 1) {
                NumberChips(state, onSelectNumber)
            }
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
             * ВЫРАВНИВАНИЕ (2.8.9, автор по снимку переписки: «в смс кнопки не выровнены
             * на нижней панели»): каждая кнопка — по середине полосы высотой в одну строку
             * поля (COMPOSE_ROW). Ряд по нижнему краю: поле растёт вверх до шести строк,
             * а кнопки остаются у последней, у пальца. Счётчик — строкой под рядом.
             */
            /*
             * 2.11.1 (автор: «кнопку с рисунком уберём и сделаем её внутри текстовой строки
             * в виде скрепки, а вместо неё поставим кнопку выбора SIM»): слева — своя SIM
             * (SimSwitchButton, при двух картах), в поле справа — скрепка (картинки MMS:
             * только у приложения SMS по умолчанию и если оператор разрешает, 2.1.0),
             * справа от поля — трубка или «Отправить». Было: картинка слева, SIM — между
             * полем и большой кнопкой.
             */
            // 2.11.13: скрепка — и без MMS: в ней «Контакт» текстом (ContactShareText)
            val attachShown = smsMode
            val simShown = state.sims.size > 1
            Row(verticalAlignment = Alignment.Bottom) {
                if (simShown) {
                    Box(Modifier.height(COMPOSE_ROW), contentAlignment = Alignment.Center) {
                        SimSwitchButton(state, onSelectSim)
                    }
                } else {
                    Spacer(Modifier.size(Space.s))
                }
                if (smsMode) {
                    SmsComposeCursorField(
                        fieldValue, onFieldChange, Modifier.weight(1f),
                        focusRequester = emoji.focusRequester,
                        leading = { EmojiToggleButton(emoji) },
                        trailing = if (attachShown) {
                            {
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
                            }
                        } else null
                    )
                } else {
                    HandOffButton(enabled = state.dialable, onClick = onHandOff, modifier = Modifier.weight(1f))
                }
                /*
                 * 2.11.10: свой цвет карты (SimFill) — заливкой кнопок: «Отправить» — карты,
                 * с которой уйдёт SMS; трубка — выбранной явно или единственной (как
                 * ConversationViewModel.callSlot). Цвет не выбран — прежние зелёная и цвета
                 * оформления.
                 */
                val smsSlot = state.sims.firstOrNull { it.subscriptionId == state.subId }?.slotIndex
                    ?: state.sims.singleOrNull()?.slotIndex
                val callSlot = if (state.simChosen) smsSlot else state.sims.singleOrNull()?.slotIndex
                Box(Modifier.height(COMPOSE_ROW), contentAlignment = Alignment.Center) {
                    if (!classic && state.dialable && !hasContent) {
                        CallActionButton(
                            sims = state.sims, onCall = onCall, onCallWithSim = onCallWithSim,
                            fill = callSlot?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
                        )
                    } else if (smsMode) {
                        SendActionButton(
                            enabled = canSendNow,
                            onSend = onSend,
                            onSendLater = if (state.images.isEmpty()) onSendLater else null,
                            fill = smsSlot?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
                        )
                    }
                }
            }
            // Сколько SMS уйдёт и сколько знаков осталось — под началом текста (2.8.9: было в поле)
            if (smsMode && state.counter != null) {
                Text(
                    state.counter,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Под началом текста: слева от поля — кнопка SIM с отступом или узкий отступ,
                    // в поле — кнопка смайлов (2.11.6)
                    modifier = Modifier.padding(
                        start = (if (simShown) SEND_BUTTON + Space.xs else Space.s) + EMOJI_BUTTON + Space.l - LEADING_OVERLAP,
                        top = Space.xxs
                    )
                )
            }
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
 * Номера человека чипами над полем (2.11.0). Выбранный — отмечен; на него идут
 * и звонок, и SMS.
 *
 * 2.11.6, автор по снимку беседы: «"рабочий", "мобильный" и так далее лучше
 * преобразовать в иконки и последние 4 цифры номера, которые разворачиваются при
 * длительном нажатии». Было «Рабочий …0099» словом: три номера не помещались в ряд.
 * Стало — значок типа (телефон, дом, портфель; прочие — трубка) и «0099»; удержание
 * раскрывает чип — подпись и номер целиком, повторное удержание сворачивает.
 * Касание, как раньше, выбирает номер. TalkBack читает подпись и номер всегда.
 */
@Composable
private fun NumberChips(state: ConversationViewModel.UiState, onSelect: (String) -> Unit) {
    val targetKey = remember(state.target) { com.ogneliss.dialer.sms.smsPinKey(state.target) }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        modifier = Modifier.fillMaxWidth().padding(start = Space.s, end = Space.s, bottom = Space.xs)
    ) {
        items(state.numbers, key = { it.key }) { number ->
            NumberChip(number, selected = number.key == targetKey, onSelect = { onSelect(number.value) })
        }
    }
}

/**
 * Чип номера (2.11.6): значок типа и последние цифры; удержание — номер целиком.
 * Свой, а не FilterChip: у того нет долгого нажатия. Вид — как у FilterChip:
 * форма и высота чипа, рамка у невыбранного, заливка secondaryContainer у выбранного.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberChip(number: ConversationViewModel.PersonNumber, selected: Boolean, onSelect: () -> Unit) {
    var expanded by rememberSaveable(number.key) { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val formatted = remember(number.value) { com.ogneliss.dialer.util.PhoneFormatter.format(number.value) }
    val tail = remember(number.value) { number.value.filter { it.isDigit() }.takeLast(CHIP_TAIL_DIGITS) }
    val text = if (expanded) listOfNotNull(number.label, formatted).joinToString(" · ") else tail
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = androidx.compose.material3.FilterChipDefaults.shape,
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = androidx.compose.material3.FilterChipDefaults.Height)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(number.label, formatted).joinToString(", ")
                this.selected = selected
            }
    ) {
        Row(
            Modifier
                .combinedClickable(
                    role = androidx.compose.ui.semantics.Role.Tab,
                    onClick = onSelect,
                    onLongClick = {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        expanded = !expanded
                    },
                    onLongClickLabel = stringResource(
                        if (expanded) R.string.conv_number_collapse else R.string.conv_number_expand
                    )
                )
                .animateContentSize()
                .padding(horizontal = Space.m, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                numberTypeIcon(number.type),
                contentDescription = null,
                modifier = Modifier.size(FlowUi.iconSizeInline)
            )
            Spacer(Modifier.width(Space.s))
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/**
 * Значок типа номера (2.11.6): мобильный — телефон, домашний — дом, рабочий —
 * портфель; прочие и номер вне книги — трубка.
 */
private fun numberTypeIcon(type: Int?): androidx.compose.ui.graphics.vector.ImageVector = when (type) {
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE,
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE -> OgnelissIcons.Smartphone
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_HOME,
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_FAX_HOME -> OgnelissIcons.Home
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_WORK,
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_COMPANY_MAIN,
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_FAX_WORK,
    android.provider.ContactsContract.CommonDataKinds.Phone.TYPE_WORK_PAGER -> OgnelissIcons.Work
    else -> OgnelissIcons.Call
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
 * Зелёная трубка (2.11.0) — звонок на выбранный номер. Цвета — как у кнопок вызова
 * клавиатуры (CallButtons): зелёная с белой трубкой; звонить нельзя (нет SIM, режим
 * полёта) — серая, но нажимается: экстренный номер наберётся и так. Долгое нажатие —
 * меню карт: звонок с выбранной (при двух SIM).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallActionButton(
    sims: List<com.ogneliss.dialer.data.SimSlot>,
    onCall: () -> Unit,
    onCallWithSim: (com.ogneliss.dialer.data.SimSlot) -> Unit,
    /** Свой цвет карты звонка (2.11.10, SimColors.fill); null — зелёная. */
    fill: Color? = null
) {
    var simMenu by remember { mutableStateOf(false) }
    val canCall = com.ogneliss.dialer.util.LocalCallAvailability.current.canCall
    val container = if (canCall) fill ?: com.ogneliss.dialer.ui.theme.CallGreen else MaterialTheme.colorScheme.surfaceContainerHighest
    val content = if (canCall) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Box(
            Modifier
                .padding(start = Space.xs)
                .size(SEND_BUTTON)
                .clip(MaterialTheme.shapes.medium)
                .background(container)
                .combinedClickable(
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClick = onCall,
                    onLongClick = if (sims.size > 1) ({ simMenu = true }) else null,
                    onLongClickLabel = stringResource(R.string.a11y_choose_sim)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(OgnelissIcons.Call, contentDescription = stringResource(R.string.action_call), tint = content)
        }
        DropdownMenu(expanded = simMenu, onDismissRequest = { simMenu = false }) {
            ScaledSheetContent {
                sims.forEach { sim ->
                    val second = simSecondLine(sim)
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(simOrdinalName(sim), style = MaterialTheme.typography.bodyLarge)
                                if (second != null) {
                                    Text(
                                        second,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        onClick = { simMenu = false; onCallWithSim(sim) },
                        modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                        leadingIcon = { com.ogneliss.dialer.ui.components.SimIcon(sim.slotIndex, Modifier.size(FlowUi.iconSizeInline)) }
                    )
                }
            }
        }
    }
}

/**
 * «Отправить» — касание; долгое нажатие — «Отправить позже» (2.2.0, как в
 * мессенджерах). Своей кнопкой, а не FilledIconButton: у той нет долгого нажатия.
 * 2.8.9: не круг, а скруглённый квадрат — форма темы, как у кнопок вызова на
 * клавиатуре («Скругление углов» в настройках).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SendActionButton(
    enabled: Boolean,
    onSend: () -> Unit,
    onSendLater: (() -> Unit)?,
    /** Свой цвет карты, с которой уйдёт SMS (2.11.10, SimColors.fill); null — цвет оформления. */
    fill: Color? = null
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
    Box(
        Modifier
            .padding(start = Space.xs)
            .size(SEND_BUTTON)
            .clip(MaterialTheme.shapes.medium)
            .background(container)
            .combinedClickable(
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onSend,
                onLongClick = onSendLater,
                onLongClickLabel = stringResource(R.string.sms_send_later)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(OgnelissIcons.Send, contentDescription = stringResource(R.string.sms_send), tint = content)
    }
}

/** Последние цифры номера в чипе: «4217» рядом со значком типа (2.11.0; значок — 2.11.6). */
private const val CHIP_TAIL_DIGITS = 4

/** Наклон скрепки в поле (2.11.1) — как в мессенджерах. */
private const val ATTACH_TILT = 45f

/**
 * Поле текста SMS — общее у переписки и ленты группы (2.10.4): та же форма, заливка
 * и клавиатура, чтобы строка ввода выглядела одинаково везде, где пишут SMS.
 *
 * [trailing] — кнопка внутри поля справа (2.11.1: скрепка). Форма и заливка — у
 * подложки, а не у TextField: у TextField значки встают по середине высоты, и при
 * шести строках скрепка уезжала бы от пальца вверх; здесь она — у последней строки,
 * на одной линии с трубкой и «Отправить».
 */
@Composable
internal fun SmsComposeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    ComposeFieldFrame(modifier, leading = null, trailing = trailing) { fieldModifier ->
        TextField(
            value = value,
            onValueChange = onValueChange,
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
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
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
                Box(Modifier.height(COMPOSE_ROW), contentAlignment = Alignment.Center) { trailing() }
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

/**
 * СВОЯ SIM — КНОПКОЙ СЛЕВА ОТ ПОЛЯ (2.11.1).
 *
 * Автор, 20.12.2026: «вместо [кнопки с картинкой] поставим кнопку выбора SIM… можно
 * даже не выбор, а по нажатию менять, а при удержании показывать окно выбора».
 * Касание — следующая карта (SIM 1 → SIM 2 → SIM 1) с лёгким отзывом вибрацией;
 * удержание — меню карт с именем и оператором. Карта — одна на звонок и SMS беседы
 * (ConversationViewModel.selectSim). Было (2.1.1–2.11.0): кнопка между полем и
 * «Отправить», касание — сразу меню.
 *
 * Размер — как у соседей: квадрат высотой в строку поля (SEND_BUTTON, 2.11.6; было
 * 48 dp) формы темы (shapes.medium) в заливке поля,
 * по середине полосы строки (COMPOSE_ROW), — кнопка читается частью строки ввода,
 * а не отдельным значком. Внутри — «▯1»: значок карты и цифра цветом карты
 * (SimColors), как пометка SIM в журнале; смена карты — плавной сменой цифры.
 *
 * 2.1.0: подпись — порядковый номер слота «SIM 1» / «SIM 2», как в окне выбора SIM
 * при звонке (SimChoiceCards): имя карты в системе на части прошивок техническое.
 * Имя, заданное человеком, или оператор — второй строкой в меню.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SimSwitchButton(state: ConversationViewModel.UiState, onSelectSim: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val sims = remember(state.sims) { state.sims.sortedBy { it.slotIndex } }
    val currentIndex = sims.indexOfFirst { it.subscriptionId == state.subId }
    val current = sims.getOrNull(currentIndex)
    val name = current?.let { simOrdinalName(it) } ?: stringResource(R.string.sms_sim_default)
    Box {
        Box(
            Modifier
                .padding(end = Space.xs)
                .size(SEND_BUTTON)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .combinedClickable(
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClickLabel = stringResource(R.string.sms_switch_sim),
                    onClick = {
                        if (sims.isNotEmpty()) {
                            // Нет выбранной (-1) — первая; последняя — снова первая
                            val next = sims[(currentIndex + 1) % sims.size]
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onSelectSim(next.subscriptionId)
                        }
                    },
                    onLongClick = { open = true },
                    onLongClickLabel = stringResource(R.string.a11y_choose_sim)
                )
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.animation.Crossfade(targetState = current?.slotIndex, label = "sim") { slot ->
                if (slot != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.ogneliss.dialer.ui.components.SimIcon(slot, Modifier.size(FlowUi.iconSizeInline))
                        Text(
                            (slot + 1).toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = com.ogneliss.dialer.ui.theme.SimColors.of(slot),
                            modifier = Modifier.padding(start = Space.xxs)
                        )
                    }
                } else {
                    Icon(OgnelissIcons.SimCard, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline))
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ScaledSheetContent {
                sims.forEach { sim ->
                    val second = simSecondLine(sim)
                    DropdownMenuItem(
                        text = {
                            Column {
                                // Пункт меню — bodyLarge, как во всех меню (2.4.0)
                                Text(simOrdinalName(sim), style = MaterialTheme.typography.bodyLarge)
                                if (second != null) {
                                    Text(
                                        second,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        onClick = { onSelectSim(sim.subscriptionId); open = false },
                        modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                        leadingIcon = { com.ogneliss.dialer.ui.components.SimIcon(sim.slotIndex, Modifier.size(FlowUi.iconSizeInline)) },
                        trailingIcon = if (sim.subscriptionId == state.subId) {
                            { Icon(OgnelissIcons.Check, contentDescription = null) }
                        } else null
                    )
                }
            }
        }
    }
}

/** «SIM 1» — порядковый номер слота, как в настройках Android. */
private fun simOrdinalName(sim: com.ogneliss.dialer.data.SimSlot): String = "SIM ${sim.slotIndex + 1}"

/** Вторая строка: имя карты, если оно не «SIM n», иначе оператор. */
private fun simSecondLine(sim: com.ogneliss.dialer.data.SimSlot): String? =
    sim.label.takeIf { it.isNotBlank() && it != simOrdinalName(sim) } ?: sim.carrier?.takeIf { it.isNotBlank() }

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
