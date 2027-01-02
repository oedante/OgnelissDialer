package com.ogneliss.dialer.call

import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.settings.ContactNameFormat
import androidx.compose.foundation.background
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import com.ogneliss.dialer.ui.components.setMotionContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ogneliss.dialer.settings.CallPhotoSize
import com.ogneliss.dialer.settings.AnswerMode
import com.ogneliss.dialer.settings.CallPhotoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/*
 * ОКНО ЭКРАНА ВЫЗОВА (2.9.19, техдолг, этап 5: файл разнесён, было 3056 строк). Здесь — окно:
 * показ поверх блокировки, датчик приближения, авто-громкая связь, настройки вида, вопросы
 * Telecom. Сам экран — InCallScreen.kt, кто на линии — InCallCallerState.kt, раскладки —
 * InCallPortrait.kt и InCallCompact.kt, части — InCallControls, InCallPanels, InCallCaller,
 * InCallStatus, InCallSecondLine.
 */
@AndroidEntryPoint
class InCallActivity : ComponentActivity() {

    private var proximity: ProximityLock? = null
    private var smartSpeaker: SmartSpeakerController? = null

    @Inject lateinit var prefs: com.ogneliss.dialer.settings.Prefs

    /** Нужен для фотографии звонящего: Details её не содержит. */
    @Inject lateinit var contactsRepo: com.ogneliss.dialer.data.ContactsRepository

    /** Заметка о звонящем: самый нужный момент для неё — входящий вызов. */
    @Inject lateinit var notesRepo: com.ogneliss.dialer.data.NotesRepository

    /** Отметки «спам» и «мошенники» — отдельно от заметок с 1.1.1. */
    @Inject lateinit var spamMarksRepo: com.ogneliss.dialer.data.SpamMarksRepository

    /**
     * Реестр нумерации: оператор и регион звонящего.
     *
     * Именно на этом экране сведения нужнее всего. В журнале человек
     * разбирает звонки задним числом, а здесь решает прямо сейчас,
     * брать ли трубку, — и «Тюменская область» у незнакомого номера
     * отвечает на этот вопрос лучше любой оценки риска.
     */
    @Inject lateinit var numberingPlan: com.ogneliss.dialer.data.NumberingPlan

    /** Подписи SIM для выбора карты у исходящего без SIM (2.1.0, SimSelectDialog). */
    @Inject lateinit var simRepo: com.ogneliss.dialer.data.SimRepository

    /**
     * Область приложения для сохранения заметки.
     *
     * Экран вызова закрывается ровно тогда, когда разговор окончен,
     * и область композиции умирает вместе с ним — запись обрывалась
     * на полпути. Эта живёт дольше.
     */
    @Inject @com.ogneliss.dialer.di.ApplicationScope
    lateinit var appScope: kotlinx.coroutines.CoroutineScope

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        /*
         * «Не поворачивать экран» (2.9.16, форум 4PDA: экран вызова ложился набок
         * во время разговора). До первого кадра, из копии — разбор в OrientationLock.
         * Поворот окно обрабатывает само (configChanges), пересоздания нет.
         */
        com.ogneliss.dialer.util.OrientationLock.apply(this)
        // Окно создано, пока звонит: медленному телефону дадим ещё время,
        // прежде чем винить прошивку (2.1.0, IncomingScreen.checkShown)
        IncomingScreen.onCreated()

        /*
         * EDGE-TO-EDGE НУЖЕН И ЗДЕСЬ.
         *
         * С Android 15 система рисует приложение под панелями всегда,
         * независимо от того, просило оно об этом или нет. Экран вызова
         * это касается наравне с остальными: без явного вызова
         * отступы считаются по старым правилам, и кнопка «Завершить»
         * может оказаться под панелью навигации.
         *
         * Без своих подложек: с API 35 методы, которыми они задавались,
         * ничего не делают, а Google Play помечает их использование
         * как неподдерживаемое.
         */
        enableEdgeToEdge()

