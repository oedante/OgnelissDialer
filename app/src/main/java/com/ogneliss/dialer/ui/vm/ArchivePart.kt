package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.settings.Prefs
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups

/**
 * АРХИВ И ЗАКРЕПЛЕНИЕ ПЕРЕПИСОК, АРХИВ ЖУРНАЛА (вынесено из DialerViewModel
 * в 2.9.17, техдолг, этап 4). Правила архива — data/ArchiveRules.kt.
 */
interface ArchiveActions {
    val smsPinned: StateFlow<List<String>>
    fun toggleSmsPin(address: String): Job
    fun unpinSms(address: String): Job
    val smsArchived: StateFlow<Map<String, Long>>
    val callArchivedIds: StateFlow<Set<Long>>
    fun archiveSms(threads: Map<String, Long>)
    fun unarchiveSms(addresses: Collection<String>)
    fun forgetSmsThreads(addresses: Collection<String>)
    fun archiveGroups(groups: Collection<CallLogGroup>)
    fun unarchiveGroups(groups: Collection<CallLogGroup>)
    /** Группы SMS (2.10.4, SmsGroups). */
    val smsGroups: StateFlow<List<SmsGroup>>
    fun saveSmsGroup(group: SmsGroup)
    fun setSmsGroupPinned(id: String, on: Boolean)
    fun setSmsGroupHidden(id: String, on: Boolean)
    fun deleteSmsGroup(id: String)
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class ArchivePart @Inject constructor(
    private val prefs: Prefs,
    ctx: VmContext
) : VmPart(ctx), ArchiveActions {
    /** Закреплённые переписки (2.1.0) — отдельно от закреплённых журнала. */
    override val smsPinned = prefs.smsPinned
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    override fun toggleSmsPin(address: String) = viewModelScope.launch {
        val key = smsPinKey(address)
        val now = smsPinned.value
        prefs.setSmsPinned(if (key in now) now - key else now + key)
    }

    /** Открепить (после удаления переписки): именно снять, а не переключить. */
    override fun unpinSms(address: String) = viewModelScope.launch {
        prefs.setSmsPinned(smsPinned.value - smsPinKey(address))
    }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * АРХИВ ЖУРНАЛА И SMS (2.1.0) — одним блоком
     * ══════════════════════════════════════════════════════════════════════
     * Автор, 07.11.2026: долгое нажатие на портрет — режим выбора
     * с «Удалить» и «В архив». Было — только удаление (необратимое),
     * стало — архив: запись уходит из списка, но не стирается; новый
     * звонок или сообщение возвращает её сами. Правила — ArchiveRules.
     * «Отменить» — тем же сообщением с кольцом, что у удаления.
     */
    override val smsArchived = prefs.smsArchived
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    override val callArchivedIds = prefs.callArchived
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Переписки в архив: адрес → дата последнего сообщения. */
    override fun archiveSms(threads: Map<String, Long>) {
        if (threads.isEmpty()) return
        val now = System.currentTimeMillis()
        val added = threads.entries.associate { (address, last) ->
            smsPinKey(address) to ArchiveRules.smsArchiveTime(now, last)
        }
        viewModelScope.launch { prefs.updateSmsArchived { it + added } }
        notify(
            textRes = R.string.msg_archived_many,
            arg = added.size.toString()
        ) {
            viewModelScope.launch { prefs.updateSmsArchived { it - added.keys } }
        }
    }

    /*
     * Вернуть переписки из архива. 2.1.0: было — «Возвращено из архива»
     * внизу, стало — молча (правило автора 07.11.2026: успех не
     * подтверждается — переписка и так появилась в списке).
     */
    override fun unarchiveSms(addresses: Collection<String>) {
        if (addresses.isEmpty()) return
        val keys = addresses.mapTo(HashSet()) { smsPinKey(it) }
        viewModelScope.launch { prefs.updateSmsArchived { it - keys } }
    }

    /*
     * Удалённые переписки — забыть разом: снять закрепление и убрать
     * из архива. Одной записью, а не unpinSms на каждую: при удалении
     * нескольких сразу каждая читала бы прежний список и затирала
     * соседнюю.
     */
    override fun forgetSmsThreads(addresses: Collection<String>) {
        if (addresses.isEmpty()) return
        val keys = addresses.mapTo(HashSet()) { smsPinKey(it) }
        viewModelScope.launch {
            if (smsPinned.value.any { it in keys }) prefs.setSmsPinned(smsPinned.value - keys)
            if (smsArchived.value.keys.any { it in keys }) prefs.updateSmsArchived { it - keys }
        }
    }

    /** Карточки журнала в архив — все их записи; «Отменить» снимает только добавленное. */
    override fun archiveGroups(groups: Collection<CallLogGroup>) {
        if (groups.isEmpty()) return
        val ids = groups.flatMapTo(HashSet()) { ArchiveRules.callIds(it) }
        val added = ids - callArchivedIds.value
        viewModelScope.launch { prefs.updateCallArchived { it + ids } }
        notify(
            textRes = R.string.msg_archived_many,
            arg = groups.size.toString()
        ) {
            viewModelScope.launch { prefs.updateCallArchived { it - added } }
        }
    }

    /*
     * Вернуть карточки из архива. Удаление из архива — обычное
     * deleteGroupsWithUndo: id остаются в записи, и «Отменить» возвращает
     * запись в архив, а не в журнал. Id удалённых вызовов больше не
     * встретятся — лишняя строка цифр в настройке, вреда нет.
     *
     * 2.1.0: без сообщения «Возвращено из архива» — как у переписок выше.
     */
    override fun unarchiveGroups(groups: Collection<CallLogGroup>) {
        if (groups.isEmpty()) return
        val ids = groups.flatMapTo(HashSet()) { ArchiveRules.callIds(it) }
        viewModelScope.launch { prefs.updateCallArchived { it - ids } }
    }

    /*
     * ГРУППЫ SMS (2.10.4) — здесь, рядом с закреплением и архивом переписок: список,
     * общая лента группы и редактор зовут одни действия, а «Отменить» удаления
     * переживает закрытие ленты (область VM всего приложения, а не экрана).
     */
    override val smsGroups = prefs.smsGroups
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Новая или изменённая: её участники уходят из других групп (SmsGroups.save). */
    override fun saveSmsGroup(group: SmsGroup) {
        viewModelScope.launch { prefs.updateSmsGroups { SmsGroups.save(it, group) } }
    }

    override fun setSmsGroupPinned(id: String, on: Boolean) = updateSmsGroup(id) { it.copy(pinned = on) }

    /** Скрытая — не в общем списке, открывается из «Фильтров». */
    override fun setSmsGroupHidden(id: String, on: Boolean) = updateSmsGroup(id) { it.copy(hidden = on) }

    /**
     * Удалить группу — сразу, с «Отменить»: сообщения не трогаются, переписки участников
     * возвращаются в общий список. «Отменить» возвращает группу на её место.
     */
    override fun deleteSmsGroup(id: String) {
        val before = smsGroups.value
        val index = before.indexOfFirst { it.id == id }
        if (index < 0) return
        val group = before[index]
        viewModelScope.launch { prefs.updateSmsGroups { SmsGroups.remove(it, id) } }
        notify(textRes = R.string.msg_sms_group_deleted) {
            viewModelScope.launch {
                prefs.updateSmsGroups { now ->
                    val restored = SmsGroups.save(now, group)
                    // На прежнее место, а не в конец: порядок групп — порядок человека
                    val back = restored.firstOrNull { it.id == id } ?: return@updateSmsGroups restored
                    restored.filterNot { it.id == id }.toMutableList()
                        .apply { add(index.coerceAtMost(size), back) }
                }
            }
        }
    }

    private fun updateSmsGroup(id: String, change: (SmsGroup) -> SmsGroup) {
        viewModelScope.launch { prefs.updateSmsGroups { list -> list.map { if (it.id == id) change(it) else it } } }
    }
}
