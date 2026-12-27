package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.rememberSectionEntry
import com.ogneliss.dialer.ui.components.rememberSectionListState
import com.ogneliss.dialer.ui.theme.PageTintsNavBar
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.components.ListCards
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.data.JournalFolder
import com.ogneliss.dialer.ui.components.SectionTopBar
import com.ogneliss.dialer.ui.components.TopBarMenuItem
import com.ogneliss.dialer.ui.components.scrollEdgeFade
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import com.ogneliss.dialer.ui.components.withoutBottom
import com.ogneliss.dialer.ui.components.SelectionBottomBar
import com.ogneliss.dialer.ui.components.dragSelect
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle


import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.settings.ThemeMode
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallLogRowMapper
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.OwnNumberDialog
import com.ogneliss.dialer.ui.components.*
import com.ogneliss.dialer.ui.conversation.JournalGroup
import com.ogneliss.dialer.ui.conversation.JournalGroupRow
import com.ogneliss.dialer.ui.components.swipe.rememberSwipeRevealController
import com.ogneliss.dialer.util.DialString
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.util.PreDialWarning
import com.ogneliss.dialer.util.VoiceInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/**
 * ГЛАВНЫЙ ЭКРАН.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КОМПОНОВКА ПОД ОДНУ РУКУ
 * ══════════════════════════════════════════════════════════════════════════
 * ВЕРХ — карточки вызовов и результаты поиска. Их читают и по ним свайпают:
 *   свайп работает на любой высоте, потому что это движение, а не попадание
 *   в цель. Точных нажатий здесь почти нет.
 *
 * НИЗ — всё управление: клавиатура, кнопка вызова, контакты, фильтры,
 *   поиск, меню. Большой палец уверенно достаёт нижнюю треть экрана;
 *   всё выше требует перехвата телефона второй рукой.
 *
 * Раньше строка набранного номера была сверху, а фильтры — рядом с ней.
 * Это заставляло тянуться через весь экран к тому, чем пользуются чаще
 * всего.
 * ══════════════════════════════════════════════════════════════════════════
 */