        /*
         * БЕЗ БЕЛОЙ ПОДЛОЖКИ ПОД КНОПКАМИ НАВИГАЦИИ (1.5.1, снимки автора
         * 11.10: под нижней панелью — почти белая полоса с ◁ ○ □).
         * enableEdgeToEdge() по умолчанию оставляет включённым «контраст
         * панели навигации», и при трёх кнопках система кладёт под них
         * полупрозрачную белую (в тёмной — чёрную) подложку поверх нашей
         * полосы цвета панели. Контраст значков задаёт Theme.kt
         * (isAppearanceLightNavigationBars), подложка не нужна.
         */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        // Показ поверх экрана блокировки — обязателен для входящего вызова
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        /*
         * Датчик приближения — по настройке (по умолчанию включён).
         * Выключить просили в отзыве в Google Play: на части телефонов
         * датчик гасит экран не вовремя. Без него щека может нажать
         * кнопку — об этом сказано в описании настройки.
         *
         * С 1.8.1 — только у уха: держит его LaunchedEffect ниже, по состоянию
         * вызова и звуку. Разбор — ProximityLock.
         */
        proximity = ProximityLock(this)
        /*
         * ДАТЧИК — И КОГДА ЭКРАН ВЫЗОВА НЕ НА ВИДУ (2.4.4, проверка датчика).
         *
         * Было: решение принималось в композиции, а состояние вызова и звука
         * она получает, только пока экран вызова на виду (collectAsState-
         * WithLifecycle). Ушли в журнал посреди разговора и включили громкую
         * связь из уведомления — блокировка оставалась, и экран гас от пальца
         * у верхнего края. Стало: подписка живёт, пока живёт экран вызова,
         * на виду он или нет. Держится блокировка, как в системном диалере,
         * пока трубка «снята» и звук в разговорном динамике.
         */
        lifecycleScope.launch {
            kotlinx.coroutines.flow.combine(
                CallManager.revision, CallManager.audioState, prefs.flow(SwitchSetting.PROXIMITY_SCREEN_OFF)
            ) { _, audio, on -> audio to on }.collect { (audio, on) ->
                val state = CallManager.primary?.let { CallDetailsCompat.state(it) }
                // Датчик — только у уха (1.8.1): разбор в ProximityLock
                proximity?.hold(on && CallScreenRules.proximityWanted(state, audio?.route))
            }
        }

        // Авто-громкая связь: подписка на датчики только если функция
        // включена, иначе разговор час жёг бы батарею впустую
        lifecycleScope.launch {
            if (prefs.flow(SwitchSetting.SMART_SPEAKER).first()) {
                smartSpeaker = SmartSpeakerController(this@InCallActivity) { route ->
                    CallManager.setAudioRoute(route)
                }.also { controller ->
                    if (controller.isSupported()) controller.start()
                }
            }
        }

        /*
         * Вид экрана — до первого кадра (2.9.7, письмо пользователя: «экран
         * открывается с мельканием классической темы, потом переходит в выбранный
         * цвет»). Значения ниже — начальные у потоков настроек; разбор в CallScreenStart.
         */
        val start = CallScreenStart.read(
            this, prefs,
            incoming = CallManager.primary?.let { CallManager.isIncomingCall(it) }
        )

