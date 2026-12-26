package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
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
    fun pinNumber(e164: String): Boolean
    fun unpinNumber(e164: String): Job
    fun unpinKey(key: String): Job
    fun isPinned(e164: String): Boolean
    fun movePinned(key: String, up: Boolean): Job
    fun pinnedEntries(): List<PinnedEntry>
    /** Закреплён ли контакт — для предупреждения в подтверждении удаления. */
    fun isContactPinned(contactId: Long): Boolean
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class PinnedPart @Inject constructor(
    private val prefs: Prefs,
    private val pinned: PinnedController,
    ctx: VmContext
) : VmPart(ctx), PinnedActions {
    // ── Закреплённые абоненты ──────────────────────────────────────────────

    override val pinnedNumbers = prefs.pinnedNumbers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /*
     * Закрепление контакта, а не номера (1.3.2) — устройство в PinnedContacts,
     * запись и сборка списка — в PinnedController (1.3.4). Снаружи
     * по-прежнему передаётся номер: ViewModel сама находит, есть ли он в книге.
     */
    private fun lookupKeyFor(e164: String): String? =
        state.value.contacts.firstOrNull { c -> c.numbers.any { it.e164 == e164 } }?.lookupKey

    /**
     * Закрепить номер вверху журнала.
     *
     * @return false, если достигнут предел — интерфейс тогда объяснит
     *         причину, а не сделает вид, что всё получилось
     */
    override fun pinNumber(e164: String): Boolean {
        val lookupKey = lookupKeyFor(e164)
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

    override fun unpinNumber(e164: String) = viewModelScope.launch {
        pinned.unpin(pinnedNumbers.value, e164, lookupKeyFor(e164))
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

    override fun isPinned(e164: String): Boolean =
        PinnedContacts.isSubscriberPinned(pinnedNumbers.value, e164, lookupKeyFor(e164))

    override fun movePinned(key: String, up: Boolean) = viewModelScope.launch {
        pinned.move(pinnedNumbers.value, key, up)
    }

    /*
     * Перевод старых закреплений по номеру на контакты — как только
     * загружены контакты, и после каждого их изменения (номер могли
     * добавить в книгу).
     */
    init {
        viewModelScope.launch {
            combine(
                prefs.pinnedNumbers,
                _state.map { it.contacts }.distinctUntilChanged()
            ) { pins, contacts -> pins to contacts }
                .collect { (pins, contacts) ->
                    pinned.migrateIfNeeded(pins, contacts)?.let { (before, after) ->
                        Logger.i(TAG, "Закреплённые переведены на контакты: $before → $after")
                    }
                }
        }
    }

    override fun pinnedEntries(): List<PinnedEntry> =
        PinnedController.entries(pinnedNumbers.value, state.value.contacts, state.value.callLog)

    /** Закреплён ли контакт — для предупреждения в подтверждении удаления. */
    override fun isContactPinned(contactId: Long): Boolean =
        state.value.contacts.firstOrNull { it.id == contactId }
            ?.let { PinnedController.isContactPinned(pinnedNumbers.value, it) } == true
}


/** Тег журнала — прежний, «DialerVM»: строки в журнале разработчика не меняются. */
private const val TAG = "DialerVM"
