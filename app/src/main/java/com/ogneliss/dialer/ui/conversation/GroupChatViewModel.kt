package com.ogneliss.dialer.ui.conversation

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import com.ogneliss.dialer.data.db.SmsDraftEntity
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ogneliss.dialer.data.SimRepository
import com.ogneliss.dialer.di.IoDispatcher
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.MessageNotifications
import com.ogneliss.dialer.sms.MessageStore
import com.ogneliss.dialer.sms.MmsDownloads
import com.ogneliss.dialer.sms.SmsCard
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsQueue
import com.ogneliss.dialer.sms.SmsQueueRules
import com.ogneliss.dialer.sms.SmsRole
import com.ogneliss.dialer.sms.SmsSender
import com.ogneliss.dialer.sms.SmsSettings
import com.ogneliss.dialer.sms.smsPinKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * ГРУППА SMS — ОБЩАЯ ЛЕНТА (2.10.4), состояние экрана GroupChatScreen.
 *
 * Автор: «все входящие смс будут отображаться именно там. Ответ на смс через сдвиг влево
 * сообщения в чате. Ответ высылается только одному конкретному абоненту, которого выбрал
 * пользователь, а не всей группе как в чате».
 *
 * Лента — сообщения всех переписок участников (SmsGroups) по времени. Своей базы нет:
 * переписки — те же нити хранилища, ответ уходит в переписку получателя и виден и там.
 * Нити ищутся по таблице нитей (MessageStore.threadSummaries), а не getOrCreateThreadId:
 * открыть группу не должно создавать пустые переписки у тех, кому ещё не писали.
 *
 * Получатель — [UiState.to]: по умолчанию тот, кто прислал последнее; сдвиг сообщения
 * влево — ответ его отправителю (с цитатой над полем), «Кому» на панели — выбор вручную.
 * Отправка — как в переписке: через очередь с «Отменить» (SmsQueue) или сразу.
 * Картинок и «Отправить позже» здесь нет: это ответ в общей ленте, полное — в переписке.
 */