@Composable
fun MainDialerScreen(
    vm: DialerViewModel,
    prefilledNumber: String?,
    /**
     * Счётчик намерений с номером.
     *
     * Меняется на каждое новое намерение, даже если номер тот же.
     * Нужен, чтобы подстановка сработала повторно.
     */
    prefillToken: Int = 0,
    /**
     * Открыть клавиатуру без номера — «Добавить вызов» на экране вызова.
     *
     * Срабатывает вместе с prefillToken: каждое новое намерение
     * с этим признаком открывает клавиатуру, даже если перед этим
     * её закрыли.
     */
    openDialpad: Boolean = false,
    /** Переключатель «журнал | контакты» на панели (1.6.0). */
    onOpenContacts: () -> Unit,
    /** Список разделов — долгим нажатием на переключатель (1.6.0). */
    onOpenSection: (MainSection) -> Unit = {},
    onOpenSettings: () -> Unit,
    /** «Вопросы и ответы» из меню (1.6.0). */
    onOpenHelp: () -> Unit = {},
    /** Экран заметок: из меню и свайпом с контактов. */
    /** Выбор того, кто «звонит»: тот же список контактов. */
    onOpenFakeCallPicker: () -> Unit,
    onOpenNotes: () -> Unit,
    /** Экран напоминаний. */
    onOpenReminders: () -> Unit,
    onOpenSubscriber: (String) -> Unit,
    /** Чёрный и белый списки — передаются карточкам по удержанию. */
    onOpenBlockLists: () -> Unit,
    /** Архив журнала — «Ещё» → «Архив» (2.1.0). */
    onOpenArchive: () -> Unit = {},
    /** «Закреплённые» — при полном списке закреплённых (2.1.0, RecordActionCards). */
    onOpenPinned: () -> Unit = {},
    /** «В группу SMS» в карточках → «Новая группа» с этим номером (2.10.5). */
    onNewSmsGroup: ((String) -> Unit)? = null,
    /** Строка группы SMS в журнале-беседе (2.11.2) → общая лента группы, id группы. */
    onOpenGroup: ((String) -> Unit)? = null,
    /** «Изменить» в действиях группы SMS в журнале (2.11.4) → редактор группы, id группы. */
    onEditGroup: (String) -> Unit = {}
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()

    // Правила блокировки: от них зависит подпись «заблокирован»
    // в строке журнала, поэтому экран на них подписан
    val rules by vm.rules.collectAsStateWithLifecycle()

    // Напоминания: значок в строке и фильтр «с напоминанием»
    val reminders by vm.activeReminders.collectAsStateWithLifecycle()
    val activeFilter by vm.filter.collectAsStateWithLifecycle()
    val swipeTuning by vm.swipeTuning.collectAsStateWithLifecycle()
    val rightExtra by vm.swipeRightExtra.collectAsStateWithLifecycle()
    val leftExtra by vm.swipeLeftExtra.collectAsStateWithLifecycle()
    val filteredByChips by vm.filteredLog.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Подсказка о свайпах (2.2.2): до чтения настроек считаем показанной — без мелькания
    val swipeHintDone by vm.prefs.swipeHintDone.collectAsStateWithLifecycle(true)
    // Об удержании (2.11.14) — следующей и не в тот же раз: одна подсказка за запуск
    val holdHintDone by vm.prefs.holdHintDone.collectAsStateWithLifecycle(true)
    var swipeHintSeen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (!swipeHintDone) LaunchedEffect(Unit) { swipeHintSeen = true }
    val context = LocalContext.current


    // ── Состояние экрана ───────────────────────────────────────────────────
    var dialpadExpanded by rememberSaveable { mutableStateOf(false) }

    /*
     * ПОИСК БУКВАМИ В ПАНЕЛИ (1.6.0, вариант «Б»): разбор в PanelSearchRow.
     * Запрос — тот же, что у клавиатуры набора (state.query): цифры ищут
     * по T9 и номеру, буквы — по тексту имени и заметки
     * (ContactSearch.searchText). Закрытие очищает запрос.
     */
    var searching by rememberSaveable { mutableStateOf(false) }
    val closeSearch: () -> Unit = {
        searching = false
        vm.onQueryChange("")
    }
    // Ушли в другой раздел — поиск закрыт (2.11.14, ListSearch.kt)
    com.ogneliss.dialer.ui.components.CloseSearchOnSectionChange(searching, closeSearch)
    LaunchedEffect(settings[SwitchSetting.DIALPAD_OPEN_AT_START]) {
        if (settings[SwitchSetting.DIALPAD_OPEN_AT_START]) dialpadExpanded = true
    }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * КЛАВИАТУРА ПРИ КАЖДОМ ОТКРЫТИИ — ПО НАСТРОЙКЕ, А НЕ ПО ПАМЯТИ
     * ══════════════════════════════════════════════════════════════════════
     * Состояние клавиатуры хранится в rememberSaveable — чтобы при повороте
     * экрана она не закрывалась посреди набора. Но у этого есть обратная
     * сторона: вышел из приложения с открытой клавиатурой — вернулся,
     * а она всё ещё открыта, и журнала почти не видно. Настройка «Открывать
     * клавиатуру при запуске» при этом выключена, то есть приложение
     * поступает не так, как попросили.
     *
     * Теперь при каждом возвращении на экран (ON_START) клавиатура приходит
     * в состояние из настройки.
     *
     * ── Исключение: номер уже набран ─────────────────────────────────────
     * Если в поле есть цифры, человек отошёл посреди набора — например,
     * скопировать номер из сообщения. Закрыть клавиатуру значило бы
     * стереть набранное (закрытие очищает поле). Поэтому с цифрами
     * клавиатура остаётся как была.
     *
     * Номер, пришедший из другого приложения, этим не затрагивается:
     * он подставляется ПОСЛЕ ON_START (сначала onStart, потом onNewIntent)
     * и открывает клавиатуру сам.
     */
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // Настройку читаем через rememberUpdatedState: наблюдатель создаётся
    // один раз, и без этого он помнил бы значение на момент создания
    val openAtStart by rememberUpdatedState(settings[SwitchSetting.DIALPAD_OPEN_AT_START])
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                /*
                 * Клавиатуру просили из контактов (1.6.0): там та же панель,
                 * и её кнопка клавиатуры ведёт сюда. Разбор у requestDialpad.
                 */
                if (vm.takeDialpadRequest()) {
                    searching = false
                    dialpadExpanded = true
                } else if (vm.state.value.query.isEmpty()) {
                    // 2.11.10: звонок очищает запрос (DialingPart.clearDialedQuery) — и пустая
                    // строка поиска буквами после него не остаётся открытой
                    searching = false
                    dialpadExpanded = openAtStart
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var menuOpen by remember { mutableStateOf(false) }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * ОЧИСТКА ЖУРНАЛА — С ПОДТВЕРЖДЕНИЕМ (1.3.0)
     * ══════════════════════════════════════════════════════════════════════
     * С 1.2.1 («Ещё» — шторка) пункт «Очистить журнал» стирал журнал
     * сразу, без вопроса: окно подтверждения потерялось при переделке
     * меню. Случайное нажатие удаляло весь журнал — и в приложении,
     * и в системном журнале вызовов, — без возможности вернуть
     * (найдено пользователем 30.09.2026).
     */
    // *#06# — окно с IMEI (2.9.5): разбор у ImeiDialog и DialerViewModel.onQueryChange
    val imeiInfo by vm.imeiInfo.collectAsStateWithLifecycle()
    imeiInfo?.let { imeis -> com.ogneliss.dialer.ui.components.ImeiDialog(imeis, onDismiss = vm::dismissImei) }

    val confirmClearLogState = remember { mutableStateOf(false) }
    var confirmClearLog by confirmClearLogState
    ClearLogConfirm(vm = vm, confirmClearLogState = confirmClearLogState)

    // Собственный номер: нужен, чтобы делиться своей карточкой
    val ownNumber by vm.ownNumber.collectAsStateWithLifecycle()
    val showOwnNumberState = remember { mutableStateOf(false) }
    var showOwnNumber by showOwnNumberState

    OwnNumberDialog(vm = vm, ownNumber = ownNumber, showOwnNumberState = showOwnNumberState)
    val filtersOpenState = remember { mutableStateOf(false) }
    var filtersOpen by filtersOpenState
    /** Выбранный вариант напоминания: показывается окно выбора времени. */
    val pendingReminderState = remember { mutableStateOf<Pair<CallLogGroup, Long>?>(null) }
    var pendingReminder by pendingReminderState

    /** Открыто окно псевдозвонка. */
    val fakeCallOpenState = remember { mutableStateOf(false) }
    var fakeCallOpen by fakeCallOpenState

    /** Выбрано время псевдозвонка: показывается окно выбора даты и времени. */
    val fakeCallAtState = remember { mutableStateOf<Long?>(null) }
    var fakeCallAt by fakeCallAtState
    val selectedGroupState = remember { mutableStateOf<CallLogGroup?>(null) }
    var selectedGroup by selectedGroupState
    // Удержал строку сам — подсказка об удержании не нужна
    if (selectedGroup != null && !holdHintDone) LaunchedEffect(Unit) { vm.prefs.setHoldHintDone() }
    /*
     * Где нажали запись — туда встаёт карточка записи (1.5.7, меню
     * долгого нажатия карточками, как в Ogneliss Mail).
     */
    var selectedAnchorY by remember { mutableStateOf<Float?>(null) }
    val touchAnchor = rememberTouchAnchor()
    val pickerForState = remember { mutableStateOf<CallLogGroup?>(null) }
    var pickerFor by pickerForState
    // Действия группы SMS — по долгому нажатию на её строку (2.11.4, как в списке SMS)
    val groupActionsForState = remember { mutableStateOf<com.ogneliss.dialer.sms.SmsGroup?>(null) }
    var groupActionsFor by groupActionsForState
    var pickerOptions by remember { mutableStateOf<List<NumberOption>>(emptyList()) }
    val assigningSpeedDialState = remember { mutableStateOf<Int?>(null) }
    var assigningSpeedDial by assigningSpeedDialState
    val pendingCallState = remember { mutableStateOf<Pair<String, Int>?>(null) }
    var pendingCall by pendingCallState
    val pendingWarningState = remember { mutableStateOf<PreDialWarning.Warning?>(null) }
    var pendingWarning by pendingWarningState

    /*
     * «Разрешить» в пустом журнале (2.1.0, ошибка): было — переход
     * в настройки приложения (сам раздел «Настройки» Ogneliss), где
     * доступа к журналу не выдать. Стало — системный запрос READ_CALL_LOG;
     * окна уже нет — системные настройки приложения (rememberPermissionRequest).
     */
    val requestCallLog = rememberPermissionRequest(android.Manifest.permission.READ_CALL_LOG) {
        vm.onPermissionsChanged()
    }


    /*
     * Множественный выбор и координатор свайпов.
     *
     * Оба живут на уровне экрана, а не строки: выбранное должно
     * пережить прокрутку, а открытой может быть только одна строка —
     * иначе жест по второй оставлял бы первую сдвинутой.
     */
    val selection = rememberSelectionState<String>()
    val swipeController = rememberSwipeRevealController()


    /*
     * ПОЛОЖЕНИЕ СПИСКА ПЕРЕЖИВАЕТ УХОД С ЭКРАНА.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ СПИСОК ПРЫГАЛ НАВЕРХ
     * ══════════════════════════════════════════════════════════════════════
     * rememberLazyListState помнит положение, пока экран в композиции.
     * Открывая карточку абонента, мы уходим с журнала — состояние
     * пропадает, и при возврате список оказывается в начале.
     *
     * Для человека это заметно: он прокрутил к разговору недельной
     * давности, открыл карточку, вернулся — и снова листает с самого
     * верха.
     *
     * ── Как решено ─────────────────────────────────────────────────────────
     * Положение хранится вне экрана, во ViewModel: она живёт, пока
     * жив весь экранный слой, и переход в карточку её не задевает.
     *
     * ── Почему не rememberSaveable ─────────────────────────────────────────
     * Он спасает от поворота экрана, но не от смены места назначения:
     * при уходе на другой экран запись всё равно теряется.
     */
    // Пришли из другого раздела — с начала, из карточки — где были (SectionScroll.kt)
    val sectionEntry = rememberSectionEntry()
    val startIndex = remember(sectionEntry) { vm.startLogVisit(sectionEntry) }
    val listState = rememberSectionListState(sectionEntry, startIndex, vm.logScrollOffset)

    /*
     * Сохранение при уходе.
     *
     * DisposableEffect срабатывает, когда экран покидает композицию, —
     * то есть ровно в момент перехода в карточку или настройки.
     */
    DisposableEffect(Unit) {
        onDispose {
            vm.rememberLogScroll(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                sectionEntry
            )
        }
    }


    /*
     * СИСТЕМНАЯ КНОПКА «НАЗАД» ВОЗВРАЩАЕТ К НАЧАЛУ СПИСКА.
     *
     * Журнал — начальный экран: выходить из приложения по «назад»
     * отсюда правильно, но только когда список в начале. Если человек
     * прокрутил на неделю назад, первое нажатие возвращает наверх,
     * а второе уже закрывает приложение.
     *
     * Обработчик включён только в прокрутанном состоянии: иначе он
     * перехватывал бы выход из приложения всегда.
     */
    val canScrollUp by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val scrollScope = rememberCoroutineScope()
    BackHandler(enabled = canScrollUp) {
        scrollScope.launch { listState.animateScrollToItem(0) }
    }
    /*
     * Поиск закрывается «Назад» раньше, чем список едет наверх (1.6.0). 2.9.26: не отдельным
     * обработчиком — общим, ниже (выбор → поиск → набранное → клавиатура). Отдельный был
     * объявлен раньше общего, и общий спрашивался первым: при открытом поиске с текстом
     * первое «Назад» только стирало текст, а поле оставалось (обзор порядка «Назад»,
     * техдолг, этап 6). В контактах, заметках и напоминаниях поиск закрывался сразу.
     */


    /*
     * Признак прокрутки для свайпа.
     *
     * derivedStateOf, а не прямая подписка: isScrollInProgress меняется
     * дважды за жест, и чтение его в теле экрана перекомпоновывало бы
     * весь список на каждом начале и конце прокрутки.
     */
    val listScrolling by remember {
        derivedStateOf { listState.isScrollInProgress }
    }


    val shownList = when {
        state.query.isNotEmpty() -> state.filteredLog
        activeFilter.isActive -> filteredByChips
        else -> state.callLog
    }
    /*
     * «Заблокированные в журнале» выключены (2.11.13, форум): строки, все вызовы
     * которых заблокированы, не показываются. Смешанная строка (контакт, чей
     * вызов однажды был заблокирован) остаётся: в ней есть и настоящие звонки.
     */
    val showBlocked = settings[SwitchSetting.CALL_LOG_BLOCKED]
    val baseList = remember(shownList, showBlocked) {
        if (showBlocked) shownList
        else shownList.filterNot { g ->
            g.entries.isNotEmpty() && g.entries.all { it.type == com.ogneliss.dialer.data.CallType.BLOCKED }
        }
    }
    /*
     * Записи, удалённые с «Отменить» (1.5.7), пропадают сразу, а из журнала
     * уходят, когда сообщение погаснет: разбор в deleteGroupsWithUndo.
     */
    val pendingDeletion by vm.pendingDeletion.collectAsStateWithLifecycle()
    /*
     * АРХИВ (2.1.0): карточки, все записи которых в архиве, в журнал
     * не попадают — было: только удаление, стало ещё «В архив» в режиме
     * выбора. Скрываются тем же путём, что удалённые с «Отменить»: ключом
     * в общем наборе — и для `list`, и для `rows` ниже.
     */
    val archivedIds by vm.callArchivedIds.collectAsStateWithLifecycle()
    val hiddenKeys = remember(baseList, pendingDeletion, archivedIds) {
        pendingDeletion + com.ogneliss.dialer.data.ArchiveRules.archivedGroupKeys(baseList, archivedIds)
    }
    val list = remember(baseList, hiddenKeys) {
        if (hiddenKeys.isEmpty()) baseList else baseList.filterNot { it.key in hiddenKeys }
    }

    /*
     * ДЕНЬ НА ЧАСАХ — ДЛЯ «СЕГОДНЯ» И «ВЧЕРА» (1.8.0).
     *
     * Подпись «Сегодня, 18:02» собирается вместе со строкой, а строки
     * с 1.8.0 снова берутся из прошлой сборки, пока не изменились их
     * данные. Сам по себе журнал в полночь не меняется — и без этих часов
     * «Сегодня» висело бы до следующего звонка. Здесь полночь входит
     * в ключ пересборки: наступила — пересобираются звонки последних двух
     * дней (остальные берутся готовыми).
     *
     * Пока экран виден — ждём полночь; ушли и вернулись — день сверяется
     * сразу: ожидание в фоне с телефоном во сне не идёт.
     */
    var today by remember { mutableLongStateOf(CallLogRowMapper.Days().today) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val days = CallLogRowMapper.Days()
                today = days.today
                delay(days.untilTomorrow() + 1_000L)
            }
        }
    }

    /*
     * Напоминания на сегодня — для полосы над журналом (1.6.0): все
     * до полуночи, ближайшее первым. Сработавшие уже убраны (reminders.active).
     */
    // Ключ today (1.8.0): после полуночи «сегодня» — уже другой день
    val todayReminders = remember(reminders, today) {
        val endOfToday = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        reminders.filter { it.atMillis < endOfToday }.sortedBy { it.atMillis }
    }

    /*
     * НОВЫЕ ВЫЗОВЫ, ПОКА ЛИСТАЛИ (1.5.8, обзор интерфейса, У4).
     *
     * Пока список в самом начале, всё, что в нём есть, считается увиденным:
     * запоминается время самого свежего вызова. Ушли вниз — запоминание
     * останавливается, и всё, что пришло позже, — «новое»: его число
     * показывает кнопка «Наверх».
     *
     * По времени, а не по положению строк: повторный звонок того же
     * человека поднимает его запись наверх, а не добавляет новую — по
     * положению его бы не заметили. При поиске не считаем: там список
     * не журнал, а выдача.
     */
    val listAtTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    var seenNewest by remember { mutableLongStateOf(0L) }
    LaunchedEffect(listAtTop, list) {
        if (listAtTop || seenNewest == 0L) seenNewest = list.maxOfOrNull { it.lastDate } ?: 0L
    }
    val newCalls = remember(list, seenNewest, listAtTop, state.query) {
        if (listAtTop || state.query.isNotEmpty() || seenNewest == 0L) 0
        else list.count { it.lastDate > seenNewest }
    }




    val infoLabels = rememberNumberInfoLabels()
    val simSlots = remember(state.sims) {
        state.sims.associate { it.subscriptionId.toString() to it.slotIndex }
    }
    val knownNumbers = remember(state.contacts) {
        state.contacts.flatMapTo(HashSet()) { c -> c.numbers.map { it.e164 } }
    }


    /*
     * Фотографии контактов по номеру.
     *
     * Порядок при дублях тот же, что при выборе имени: первый
     * по алфавиту. Иначе карточка могла показать имя одного контакта
     * с фотографией другого — «Иванов» с логотипом такси.
     */
    val contactPhotos = remember(state.contacts) {
        buildMap<String, String> {
            state.contacts
                .sortedBy { it.displayName.lowercase() }
                .forEach { contact ->
                    val photo = contact.photoUri ?: return@forEach
                    contact.numbers.forEach { number ->
                        putIfAbsent(number.e164, photo)
                    }
                }
        }
    }


    /*
     * ОБНОВЛЕНИЕ ПРИ ОТКРЫТИИ ЖУРНАЛА.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Возврат из контактов, из карточки абонента, из настроек — всё это
     * не проходит через onReturnedToForeground: приложение с переднего
     * плана не уходило.
     *
     * А журнал за это время мог измениться: из карточки удалили запись,
     * из контактов позвонили. Без чтения человек возвращается к тому,
     * что уже неверно.
     *
     * Стоимость — одно чтение страницы при переходе между экранами.
     */
    LaunchedEffect(Unit) { vm.refresh() }

    /*
     * Строки журнала, закреплённые, дни и подписи — rememberJournalRows (2.9.21, техдолг,
     * этап 5: вынесено отсюда, JournalRows.kt). Имена переменных ниже — прежние.
     */
    val journalRows = rememberJournalRows(
        vm = vm, state = state, settings = settings, rules = rules, reminders = reminders, activeFilter = activeFilter, listState = listState, hiddenKeys = hiddenKeys, list = list, today = today, infoLabels = infoLabels, contactPhotos = contactPhotos
    )
    val rows = journalRows.rows

    /*
     * Группы SMS — только в журнале-беседе (2.11.2, JournalGroups): владелец — «группы при новом
     * дизайне должны быть в журнале». С 2.11.3 — в своих днях среди звонков, по времени
     * последнего сообщения, как в списке SMS.
     */
    val smsGroups by vm.smsGroups.collectAsStateWithLifecycle()
    val journalGroups = com.ogneliss.dialer.ui.conversation.JournalGroups.rememberRows(
        enabled = onOpenGroup != null && settings[SwitchSetting.CONVERSATION_JOURNAL],
        groups = smsGroups
    )
    val groupContacts = remember(state.contacts, journalGroups.isNotEmpty()) {
        if (journalGroups.isEmpty()) emptyMap()
        else com.ogneliss.dialer.ui.conversation.contactIndex(state.contacts)
    }
    val startHint = journalRows.startHint
    val endHint = journalRows.endHint
    val contactRows = journalRows.contactRows
    val pinnedRows = journalRows.pinnedRows
    val pinnedWithoutCalls = journalRows.pinnedWithoutCalls
    /*
     * Группы — при журнале целиком: не при поиске и отборе звонков. И не раньше звонков: дни
     * журнала разбиваются в фоне и приходят кадром позже — группы без них на миг стояли бы
     * одни и съезжали вниз (а журнал без звонков или только с закреплёнными — дождались).
     */
    val groupsShown = onOpenGroup != null && state.query.isEmpty() && !activeFilter.isActive &&
        (journalRows.dateGroups.isNotEmpty() || (!state.loading && rows.size == journalRows.pinnedRows.size))
    val journalDays = com.ogneliss.dialer.ui.conversation.JournalGroups.rememberDays(
        dateGroups = journalRows.dateGroups,
        groups = if (groupsShown) journalGroups else emptyList(),
        dayLabels = journalRows.dayLabels,
        dayLabelForKey = journalRows.dayLabelForKey
    )
    val dateGroups = journalDays.days
    val pinnedGroups = journalDays.pinned
    val dayLabels = journalDays.dayLabels
    val dayLabelForKey = journalDays.dayLabelForKey
    val liveRow = journalRows.liveRow


    val pauseLabel = stringResource(R.string.dial_pause)
    val waitLabel = stringResource(R.string.dial_wait)


    // ── Голосовой ввод ─────────────────────────────────────────────────────
    val voiceAvailable = remember { VoiceInput.isAvailable(context) }
    val voicePrompt = stringResource(R.string.voice_prompt)
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> vm.handleVoiceResult(VoiceInput.extractResults(result.data)) }


    /*
     * НОМЕР ИЗ ДРУГОГО ПРИЛОЖЕНИЯ.
     *
     * Клавиатура раскрывается принудительно, даже если в настройках
     * она закрыта при запуске: человек нажал «Позвонить» в сообщении,
     * и показать ему журнал вместо набранного номера — значит потерять
     * то, ради чего он пришёл.
     *
     * ⚠️ Ключ включает и сам номер, и счётчик намерений: если нажать
     * «Позвонить» на ТОМ ЖЕ номере второй раз, номер не изменится,
     * и без счётчика эффект бы не перезапустился — а поле к тому
     * времени человек мог уже очистить.
     */
    // 2.9.26: поиск и клавиатура вместе не открываются — открыли клавиатуру извне, поиск закрыт
    LaunchedEffect(openDialpad, prefillToken) {
        if (openDialpad) {
            searching = false
            dialpadExpanded = true
        }
    }

    LaunchedEffect(prefilledNumber, prefillToken) {
        prefilledNumber?.takeIf { it.isNotBlank() }?.let {
            searching = false
            vm.onQueryChange(it)
            dialpadExpanded = true
        }
    }


    LaunchedEffect(state.query) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.animateScrollToItem(0)
        }
    }

    /*
     * ВЫДАЧА ПОИСКА — С НАЧАЛА (2.9.29, этап 7, обзор окон А8).
     * Прокрутка наверх выше идёт при смене запроса, а выдача приходит позже. Список держит
     * первую видимую строку на месте, и новые совпадения вставали НАД ней — выше края экрана
     * (снимок dialer_dialpad_query). Теперь при наборе к началу прокручивает и смена выдачи.
     * Без запроса — не трогаем: перечитанный журнал не должен сбивать прокрутку.
     */
    LaunchedEffect(rows.size, contactRows.size, rows.firstOrNull(), contactRows.firstOrNull()) {
        if (state.query.isNotEmpty() && listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }


    val scrollToTop by vm.scrollToTop.collectAsStateWithLifecycle()
    LaunchedEffect(scrollToTop, rows.size) {
        if (scrollToTop && rows.isNotEmpty()) {
            if (listState.firstVisibleItemIndex > 0) listState.animateScrollToItem(0)
            vm.onScrolledToTop()
        }
    }


    LaunchedEffect(activeFilter) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.animateScrollToItem(0)
        }
    }


    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { if (it) swipeController.close() }
    }


    val shouldLoadMore by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }


    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && state.query.isEmpty()) vm.loadMore()
    }


    val listBack = selection.isActive || searching || state.query.isNotEmpty()
    BackHandler(enabled = listBack) {
        when {
            selection.isActive -> selection.clear()
            // 2.9.26: поиск — одним нажатием, вместе с запросом (closeSearch), как в контактах
            searching -> closeSearch()
            // Сначала очищаем набранное, потом закрываем клавиатуру:
            // два нажатия «назад» вместо одного, зато шаги обратимы
            else -> vm.onQueryChange("")
        }
    }
    /*
     * Клавиатура закрывается за пальцем (2.9.38, обзор Б3): последний шаг «Назад» —
     * отдельным обработчиком с ходом жеста (rememberPredictiveBack). Условия
     * не пересекаются с обработчиком выше, поэтому порядок объявления не важен.
     */
    val dialpadBack = com.ogneliss.dialer.ui.components.rememberPredictiveBack(
        enabled = dialpadExpanded && !listBack
    ) { dialpadExpanded = false }




    /*
     * ══════════════════════════════════════════════════════════════════════
     * КЛАВИАТУРА СБОКУ НА ШИРОКОМ ОКНЕ
     * ══════════════════════════════════════════════════════════════════════
     * На телефоне лёжа открытая клавиатура занимала почти всю высоту
     * экрана: журнала над ней не было видно вовсе. А ведь набирают номер
     * чаще всего, глядя в журнал, — перезвонить тому, кто звонил.
     *
     * Теперь на любом окне шире телефона (телефон лёжа, раскладушка,
     * планшет — разбор в WindowLayout) открытая клавиатура встаёт справа
     * колонкой фиксированной ширины, а журнал занимает остальное.
     *
     * Закрытая — остаётся внизу рядом значков, как на телефоне: она
     * низкая и места не отнимает.
     *
     * ── Почему справа ─────────────────────────────────────────────────────
     * Большинство держит телефон лёжа двумя руками и набирает большим
     * пальцем правой — клавиши под ним. Журнал слева читается как начало
     * строки: сначала кто звонил, потом набор.
     *
     * ── Высота клавиш ─────────────────────────────────────────────────────
     * По высоте у телефона лёжа ~360 dp на всё: строку номера, четыре ряда
     * клавиш, кнопки вызова. С обычными 60 dp клавиатура не влезает.
     * Ряды клавиш делят между собой всё, что осталось, — разбор
     * в Dialpad.fillHeight.
     */
    val windowLayout = LocalWindowLayout.current

    /*
     * Сбоку — когда журналу после клавиатуры остаётся хотя бы ширина
     * телефона. Телефон лёжа — всегда: у него беда не с шириной,
     * а с высотой. Раскрытая раскладушка в портрете (~673 dp) — нет:
     * журналу осталось бы ~310 dp, уже самого узкого телефона, а высоты
     * у неё хватает и на клавиатуру снизу.
     */
    val sideDialpad = dialpadExpanded && windowLayout.hasRoomForSidePanel
    /*
     * Телефон лёжа: панель журнала — вертикальной полосой справа, а не
     * внизу (1.2.2). Разбор — у ActionRail в BottomControlPanel.
     * Только телефон: на планшете слева полоса навигации приложения,
     * и вторая полоса справа была бы лишней.
     */
    // 2.9.31 (Б1): лёжа теперь колонка разделов справа (LocalSideRail) — старая колонка кнопок
    // журнала только без неё (проба без корня, тесты экрана)
    val landscapeRail = windowLayout.mode == com.ogneliss.dialer.ui.adaptive.LayoutMode.PHONE_LANDSCAPE &&
        !com.ogneliss.dialer.ui.adaptive.LocalNavigationRailShown.current &&
        com.ogneliss.dialer.ui.components.LocalSideRail.current == null

    /*
     * Поиск журнала — из «Ещё» (2.0.0): на нижней панели теперь разделы.
     * Тот же путь, что прежняя кнопка: клавиатура прячется, поле — на месте
     * строки кнопок.
     */
    val startSearch: () -> Unit = {
        dialpadExpanded = false
        vm.onQueryChange("")
        searching = true
    }

    // Фото своего контакта в меню — разбор у ownPhotoUriOf (MainDialerParts)
    val ownPhotoUri = remember(ownNumber, state.contacts) { ownPhotoUriOf(ownNumber, state.contacts) }

    val controlPanel: @Composable (Modifier, Boolean, Dp?, Boolean) -> Unit = { panelModifier, side, keyHeight, rail ->
        BottomControlPanel(
            modifier = panelModifier,
            side = side,
            rail = rail,
            dialKeyHeight = keyHeight,
            expanded = dialpadExpanded,
            dialpadBackProgress = dialpadBack,
            query = state.query,
            /*
             * Заметка о набранном номере.
             *
             * Ищется по нормализованному номеру: в заметках ключ —
             * E.164, а в поле набора человек печатает как удобно,
             * с восьмёркой или без.
             *
             * remember по запросу и карте заметок: нормализация
             * номера идёт через libphonenumber, и делать её
             * на каждое нажатие клавиши незачем.
             */
            noteHint = remember(state.query, state.notes) {
                state.query.takeIf { it.length >= 4 }
                    ?.let { state.notes[PhoneFormatter.toE164(it)]?.note }
            },
            // 2.9.1: «Карта для звонков и SMS» — на клавиатуре одна кнопка выбранной карты
            sims = com.ogneliss.dialer.data.SimCallPlan.outgoing(state.sims, settings.outgoingSim.slot),
            filter = activeFilter,
            voiceAvailable = voiceAvailable,
            pauseLabel = pauseLabel,
            waitLabel = waitLabel,
            /*
             * ЗАКРЫТИЕ КЛАВИАТУРЫ ОЧИЩАЕТ НАБРАННОЕ.
             *
             * ══════════════════════════════════════════════════════════
             * ПОЧЕМУ
             * ══════════════════════════════════════════════════════════
             * Набранные цифры фильтруют журнал: набрал «918» — видны
             * только звонки с таких номеров. Пока клавиатура открыта,
             * это очевидно: цифры на виду.
             *
             * Свернул клавиатуру — цифры исчезли вместе с ней,
             * а список остался отфильтрованным. Человек видит журнал,
             * в котором половины звонков нет, и причины этому
             * на экране не осталось.
             *
             * Поэтому закрытие клавиатуры очищает и поле, и фильтр
             * по нему. Открытие — нет: там очищать нечего.
             */
            onToggleExpanded = {
                // Клавиатура набора и поле поиска не открыты вместе (1.6.0)
                if (searching) closeSearch()
                if (dialpadExpanded && state.query.isNotEmpty()) vm.onQueryChange("")
                dialpadExpanded = !dialpadExpanded
            },
            onDigit = { vm.onQueryChange(state.query + it) },
            onLongDigit = { digit ->
                scope.launch { handleLongDigit(vm, state.query, digit) { slot ->
                    assigningSpeedDial = slot
                } }
            },
            onBackspace = { vm.onQueryChange(state.query.dropLast(1)) },
            onClear = { vm.onQueryChange("") },
            onCall = { slot ->
                state.query.takeIf { it.isNotEmpty() }?.let { number ->
                    val warning = vm.checkBeforeDial(number)
                    if (warning != null && PreDialWarning.requiresConfirmation(warning)) {
                        pendingCall = number to slot
                        pendingWarning = warning
                    } else vm.callFromDialpad(number, slot)
                }
            },
            onAddContact = { vm.createContact(it) },
            // Вставка из буфера: номер попадает в поле набора,
            // как будто его набрали руками — дальше работают
            // и подсказка с заметкой, и предупреждение перед вызовом
            onPaste = { vm.onQueryChange(it) },
            // Переключатель «журнал | контакты» (1.6.0): разбор в ListSwitchButton
            onSwitchList = onOpenContacts,
            onOpenSection = onOpenSection,
            onFilters = { filtersOpen = true },
            onVoice = { voiceLauncher.launch(VoiceInput.createIntent(context, voicePrompt)) },
            onStartSelection = {
                if (selection.isActive) selection.clear() else selection.startEmpty()
            },
            selectionActive = selection.isActive,
            /*
             * «Поиск» — на месте «Напоминаний» (1.6.0, вариант «Б»):
             * сегодняшние напоминания — полосой над журналом, все — в меню.
             */
            onSearch = startSearch,
            searching = searching,
            searchHint = stringResource(R.string.journal_search_hint),
            onSearchChange = { vm.onQueryChange(it) },
            onCloseSearch = closeSearch,
            onMenu = { menuOpen = true },
            // 2.1.0: влево — соседний раздел «SMS», а не контакты через голову
            // (карусель журнал → SMS → контакты → заметки → напоминания)
            onSwipeToContacts = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) { { onOpenSection(MainSection.MESSAGES) } } else null,
            // 2.7.7: «Контакты» справа от кнопок вызова (форум, oleg_p)
            onOpenContacts = { onOpenSection(MainSection.CONTACTS) },
            menuContent = {
                OverflowMenu(
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    settings = settings,
                    // Свой номер: пункт показывает его или «не указан»,
                    // чтобы было видно, готово ли приложение делиться
                    // карточкой
                    ownNumber = ownNumber,
                    ownPhotoUri = ownPhotoUri,
                    onOwnNumber = {
                        menuOpen = false

                        /*
                         * ЕСТЬ НОМЕР — ОТКРЫВАЕМ КАРТОЧКУ.
                         *
                         * ══════════════════════════════════════════════
                         * ПОЧЕМУ НЕ ОТДЕЛЬНЫЙ ЭКРАН
                         * ══════════════════════════════════════════════
                         * Своя карточка ничем не отличается от чужой:
                         * имя, номера, заметка, история звонков.
                         * Строить для неё второй экран значило бы
                         * поддерживать два одинаковых.
                         *
                         * Карточка уже умеет открываться по номеру —
                         * тем же путём, что запись журнала, которой
                         * нет в книге. Если контакт с этим номером
                         * есть, покажется он; если нет — карточка
                         * из одного номера.
                         *
                         * ── Пока номер не задан ────────────────────────
                         * Открывается диалог: показывать пустую
                         * карточку бессмысленно, а спросить номер
                         * надо один раз.
                         */
                        if (ownNumber.isBlank()) {
                            showOwnNumber = true
                        } else {
                            // 2.1.0: своя карточка — все номера, почта, профиль «Я»
                            onOpenSubscriber(com.ogneliss.dialer.ui.screens.OWN_CARD_KEY)
                        }
                    },
                    onThemeToggle = {
                        vm.setChoice(
                            "theme",
                            if (settings.theme == ThemeMode.DARK) ThemeMode.LIGHT.name
                            else ThemeMode.DARK.name
                        )
                        menuOpen = false
                    },
                    onSettings = { menuOpen = false; onOpenSettings() },
                    onFakeCall = { menuOpen = false; fakeCallOpen = true },
                    onNotes = { menuOpen = false; onOpenNotes() },
                    onReminders = { menuOpen = false; onOpenReminders() },
                    // 2.9.2: «SMS» и «Контакты» строками меню, если их убрали с панели
                    onMessages = { menuOpen = false; onOpenSection(MainSection.MESSAGES) },
                    onContacts = { menuOpen = false; onOpenSection(MainSection.CONTACTS) },
                    onHelp = { menuOpen = false; onOpenHelp() },
                    /*
                     * «ПАПОК» ЖУРНАЛА БОЛЬШЕ НЕТ (2.9.36; автор, 06.12.2026: «уберём раздел
                     * „Папки“ — они полностью дублируют фильтры»). Были с 2.2.2: пропущенные,
                     * входящие, исходящие, ждут ответа, неизвестные — те же отборы, что
                     * в «Фильтрах». Открытый отбор по-прежнему назван в шапке (JournalFolder).
                     * «Архив», бывший последней папкой, — строкой «Инструментов».
                     */
                    onArchive = { menuOpen = false; onOpenArchive() },
                    // Набор условий — кнопкой у поиска, с числом условий (2.5.0)
                    onFilters = { menuOpen = false; filtersOpen = true },
                    filtersCount = if (activeFilter.isActive) activeFilter.activeCount else 0,
                    onSearch = { menuOpen = false; startSearch() }
                )
            }
        )
    }

    // Лента под островом нижней панели — для размытия под ним (PanelIsland.kt)
    val panelBackdrop = rememberPanelBackdrop(OgnelissTheme.pageColor(PageTone.TINTED))
    // Полоса под системной навигацией — цвета страницы, как у настроек
    PageTintsNavBar()
    Scaffold(
        // 2.11.14: под плашками — страница как в настройках
        containerColor = OgnelissTheme.pageColor(PageTone.TINTED),
        // Под карточками долгого нажатия экран размывается (1.5.7)
        // Размытие под карточками — в корне (RootScreen.kt, LocalCardsBlur, 1.8.0)
        modifier = Modifier,
        /*
         * Своего поля сообщений у экрана больше нет: оно одно на всё
         * приложение и живёт в RootScreen. Разбор — там же.
         */
        floatingActionButton = {
            /*
             * КРУГЛАЯ КНОПКА ПСЕВДОЗВОНКА.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ МАЛЕНЬКАЯ И БЕЗ ПОДПИСИ
             * ══════════════════════════════════════════════════════════════
             * Обычная FAB — крупный цветной круг, который первым бросается
             * в глаза. Здесь это вредно дважды: главное действие
             * приложения — звонок, а не псевдозвонок; и человек рядом
             * не должен понимать, что за кнопку нажали.
             *
             * Малый размер и приглушённый цвет: кнопка на месте, но
             * не спорит за внимание и не объявляет о себе.
             *
             * Описание для чтения с экрана есть — незрячему человеку
             * маскировка не нужна, ему нужна кнопка.
             */
            // Кнопку можно выключить: она видна всем, кто смотрит
            // на экран, а нужна не каждому
            // При клавиатуре сбоку кнопка легла бы поверх неё — прячем
            // При поиске кнопка висела бы над клавиатурой — прячем (1.6.0)
            // Псевдозвонок уже на колонке разделов рядом — второй не нужен (2.11.14)
            if (settings[SwitchSetting.FAKE_CALL_BUTTON] && !sideDialpad && !searching && !fakeCallOnRail(settings.railItems)) SmallFloatingActionButton(
                onClick = { fakeCallOpen = true },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                /*
                 * ЗНАЧОК ПСЕВДОЗВОНКА — ВИБРИРУЮЩИЙ ТЕЛЕФОН (2.10.5).
                 *
                 * История: залитый PhoneCallback (стрелка срасталась
                 * с трубкой в пятно на 24 dp) → RingVolume (трубка с
                 * лучами) → контурный PhoneCallback (трубка со стрелкой).
                 * Владелец, 2.10.5, попросил заменить и его. К тому же
                 * трубка со стрелкой ↙ похожа на отметку входящего
                 * в строке журнала.
                 *
                 * Стал mobile_vibrate — телефон, который звонит: «сейчас
                 * позвонят» без стрелок журнала. Контурный — как прочие
                 * значки кнопок. Тот же знак — на ярлыке (залитый, на
                 * зелёной подложке), в плитке быстрых настроек и в меню.
                 */
                Icon(
                    OgnelissIcons.MobileVibrate,
                    contentDescription = stringResource(R.string.fake_call_title)
                )
            }
        },
        topBar = {
            /*
             * ШАПКА РАЗДЕЛА — КАК В OGNELISS MAIL (2.2.1, SectionTopBar).
             *
             * С 1.6.0 заголовка сверху не было («понятно и так, что перед
             * тобой журнал»), а поиск, фильтры и действия над списком лежали
             * плитками в «Ещё». Автор, 11.11.2026: «за референс UI возьмём
             * Ogneliss Mail… полностью похожи по организации элементов» —
             * в почте над лентой шапка: что открыто и действия над списком.
             *
             * Шапка не появляется и не исчезает при выборе (2.1.1: панель
             * выбора сверху «сдвигала весь журнал» — она постоянная).
             * С раскрытой клавиатурой набора шапки нет: список и так занимает
             * меньше половины экрана. Клавиатура сбоку (планшет) — шапка есть.
             */
            // Открыта «папка» (пропущенные, входящие…) — её название, раздел — строкой ниже, как в SMS
            val journalFolder = JournalFolder.of(activeFilter)?.takeIf { it != JournalFolder.ALL }
            if (!dialpadExpanded || sideDialpad) SectionTopBar(
                title = stringResource(journalFolder?.let { journalFolderLabel(it) } ?: R.string.nav_journal),
                subtitle = when {
                    journalFolder != null -> stringResource(R.string.nav_journal)
                    activeFilter.isActive -> stringResource(R.string.filter_title) + " · " + activeFilter.activeCount
                    else -> null
                },
                // Поиск и фильтры — в меню (2.4.0, автор: «уберём из верхней панели
                // фильтр (он есть в боковой панели) и перенесём в боковую панель поиск»)
                menu = listOf(
                    TopBarMenuItem(
                        if (selection.isActive) OgnelissIcons.Close else OgnelissIcons.Checklist,
                        stringResource(if (selection.isActive) R.string.selection_exit else R.string.selection_start)
                    ) { if (selection.isActive) selection.clear() else selection.startEmpty() },
                    // «Архив» — только в «Меню» (2.4.0, автор: «оставим только в панели»):
                    // одно место для одного перехода; с 2.9.36 — строкой «Инструментов»
                    // Только после подтверждения: очистка необратима и стирает
                    // и системный журнал (разбор у confirmClearLog)
                    TopBarMenuItem(
                        OgnelissIcons.DeleteSweep, stringResource(R.string.log_clear_all), destructive = true
                    ) { confirmClearLog = true }
                ),
                // 2.9.2: «Меню» и в «⋮» — его можно убрать с панели (PanelSlots)
                onOpenMenu = { menuOpen = true }
            )
        },
        bottomBar = {
            WithPanelBackdrop(panelBackdrop) {
                // Внизу — только когда клавиатура не стоит сбоку: разбор у sideDialpad
                /*
                 * Панель внизу уезжает и возвращается плавно — в паре
                 * с клавиатурой сбоку (разбор ниже, у боковой панели).
                 * На телефоне в портрете sideDialpad всегда false: панель
                 * видна с самого начала, анимации нет.
                 */
                // Лёжа кнопки — полосой справа, и поле поиска встаёт внизу
                // отдельной панелью (1.6.0)
                if (searching && landscapeRail) {
                    SearchPanel(
                        value = state.query,
                        onValueChange = { vm.onQueryChange(it) },
                        hint = stringResource(R.string.journal_search_hint),
                        onClose = closeSearch
                    )
                }
                // Режим выбора (2.1.1): действия — на месте панели разделов
                if (selection.isActive) {
                    SelectionBottomBar(
                        count = selection.count,
                        onClose = { selection.clear() },
                        onSelectAll = { selection.selectAll(list.map { it.key }) },
                        onBlock = {
                            vm.blockGroups(list.filter { it.key in selection.selected })
                            selection.clear()
                        },
                        // 2.1.0: «В архив» — убрать из журнала, не стирая
                        onArchive = {
                            vm.archiveGroups(list.filter { it.key in selection.selected })
                            selection.clear()
                        },
                        // Без окна «Удалить N записей?»: есть «Отменить» (правило автора 07.11.2026)
                        onDelete = {
                            vm.deleteGroupsWithUndo(list.filter { it.key in selection.selected })
                            selection.clear()
                        }
                    )
                }
                AnimatedVisibility(
                    // Лёжа панель справа — внизу её нет вовсе; при выборе — панель выбора
                    visible = !sideDialpad && !landscapeRail && !selection.isActive,
                    enter = expandVertically(tween(Motion.NORMAL_MS), expandFrom = Alignment.Top) +
                        fadeIn(tween(Motion.NORMAL_MS)),
                    exit = shrinkVertically(tween(Motion.NORMAL_MS), shrinkTowards = Alignment.Top) +
                        fadeOut(tween(Motion.QUICK_MS))
                ) {
                    controlPanel(Modifier, false, null, false)
                }
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { scaffoldPadding ->
        /*
         * Отступы списка при клавиатуре сбоку.
         *
         * Справа у списка теперь не край экрана, а клавиатура: отступ
         * под панель навигации (в альбомном режиме она справа, ~48 dp)
         * лёг бы пустой полосой между журналом и клавиатурой. Его
         * берёт на себя сама клавиатура, а у списка справа — ноль.
         */
        val layoutDirection = LocalLayoutDirection.current
        /*
         * Снизу у списка поля нет (13.12.2026): журнал уходит под остров нижней
         * панели (PanelIsland.kt) и берёт его высоту внутренним отступом —
         * последнюю строку можно поднять над островом, а при прокрутке строки
         * видны сбоку и сквозь него.
         */
        val clearance = scaffoldPadding.calculateBottomPadding()
        val padding = if (sideDialpad) {
            PaddingValues(
                start = scaffoldPadding.calculateStartPadding(layoutDirection),
                top = scaffoldPadding.calculateTopPadding(),
                end = 0.dp,
                bottom = 0.dp
            )
        } else {
            scaffoldPadding.withoutBottom(layoutDirection)
        }

        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight().trackTouch(touchAnchor).panelBackdropSource(panelBackdrop)) {
                /*
                 * Фишек фильтров сверху нет намеренно.
                 *
                 * Они занимали строку на каждом экране ради того, что
                 * выбирают несколько раз в день. Фильтры и поиск живут внизу,
                 * в пределах большого пальца: тянуться к верху экрана ради
                 * частого действия неудобно.
                 */
                // Вид журнала «Группы по дням»: место строки в группе.
                // В обычном виде каждая строка — отдельная карточка
                // 1.5.3, сплошной список: строки во всю ширину без зазоров —
                // в обоих видах журнала нужны линии между строками, иначе
                // «Карточки» слились бы в сплошное поле
                val groupPositionOf: (Int, Int) -> GroupPosition = { i, n ->
                    GroupPosition.of(i, n)
                }

                val selectableKeys = remember(list) { list.mapTo(HashSet()) { it.key } }
                // Щипок (2.11.13, как в Mail): свести — «Ждут ответа», развести — весь журнал
                val pinchFilter = com.ogneliss.dialer.ui.components.rememberPinchFilter(
                    onPinchIn = {
                        val awaiting = JournalFolder.AWAITING.filter()
                        (vm.filter.value != awaiting).also { if (it) vm.setFilter(awaiting) }
                    },
                    onPinchOut = {
                        vm.filter.value.isActive.also { if (it) vm.setFilter(com.ogneliss.dialer.data.CallLogFilter()) }
                    }
                )
                ListCards {
                LazyColumn(
                    state = listState,
                    // Тень у края прокрутки (2.1.2, Д7 — как в Mail)
                    // Снизу тени нет: там остров, и лента видна сквозь него
                    modifier = Modifier.padding(padding).fillMaxSize().scrollEdgeFade(listState, bottomEdge = false)
                        .then(pinchFilter)
                        // Выбор протягиванием по кружкам (2.1.3, DragSelect): ключи строк —
                        // с приставками закреплённых и найденных
                        .dragSelect(selection, listState) { key ->
                            (key as? String)
                                ?.removePrefix("found_")?.removePrefix("pin_only_")?.removePrefix("pin_")
                                ?.takeIf { it in selectableKeys }
                        },
                    /*
                     * Под кнопкой псевдозвонка — запас (1.5.7): круглая кнопка
                     * висит над правым краем списка и закрывала кнопку вызова
                     * последней строки, а прокрутить строку выше было некуда.
                     */
                    contentPadding = PaddingValues(
                        // Находки — без подписи раздела: отступ, чтобы плашка не прилипла к шапке
                        top = if (state.query.isNotEmpty() && contactRows.isNotEmpty()) Space.m else Space.xs,
                        bottom = clearance + if (settings[SwitchSetting.FAKE_CALL_BUTTON] && !sideDialpad) FAB_CLEARANCE else Space.xs
                    )
                ) {
                    /*
                     * Напоминания на сегодня — полосой над журналом (1.6.0,
                     * вариант «Б»): кнопки «Напоминания» на панели больше нет,
                     * а сегодняшние должны быть на виду. Только когда они есть
                     * и журнал показан целиком — не при поиске, отборе и выборе.
                     */
                    /*
                     * ПОДСКАЗКА О СВАЙПАХ — ОДИН РАЗ (2.2.2, форум и автор:
                     * «надо краткое обучение добавить»). Говорит, что сделают
                     * свайпы СЕЙЧАС (действия из настроек) и что строку нужно
                     * довести и отпустить. Уходит по «Понятно» и после первого
                     * свайпа (DialerViewModel.performSwipe).
                     */
                    // 2.11.14: только над строками (над «звонков нет» проводить не по чему)
                    // и не вместе с полосой «Сегодня»: напоминание важнее
                    val hintRight = settings.swipeRight != com.ogneliss.dialer.settings.SwipeAction.NONE
                    val hintLeft = settings.swipeLeft != com.ogneliss.dialer.settings.SwipeAction.NONE
                    if (!swipeHintDone && state.query.isEmpty() && !selection.isActive &&
                        list.isNotEmpty() && todayReminders.isEmpty() && (hintRight || hintLeft)
                    ) {
                        item(key = "swipe_hint", contentType = "swipe_hint") {
                            com.ogneliss.dialer.ui.conversation.Strip(
                                text = run {
                                    val right = stringResource(com.ogneliss.dialer.settings.SettingsCommands.swipeActionLabelRes(settings.swipeRight))
                                    val left = stringResource(com.ogneliss.dialer.settings.SettingsCommands.swipeActionLabelRes(settings.swipeLeft))
                                    when {
                                        hintRight && hintLeft -> stringResource(R.string.swipe_hint_text, right, left)
                                        hintRight -> stringResource(R.string.swipe_hint_right, right)
                                        else -> stringResource(R.string.swipe_hint_left, left)
                                    }
                                },
                                icon = OgnelissIcons.Swipe,
                                action = stringResource(R.string.swipe_hint_ok),
                                onAction = { scope.launch { vm.prefs.setSwipeHintDone() } },
                                critical = false
                            )
                        }
                    }

                    if (swipeHintDone && !swipeHintSeen && !holdHintDone && state.query.isEmpty() &&
                        !selection.isActive && list.isNotEmpty() && todayReminders.isEmpty()
                    ) {
                        item(key = "hold_hint", contentType = "swipe_hint") {
                            com.ogneliss.dialer.ui.conversation.Strip(
                                text = stringResource(R.string.hold_hint_text),
                                icon = OgnelissIcons.TouchApp,
                                action = stringResource(R.string.swipe_hint_ok),
                                onAction = { scope.launch { vm.prefs.setHoldHintDone() } },
                                critical = false
                            )
                        }
                    }

                    if (todayReminders.isNotEmpty() && state.query.isEmpty() &&
                        !activeFilter.isActive && !selection.isActive
                    ) {
                        item(key = "today_reminders", contentType = "today_reminders") {
                            TodayRemindersStrip(todayReminders, onOpen = onOpenReminders)
                        }
                    }

                    if (state.query.isNotEmpty() && contactRows.isNotEmpty()) {
                        itemsIndexed(
                            contactRows,
                            key = { _, r -> "found_${r.key}" },
                            contentType = { _, _ -> "call_log_row" }
                        ) { index, row ->
                            CallLogRow(
                                groupPosition = groupPositionOf(index, contactRows.size),
                                row = liveRow(row),
                                vm = vm,
                                state = state,
                                settings = settings,
                                selection = selection,
                                swipeController = swipeController,
                                swipeTuning = swipeTuning,
                                startHint = startHint,
                                endHint = endHint,
                                rightExtra = rightExtra,
                                leftExtra = leftExtra,
                                scope = scope,
                                listScrolling = listScrolling,
                                swipeKeyPrefix = "found_",
                                avatarSelects = false,
                                onOpenSubscriber = onOpenSubscriber,
                                onLongPress = {
                                    selectedAnchorY = touchAnchor.screenY
                                    selectedGroup = it
                                },
                                onNeedNumberPicker = { g, options ->
                                    pickerOptions = options
                                    pickerFor = g
                                }
                            )
                        }
                    }


                    if (list.isEmpty() && state.loading &&
                        state.query.isEmpty() && !activeFilter.isActive
                    ) {
                        item(key = "skeleton", contentType = "skeleton") {
                            CallLogSkeleton()
                        }
                    }


                    /*
                     * Пустое состояние — вместо списка, а не над ним.
                     *
                     * Прежде оно добавлялось элементом ленты, и при непустых
                     * закреплённых человек видел одновременно «звонков нет»
                     * и сами звонки. Теперь остальное содержимое при пустом
                     * результате не рисуется вовсе — см. условия ниже.
                     */
                    /*
                     * ПУСТОТА ОПРЕДЕЛЯЕТСЯ ПО ОТБОРУ, А НЕ ПО СТРОКАМ.
                     *
                     * ── Почему не rows.isEmpty() ───────────────────────────────
                     * Строки и отбор обновляются не в один миг: сперва читается
                     * журнал, затем пересчитывается фильтр, затем пересобираются
                     * строки. Между этими шагами rows пуст, хотя записи есть.
                     *
                     * Если ориентироваться на них, после каждого удаления
                     * или блокировки мелькало бы «звонков нет» — и тем заметнее,
                     * чем длиннее журнал.
                     *
                     * `list` — это результат отбора, он и есть ответ на вопрос
                     * «есть ли что показывать». Пока строки догоняют, экран
                     * просто пуст долю секунды, без ложного сообщения.
                     */
                    // 2.11.14: нашёлся контакт — «ничего не найдено» под ним было бы неправдой
                    if (list.isEmpty() && (state.query.isEmpty() || contactRows.isEmpty()) &&
                        (!state.loading || state.query.isNotEmpty() || activeFilter.isActive)
                    ) {
                        item {
                            EmptyState(
                                reason = when {
                                    state.query.isNotEmpty() ->
                                        EmptyReason.NoSearchResults(state.query)
                                    !state.hasCallLogPermission ->
                                        EmptyReason.NoCallLogPermission
                                    // Звонки есть, но отбор их не пропустил — не «звонков пока нет»
                                    activeFilter.isActive -> EmptyReason.NoSearchResults("")
                                    else -> EmptyReason.NoCalls
                                },
                                // Кнопка есть только у «нет доступа» (разбор у requestCallLog)
                                onAction = requestCallLog
                            )
                        }
                    }


                    /*
                     * Закреплённые — и при пустом журнале (1.3.0). Раньше
                     * раздел показывался только при непустом журнале:
                     * после очистки закреплённые карточки пропадали, пока
                     * не появится новый звонок, — хотя закрепление никуда
                     * не делось.
                     */
                    if (pinnedRows.isNotEmpty() || pinnedWithoutCalls.isNotEmpty() || pinnedGroups.isNotEmpty()) {
                        item(key = "pinned_header", contentType = "date_header") {
                            LetterHeader(stringResource(R.string.pinned_header))
                        }

                        // Закреплённые группы SMS (2.11.4) — над закреплёнными звонками, как в SMS
                        // над закреплёнными переписками; строки — одним списком со звонками
                        // и закреплёнными без истории (2.11.14: одна плашка на раздел)
                        val pinnedCount = pinnedGroups.size + pinnedRows.size + pinnedWithoutCalls.size
                        itemsIndexed(
                            pinnedGroups,
                            key = { _, g -> com.ogneliss.dialer.ui.conversation.JournalGroups.pinnedKey(g) },
                            contentType = { _, _ -> "journal_group_row" }
                        ) { index, g ->
                            JournalGroupRow(
                                item = g,
                                contacts = groupContacts,
                                position = groupPositionOf(index, pinnedCount),
                                onOpen = { if (!selection.isActive) onOpenGroup?.invoke(g.summary.group.id) },
                                onLongPress = { if (!selection.isActive) groupActionsFor = g.summary.group }
                            )
                        }

                        itemsIndexed(
                            pinnedRows,
                            key = { _, r -> "pin_${r.key}" },
                            contentType = { _, _ -> "call_log_row" }
                        ) { index, row ->
                            CallLogRow(
                                groupPosition = groupPositionOf(pinnedGroups.size + index, pinnedCount),
                                row = liveRow(row),
                                vm = vm,
                                state = state,
                                settings = settings,
                                selection = selection,
                                swipeController = swipeController,
                                swipeTuning = swipeTuning,
                                startHint = startHint,
                                endHint = endHint,
                                rightExtra = rightExtra,
                                leftExtra = leftExtra,
                                scope = scope,
                                listScrolling = listScrolling,
                                swipeKeyPrefix = "pin_",
                                onOpenSubscriber = onOpenSubscriber,
                                onLongPress = {
                                    selectedAnchorY = touchAnchor.screenY
                                    selectedGroup = it
                                },
                                onNeedNumberPicker = { g, options ->
                                    pickerOptions = options
                                    pickerFor = g
                                }
                            )
                        }

                        /*
                         * Закреплённые без истории — отдельным видом строки.
                         *
                         * Обычная строка журнала показывает тип вызова, дату
                         * и длительность; здесь их нет и не будет. Подставлять
                         * пустые поля значило бы делать вид, что звонок был.
                         */
                        itemsIndexed(
                            pinnedWithoutCalls,
                            key = { _, it -> "pin_only_${it.key}" },
                            contentType = { _, _ -> "pinned_only_row" }
                        ) { index, row ->
                            PinnedOnlyCard(
                                position = groupPositionOf(pinnedGroups.size + pinnedRows.size + index, pinnedCount),
                                row = row,
                                onCall = { vm.call(row.e164) },
                                onCallLongPress = if (state.sims.size > 1) {
                                    { vm.chooseSim(row.e164, DialerViewModel.SimAction.CALL, row.title) }
                                } else null,
                                // «contact:» для контакта из книги, «number:» —
                                // для номера не из книги (1.3.2); голый номер
                                // карточка не распознавала и закрывалась
                                onOpen = { onOpenSubscriber(row.openKey) }
                            )
                        }
                    }


                    /*
                     * Строки дня — звонки и группы SMS вперемешку, по времени (2.11.3,
                     * JournalGroups.rememberDays). Без групп в дне только звонки.
                     */
                    dateGroups.forEach { (day, rowsInBucket) ->
                        item(key = "day_$day", contentType = "date_header") {
                            val dayText = dayLabels[day].orEmpty()
                            SectionBand(dayText, description = dayText.replace(" · ", ", "))
                        }


                        itemsIndexed(
                            items = rowsInBucket,
                            key = { _, r -> if (r is JournalGroup) r.summary.key else (r as CallLogRowState).key },
                            contentType = { _, r -> if (r is JournalGroup) "journal_group_row" else "call_log_row" }
                        ) { index, entry ->
                            when (entry) {
                                // Группа: при выборе звонков касание её не открывает — выбор не теряется;
                            // долгое — действия группы (закрепить, скрыть, изменить, удалить)
                                is JournalGroup -> JournalGroupRow(
                                    item = entry,
                                    contacts = groupContacts,
                                    position = groupPositionOf(index, rowsInBucket.size),
                                    onOpen = { if (!selection.isActive) onOpenGroup?.invoke(entry.summary.group.id) },
                                    onLongPress = { if (!selection.isActive) groupActionsFor = entry.summary.group }
                                )
                                is CallLogRowState -> CallLogRow(
                                    groupPosition = groupPositionOf(index, rowsInBucket.size),
                                    row = liveRow(entry),
                                    timeOnly = true,
                                    vm = vm,
                                    state = state,
                                    settings = settings,
                                    selection = selection,
                                    swipeController = swipeController,
                                    swipeTuning = swipeTuning,
                                    startHint = startHint,
                                    endHint = endHint,
                                    rightExtra = rightExtra,
                                    leftExtra = leftExtra,
                                    scope = scope,
                                    listScrolling = listScrolling,
                                    onOpenSubscriber = onOpenSubscriber,
                                    onLongPress = {
                                        selectedAnchorY = touchAnchor.screenY
                                        selectedGroup = it
                                    },
                                    onNeedNumberPicker = { g, options ->
                                        pickerOptions = options
                                        pickerFor = g
                                    }
                                )
                            }
                        }
                    }


                    if (loadingMore) {
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(FlowUi.contentPadding),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator(Modifier.size(24.dp)) }
                        }
                    }
                }
                }

                // Плавающая дата (1.8.1, как в Ogneliss Mail): пока листают —
                // день верхней строки по центру сверху
                FloatingDatePill(
                    listState = listState,
                    labelForKey = dayLabelForKey,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = padding.calculateTopPadding() + Space.s)
                )

                // «Наверх» — при прокрутке вверх далеко от начала (1.5.7);
                // с числом вызовов, пришедших, пока листали (1.5.8).
                // Ниже плавающей даты, как «↑ N новых» в почте: не закрывает её
                ScrollToTopPill(
                    listState,
                    Modifier
                        .align(Alignment.TopCenter)
                        // Плашка даты растёт с размером шрифта — отступ под ней тоже (2.11.14)
                        .padding(top = padding.calculateTopPadding() + (Space.xxl + Space.m) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)),
                    newCount = newCalls
                )
            }

            /*
             * ══════════════════════════════════════════════════════════════
             * КЛАВИАТУРА СБОКУ ВЫЕЗЖАЕТ, А НЕ ПОЯВЛЯЕТСЯ
             * ══════════════════════════════════════════════════════════════
             * Раньше при нажатии на клавиатуру на телефоне лёжа журнал
             * мгновенно сжимался на 360 dp, а справа из ниоткуда возникала
             * клавиатура. Резко — глаз не успевал понять, что произошло.
             *
             * Теперь клавиатура выезжает справа, расширяясь от левого края,
             * журнал плавно уступает ей место, а нижняя панель в это же
             * время уезжает вниз. При закрытии — всё обратно.
             *
             * Скорости — общие для приложения (Motion): выезд 300 мс,
             * исчезновение быстрее, 200, — уходящее не должно задерживать
             * взгляд.
             */
            AnimatedVisibility(
                visible = sideDialpad,
                enter = expandHorizontally(tween(Motion.NORMAL_MS), expandFrom = Alignment.Start) +
                    fadeIn(tween(Motion.NORMAL_MS)),
                exit = shrinkHorizontally(tween(Motion.NORMAL_MS), shrinkTowards = Alignment.Start) +
                    fadeOut(tween(Motion.QUICK_MS))
            ) {
                    Box(
                        Modifier
                            // Сверху — под строку состояния; справа — под вырез
                            // камеры, если он с этой стороны. Панель навигации
                            // панель учитывает сама (navigationBarsPadding внутри)
                            .padding(top = scaffoldPadding.calculateTopPadding())
                            // Вырез камеры обходит тот, кто у самого края:
                            // при полосе кнопок справа — она, а не клавиатура
                            .then(
                                if (landscapeRail) Modifier
                                else Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                            )
                            .width(sideDialpadWidth())
                            .fillMaxHeight()
                            .padding(end = Space.s, bottom = Space.s)
                    ) {
                        // Ряды клавиш делят высоту сами: разбор в Dialpad.fillHeight
                        controlPanel(Modifier.fillMaxHeight(), true, null, false)
                    }
            }

            // Полоса кнопок справа — телефон лёжа (1.2.2)
            if (landscapeRail) {
                Box(
                    Modifier
                        .padding(top = scaffoldPadding.calculateTopPadding())
                        // Вырез камеры справа — полоса его обходит
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                        .fillMaxHeight()
                        .padding(end = Space.s, bottom = Space.s)
                ) {
                    controlPanel(Modifier.fillMaxHeight(), false, null, true)
                }
            }
        }
    }


    // ── Всплывающие элементы ───────────────────────────────────────────────


    val noteEditorFor by vm.noteEditorFor.collectAsStateWithLifecycle()
    JournalNoteEditor(vm = vm, state = state, noteEditorFor = noteEditorFor)


    val reminderFor by vm.reminderRequest.collectAsStateWithLifecycle()
    JournalReminderPicker(vm = vm, pendingReminderState = pendingReminderState, reminderFor = reminderFor)


    val simRequest by vm.simRequest.collectAsStateWithLifecycle()


    LaunchedEffect(simRequest) {
        if (simRequest == null) swipeController.closeAll()
    }


    val closeSwipesToken by vm.closeSwipes.collectAsStateWithLifecycle()
    LaunchedEffect(closeSwipesToken) {
        if (closeSwipesToken > 0) swipeController.closeAll()
    }
    // Карточки выбора SIM показывает корневой экран — SimChoiceOverlay, 1.8.0;
    // здесь — только возврат сдвинутой строки, когда выбор закрыт


    /*
     * ВЫБОР, КОГДА «ПОЗВОНИТЬ».
     *
     * Три быстрых варианта и «выбрать время» — то же окно, что
     * у напоминаний: человеку не приходится осваивать второй способ
     * назначить время.
     *
     * «Сейчас» стоит первым и не требует подтверждения: если функцию
     * открыли, чтобы выйти из разговора прямо сейчас, лишнее нажатие —
     * это лишние секунды на виду у собеседника.
     */
    FakeCallSheet(vm = vm, fakeCallOpenState = fakeCallOpenState, fakeCallAtState = fakeCallAtState, onOpenFakeCallPicker = onOpenFakeCallPicker)

    FakeCallTimeConfirm(vm = vm, fakeCallAtState = fakeCallAtState)

    JournalReminderConfirm(vm = vm, pendingReminderState = pendingReminderState)


    JournalFiltersSheet(vm = vm, state = state, activeFilter = activeFilter, filtersOpenState = filtersOpenState, list = list)


    JournalNumberPicker(vm = vm, state = state, pickerForState = pickerForState, pickerOptions = pickerOptions)


    JournalRecordCards(vm = vm, selectedGroupState = selectedGroupState, selectedAnchorY = selectedAnchorY, onOpenSubscriber = onOpenSubscriber, onOpenBlockLists = onOpenBlockLists, onOpenPinned = onOpenPinned, onNewSmsGroup = onNewSmsGroup)


    SpeedDialAssign(vm = vm, assigningSpeedDialState = assigningSpeedDialState)


    PreDialWarningDialog(vm = vm, pendingCallState = pendingCallState, pendingWarningState = pendingWarningState)


    // Действия группы SMS (2.11.4) — те же, что в списке SMS; удаление — с «Отменить»
    groupActionsFor?.let { g ->
        com.ogneliss.dialer.ui.conversation.GroupActionsSheet(
            group = g,
            onPin = { vm.setSmsGroupPinned(g.id, !g.pinned) },
            onHide = { vm.setSmsGroupHidden(g.id, !g.hidden) },
            onEdit = { onEditGroup(g.id) },
            onDelete = { vm.deleteSmsGroup(g.id) },
            onDismiss = { groupActionsFor = null }
        )
    }
}