        val lineSim: suspend (Long) -> String? = { id ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { simRepo.slotForAccountId(CallManager.byId(id)?.details?.accountHandle?.id)?.let { simRepo.labelForSlot(it) } }.getOrNull()
            }
        }

        setMotionContent {
            /*
             * Тема читается из настроек, как и на остальных экранах.
             *
             * Раньше здесь вызывалось OgnelissDialerTheme без параметров,
             * то есть со значениями по умолчанию: экран вызова оставался
             * светлым при выбранной тёмной теме. Заметить это трудно —
             * входящий звонок на эмуляторе не воспроизвести, а на устройстве
             * экран показывается в момент, когда не до разглядывания.
             *
             * Для AMOLED это ещё и вопрос батареи: экран вызова горит
             * дольше остальных, и чёрный фон на нём экономит заметно больше.
             */
            val theme by prefs.theme.collectAsStateWithLifecycle(initialValue = start.theme)
            val dynamic by prefs.flow(SwitchSetting.DYNAMIC_COLOR).collectAsStateWithLifecycle(initialValue = start.dynamicColor)
            // Масштаб интерфейса — тот же, что в приложении (1.5.6)
            val uiScale by prefs.uiScale.collectAsStateWithLifecycle(initialValue = start.uiScale)
            // Подписи под кнопками — та же настройка, что во всём приложении.
            // Экран вызова — отдельная активность, корня приложения у него
            // нет, поэтому оформление ставится здесь
            val buttonLabels by prefs.flow(SwitchSetting.BUTTON_LABELS).collectAsStateWithLifecycle(initialValue = start.buttonLabels)
            val hideContactNumber by prefs.flow(SwitchSetting.CALL_HIDE_CONTACT_NUMBER).collectAsStateWithLifecycle(initialValue = start.hideContactNumber)
            // Подписи «Входящий вызов» и «Соединение…» (2.9.7): разбор в CallStatusLabels
            val statusLabels by prefs.flow(SwitchSetting.CALL_STATUS_LABELS).collectAsStateWithLifecycle(initialValue = start.statusLabels)
            // Живой фон (1.5.1): по настройке; в высоком контрасте — нет,
            // там фон ровный ради различимости
            val callAnimation by prefs.flow(SwitchSetting.CALL_ANIMATION).collectAsStateWithLifecycle(initialValue = start.callAnimation)
            // Свой фон вызова (2.7.4): отметки снимков входящих и исходящих; 0 — нет
            val callBgIncoming by prefs.callBgIncoming.collectAsStateWithLifecycle(initialValue = start.callBgIncoming)
            val callBgOutgoing by prefs.callBgOutgoing.collectAsStateWithLifecycle(initialValue = start.callBgOutgoing)
            // Картинки вместо фото (2.8.0, AvatarPictures): звонящий без фото
            val avatarNoPhoto by prefs.avatarNoPhoto.collectAsStateWithLifecycle(initialValue = start.avatarNoPhoto)
            val avatarUnknown by prefs.avatarUnknown.collectAsStateWithLifecycle(initialValue = start.avatarUnknown)
            val avatarScope by prefs.avatarScope.collectAsStateWithLifecycle(initialValue = start.avatarScope)
            val avatarPictures = remember(avatarNoPhoto, avatarUnknown, avatarScope) {
                com.ogneliss.dialer.ui.components.AvatarPictures.of(applicationContext, avatarNoPhoto, avatarUnknown, avatarScope)
            }
            // Фото звонящего (1.5.5). null — настройка ещё не прочитана:
            // фото не показываем ни так, ни так, чтобы оно не мигнуло
            // на весь экран перед кругом
            val callPhotoStyle by prefs.callPhotoStyle
                .collectAsStateWithLifecycle<CallPhotoStyle?>(initialValue = start.callPhotoStyle)
            // Облик живого фона (2.9.5): тоны темы или «Пламя» (AmbientStyle)
            val ambientStyle by prefs.callAmbientStyle.collectAsStateWithLifecycle(initialValue = start.ambientStyle)
            // Размер портрета (1.5.7, отзыв valmikk): обычный или крупный
            val callPhotoSize by prefs.callPhotoSize
                .collectAsStateWithLifecycle(initialValue = start.callPhotoSize)
            // Ответ на вызов: касанием или сдвигом (1.5.8): разбор в AnswerMode
            val answerMode by prefs.answerMode
                .collectAsStateWithLifecycle(initialValue = start.answerMode)
            // «Ответить» слева (2.1.1): разбор в Prefs.swapAnswer
            val swapAnswer by prefs.flow(SwitchSetting.SWAP_ANSWER).collectAsStateWithLifecycle(initialValue = start.swapAnswer)
            // Отбой сдвигом (2.11.13, SlideToHangup)
            val slideToHangup by prefs.flow(SwitchSetting.SLIDE_TO_HANGUP).collectAsStateWithLifecycle(initialValue = start.slideToHangup)
            // Имя «Фамилия Имя» (1.6.2): разбор в data/ContactNames.kt
            val nameFormat by prefs.contactNameFormat
                .collectAsStateWithLifecycle(initialValue = start.nameFormat)

            // Тема, акцент, скругление, шрифт (1.8.4–1.9.0)
            val themeLook by prefs.themeLook.collectAsStateWithLifecycle(start.themeLook)
            val fontScale by prefs.fontScale.collectAsStateWithLifecycle(initialValue = start.fontScale)
            // 2.11.10: свои цвета SIM — пометка карты у звонящего (SimColors)
            val simFills by prefs.simFills.collectAsStateWithLifecycle(initialValue = emptyMap())
            // Высокий контраст — из темы или из настроек Android (SystemContrast): без фона и снимков
            val highContrast = com.ogneliss.dialer.ui.theme.rememberHighContrast(theme, dynamic && ambientStyle != AmbientStyle.MALACHITE)
            CallScreenTheme(
                theme, dynamic, uiScale, fontScale, themeLook,
                malachite = isMalachiteCall(ambientStyle, callAnimation, highContrast)
            ) {
                // Раскладка окна: телефон, лёжа, раскладушка, планшет.
                // Разбор — в ui/adaptive/WindowLayout.kt
                ProvideWindowLayout(this@InCallActivity) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.ogneliss.dialer.ui.theme.LocalAppearance provides
                        com.ogneliss.dialer.ui.theme.Appearance(buttonLabels = buttonLabels),
                    com.ogneliss.dialer.ui.components.LocalAvatarPictures provides avatarPictures,
                    com.ogneliss.dialer.ui.theme.LocalSimFills provides simFills,
                    LocalSlideToHangup provides slideToHangup,
                    LocalAmbientStyle provides ambientStyle,
                    // 2.9.7: подписи состояния по настройке и свой фон, готовый к первому кадру
                    LocalCallStatusLabels provides statusLabels,
                    LocalStartBackground provides start.background,
                    LocalLineSim provides lineSim
                ) {
                val calls by CallManager.calls.collectAsStateWithLifecycle()
                val revision by CallManager.revision.collectAsStateWithLifecycle()
                val audio by CallManager.audioState.collectAsStateWithLifecycle()

                /*
                 * Режим показа оператора берётся из тех же настроек,
                 * что и журнал: человек задаёт правило один раз,
                 * а не отдельно для каждого экрана.
                 */
                val carrierInfo by prefs.carrierInfo
                    .collectAsStateWithLifecycle(initialValue = start.carrierInfo)

                // Автодозвон (1.8.0): сеанс держит экран между попытками
                val redial by AutoRedial.state.collectAsStateWithLifecycle()
                // Памятка о мошенниках (1.8.0): разбор в ScamMemo.kt
                val scamMemo by prefs.flow(SwitchSetting.SCAM_MEMO).collectAsStateWithLifecycle(initialValue = start.scamMemo)

                /*
                 * Экран закрывается, когда нет ни вызовов, ни автодозвона (1.8.0).
                 * Сеанс читается напрямую, а не из состояния: служба создаёт его
                 * раньше, чем опустеет список вызовов, а до композиции новые
                 * значения двух потоков могут дойти в любом порядке.
                 */
                LaunchedEffect(calls, redial) {
                    if (calls.isEmpty() && AutoRedial.state.value == null) finish()
                }
                // «Назад» между попытками — остановить автодозвон; экран закроется сам
                BackHandler(enabled = calls.isEmpty() && redial != null) { AutoRedial.stop() }

                // Авто-динамик должен знать о состоянии вызова и звука;
                // датчик приближения — подпиской в onCreate (2.4.4)
                LaunchedEffect(revision, audio, redial, calls) {
                    val primary = CallManager.primary
                    smartSpeaker?.updateCallState(primary, audio)
                    val callState = primary?.let { CallDetailsCompat.state(it) }
                    /*
                     * Экран не гаснет, пока звонит и пока идёт отсчёт автодозвона
                     * (1.8.1): на экране блокировки система гасит его через
                     * несколько секунд, и звонящий телефон темнел посреди звонка.
                     * В разговоре — как обычно: у уха гасит датчик, на громкой
                     * связи — тайм-аут экрана.
                     */
                    if (callState == Call.STATE_RINGING || (calls.isEmpty() && redial != null)) {
                        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                /*
                 * ЭКРАН БОЛЬШЕ НЕ ПЕРЕСОБИРАЕТСЯ ЗАНОВО.
                 *
                 * ══════════════════════════════════════════════════════════
                 * ЧТО БЫЛО
                 * ══════════════════════════════════════════════════════════
                 * Здесь стоял key(revision) { InCallScreen(...) }. Это
                 * не «перерисовать», а «выбросить и построить заново»:
                 * при каждом изменении revision Compose уничтожал всё
                 * поддерево вместе с его remember.
                 *
                 * А revision растёт на каждое событие вызова: ответ,
                 * удержание, смена аудиомаршрута. То есть при нажатии
                 * «Ответить» экран строился с нуля: фотография
                 * запрашивалась заново, имя и номер на мгновение пустели,
                 * набранный в заметке текст пропадал. Видно это было
                 * как вспышка.
                 *
                 * ── Как теперь ─────────────────────────────────────────────
                 * revision передаётся параметром. Меняется значение —
                 * функция перерисовывается и перечитывает состояние
                 * из объекта Call (он изменяемый, и сам по себе Compose
                 * его изменений не видит — ради этого revision и заведён).
                 * Но remember при этом остаётся жив: портрет, заметка
                 * и имя переживают ответ на вызов.
                 */
                /*
                 * НА КАКУЮ SIM ВЫЗОВ (2.1.3, просьба пользователя: «на экране
                 * входящего и исходящего вызова нет информации о том, на какую
                 * сим-карту вызов»). Карта — из аккаунта вызова; при одной SIM
                 * подписи нет (slotForAccountId вернёт null). Читается вне
                 * главного потока: список карт — запрос к системе.
                 */
                val primaryCall = CallManager.onScreen
                // key (2.12.4): сменилась линия — карта прежней не висит, пока читается своя
                val callSim by androidx.compose.runtime.key(primaryCall) { androidx.compose.runtime.produceState<Pair<Int, String>?>(null, primaryCall, revision) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            primaryCall?.details?.accountHandle?.id
                                ?.let { simRepo.slotForAccountId(it) }
                                ?.let { slot -> slot to simRepo.labelForSlot(slot) }
                        }.getOrNull()
                    }
                } }
                InCallScreen(
                    numberingPlan = numberingPlan,
                    carrierInfo = carrierInfo,
                    simSlot = callSim?.first,
                    simName = callSim?.second,
                    call = CallManager.onScreen,
                    secondary = CallManager.secondary,
                    revision = revision,
                    audioState = audio,
                    contactsRepo = contactsRepo,
                    appScope = appScope,
                    notesRepo = notesRepo,
                    spamMarksRepo = spamMarksRepo,
                    hideContactNumber = hideContactNumber,
                    ambientBackground = callAnimation && !highContrast,
                    bareControls = !highContrast,
                    // В высоком контрасте свой снимок не показываем — как и живой фон
                    incomingBgMark = if (!highContrast) callBgIncoming else 0L,
                    outgoingBgMark = if (!highContrast) callBgOutgoing else 0L,
                    photoStyle = callPhotoStyle,
                    largePortrait = callPhotoSize == CallPhotoSize.LARGE,
                    slideToAnswer = answerMode != AnswerMode.TAP,
                    verticalAnswer = answerMode == AnswerMode.SWIPE_VERTICAL,
                    swapAnswer = swapAnswer,
                    familyFirst = nameFormat == ContactNameFormat.FAMILY_FIRST,
                    redial = redial,
                    scamMemo = scamMemo,
                    // Пользователь переключил звук сам — датчики умолкают
                    // до конца разговора
                    onManualAudioChange = { smartSpeaker?.notifyManualToggle() }
                )

                /*
                 * Вопросы Telecom поверх экрана (2.1.0): выбор SIM у исходящего
                 * и остаток номера после «;». Без ответа вызов стоял бы
                 * бесконечно — разбор в CallPrompts.kt.
                 */
                val awaitingAccount = remember(revision, calls) { CallManager.awaitingAccount }
                awaitingAccount?.let { SimSelectDialog(it, simRepo) }
                val postDial by CallManager.postDialWait.collectAsStateWithLifecycle()
                // Вопрос — только о линии на экране (2.12.4, T33): переключились — он подождёт её возврата
                postDial?.takeIf { it.call == primaryCall }?.let { PostDialDialog(it) }
            }
            }
                }
        }
    }

    /*
     * ПОКАЗАН ЛИ ЭКРАН ВЫЗОВА НА САМОМ ДЕЛЕ (1.8.1).
     *
     * Служба вызовов не может знать это по startActivity: прошивка бывает
     * молча не пускает окно из фона. Окно сообщает само — и уведомление
     * входящего становится тихим (на экране свои кнопки) или, если ушли
     * с экрана, пока звонит, снова с кнопками. Разбор — IncomingScreen.
     */
    /*
     * «ПОКАЗАН» — ЭТО ФОКУС ОКНА, А НЕ onStart (2.1.0).
     *
     * Было: экран вызова считался показанным уже в onStart. На MIUI
     * с запретом «Экран блокировки» окно запускается — и остаётся за экраном
     * блокировки: onStart пришёл, а человек видит блокировку без кнопок,
     * и запасное уведомление не всплывало. Стало: показан, когда окно
     * получило фокус; потеря фокуса (шторка, диалог) — не «ушли».
     */
    override fun onStart() {
        super.onStart()
        IncomingScreen.onStarted()
        // Экран вызова виден — кнопка поверх приложений не нужна (2.9.36, CallBubble)
        CallBubble.screen(this, CallBubble.SCREEN_CALL, true)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) IncomingScreen.onShown(this)
    }

    override fun onStop() {
        IncomingScreen.onHidden(this)
        CallBubble.screen(this, CallBubble.SCREEN_CALL, false)
        super.onStop()
    }

    override fun onDestroy() {
        smartSpeaker?.stop()
        // Телефон ещё у уха — экран загорится, когда отнимут (2.4.4, разбор в ProximityLock)
        proximity?.release(waitForFar = true)
        /*
         * Экран убрали сами — смахнули задачу, закрыла система, — а вызовов
         * нет: автодозвон без экрана не продолжаем (1.8.0). Обычное закрытие
         * сюда приходит уже без сеанса: экран закрывается, когда его нет.
         */
        if (isFinishing && CallManager.calls.value.isEmpty()) AutoRedial.stop()
        super.onDestroy()
    }
}
