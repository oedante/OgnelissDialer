package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.widget.PinnedWidget
import android.app.Application
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * ЗАКРЕПЛЁННЫЕ АБОНЕНТЫ (вынесено из DialerViewModel в 2.9.17, техдолг, этап 4).
 * Устройство — PinnedContacts, запись и сборка списка — PinnedController.
 */
interface PinnedActions {
    val pinnedNumbers: StateFlow<List<String>>
    /** [contactId] — контакт строки, если известен: один номер бывает у двух контактов. */
    fun pinNumber(e164: String, contactId: Long? = null): Boolean
    fun unpinNumber(e164: String, contactId: Long? = null): Job
    fun unpinKey(key: String): Job
    fun isPinned(e164: String, contactId: Long? = null): Boolean
    fun movePinned(key: String, up: Boolean): Job
    fun pinnedEntries(): List<PinnedEntry>
    /** Закреплён ли контакт — для предупреждения в подтверждении удаления. */
    fun isContactPinned(contactId: Long): Boolean
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class PinnedPart @Inject constructor(
    private val app: Application,
    private val prefs: Prefs,
    private val pinned: PinnedController,
    private val contactsRepo: ContactsRepository,
    ctx: VmContext
) : VmPart(ctx), PinnedActions {
    // ── Закреплённые абоненты ──────────────────────────────────────────────

    override val pinnedNumbers = prefs.pinnedNumbers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val ownNumber = prefs.ownNumber.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /*
     * Закрепление контакта, а не номера (1.3.2) — устройство в PinnedContacts,
     * запись и сборка списка — в PinnedController (1.3.4). Снаружи
     * по-прежнему передаётся номер: ViewModel сама находит, есть ли он в книге.
     */
    private fun lookupKeyFor(e164: String, contactId: Long?): String? = state.value.contacts.let { contacts ->
        contactId?.let { id -> contacts.firstOrNull { it.id == id } } ?: ContactMatch.bestFor(contacts, e164)
    }?.lookupKey

    /** Кто закреплён сейчас — правило у PinnedPeople, общее с журналом. */
    private fun people(): PinnedPeople = PinnedPeople.of(pinnedNumbers.value, state.value.contacts, ownCards())

    private fun ownCards(): List<Contact> = if (pinnedNumbers.value.isEmpty()) emptyList() else {
        ContactMatch.ownCards(
            state.value.contacts,
            ContactMatch.ownNumbers(ownNumber.value, state.value.sims.map { it.number })
        )
    }

    /**
     * Закрепить номер вверху журнала.
     *
     * @return false, если достигнут предел — интерфейс тогда объяснит
     *         причину, а не сделает вид, что всё получилось
     */
    override fun pinNumber(e164: String, contactId: Long?): Boolean {
        // Человек уже закреплён, пусть и по другому номеру, — второй строки не нужно
        if (isPinned(e164, contactId)) return true
        val lookupKey = lookupKeyFor(e164, contactId)
        // Предел проверяется сразу: ответ нужен интерфейсу до записи
        if (PinnedContacts.pinSubscriber(pinnedNumbers.value, e164, lookupKey) == null) return false
        viewModelScope.launch {
            pinned.pin(pinnedNumbers.value, e164, lookupKey)
            /*
             * Полное обновление, а не только перестановка групп: закреплённый
             * мог не попасть в загруженную страницу журнала
             */
            refresh()
        }
        return true
    }

    override fun unpinNumber(e164: String, contactId: Long?) = viewModelScope.launch {
        pinned.unpin(pinnedNumbers.value, people().keysToUnpin(e164, contactId))
        // Как и закрепление: обновляем всё, а не только порядок групп
        refresh()
    }

    /** Открепление из списка «Закреплённые» — по записи, а не по номеру. */
    override fun unpinKey(key: String) = viewModelScope.launch {
        val before = pinnedNumbers.value
        val name = pinnedEntries().firstOrNull { it.key == key }?.let { it.displayName ?: it.formattedNumber }
        pinned.unpinKey(before, key)
        refresh()
        // Место в порядке возвращается вместе с записью (2.11.14)
        if (name != null) {
            notify(R.string.msg_unpinned, name) {
                viewModelScope.launch {
                    pinned.restore(pinnedNumbers.value, before, key)
                    refresh()
                }
            }
        }
    }

    override fun isPinned(e164: String, contactId: Long?): Boolean = people().indexOf(e164, contactId) >= 0

    override fun movePinned(key: String, up: Boolean) = viewModelScope.launch {
        pinned.move(pinnedNumbers.value, key, up)
    }

    /*
     * Закрепления — вслед за книгой: как только загружены контакты и после
     * каждого их изменения. Номер могли добавить в книгу, а у исправленного
     * контакта ключ и номер становятся другими (28.12.2026).
     */
    init {
        viewModelScope.launch {
            combine(
                prefs.pinnedNumbers,
                _state.map { it.contacts }.distinctUntilChanged()
            ) { pins, contacts -> pins to contacts }
                .collect { (pins, contacts) ->
                    val changed = pinned.migrateIfNeeded(pins, contacts, contactsRepo::currentLookupKey)
                    if (changed != null) {
                        Logger.i(TAG, "Закреплённые обновлены по книге: ${changed.first} → ${changed.second}")
                    } else if (pins.isNotEmpty()) {
                        // Записи те же, но имя или фото контакта могли смениться — виджет показывает их
                        PinnedWidget.update(app)
                    }
                }
        }
    }

    override fun pinnedEntries(): List<PinnedEntry> =
        PinnedController.entries(pinnedNumbers.value, state.value.contacts, state.value.callLog, ownCards())

    /** Закреплён ли контакт — для предупреждения в подтверждении удаления. */
    override fun isContactPinned(contactId: Long): Boolean =
        state.value.contacts.firstOrNull { it.id == contactId }
            ?.let { PinnedController.isContactPinned(pinnedNumbers.value, it) } == true
}


/** Тег журнала — прежний, «DialerVM»: строки в журнале разработчика не меняются. */
private const val TAG = "DialerVM"
