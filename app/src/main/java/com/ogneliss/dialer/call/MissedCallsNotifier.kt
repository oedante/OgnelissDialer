package com.ogneliss.dialer.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.concurrency.runInBackground
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.NotificationPermission
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.launch

/**
 * ══════════════════════════════════════════════════════════════════════════
 * ПРОПУЩЕННЫЕ ВЫЗОВЫ — УВЕДОМЛЕНИЕ И СЧЁТЧИК НА ЗНАЧКЕ ПРИЛОЖЕНИЯ (1.2.4)
 * ══════════════════════════════════════════════════════════════════════════
 *
 * ── Откуда берётся число на значке ──────────────────────────────────────────
 * У Android нет способа «нарисовать число на значке» напрямую. Значок
 * получает отметку, пока у приложения есть уведомление в канале, где
 * разрешены отметки (setShowBadge). Число берётся из setNumber — его
 * показывают лаунчеры, которые умеют числа (Samsung, Xiaomi, Honor,
 * многие сторонние); остальные ставят точку, а число видно по долгому
 * нажатию на значок. Библиотеки для «прямой» отметки (ShortcutBadger)
 * держались на закрытых API производителей и перестали работать —
 * путь через уведомление единственный надёжный.
 *
 * ── Откуда берётся счёт ─────────────────────────────────────────────────────
 * Пропущенные считает сама система (Telecom) — по непрочитанным записям
 * журнала. Если у диалера по умолчанию есть приёмник
 * ACTION_SHOW_MISSED_CALLS_NOTIFICATION, система не рисует своё уведомление,
 * а присылает диалеру число и номер (MissedCallsReceiver ниже). Раньше
 * такого приёмника не было — уведомление рисовала система, и отметка
 * доставалась не нашему значку, а системной «Телефонии».
 *
 * ── Сброс ───────────────────────────────────────────────────────────────────
 * При открытии приложения и при исходящем звонке (clear): убираем своё
 * уведомление и просим систему отметить пропущенные прочитанными
 * (cancelMissedCallsNotification — доступно диалеру по умолчанию).
 * Система в ответ пришлёт число 0 — приёмник просто уберёт уведомление.
 *
 * ── Пропущенный после перезагрузки (2.10.6) ─────────────────────────────────
 * Отзыв пользователя с 4PDA: после каждой перезагрузки всплывало уведомление
 * о последнем пропущенном — даже недельной давности. Причина у нас: когда
 * уведомление рисует диалер (наш приёмник), cancelMissedCallsNotification
 * только гасит счётчик Telecom, а записи журнала НЕ трогает — «журнал
 * поправит сам диалер» (MissedCallNotifierImpl.clearMissedCalls в AOSP).
 * Мы не поправляли: пропущенные так и оставались новыми (Calls.NEW = 1),
 * и при загрузке Telecom перечитывал их из журнала и присылал снова.
 * Стало: при сбросе отмечаем их увиденными сами (markSeenInLog — как
 * системный Dialer: NEW = 0, IS_READ = 1). Накопленные прежними версиями
 * отмечаются один раз при первом открытии после обновления.
 */
object MissedCallsNotifier {

    const val CHANNEL = "missed_calls"

