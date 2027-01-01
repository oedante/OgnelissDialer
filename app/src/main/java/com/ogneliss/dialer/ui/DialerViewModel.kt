package com.ogneliss.dialer.ui

import com.ogneliss.dialer.R
import androidx.compose.runtime.Immutable

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ogneliss.dialer.call.CallActions
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.data.CallLogLoader
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.data.SimSlot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Помечено @Immutable: без этого Compose считает состояние
 * изменившимся при каждом обновлении и перерисовывает всё,
 * что от него зависит, — из-за полей типа List и Map.
 */
@Immutable
data class UiState(
    val query: String = "",
    val callLog: List<CallLogGroup> = emptyList(),
    val contacts: List<Contact> = emptyList(),
    val filteredLog: List<CallLogGroup> = emptyList(),
    val filteredContacts: List<Contact> = emptyList(),
    val sims: List<SimSlot> = emptyList(),
    val numberInfo: Map<String, NumberInfo> = emptyMap(),
    val notes: Map<String, NumberNote> = emptyMap(),
    /**
     * Отметки «спам» и «мошенники» по номеру.
     *
     * С 1.1.1 отдельно от заметок — разбор в SpamMarkEntity.
     */
    val spamMarks: Map<String, SpamMark> = emptyMap(),
    val loading: Boolean = true,

    /**
     * Состояние разрешений.
     *
     * Нужно интерфейсу для честного пустого состояния: «звонков нет»
     * и «нет доступа к журналу» — разные причины, и подсказки к ним
     * разные. Раньше оба случая выглядели одинаково, и пользователь
     * после отказа считал, что журнал действительно пуст.
     */
    val hasCallLogPermission: Boolean = true,
    val hasContactsPermission: Boolean = true
)

/**
 * VM ГЛАВНОГО ОКНА — КООРДИНАТОР (2.9.17–2.9.18, техдолг, этап 4: было 3756 строк).
 *
 * Разделы — части в ui/vm, VM реализует их интерфейсы делегированием:
 *  • JournalPart — чтение журнала, книги и SIM, догрузка, положение списков;
 *  • SearchPart — набор и поиск, фильтры, голосовой ввод;
 *  • RowsPart — готовые строки журнала; DeletionPart — удаление с «Отменить»;
 *  • DialingPart — звонок, свайпы, окно выбора SIM, письмо, быстрый набор;
 *  • SettingsPart, SwipeSettingsPart — настройки и свайпы;
 *  • ArchivePart, PinnedPart, NotesPart, RemindersPart, BlockingPart,
 *    ContactsPart, ToolsPart, OwnNumberPart — остальное по названиям.
 * Общее (область, UiState, сообщения, «перечитать журнал») — VmContext.
 * Здесь — только то, что связывает разделы: выбор с перестройкой журнала,
 * типы, которые знают экраны, и уборка при закрытии.
 */
