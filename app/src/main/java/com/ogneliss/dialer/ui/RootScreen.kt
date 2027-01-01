package com.ogneliss.dialer.ui

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.windowInsetsEndWidth
import androidx.compose.foundation.layout.isImeVisible
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.components.CardsBlurState
import com.ogneliss.dialer.ui.components.LocalCardsBlur
import com.ogneliss.dialer.ui.components.LocalTouchAnchor
import com.ogneliss.dialer.ui.components.trackTouch
import com.ogneliss.dialer.ui.components.rememberTouchAnchor
import com.ogneliss.dialer.ui.components.blurBehindCards
import com.ogneliss.dialer.ui.components.SimChoiceOverlay
import androidx.compose.material3.MaterialTheme
import com.ogneliss.dialer.ui.theme.LocalNavBarStrip
import com.ogneliss.dialer.ui.theme.NavBarStripState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.ogneliss.dialer.ui.components.OwnNumberDialog
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.ogneliss.dialer.ui.adaptive.LocalNavigationRailShown
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.adaptive.LayoutMode
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.screens.SettingReveal
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.theme.Appearance
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.settings.SettingsRegistry
import com.ogneliss.dialer.ui.settings.SettingEntry
import com.ogneliss.dialer.ui.help.FaqLink
import com.ogneliss.dialer.ui.navigation.RootRoutes
import com.ogneliss.dialer.ui.navigation.sectionRoutes
import com.ogneliss.dialer.ui.navigation.settingsRoutes
import com.ogneliss.dialer.ui.navigation.toolRoutes
import androidx.navigation.NavHostController
import com.ogneliss.dialer.ui.conversation.ConversationRequest

/**
 * КОРНЕВОЙ ЭКРАН ПРИЛОЖЕНИЯ.
 *
 * Держит навигацию между всеми экранами и то, что должно быть видно
 * поверх любого из них: баннер «назначьте телефоном по умолчанию»
 * и экран заметки после звонка.
 *
 * ── Почему настройки оформления задаются здесь ─────────────────────────────
 * Размер кнопок, показ фото и отклик клавиш нужны глубоко вложенным
 * компонентам. Пробрасывать их параметрами через всю иерархию означало бы
 * протащить пять аргументов до строки журнала и забыть один из них
 * в новом компоненте — именно так эти настройки и оказались нерабочими
 * до v22.0. CompositionLocal решает это в одном месте.
 *
 * ── Почему экран после звонка вне NavHost ──────────────────────────────────
 * Разговор мог закончиться, пока пользователь был в настройках.
 * Показывать заметку только на главном экране значило бы терять её
 * в половине случаев.
 *
 * ── Что где (2.9.16, техдолг, этап 3: была одна функция на 1400 строк) ─────
 * Маршруты — ui/navigation: SectionRoutes (разделы, карточка, переписка),
 * SettingsRoutes, ToolRoutes; что им нужно от корня — RootRoutes. Полосы
 * сверху и боковая полоса — RootChrome.kt. Возвращение в приложение, запросы
 * снаружи, окно после звонка, потоки событий — RootEffects.kt. Раздел
 * настроек и действия пунктов — SettingsCategoryHost.kt; «список +
 * подробности» на планшете — ListDetailHost.kt. Здесь — то, что держит всё
 * вместе: CompositionLocal, отступы, выбор SIM, NavHost, поле сообщений.
 */
