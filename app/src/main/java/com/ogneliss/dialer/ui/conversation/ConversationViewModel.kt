package com.ogneliss.dialer.ui.conversation

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.SmsMessage
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.Immutable
import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.CallLogSource
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.SimRepository
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.data.db.SmsDraftDao
import com.ogneliss.dialer.data.db.SmsDraftEntity
import com.ogneliss.dialer.data.db.StarredSmsDao
import com.ogneliss.dialer.data.db.StarredSmsEntity
import com.ogneliss.dialer.di.ApplicationScope
import com.ogneliss.dialer.di.IoDispatcher
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.sms.SmsCard
import com.ogneliss.dialer.sms.SmsQueue
import com.ogneliss.dialer.sms.SmsSettings
import com.ogneliss.dialer.sms.smsPinKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.MessageNotifications
import com.ogneliss.dialer.sms.MessageStore
import com.ogneliss.dialer.sms.MmsDownloads
import com.ogneliss.dialer.sms.MmsTransport
import com.ogneliss.dialer.sms.SmsRole
import com.ogneliss.dialer.sms.SmsSender
import com.ogneliss.dialer.util.PermissionGuard
import com.ogneliss.dialer.util.PhoneFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * ПЕРЕПИСКА (2.0.0) — состояние экрана ConversationScreen.
 *
 * Диалер — приложение SMS по умолчанию: вся история из хранилища,
 * входящие появляются сами (наблюдение MessageStore.changes), открытая
 * переписка отмечается прочитанной, можно MMS с картинками.
 *
 * 2.1.0: режима «только отправка» без роли SMS больше нет (было:
 * «Писать SMS в диалере» — сообщения, отправленные за этот раз, плашка
 * «сделать приложением SMS», окно SEND_SMS). Без роли экран передаёт
 * переписку приложению SMS человека и закрывается (ConversationScreen).
 *
 * Черновик переживает поворот (SavedStateHandle). Номер карты: из
 * намерения («Написать с SIM 2»), иначе карта последнего сообщения
 * переписки, иначе карта SMS по умолчанию.
 *
 * ── 2.2.0 ──────────────────────────────────────────────────────────────────
 * • Черновик — ещё и в базе (sms_drafts): переживает закрытие экрана,
 *   в списке SMS — «Черновик: …». Пишется с задержкой после набора,
 *   в области приложения: закрытый экран запись не обрывает.
 * • Отправка через очередь (SmsQueue): с «Отменить» на несколько секунд
 *   (настройка «Отмена отправки») или на выбранное время («Отправить
 *   позже» — долгое нажатие на «Отправить»). MMS с картинками — сразу.
 * • Избранное — копии отмеченных сообщений (sms_starred).
 * • Звонки с собеседником — в ленте между сообщениями, с номером SIM.
 *
 * ── 2.11.0: БЕСЕДА С ЧЕЛОВЕКОМ (docs/CONVERSATION_CONCEPT.md) ──────────────
 * Автор: «диалер превратим в мессенджер, но оставим упор на звонок и выбор
 * номера и собственной SIM». Экран переписки стал беседой — в него ведут
 * журнал, контакты, поиск, заметки, напоминания и список SMS:
 * • номера человека — из книги ([UiState.numbers]); лента — SMS всех его
 *   нитей и звонки по всем номерам, а не одной нити по одному номеру;
 * • выбранный номер ([UiState.target]) — на него звонок и SMS; карта —
 *   одна на звонок и SMS ([UiState.subId]); выбранная явно ([UiState.simChosen])
 *   уходит в звонок, иначе звонок идёт обычным путём (SimRouter);
 * • звонки — всегда, без настройки «Звонки в переписке» и без отсечки
 *   «не старше первого сообщения»: звонок — главное в беседе;
 * • без роли SMS беседа открывается: лента звонков, а «Написать» передаёт
 *   номер и карту приложению SMS человека ([handOff]).
 */
