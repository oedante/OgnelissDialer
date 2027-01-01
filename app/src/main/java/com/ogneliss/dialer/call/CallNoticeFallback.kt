package com.ogneliss.dialer.call

import android.app.Notification
import android.content.Context
import android.os.Build
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.NotificationPermission

/** Что показать о вызове — одно описание для службы и для обычного уведомления (2.12.3). */
internal data class CallNotice(
    val name: String,
    val number: String?,
    /** Вызов ещё звонит: с «Ответить» и «Отклонить». */
    val incoming: Boolean,
    /** Входящее всплывает и разворачивается на весь экран. */
    val alert: Boolean = false,
    /** Тихий входящий (тихие часы). */
    val quiet: Boolean = false,
    /** Начало разговора; 0 — «сейчас». */
    val connectedAt: Long = 0L,
    /** Ответ завершит текущий разговор (2.12.4): «Ответить» ведёт на экран выбора. */
    val endsCurrent: Boolean = false,
    /** Вызов, к которому относятся кнопки (2.12.4): CallManager.idOf. */
    val callId: Long = CallManager.NO_CALL
) {
    val kind: CallNoticeGuard.Kind
        get() = if (incoming) CallNoticeGuard.Kind.INCOMING else CallNoticeGuard.Kind.ONGOING

    /** Всплывающее — под своим номером (CallNotifications.ID_INCOMING). */
    val popsUp: Boolean get() = incoming && alert && !quiet
}

/**
 * ПРОШИВКА ОТВЕРГЛА УВЕДОМЛЕНИЕ СЛУЖБЫ ВЫЗОВА (2.12.3).
 *
 * Журнал пользователя с DuoQin Qin F25 (Android 14, без сервисов Google):
 * каждый исходящий через 0,3–0,8 с ронял приложение —
 *
 *   RemoteServiceException$CannotPostForegroundServiceNotificationException:
 *   Bad notification for startForeground
 *
 * Уведомление передней службы ставит сама система, уже после того как
 * startForeground вернулся. Не приняла — роняет процесс; перехватить это
 * нельзя, и причину она пишет только в свой журнал. Стандартный Android 14
 * наше уведомление принимает (проверено по коду NotificationManagerService):
 * отказывает прошивка, и только «Текущему вызову», поставленному первым, —
 * входящий и его же разговор после ответа там проходили.
 *
 * Передняя служба звонилке по умолчанию не обязательна: на время вызова
 * процесс держит сам Telecom, привязанный к службе вызовов. Поэтому, где
 * прошивка отказала, уведомление ставится обычным способом
 * ([PlainCallNotice]): там отказ возвращается ошибкой, а не роняет процесс.
 *
 * Отказ запоминается при падении ([onCrash]) — на любом телефоне он может
 * случиться один раз, не больше. Обновили прошивку — память сбрасывается:
 * причина могла исчезнуть.
 */
internal object CallNoticeGuard {

    enum class Kind { ONGOING, INCOMING }

    private const val TAG = "CallNotice"
    private const val PREFS = "call_notice"
    private const val KEY_REJECTED = "rejected"
    private const val KEY_FIRMWARE = "firmware"

    /** Текст системы: до Android 12 — у RemoteServiceException, дальше — у её наследника. */
    private const val REJECTED_TEXT = "Bad notification for startForeground"

    /** Что служба ставила последним: при падении — это и отвергнуто. */
    @Volatile private var lastPosted: Kind? = null
    @Volatile private var saved: Set<Kind>? = null

    /** Ставить ли уведомление этого вида обычным способом, без передней службы. */
    fun plain(context: Context, kind: Kind): Boolean =
        kind in known(Build.MANUFACTURER, Build.VERSION.SDK_INT) || kind in rejected(context)

    /** Прошивки, где отказ уже известен по журналам: первого падения там тоже нет. */
    fun known(manufacturer: String?, sdk: Int): Set<Kind> =
        if (sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && manufacturer.orEmpty().contains("duoqin", ignoreCase = true)) {
            setOf(Kind.ONGOING)
        } else emptySet()

