package com.ogneliss.dialer.call

/*
 * ЭКРАН ВЫЗОВА СТОЯ (2.9.19, техдолг, этап 5): верх — кто звонит, низ — панель
 * управления. Вынесено из InCallScreen; там остались фон, решения о раскладке
 * и состояние панелей. Лёжа и на раскладушке — InCallCompact.kt.
 */

import com.ogneliss.dialer.ui.components.appearOn
import com.ogneliss.dialer.ui.components.Motion
import androidx.compose.ui.semantics.contentDescription
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.text.style.TextOverflow
import android.telecom.Call
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import androidx.compose.ui.platform.LocalDensity
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import com.ogneliss.dialer.util.PhoneFormatter
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.unit.Dp

/**
 * Стоя, верх экрана: портрет (или место под фото по ширине), имя, оператор, SIM,
 * состояние вызова, плашка второй линии (2.9.19: вынесено из InCallScreen). Размеры
 * верха и подписей нужны InCallScreen — от них высота фото по ширине (photoTopHeight).
 */
// trackPortrait и trackName — не модификатор самой функции, а слежение за портретом
// и именем: от них расходятся волны живого фона (AmbientFocus). Правило lint об имени
// «modifier» к ним не относится (2.9.19)
@Suppress("ModifierParameter")
@Composable
internal fun ColumnScope.PortraitCaller(
    caller: InCallCaller,
    photoBackground: Boolean,
    customText: Color?,
    /** Имя — под строкой состояния, а не ближе к середине (callNameOnTop). */
    nameOnTop: Boolean,
    photoTop: Boolean,
    photoHeight: Dp,
    statusBarTop: Dp,
    showPortrait: Boolean,
    drawnName: String?,
    largePortrait: Boolean,
    squarePortrait: Boolean,
    trackPortrait: Modifier,
    trackName: Modifier,
    simSlot: Int?,
    simName: String?,
    redialSession: AutoRedial.Session?,
    redialAttempt: AutoRedial.Session?,
    state: Int,
    call: Call?,
    secondary: Call?,
    revision: Int,
    onTopAreaSize: (Int) -> Unit,
    onIdentitySize: (Int) -> Unit,
    /** Низ подписей на экране, px: ниже — место волны фона (2.12.4, waveCentre). */
    onIdentityBottom: (Float) -> Unit
) {
    val photoUri = caller.photoUri
    // Между попытками автодозвона вызова нет, но звонок не окончен
    val shownState = if (redialSession != null) Call.STATE_DIALING else state
    val callerDisplay = caller.callerDisplay
    val number = caller.number
    val carrierLine = caller.carrierLine
    val numberLine = caller.numberLine
    val isDangerTagged = caller.isDangerTagged
    val operatorLine = caller.operatorLine

    // Разбор — у statusFirst ниже
    // Звонит второй (2.12.4) — плашка с решениями высокая: по-немецки при 130 % от состояния оставалась полоска
    val crowded = remember(revision) { CallManager.waiting != null } && LocalWindowLayout.current.heightDp / LocalDensity.current.fontScale < CROWDED_DP
    val tight = (isTightCallScreen() || crowded) && talking(state, redialSession)
    OnPhotoColors(photoBackground || customText != null, customText ?: Color.White) {
    Column(
        Modifier
            // 1.5.6: всё место над панелью — портрету и подписям;
            // размер портрета считается от него (AdaptivePortraitColumn)
            .weight(1f)
            // 2.6.0: от этой высоты — высота фото по ширине (photoTopHeight)
            .onSizeChanged { onTopAreaSize(it.height) }
            .fillMaxWidth()
            // Места меньше, чем подписям, — они обрезаются здесь,
            // а не ложатся на кнопки под ними (1.8.1)
            .clipToBounds()
            .padding(
                top = if (tight) Space.s else Space.xl,
                start = FlowUi.contentPadding,
                end = FlowUi.contentPadding,
                bottom = if (tight) Space.xs else Space.m
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        /*
         * ПОРТРЕТ АБОНЕНТА.
         *
         * ── Почему его не было ─────────────────────────────────────
         * Фотография запрашивалась, но нигде не рисовалась:
         * на экране оставались только имя и номер. Узнать
         * звонящего в лицо было нельзя.
         *
         * ── Размер — по экрану (1.5.6) ─────────────────────────────
         * Было 132 dp на любом телефоне — на широком экране автора
         * четверть ширины («очень маленький»). Теперь до 46 %
         * ширины и не выше места над панелью: разбор во FlowUi
         * (callPortraitMax) и в AdaptivePortraitColumn.
         *
         * Если фотографии нет, портрета нет вовсе: серый круг
         * с силуэтом занимал верхнюю треть экрана и не сообщал
         * ничего — силуэт одинаков у всех. Без него имя
         * поднимается наверх, и длинному хватает места.
         */
        /*
         * ФОТО ПО ШИРИНЕ (2.6.0): само фото — фоном (CallPhotoTop), здесь
         * место под ним. Имя начинается на нижней полосе фото, где оно
         * уже растворилось в фоне (PHOTO_TOP_OVERLAP).
         */
        if (photoTop && photoHeight > 0.dp) {
            Spacer(Modifier.height((photoHeight - statusBarTop - Space.xl - PHOTO_TOP_OVERLAP).coerceAtLeast(0.dp)))
        }
        AdaptivePortraitColumn(
            portrait = if (showPortrait) {
                {
                    CallerAvatar(
                        photoUri = photoUri,
                        name = drawnName,
                        size = FlowUi.callPortraitMaxFor(largePortrait),
                        square = squarePortrait,
                        // Слежение снаружи: волнам фона нужно место портрета, а не его размер в движении
                        modifier = trackPortrait.callPortraitStage(shownState)
                    )
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
            maxSize = FlowUi.callPortraitMaxFor(largePortrait),
            widthFraction = FlowUi.callPortraitFractionFor(largePortrait),
            // Портрет — ближе к середине, имя на картинке — вверху
            verticalBias = callIdentityBias(photoTop, nameOnTop),
            tight = tight
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.onSizeChanged { onIdentitySize(it.height) }
                .onGloballyPositioned { onIdentityBottom(it.boundsInRoot().bottom) }
                .callTextPlate(showPortrait && customText != null)
        ) {
        /*
         * ТЕСНО — СНАЧАЛА СОСТОЯНИЕ ВЫЗОВА (2.12.4, ревью 18). Экран 320 dp, шрифт 200 %, отбой
         * сдвигом: имя и «оператор · область» занимали всё место, и таймер обрезался целиком.
         * Теперь он над именем: обрежется последнее — оператор. Входящий — как был, имя первым.
         */
        val statusFirst = tight
        repeat(2) { place ->
            if ((place == 0) == statusFirst) {
                if (redialSession != null) RedialStatus(redialSession) else {
                    CallStatusLine(state, CallManager.idOf(call), call?.details?.connectTimeMillis)
                    redialAttempt?.let { RedialAttemptLine(it) }
                }
            } else CallerIdentity(
                display = callerDisplay,
                number = number,
                // Две линии и тесно: кто ждёт на удержании — важнее, чем откуда номер
                carrierLine = carrierLine.takeUnless { statusFirst && (secondary != null || crowded) },
                simSlot = simSlot,
                simName = simName,
                numberLine = numberLine,
                danger = isDangerTagged,
                titleSize = FlowUi.callNameSize,
                operatorLine = operatorLine,
                titleModifier = trackName.callNameStage(shownState)
            )
            if (place == 0) Spacer(Modifier.height(if (statusFirst) Space.xs else Space.m))
        }
        /*
         * ВТОРАЯ ЛИНИЯ НА УДЕРЖАНИИ — ПЛАШКОЙ (2.3.0, как в системном
         * диалере): касание переключает на неё. Было: мелкая серая
         * строка «На удержании: …», которую легко не заметить, —
         * а забытый на удержании собеседник ждёт.
         */
        secondary?.let { HoldingLineChip(it, revision, CallManager.idOf(call)) }
        }
        }
        // Набранное показывает сама панель: дублировать
        // не нужно, иначе цифры видны в двух местах
    }
    } // OnPhotoColors
}

/**
 * Стоя, низ экрана — панель управления, как нижняя панель журнала (1.3.4): тоновый набор,
 * памятка, второй входящий, конференция, плитки разговора, заметка, «Отклонить
 * с сообщением» и главные кнопки (2.9.19: вынесено из InCallScreen).
 */
@Composable
internal fun PortraitControlsPanel(
    bare: Boolean,
    /** Кнопки прямо на фото на весь экран, без панели (2.10.3, разбор у onPhotoControls). */
    onPhoto: Boolean,
    customControls: Color?,
    showDialpad: Boolean,
    showNote: Boolean,
    onToggleNote: () -> Unit,
    /** «Отклонить с сообщением» — вызов, на который отвечаем (CallManager.idOf). */
    onQuickReply: (Long) -> Unit,
    dtmfBlock: @Composable () -> Unit,
    controlsBlock: @Composable (CallTiles) -> Unit,
    /** Вызов, который на экране (2.12.4): главные кнопки — для него, CallManager.idOf. */
    callId: Long,
    hangupTarget: HangupTarget,
    currentName: String,
    memo: ScamMemoState,
    revision: Int,
    call: Call?,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository,
    state: Int,
    redialSession: AutoRedial.Session?,
    number: String,
    noteState: InCallNoteState,
    slideAnswer: Boolean,
    verticalAnswer: Boolean,
    landscape: Boolean,
    swapAnswer: Boolean
) {
    OnPhotoColors(onPhoto, controls = true) {
    Surface(
        shape = OgnelissShapeTokens.bottomPanel,
        // Цвет нижней панели — общий с журналом (PanelColors, 1.4.0):
        // в светлой теме серая панель с белыми кнопками, как клавиатура.
        // Над живым фоном — без подложки, волны идут и под кнопками
        // (1.6.0); с 1.6.2 и на ровном фоне — разбор у LocalControlsOnAmbient
        color = if (bare) Color.Transparent else PanelColors.panel(),
        // Над своим снимком — подписи кнопок по яркости его низа (2.8.1)
        contentColor = customControls ?: MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
    // На фото — без ободков и теней: «стеклу» тень под ним просвечивала бы пятном
    CompositionLocalProvider(LocalControlsOnAmbient provides (bare && !onPhoto)) {
    Column(
        // На всю ширину панели: иначе узкое содержимое ушло бы влево
        Modifier.fillMaxWidth().padding(top = Space.l, start = FlowUi.contentPadding, end = FlowUi.contentPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        /*
         * ВСЁ, КРОМЕ ГЛАВНЫХ КНОПОК, — ПРОКРУЧИВАЕТСЯ (1.8.1).
         *
         * Клавиши, памятка, второй вызов, конференция, кнопки
         * разговора, заметка с клавиатурой — вместе они бывают выше
         * экрана, особенно на телефонах 16 : 9 и с крупным шрифтом.
         * Раньше тогда обрезалось то, что внизу, — «Завершить»
         * и «Ответить». Теперь эта часть занимает не больше места,
         * чем есть, и прокручивается, а главные кнопки всегда на виду.
         * С 2.12.4 на виду и главный ряд — микрофон, звук, клавиши (MainTiles).
         */
        Column(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(showDialpad && redialSession == null, enter = Motion.unfold(), exit = Motion.fold()) {
                // Раньше их разделяла строка заметки: без неё клавиши ложились вплотную к «Завершить»
                Box(Modifier.padding(bottom = Space.l)) { dtmfBlock() }
            }

            /*
             * ══════════════════════════════════════════════════════════
             * ВТОРОЙ ВХОДЯЩИЙ ВО ВРЕМЯ РАЗГОВОРА
             * ══════════════════════════════════════════════════════════
             * Раньше его не было на экране вовсе: текущим оставался
             * идущий разговор, и ответить на второй звонок можно было
             * только из шторки уведомлений. Теперь — плашка с тремя
             * решениями: отклонить, ответить с удержанием первого,
             * ответить и завершить первый.
             */
            // Памятка о мошенниках (1.8.0) — над управлением, у глаз
            AnimatedVisibility(memo.visible, enter = Motion.unfold(), exit = Motion.fold()) {
                ScamMemoCard(onDismiss = memo::dismiss, modifier = Modifier.padding(bottom = Space.m))
            }

            /*
             * Второй входящий, конференция, кнопки разговора, заметка, ответ сообщением —
             * общий блок для всех раскладок (2.9.30, этап 7, обзор окон Б6): лёжа и в позе
             * «ноутбук» его не было — ни второго входящего, ни заметки, ни кнопок разговора.
             */
            CallMiddleBlock(
                revision = revision, call = call, contactsRepo = contactsRepo, state = state,
                redialSession = redialSession, number = number, currentName = currentName, showDialpad = showDialpad,
                showNote = showNote, onToggleNote = onToggleNote, onQuickReply = onQuickReply,
                controlsBlock = controlsBlock, noteState = noteState
            )
        }

        MainTiles(talking(state, redialSession) && !showDialpad && !showNote, controlsBlock)
        if (redialSession != null) {
            // Автодозвон (1.8.0): на месте «Завершить» — его кнопки
            RedialButtons(redialSession, Modifier.padding(horizontal = Space.s))
        } else if (state == Call.STATE_RINGING) AnswerControls(
            onAnswer = { CallManager.answer(callId) }, onDecline = { CallManager.reject(callId) }, callId = callId,
            slide = slideAnswer, vertical = verticalAnswer && !landscape, swapped = swapAnswer,
            modifier = Modifier.padding(horizontal = Space.s)
        ) else HangupControl(callId, hangupTarget, state)
        /*
         * НИЖНИЙ БЛОК — ВЫШЕ (2.12.4, форум: «управление слишком близко к низу»). На высоком
         * экране под кнопками 48 dp вместо 24: до них достаёт большой палец той же руки. Под
         * дорожкой сдвига уже стоит «Показать кнопки» — она и поднимает ручку. Экран низкий или
         * шрифт крупный — место нужнее содержимому, там по-прежнему 24.
         */
        val roomy = com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.heightDp >= TALL_WINDOW_DP &&
            androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f
        val slider = if (state == Call.STATE_RINGING) slideAnswer else useSlideToAnswer(LocalSlideToHangup.current)
        // Тесно и круг — под ним уже есть 48 dp для «Показать кнопку»: остальное нужнее имени
        Spacer(Modifier.height(if (roomy && !slider) Space.xl * 2 else if (slider && isTightCallScreen()) Space.xs else Space.xl))
    }
    } // LocalControlsOnAmbient
    } // панель управления
    } // OnPhotoColors
}


/**
 * СЕРЕДИНА ПАНЕЛИ ВЫЗОВА — ОДНА НА ВСЕ РАСКЛАДКИ (2.9.30, техдолг, этап 7, обзор окон Б6).
 *
 * Было: этот блок жил только в нижней панели портретной раскладки. Лёжа справа стояли одни
 * кнопки разговора — второй входящий можно было принять только из шторки, не было заметки,
 * участников конференции и «Ответить сообщением»; в позе «ноутбук» не было и кнопок разговора.
 * Теперь его ставят все три раскладки: стоя — как было, лёжа — в правую колонку над главными
 * кнопками, «ноутбуком» — в нижнюю половину. Лёжа клавиши открываются слева, поэтому туда
 * передаётся showDialpad = false: кнопки разговора не прячутся.
 */
@Composable
internal fun ColumnScope.CallMiddleBlock(
    revision: Int,
    call: Call?,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository,
    state: Int,
    redialSession: AutoRedial.Session?,
    number: String,
    /** Кто на экране — словами (2.12.4): имя, номер или «Конференция». */
    currentName: String,
    showDialpad: Boolean,
    showNote: Boolean,
    onToggleNote: () -> Unit,
    /** «Отклонить с сообщением» — вызов, на который отвечаем (CallManager.idOf). */
    onQuickReply: (Long) -> Unit,
    controlsBlock: @Composable (CallTiles) -> Unit,
    noteState: InCallNoteState
) {

    val waitingCall = remember(revision) { CallManager.waiting }
    // Удержать текущий нельзя — только «Завершить и ответить» (2.4.3, CallLines.waitingAnswer)
    val holdPossible = remember(revision) {
        CallManager.waitingAnswer != com.ogneliss.dialer.call.CallLines.WaitingAnswer.END_CURRENT
    }
    waitingCall?.let { incoming ->
        WaitingCallBanner(
            incoming, CallManager.idOf(call), currentName, contactsRepo, holdPossible,
            onEndAndAnswer = { CallManager.answerWaitingEndCurrent(call, incoming) },
            onReplyWithText = { onQuickReply(CallManager.idOf(incoming)) }
        )
        Spacer(Modifier.height(Space.m))
    }

    /*
     * УЧАСТНИКИ КОНФЕРЕНЦИИ.
     *
     * После объединения на экране была одна «конференция»
     * без людей: кто в ней, не видно, отключить одного
     * нельзя. Теперь — список участников, у каждого
     * «поговорить отдельно» и «отключить», если сеть это
     * позволяет.
     */
    val participants = remember(revision, call) { CallManager.conferenceParticipants }
    if (participants.isNotEmpty()) {
        ConferencePanel(participants, contactsRepo)
        Spacer(Modifier.height(Space.m))
    }

    /*
     * Панель управления появляется раскрытием.
     *
     * Момент ответа — единственный, когда на экране меняется
     * всё сразу: две кнопки становятся одной, и снизу
     * выезжает панель управления. Мгновенная подмена читалась
     * как переход на другой экран, и палец, летевший
     * к «Ответить», оказывался над «Удержать».
     *
     * Раскрытие занимает те же доли секунды, но показывает,
     * что это тот же экран, а не новый.
     */
    AnimatedVisibility(
        // Между попытками автодозвона управлять нечем (1.8.0).
        // Открыты клавиши или заметка — кнопки разговора убраны
        // (1.8.1): вместе они не помещались на экран 16 : 9
        // Звонит второй (2.12.4) — их место у плашки: решают, отвечать ли
        visible = talking(state, redialSession) && !showDialpad && !showNote && waitingCall == null,
        enter = Motion.unfold(Alignment.Bottom),
        exit = Motion.fold(Alignment.Bottom)
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        /*
         * УПРАВЛЕНИЕ — ОДНИМ БЛОКОМ, БЕЗ ПОДЛОЖКИ.
         *
         * ── Что было ───────────────────────────────────────────
         * Кнопки висели прямо на фоне экрана. Вместе с именем,
         * номером, состоянием и кнопкой завершения получалось
         * пять уровней, ничем не разделённых: глаз не понимал,
         * где кончается «кто звонит» и начинается «что я могу
         * сделать».
         *
         * ── Как было в 1.0 — 1.2.0 ─────────────────────────────
         * Те же кнопки на подложке — по общему правилу
         * приложения: смысловой блок живёт в карточке.
         *
         * ── Как теперь (1.2.1) ─────────────────────────────────
         * Подложка убрана. Первый же отзыв в Google Play
         * просил убрать «большую квадратную тень вокруг
         * кнопок»: большой светло-серый прямоугольник занимал
         * треть экрана и спорил с портретом за внимание.
         * Круглые кнопки группируются и сами — одинаковой
         * формой и ровной сеткой; отдельный фон под ними
         * не нужен. Сами кружки стали заметнее: теперь они
         * лежат прямо на светлом фоне экрана, а не на сером.
         *
         * Полоски-«ручки» сверху, как в макете, здесь нет:
         * она обещает, что панель тянется пальцем, а она
         * не тянется. Обещать жест и не дать его — хуже,
         * чем не обещать.
         */
        controlsBlock(CallTiles.EXTRA)
        Spacer(Modifier.height(Space.m))
      }
    }

    /*
     * ЗАМЕТКА ВО ВРЕМЯ РАЗГОВОРА.
     *
     * Договорённости забываются за минуты: «привезут
     * во вторник после четырёх» произносится один раз.
     * Экран после звонка помогает не всегда — разговор
     * может длиться двадцать минут, и к концу начало
     * уже забыто.
     *
     * С 2.12.4 открывает её ячейка «Заметка» в дополнительном ряду, а строкой здесь — только
     * «Скрыть заметку», пока поле открыто. Было: строка под кнопками, которой то нет, то есть.
     */
    if (showNote && isNotePossible(state) && number.isNotBlank()) {
        // Подпись — по настройке «Подписи под кнопками»
        // (1.3.2, отзыв в Google Play); без подписи значок
        // описан для TalkBack
        val noteLabel = stringResource(R.string.incall_note_hide)
        if (com.ogneliss.dialer.ui.theme.LocalAppearance.current.buttonLabels) {
            TextButton(onClick = onToggleNote, colors = callTextButtonColors()) {
                Icon(OgnelissIcons.EditNote, contentDescription = null)
                Spacer(Modifier.width(Space.s))
                Text(noteLabel)
            }
        } else {
            IconButton(onClick = onToggleNote) {
                Icon(OgnelissIcons.EditNote, contentDescription = noteLabel)
            }
        }
    }

    AnimatedVisibility(showNote && redialSession == null && number.isNotBlank(), enter = Motion.unfold(), exit = Motion.fold()) {
        InCallNoteField(
            text = noteState.text,
            onTextChange = { noteState.onTextChange(it) },
            selectedTags = noteState.tags,
            onToggleTag = { noteState.toggleTag(it) },
            /*
             * Клавиатура открывается сразу.
             *
             * Человек нажал «Записать заметку» во время
             * разговора — значит, хочет писать сейчас,
             * а не искать, куда ещё нажать. Лишнее касание
             * здесь стоит дорого: собеседник ждёт.
             */
            requestFocus = showNote
        )
    }

    // Отклонить с сообщением. Кнопка появляется только если
    // оператор и прошивка это поддерживают: объяснять
    // пользователю особенности его оператора бессмысленно
    val shownId = CallManager.idOf(call)
    if (state == Call.STATE_RINGING && QuickReply.isAvailable(shownId)) {
        /*
         * Крупнее обычной текстовой кнопки.
         *
         * По ней попадают в тех же условиях, что и по ответу:
         * телефон звонит, человек торопится. Стандартная
         * высота текстовой кнопки — 40 dp, и промах мимо неё
         * попадает в «Отклонить» рядом.
         */
        /*
         * Подпись — по настройке «Подписи под кнопками»
         * (1.3.2, 01.10.2026, отзыв в Google Play).
         * Было: текст показывался всегда, даже с выключенными
         * подписями. Стало: подписи выключены — только значок
         * сообщения той же высоты 56 dp; описание для TalkBack
         * остаётся.
         */
        val replyLabel = stringResource(R.string.quick_reply_action)
        if (com.ogneliss.dialer.ui.theme.LocalAppearance.current.buttonLabels) {
            TextButton(
                onClick = { onQuickReply(shownId) },
                colors = callTextButtonColors(),
                modifier = Modifier.heightIn(min = 56.dp)
            ) {
                // Стиль темы вместо числа: кегль подписи кнопки
                // задаётся типографикой, а не на месте
                Text(replyLabel, style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            FilledTonalIconButton(
                onClick = { onQuickReply(shownId) },
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    OgnelissIcons.Message,
                    contentDescription = replyLabel
                )
            }
        }
        Spacer(Modifier.height(Space.m))
    }
}

/**
 * Вторая линия на удержании — плашкой; касание переключает на неё (2.3.0). С 2.9.30 (этап 7,
 * обзор окон Б6) — и лёжа (CompactCaller): там её не было, и забытый на удержании собеседник
 * ждал, пока телефон не повернут.
 *
 * 2.12.4 (ревью 07): вторая линия бывает и не удержанной — набирается или тоже говорит.
 * Тогда подпись «Вторая линия», а не «На удержании»: собеседник вас слышит.
 */
@Composable
internal fun HoldingLineChip(secondary: Call, revision: Int, callId: Long) {
    val it = secondary
    val held = remember(revision, CallManager.idOf(it)) { CallDetailsCompat.state(it) == Call.STATE_HOLDING }
    // Тесно (2.12.4) — одно имя или номер, без «На удержании:»: о нём говорит знак паузы.
    // И при шрифте от 130 %: слова оставались, а у номера обрезались цифры, которые его различают
    val tight = isTightCallScreen() || LocalDensity.current.fontScale > 1.3f
    Spacer(Modifier.height(if (tight) Space.xxs else Space.s))
    androidx.compose.material3.AssistChip(
        onClick = { CallManager.swapCalls() },
        // Линии поменялись (2.12.4) — плашка проявляется заново: теперь ждёт другой
        modifier = Modifier.appearOn(CallManager.idOf(it)),
        // Пока второй номер набирается — не нажимается (2.4.3, CallLines.swap)
        enabled = remember(revision, callId, CallManager.idOf(it)) { CallManager.canSwap },
        leadingIcon = {
            Icon(
                if (held) OgnelissIcons.Pause else OgnelissIcons.Call,
                contentDescription = if (tight && held) stringResource(R.string.incall_on_hold) else null,
                modifier = Modifier.size(FlowUi.iconSizeInline)
            )
        },
        label = {
            // Конференция на удержании — «Конференция», а не пустое место (2.4.3)
            val who = if (CallManager.isConference(it)) stringResource(R.string.incall_conference)
            else CallDetailsCompat.contactDisplayName(it.details)
                ?: PhoneFormatter.format(CallDetailsCompat.number(it.details).orEmpty())
            val line = if (tight) who else listOfNotNull(
                stringResource(if (held) R.string.incall_secondary else R.string.incall_second_line, who),
                rememberLineSim(CallManager.idOf(it))
            ).joinToString(" · ")
            Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    )

}

/** Телефон ниже 700 dp в пересчёте на обычный шрифт: второму входящему и подписям тесно. */
private const val CROWDED_DP = 700

/** Идёт вызов, которым можно управлять: не звонят нам и не пауза автодозвона (2.12.4). */
internal fun talking(state: Int, redial: AutoRedial.Session?): Boolean = state != Call.STATE_RINGING && redial == null

internal fun isNotePossible(state: Int) = when (state) {
    Call.STATE_ACTIVE, Call.STATE_HOLDING, Call.STATE_DIALING, Call.STATE_CONNECTING -> true
    else -> false
}