@HiltViewModel
class ConversationViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    @ApplicationContext private val app: Context,
    private val sims: SimRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val callLog: CallLogSource,
    private val prefs: Prefs,
    private val drafts: SmsDraftDao,
    private val starredDao: StarredSmsDao,
    private val queue: SmsQueue,
    @ApplicationScope private val appScope: CoroutineScope,
    /** Карта по номеру и «Карта для звонков и SMS» (2.11.0): какую SIM показать до выбора. */
    private val simRouter: SimRouter
) : ViewModel() {

    private companion object {
        const val TAG = "Conversation"
        const val KEY_DRAFT = "draft"
        const val KEY_DRAFT_SEEDED = "draft_seeded"
        /** Картинок в одном MMS: больше операторы часто не пропускают по размеру. */
        const val MAX_IMAGES = 3
        /** Черновик в базу — после паузы в наборе, не на каждую букву. */
        const val DRAFT_SAVE_DELAY_MS = 600L
        /** Звонков в ленте — последние по каждому номеру человека (2.11.0: было 100 на нить). */
        const val CALLS_LIMIT = 150
        /** Звонков в классической переписке — последние (2.2.0): дальше ленту листают ради сообщений. */
        const val CLASSIC_CALLS_LIMIT = 100
    }

    /** Звонок в ленте переписки (2.2.0). */
    @Immutable
    data class CallEvent(
        val id: Long,
        val type: CallType,
        val date: Long,
        val durationSec: Long,
        /** Слот SIM при двух картах; null — одна карта или неизвестно. */
        val simSlot: Int?,
        /** Номер звонка (2.11.0): у человека их бывает несколько; касание — перезвонить на него. */
        val number: String = ""
    ) {
        val key: String get() = "call:$id"
    }

    /**
     * Номер человека (2.11.0): из книги — с подписью («Мобильный»), открытый
     * номер вне книги — без неё. [key] — smsPinKey: «8 912…» и «+7 912…» — один.
     * [type] — тип номера в книге (Phone.TYPE_…, 2.11.6: значок у номера); null — вне книги.
     * [primary] — основной номер контакта (2.12.0, разбор у PrimaryNumber): галочка на панели.
     */
    @Immutable
    data class PersonNumber(
        val value: String,
        val label: String?,
        val key: String,
        val type: Int? = null,
        val primary: Boolean = false
    )

    /** SMS в очереди (2.2.0): ждёт окна «Отменить» или выбранного времени. */
    @Immutable
    data class Queued(val id: Long, val body: String, val atMillis: Long, val scheduled: Boolean)



    val address: String = savedState.get<String>(ConversationRequest.ARG_ADDRESS).orEmpty()

    /** Текст и карта из намерения — их получит приложение SMS, если роли нет (2.1.0). */
    val initialBody: String? = savedState.get<String>(ConversationRequest.ARG_BODY)?.takeIf { it.isNotEmpty() }
    val requestedSubId: Int? = savedState.get<Int>(ConversationRequest.ARG_SUB)?.takeIf { it >= 0 }

    /** Сообщение, к которому прокрутить (2.2.0: найдено поиском, из избранного). */
    val focusKey: String? = savedState.get<String>(ConversationRequest.ARG_MSG)?.takeIf { it.isNotEmpty() }

    /** Ключ переписки для черновика и очереди: «8 912…» и «+7 912…» — одна. */
    private val draftKey: String = smsPinKey(address)
    private var draftJob: Job? = null

    data class UiState(
        val title: String,
        /** Номер под именем; null — имени нет, заголовок и есть номер. */
        val subtitle: String? = null,
        val photoUri: String? = null,
        /** Номер можно набрать — у буквенного отправителя («Bank») нельзя. */
        val dialable: Boolean = true,
        /** От старых к новым. */
        val messages: List<Message> = emptyList(),
        val loading: Boolean = true,
        val isDefaultSms: Boolean = false,
        /** Оператор разрешает MMS на выбранной карте — можно прикрепить картинку (2.1.0). */
        val mmsEnabled: Boolean = true,
        val sims: List<SimSlot> = emptyList(),
        val subId: Int? = null,
        val draft: String = "",
        val images: List<Uri> = emptyList(),
        val sending: Boolean = false,
        /** Сколько SMS уйдёт (2.12.0: цифрой на «Отправить», когда больше одной). */
        val parts: Int = 1,
        /** Звонки в ленте (2.2.0): от старых к новым, по всем номерам человека (2.11.0). */
        val calls: List<CallEvent> = emptyList(),
        /** Номера человека (2.11.0): из книги, иначе один открытый номер; у буквенного — пусто. */
        val numbers: List<PersonNumber> = emptyList(),
        /** Выбранный номер (2.11.0): на него звонок и SMS. Сначала — открытый. */
        val target: String = "",
        /** Контакт из книги (2.11.0); null — номера в книге нет. */
        val contactId: Long? = null,
        /** Карту выбрали в беседе или она пришла в намерении (2.11.0): уходит и в звонок. */
        val simChosen: Boolean = false,
        /** Очередь отправки этой переписки (2.2.0). */
        val queued: List<Queued> = emptyList(),
        /** Ключи избранных сообщений (2.2.0). */
        val starred: Set<String> = emptySet(),
        /** Вопрос «С какой SIM написать?» (2.12.4); null — спрашивать нечего. */
        val askSim: SimAsk? = null
    )

    private val dialableAddress = address.any { it.isDigit() } && address.none { it.isLetter() }

    /** Удаление сообщений с «Отменить» (2.11.14): разбор у MessageDeletes. До init: лента читается уже там. */
    private val deletes: MessageDeletes = MessageDeletes(app, io) { refresh() }

    private val _state = MutableStateFlow(
        UiState(
            title = PhoneFormatter.format(address),
            dialable = dialableAddress,
            draft = savedState.get<String>(KEY_DRAFT).orEmpty(),
            // Роль известна сразу: строка ввода не мигает «Написать» → поле (2.11.0)
            isDefaultSms = runCatching { SmsRole.isDefault(app) }.getOrDefault(false),
            numbers = if (dialableAddress) listOf(PersonNumber(address, null, smsPinKey(address))) else emptyList(),
            target = address,
            simChosen = requestedSubId != null
        )
    )
    val state: StateFlow<UiState> = _state

    /** Размер текста SMS в переписке (2.8.5, настройка «Размер текста SMS»). */
    val smsTextScale: StateFlow<Float> = prefs.smsTextScale
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, 1f)

    /** Недавние смайлы панели строки ввода (2.11.6). */
    val recentEmoji: StateFlow<List<String>> = prefs.recentEmoji
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Смайл выбран в панели — в недавние; запись переживёт закрытие беседы. */
    fun rememberEmoji(emoji: String) {
        appScope.launch { prefs.addRecentEmoji(emoji) }
    }

    /**
     * Нити переписки со всеми номерами человека (2.11.0); null — искать. Пустой
     * результат не запоминается: первое SMS создаст нить, и следующее чтение её найдёт.
     */
    @Volatile private var threadIds: List<Long>? = null

    /** Номера человека прочитаны из книги (или читать нечего): лента ждёт их (2.11.0). */
    private val contactReady = CompletableDeferred<Unit>()

    /**
     * Классическая переписка (2.11.2, по умолчанию): одна нить открытого номера, звонки —
     * по настройке «Звонки в переписке» и не старше первого сообщения, как до 2.11.0.
     * false — беседа («Журнал как мессенджер»): все номера человека и все звонки.
     * Читается до первой ленты (contactReady).
     */
    @Volatile private var classic = true

    /** Ключи номеров человека — для очереди отправки (2.11.0: SMS на любой его номер). */
    private val numberKeys = MutableStateFlow(setOf(draftKey))
    /** Карта из настроек — [predictedSub]; null — не выбрана. */
    @Volatile private var predictedSubId: Int? = null

    init {
        // Текст из намерения («Поделиться», sms:…?body=) — один раз, не поверх черновика
        if (savedState.get<Boolean>(KEY_DRAFT_SEEDED) != true) {
            savedState[KEY_DRAFT_SEEDED] = true
            savedState.get<String>(ConversationRequest.ARG_BODY)?.takeIf { it.isNotEmpty() }?.let(::onDraft)
        }
        viewModelScope.launch {
            try {
                classic = !runCatching { prefs.flow(SwitchSetting.CONVERSATION_JOURNAL).first() }.getOrDefault(false)
                loadContact()
            } finally {
                contactReady.complete(Unit)
            }
        }
        viewModelScope.launch {
            val slots = runCatching { sims.slotsAsync() }.getOrDefault(emptyList())
            val requested = requestedSubId
            _state.update { it.copy(sims = slots) }
            // «Карта для звонков и SMS» (2.9.1), запомненная или по правилу — как у звонка из журнала
            val predicted = predictedSub(address)
            predictedSubId = predicted
            _state.update {
                // Переписка ещё читается — карту последнего сообщения выберет refresh()
                val fallback = if (!it.loading && slots.size > 1) SmsSender.defaultSubId(app) else null
                // Выбрали на панели, пока читали настройки, — выбор главнее
                if (it.simChosen && it.subId != null) it else it.copy(subId = requested ?: predicted
                    ?: SmsCard.ofLast(it.subId, slots.map { s -> s.subscriptionId }) ?: fallback)
            }
        }
        // Черновик из базы (2.2.0) — если экран открыт заново, а не повёрнут, и текста из намерения нет
        if (savedState.get<String>(KEY_DRAFT) == null && initialBody == null) {
            viewModelScope.launch {
                val saved = withContext(io) { runCatching { drafts.get(draftKey) }.getOrNull() }?.body
                if (!saved.isNullOrEmpty() && _state.value.draft.isEmpty()) {
                    savedState[KEY_DRAFT] = saved
                    _state.update { it.copy(draft = saved, parts = smsParts(saved)) }
                }
            }
        }
        viewModelScope.launch {
            // 2.11.0: очередь — по всем номерам человека: SMS могли уйти на второй номер
            queue.all().combine(numberKeys) { list, keys ->
                // Отправляемые (пометка, 2.4.2) не показываются: они уже уходят, отменить нельзя
                com.ogneliss.dialer.sms.SmsQueueRules.waiting(list)
                    .filter { it.addressKey in keys }.map { Queued(it.id, it.body, it.atMillis, it.scheduled) }
            }.collect { q -> _state.update { it.copy(queued = q) } }
        }
        viewModelScope.launch {
            starredDao.all().map { list -> list.mapTo(HashSet()) { it.msgKey } }
                .collect { keys -> _state.update { it.copy(starred = keys) } }
        }
        refresh()
        observe()
    }

    @OptIn(FlowPreview::class)
    private fun observe() = viewModelScope.launch {
        MessageStore.changes(app).debounce(250).collect { reload(full = false) }
    }

    /** Перечитать переписку, звонки и права; отметить прочитанным. */
    fun refresh() = reload(full = true)

    /**
     * [full] — заново найти нити номеров человека (возврат на экран).
     * Изменения хранилища SMS (новое сообщение) пересчёта не требуют, если нити
     * уже найдены: нить с другим номером того же человека появляется редко,
     * а поиск нитей — чтение таблицы всех нитей телефона.
     */
    private fun reload(full: Boolean) = viewModelScope.launch {
        contactReady.await()
        if (full) threadIds = null
        val isDefault = SmsRole.isDefault(app)
        val mms = withContext(io) { MmsTransport.isEnabled(app, _state.value.subId) }
        val messages = withContext(io) {
            if (!SmsRole.canRead(app)) return@withContext emptyList()
            /*
             * 2.11.0: нити всех номеров человека — только существующие (MessageStore.threadsWith).
             * Было: threadIdOf — он создаёт нить, а беседу теперь открывает и журнал: у каждого
             * номера, которому звонили, появлялась бы пустая нить в хранилище SMS.
             */
            val ids = threadIds ?: findThreads(isDefault).also { if (it.isNotEmpty()) threadIds = it }
            val list = ids.flatMap { MessageStore.thread(app, it) }
                .distinctBy { it.key }
                .sortedBy { it.date }
            // Открытая переписка — прочитана; уведомление о ней больше не нужно
            ids.forEach { id ->
                if (list.any { it.threadId == id && !it.outgoing && !it.read }) {
                    MessageStore.markRead(app, id)
                    MessageNotifications.cancel(app, id)
                }
            }
            list
        }
        val calls = loadCalls(messages)
        _state.update { s ->
            s.copy(
                messages = deletes.visible(messages),
                calls = calls,
                loading = false,
                isDefaultSms = isDefault,
                mmsEnabled = mms,
                // Карта по умолчанию — карта последнего сообщения переписки, иначе
                // карта SMS из настроек Android (при двух SIM — видно в строке ввода)
                subId = s.subId ?: predictedSubId
                    ?: SmsCard.ofLast(messages.lastOrNull { it.subId != null }?.subId, s.sims.map { it.subscriptionId })
                    ?: if (s.sims.size > 1) SmsSender.defaultSubId(app) else null
            )
        }
    }

    fun onDraft(text: String) {
        savedState[KEY_DRAFT] = text
        _state.update { it.copy(draft = text, parts = smsParts(text)) }
        persistDraft(text, DRAFT_SAVE_DELAY_MS)
    }

    /** Черновик в базу (2.2.0): пустой — удалить. Область приложения — экран может закрыться. */
    private fun persistDraft(text: String, wait: Long) {
        draftJob?.cancel()
        draftJob = appScope.launch {
            if (wait > 0) delay(wait)
            withContext(io) {
                runCatching {
                    if (text.isBlank()) drafts.delete(draftKey)
                    else drafts.upsert(SmsDraftEntity(draftKey, text, System.currentTimeMillis()))
                }.onFailure { Logger.w(TAG, "Черновик не сохранён", it) }
            }
        }
    }

    /** Поле ввода очищено после отправки — и черновик в базе. */
    private fun clearDraft() {
        savedState[KEY_DRAFT] = ""
        _state.update { it.copy(draft = "", images = emptyList(), parts = 1, sending = false) }
        persistDraft("", 0)
    }

    fun addImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _state.update { it.copy(images = (it.images + uris).distinct().take(MAX_IMAGES)) }
    }

    fun removeImage(uri: Uri) = _state.update { it.copy(images = it.images - uri) }

    /**
     * Выбор номера человека (2.11.0): на него — звонок и SMS. Карту, не выбранную
     * явно, подбираем заново: у второго номера может быть своя запомненная.
     */
    fun selectNumber(value: String) {
        if (value == _state.value.target) return
        _state.update { it.copy(target = value) }
        if (_state.value.simChosen) return
        viewModelScope.launch {
            val predicted = predictedSub(value) ?: return@launch
            if (!_state.value.simChosen) selectSimInternal(predicted)
        }
    }

    /**
     * Карта для звонка из беседы (2.11.0): выбранная явно — её слот, иначе −1:
     * звонок идёт обычным путём (Карта для звонков, запомненная, правило, вопрос).
     */
    fun callSlot(): Int {
        val s = _state.value
        if (!s.simChosen) return -1
        return s.sims.firstOrNull { it.subscriptionId == s.subId }?.slotIndex ?: -1
    }

    /**
     * «Написать» без роли SMS (2.11.0): номер, текст и карта — приложению SMS
     * человека. Своя ссылка sms: вернулась бы сюда же (ExternalApps.sms).
     */
    fun handOff(): Boolean {
        val s = _state.value
        return SmsRole.handOff(app, s.target.ifBlank { address }, s.draft.takeIf { it.isNotBlank() }, s.subId?.takeIf { it >= 0 })
    }

    fun selectSim(subId: Int) {
        _state.update { it.copy(simChosen = true) }
        selectSimInternal(subId)
    }

    private fun selectSimInternal(subId: Int) {
        _state.update { it.copy(subId = subId) }
        // MMS разрешает оператор карты — другая карта, другой ответ
        viewModelScope.launch {
            val mms = withContext(io) { MmsTransport.isEnabled(app, subId) }
            _state.update { it.copy(mmsEnabled = mms) }
        }
    }

    /**
     * Отправить черновик: с картинками — MMS (только приложение SMS), иначе SMS.
     *
     * 2.1.0: не ушло — без сообщения «Не отправлено» внизу экрана (правило
     * автора: не показывать ошибок): черновик остаётся в поле, записанное
     * в хранилище неотправленное — пузырём с повтором. Без роли SMS
     * не отправляет вовсе: экран передаёт переписку приложению SMS.
     */
    fun send() {
        val s = _state.value
        val text = s.draft.trim()
        if (s.sending || (text.isEmpty() && s.images.isEmpty())) return
        if (!SmsRole.isDefault(app)) {
            Logger.w(TAG, "Отправка без роли SMS пропущена")
            return
        }
        withCard(s.subId, ::sendNow)
    }

    private fun sendNow(subId: Int?) {
        // Поле — заново: пока спрашивали о карте, текст могли поправить или уже отправить
        val s = _state.value
        val text = s.draft.trim()
        if (s.sending || (text.isEmpty() && s.images.isEmpty())) return
        /*
         * ОТМЕНА ОТПРАВКИ (2.2.0): текст — в очередь на несколько секунд,
         * поле сразу пустое, под пузырём «Отменить». MMS — сразу: картинки
         * в очередь не кладутся (это ссылки на файлы, они могут исчезнуть).
         */
        val undo = SmsSettings.undoSeconds(app)
        if (s.images.isEmpty() && undo > 0) {
            clearDraft()
            viewModelScope.launch {
                queue.enqueue(s.target.ifBlank { address }, text, subId, System.currentTimeMillis() + undo * 1000L, scheduled = false)
            }
            return
        }
        _state.update { it.copy(sending = true) }
        viewModelScope.launch {
            val ok = withContext(io) {
                // 2.11.0: на выбранный номер человека
                val to = s.target.ifBlank { address }
                if (s.images.isNotEmpty() && s.mmsEnabled) {
                    MmsTransport.send(app, to, text, s.images, subId)
                } else {
                    SmsSender.send(app, to, text, subId)
                }
            }
            Logger.i(TAG, if (ok) "Сообщение отправляется" else "Сообщение не отправлено — черновик оставлен")
            if (ok) {
                clearDraft()
            } else {
                _state.update { it.copy(sending = false) }
            }
            refresh()
        }
    }

    /**
     * ОТПРАВИТЬ ПОЗЖЕ (2.2.0): текст — в очередь на [atMillis]. Картинки
     * не откладываются (MMS — сразу), поэтому с ними кнопка не предлагается.
     */
    fun sendLater(atMillis: Long) {
        val s = _state.value
        val text = s.draft.trim()
        if (text.isEmpty() || s.images.isNotEmpty() || !SmsRole.isDefault(app)) return
        withCard(s.subId) { subId ->
            clearDraft()
            viewModelScope.launch { queue.enqueue(s.target.ifBlank { address }, text, subId, atMillis, scheduled = true) }
        }
    }

    /** Что сделать, когда карту выберут: отправить, отложить, повторить. */
    private var afterSim: ((Int?) -> Unit)? = null

    /**
     * Карта — до отправки (2.12.4, SmsCard): известна и на месте — [then] сразу, иначе вопрос.
     * Текст до ответа остаётся в поле.
     */
    private fun withCard(wanted: Int?, then: (Int?) -> Unit) {
        viewModelScope.launch {
            when (val card = withContext(io) { SmsSender.pick(app, wanted) }) {
                is SmsCard.Pick.Use -> then(card.subId)
                SmsCard.Pick.Ask -> {
                    val slots = runCatching { sims.freshSlots() }.getOrDefault(emptyList())
                    afterSim = then
                    _state.update { it.copy(sims = slots, askSim = SimAsk(slots, missing = wanted != null && wanted != -1)) }
                }
            }
        }
    }

    fun answerSim(subId: Int) {
        val then = afterSim
        dismissSim()
        selectSim(subId)
        then?.invoke(subId)
    }

    fun dismissSim() {
        afterSim = null
        _state.update { it.copy(askSim = null) }
    }

    /** «Отменить»: убрать из очереди, текст — обратно в поле (к уже набранному). */
    fun cancelQueued(id: Long) {
        viewModelScope.launch {
            val entry = queue.cancel(id) ?: return@launch
            val current = _state.value.draft
            onDraft(if (current.isBlank()) entry.body else entry.body + "\n" + current)
        }
    }

    /** «Отправить сейчас» — отложенное, не дожидаясь срока. */
    fun sendQueuedNow(id: Long) {
        viewModelScope.launch { queue.sendNow(id) }
    }

    /** Отметить или снять избранное (2.2.0). */
    fun star(messages: List<Message>, on: Boolean) {
        if (messages.isEmpty()) return
        appScope.launch(io) {
            runCatching {
                if (on) {
                    val now = System.currentTimeMillis()
                    starredDao.upsert(messages.map {
                        StarredSmsEntity(it.key, it.address.ifBlank { address }, it.body, it.date, it.outgoing, now)
                    })
                } else {
                    starredDao.delete(messages.map { it.key })
                }
            }.onFailure { Logger.w(TAG, "Избранное не изменено", it) }
        }
    }

    fun deleteWithUndo(messages: List<Message>): Pair<() -> Unit, () -> Unit>? = deletes.start(messages)

    /**
     * Звонки в ленту (2.2.0; 2.11.0 — по всем номерам человека, всегда и без отсечки
     * «не старше первого сообщения»: в беседе звонок — главное). У буквенного
     * отправителя звонков нет.
     */
    private suspend fun loadCalls(messages: List<Message>): List<CallEvent> {
        val s = _state.value
        if (!s.dialable) return emptyList()
        /*
         * Классическая переписка (2.2.0–2.10.10, 2.11.2): по настройке «Звонки в переписке»,
         * только открытый номер и не старше первого сообщения — иначе давняя история
         * звонков вытеснила бы переписку.
         */
        if (classic) {
            if (messages.isEmpty()) return emptyList()
            if (!runCatching { prefs.flow(SwitchSetting.SMS_CALLS_IN_THREAD).first() }.getOrDefault(true)) return emptyList()
            val oldest = messages.first().date
            return withContext(io) {
                runCatching { callLog.historyFor(address, CLASSIC_CALLS_LIMIT) }.getOrDefault(emptyList())
                    .filter { it.date >= oldest }
                    .map { CallEvent(it.id, it.type, it.date, it.durationSec, sims.slotForAccountId(it.phoneAccountId), it.number) }
                    .sortedBy { it.date }
            }
        }
        val numbers = s.numbers.map { it.value }.ifEmpty { listOf(address) }
        return withContext(io) {
            numbers.flatMap { n -> runCatching { callLog.historyFor(n, CALLS_LIMIT) }.getOrDefault(emptyList()) }
                .distinctBy { it.id }
                .map { CallEvent(it.id, it.type, it.date, it.durationSec, sims.slotForAccountId(it.phoneAccountId), it.number) }
                .sortedBy { it.date }
        }
    }

    /**
     * Нити переписки со всеми номерами человека (2.11.0). Буквенный отправитель
     * («Bank») — по таблице нитей, а если она пуста — нитью по адресу, как до 2.11.0
     * (её открывает только раздел SMS, где переписка уже есть).
     */
    private fun findThreads(isDefault: Boolean): List<Long> {
        // Классическая переписка (2.11.2): нить открытого номера, как до 2.11.0 (её открывает раздел SMS)
        if (classic) {
            return if (isDefault) listOfNotNull(MessageStore.threadIdOf(app, address))
            else runCatching { MessageStore.threadsWith(app, listOf(address)) }.getOrDefault(emptyList())
        }
        val values = (listOf(address) + _state.value.numbers.map { it.value }).distinct()
        val found = runCatching { MessageStore.threadsWith(app, values) }
            .onFailure { Logger.w(TAG, "Нити переписки не найдены", it) }.getOrDefault(emptyList())
        if (found.isNotEmpty() || dialableAddress || !isDefault) return found
        return listOfNotNull(MessageStore.threadIdOf(app, address))
    }

    /**
     * Какую карту показать, пока её не выбрали (2.11.0) — так же, как звонок из журнала:
     * «Карта для звонков и SMS», запомненная для номера, правило «Карты по номеру».
     * null — решать нечему: для SMS — карта последнего сообщения, для звонка — вопрос.
     * [SmsCard.GONE] — карта выбрана, но её нет.
     */
    private suspend fun predictedSub(number: String): Int? {
        if (number.isBlank()) return null
        return when (val route = runCatching { simRouter.route(number, voice = false) }.getOrNull()) {
            is SimRouter.Route.Card -> _state.value.sims.firstOrNull { it.slotIndex == route.slot }?.subscriptionId
            is SimRouter.Route.Ask -> SmsCard.GONE
            else -> null
        }
    }

    /**
     * «MMS не загружено — нажмите, чтобы загрузить» (2.1.0): скачать сейчас.
     * Скачается — строка сама сменится сообщением (наблюдение за хранилищем).
     */
    fun downloadMms(message: Message) {
        if (!message.isMms || message.status != Message.Status.NOT_DOWNLOADED || message.id <= 0) return
        viewModelScope.launch {
            val started = withContext(io) { MmsDownloads.downloadFromInbox(app, message.id) }
            Logger.i(TAG, if (started) "MMS скачивается по касанию" else "MMS по касанию не скачать — нет адреса")
        }
    }

    /** Повторить неотправленное: старое удаляется, уходит новое. */
    fun retry(message: Message) {
        if (message.isMms || message.body.isBlank()) return
        withCard(message.subId ?: _state.value.subId) { subId ->
            viewModelScope.launch {
                val ok = withContext(io) {
                    SmsSender.send(app, message.address.ifBlank { address }, message.body, subId).also { sent ->
                        if (sent && message.id > 0) MessageStore.delete(app, listOf(message.key))
                    }
                }
                if (!ok) Logger.w(TAG, "Повтор не ушёл")
                refresh()
            }
        }
    }

    /**
     * Имя, фото и номера из книги — шапка и выбор номера (2.11.0: и все номера
     * контакта с подписями «Мобильный», «Рабочий»). Открытый номер — всегда
     * в списке и выбран: с него пришли (строка журнала, переписка).
     */
    private suspend fun loadContact() {
        if (!dialableAddress || !PermissionGuard.canReadContacts(app) || address.isBlank()) return
        data class Found(val name: String?, val photo: String?, val id: Long?)
        val found = withContext(io) {
            runCatching {
                app.contentResolver.query(
                    Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)),
                    arrayOf(
                        ContactsContract.PhoneLookup.DISPLAY_NAME,
                        ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                        ContactsContract.PhoneLookup._ID
                    ),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) Found(c.getString(0), c.getString(1), c.getLong(2).takeIf { it > 0 }) else null
                }
            }.getOrNull()
        } ?: return
        val bookNumbers = found.id?.let { id -> withContext(io) { bookNumbers(id) } }.orEmpty()
        val numbers = withOpened(bookNumbers)
        numberKeys.value = numbers.mapTo(HashSet()) { it.key } + draftKey
        _state.update {
            it.copy(
                title = found.name ?: it.title,
                subtitle = if (found.name != null) PhoneFormatter.format(address) else null,
                photoUri = found.photo,
                contactId = found.id,
                numbers = numbers,
                // Открытый номер — выбран; в книге он мог быть записан иначе — берём как открыли
                target = address
            )
        }
    }

    /** Открытый номер — первым, если его нет в книге в том же виде (8… и +7… — один номер). */
    private fun withOpened(bookNumbers: List<PersonNumber>): List<PersonNumber> {
        val openedKey = smsPinKey(address)
        return (if (bookNumbers.any { it.key == openedKey }) bookNumbers
        else listOf(PersonNumber(address, null, openedKey)) + bookNumbers)
            .distinctBy { it.key }
    }

    /**
     * Номера контакта заново (2.12.0) — после «Сведений» и по возвращении на экран: там
     * отмечают основной номер, и галочка на панели должна это показать. Выбранный номер
     * остаётся; прочитать не удалось — остаётся прежний список.
     */
    fun refreshNumbers() {
        val id = _state.value.contactId ?: return
        viewModelScope.launch {
            val book = withContext(io) { bookNumbers(id) }
            if (book.isEmpty()) return@launch
            val numbers = withOpened(book)
            numberKeys.value = numbers.mapTo(HashSet()) { it.key } + draftKey
            _state.update { it.copy(numbers = numbers) }
        }
    }

    /** Классическая переписка (2.11.2) — только открытый номер, с типом и отметкой основного (2.12.0). */
    private fun bookNumbers(contactId: Long): List<PersonNumber> =
        contactNumbers(contactId).let { all -> if (classic) all.filter { it.key == smsPinKey(address) } else all }

    /** Номера контакта с подписями типа — в порядке книги, основной первым. */
    private fun contactNumbers(contactId: Long): List<PersonNumber> = runCatching {
        val out = ArrayList<PersonNumber>()
        app.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.LABEL,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
            ),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                val label = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(app.resources, c.getInt(1), c.getString(2))
                    ?.toString()?.takeIf { it.isNotBlank() }
                // Основной — один и первый (порядок запроса), как у PrimaryNumber.merge
                val primary = out.isEmpty() && c.getInt(3) != 0
                out += PersonNumber(number, label, smsPinKey(number), type = c.getInt(1), primary = primary)
            }
        }
        out.distinctBy { it.key }
    }.onFailure { Logger.w(TAG, "Номера контакта не прочитаны", it) }.getOrDefault(emptyList())
}

/**
 * Сколько SMS уйдёт: длинный текст делится на части, каждая — отдельное SMS у оператора.
 * Кириллица — 70 знаков на SMS, латиница — 160. Общее у переписки и группы (2.10.4).
 */
internal fun smsParts(text: String): Int =
    if (text.isEmpty()) 1 else runCatching { SmsMessage.calculateLength(text, false)[0] }.getOrDefault(1)
