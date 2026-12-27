package com.ogneliss.dialer.ui.vm

import android.app.Application
import com.ogneliss.dialer.R
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.log.Logger
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.background.CallbackReminder

/**
 * НАПОМИНАНИЯ ПЕРЕЗВОНИТЬ (вынесено из DialerViewModel в 2.9.17, техдолг, этап 4):
 * постановка, отмена, список, окно выбора срока.
 */
interface ReminderActions {
    fun remindLater(number: String, name: String?, delayMinutes: Long): Job
    fun cancelReminder(number: String): Job
    val activeReminders: StateFlow<List<RemindersRepository.Reminder>>
    val reminderRequest: StateFlow<CallLogGroup?>
    fun requestReminder(group: CallLogGroup)
    fun dismissReminderRequest()
    fun scheduleReminderAt(number: String, displayName: String?, atMillis: Long)
    fun remindAt(number: String, displayName: String?, atMillis: Long): Job
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class RemindersPart @Inject constructor(
    private val app: Application,
    private val reminders: RemindersRepository,
    ctx: VmContext
) : VmPart(ctx), ReminderActions {
    /*
     * Постановка идёт через репозиторий, а не напрямую в AlarmManager:
     * напоминание должно попасть и в базу, иначе его не увидеть,
     * не отменить и не восстановить после перезагрузки.
     */
    override fun remindLater(number: String, name: String?, delayMinutes: Long) =
        viewModelScope.launch {
            reminders.schedule(
                number, name, System.currentTimeMillis() + delayMinutes * 60_000L
            )
        }

    /**
     * Отмена напоминания: из карточки абонента и из списка. С «Отменить» (2.11.14):
     * срок, набранный руками, терялся от одного случайного касания.
     */
    override fun cancelReminder(number: String) = viewModelScope.launch {
        val before = current(number)
        reminders.cancel(number)
        if (before != null) notify(R.string.msg_reminder_deleted) { restore(number, before) }
    }

    /** Напоминание номера сейчас: к нему возвращает «Отменить». */
    private suspend fun current(number: String): RemindersRepository.Reminder? =
        suspendRunCatching { reminders.forNumber(PhoneFormatter.toE164(number)).first() }.getOrNull()

    /** Вернуть [before]; не было или срок уже прошёл — просто без напоминания. */
    private fun restore(number: String, before: RemindersRepository.Reminder?) {
        viewModelScope.launch {
            if (before != null && before.atMillis > System.currentTimeMillis()) {
                reminders.schedule(before.e164, before.displayName, before.atMillis)
            } else reminders.cancel(number)
        }
    }

    /**
     * Готовый срок («Через час», «Завтра утром») — ставится сразу, без окна даты
     * и времени (2.11.14). Было: после выбора срока открывалось второе окно с тем же
     * временем и «Сохранить» — два окна ради одного касания. Промах по строке виден
     * в сообщении со временем, «Отменить» возвращает прежнее напоминание.
     */
    override fun remindAt(number: String, displayName: String?, atMillis: Long): Job {
        _reminderRequest.value = null
        return viewModelScope.launch {
            val before = current(number)
            reminders.schedule(number, displayName, atMillis)
            val sameDay = java.text.DateFormat.getDateInstance().let {
                it.format(java.util.Date(atMillis)) == it.format(java.util.Date())
            }
            val at = if (sameDay) java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
            else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            notify(R.string.msg_reminder_set, at.format(java.util.Date(atMillis))) { restore(number, before) }
        }
    }

    /**
     * Активные напоминания.
     *
     * Список нужен трём местам сразу: значок в строке журнала, значок
     * в контактах и блок в карточке. Один поток на всех, чтобы значок
     * и карточка не расходились.
     */
    override val activeReminders = reminders.active
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ── Напоминание перезвонить ────────────────────────────────────────────

    /*
     * Здесь жил запрос подтверждения удаления свайпом (deleteRequest,
     * окно в RootScreen). 2.1.0: свайп удаляет сразу, с «Отменить» —
     * разбор у handleSwipe.
     */

    /**
     * Запрос напоминания.
     *
     * Раньше напоминание ставилось молча на час вперёд: человек
     * не знал, сработало ли, и не мог задать нужный срок. А срок зависит
     * от дела — «освободится через пять минут» и «позвонить в банк
     * завтра» требуют разного.
     */
    private val _reminderRequest = MutableStateFlow<CallLogGroup?>(null)
    override val reminderRequest: StateFlow<CallLogGroup?> = _reminderRequest

    override fun requestReminder(group: CallLogGroup) { _reminderRequest.value = group }
    override fun dismissReminderRequest() { _reminderRequest.value = null }

    /** Постановка напоминания с подтверждением. */
    /**
     * @param atMillis точное время срабатывания.
     *
     * Раньше сюда приходила задержка в минутах, и это ограничивало
     * сутками: у варианта «завтра в девять» задержки нет — она зависит
     * от того, который сейчас час. Теперь время выбирается в окне
     * и приходит готовым.
     */
    override fun scheduleReminderAt(number: String, displayName: String?, atMillis: Long) {
        viewModelScope.launch { reminders.schedule(number, displayName, atMillis) }
        _reminderRequest.value = null

        /*
         * Было: подтверждение «Напоминание: Имя», а без разрешения на точные
         * будильники (Android 12+) — десятисекундное «…может прийти позже»
         * с кнопкой «Настроить».
         *
         * Стало (2.1.0, правило автора 07.11.2026: успех не подтверждается,
         * о некритичном не сообщаем): напоминание просто ставится. Значок
         * появляется в журнале и карточке; неточное придёт позже, но придёт.
         * Включить точность можно в «Разрешениях» настроек; здесь — только
         * строка в журнал разработчика.
         */
        if (!CallbackReminder.canScheduleExact(app)) {
            Logger.i(TAG, "Напоминание без точных будильников: система может сдвинуть срок")
        }
    }
}


/** Тег журнала — прежний, «DialerVM»: строки в журнале разработчика не меняются. */
private const val TAG = "DialerVM"
