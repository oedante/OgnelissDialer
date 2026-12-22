package com.ogneliss.dialer.ui.contactimport

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ogneliss.dialer.data.ContactAccount
import com.ogneliss.dialer.data.ContactEditRepository
import com.ogneliss.dialer.data.ContactImportRepository
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.sms.VCardHandoff
import com.ogneliss.dialer.util.PermissionGuard
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Файл визиток — аргумент маршрута «contact_import» (строка Uri). */
const val ARG_IMPORT_URI = "uri"

/**
 * ЭКРАН ИМПОРТА .vcf (2.11.11, разбор у ContactImportRepository).
 *
 * Одна визитка в файле — сразу свой редактор с её полями и фото (VCardHandoff): там
 * видно всё и выбирается, куда сохранить, как у визитки из SMS. Несколько — список:
 * все отмечены, кроме тех, что уже есть в контактах; «Импортировать» — в выбранный
 * аккаунт (по умолчанию — последний, куда сохраняли контакт).
 */
@HiltViewModel
class ContactImportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    @ApplicationContext private val app: Context,
    private val repo: ContactImportRepository,
    private val editRepo: ContactEditRepository,
    private val prefs: Prefs
) : ViewModel() {

    private companion object {
        const val TAG = "ContactImport"
    }

    enum class Phase { LOADING, UNREADABLE, EMPTY, READY, IMPORTING, DONE, NO_PERMISSION }

    /**
     * Состояние экрана. @Immutable: списки и множества здесь не меняются — каждое изменение
     * копирует состояние (copy), — и Compose может пропускать перерисовку строк и частей экрана.
     */
    @Immutable
    data class UiState(
        val phase: Phase = Phase.LOADING,
        val fileName: String? = null,
        val entries: List<ContactImportRepository.Entry> = emptyList(),
        /** Отмеченные — по номеру визитки в файле. */
        val selected: Set<Int> = emptySet(),
        val accounts: List<ContactAccount> = emptyList(),
        val account: ContactAccount? = null,
        val done: Int = 0,
        val total: Int = 0,
        val added: Int = 0
    ) {
        val canImport: Boolean get() = phase == Phase.READY && selected.isNotEmpty() && account != null
    }

    sealed interface Event {
        /** Одна визитка — в редактор; визитка уже лежит в VCardHandoff. */
        data class OpenEditor(val number: String, val name: String) : Event
        data object AskWritePermission : Event
    }

    private val uri: Uri? = savedState.get<String>(ARG_IMPORT_URI)?.takeIf { it.isNotBlank() }?.let(Uri::parse)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val _events = Channel<Event>(Channel.BUFFERED)
    val events: Flow<Event> = _events.receiveAsFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val file = uri
        val preview = file?.let { repo.read(it) }
        if (preview == null) {
            _state.update { it.copy(phase = Phase.UNREADABLE) }
            return
        }
        val entries = preview.entries
        if (entries.isEmpty()) {
            _state.update { it.copy(phase = Phase.EMPTY, fileName = preview.fileName) }
            return
        }
        if (entries.size == 1) {
            val card = entries.single().card
            VCardHandoff.offer(card, preview.singlePhoto)
            _events.trySend(Event.OpenEditor(card.phones.firstOrNull()?.value.orEmpty(), card.displayName))
            return
        }
        val accounts = editRepo.accounts()
        val remembered = prefs.contactAccount.first()
        _state.update {
            it.copy(
                phase = Phase.READY,
                fileName = preview.fileName,
                entries = entries,
                selected = entries.filterNot { e -> e.duplicate }.map { e -> e.index }.toSet(),
                accounts = accounts,
                account = accounts.firstOrNull { a -> a.key == remembered } ?: accounts.firstOrNull()
            )
        }
    }

    fun toggle(index: Int) = _state.update {
        if (it.phase != Phase.READY) it
        else it.copy(selected = if (index in it.selected) it.selected - index else it.selected + index)
    }

    /** Отметить все или снять все. */
    fun selectAll(all: Boolean) = _state.update {
        if (it.phase != Phase.READY) it
        else it.copy(selected = if (all) it.entries.map { e -> e.index }.toSet() else emptySet())
    }

    fun chooseAccount(account: ContactAccount) = _state.update { it.copy(account = account) }

    fun start() {
        val s = _state.value
        val file = uri ?: return
        val account = s.account ?: return
        if (!s.canImport) return
        if (!PermissionGuard.canWriteContacts(app)) {
            _events.trySend(Event.AskWritePermission)
            return
        }
        val chosen = s.selected
        _state.update { it.copy(phase = Phase.IMPORTING, done = 0, total = chosen.size) }
        viewModelScope.launch {
            val added = repo.import(file, account, chosen) { done -> _state.update { it.copy(done = done) } }
            runCatching { prefs.setContactAccount(account.key) }
            _state.update { it.copy(phase = Phase.DONE, added = added, done = it.total) }
        }
    }

    /**
     * Ответ системы на запрос WRITE_CONTACTS: выдано — импорт; отказ — экран говорит,
     * что без доступа к контактам импорт невозможен, и ведёт в настройки приложения:
     * здесь нужно действие человека (правило владельца 08.11.2026 — только такое показывается).
     */
    fun writePermissionResult(granted: Boolean) {
        if (granted) {
            start()
        } else {
            Logger.i(TAG, "Запись контактов не разрешена — импорт ждёт разрешения")
            _state.update { it.copy(phase = Phase.NO_PERMISSION) }
        }
    }

    /** Вернулись из настроек приложения: разрешили — снова список. */
    fun recheckPermission() {
        if (_state.value.phase == Phase.NO_PERMISSION && PermissionGuard.canWriteContacts(app)) {
            _state.update { it.copy(phase = Phase.READY) }
        }
    }
}
