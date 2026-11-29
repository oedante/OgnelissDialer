package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.util.PhoneFormatter
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.call.PostCallCoordinator

/**
 * ЗАМЕТКИ, ОТМЕТКИ «СПАМ», ОКНО ПОСЛЕ ЗВОНКА (вынесено из DialerViewModel в 2.9.17,
 * техдолг, этап 4). Заметки и отметки читает журнал — через UiState (подписка
 * осталась в DialerViewModel).
 */
interface NotesActions {
    fun saveNote(e164: String, note: String, tags: List<String>, label: String? = null): Job
    fun setSpamMark(e164: String, type: SpamMarkType?): Job
    val noteEditorFor: StateFlow<CallLogGroup?>
    fun openNoteEditor(group: CallLogGroup)
    fun closeNoteEditor()
    val pendingPostCall: StateFlow<com.ogneliss.dialer.call.PostCallCoordinator.CompletedCall?>
    fun dismissPostCall()
    fun dropExpiredPostCall()
    fun savePostCallNote(number: String, note: String, tags: List<String>)
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class NotesPart @Inject constructor(
    private val prefs: Prefs,
    private val notesRepo: NotesRepository,
    private val spamMarksRepo: SpamMarksRepository,
    private val postCallCoordinator: com.ogneliss.dialer.call.PostCallCoordinator,
    ctx: VmContext
) : VmPart(ctx), NotesActions {
    override fun saveNote(e164: String, note: String, tags: List<String>, label: String?) =
        viewModelScope.launch { notesRepo.save(e164, note, tags, label) }

    /**
     * Поставить отметку «спам» или «мошенники», либо снять (type = null).
     *
     * Сообщение и отклик обязательны: действие меняет судьбу звонков
     * с этого номера, если включена блокировка помеченных, — и человек
     * должен увидеть, что нажатие засчитано.
     *
     * Отмена доступна сразу: отметку ставят часто в сердцах, сразу после
     * неприятного звонка, и ошибиться номером легко.
     */
    override fun setSpamMark(e164: String, type: SpamMarkType?) = viewModelScope.launch {
        val previous = spamMarksRepo.get(e164)

        if (type == null) spamMarksRepo.unmark(e164) else spamMarksRepo.mark(e164, type)

        val text = when (type) {
            null -> R.string.msg_spam_mark_removed
            SpamMarkType.SPAM -> R.string.msg_marked_spam
            SpamMarkType.FRAUD -> R.string.msg_marked_fraud
        }

        notify(text, undo = {
            viewModelScope.launch {
                if (previous == null) spamMarksRepo.unmark(e164) else spamMarksRepo.restore(previous)
            }
        })
    }

    /**
     * Номер, для которого открыт редактор заметки.
     *
     * Живёт во ViewModel, а не в экране: заметку вызывают из журнала,
     * из шторки действий и свайпом, и держать состояние в каждом месте
     * означало бы три разных поведения.
     */
    private val _noteEditorFor = MutableStateFlow<CallLogGroup?>(null)
    override val noteEditorFor: StateFlow<CallLogGroup?> = _noteEditorFor

    override fun openNoteEditor(group: CallLogGroup) { _noteEditorFor.value = group }
    override fun closeNoteEditor() { _noteEditorFor.value = null }

    // ── Экран после звонка ─────────────────────────────────────────────────

    /**
     * Завершённый вызов, о котором стоит предложить сделать заметку.
     * null — показывать нечего.
     *
     * Решение принимает координатор: проверяются настройки, срок годности
     * события, факт состоявшегося разговора и наличие номера в контактах.
     */
    override val pendingPostCall: StateFlow<PostCallCoordinator.CompletedCall?> =
        combine(
            postCallCoordinator.pending,
            prefs.flow(SwitchSetting.POST_CALL_ENABLED),
            prefs.flow(SwitchSetting.POST_CALL_UNKNOWN_ONLY),
            state
        ) { event, enabled, unknownOnly, uiState ->
            val known = event != null && uiState.contacts.any { contact ->
                contact.numbers.any { it.e164 == PhoneFormatter.toE164(event.number) }
            }
            if (postCallCoordinator.shouldShow(event, enabled, unknownOnly, known)) event
            else null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    override fun dismissPostCall() = postCallCoordinator.consume()

    /** Событие после звонка старше срока годности — сбросить (возврат в приложение). */
    override fun dropExpiredPostCall() {
        if (postCallCoordinator.pending.value?.isExpired == true) postCallCoordinator.consume()
    }

    /** Сохранение заметки с экрана после звонка. */
    override fun savePostCallNote(number: String, note: String, tags: List<String>) {
        val e164 = PhoneFormatter.toE164(number)
        saveNote(e164, note, tags)
        postCallCoordinator.consume()
    }
}
