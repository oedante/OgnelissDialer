package com.ogneliss.dialer.call

/*
 * ЭКРАН ВЫЗОВА — СОСТАВНАЯ ФУНКЦИЯ (2.9.19, техдолг, этап 5: вынесена из InCallActivity.kt,
 * было 3056 строк в одном файле). Окно и подписки — InCallActivity; плашка состояния —
 * InCallStatus.kt; плитки и кнопки — InCallControls.kt; шторка ответа, заметка и тоновый
 * набор — InCallPanels.kt; имя, номер и портрет — InCallCaller.kt; вторая линия
 * и конференция — InCallSecondLine.kt.
 */

import androidx.compose.runtime.CompositionLocalProvider
import com.ogneliss.dialer.R
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.ui.theme.Space
import android.telecom.Call
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import androidx.compose.ui.platform.LocalDensity
import com.ogneliss.dialer.ui.adaptive.FoldPosture
import com.ogneliss.dialer.settings.CarrierInfoMode
import com.ogneliss.dialer.settings.CallPhotoStyle
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Экран активного вызова.
 *
 * В ландшафте информация об абоненте и кнопки управления встают рядом:
 * вертикально они не помещаются, и кнопка «Завершить» уезжает за экран —
 * это ровно та жалоба «не могу завершить звонок», что встречается
 * в отзывах на сторонние диалеры.
 */