@HiltViewModel
class GroupChatViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    @ApplicationContext private val app: Context,
    private val sims: SimRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val prefs: Prefs,
    private val queue: SmsQueue,
    private val drafts: com.ogneliss.dialer.data.db.SmsDraftDao,
    @com.ogneliss.dialer.di.ApplicationScope private val appScope: CoroutineScope
) : ViewModel() {

    companion object {
        const val ARG_ID = "id"
        const val ROUTE = "sms_group/{$ARG_ID}"
        fun route(id: String): String = "sms_group/" + Uri.encode(id)

        private const val TAG = "GroupChat"
        private const val KEY_DRAFT = "draft"
        private const val KEY_TO = "to"
        /** Карта черновика (2.12.4): возвращается вместе с текстом и получателем. */
        private const val KEY_SUB = "sub"
        /** Сообщений с каждой переписки — последние: ленту листают ради свежего. */
        private const val PER_THREAD = 300
        private const val DRAFT_SAVE_DELAY_MS = 600L
    }

    @Immutable
    data class UiState(
        /** null — группы нет (удалили) или ещё не прочитана ([loading]). */
        val group: SmsGroup? = null,
        /** От старых к новым, все участники. */
        val messages: List<Message> = emptyList(),
        val loading: Boolean = true,
        val isDefaultSms: Boolean = false,
        /** Ключ участника → адрес его переписки; нет переписки — ключ (номер E.164). */
        val addresses: Map<String, String> = emptyMap(),
        /** Кому уйдёт ответ — адрес; null — некому или закреплённого за черновиком в группе уже нет. */
        val to: String? = null,
        /** Сообщение, на которое отвечают сдвигом, — цитатой над полем; null — без цитаты. */
        val replyTo: Message? = null,
        val draft: String = "",
        val sending: Boolean = false,
        /** Сколько SMS уйдёт — цифрой на «Отправить», когда больше одной. */
        val parts: Int = 1,
        /** Очередь отправки участникам (окно «Отменить»). */
        val queued: List<ConversationViewModel.Queued> = emptyList(),
        /** Номер в очереди → кому. */
        val queuedTo: Map<Long, String> = emptyMap(),
        val sims: List<com.ogneliss.dialer.data.SimSlot> = emptyList(),
        /** Карта SMS и звонка (2.12.0): выбранная человеком ([simChosen]) или по умолчанию ([withSim]). */
        val subId: Int? = null,
        val simChosen: Boolean = false,
        /** Вопрос «С какой SIM написать?» (2.12.4); null — спрашивать нечего. */
        val askSim: SimAsk? = null,
        /** У кого из людей ждёт черновик — ключи (2.12.4). */
        val withDraft: Set<String> = emptySet(),
        /** Меняют получателя, а поле не пустое (2.12.4): чей это текст — решает человек. */
        val askMove: Move? = null
    )

    /** Вопрос о тексте: он написан [from], а выбрали [to]; [reply] — выбрали сдвигом сообщения. */
    @Immutable
    data class Move(val from: String, val to: String, val reply: Message? = null)

    val groupId: String = savedState.get<String>(ARG_ID).orEmpty()

    /** Удаление сообщений с «Отменить» (2.11.14): разбор у MessageDeletes. До init: лента читается уже там. */
    private val deletes: MessageDeletes = MessageDeletes(app, io) { refresh() }

    /*
     * ЧЕРНОВИКИ УЧАСТНИКОВ (2.12.4, ревью 19).
     *
     * Было: у группы один текст на всех, и жил он, пока открыт экран. Сменили «Кому» —
     * написанное Анне уходило Борису вместе с полем. Стало: черновик — у человека, тот же,
     * что в его переписке: написанное здесь ждёт и там, и в списке SMS («Черновик: …»).
     *
     * Запись — в области приложения: экран может закрыться раньше. Записи идут по очереди,
     * в том порядке, в каком их просили: «сохранить» и «удалить» местами не меняются.
     */
    private val draftOrder = Mutex()
    private var typing: Job? = null

    /** Что в базе у получателя, насколько это знает экран: по нему видно, что текст сменили в переписке. */
    @Volatile private var knownDraft = ""

    /** Чей черновик уже взят в поле — ключ: второй раз не читаем. */
    private var loadedFor: String? = null

    private val _state = MutableStateFlow(UiState(draft = savedState.get<String>(KEY_DRAFT).orEmpty()))
    val state: StateFlow<UiState> = _state

    /** Размер текста SMS — тот же, что в переписке (2.8.5). */
    val smsTextScale: StateFlow<Float> = prefs.smsTextScale.stateIn(viewModelScope, SharingStarted.Eagerly, 1f)

    /** Карта «для звонков и SMS» (2.9.1); null — не выбрана. */
    @Volatile private var outgoingSubId: Int? = null

    /** Карта системы для SMS — когда «для звонков и SMS» не выбрана и участник ещё не писал. */
    @Volatile private var systemSubId: Int? = null

    init {
        viewModelScope.launch {
            val slots = runCatching { sims.slotsAsync() }.getOrDefault(emptyList())
            outgoingSubId = runCatching { prefs.defaultSim.first() }.getOrDefault(-1)
                .let { slot ->
                    if (slot < 0 || slots.isEmpty()) null
                    else slots.firstOrNull { it.slotIndex == slot }?.subscriptionId ?: SmsCard.GONE
                }
            // Карта системы для SMS: её возьмёт и SmsSender — на панели видно ту же
            systemSubId = if (slots.size > 1) withContext(io) { SmsSender.defaultSubId(app) } else null
            _state.update { withSim(it.copy(sims = slots)) }
            pinDraft(onlyMissing = true)
        }
        // Группа меняется в редакторе — лента перечитывается под новых участников
        viewModelScope.launch {
            prefs.smsGroups.collect { groups ->
                val group = groups.firstOrNull { it.id == groupId }
                val previous = _state.value.group
                // Группы нет — экран закроется (GroupChatScreen); читать нечего
                _state.update { it.copy(group = group, loading = if (group == null) false else it.loading) }
                if (group != null && group.members != previous?.members) refresh()
            }
        }
        viewModelScope.launch {
            combine(queue.all(), prefs.smsGroups) { rows, groups ->
                val members = groups.firstOrNull { it.id == groupId }?.members.orEmpty().toSet()
                SmsQueueRules.waiting(rows).filter { it.addressKey in members }
            }.collect { rows ->
                _state.update { s ->
                    s.copy(
                        queued = rows.map { ConversationViewModel.Queued(it.id, it.body, it.atMillis, it.scheduled) },
                        queuedTo = rows.associate { it.id to it.address }
                    )
                }
            }
        }
        viewModelScope.launch {
            drafts.all().collect { rows -> _state.update { s -> s.copy(withDraft = rows.mapTo(HashSet()) { it.address }) } }
        }
        observe()
    }

    @OptIn(FlowPreview::class)
    private fun observe() = viewModelScope.launch {
        MessageStore.changes(app).debounce(250).collect { refresh() }
    }

    /** Перечитать ленту; открытая группа — прочитана, уведомления участников сняты. */
    fun refresh() = viewModelScope.launch {
        val group = _state.value.group ?: return@launch
        val isDefault = SmsRole.isDefault(app)
        val members = group.members.toSet()
        val (messages, addresses) = withContext(io) {
            if (!SmsRole.canRead(app)) return@withContext emptyList<Message>() to emptyMap()
            val summaries = MessageStore.threadSummaries(app).filter { smsPinKey(it.address) in members }
            val threads: List<Pair<Long, String>> = summaries.map { it.threadId to it.address }.ifEmpty {
                // Прошивка не отдала таблицу нитей — по адресам (так открывается и переписка)
                group.members.mapNotNull { key -> MessageStore.threadIdOf(app, key)?.let { it to key } }
            }
            val list = threads.flatMap { (id, _) -> MessageStore.thread(app, id, PER_THREAD) }
                .distinctBy { it.key }
                .sortedBy { it.date }
            list.filter { !it.outgoing && !it.read }.map { it.threadId }.distinct().forEach { id ->
                MessageStore.markRead(app, id)
                MessageNotifications.cancel(app, id)
            }
            list to threads.associate { (_, address) -> smsPinKey(address) to address }
        }
        _state.update { s ->
            val all = group.members.associateWith { key -> addresses[key] ?: key }
            // Получатель по умолчанию — кто прислал последнее; выбранный человеком — как был
            val lastFrom = messages.lastOrNull { !it.outgoing }?.address
            withSim(s.copy(
                messages = deletes.visible(messages),
                addresses = all,
                loading = false,
                isDefaultSms = isDefault,
                // Закреплённый за черновиком не подменяется (2.12.4, GroupRecipient)
                to = GroupRecipient.resolve(
                    pinned = savedState[KEY_TO], current = s.to, hasDraft = s.draft.isNotBlank(),
                    members = members, lastFrom = lastFrom, first = all.values.firstOrNull()
                )
            ))
        }
        pinDraft(onlyMissing = true)
        syncDraft()
    }

    /**
     * Черновик получателя — в поле. Первый раз — то, что ждало; дальше — только если в базе его
     * сменили мимо этого экрана (дописали или отправили в переписке), а здесь не трогали: иначе
     * уже отправленное осталось бы в поле и ушло второй раз.
     */
    private suspend fun syncDraft() {
        val to = _state.value.to ?: return
        val key = smsPinKey(to)
        if (loadedFor != key) {
            loadedFor = key
            // Вернулись после выгрузки приложения — текст уже в поле, он новее записи в базе
            if (_state.value.draft.isNotBlank()) return
            return takeSaved(to)
        }
        val before = knownDraft
        val saved = readDraft(to)
        val s = _state.value
        if (saved != before && s.draft == before && !s.sending && s.to?.let(::smsPinKey) == key) setDraft(saved)
    }

    /** Черновик [to] из базы; в поле уже есть текст — он допишется следом, ничего не теряется. */
    private suspend fun takeSaved(to: String) {
        val saved = readDraft(to)
        val s = _state.value
        if (saved.isBlank() || s.to?.let(::smsPinKey) != smsPinKey(to) || s.draft == saved) return
        onDraft(joinDrafts(saved, s.draft))
    }

    private suspend fun readDraft(address: String): String = draftOrder.withLock {
        withContext(io) { runCatching { drafts.get(smsPinKey(address))?.body }.getOrNull().orEmpty() }
    }.also { knownDraft = it }

    /** Набирают: в базу — после паузы в наборе. */
    private fun saveTyped(address: String, text: String) {
        typing?.cancel()
        typing = appScope.launch {
            delay(DRAFT_SAVE_DELAY_MS)
            draftOrder.withLock { writeDraft(address, text) }
            knownDraft = text
        }
    }

    /** Сейчас же: сменили получателя, отправили; пустой [text] — удалить. */
    private fun saveNow(address: String, text: String) {
        typing?.cancel()
        // UNDISPATCHED — место в очереди занято уже здесь
        appScope.launch(start = CoroutineStart.UNDISPATCHED) { draftOrder.withLock { writeDraft(address, text) } }
        knownDraft = text
    }

    private suspend fun writeDraft(address: String, text: String) = withContext(io) {
        val key = smsPinKey(address)
        runCatching {
            if (text.isBlank()) drafts.delete(key) else drafts.upsert(SmsDraftEntity(key, text, System.currentTimeMillis()))
        }.onFailure { Logger.w(TAG, "Черновик не сохранён", it) }
        Unit
    }

    private fun joinDrafts(first: String, second: String) = if (second.isBlank()) first else first + "\n" + second

    private fun setDraft(text: String) {
        savedState[KEY_DRAFT] = text
        _state.update { it.copy(draft = text, parts = smsParts(text)) }
    }

    fun onDraft(text: String) {
        val started = _state.value.draft.isBlank() && text.isNotBlank()
        setDraft(text)
        if (started) pinDraft()
        _state.value.to?.let { saveTyped(it, text) }
    }

    /**
     * Закрепить за черновиком получателя и карту — те, что человек видит на панели.
     * [onlyMissing] — дописать только то, чего ещё не было: начали писать раньше, чем
     * прочиталась лента или список карт.
     */
    private fun pinDraft(onlyMissing: Boolean = false) {
        val s = _state.value
        val to = s.to ?: return
        if (s.draft.isBlank()) return
        if (!onlyMissing || savedState.get<String>(KEY_TO) == null) savedState[KEY_TO] = to
        if (!onlyMissing || savedState.get<Int>(KEY_SUB) == null) savedState[KEY_SUB] = s.subId?.takeIf { it != SmsCard.GONE }
    }

    /** Выбрать получателя («Кому» на панели). */
    fun chooseRecipient(address: String) = ask(address, reply = null)

    /**
     * Получатель меняется. В поле пусто, он тот же или прежнего в группе уже нет (человек как раз
     * решает, кому) — сразу. Иначе текст написан другому: спрашиваем ([Move]).
     */
    private fun ask(address: String, reply: Message?) {
        val s = _state.value
        val from = s.to
        if (from == null || s.draft.isBlank() || smsPinKey(from) == smsPinKey(address)) switchTo(address, reply, s.draft)
        else _state.update { it.copy(askMove = Move(from, address, reply)) }
    }

    /** Ответ на вопрос: [carry] — текст переходит новому получателю, иначе остаётся черновиком прежнего. */
    fun answerMove(carry: Boolean) {
        val move = _state.value.askMove ?: return
        val text = _state.value.draft
        dismissMove()
        saveNow(move.from, if (carry) "" else text)
        switchTo(move.to, move.reply, if (carry) text else "")
    }

    fun dismissMove() = _state.update { it.copy(askMove = null) }

    private fun switchTo(address: String, reply: Message?, text: String) {
        val key = smsPinKey(address)
        savedState[KEY_TO] = address
        savedState.remove<Int>(KEY_SUB)
        setDraft(text)
        _state.update {
            withSim(it.copy(to = address, replyTo = reply ?: it.replyTo?.takeIf { m -> smsPinKey(m.address) == key }))
        }
        pinDraft()
        if (loadedFor == key) return
        loadedFor = key
        if (text.isNotBlank()) saveTyped(address, text)
        viewModelScope.launch { takeSaved(address) }
    }

    /**
     * Карта получателя (2.12.0): выбранная человеком — на всю группу; иначе «для звонков и SMS»,
     * карта последнего сообщения участника или карта системы. Она же стоит на панели: видно,
     * с какой карты уйдёт.
     */
    private fun withSim(s: UiState): UiState {
        if (s.simChosen) return s
        // Начатый черновик уходит с той карты, что была на панели (2.12.4)
        val pinned = savedState.get<Int>(KEY_SUB)
        if (s.draft.isNotBlank() && pinned != null) {
            // Карту вынули — не подставляем другую: спросим при отправке
            val present = s.sims.isEmpty() || s.sims.any { it.subscriptionId == pinned }
            return s.copy(subId = if (present) pinned else SmsCard.GONE)
        }
        val key = s.to?.let(::smsPinKey)
        return s.copy(
            subId = outgoingSubId
                ?: SmsCard.ofLast(
                    s.messages.lastOrNull { it.subId != null && smsPinKey(it.address) == key }?.subId,
                    s.sims.map { it.subscriptionId }
                )
                ?: systemSubId
        )
    }

    /** SIM на панели группы (2.12.0): касание — следующая, удержание — выбор. */
    fun selectSim(subId: Int) {
        _state.update { it.copy(subId = subId, simChosen = true) }
        pinDraft()
    }

    /** Карта звонка: выбранная на панели — её слот, иначе −1: обычный путь (как в переписке). */
    fun callSlot(): Int {
        val s = _state.value
        if (!s.simChosen) return -1
        return s.sims.firstOrNull { it.subscriptionId == s.subId }?.slotIndex ?: -1
    }

    /** Сдвиг сообщения влево — ответ его отправителю, с цитатой над полем. */
    fun replyTo(message: Message) {
        if (message.address.isBlank()) return
        ask(message.address, message)
    }

    fun clearReply() = _state.update { it.copy(replyTo = null) }

    /**
     * Отправить одному [UiState.to], не всей группе. Карта — та, что на панели ([withSim]).
     * Не ушло — текст остаётся в поле,
     * неотправленное — пузырём с повтором (правило автора: без сообщений об ошибках).
     */
    fun send() {
        val s = _state.value
        val text = s.draft.trim()
        val to = s.to ?: return
        if (s.sending || text.isEmpty()) return
        if (!SmsRole.isDefault(app)) {
            Logger.w(TAG, "Отправка без роли SMS пропущена")
            return
        }
        withCard(s.subId) { subId -> sendNow(to, subId) }
    }

    private fun sendNow(to: String, subId: Int?) {
        val s = _state.value
        val text = s.draft.trim()
        // Пока спрашивали о карте, получателя сменили — отправлять некому из прежних
        if (s.sending || text.isEmpty() || s.to != to) return
        val undo = SmsSettings.undoSeconds(app)
        if (undo > 0) {
            clearDraft()
            viewModelScope.launch {
                queue.enqueue(to, text, subId, System.currentTimeMillis() + undo * 1000L, scheduled = false)
            }
            return
        }
        _state.update { it.copy(sending = true) }
        viewModelScope.launch {
            val ok = withContext(io) { SmsSender.send(app, to, text, subId) }
            Logger.i(TAG, if (ok) "Ответ в группе отправляется" else "Ответ в группе не отправлен — текст оставлен")
            if (ok) clearDraft() else _state.update { it.copy(sending = false) }
            refresh()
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

    /** «Отменить» под пузырём очереди: текст — обратно в поле, получатель — тот же. */
    fun cancelQueued(id: Long) {
        viewModelScope.launch {
            val entry = queue.cancel(id) ?: return@launch
            val s = _state.value
            val from = s.to
            // В поле уже другой текст другому человеку — он остаётся тому черновиком
            if (from != null && s.draft.isNotBlank() && smsPinKey(from) != smsPinKey(entry.address)) {
                saveNow(from, s.draft)
                switchTo(entry.address, null, entry.body)
            } else {
                switchTo(entry.address, null, s.draft)
                onDraft(joinDrafts(entry.body, s.draft))
            }
        }
    }

    fun sendQueuedNow(id: Long) {
        viewModelScope.launch { queue.sendNow(id) }
    }

    /** Повторить неотправленное — тому же участнику; старое удаляется. */
    fun retry(message: Message) {
        if (message.isMms || message.body.isBlank() || message.address.isBlank()) return
        withCard(message.subId ?: outgoingSubId) { subId ->
            viewModelScope.launch {
                val ok = withContext(io) {
                    SmsSender.send(app, message.address, message.body, subId).also { sent ->
                        if (sent && message.id > 0) MessageStore.delete(app, listOf(message.key))
                    }
                }
                if (!ok) Logger.w(TAG, "Повтор в группе не ушёл")
                refresh()
            }
        }
    }

    /** «MMS не загружено» — скачать по касанию, как в переписке. */
    fun downloadMms(message: Message) {
        if (!message.isMms || message.status != Message.Status.NOT_DOWNLOADED || message.id <= 0) return
        viewModelScope.launch {
            val started = withContext(io) { MmsDownloads.downloadFromInbox(app, message.id) }
            Logger.i(TAG, if (started) "MMS в группе скачивается" else "MMS в группе не скачать — нет адреса")
        }
    }

    fun deleteWithUndo(messages: List<Message>): Pair<() -> Unit, () -> Unit>? = deletes.start(messages)

    private fun clearDraft() {
        savedState[KEY_DRAFT] = ""
        _state.value.to?.let { saveNow(it, "") }
        _state.update { it.copy(draft = "", parts = 1, sending = false, replyTo = null) }
    }
}
