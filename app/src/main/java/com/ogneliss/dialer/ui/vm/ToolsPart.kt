package com.ogneliss.dialer.ui.vm

import android.app.Application
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.util.PhoneFormatter
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.util.PreDialWarning

/**
 * ИНСТРУМЕНТЫ (вынесено из DialerViewModel в 2.9.17, техдолг, этап 4): выгрузки
 * и резервная копия, внешние определители, статистика, быстрый набор,
 * псевдозвонок, предупреждение перед набором. Звонок по цифре быстрого набора
 * (dialSpeedDial) — в DialerViewModel: звонит она.
 */
interface ToolActions {
    fun topContacts(): List<Pair<String, NumberStats>>
    suspend fun networkNameOf(e164: String): String?
    suspend fun buildHistoryExport(group: CallLogGroup): String?
    suspend fun buildCallLogCsv(): String?
    fun callLogCsvFileName(): String
    fun exportFileName(group: CallLogGroup): String
    suspend fun historyFor(number: String): List<CallLogEntry>
    fun computeStats(): CallStatsCalculator.CallStats
    val enabledLookupProviders: StateFlow<Set<String>>
    suspend fun availableLookupProviders(): List<DirectoryProvider>
    fun setLookupProvider(id: Long, enabled: Boolean): Job
    fun suggestedBackupFileName(): String
    suspend fun exportBackup(uri: android.net.Uri): Boolean
    suspend fun writeTextToUri(uri: android.net.Uri, text: String): Boolean
    suspend fun discardExport(uri: android.net.Uri)
    suspend fun buildLogText(): String?
    suspend fun readBackup(uri: android.net.Uri): com.ogneliss.dialer.backup.ImportPlan?
    fun importBackup(plan: com.ogneliss.dialer.backup.ImportPlan): Job
    fun setFakeCallNumber(number: String): Job
    val fakeCallAt: StateFlow<Long>
    val fakeCallCaller: StateFlow<String>
    fun rememberFakeCallAt(atMillis: Long): Job
    fun forgetFakeCall(): Job
    val speedDial: StateFlow<List<SpeedDialEntry>>
    suspend fun speedDialFor(digit: Int): SpeedDialEntry?
    fun assignSpeedDial(digit: Int, number: String, name: String?): Job
    fun clearSpeedDial(digit: Int): Job
    fun checkBeforeDial(number: String): com.ogneliss.dialer.util.PreDialWarning.Warning?
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class ToolsPart @Inject constructor(
    private val app: Application,
    private val prefs: Prefs,
    private val statsRepo: CallStatsRepository,
    private val networkNames: NetworkNames,
    private val exporter: com.ogneliss.dialer.backup.ExportController,
    private val callLogRepo: CallLogRepository,
    private val directoryRepo: DirectoryLookupRepository,
    private val contactsRepo: ContactsRepository,
    private val speedDialStore: com.ogneliss.dialer.settings.SpeedDialStore,
    private val numberInfoRepo: NumberInfoRepository,
    ctx: VmContext
) : VmPart(ctx), ToolActions {
    override fun topContacts() = statsRepo.topContacts()

    /**
     * История вызовов по номеру для карточки абонента.
     *
     * Нужна, когда карточка открыта из списка контактов: в загруженной
     * странице журнала вызовов этого человека может не быть вовсе,
     * а история у него есть — просто глубже. Запрос идёт с условием
     * по номеру, а не выборкой всего журнала.
     */
    override suspend fun historyFor(number: String) = callLogRepo.historyFor(number)

    /** Имя от оператора по номеру (1.8.0) — для карточки абонента; null — не приходило. */
    override suspend fun networkNameOf(e164: String): String? =
        if (e164.isBlank()) null else networkNames.get(e164)

    // ── Экспорт истории по абоненту ────────────────────────────────────────

    /**
     * Текст выгрузки по абоненту.
     *
     * Собирается в фоне: чтение истории из провайдера плюс форматирование
     * дат для каждой записи. На абоненте с сотней звонков это заметно.
     *
     * @return текст или null, если историю не удалось прочитать
     */
    // ── Выгрузки — ExportController (1.3.4) ────────────────────────────────

    override suspend fun buildHistoryExport(group: CallLogGroup): String? =
        exporter.historyText(group, state.value.notes[group.e164], state.value.spamMarks[group.e164]?.type)

    override suspend fun buildCallLogCsv(): String? = exporter.callLogCsv(state.value.contacts)

    override fun callLogCsvFileName(): String = exporter.callLogCsvFileName()

    override fun exportFileName(group: CallLogGroup): String = exporter.historyFileName(group)

    // ── Статистика ─────────────────────────────────────────────────────────

    /**
     * Сводка по загруженному журналу.
     * Расчёт вынесен в CallStatsCalculator — чистую функцию с тестами.
     */
    override fun computeStats(): CallStatsCalculator.CallStats =
        CallStatsCalculator.calculate(state.value.callLog)

    // ── Внешние определители номера ────────────────────────────────────────

    /**
     * Провайдеры, включённые пользователем поимённо.
     * Пустой набор — состояние по умолчанию: ни один не включён.
     */
    override val enabledLookupProviders: StateFlow<Set<String>> = prefs.externalLookupIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    override suspend fun availableLookupProviders(): List<DirectoryProvider> =
        suspendRunCatching { directoryRepo.availableProviders() }.getOrDefault(emptyList())

    override fun setLookupProvider(id: Long, enabled: Boolean) = viewModelScope.launch {
        val current = prefs.externalLookupIds.first()
        val updated = if (enabled) current + id.toString() else current - id.toString()
        prefs.setExternalLookupIds(updated)
        Logger.i("Lookup", "Внешний определитель: ${if (enabled) "включён" else "выключен"}")
    }

    // ── Резервное копирование ──────────────────────────────────────────────

    override fun suggestedBackupFileName(): String = exporter.backupFileName()

    override suspend fun exportBackup(uri: android.net.Uri): Boolean = exporter.exportBackup(uri)

    override suspend fun writeTextToUri(uri: android.net.Uri, text: String): Boolean = exporter.writeText(uri, text)

    /** Выгрузка не удалась — убрать пустой файл, созданный окном выбора (2.1.0). */
    override suspend fun discardExport(uri: android.net.Uri) = exporter.discard(uri)

    override suspend fun buildLogText(): String? = exporter.logText()

    override suspend fun readBackup(uri: android.net.Uri) = exporter.readBackup(uri)

    // В области VM, а не экрана: поворот посреди записи не должен её обрывать (2.12.4)
    override fun importBackup(plan: com.ogneliss.dialer.backup.ImportPlan) = viewModelScope.launch {
        if (exporter.importBackup(plan)) refresh() else notify(R.string.msg_import_failed)
    }

    /** Кто «звонит» при псевдозвонке. Пусто — случайный контакт. */
    override fun setFakeCallNumber(number: String) = viewModelScope.launch {
        prefs.setFakeCallNumber(number)
    }

    /**
     * Назначенный псевдозвонок: время и имя «звонящего».
     *
     * Окно псевдозвонка показывает и то, и другое. Без времени кнопка
     * «Отменить» нажимается вслепую: человек не знает, назначено ли
     * что-нибудь вообще.
     */
    override val fakeCallAt = prefs.fakeCallAt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** Имя или номер того, кто «позвонит». Пусто — случайный контакт. */
    override val fakeCallCaller = prefs.fakeCallNumber
        .map { number ->
            if (number.isBlank()) "" else {
                suspendRunCatching { contactsRepo.lookupByNumber(number) }.getOrNull()
                    ?: PhoneFormatter.format(number)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** Запомнить время назначенного псевдозвонка. */
    override fun rememberFakeCallAt(atMillis: Long) = viewModelScope.launch {
        prefs.setFakeCallAt(atMillis)
    }

    override fun forgetFakeCall() = viewModelScope.launch { prefs.setFakeCallAt(0L) }

    // ── Быстрый набор ──────────────────────────────────────────────────────

    override val speedDial = speedDialStore.entries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override suspend fun speedDialFor(digit: Int): SpeedDialEntry? = speedDialStore.get(digit)

    override fun assignSpeedDial(digit: Int, number: String, name: String?) = viewModelScope.launch {
        speedDialStore.assign(digit, number, name)
        Logger.i("SpeedDial", "Цифра $digit назначена на ${Logger.mask(number)}")
    }

    override fun clearSpeedDial(digit: Int) = viewModelScope.launch { speedDialStore.clear(digit) }

    // ── Предупреждение перед набором ───────────────────────────────────────

    /**
     * Проверка номера до начала вызова.
     * Возвращает null, если предупреждать не о чем.
     */
    override fun checkBeforeDial(number: String): PreDialWarning.Warning? {
        // Экстренный номер — без подсказок (1.3.2): «может оказаться
        // платным» под 112 неверно и отвлекает в худший момент
        if (com.ogneliss.dialer.util.EmergencyNumbers.isEmergency(app, number)) return null

        val e164 = PhoneFormatter.toE164(number)
        val known = state.value.contacts.any { c -> c.numbers.any { it.e164 == e164 } }
        val info = state.value.numberInfo[e164]
            ?: numberInfoRepo.describe(number, known)

        val warning = PreDialWarning.evaluate(
            category = info.category,
            isInContacts = known,
            country = info.country
        )
        return warning.takeIf { it.level != PreDialWarning.Level.NONE }
    }
}