    /** Подпись для журнала приложения, не для экрана. */
    private const val LOG_WHAT = "пропущенные вызовы"
    private const val ID = 1003

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.missed_calls_channel),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                // Отметка на значке — ради неё канал и заведён отдельно
                setShowBadge(true)
            }
        )
    }

    /*
     * Сколько пропущенных сейчас на значке. Хранится, чтобы сброс при
     * каждом открытии приложения не дёргал систему зря: сброс помечает
     * записи журнала прочитанными, а это — лишняя перезагрузка журнала
     * при каждом возвращении в приложение.
     */
    private const val PREFS = "missed_calls"
    private const val KEY_COUNT = "count"
    /** Пропущенные, оставленные новыми до 2.10.6, отмечены (markSeenInLog). */
    private const val KEY_LOG_SEEN = "log_seen_2_10_6"

    private fun saveCount(context: Context, count: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_COUNT, count).apply()

    private fun savedCount(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_COUNT, 0)

    fun show(
        context: Context,
        count: Int,
        number: String?,
        /**
         * Без звука (1.8.0): пропущенный — от звонка, заглушённого тихими
         * часами. Разбор — QuietCallGate.missedIsQuiet.
         */
        silent: Boolean = false
    ) {
        saveCount(context, count.coerceAtLeast(0))
        if (count <= 0) {
            cancel(context)
            return
        }
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = context.resources.getQuantityString(R.plurals.missed_calls_title, count, count)
        /*
         * Номер скрыт (2.6.0): часть прошивок передаёт вместо номера «-1», «-2»,
         * «-3» (NumberPresentation). Это не номер: перезванивать и писать
         * некуда, а в строке — «Номер скрыт», а не «-2».
         */
        val presentation = com.ogneliss.dialer.data.NumberPresentation.of(null, number)
        /*
         * «Последний: …» — имя из книги, если есть (2.8.2, CallerCard.Info.name;
         * было — всегда номер), иначе номер; скрытый — «Номер скрыт».
         */
        fun textFor(card: CallerCard.Info?): String? = when {
            !number.isNullOrBlank() && presentation.hidden ->
                context.getString(R.string.missed_calls_last, com.ogneliss.dialer.ui.components.hiddenNumberLabel(context, presentation))
            else -> number?.takeIf { it.isNotBlank() }?.let {
                context.getString(R.string.missed_calls_last, card?.name ?: PhoneFormatter.format(it))
            }
        }
        /*
         * «ПЕРЕЗВОНИТЬ», «НАПИСАТЬ» И СМАХИВАНИЕ (2.1.0).
         *
         * Было: только касание — открыть приложение; смахнутое уведомление
         * оставляло счётчик на значке и непрочитанные в системе до следующего
         * запуска. Стало: две кнопки по последнему номеру (вызов через
         * Telecom — исходящий сам сбросит счётчик; «Написать» — своя
         * переписка или приложение SMS, ExternalApps.smsIntent) и сброс
         * счётчика при смахивании (CallControlReceiver → clear).
         */
        val last = number?.takeIf { it.isNotBlank() && !presentation.hidden }
        val callBack = last?.let {
            // 2.1.1: своим приложением, не общим ACTION_CALL — на Samsung оно
            // открывало выбор приложения без нас (CallNumberActivity)
            PendingIntent.getActivity(
                context, ID + 1,
                CallNumberActivity.intent(context, it),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val write = last?.let {
            PendingIntent.getActivity(
                context, ID + 2,
                ExternalApps.smsIntent(context, it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val dismissed = PendingIntent.getBroadcast(
            context, ID,
            Intent(context, CallControlReceiver::class.java).setAction(CallControlReceiver.ACTION_CLEAR_MISSED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Портрет последнего звонившего справа (2.8.2) — когда загрузится (CallerCard)
        CallerCard.notifyWithPhoto(context, last) { card ->
        // Пока грузилось фото, пришёл новый пропущенный — его покажет свой вызов show
        if (card != null && savedCount(context) != count) return@notifyWithPhoto
        val text = textFor(card)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_missed)  // 1.3.4: свой значок у каждого типа уведомления
            // 2.9.10: в шапке — «Ogneliss • Звонок» (автор: «в уведомлении писать на локальном языке звонок или SMS»)
            .setSubText(context.getString(R.string.notif_source_call))
            .setContentTitle(title)
            .apply { if (text != null) setContentText(text) }
            .apply { card?.photo?.let { setLargeIcon(it) } }
            .setNumber(count)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setContentIntent(open)
            .setDeleteIntent(dismissed)
            .apply {
                callBack?.let { addAction(0, context.getString(R.string.missed_call_back), it) }
                write?.let { addAction(0, context.getString(R.string.action_write), it) }
            }
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(silent)
            .build()
        NotificationPermission.notify(context, ID, notification, LOG_WHAT)
        }
        Logger.i("Missed", "Пропущенных: $count")
    }

    /*
     * ПРОПУЩЕННЫЕ, КОГДА НАШИ УВЕДОМЛЕНИЯ ЗАПРЕЩЕНЫ (2.1.0).
     *
     * Было: приёмник MissedCallsReceiver объявлен всегда — и Telecom,
     * увидев его у диалера по умолчанию, своё уведомление о пропущенном
     * не рисует, а отдаёт число нам. Если человек запретил приложению
     * уведомления (Android 13+: «Не разрешать» в первом же окне), наше
     * уведомление не показывалось — пропущенные исчезали бесследно.
     * Стало: уведомления запрещены — приёмник выключен, и Telecom рисует
     * пропущенный сам (его уведомление от имени системы); разрешили снова —
     * приёмник включается. Проверка — при открытии приложения, загрузке,
     * обновлении и в начале каждого входящего.
     */
    fun syncReceiver(context: Context) {
        runCatching {
            val allowed = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
            val pm = context.packageManager
            val component = android.content.ComponentName(context, MissedCallsReceiver::class.java)
            val wanted = if (allowed) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (pm.getComponentEnabledSetting(component) != wanted) {
                pm.setComponentEnabledSetting(component, wanted, android.content.pm.PackageManager.DONT_KILL_APP)
                Logger.i("Missed", if (allowed) "Пропущенные снова показывает приложение" else "Уведомления запрещены — пропущенные покажет система")
            }
        }.onFailure { Logger.w("Missed", "Приёмник пропущенных не переключён", it) }
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }

    /**
     * Сброс счётчика: при открытии приложения и исходящем звонке.
     *
     * @SuppressLint("MissingPermission"): cancelMissedCallsNotification помечен
     * MODIFY_PHONE_STATE — системным разрешением, которого у приложений нет.
     * Telecom пускает без него диалер по умолчанию; не он — SecurityException,
     * её ловит runCatching (как silenceRinger в OgnelissInCallService).
     */
    @android.annotation.SuppressLint("MissingPermission")
    fun clear(context: Context): kotlinx.coroutines.Job? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Нечего сбрасывать — систему не трогаем (разбор у savedCount);
        // один раз после обновления — отметить накопленные (разбор в шапке)
        if (savedCount(context) == 0) {
            return if (!prefs.getBoolean(KEY_LOG_SEEN, false)) markSeenInLog(context) else null
        }
        saveCount(context, 0)
        cancel(context)
        // В журнал — чтобы сброс было видно так же, как появление счётчика
        Logger.i("Missed", "Счётчик пропущенных сброшен")
        runCatching {
            context.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification()
        }.onFailure {
            // Не диалер по умолчанию — система не даст; своё уведомление
            // всё равно убрано
            Logger.w("Missed", "Системный счётчик пропущенных не сброшен", it)
        }
        return markSeenInLog(context)
    }

    /**
     * Пропущенные в журнале — увиденные (2.10.6, разбор в шапке): иначе
     * Telecom при загрузке находит их новыми и присылает уведомление снова.
     * Запрос к журналу — не в главном потоке: clear зовут onResume,
     * служба вызовов и приёмник. Нет разрешения на запись журнала (мы не
     * диалер по умолчанию — тогда журнал правит сама система) — пропускаем
     * молча: иначе запись в журнал приложения при каждом открытии.
     *
     * Возвращает работу (2.10.8): приёмник смахивания ждёт её до конца.
     */
    private fun markSeenInLog(context: Context): kotlinx.coroutines.Job? {
        val app = context.applicationContext
        if (!com.ogneliss.dialer.util.PermissionGuard.canWriteCallLog(app)) return null
        return kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        ).launch {
            runCatching {
                val values = android.content.ContentValues().apply {
                    put(android.provider.CallLog.Calls.NEW, 0)
                    put(android.provider.CallLog.Calls.IS_READ, 1)
                }
                app.contentResolver.update(
                    android.provider.CallLog.Calls.CONTENT_URI,
                    values,
                    "${android.provider.CallLog.Calls.NEW} = 1 AND ${android.provider.CallLog.Calls.TYPE} = ?",
                    arrayOf(android.provider.CallLog.Calls.MISSED_TYPE.toString())
                )
            }.onSuccess { marked ->
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_LOG_SEEN, true).apply()
                if (marked > 0) Logger.i("Missed", "Пропущенные отмечены увиденными в журнале: $marked")
            }.onFailure {
                Logger.w("Missed", "Пропущенные не отмечены увиденными в журнале", it)
            }
        }
    }
}

/**
 * Приёмник числа пропущенных от системы. Без него уведомление рисует
 * сама система, и отметка на значке нашему приложению не достаётся.
 * Защищён разрешением MODIFY_PHONE_STATE: его держит только система,
 * подделать рассылку стороннее приложение не может.
 */
class MissedCallsReceiver : BroadcastReceiver() {
    private companion object {
        // Для журнала
        const val MISSED_TAG = "Missed"
        const val PORTRAIT_WHAT = "Портрет в уведомлении о пропущенных"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        val number = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)
        // Пропущенный от звонка в тихие часы — без звука: иначе разбудил бы он (1.8.0)
        MissedCallsNotifier.show(context, count, number, silent = QuietCallGate.missedIsQuiet())
        // Имя и портрет — второй публикацией (CallerCard): процесс живёт, пока они грузятся
        runInBackground(MISSED_TAG, PORTRAIT_WHAT) { CallerCard.awaitLoads() }
    }
}