/**
 * Долгое нажатие цифры.
 */
private suspend fun handleLongDigit(
    vm: DialerViewModel,
    query: String,
    digit: Char,
    onAssignSpeedDial: (Int) -> Unit
) {
    when {
        digit == '0' -> vm.onQueryChange(query + "+")
        digit == '*' -> vm.onQueryChange(query + DialString.PAUSE)
        digit == '#' -> vm.onQueryChange(query + DialString.WAIT)
        // 2.1.0: долгое «1» на пустом поле — голосовая почта (было: ничего)
        query.isEmpty() && digit == '1' -> vm.actions.placeVoicemail()
        query.isEmpty() && digit in '2'..'9' -> {
            val dialed = vm.dialSpeedDial(digit.digitToInt())
            if (!dialed) onAssignSpeedDial(digit.digitToInt())
        }
        /*
         * 2.10.9: у остальных удержание — обычная цифра. Раньше «1»–«9»
         * при начатом номере не вводили ничего: кто нажимает медленно,
         * терял цифры (письмо пользователя: «не с первого раза
         * распознаёт нажатия»).
         */
        else -> vm.onQueryChange(query + digit)
    }
}

/** Запас под круглой кнопкой псевдозвонка: 40 dp кнопки и 16 dp поля. */
internal val FAB_CLEARANCE = 64.dp