@Composable
internal fun InCallScreen(
    numberingPlan: com.ogneliss.dialer.data.NumberingPlan,
    /** Настройка «Оператор и регион»: та же, что в журнале. */
    carrierInfo: CarrierInfoMode,
    /** Слот SIM вызова и её название (2.1.3); null — карта одна или ещё не выбрана. */
    simSlot: Int? = null,
    simName: String? = null,
    call: Call?,
    secondary: Call?,
    /**
     * Счётчик событий телефонии.
     *
     * Call — изменяемый объект из системного API: его состояние меняется
     * внутри, а Compose таких изменений не видит и перерисовку не назначит.
     * Счётчик растёт на каждое событие и служит признаком «данные вызова
     * могли измениться, перечитай их».
     *
     * Раньше он использовался как key() снаружи — и вместо перечитывания
     * экран пересобирался с нуля, теряя портрет и текст заметки.
     */
    revision: Int,
    audioState: CallAudio?,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository,
    /** Область приложения: переживает закрытие экрана вызова. */
    appScope: kotlinx.coroutines.CoroutineScope,
    notesRepo: com.ogneliss.dialer.data.NotesRepository,
    spamMarksRepo: com.ogneliss.dialer.data.SpamMarksRepository,
    /** У сохранённого контакта — тип номера вместо номера. */
    hideContactNumber: Boolean = false,
    /** Живой фон за экраном (CallAmbientBackground.kt); без фото на весь экран. */
    ambientBackground: Boolean = false,
    /** Кнопки без панели и на ровном фоне (1.6.2): всё, кроме высокого контраста. */
    bareControls: Boolean = false,
    /** Отметки своего фона вызова (2.7.4, CallBackgrounds): входящие и исходящие; 0 — нет. */
    incomingBgMark: Long = 0L,
    outgoingBgMark: Long = 0L,
    /** Фото звонящего: круг, квадрат или на весь экран; null — ещё не прочитано. */
    photoStyle: CallPhotoStyle? = CallPhotoStyle.CIRCLE,
    /** Настройка «Размер фото» — крупный (1.5.7). */
    largePortrait: Boolean = false,
    /** Настройка «Ответ на вызов» — сдвигом (1.5.8): разбор в SlideToAnswer. */
    slideToAnswer: Boolean = false,
    /** Ответ свайпом вверх и вниз (2.8.5, VerticalSwipeToAnswer); лёжа — сдвиг вбок. */
    verticalAnswer: Boolean = false,
    /** Настройка «Ответить» слева (2.1.1): кнопки и сдвиг — зеркально. */
    swapAnswer: Boolean = false,
    /** Настройка «Как показывать имя» — «Фамилия Имя» (1.6.2). */
    familyFirst: Boolean = false,
    /** Сеанс автодозвона (1.8.0): между попытками вместо кнопок вызова — его кнопки. */
    redial: AutoRedial.Session? = null,
    /** Памятка о мошенниках (1.8.0): разбор в ScamMemo.kt. */
    scamMemo: Boolean = true,
    onManualAudioChange: () -> Unit = {}
) {
    // Сдвиг вместо кнопок ответа — если выбран и не включён TalkBack
    val slideAnswer = useSlideToAnswer(slideToAnswer)
    // Мало места по высоте — раскладка в две колонки. Порог прежний
    // (480 dp), но теперь один на всё приложение: разбор в WindowLayout
    val landscape = LocalWindowLayout.current.isShort
    // Состояние панелей локальное для экрана: при повороте оно должно
    // сбрасываться. Открытая DTMF-панель после поворота перекрыла бы
    // кнопку завершения вызова в ландшафте
    /*
     * ПАНЕЛИ И ВВОД — ОДНОЙ ЛИНИИ (2.12.4, ревью 06). Было: открытые клавиши, набранные цифры
     * и поле заметки жили на экране — переключили линию, и цифры, введённые банку, стояли
     * в наборе для Анны. Стало: сменилась линия — клавиши и заметка закрыты, цифр нет.
     * Вызов на миг приходит пустым (ответ, конец разговора) — линия та же.
     */
    val lastLine = remember { longArrayOf(CallManager.NO_CALL) }
    if (call != null) lastLine[0] = CallManager.idOf(call)
    val line = lastLine[0]
    var showDialpad by remember(line) { mutableStateOf(false) }
    // Кому отвечаем сообщением (CallManager.idOf): шторка — для этого вызова, а не «для звонящего»
    var replyTo by remember { mutableLongStateOf(CallManager.NO_CALL) }
    var showNote by remember(line) { mutableStateOf(false) }
    /*
     * «Назад» сперва закрывает панель тонального набора и заметку (2.9.26, обзор порядка «Назад»,
     * этап 6): они рисуются внутри экрана, а не окнами, и без обработчика «Назад» прятало весь
     * экран вызова вместо панели. Шторки (быстрый ответ, выбор SIM) — окна, они закрываются сами.
     */
    androidx.activity.compose.BackHandler(enabled = showDialpad || showNote) {
        showDialpad = false
        showNote = false
    }
    val context = LocalContext.current
    var dtmfBuffer by remember(line) { mutableStateOf("") }
    /*
     * Состояние перечитывается по revision.
     *
     * call.state — обычное поле изменяемого объекта, а не состояние
     * Compose: подписаться на него нельзя. Ключ revision заставляет
     * перечитать значение после каждого события телефонии.
     */
    // Через CallDetailsCompat.state (2.9.27): Call.getState() устарел в API 31, выбор версии — там
    val state = remember(revision, call) { call?.let { CallDetailsCompat.state(it) } ?: Call.STATE_DISCONNECTED }
    /*
     * Между попытками автодозвона (1.8.0) вызова нет, а сеанс есть: экран
     * остаётся тем же — портрет и имя на месте, — а вместо «Вызов завершён»
     * и «Завершить» — состояние и кнопки автодозвона. Разбор — RedialPanel.kt.
     */
    val redialSession = redial?.takeIf { call == null }
    // Идёт попытка автодозвона — под плашкой «попытка 2 из 5»
    val redialAttempt = redial?.takeIf { call != null && it.phase == RedialPolicy.Phase.CALLING }
    /*
     * Кто на линии: номер и имя (держатся в пределах линии), портрет, подписи,
     * метки и заметка — rememberInCallCaller (2.9.19, техдолг, этап 5: вынесено
     * отсюда, InCallCallerState.kt). Имена переменных ниже — прежние.
     */
    // Заметка и добавочный — только на отпертом телефоне (2.12.4, CallPrivacy)
    val locked = rememberCallLocked()
    val caller = rememberInCallCaller(
        call = call,
        revision = revision,
        numberingPlan = numberingPlan,
        carrierInfo = carrierInfo,
        contactsRepo = contactsRepo,
        notesRepo = notesRepo,
        spamMarksRepo = spamMarksRepo,
        appScope = appScope,
        hideContactNumber = hideContactNumber,
        familyFirst = familyFirst,
        locked = locked
    )
    val number = caller.number
    val name = caller.name
    val photoUri = caller.photoUri
    val numberLine = caller.numberLine
    val carrierLine = caller.carrierLine
    val callerDisplay = caller.callerDisplay
    val isDangerTagged = caller.isDangerTagged
    val operatorLine = caller.operatorLine
    val noteState = caller.noteState

    /*
     * Заметка на запертом телефоне (2.12.4): поле не видно, но кнопка остаётся — вызов часто
     * принимают, не отпирая телефон. Касание просит отпереть, и поле открывается само.
     * Заперли при открытом поле — оно прячется, введённое сохранено.
     */
    val noteOpen = showNote && !locked
    val toggleNote: () -> Unit = {
        if (locked) CallPrivacy.unlockThen(context) { showNote = true } else showNote = !showNote
    }

    // Памятка о мошенниках (1.8.0): незнакомый номер, разговор дольше двух минут
    val memo = rememberScamMemo(
        enabled = scamMemo,
        active = state == Call.STATE_ACTIVE,
        unknown = name.isNullOrBlank(),
        connectedAt = remember(revision, call) { call?.details?.connectTimeMillis ?: 0L },
        key = number
    )

    // Перестал звонить — шторка закрывается (2.12.4): отвечать некому
    val replyOpen = remember(revision, replyTo) { QuickReply.isAvailable(replyTo) }
    if (replyOpen) {
        QuickReplySheet(
            templates = QuickReply.defaultTemplates(context),
            onSend = { message ->
                QuickReply.rejectWith(replyTo, message)
                replyTo = CallManager.NO_CALL
            },
            onDismiss = { replyTo = CallManager.NO_CALL }
        )
    }

    /*
     * ОТСТУПЫ ОТ СИСТЕМНЫХ ПАНЕЛЕЙ.
     *
     * Экран вызова рисуется во весь экран, включая области под строкой
     * состояния и панелью навигации. Раньше это сходило с рук: система
     * сама держала подложки. С Android 15 она этого не делает, и без
     * safeDrawingPadding кнопка «Завершить» уезжает под панель
     * навигации, а таймер разговора — под часы.
     *
     * Здесь, а не в каждой раскладке: портретная и альбомная ветки
     * рисуются внутри этой Surface, и отступ нужен обеим.
     */
    /*
     * ФОТО ЗВОНЯЩЕГО НА ВЕСЬ ЭКРАН (1.3.4, 04.10.2026, фаза 4; образец —
     * экран вызова Google, скриншот автора 03.10).
     *
     * Было: круглый портрет 132 dp на сплошном фоне. Стало: фото контакта
     * (PHOTO_URI — полноразмерное, не миниатюра) под всем экраном, включая
     * строку состояния, с затемнением сверху для имени и значков; имя
     * и состояние — светлым поверх фото; управление — в нижней панели.
     * Только в обычной портретной раскладке: лёжа и в позе «ноутбук» места
     * по высоте мало, там прежний вид. Нет фото — прежний вид с панелью.
     */
    val windowLayout0 = LocalWindowLayout.current
    val tabletop0 = windowLayout0.posture == FoldPosture.TABLETOP &&
        windowLayout0.hinge?.let { !it.vertical } == true
    /*
     * 1.5.5: фото на весь экран — только если так выбрано в настройках
     * (Настройки → Экран вызова → «Фото на экране вызова»). По умолчанию —
     * портрет в круге, и волны живого фона расходятся от него.
     */
    val photoBackground = photoStyle == CallPhotoStyle.FULL_SCREEN &&
        !landscape && !tabletop0 && !photoUri.isNullOrBlank()
    /*
     * 2.6.0: фото по ширине экрана — сверху, целиком (CallPhotoTop, форум).
     * Лёжа и в позе «ноутбук» места по высоте мало — там квадратный портрет.
     */
    val photoTop = photoStyle == CallPhotoStyle.WIDTH &&
        !landscape && !tabletop0 && !photoUri.isNullOrBlank()
    // Портрет над именем: фото есть, настройка прочитана, и не фон
    val squarePortrait = photoStyle == CallPhotoStyle.SQUARE || photoStyle == CallPhotoStyle.WIDTH
    // Где портрет на экране — от него расходятся волны (CallAmbientBackground)
    var portraitFocus by remember { mutableStateOf<AmbientFocus?>(null) }
    /*
     * Нет фото — волны от имени (1.8.1). Было: от точки на 13 % высоты,
     * где имя стояло до 1.7.0; имя с тех пор ниже, и волны шли от пустого
     * места над ним (снимок автора). Разбор у AmbientFocus.
     */
    var nameFocus by remember { mutableStateOf<AmbientFocus?>(null) }
    val trackName = Modifier.onGloballyPositioned { coords ->
        val bounds = coords.boundsInRoot()
        nameFocus = AmbientFocus(bounds.center, bounds.height / 2f, edge = false)
    }
    val trackPortrait = Modifier.onGloballyPositioned { coords ->
        val bounds = coords.boundsInRoot()
        // У квадрата волна начинается у углов, а не у середины стороны
        val half = bounds.width / 2f
        portraitFocus = AmbientFocus(bounds.center, if (squarePortrait) half * SQUARE_FOCUS else half, round = !squarePortrait)
    }
    /*
     * 2.7.4: свой снимок вместо живого фона и ровной заливки — отдельный
     * для входящих и исходящих. Направление — как вызов пришёл
     * (CallManager.isIncomingCall): снятый входящий остаётся входящим.
     * Пока снимок грузится — прежний фон (rememberCustomCallBackground).
     */
    val customBg = rememberCustomCallBackground(
        if (CallManager.isIncomingCall(call)) CallBackgrounds.Kind.INCOMING else CallBackgrounds.Kind.OUTGOING,
        if (CallManager.isIncomingCall(call)) incomingBgMark else outgoingBgMark
    )
    val bgLayer = CallBackgroundLayer.decide(photoBackground, photoTop, customBg != null, ambientBackground)
    val customLayer = bgLayer == CallBackgroundLayer.CUSTOM
    // Фото нет — буквы (2.12.4, «Малахит»)
    val drawnName = drawnPortraitName(photoUri, caller.name.takeIf { operatorLine == null }, bgLayer == CallBackgroundLayer.AMBIENT)
    val showPortrait = photoStyle != null && (!photoUri.isNullOrBlank() || drawnName != null) && !photoBackground && !photoTop
    // 2.7.6: текст над своим снимком — белый или тёмный по яркости снимка
    val nameOnTop = !landscape && !tabletop0 && callNameOnTop(photoBackground, customLayer, showPortrait, photoTop)
    val customText = if (customLayer) customCallTextColor(customBg, nameOnTop) else null
    // 2.8.1: подписи под кнопками разговора — по яркости низа снимка
    val customControls = if (customLayer) customCallControlsColor(customBg) else null
    // Живой фон — когда нет фото на весь экран: фото само и есть фон.
    // У фото по ширине — тоже нет: волны от квадрата во всю ширину некуда пускать
    val ambient = bgLayer == CallBackgroundLayer.AMBIENT
    // Без панели под кнопками — везде, кроме высокого контраста (1.6.2, разбор
    // у LocalControlsOnAmbient); над своим снимком — тоже; над фото на весь
    // экран — с 2.10.3 (форум: фото должно полностью заменять фон)
    val bare = ambient || customLayer || bareControls
    // Кнопки прямо на фото: светлые, на затемнении (разбор у onPhotoControls)
    val controlsOnPhoto = photoBackground && bare
    // Светлые значки строки состояния — над фото и над снимком с белым текстом;
    // навигации — когда кнопки прямо на фото (2.10.3)
    LightStatusIconsOnPhoto(photoBackground || photoTop || customText == Color.White, navigation = controlsOnPhoto)
    /*
     * Высота фото по ширине (2.6.0, photoTopHeight): ширина экрана, но не
     * больше, чем оставляют имя и кнопки; ширина — всегда экранная (2.10.3).
     * Высоты верхней части и подписей приходят после первого измерения —
     * до него фото нет (один кадр). От высоты верхней части — и затемнение
     * под кнопками над фото на весь экран (CallControlsScrim).
     */
    var topAreaPx by remember { mutableIntStateOf(0) }
    var identityPx by remember { mutableIntStateOf(0) }
    var identityBottom by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val callDensity = LocalDensity.current
    val statusBarPx = WindowInsets.safeDrawing.getTop(callDensity)
    val statusBarTop = with(callDensity) { statusBarPx.toDp() }
    val screenHeight = constraints.maxHeight.toFloat()
    val photoHeight = if (!photoTop) 0.dp else with(callDensity) {
        photoTopHeight(
            screenWidth = maxWidth,
            topArea = topAreaPx.toDp(),
            statusBar = statusBarTop,
            identity = identityPx.toDp(),
            gap = Space.m,
            min = PHOTO_TOP_MIN
        )
    }
    if (photoBackground) CallPhotoBackground(photoUri.orEmpty())
    // Место кнопок — от низа верхней части (topAreaPx); до первого измерения его нет
    if (controlsOnPhoto && topAreaPx > 0) CallControlsScrim(top = statusBarTop + with(callDensity) { topAreaPx.toDp() })
    // Во весь экран, под строкой состояния тоже — как обои
    if (ambient) {
        CallAmbientBackground(
            ambientMoodOf(state),
            focus = { if (showPortrait) portraitFocus else nameFocus },
            // Такт колец — от начала звонка: тогда же Telecom включает вибрацию (2.10.5)
            beatOrigin = CallManager.addedAt(call),
            // Волна — между подписями и кнопками; негде — её нет (2.12.4)
            wave = { CallScreenRules.waveCentre(identityBottom, (statusBarPx + topAreaPx).toFloat(), screenHeight) }
        )
    }
    // Ровный фон без панели — до краёв экрана (1.6.2); под фото по ширине — тоже.
    // Над фото на весь экран — нет: фото и есть фон (2.10.3)
    if (customLayer) customBg?.let { CallCustomBackground(it.image) }
    else if ((bare && !ambient && !photoBackground) || photoTop) PlainCallBackground()
    if (photoTop) CallPhotoTop(photoUri.orEmpty(), photoHeight, statusBarTop)
    // Полоса цвета панели под навигацией — только когда есть панель
    // (разбор у LocalControlsOnAmbient)
    if (!bare) NavBarUnderPanel()
    CompositionLocalProvider(LocalCallControlsText provides customControls) {
    Surface(
        Modifier.fillMaxSize().safeDrawingPadding(),
        color = if (photoBackground || ambient || photoTop || customLayer) Color.Transparent else MaterialTheme.colorScheme.surface,
        contentColor = customControls ?: MaterialTheme.colorScheme.onSurface
    ) {
        /*
         * Кто звонит — фото, имя, оператор, состояние вызова. Общий блок
         * для раскладок «лёжа» и «ноутбук»: раньше жил только внутри
         * альбомной ветки, и вторая раскладка скопировала бы его целиком.
         */
        val identityBlock: @Composable () -> Unit = {
          // Лёжа — тоже по яркости снимка (2.12.4): было — цветом темы, оператор терялся
          OnPhotoColors(photoBackground || customText != null, customText ?: Color.White) {
            CompactCaller(
                showPortrait = showPortrait, photoUri = photoUri, drawnName = drawnName, windowHeightDp = windowLayout0.heightDp,
                largePortrait = largePortrait, squarePortrait = squarePortrait, trackPortrait = trackPortrait,
                callerDisplay = callerDisplay, number = number, carrierLine = carrierLine,
                simSlot = simSlot, simName = simName, numberLine = numberLine, isDangerTagged = isDangerTagged,
                operatorLine = operatorLine, trackName = trackName,
                redialSession = redialSession, state = state, call = call, redialAttempt = redialAttempt,
                secondary = secondary, revision = revision
            )
          }
        }

        /** Главные кнопки: ответить и отклонить, или завершить. */
        /*
         * Кнопки разговора — звук, громкая связь, клавиши, удержание.
         * Один блок на портретную и альбомную раскладки (1.8.1): лёжа их
         * не было вовсе — ни выключить микрофон, ни включить громкую связь.
         */
        // Сменились линии — в ячейках другие команды: касание, нацеленное в прежние, не их (2.12.4)
        val seen = remember { intArrayOf(0) }
        val linesAt = remember(CallManager.idOf(secondary), remember(revision) { CallManager.idOf(CallManager.waiting) }) {
            // Экран только открылся — прежних кнопок не было
            if (seen[0]++ == 0) CallScreenRules.NEVER else android.os.SystemClock.uptimeMillis()
        }
        val controlsBlock: @Composable (CallTiles) -> Unit = { tiles ->
            InCallControlsBlock(
                tiles = tiles, linesAt = linesAt,
                onNote = toggleNote.takeIf { isNotePossible(state) && number.isNotBlank() },
                revision = revision, call = call, secondary = secondary, state = state,
                audioState = audioState, onManualAudioChange = onManualAudioChange,
                onToggleDialpad = { showDialpad = !showDialpad }
            )
        }

        // Кто на экране — словами (2.12.4, ревью 03 и 07): для «Завершить» и вопроса перед разрывом
        val conference = remember(revision, call) { call != null && CallManager.isConference(call) }
        val currentName = when {
            conference -> stringResource(R.string.incall_conference)
            !name.isNullOrBlank() -> name
            number.isNotBlank() -> com.ogneliss.dialer.util.PhoneFormatter.format(number)
            else -> stringResource(R.string.incall_hidden_number)
        }
        val hangupTarget = HangupTarget(currentName.takeIf { secondary != null || conference }, conference)

        // Середина панели — одна на все раскладки (2.9.30, Б6; разбор у CallMiddleBlock)
        val middleBlock: @Composable ColumnScope.(Boolean) -> Unit = { dialpadOpen ->
            CallMiddleBlock(
                revision = revision, call = call, contactsRepo = contactsRepo, state = state,
                redialSession = redialSession, number = number, currentName = currentName, showDialpad = dialpadOpen,
                showNote = noteOpen, onToggleNote = toggleNote,
                onQuickReply = { replyTo = it }, controlsBlock = controlsBlock, noteState = noteState
            )
        }

        /*
         * Клавиши тонового набора — высота по окну (1.8.1).
         *
         * Панель клавиш со своей строкой и отступами — около 360 dp. На
         * телефоне 16 : 9 вместе с кнопками разговора она не помещалась,
         * и «Завершить» уезжала за край. Теперь при открытых клавишах кнопки
         * разговора убраны (как в системном диалере), а клавиши ниже, если
         * места мало, — не ниже 48 dp, удобной для пальца высоты.
         */
        val dtmfKeyHeight = fittedDtmfKeyHeight(
            // «Ноутбуком» клавиши — над сгибом: место там и считаем (2.12.4)
            windowHeightDp = if (tabletop0) windowLayout0.hinge.startDp.toInt() else windowLayout0.heightDp,
            reservedDp = if (landscape || tabletop0) CallScreenRules.DTMF_RESERVED_LANDSCAPE_DP
            else CallScreenRules.DTMF_RESERVED_PORTRAIT_DP
        )
        val dtmfBlock: @Composable () -> Unit = {
            DtmfPanel(
                entered = dtmfBuffer,
                // В строке — то, что ушло в линию: нет вызова — нет и цифры (2.12.4)
                onPress = { digit -> if (CallManager.pressDtmf(line, digit)) dtmfBuffer += digit },
                onRelease = { digit -> CallManager.releaseDtmf(digit) },
                onBackspace = { dtmfBuffer = dtmfBuffer.dropLast(1) },
                onClose = { showDialpad = false },
                keyHeight = dtmfKeyHeight
            )
        }

        val mainButtons: @Composable () -> Unit = {
            CompactCallButtons(
                callId = CallManager.idOf(call), hangupTarget = hangupTarget, memo = memo, redialSession = redialSession, state = state, slideAnswer = slideAnswer,
                verticalAnswer = verticalAnswer, landscape = landscape, swapAnswer = swapAnswer,
                mainTiles = { MainTiles(talking(state, redialSession) && !noteOpen, controlsBlock) }
            )
        }

        /*
         * ══════════════════════════════════════════════════════════════════
         * РАСКЛАДУШКА В ПОЛОЖЕНИИ «НОУТБУК»
         * ══════════════════════════════════════════════════════════════════
         * Полураскрытая раскладушка, сгиб горизонтальный: нижняя половина
         * лежит на столе, верхняя стоит. Так её ставят для громкой связи
         * и видеозвонков — и так же делает системное приложение на Pixel
         * Fold и Galaxy Fold: собеседник — наверху, где его видно,
         * кнопки — внизу, где до них достаёт палец.
         *
         * Граница — по сгибу, а не посередине экрана: у разных моделей
         * сгиб не ровно в центре, и ничего не должно лечь на сам сгиб —
         * там изображение искажено.
         *
         * ⚠️ Проверяется только на раскладушке или эмуляторе Pixel Fold:
         * у телефона сгиба нет, и эта ветка не срабатывает.
         */
        val windowLayout = LocalWindowLayout.current
        val hinge = windowLayout.hinge
        if (windowLayout.posture == FoldPosture.TABLETOP && hinge != null && !hinge.vertical) {
            // Клавиши — на месте имени, как лёжа (2.12.4, ревью 09). Было: нажали «Клавиши» —
            // кнопки разговора пропадали, а самих клавиш не было нигде
            val keysOpen = showDialpad && state != Call.STATE_RINGING && redialSession == null
            TabletopCallLayout(hinge, if (keysOpen) dtmfBlock else identityBlock, { middleBlock(false) }, mainButtons)
            return@Surface
        }

        if (landscape) {
            /*
             * ЛЁЖА — И КНОПКИ РАЗГОВОРА (1.8.1).
             *
             * Было: слева кто звонит, справа только «Завершить» — повернул
             * телефон, и ни выключить микрофон, ни громкую связь, ни клавиш.
             * Теперь справа над главной кнопкой — те же кнопки разговора,
             * а клавиши открываются слева, на месте имени: по высоте лёжа
             * их больше некуда положить. Обе половины прокручиваются, если
             * места меньше, чем нужно; главные кнопки — всегда на виду.
             */
            val inCall = state != Call.STATE_RINGING && redialSession == null
            LandscapeCallLayout(inCall, showDialpad, identityBlock, dtmfBlock, { middleBlock(false) }, mainButtons)
            return@Surface
        }

        /*
         * ОТСТУПЫ ПО МЕРКАМ ОСТАЛЬНОГО ПРИЛОЖЕНИЯ.
         *
         * Было 24 dp по краям и ещё 40 сверху. В журнале и контактах
         * поля 12 dp, и экран вызова рядом с ними выглядел разреженным:
         * между именем и кнопками оставалась пустота в треть экрана,
         * а сами кнопки уезжали к нижнему краю.
         *
         * Теперь 16 по краям (чуть больше журнальных 12: экран пустой,
         * и совсем прижимать к краю нечего) и 24 сверху вместо 40.
         */
        Column(
            // Поля — у верхнего блока: нижняя панель идёт на всю ширину (1.3.4)
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- Верх: кто звонит ---
            PortraitCaller(
                caller = caller, photoBackground = photoBackground, customText = customText,
                nameOnTop = nameOnTop, photoTop = photoTop, photoHeight = photoHeight, statusBarTop = statusBarTop,
                showPortrait = showPortrait, drawnName = drawnName, largePortrait = largePortrait, squarePortrait = squarePortrait,
                trackPortrait = trackPortrait, trackName = trackName, simSlot = simSlot, simName = simName,
                redialSession = redialSession, redialAttempt = redialAttempt, state = state, call = call,
                secondary = secondary, revision = revision,
                onTopAreaSize = { topAreaPx = it }, onIdentitySize = { identityPx = it }, onIdentityBottom = { identityBottom = it }
            )

            // --- Низ: управление — в нижней панели, как в журнале (1.3.4) ---
            PortraitControlsPanel(
                bare = bare, onPhoto = controlsOnPhoto, customControls = customControls,
                showDialpad = showDialpad, showNote = noteOpen,
                onToggleNote = toggleNote, onQuickReply = { replyTo = it },
                dtmfBlock = dtmfBlock, controlsBlock = controlsBlock, callId = CallManager.idOf(call), hangupTarget = hangupTarget, currentName = currentName,
                memo = memo, revision = revision,
                call = call, contactsRepo = contactsRepo, state = state, redialSession = redialSession,
                number = number, noteState = noteState, slideAnswer = slideAnswer,
                verticalAnswer = verticalAnswer, landscape = landscape, swapAnswer = swapAnswer
            )
        }
    }
    } // LocalCallControlsText
    } // Box с фото
}


/**
 * Квадратный портрет: волна рождается у скруглённых углов, а не у середины
 * стороны — радиус до угла с учётом скругления 24 dp у портрета 132 dp
 * (≈ 1,25 половины стороны).
 */
private const val SQUARE_FOCUS = 1.25f
