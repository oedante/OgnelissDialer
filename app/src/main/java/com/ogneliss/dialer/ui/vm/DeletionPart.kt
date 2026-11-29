package com.ogneliss.dialer.ui.vm

import androidx.compose.runtime.Stable
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.di.DefaultDispatcher
import com.ogneliss.dialer.log.Logger
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * УДАЛЕНИЕ ИЗ ЖУРНАЛА (вынесено из DialerViewModel в 2.9.18, техдолг, этап 4б):
 * массовое, очистка журнала, удаление с «Отменить» (1.5.7).
 */
interface DeletionActions {
    fun deleteGroups(groups: Collection<CallLogGroup>): Job
    fun clearLog(): Job
    val pendingDeletion: StateFlow<Set<String>>
    fun deleteGroupsWithUndo(groups: Collection<CallLogGroup>)
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class DeletionPart @Inject constructor(
    private val callLogRepo: CallLogRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    /** Строки журнала — ключи снимаются, когда строк удалённого уже нет. */
    private val rowsPart: RowsPart,
    ctx: VmContext
) : VmPart(ctx), DeletionActions {
    /**
     * Своя область удаления: человек мог уйти из приложения сразу после удаления —
     * разбор «Почему appScope» у deleteGroupsWithUndo. Как appScope DialerViewModel до 2.9.18.
     */
    private val appScope = CoroutineScope(SupervisorJob() + defaultDispatcher)

    // ── Массовые операции ──────────────────────────────────────────────────

    /**
     * Удаление нескольких карточек журнала разом.
     *
     * Удаляется по конкретным идентификаторам записей, а не по номерам:
     * при группировке по абоненту одна карточка содержит вызовы
     * с нескольких номеров, и удаление по номеру снесло бы не то.
     *
     * @return сколько карточек удалось удалить
     */
    override fun deleteGroups(groups: Collection<CallLogGroup>) = viewModelScope.launch {
        var deleted = 0
        groups.forEach { group ->
            if (callLogRepo.deleteGroup(group)) deleted++
        }
        Logger.i("CallLog", "Массовое удаление: $deleted из ${groups.size}")
        refresh()
    }




    override fun clearLog() = viewModelScope.launch { callLogRepo.clearAll(); refresh() }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * УДАЛЕНИЕ С «ОТМЕНИТЬ», КАК В TELEGRAM (1.5.7)
     * ══════════════════════════════════════════════════════════════════════
     * Из системного журнала запись удаляется навсегда, поэтому раньше
     * отмены не было вовсе (разбор у handleSwipe). Теперь удаление
     * откладывается: строки пропадают с экрана сразу, внизу — «Удалено
     * из журнала · Отменить», а из системного журнала записи уходят,
     * когда сообщение погаснет. «Отменить» — строки возвращаются,
     * журнал не тронут.
     *
     * ── Если сообщение не показалось ───────────────────────────────────────
     * Экран могли закрыть, а очередь сообщений — отстать. Запасной таймер
     * удаляет и без сообщения, но позже: отмена всегда успевает раньше.
     * Удаление выполняется один раз — кто бы ни сработал первым.
     *
     * ── Почему appScope ────────────────────────────────────────────────────
     * Человек мог уйти из приложения сразу после удаления: viewModelScope
     * отменился бы вместе с экраном, и записи вернулись бы в журнал.
     */
    private val _pendingDeletion = MutableStateFlow<Set<String>>(emptySet())
    /** Ключи записей, удалённых с «Отменить», — экран их уже не показывает. */
    override val pendingDeletion: StateFlow<Set<String>> = _pendingDeletion

    override fun deleteGroupsWithUndo(groups: Collection<CallLogGroup>) {
        val batch = groups.filter { it.key !in _pendingDeletion.value }
        if (batch.isEmpty()) return
        val keys = batch.mapTo(HashSet()) { it.key }
        _pendingDeletion.update { it + keys }

        val settled = java.util.concurrent.atomic.AtomicBoolean(false)
        var fallback: Job? = null
        val commit: () -> Unit = {
            if (settled.compareAndSet(false, true)) {
                fallback?.cancel()
                appScope.launch {
                    var deleted = 0
                    batch.forEach { group ->
                        if (runCatching { callLogRepo.deleteGroup(group) }.getOrDefault(false)) deleted++
                    }
                    Logger.i("CallLog", "Удаление с отменой: $deleted из ${batch.size}")
                    withContext(Dispatchers.Main) { refresh() }
                    // Ключи снимаются, когда журнал уже перечитан без этих
                    // записей: иначе строки мелькнули бы на миг между снятием
                    // и перечитыванием
                    withTimeoutOrNull(REFRESH_WAIT_MS) {
                        state.first { s -> s.callLog.none { it.key in keys } }
                        rowsPart.rows.first { r -> r.none { it.key in keys } }
                    }
                    _pendingDeletion.update { it - keys }
                }
            }
        }
        fallback = appScope.launch {
            delay(UNDO_FALLBACK_MS)
            commit()
        }
        val single = batch.singleOrNull()
        notify(
            textRes = if (single != null) R.string.msg_deleted_from_log else R.string.msg_deleted_from_log_many,
            arg = if (single != null) null else batch.size.toString(),
            onTimeout = commit
        ) {
            if (settled.compareAndSet(false, true)) {
                // Таймер к этому времени уже заведён (присвоен выше) — без «?.»
                fallback.cancel()
                _pendingDeletion.update { it - keys }
            }
        }
    }



    private companion object {
        /**
         * Удаление с «Отменить» (1.5.7): запасной срок, если сообщение
         * так и не показалось. Сообщение гаснет через 4 с, но может ждать
         * в очереди за другим — срок с запасом.
         */
        const val UNDO_FALLBACK_MS = 12_000L

        /** Сколько ждать перечитанного журнала после удаления. */
        const val REFRESH_WAIT_MS = 3_000L
    }
}