@Composable
fun RootScreen(
    /** Разрешения только что выданы: нужно переподписаться на провайдеры. */
    permissionsJustGranted: Boolean = false,
    onPermissionsHandled: () -> Unit = {},
    isDefaultDialer: Boolean,
    /**
     * Запрос роли телефона.
     *
     * Возвращает false, если оболочка заблокировала системное окно —
     * тогда мастер показывает объяснение и путь в настройки.
     */
    onRequestDefault: () -> Boolean,
    onOpenSystemSettings: () -> Unit = {},
    prefilledNumber: String?,
    /** Счётчик намерений: см. MainDialerScreen.prefillToken. */
    prefillToken: Int = 0,
    /** Открыть клавиатуру: запрос с экрана вызова, «Добавить вызов». */
    openDialpad: Boolean = false,
    /**
     * Открыть карточку этого номера сразу при запуске.
     *
     * Приходит из уведомления напоминания: человек вернулся
     * к отложенному разговору, и ему нужна история общения,
     * а не пустой набор.
     */
    openCardForNumber: String? = null,
    /** Открыть списки блокировки сразу после запуска: из уведомления. */
    openBlockLists: Boolean = false,
    /** Открыть переписку (2.0.0): «Написать», ссылка sms:, уведомление. */
    openConversation: ConversationRequest? = null,
    /** Открыть раздел (2.1.0): касание по значку «SMS» или «Контакты» на главном экране. */
    openSectionRoute: String? = null,
    /** Файл .vcf из проводника или «Поделиться» (2.11.11) — экран импорта; null — нет. */
    importContacts: android.net.Uri? = null,
    /** Экран импорта открыт — намерение больше не нужно. */
    onImportContactsHandled: () -> Unit = {},
    /**
     * Навигация (2.9.16, техдолг, этап 3): приложение не передаёт — своя, как была.
     * Передаёт тест RootScreenGalleryTest: обходит все маршруты настоящего NavHost
     * и снимает их до и после разбиения RootScreen.
     */
    navController: NavHostController = rememberNavController()
) {
    val nav = navController

    /*
     * ПЕРЕХОД МЕЖДУ РАЗДЕЛАМИ (1.6.0, вариант «Б»).
     *
     * Журнал, контакты, заметки, напоминания — соседи, а не экраны друг
     * в друге: экраны не громоздятся при переключении туда-обратно. До 2.9.9
     * под любым из них в стеке был журнал и «Назад» вело в него; теперь
     * раздел сам — основание (разбор ниже). Так же ведёт боковая
     * полоса планшета; на телефоне — переключатель на панели и список
     * разделов по долгому нажатию на него.
     */
    // Разделы и «Назад» (2.9.9): раздел — основание стека, разбор в SectionNavigator
    val rootSectionState = rememberSaveable { mutableStateOf(MainSection.JOURNAL.name) }
    val sectionVisits = rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val sectionEntries = rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val sections = remember(nav) { SectionNavigator(nav, rootSectionState, sectionVisits, sectionEntries) }
    val openSection: (MainSection) -> Unit = { section -> sections.open(section) }

    val vm: DialerViewModel = hiltViewModel()

    /*
     * НОМЕР И ВИЗИТКА ИЗ SMS (2.11.2, MessageLinkParts): касание номера в пузыре — шторка
     * «Позвонить, Написать, Создать контакт, Копировать»; «Сохранить» у визитки — свой
     * редактор с её полями (VCardHandoff). Обработчик — у корня: пузыри есть в переписке,
     * беседе и группе, а звонок, переход и редактор — здесь.
     */
    var linkPhone by rememberSaveable { mutableStateOf<String?>(null) }
    val messageLinks = remember(nav) {
        com.ogneliss.dialer.ui.conversation.MessageLinkHandler(
            openPhone = { linkPhone = it },
            saveContact = { card ->
                com.ogneliss.dialer.sms.VCardHandoff.offer(card)
                nav.navigate(
                    com.ogneliss.dialer.ui.navigation.contactEditRoute(
                        number = card.phones.firstOrNull()?.value.orEmpty(),
                        name = card.displayName
                    )
                )
            }
        )
    }

    // Экран после звонка показывается поверх ЛЮБОГО экрана приложения:
    // пользователь мог уйти в настройки, пока шёл разговор
    LaunchedEffect(permissionsJustGranted) {
        if (permissionsJustGranted) {
            vm.onPermissionsChanged()
            onPermissionsHandled()
        }
    }

    // Возвращение в приложение: свежие данные, беда приёма SMS, роль SMS (rememberForegroundState)
    val foreground = rememberForegroundState(vm)

    /*
     * Пересоздание после смены языка.
     *
     * setApplicationLocales меняет конфигурацию, но композиция читает
     * строки один раз при первой отрисовке. Без пересоздания интерфейс
     * остаётся на прежнем языке до перезапуска приложения — именно это
     * и наблюдалось.
     */
    val localeChanged by vm.localeChanged.collectAsStateWithLifecycle()
    /*
     * Контекст нужен и сам по себе: документы открываются в браузере,
     * а для этого требуется startActivity. Приводить его к Activity
     * для этого незачем — хватает обычного контекста.
     */
    val context = LocalContext.current

    /** Поле коротких сообщений: одно на всё приложение. */
    val appSnackbar = remember { SnackbarHostState() }

    /*
     * Диалог своего номера.
     *
     * Открывается из настроек. В меню журнала тот же номер открывает
     * карточку — там это действие, здесь настройка.
     */
    val ownNumberOpenState = remember { mutableStateOf(false) }
    var ownNumberOpen by ownNumberOpenState
    val ownNumber by vm.ownNumber.collectAsStateWithLifecycle()

    /*
     * Настройка, найденная поиском, — для раздела, который откроется
     * (1.5.8): если она под «Дополнительно», раздел раскроет группу.
     * Разбор у SettingReveal. Одна на телефон и планшет: поиск и раздел —
     * разные экраны навигации, а на планшете — соседние панели.
     */
    val settingsRevealState = remember { mutableStateOf<SettingReveal?>(null) }
    var settingsReveal by settingsRevealState

    // «Вопросы и ответы» (1.6.0): кнопка под ответом — то же, что пункт настроек (handleFaqLink)
    val openFaq: (String?) -> Unit = { question ->
        nav.navigate(if (question == null) "faq" else "faq?q=$question")
    }
    val revealSetting: (SettingEntry) -> Unit = { entry ->
        settingsReveal = SettingReveal(entry.id)
        // 2.8.6: дополнительный пункт — в «Расширенных настройках»
        nav.navigate(SettingsRegistry.screenOf(entry).route)
    }
    val revealSettingById: (String) -> Unit = remember(revealSetting) {
        { id -> SettingsRegistry.byId(id)?.let(revealSetting) }
    }
    val openFaqLink: (FaqLink) -> Unit = { link ->
        handleFaqLink(link, context, nav, vm, onRequestDefault, onOwnNumber = { ownNumberOpen = true }, revealSetting = revealSetting)
    }

    if (ownNumberOpen) {
        OwnNumberDialog(
            current = ownNumber,
            onDetect = { vm.detectOwnNumber() },
            onSave = { vm.setOwnNumber(it) },
            onDismiss = { ownNumberOpen = false }
        )
    }
    val activity = context as? android.app.Activity
    LaunchedEffect(localeChanged) {
        if (localeChanged) {
            vm.onLocaleChangeHandled()
            activity?.recreate()
        }
    }

    // Уведомления, значки разделов, «Написать» — открыть нужное (ExternalRequestEffects)
    ExternalRequestEffects(
        nav, vm, sections, openBlockLists, openSectionRoute, prefillToken, openCardForNumber, openConversation,
        prefilledNumber = prefilledNumber, openDialpad = openDialpad
    )

    // Файл .vcf извне (2.11.11): экран импорта поверх того, что открыто; «Назад» — туда же
    LaunchedEffect(importContacts) {
        importContacts?.let { uri ->
            nav.navigate(com.ogneliss.dialer.ui.navigation.contactImportRoute(uri))
            onImportContactsHandled()
        }
    }

    // Окно после звонка — поверх любого экрана (PostCallHost)
    PostCallHost(vm, prefillToken, prefilledNumber, openConversation, openCardForNumber)

    // Шторка номера из SMS (2.11.2): разбор у messageLinks выше
    linkPhone?.let { number ->
        val contact = remember(number) {
            com.ogneliss.dialer.ui.conversation.contactIn(
                com.ogneliss.dialer.ui.conversation.contactIndex(vm.state.value.contacts), number
            )
        }
        com.ogneliss.dialer.ui.conversation.PhoneLinkSheet(
            number = number,
            contactName = contact?.displayName,
            onCall = { vm.call(number) },
            onWrite = {
                nav.navigate(com.ogneliss.dialer.ui.conversation.ConversationRequest(number, body = null, subId = null).route())
            },
            onCreateContact = { vm.createContact(number, null) },
            onAttachToContact = { vm.addNumberToExistingContact(number) },
            onDismiss = { linkPhone = null }
        )
    }

    /*
     * Здесь было окно «Удалить из журнала?» для удаления свайпом.
     * 2.1.0: свайп удаляет сразу, с «Отменить» (правило автора 07.11.2026:
     * не спрашивать там, где есть отмена) — разбор в handleSwipe.
     */

    // Настройки оформления задаются один раз в корне: компоненты берут
    // их сами. Раньше эти переключатели сохранялись, но ни на что
    // не влияли — их некуда было передать
    val settingsState = vm.settingsState.collectAsStateWithLifecycle()
    val settings by settingsState
    val appearance = remember(settings) {
        Appearance(
            largeButtons = settings[SwitchSetting.LARGE_BUTTONS],
            showPhoto = settings[SwitchSetting.SHOW_PHOTO],
            haptic = settings[SwitchSetting.HAPTIC],
            keyTones = settings[SwitchSetting.KEY_TONES],
            buttonLabels = settings[SwitchSetting.BUTTON_LABELS],
            listDensity = settings.listDensity,
            coloredCallArrows = settings[SwitchSetting.COLORED_CALL_ARROWS],
            callLogDuration = settings[SwitchSetting.CALL_LOG_DURATION],
            callLogNumber = settings[SwitchSetting.CALL_LOG_NUMBER],
            dialKeyScale = settings.dialpadHeight,
            nameScale = settings.listNameScale,
            photoScale = settings.listPhotoScale,
            favouriteScale = settings.favouritePhotoScale,
            twoLineNames = settings[SwitchSetting.LIST_NAME_TWO_LINES],
            dialpadLatin = settings[SwitchSetting.DIALPAD_LATIN]
        )
    }
    // 2.9.36: «Сколько прошло с вызова» — часы с шагом в минуту, только когда настройка включена
    val callAgeNow = com.ogneliss.dialer.ui.components.rememberCallAgeNow(settings[SwitchSetting.CALL_LOG_AGE])

    // 2.8.0: картинки вместо фото (AvatarPictures) — для всех списков и карточек
    val avatarPictures = remember(settings.avatarNoPhoto, settings.avatarUnknown, settings.avatarScope) {
        com.ogneliss.dialer.ui.components.AvatarPictures.of(
            context.applicationContext, settings.avatarNoPhoto, settings.avatarUnknown, settings.avatarScope
        )
    }
    // Места нижней панели (2.9.2): конструктор или порядок по роли SMS — разбор в PanelSlots
    val panelSlots = remember(settings.panelSlots, foreground.smsDefault) {
        com.ogneliss.dialer.settings.PanelSlots.resolve(settings.panelSlots, foreground.smsDefault)
    }
    CompositionLocalProvider(
        LocalAppearance provides appearance,
        // 2.11.10: свои цвета SIM-карт — пометки и кнопки вызова и SMS (SimColors)
        com.ogneliss.dialer.ui.theme.LocalSimFills provides settings.simFills,
        com.ogneliss.dialer.ui.components.LocalCallAgeNow provides callAgeNow,
        com.ogneliss.dialer.ui.components.LocalAvatarPictures provides avatarPictures,
        com.ogneliss.dialer.ui.components.LocalPanelSlots provides panelSlots,
        // «Настроить инструменты» в меню любого раздела (2.9.3, MenuTool)
        com.ogneliss.dialer.ui.screens.LocalOpenMenuTools provides { nav.navigate("menu_tools") },
        // Пункт настроек из меню раздела (2.10.3: «Значки «SMS» и «Контакты»», OverflowMenu)
        com.ogneliss.dialer.ui.screens.LocalRevealSetting provides revealSettingById
    ) {
    /*
     * ОТСТУПЫ ПОД СИСТЕМНЫЕ ПАНЕЛИ.
     *
     * Приложение работает в режиме edge-to-edge: система больше не рисует
     * подложку под строкой состояния и кнопками навигации, и содержимое
     * уезжает под них. Верхние чипы прятались под часами, нижняя кнопка
     * вызова — под кнопками навигации.
     *
     * safeDrawing учитывает всё сразу: строку состояния, навигацию,
     * вырез камеры и жестовую зону. Отдельные statusBars/navigationBars
     * покрыли бы не все случаи — например, вырез в ландшафте.
     *
     * ── Верх — каждому экрану свой (1.5.8, обзор интерфейса, У3) ───────────
     * Корень отступал и сверху, и под строкой состояния всегда была полоса
     * фона — фото в карточке контакта начиналось под ней. Теперь корень
     * отступает по бокам и снизу, а верхний отступ берёт сам экран: его
     * Scaffold и TopAppBar учитывают строку состояния (contentWindowInsets,
     * TopAppBarDefaults.windowInsets), и фон экрана уходит под строку
     * состояния. Карточка контакта кладёт туда фото.
     *
     * Кто ещё стоит сверху, отступает сам: баннер «сделать основным»
     * (и тогда экраны под ним отступа сверху не получают — он учтён),
     * журнал с карточкой рядом на планшете (ListDetailHost) — как раньше.
     * Окна согласия и мастера разрешений рисуются не здесь (MainActivity).
     */
    // Полоса под системной навигацией — цвета нижней панели (1.5.1):
    // разбор в ui/theme/NavBarStrip.kt
    val navBarStrip = remember { NavBarStripState() }
    // Высота нижней панели экрана: над ней встаёт сообщение «Отменить» (BottomPanelInset.kt)
    val bottomPanel = remember { com.ogneliss.dialer.ui.theme.BottomPanelInset() }
    val navBarStripColor by animateColorAsState(
        when {
            navBarStrip.panels > 0 -> PanelColors.panel()
            navBarStrip.tinted > 0 -> com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor(com.ogneliss.dialer.ui.theme.PageTone.TINTED)
            else -> MaterialTheme.colorScheme.background
        },
        animationSpec = tween(Motion.NORMAL_MS),
        label = "navBarStrip"
    )
    /*
     * ВЫБОР SIM — ОДИН ХОЗЯИН НА ВСЁ ПРИЛОЖЕНИЕ (1.8.0).
     *
     * Долгое нажатие на любую кнопку звонка или SMS (журнал, контакты,
     * карточка, карточки действий, заметки, напоминания) зовёт
     * vm.chooseSim; карточки выбора показываются здесь, у места нажатия.
     * Место — последнее касание в окне приложения: долгое нажатие — это
     * касание, которое не отпустили (TouchAnchor). Экран под карточками
     * размывается, как под действиями по долгому нажатию.
     */
    val simRequest by vm.simRequest.collectAsStateWithLifecycle()
    val numberRequest by vm.numberRequest.collectAsStateWithLifecycle()
    val rootAnchor = rememberTouchAnchor()
    // Любое окно карточек (действия, SIM, номер, напоминание, заметка) размывает весь экран
    val cardsBlur = remember { CardsBlurState() }
    // 2.1.0: звонить и писать сейчас можно? Нельзя — кнопки серые (CallAvailability)
    val callAvailability = com.ogneliss.dialer.util.rememberCallAvailability()
    CompositionLocalProvider(
        LocalNavBarStrip provides navBarStrip,
        com.ogneliss.dialer.ui.theme.LocalBottomPanelInset provides bottomPanel,
        LocalTouchAnchor provides rootAnchor,
        LocalCardsBlur provides cardsBlur,
        com.ogneliss.dialer.util.LocalCallAvailability provides callAvailability
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .trackTouch(rootAnchor)
            .blurBehindCards(cardsBlur.open > 0)
    ) {
    numberRequest?.let { request ->
        com.ogneliss.dialer.ui.components.NumberPickerSheet(
            title = request.title,
            numbers = request.numbers,
            sims = request.sims,
            onCall = { number, sim -> vm.call(number, sim?.slotIndex ?: request.slot) },
            onSms = { number, sim -> if (sim != null) vm.openSmsFromSim(number, sim) else vm.openSms(number) },
            onDismiss = { vm.dismissNumberRequest() }
        )
    }
    simRequest?.let { request ->
        SimChoiceOverlay(
            request = request,
            anchorY = rootAnchor.screenY,
            onDismiss = { vm.dismissSimRequest() }
        )
    }
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.navigationBars)
            .background(navBarStripColor)
    )
    // То же справа, за колонкой разделов: под вырезом и кнопками лёжа оставалась белая полоса (2.11.14)
    val sideRailVisible = remember { mutableStateOf(false) }
    if (sideRailVisible.value) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .windowInsetsEndWidth(WindowInsets.safeDrawing)
                .background(com.ogneliss.dialer.ui.theme.PanelColors.panel())
        )
    }
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            )
    ) {
        // Полосы сверху: вызов, роль, экран вызова, SMS (rootTopStrips)
        val topStripShown = rootTopStrips(nav, isDefaultDialer, onRequestDefault, onOpenSystemSettings, foreground.smsProblem)

        // Разрешение по «Позвонить», редактор контакта, сообщения (RootEventEffects)
        RootEventEffects(vm, nav, appSnackbar)

        /*
         * ══════════════════════════════════════════════════════════════════
         * БОКОВАЯ НАВИГАЦИЯ НА ШИРОКОМ ОКНЕ
         * ══════════════════════════════════════════════════════════════════
         * Этап 5 плана ADAPTIVE_PLAN.md. На планшете и раскладушке лёжа
         * до нижней кромки экрана палец тянется неудобно, а по бокам места
         * в избытке — Material советует для широких окон боковую полосу
         * навигации вместо нижней.
         *
         * Четыре главных экрана — журнал, контакты, заметки, напоминания —
         * всегда под рукой слева, одним касанием, без перелистывания.
         *
         * ⚠️ Первая версия: нижние панели экранов остаются на месте —
         * в них клавиатура набора, поиск и фильтры. Кнопки «Контакты»
         * и «Напоминания» на панели журнала на широком окне дублируют
         * полосу; убрать их — следующим шагом, когда полоса проверена
         * на устройстве.
         */
        val railLayout = LocalWindowLayout.current
        /*
         * 2.9.31 (этап 7, обзор окон Б2): на широких окнах навигация одна — колонка разделов справа
         * (ниже). Было: на планшете полоса слева и нижняя панель «Набор / Меню» сразу; на раскладушке
         * 600–839 dp — ни полосы, ни колонки. AppNavigationRail оставлен для проб, но не показывается.
         */
        val showRail = false
        val backStack by nav.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route.orEmpty()
        /*
         * РАЗДЕЛЫ СПРАВА (2.9.3, проба; разбор в SideSectionRail). Телефон в портрете
         * и раскладушка — у планшета полоса слева, лёжа — колонка кнопок журнала.
         * Колонка — только в разделах-списках; состояние (действия раздела) — одно
         * на всё приложение, разделы передают в него центральную кнопку и «Меню».
         */
        /*
         * 2.9.31 (этап 7, обзор окон Б1, Б2; автор: «про настройку нижней панели справа не забудь,
         * она пользуется популярностью»): телефон стоя — по настройке «Разделы справа», как было;
         * телефон лёжа, раскладушка и планшет — колонка всегда. Было лёжа: у журнала старая колонка
         * кнопок (ActionRail), у контактов и заметок — нижняя панель и поиск, списку оставалась
         * узкая полоса.
         */
        /*
         * 2.11.0 (автор: «уберём вариант оформления с боковым расположением панели»): телефон
         * стоя — всегда нижняя панель, выбора «Разделы справа» больше нет. Колонка — только
         * на широких окнах, как с 2.9.31.
         */
        val sideMode = railLayout.mode != LayoutMode.PHONE
        val sideRailState = remember { com.ogneliss.dialer.ui.components.SideRailState() }
        val currentSection: MainSection? = when {
            // Первый кадр: маршрута ещё нет, раздел уже известен (2.11.14) — иначе при запуске
            // и каждом повороте колонка выезжала анимацией и сдвигала список
            backStack == null -> sections.rootSection
            currentRoute.startsWith(MainSection.CONTACTS.route) ->
                MainSection.CONTACTS.takeIf { backStack?.arguments?.getString("pick").isNullOrEmpty() }
            else -> MainSection.entries.firstOrNull { it.route == currentRoute }
        }

        // Телефон лёжа с открытой клавиатурой ввода: высоты и так нет — без колонки (2.11.14)
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        val typingShort = railLayout.isShort && WindowInsets.isImeVisible
        val sideRailShown = sideMode && currentSection != null && !typingShort
        androidx.compose.runtime.SideEffect { sideRailVisible.value = sideRailShown }

        CompositionLocalProvider(
            LocalNavigationRailShown provides showRail,
            com.ogneliss.dialer.ui.conversation.LocalMessageLinkHandler provides messageLinks,
            LocalTopStripShown provides topStripShown,
            com.ogneliss.dialer.ui.components.LocalSectionVisit provides sections.visit,
            com.ogneliss.dialer.ui.components.LocalSectionEntry provides sections.entry,
            com.ogneliss.dialer.ui.components.LocalSideRail provides (if (sideMode) sideRailState else null)
        ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Баннер сверху уже отступил под строку состояния —
                // экранам под ним этот отступ не нужен (1.5.8)
                .then(
                    if (topStripShown) {
                        Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    } else {
                        Modifier
                    }
                )
        ) {
            if (showRail) {
                AppNavigationRail(
                    currentRoute = currentRoute,
                    // Один экран каждого вида в стеке: касание по «Контактам»
                    // из заметок не громоздит экраны друг на друга, а переключает
                    // (разбор у openSection)
                    onNavigate = { route ->
                        MainSection.entries.firstOrNull { it.route == route }?.let(openSection)
                    }
                )
            }

            NavHost(
                nav,
                startDestination = "dialer",
                modifier = Modifier.weight(1f).fillMaxHeight(),
                // Переходы построены на смещении и прозрачности — система
                // умеет анимировать их в обратную сторону, что нужно
                // для предпросмотра возврата на Android 14+
                enterTransition = Motion.enterForward,
                exitTransition = Motion.exitForward,
                popEnterTransition = Motion.enterBackward,
                popExitTransition = Motion.exitBackward
            ) {
                // Маршруты — графами в ui/navigation (2.9.16, техдолг, этап 3)
                val routes = RootRoutes(
                    vm, nav, context, openSection, settingsState, ownNumberOpenState, settingsRevealState,
                    openFaq, openFaqLink, panelSlots, isDefaultDialer, onRequestDefault, onOpenSystemSettings,
                    prefilledNumber, prefillToken, openDialpad
                )
                sectionRoutes(routes)
                settingsRoutes(routes)
                toolRoutes(routes)
            }
            // Колонка разделов справа (2.9.3, проба): появляется и уходит сдвигом от края
            androidx.compose.animation.AnimatedVisibility(
                visible = sideRailShown,
                enter = androidx.compose.animation.expandHorizontally(expandFrom = Alignment.Start),
                exit = androidx.compose.animation.shrinkHorizontally(shrinkTowards = Alignment.Start)
            ) {
                com.ogneliss.dialer.ui.components.SideSectionRail(
                    state = sideRailState,
                    // 2.9.9: свой порядок и показ — «Колонка справа» (RailItem)
                    items = com.ogneliss.dialer.ui.screens.RailItem.visible(settings.railItems),
                    current = currentSection,
                    onOpenSection = openSection
                )
            }
        }
        }
    }

        /*
         * Поле сообщений поверх всего.
         *
         * Оно должно быть видно на любом экране, включая карточку
         * и настройки, где своего Scaffold с полем нет. Поэтому стоит
         * не внутри навигации, а поверх неё.
         *
         * Отступ снизу — от навигации и клавиатуры и ещё на высоту нижней панели
         * экрана (2.11.14): было только от навигации, и «Отменить» закрывало кнопки
         * карточки и разделов, а с открытой клавиатурой пряталось под ней.
         */
        val panelHeight = with(androidx.compose.ui.platform.LocalDensity.current) { bottomPanel.px.toDp() }
        SnackbarHost(
            appSnackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                // Справа — колонка разделов: «Отменить» закрывало кнопку действия (2.11.14)
                .padding(
                    bottom = panelHeight,
                    end = if (sideRailVisible.value) com.ogneliss.dialer.ui.components.sideRailWidth() else 0.dp
                )
        ) { data ->
            // С кнопкой — кольцо с секундами до конца (1.5.8): разбор в CountdownSnackbar
            com.ogneliss.dialer.ui.components.CountdownSnackbar(data)
        }
    }
    } // LocalNavBarStrip
}
}