@HiltViewModel
class DialerViewModel @Inject constructor(
    private val app: Application,
    /** Группировка заново при смене «Группировки» (setChoice). */
    private val callLogLoader: CallLogLoader,
    private val settingsCommands: SettingsCommands,
    val prefs: Prefs,
    /**
     * Части VM (2.9.17, техдолг, этап 4): разделы, вынесенные из этого файла, —
     * ui/vm (файлы …Part.kt). VM реализует их интерфейсы делегированием: экраны зовут
     * `vm.archiveSms(...)`, как раньше. Общее с частями — VmContext.
     */
    private val parts: com.ogneliss.dialer.ui.vm.VmParts
) : AndroidViewModel(app),
    com.ogneliss.dialer.ui.vm.SwipeSettings by parts.swipe,
    com.ogneliss.dialer.ui.vm.ArchiveActions by parts.archive,
    com.ogneliss.dialer.ui.vm.SettingsActions by parts.settings,
    com.ogneliss.dialer.ui.vm.PinnedActions by parts.pinned,
    com.ogneliss.dialer.ui.vm.NotesActions by parts.notes,
    com.ogneliss.dialer.ui.vm.ReminderActions by parts.reminders,
    com.ogneliss.dialer.ui.vm.BlockingActions by parts.blocking,
    com.ogneliss.dialer.ui.vm.ContactsActions by parts.contacts,
    com.ogneliss.dialer.ui.vm.ToolActions by parts.tools,
    // 2.9.18 (этап 4б): журнал, поиск, строки, удаление, звонки и свайпы, свой номер
    com.ogneliss.dialer.ui.vm.JournalActions by parts.journal,
    com.ogneliss.dialer.ui.vm.SearchActions by parts.search,
    com.ogneliss.dialer.ui.vm.RowActions by parts.rows,
    com.ogneliss.dialer.ui.vm.DeletionActions by parts.deletion,
    com.ogneliss.dialer.ui.vm.DialingActions by parts.dialing,
    com.ogneliss.dialer.ui.vm.OwnNumberActions by parts.ownNumber {

    /** Общее с частями: область, состояние, сообщения, перечитывание. */
    private val ctx = parts.ctx

    /** Действия звонка — один экземпляр с частями (CallActionsHolder, 2.9.18). */
    val actions: CallActions = parts.callActions.actions

    // Состояние — одно с частями (VmContext.state); имя поля прежнее — его подменяют тесты галереи
    private val _state = ctx.state
    val state: StateFlow<UiState> = _state

    init {
        // Части закрываются вместе с VM; перечитывание журнала для них — refresh (VmContext)
        addCloseable(ctx)
        ctx.bindRefresh { refresh() }
    }

    // Порядок уборки — прежний: подписка на SIM до остального, на провайдеры — после
    override fun onCleared() {
        parts.journal.stopSimWatching()
        super.onCleared()
        parts.journal.unregisterObserver()
    }

    /*
     * Выбор с перестройкой журнала (группировка, сортировка) и его сброс — здесь,
     * в координаторе (2.9.18): им нужны и настройки, и журнал, и поиск.
     */
    fun setChoice(key: String, value: String) = viewModelScope.launch {
        settingsCommands.setChoice(key, value)
        when (key) {
            // Группировка меняет только способ объединения уже загруженных
            // записей. Перечитывать журнал незачем — это лишний запрос
            // к провайдеру ради данных, которые уже в памяти
            "grouping" -> {
                val groups = callLogLoader.regroup()
                _state.update { it.copy(callLog = groups) }
            }
            // Сортировка влияет на выдачу поиска: пересобираем её
            "sort_order" -> viewModelScope.launch { parts.search.applyFilter(_state.value.query) }
        }
    }

    /**
     * Своё время тихих часов (2.11.5): промежуток и вариант «Своё время» — одной записью.
     * Здесь, а не в шторке: шторка закрывается сразу, и запись ушла бы вместе с ней.
     */
    fun setQuietCustom(time: com.ogneliss.dialer.data.RuleTime) = viewModelScope.launch {
        prefs.setQuietCustom(time)
    }

    /**
     * Вернуть вариант к исходному («Вернуть как было», 1.5.8). У свайпа —
     * и дополнительные действия: исходно их нет, а оставшись, они
     * показывались бы и после сброса («SMS, WhatsApp»).
     */
    fun resetChoice(key: String) {
        setChoice(key, settingsCommands.currentChoice(key, SettingsState()))
        when (key) {
            "swipe_right" -> setSwipeExtra(isRight = true, actions = emptyList())
            "swipe_left" -> setSwipeExtra(isRight = false, actions = emptyList())
            "sms_swipe_right", "sms_swipe_left" -> setSwipeExtraFor(key, emptyList())
        }
    }

    // ── Окно выбора SIM: типы — здесь (их знают экраны), выбор — DialingPart ──

    /** Для чего выбирается карта (1.8.0): от этого заголовок, значки и пояснения. */
    enum class SimAction { CALL, SMS }

    /** Что показать в выборе карты и что сделать после него. */
    data class SimRequest(
        val displayName: String,
        val number: String,
        val sims: List<SimSlot>,
        val action: SimAction = SimAction.CALL,
        /** Фото и имя контакта — для портрета; у незнакомого номера null. */
        val photoUri: String? = null,
        val contactName: String? = null,
        /** Оператор номера по плану нумерации — для метки «тот же оператор». */
        val numberOperator: String? = null,
        /** Выбор для звонка запомнится за номером (настройка «Запоминать SIM»). */
        val remembers: Boolean = false,
        /** Выбранной для звонка карты нет в телефоне (2.12.4): окно об этом говорит. */
        val missing: Boolean = false,
        /** Только запомнить для кнопки «Позвонить», самому не звонить (2.12.4, карточка). */
        val pickOnly: Boolean = false,
        /** Только действие; окно закрывает себя само, с затуханием. */
        val onChosen: (slotIndex: Int) -> Unit
    )

    /** «На какой номер» — у контакта их несколько, основного нет (2.12.4, DialingPart.askNumber). */
    @androidx.compose.runtime.Immutable
    data class NumberRequest(
        val title: String,
        val numbers: List<com.ogneliss.dialer.ui.components.CardNumber>,
        val sims: List<SimSlot>,
        /** Карта, выбранная действием; −1 — со строки окна или обычным путём. */
        val slot: Int = -1
    )

    // ── Сообщения пользователю ─────────────────────────────────────────────

    /**
     * ОДНОРАЗОВОЕ СООБЩЕНИЕ ДЛЯ SNACKBAR.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Действия свайпа выполняются молча: строка уехала обратно, и всё.
     * При блокировке или удалении это плохо вдвойне — человек не уверен,
     * что действие вообще сработало, и повторяет его.
     *
     * Хуже того, ошибиться свайпом легко: жест быстрый, а отменить
     * заблокированный номер или удалённую запись без подсказки негде.
     *
     * ── Почему Channel, а не StateFlow ─────────────────────────────────────
     * Сообщение должно показаться ОДИН раз. StateFlow хранит последнее
     * значение и отдаст его снова при повороте экрана или возвращении
     * из другого экрана — человек увидел бы «Номер заблокирован» ещё раз
     * через пять минут.
     *
     * Channel отдаёт значение единственному получателю и забывает его.
     *
     * ── Только «Отменить» (2.1.0) ──────────────────────────────────────────
     * Правило автора 07.11.2026: ошибки, пояснения и подтверждения успеха
     * не показываются — действие выполняется или молча пропускается,
     * причина уходит в журнал разработчика. Сообщение здесь — только
     * носитель «Отменить» после удаления, архива, блокировки и отметки.
     * Новое сообщение без undo сюда не добавлять.
     */
    // Канал — общий с частями (VmContext): им тоже нужно «Отменить» (2.9.17)
    val messages = ctx.messages

    /**
     * Сообщение с возможностью отмены.
     *
     * @param undo действие отмены или null, если отменять нечего
     */
    data class UserMessage(
        val textRes: Int,
        val formatArg: String? = null,
        val undo: (() -> Unit)? = null,
        /**
         * Сообщение погасло без «Отменить» (1.5.7): так отложенное
         * удаление узнаёт, что пора удалять.
         */
        val onTimeout: (() -> Unit)? = null
    )

    /*
     * notifyNoStore («Google Play на устройстве нет») снят в 2.1.0:
     * «Оценить» показывается только у установленного из Google Play
     * (InstallSource), а «Версия» без магазина ведёт в «О приложении».
     */

    private fun notify(
        textRes: Int,
        arg: String? = null,
        onTimeout: (() -> Unit)? = null,
        undo: (() -> Unit)? = null
    ) = ctx.notify(textRes, arg, onTimeout, undo)

    /**
     * «Удалено · Отменить» для других экранов (2.1.0, удаление переписок SMS —
     * MessagesViewModel.deleteWithUndo): то же поле с кольцом над навигацией,
     * что у удаления из журнала. [onTimeout] — погасло, [undo] — «Отменить».
     */
    fun notifyWithUndo(textRes: Int, arg: String?, onTimeout: () -> Unit, undo: () -> Unit) =
        notify(textRes, arg, onTimeout, undo)

    /** «Сообщение удалено · Отменить» (2.11.14, MessageDeletes) — у беседы и ленты группы. */
    fun notifyMessagesDeleted(count: Int, commit: () -> Unit, undo: () -> Unit) = notify(
        if (count == 1) R.string.msg_sms_message_deleted else R.string.msg_sms_messages_deleted,
        count.toString().takeIf { count != 1 },
        commit,
        undo
    )

    /** Запрос своего редактора контакта (1.7.0) — разбор и отправка у ContactsPart. */
    sealed interface ContactEditRequest {
        /** [numbers] — все номера карточки: каких в форме нет, встают строками. */
        data class Create(val number: String, val name: String?, val numbers: List<String> = emptyList()) : ContactEditRequest
        data class Edit(val contactId: Long, val numbers: List<String> = emptyList()) : ContactEditRequest
        /** Выбрать контакт и открыть его с этим номером в новой строке. */
        data class Attach(val number: String) : ContactEditRequest
    }

    /*
     * Редактор сохранил контакт: перечитать книгу. 2.1.0: без «Контакт
     * сохранён» — редактор закрылся, изменения видны в карточке
     * (правило автора 07.11.2026: успех не подтверждается).
     */
    fun contactSaved() {
        reloadContacts()
    }

}

