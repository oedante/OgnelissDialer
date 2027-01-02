package com.ogneliss.dialer.call

import com.ogneliss.dialer.log.CallDiagnostics
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.ogneliss.dialer.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Единая точка доступа к активным вызовам.
 * InCallService держит связь с системой, UI подписывается на StateFlow.
 */
object CallManager {

    private val _calls = MutableStateFlow<List<Call>>(emptyList())
    val calls: StateFlow<List<Call>> = _calls

    /** Звук разговора — своя модель (2.10.0): разбор источников в CallAudioRouter. */
    private val _audioState = MutableStateFlow<CallAudio?>(null)
    val audioState: StateFlow<CallAudio?> = _audioState

    /** Инкремент при любом изменении состояния — заставляет Compose перерисоваться. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    /**
     * Ссылка на сервис телефонии.
     *
     * ── Про предупреждение об утечке ───────────────────────────────────────
     * Статическое поле с Context-объектом анализатор справедливо помечает
     * как потенциальную утечку. Здесь она невозможна по устройству:
     * ссылка ставится в onCallAdded и обнуляется в onCallRemoved,
     * когда активных вызовов не осталось.
     *
     * Альтернатива — держать состояние вызовов в самом сервисе — хуже:
     * экран вызова живёт в другом процессе жизненного цикла и должен
     * получать состояние независимо от того, запущен ли сервис прямо сейчас.
     */
    @Volatile
    var service: InCallService? = null
        internal set

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state == Call.STATE_DISCONNECTED) {
                // «Завершить и ответить» (2.3.0): ответ — когда прежний вызов действительно завершён
                answerAfterRelease(call)
                watchRemoval(call)
            }
            _revision.value++
        }

        // Последний колбэк вызова: onCallRemoved должен прийти следом (2.10.3, watchRemoval)
        override fun onCallDestroyed(call: Call) { watchRemoval(call) }

        override fun onDetailsChanged(call: Call, details: Call.Details) { _revision.value++ }
        override fun onChildrenChanged(call: Call, children: MutableList<Call>) { _revision.value++ }

        // Список вызовов, с которыми этот можно объединить, приходит
        // отдельно и позже: без этой подписки плитка «Объединить»
        // не появлялась бы, пока что-нибудь другое не перерисует экран
        override fun onConferenceableCallsChanged(call: Call, calls: MutableList<Call>) {
            _revision.value++
        }

        override fun onParentChanged(call: Call, parent: Call?) { _revision.value++ }

        // Сеть не объединила линии (2.12.4): было — «Объединить» нажата, и тишина
        override fun onConnectionEvent(call: Call, event: String?, extras: android.os.Bundle?) {
            if (event != android.telecom.Connection.EVENT_CALL_MERGE_FAILED) return
            Logger.w("Call", "Сеть не объединила вызовы")
            _mergeRefusals.value++
        }

        /*
         * ПАУЗА НАБОРА «;» (2.1.0).
         *
         * Было: колбэка не было, и номер вида «+7 900 000-00-00;123»
         * после соединения молча ждал вечно — добавочный не уходил,
         * а на экране не было ничего, чем его отправить. Стало: запоминаем
         * вызов и остаток, экран вызова показывает кнопку «Отправить …»
         * (postDialContinue). Пауза «,» система проходит сама — сюда она
         * не приходит.
         */
        override fun onPostDialWait(call: Call, remainingPostDialSequence: String?) {
            _postDialWait.value = PostDialWait(call, remainingPostDialSequence.orEmpty())
            _revision.value++
        }
    }

    /** Сколько раз сеть отказалась объединить линии: новый отказ — сообщение на экране вызова. */
    private val _mergeRefusals = MutableStateFlow(0)
    val mergeRefusals: StateFlow<Int> = _mergeRefusals

    /** Вызов ждёт подтверждения остатка номера после «;». */
    data class PostDialWait(val call: Call, val remaining: String)

    private val _postDialWait = MutableStateFlow<PostDialWait?>(null)
    val postDialWait: StateFlow<PostDialWait?> = _postDialWait

    /**
     * Отправить (send = true) или отбросить остаток номера после «;».
     * Повторная «;» в остатке снова придёт в onPostDialWait.
     */
    fun continuePostDial(send: Boolean) {
        val wait = _postDialWait.value ?: return
        _postDialWait.value = null
        runCatching { wait.call.postDialContinue(send) }
            .onFailure { Logger.w("Call", "postDialContinue не выполнен", it) }
        _revision.value++
    }

    /*
     * ВЫБОР SIM ДЛЯ ИСХОДЯЩЕГО (2.1.0).
     *
     * Было: вызов в состоянии SELECT_PHONE_ACCOUNT («спрашивать каждый
     * раз», звонок из другого приложения или по ссылке tel:) висел
     * без конца — Telecom ждёт, что экран вызова спросит SIM и сообщит
     * выбор через phoneAccountSelected, а мы этого не делали. Стало:
     * экран вызова показывает выбор (SimSelectDialog), отмена кладёт трубку.
     */
    val awaitingAccount: Call?
        get() = CallLines.topLevel(lines)
            .firstOrNull { it.state == Call.STATE_SELECT_PHONE_ACCOUNT && it.key !in choosingByRule }?.key

    /*
     * Карту выбирает правило (2.9.11, OgnelissInCallService.pickAccountByRule): пока
     * ответ готовится, окно выбора на экране вызова не показываем — не мелькнуло бы.
     * Правило не подошло — окно появится, как прежде.
     */
    private val choosingByRule: MutableSet<Call> =
        java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.WeakHashMap()))

    internal fun holdAccountChoice(call: Call) {
        choosingByRule += call
        _revision.value++
    }

    internal fun releaseAccountChoice(call: Call) {
        choosingByRule -= call
        _revision.value++
    }

    /**
     * Аккаунты, которые Telecom предложил для выбора; пусто — взять все свои.
     *
     * С Android 10 список приходит ключом EXTRA_SUGGESTED_PHONE_ACCOUNTS
     * (предложения в том же порядке), старый AVAILABLE_PHONE_ACCOUNTS
     * устарел (предупреждение сборки 2.1.0, 08.11.2026). Старый ключ
     * остаётся запасным: до Android 10 он единственный, а прошивка,
     * которая не кладёт предложений, без него оставила бы окно выбора пустым.
     */
    fun suggestedAccounts(call: Call): List<android.telecom.PhoneAccountHandle> {
        val extras = call.details?.intentExtras ?: return emptyList()
        return runCatching {
            val suggested = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                suggestionsOf(extras)
            } else {
                emptyList()
            }
            suggested.ifEmpty { legacyAccountsOf(extras) }
        }.getOrNull().orEmpty()
    }

    // BundleCompat (2.9.27): сам выбирает типизированное чтение или старое — без своей проверки версии
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.Q)
    private fun suggestionsOf(extras: android.os.Bundle): List<android.telecom.PhoneAccountHandle> =
        androidx.core.os.BundleCompat.getParcelableArrayList(
            extras, Call.EXTRA_SUGGESTED_PHONE_ACCOUNTS, android.telecom.PhoneAccountSuggestion::class.java
        ).orEmpty().map { it.phoneAccountHandle }

    /** Старый ключ — до Android 10 и для прошивок без предложений (см. выше). */
    private fun legacyAccountsOf(extras: android.os.Bundle): List<android.telecom.PhoneAccountHandle> {
        // Устарел только сам ключ (2.9.27): он нужен намеренно, разбор выше
        @Suppress("DEPRECATION")
        val key = Call.AVAILABLE_PHONE_ACCOUNTS
        return androidx.core.os.BundleCompat.getParcelableArrayList(
            extras, key, android.telecom.PhoneAccountHandle::class.java
        ).orEmpty()
    }

    fun selectAccount(call: Call, handle: android.telecom.PhoneAccountHandle) {
        Logger.i("Call", "SIM выбрана на экране вызова")
        runCatching { call.phoneAccountSelected(handle, false) }
            .onFailure { Logger.w("Call", "phoneAccountSelected не выполнен", it) }
    }

    /**
     * ВХОДЯЩИЕ ВЫЗОВЫ (2.7.4): те, что пришли как входящие. Нужны экрану вызова
     * ради своего фона: снятый входящий продолжает показывать снимок входящих,
     * хотя состояние уже не RINGING. Слабые ссылки — ended вызов сам уходит.
     */
    private val incomingCalls: MutableSet<Call> =
        java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.WeakHashMap()))

    /**
     * Пришёл ли вызов как входящий. Направление запоминается в [add], пока
     * вызов ещё звонит; у конференции своего направления нет — берётся
     * направление её участников.
     */
    fun isIncomingCall(call: Call?): Boolean {
        if (call == null) return false
        if (call in incomingCalls) return true
        return runCatching { call.children.any { it in incomingCalls } }.getOrDefault(false)
    }

    /*
     * КОГДА ВЫЗОВ ПОЯВИЛСЯ (2.10.5, живой фон «Стекло и свет»: кольца пульсируют
     * в такт вибрации звонка). Telecom начинает звонить и вибрировать в тот же миг,
     * когда отдаёт вызов службе (onCallAdded → [add]); экран вызова открывается
     * позже, на долю секунды. Такт фона отсчитывается отсюда, а не от экрана.
     * Время — uptimeMillis: часы на стене могут перевести посреди звонка.
     */
    private val addedAt: MutableMap<Call, Long> =
        java.util.Collections.synchronizedMap(java.util.WeakHashMap())

    /** Когда вызов пришёл в приложение (uptimeMillis); null — не через [add]. */
    fun addedAt(call: Call?): Long? = call?.let { addedAt[it] }

    /*
     * НОМЕР ВЫЗОВА (2.12.4, ревью 06) — чтобы кнопка уведомления, шторка «Отклонить с сообщением»
     * и ввод на экране относились к своему вызову, а не к тому, кто оказался текущим. Телефонный
     * номер не годится: с одного номера звонят и дважды подряд. Отсчёт — от часов: после
     * перезапуска процесса старое уведомление не укажет на чужой вызов.
     */
    private val ids: MutableMap<Call, Long> = java.util.WeakHashMap()
    private var lastId = System.currentTimeMillis()

    /** Номер вызова; 0 — вызова нет. */
    fun idOf(call: Call?): Long = if (call == null) NO_CALL else synchronized(ids) { ids.getOrPut(call) { ++lastId } }

    internal fun byId(id: Long): Call? = if (id == NO_CALL) null else _calls.value.firstOrNull { idOf(it) == id }

    const val NO_CALL = 0L

    /** Кнопка относилась к вызову, которого уже нет: экран — перечитать. */
    private fun stale(what: String) {
        Logger.i("Call", "$what: того вызова уже нет — ничего не делаю")
        _revision.value++
    }

    private fun rememberDirection(call: Call) {
        val incoming = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            when (call.details.callDirection) {
                Call.Details.DIRECTION_INCOMING -> true
                Call.Details.DIRECTION_OUTGOING -> false
                // Не определено — как на Android 8–9: по состоянию при появлении
                else -> CallDetailsCompat.state(call) == Call.STATE_RINGING
            }
        } else {
            // До Android 10 направления в Details нет: входящий появляется звонящим
            CallDetailsCompat.state(call) == Call.STATE_RINGING
        }
        if (incoming) incomingCalls += call
    }

    internal fun add(call: Call) {
        // Тот же вызов второй раз — вторая линия с самим собой (2.12.4)
        if (call in _calls.value) return
        addedAt[call] = android.os.SystemClock.uptimeMillis()
        runCatching { rememberDirection(call) }
        call.registerCallback(callback)
        _calls.value = _calls.value + call
        _revision.value++
        // Пришёл уже завершённым — колбэков у него не будет: Telecom не принимает подписку (2.10.3)
        if (CallDetailsCompat.state(call) == Call.STATE_DISCONNECTED) watchRemoval(call)
    }

    /*
     * ЗАВЕРШЁН, А onCallRemoved НЕ ПРИШЁЛ (2.10.3, форум: после сброса
     * собеседником экран «Вызов завершён» не закрывался, а уведомление
     * вызова висело в шторке, пока его не удалят вручную).
     *
     * Всё, что делается в конце вызова, — итоги, журнал, закрытие экрана,
     * снятие уведомления — держалось на одном onCallRemoved. Telecom шлёт
     * его сразу за «завершён», но не всегда: если служба уже отпущена
     * (onUnbind — Telecom отпускает её через пару секунд после конца
     * последнего вызова, и главный поток мог не успеть), колбэк уходит
     * в пустоту. Поэтому каждый завершённый вызов проверяется ещё раз
     * через [REMOVAL_GRACE_MS]: всё ещё в списке — конец разбирается так
     * же, как в onCallRemoved (OgnelissInCallService.endCall). Обычный
     * путь успевает задолго до проверки, и тогда она ничего не делает.
     */
    private const val REMOVAL_GRACE_MS = 1_500L

    private fun watchRemoval(call: Call) {
        main.postDelayed({
            if (call !in _calls.value || CallDetailsCompat.state(call) != Call.STATE_DISCONNECTED) return@postDelayed
            Logger.w("Call", "Telecom не снял завершённый вызов — убираю сам")
            release(call)
        }, REMOVAL_GRACE_MS)
    }

    /** Убрать завершённый вызов самим: конец разбирает служба, а без неё — только из списка. */
    private fun release(call: Call) {
        val owner = service as? OgnelissInCallService
        if (owner != null) owner.endCall(call) else remove(call)
    }

    /** Telecom сообщил, можно ли сейчас добавить вызов (InCallService.onCanAddCallChanged). */
    internal fun canAddCallChanged() {
        _revision.value++
    }

    internal fun remove(call: Call) {
        answerAfterRelease(call)
        call.unregisterCallback(callback)
        dtmf.drop(call)
        // Вызов ушёл, не дождавшись «Отправить», — кнопку снимаем (2.1.0)
        if (_postDialWait.value?.call == call) _postDialWait.value = null
        _calls.value = _calls.value - call
        _revision.value++
    }

    internal fun updateAudio(state: CallAudio?) {
        /*
         * Смена вывода звука — в журнал приложения (1.2.4). Вопрос
         * «вызов сбросился в наушниках — приложение виновато?» по логу
         * было не решить: не было видно ни куда шёл звук, ни когда
         * он переключался. Пишем только смену, не каждое обновление.
         */
        val before = _audioState.value?.route
        if (state != null && state.route != before) CallDiagnostics.logRoute(state)
        _audioState.value = state
    }

    /*
     * ЛИНИИ (2.4.2): все решения о текущем, удержанном и ждущем вызове —
     * в CallLines, без Telecom, с проверками по сценариям (CallLinesTest).
     * Здесь — только перевод объектов Telecom в линии и обратно.
     */
    private val lines: List<Line<Call>>
        get() = _calls.value.map { c ->
            Line(
                key = c,
                state = CallDetailsCompat.state(c),
                hasParent = c.parent != null,
                capabilities = c.details?.callCapabilities ?: 0,
                conferenceable = c.conferenceableCalls.toSet(),
                conference = isConference(c)
            )
        }

    /**
     * Вызов — сама конференция (2.4.3): у неё нет своего номера, на экране
     * и в уведомлении — «Конференция», а не имя последнего собеседника.
     * Свойство PROPERTY_CONFERENCE ставит сеть; участники могут прийти
     * позже самого вызова, поэтому и по ним.
     */
    fun isConference(call: Call): Boolean =
        call.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true || call.children.isNotEmpty()

    /** Текущий вызов: разбор порядка — у CallLines.primary. */
    val primary: Call?
        get() = CallLines.primary(lines)?.key

    /** Вызов на экране: текущий, а нет его — тот, что ещё завершается (CallLines.ending). */
    val onScreen: Call?
        get() = primary ?: CallLines.ending(lines)?.key

    /** Вторая линия — вызов на удержании, пока говорим по первой. */
    val secondary: Call?
        get() = CallLines.secondary(lines)?.key

    /**
     * ВТОРОЙ ВХОДЯЩИЙ ВО ВРЕМЯ РАЗГОВОРА: экран вызова показывает его
     * отдельной плашкой с выбором, что делать с первым.
     */
    val waiting: Call?
        get() = CallLines.waiting(lines)?.key

    val hasIncoming: Boolean
        get() = CallLines.hasIncoming(lines)

    /** Ответить на вызов [id], если он ещё звонит (CallLines.ringing). */
    fun answer(id: Long) {
        val call = CallLines.ringing(lines, byId(id))?.key ?: return stale("answer")
        answered(call)
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /** Кому и когда ответили здесь — отбой чуть позже (2.12.4, HangupControl). */
    private var answeredId = NO_CALL
    private var answeredAt = 0L

    private fun answered(call: Call) {
        answeredId = idOf(call)
        answeredAt = android.os.SystemClock.uptimeMillis()
    }

    /** На этот вызов ответили только что: второе касание «Ответить» трубку не кладёт. */
    fun justAnswered(id: Long): Boolean =
        CallScreenRules.isDoubleTap(answeredId == id, android.os.SystemClock.uptimeMillis() - answeredAt)

    /*
     * Отклонение и завершение по команде ПРИЛОЖЕНИЯ — в журнал (1.2.4):
     * кнопка на экране вызова или в уведомлении. Если вызов завершён,
     * а этой строки перед ним нет, — его завершило не приложение:
     * собеседник, сеть или кнопка гарнитуры (ею управляет система).
     */
    fun reject(id: Long) {
        val call = CallLines.ringing(lines, byId(id))?.key ?: return stale("reject")
        Logger.i("Call", "Отклонён из приложения")
        call.reject(false, null)
    }

    /** Отклонить с сообщением: true — ушло; false — звонящий ещё есть, но текст не принят. */
    fun rejectWithText(id: Long, message: String): Boolean {
        val call = CallLines.ringing(lines, byId(id))?.key ?: return true.also { stale("rejectWithText") }
        if (!canReplyWithText(id)) return false
        return runCatching { call.reject(true, message) }.isSuccess
    }

    /**
     * Звонит ли ещё вызов [id], разрешила ли сеть ответить на него сообщением и есть ли кому:
     * у скрытого номера адреса нет, а возможность сеть иногда указывает и у него (2.12.4, T14).
     */
    fun canReplyWithText(id: Long): Boolean {
        val call = CallLines.ringing(lines, byId(id))?.takeIf { it.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT) }?.key
            ?: return false
        val number = CallDetailsCompat.number(call.details)
        return !number.isNullOrBlank() &&
            !com.ogneliss.dialer.data.NumberPresentation.of(call.details?.handlePresentation, number).hidden
    }

    fun hangup(id: Long) {
        val call = CallLines.endable(lines, byId(id))?.key
        if (call != null) {
            Logger.i("Call", "Завершён из приложения")
            call.disconnect()
            return
        }
        if (primary != null) return stale("hangup")
        /*
         * Живого вызова нет, а экран вызова открыт (2.10.3): в списке остались
         * завершённые — Telecom их не снял (watchRemoval). Было: «Завершить»
         * здесь ничего не делала. Стало: убирает их — экран закрывается,
         * уведомление снимается.
         */
        val stuck = CallLines.ended(lines)
        if (stuck.isNotEmpty()) {
            Logger.w("Call", "«Завершить» без живого вызова — убираю завершённые: ${stuck.size}")
            stuck.forEach { release(it) }
        }
    }

    // ── Второй входящий ─────────────────────────────────────────────────────

    /**
     * Ответить на второй вызов, первый — на удержание.
     *
     * Удерживать первый вручную не нужно: Telecom при ответе на вызов,
     * пока другой активен, сам ставит активный на удержание, если сеть
     * это умеет. Ручной hold() перед answer() на части сетей гонялся бы
     * с системным и оставлял оба вызова на удержании.
     */
    /*
     * СОГЛАСИЕ — НА ТО, ЧТО БЫЛО НА КНОПКЕ (2.12.4). [incoming] и [current] — вызовы, которые
     * человек видел, нажимая. Пока палец летел, звонящий мог смениться, а сеть — отозвать
     * удержание: тогда Telecom, отвечая, завершил бы текущий. Не совпало — не отвечаем,
     * экран перерисуется с новым выбором.
     */
    fun answerWaitingHoldCurrent(incoming: Call) {
        if (waiting != incoming || waitingAnswer != CallLines.WaitingAnswer.HOLD_CURRENT) {
            Logger.w("Call", "«Удержать и ответить»: линии уже другие — не отвечаю")
            _revision.value++
            return
        }
        answered(incoming)
        incoming.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    /** Как отвечать на второй входящий — удержать или завершить текущий (разбор у CallLines.waitingAnswer). */
    val waitingAnswer: CallLines.WaitingAnswer?
        get() = CallLines.waitingAnswer(lines)

    /** Ответ на звонящий завершит текущий разговор (2.12.4) — об этом надо спросить. */
    val answerEndsCurrent: Boolean
        get() = waitingAnswer == CallLines.WaitingAnswer.END_CURRENT

    /**
     * «Ответить» в уведомлении (разбор у CallLines.noticeAnswer).
     *
     * 2.4.3 здесь же и завершала текущий, если удержать его нельзя: человек нажимал
     * обычное «Ответить» и терял собеседника. С 2.12.4 — false: нужен выбор на экране вызова.
     */
    fun answerFromNotice(id: Long): Boolean {
        when (CallLines.noticeAnswer(lines, byId(id))) {
            // Удержит текущий Telecom сам (разбор у answerWaitingHoldCurrent)
            CallLines.NoticeAnswer.ANSWER, CallLines.NoticeAnswer.HOLD_AND_ANSWER -> answer(id)
            CallLines.NoticeAnswer.ASK -> return false
            CallLines.NoticeAnswer.NOTHING -> stale("answer")
        }
        return true
    }

    /** Ответить на второй вызов, первый — завершить. */
    /*
     * «ЗАВЕРШИТЬ И ОТВЕТИТЬ» — ОТВЕТ ПОСЛЕ ЗАВЕРШЕНИЯ (2.3.0, проверка логики
     * двух линий по просьбе автора).
     *
     * Было: disconnect() текущего и сразу answer() второго. Завершение идёт
     * не мгновенно, и Telecom, отвечая на второй, видел первый ещё живым —
     * и пытался поставить его на удержание. На части сетей это давало
     * «удержание не удалось» и второй вызов не принимался. Так же, как
     * в системном диалере Android (AnswerOnDisconnected): завершаем текущий,
     * а отвечаем, когда он перешёл в «завершён»; не дождались за
     * [RELEASE_ANSWER_TIMEOUT_MS] — отвечаем всё равно.
     */
    @Volatile private var releaseThenAnswer: Pair<Call, Call>? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** [current] и [incoming] — те, что были на экране: разбор у [answerWaitingHoldCurrent]. */
    fun answerWaitingEndCurrent(current: Call?, incoming: Call) {
        if (primary != current || waiting != incoming) {
            Logger.w("Call", "«Завершить и ответить»: линии уже другие — ничего не делаю")
            _revision.value++
            return
        }
        when (val decision = CallLines.endAndAnswer(lines)) {
            null -> return
            is CallLines.EndAndAnswer.AnswerNow -> {
                answered(decision.incoming)
                decision.incoming.answer(VideoProfile.STATE_AUDIO_ONLY)
            }
            is CallLines.EndAndAnswer.ReleaseFirst -> {
                Logger.i("Call", "Завершить и ответить: жду завершения текущего")
                releaseThenAnswer = decision.current to incoming
                decision.current.disconnect()
                main.postDelayed({
                    val pending = releaseThenAnswer ?: return@postDelayed
                    if (pending.second == incoming) {
                        releaseThenAnswer = null
                        // Та же проверка, что в answerAfterRelease (2.12.4): второй мог сбросить
                        // сам или быть принят гарнитурой
                        if (CallDetailsCompat.state(incoming) != Call.STATE_RINGING) return@postDelayed
                        Logger.w("Call", "Текущий не завершился вовремя — отвечаю на второй")
                        answered(incoming)
                        runCatching { incoming.answer(VideoProfile.STATE_AUDIO_ONLY) }
                    }
                }, RELEASE_ANSWER_TIMEOUT_MS)
            }
        }
    }

    private fun answerAfterRelease(released: Call) {
        val pending = releaseThenAnswer ?: return
        if (pending.first != released) return
        releaseThenAnswer = null
        if (CallLines.answerAfterRelease(pending, released, CallDetailsCompat.state(pending.second))) {
            answered(pending.second)
            runCatching { pending.second.answer(VideoProfile.STATE_AUDIO_ONLY) }
                .onFailure { Logger.w("Call", "Ответ после завершения не выполнен", it) }
        }
    }

    // ── Удержание ───────────────────────────────────────────────────────────

    /**
     * Можно ли поставить текущий вызов на удержание.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ПРОВЕРЯТЬ
     * ══════════════════════════════════════════════════════════════════════
     * Удержание — услуга сети, и не каждая сеть и не каждый тип вызова
     * её дают (у VoLTE и у экстренных вызовов свои правила). Система
     * сообщает это флагами CAPABILITY_HOLD и CAPABILITY_SUPPORT_HOLD.
     * Без проверки кнопка показывалась всегда и на неподдерживаемой сети
     * молча ничего не делала — выглядело как сломанная кнопка.
     *
     * Уже удержанный вызов снять с удержания можно всегда: иначе человек
     * застрял бы с вызовом, который нельзя вернуть.
     */
    /*
     * 2.3.0: только CAPABILITY_HOLD. Было — ещё и CAPABILITY_SUPPORT_HOLD,
     * а он значит «сеть удержание умеет, но СЕЙЧАС нельзя» (например,
     * у участника конференции): плитка «Удержать» горела, а нажатие ничего
     * не делало. Системный диалер в этом случае плитку гасит.
     */
    /** Разбор — у CallLines.canHold. */
    val canHold: Boolean
        get() = CallLines.canHold(lines)

    fun toggleHold() {
        when (val action = CallLines.holdAction(lines)) {
            is CallLines.HoldAction.Hold -> action.key.hold()
            is CallLines.HoldAction.Unhold -> action.key.unhold()
            null -> Unit
        }
    }

    // ── Две линии ───────────────────────────────────────────────────────────

    /**
     * Переключение между двумя линиями.
     *
     * Если текущий вызов — конференция, у которой сеть умеет переключаться
     * сама (CAPABILITY_SWAP_CONFERENCE), просим её: так делают сети, где
     * вторая линия живёт внутри конференции. Иначе — вручную: текущий
     * на удержание, удержанный обратно.
     */
    /*
     * ПЕРЕКЛЮЧИТЬ ЛИНИИ (2.3.0).
     *
     * Было: hold() текущего и сразу unhold() удержанного. Но Telecom,
     * снимая вызов с удержания, сам ставит на удержание активный
     * (CallsManager.unholdCall) — и выходило два запроса удержания подряд.
     * На IMS (VoLTE) второй отклоняется («удержание уже идёт»), и обе линии
     * могли остаться на удержании. Теперь — только unhold(): удержание
     * текущего и «обмен» для сети делает Telecom, как в системном диалере.
     */
    /** Переключить можно: обе линии соединены (разбор у CallLines.swap). */
    val canSwap: Boolean
        get() = CallLines.canSwap(lines)

    fun swapCalls() {
        when (val action = CallLines.swap(lines)) {
            is CallLines.Swap.Conference -> action.key.swapConference()
            is CallLines.Swap.Unhold -> action.key.unhold()
            null -> Unit
        }
    }

    /**
     * Можно ли объединить две линии.
     *
     * Разные сети объединяют по-разному, и система сообщает, какой путь
     * открыт. Раньше кнопка «Объединить» показывалась всегда, когда линий
     * две, и на сети без конференций молча не работала.
     */
    val canMerge: Boolean
        get() = CallLines.canMerge(lines)

    /**
     * Объединить в конференцию. Порядок — по документации Telecom, разбор
     * у CallLines.merge: указаны друг у друга — conference(); вызов сам
     * собирает конференцию — mergeConference(); иначе всё равно conference().
     */
    fun merge() {
        when (val action = CallLines.merge(lines)) {
            is CallLines.Merge.Conference -> action.key.conference(action.with)
            is CallLines.Merge.MergeConference -> action.key.mergeConference()
            null -> Unit
        }
    }

    // ── Новый вызов во время разговора ──────────────────────────────────────

    /**
     * Можно ли набрать ещё один номер, не прерывая разговор.
     *
     * Условия: текущий вызов идёт (не звонит и не набирается), его можно
     * удержать — иначе новому вызову некуда деть первый — и второй линии
     * ещё нет: большинство сетей держат две линии, третью не дают.
     */
    /*
     * 2.3.0: и ответ Telecom (InCallService.canAddCall): он учитывает
     * экстренный вызов, предел вызовов и ограничения сети — без этого
     * «Добавить» горело, а набранный номер Telecom отклонял.
     */
    val canAddCall: Boolean
        get() {
            val telecomAllows = runCatching { service?.canAddCall() }.getOrNull() ?: true
            return CallLines.canAddCall(lines, telecomAllows)
        }

    // ── Конференция ─────────────────────────────────────────────────────────

    /** Участники текущей конференции; пусто, если это обычный вызов. */
    val conferenceParticipants: List<Call>
        get() = primary?.children.orEmpty()

    /**
     * Отключить участника конференции.
     *
     * Только если сеть позволяет (CAPABILITY_DISCONNECT_FROM_CONFERENCE):
     * иначе disconnect() у участника на части сетей кладёт трубку всей
     * конференции.
     */
    fun canDropParticipant(child: Call): Boolean =
        child.details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)

    /*
     * Оба действия — только с участником конференции, что на экране (2.12.4, ревью 06): он мог
     * уже выйти из неё сам или уйти «поговорить отдельно», а disconnect() тогда оборвал бы
     * обычный разговор.
     */
    fun dropParticipant(child: Call) {
        if (child !in conferenceParticipants) return stale("dropParticipant")
        if (canDropParticipant(child)) child.disconnect()
    }

    /** Поговорить с участником отдельно: остальные уходят на удержание. */
    fun canSplitParticipant(child: Call): Boolean =
        child.details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)

    fun splitParticipant(child: Call) {
        if (child !in conferenceParticipants) return stale("splitParticipant")
        if (canSplitParticipant(child)) child.splitFromConference()
    }

    /** Тоны клавиш: длятся, пока клавиша нажата, и принадлежат одной линии (DtmfTone). */
    private val dtmf = DtmfTone<Call>(
        start = { call, c -> runCatching { call.playDtmfTone(c) }.onFailure { Logger.w("Call", "Тон не отправлен", it) } },
        stop = { call -> runCatching { call.stopDtmfTone() } },
        now = { android.os.SystemClock.uptimeMillis() },
        later = { ms, action -> main.postDelayed(action, ms) }
    )

    /** Клавиша нажата; false — линии [id] уже нет, тон не ушёл. */
    fun pressDtmf(id: Long, c: Char): Boolean {
        val call = CallLines.endable(lines, byId(id))?.key ?: return false
        dtmf.press(call, c)
        return true
    }

    fun releaseDtmf(c: Char) = dtmf.release(c)

    fun setMuted(muted: Boolean) { service?.setMuted(muted) }

    /**
     * Звук: выбор источника и переключение — у сервиса (CallAudioRouter, 2.10.0).
     * Берётся у service, а не хранится отдельно: вторая статическая ссылка на объект
     * с сервисом внутри — лишний повод для предупреждения об утечке (разбор у service).
     */
    private val audioRouter: CallAudioRouter?
        get() = (service as? OgnelissInCallService)?.audioRouter

    /**
     * Переключение маршрута звука (CallAudioState.ROUTE_*). С 2.10.0 на Android 14+ —
     * через конечные точки (requestCallEndpointChange), на 8–13 — как раньше,
     * setAudioRoute: разбор в CallAudioRouter.
     */
    fun setAudioRoute(route: Int) { audioRouter?.selectRoute(route) }

    /**
     * Звук — на эту гарнитуру Bluetooth (2.9.30, Б4: меню «куда идёт звук» с гарнитурами
     * по именам). Ключ — из CallAudio.bluetooth.
     */
    fun selectBluetooth(key: String) { audioRouter?.selectBluetooth(key) }

    val isMuted: Boolean get() = _audioState.value?.isMuted == true
    val isSpeakerOn: Boolean get() = _audioState.value?.speakerOn == true
    val isBluetoothAvailable: Boolean
        get() = _audioState.value?.supports(CallAudioState.ROUTE_BLUETOOTH) == true

    /** «Завершить и ответить»: сколько ждать завершения текущего. */
    private const val RELEASE_ANSWER_TIMEOUT_MS = 2_000L
}