    fun posting(kind: Kind) {
        lastPosted = kind
    }

    /**
     * Падение процесса — из CrashHandler. Запись — commit: до смерти процесса
     * доли секунды.
     */
    fun onCrash(context: Context, error: Throwable) {
        if (error.message?.contains(REJECTED_TEXT) != true) return
        val kind = lastPosted ?: return
        val all = rejected(context) + kind
        saved = all
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_REJECTED, all.map { it.name }.toSet())
            .putString(KEY_FIRMWARE, Build.FINGERPRINT)
            .commit()
        Logger.w(TAG, "Прошивка отвергла уведомление вызова ($kind) — дальше без передней службы")
    }

    private fun rejected(context: Context): Set<Kind> = saved ?: runCatching {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_FIRMWARE, null) != Build.FINGERPRINT) emptySet()
        else prefs.getStringSet(KEY_REJECTED, null).orEmpty()
            .mapNotNull { name -> Kind.entries.firstOrNull { it.name == name } }.toSet()
    }.getOrDefault(emptySet()).also { saved = it }

    /** Для тестов: как после перезапуска процесса. */
    internal fun forgetInMemory() {
        saved = null
        lastPosted = null
    }
}

/**
 * УВЕДОМЛЕНИЕ ВЫЗОВА БЕЗ ПЕРЕДНЕЙ СЛУЖБЫ (2.12.3) — разбор у [CallNoticeGuard].
 *
 * Без CallStyle: система разрешает его только передней службе. Кнопки те же.
 * Не приняли и такое — простое, с именем: причина отказа уходит в журнал.
 */
internal object PlainCallNotice {

    private const val TAG = "CallNotice"

    /** Подписи для журнала, пользователь их не видит. */
    private const val LOG_WHAT = "вызов"
    private const val LOG_WHAT_SIMPLE = "вызов, простое"

    /** Свои номера: служба снимает своё уведомление позже, чем ставится это. */
    const val ID_CALL = 1004
    const val ID_POPUP = 1005

    @Volatile private var shown: CallNotice? = null

    fun show(context: Context, notice: CallNotice) {
        val app = context.applicationContext
        shown = notice
        runCatching { CallNotifications.ensureChannels(app) }
            .onFailure { Logger.w(TAG, "Каналы уведомлений не созданы", it) }
        val card = CallerCard.cached(notice.number)
        Logger.i(TAG, "Уведомление вызова — без передней службы (${notice.kind})")
        post(app, notice, card)
        // Имя, фото и тип номера — когда загрузятся, если показан всё ещё этот вызов
        if (card == null) CallerCard.load(app, notice.number) { if (shown === notice) post(app, notice, it) }
    }

    private fun post(context: Context, notice: CallNotice, card: CallerCard.Info?) {
        val id = if (notice.popsUp) ID_POPUP else ID_CALL
        // Всплывающее — всегда новое: у обновлённого система не запускает полноэкранный показ
        NotificationPermission.cancel(context, if (notice.popsUp) ID_CALL else ID_POPUP)
        val full: Notification = CallNotifications.forCall(context, notice, card, plain = true)
        if (NotificationPermission.notify(context, id, full, LOG_WHAT)) return
        if (!NotificationPermission.isGranted(context)) return
        NotificationPermission.notify(context, id, CallNotifications.simple(context, notice.name), LOG_WHAT_SIMPLE)
    }

    fun hide(context: Context) {
        if (shown == null) return
        shown = null
        clear(context)
    }

    /**
     * Запуск приложения: процесс мог закончиться посреди вызова, а обычное
     * уведомление, в отличие от уведомления службы, вместе с ним не уходит.
     */
    fun clearStale(context: Context) {
        if (CallNoticeGuard.Kind.entries.any { CallNoticeGuard.plain(context, it) }) clear(context)
    }

    private fun clear(context: Context) {
        NotificationPermission.cancel(context, ID_CALL)
        NotificationPermission.cancel(context, ID_POPUP)
    }
}
