package com.ogneliss.dialer.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.concurrency.runInBackground
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.NotificationPermission
import com.ogneliss.dialer.util.PermissionGuard
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * УВЕДОМЛЕНИЯ О СООБЩЕНИЯХ (2.0.0).
 *
 * Одно уведомление на переписку — стилем «переписка» (MessagingStyle):
 * последние непрочитанные сообщения, имя из книги. Кнопки — «Ответить»
 * (поле ввода прямо в шторке, ответ уходит SMS с той же карты)
 * и «Прочитано». Касание — переписка в диалере.
 *
 * В последнем сообщении есть код подтверждения — первой кнопкой
 * «Копировать 482913» (OtpDetector, разбор на устройстве): код уходит
 * в буфер с пометкой «секретно», уведомление закрывается, переписка
 * отмечается прочитанной. На Android 15+ система сама прячет такой код
 * от сторонних читателей уведомлений.
 *
 * Канал «Сообщения» — со звуком (у SMS он ожидаем), настраивается
 * в системных настройках уведомлений приложения.
 *
 * ── 2.1.0: уведомление — из самого сообщения ───────────────────────────────
 * Было: уведомление собиралось перечитыванием хранилища (непрочитанные
 * нити). Не прочиталось (сбой записи, MIUI прячет «служебные SMS» от
 * сторонних читателей) — уведомления не было вовсе, и SMS оставалось
 * незамеченным. Стало: только что пришедшее ([Incoming]) показывается
 * всегда, хранилище лишь добавляет к нему прежние непрочитанные.
 *
 * ── 2.1.0: «переписка» Android 11+ ────────────────────────────────────────
 * Собеседник — Person с адресом tel:номер (режим «Не беспокоить»
 * «сообщения от избранных контактов» узнаёт его по номеру), уведомление
 * связано с долгоживущим ярлыком переписки (ShortcutManagerCompat):
 * без ярлыка Android 11+ не показывает уведомление в разделе
 * «Разговоры» и не даёт сделать его приоритетным.
 */
object MessageNotifications {

    private const val TAG = "SmsNotify"
    const val CHANNEL = "messages"
    private const val ID_BASE = 4000
    private const val ID_RANGE = 100_000
    private const val ID_SEND_FAILED = 3999
    /** Не скачанные MMS (2.1.0) — своё окно номеров, по одному на сообщение. */
    // Отложенные SMS, вернувшиеся в черновик (2.4.2): своё окно номеров
    private const val ID_QUEUE_BASE = 800_000
    private const val ID_QUEUE_RANGE = 10_000
    private const val ID_MMS_BASE = 900_000
    private const val ID_MMS_RANGE = 10_000
    /** Ярлыки переписок — после ярлыков звонков в меню значка (ContactShortcuts). */
    private const val SHORTCUT_RANK = 100
    const val ACTION_REPLY = "com.ogneliss.dialer.sms.REPLY"
    const val ACTION_READ = "com.ogneliss.dialer.sms.READ"
    const val ACTION_COPY_CODE = "com.ogneliss.dialer.sms.COPY_CODE"
    /** «Удалить» из шторки (2.1.0): удаляет показанные сообщения. */
    const val ACTION_DELETE = "com.ogneliss.dialer.sms.DELETE"
    /** «Загрузить» не скачанное MMS (2.1.0). */
    const val ACTION_MMS_DOWNLOAD = "com.ogneliss.dialer.sms.MMS_DOWNLOAD"
    private const val EXTRA_KEYS = "keys"
    private const val EXTRA_NOTIFY_ID = "notify_id"
    private const val EXTRA_MMS_KEY = "mms_key"
    const val EXTRA_CODE = "code"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_THREAD = "thread"
    const val EXTRA_SUB = "sub"
    const val KEY_REPLY = "reply_text"

    /**
     * Только что пришедшее сообщение (2.1.0) — то, что показать в любом
     * случае, даже если хранилище его не отдало. [key] — ключ записи
     * в хранилище («sms:12»), null — записать не удалось.
     */
    data class Incoming(
        val body: String,
        val date: Long,
        val subId: Int?,
        val key: String?,
        val isMms: Boolean = false,
        val hasPicture: Boolean = false
    )

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.sms_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.sms_channel_text)
                setShowBadge(true)
            }
        )
    }

    private fun idFor(threadId: Long) = ID_BASE + (threadId % ID_RANGE).toInt()

    /** Нити не знаем (хранилище не ответило) — номер по адресу, в том же окне. */
    private fun idForAddress(address: String) = ID_BASE + Math.floorMod(smsPinKey(address).hashCode(), ID_RANGE)

    /** Намерение «открыть переписку с [address]» — в диалере. */
    fun openIntent(context: Context, address: String): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_SENDTO)
            .setData(Uri.fromParts("smsto", address, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    // ── Какая переписка на экране ──────────────────────────────────────────

    /*
     * 2.1.0: о неотправленном в открытой переписке уведомлять незачем —
     * пузырь «Не отправлено» с повтором виден и так (правило автора:
     * не показывать лишних сообщений). Экран переписки отмечает себя
     * здесь при показе и уходе (ConversationScreen, ON_RESUME / ON_PAUSE).
     */
    @Volatile private var visibleKey: String? = null

    fun setConversationVisible(address: String, visible: Boolean) {
        val key = smsPinKey(address)
        visibleKey = if (visible) key else visibleKey.takeIf { it != key }
    }

    /** Открытая группа SMS (2.10.4): её участники — как открытая переписка. */
    @Volatile private var visibleGroup: Set<String> = emptySet()

    fun setGroupVisible(members: Set<String>, visible: Boolean) {
        visibleGroup = if (visible) members else visibleGroup.takeIf { it != members }.orEmpty()
    }

    private fun isConversationVisible(address: String?): Boolean =
        !address.isNullOrBlank() && smsPinKey(address).let { it == visibleKey || it in visibleGroup }

    // ── Входящие ───────────────────────────────────────────────────────────

    /**
     * Показать (обновить) уведомление переписки с [address].
     *
     * [incoming] — только что пришедшее (2.1.0): оно в уведомлении всегда.
     * Без него (обновление после «Прочитано» в другом месте) — только то,
     * что отдало хранилище; пусто — уведомление снимается.
     */
    fun showForAddress(context: Context, address: String, incoming: Incoming? = null) {
        val thread = MessageStore.threadIdOf(context, address)
        /*
         * «Отключить уведомления SMS» (2.8.6, форум; разбор в SettingsRegistry):
         * новое сообщение уже записано, уведомления о нём нет. Висевшее с прошлого
         * раза снимается — после выключения уведомлений шторка не должна
         * напоминать о старом. «Не отправлено» и «MMS не скачано» — другие
         * функции, они остаются.
         */
        if (SmsSettings.notificationsOff(context)) {
            cancelId(context, thread?.let(::idFor) ?: idForAddress(address))
            if (incoming != null) Logger.i(TAG, "Новое сообщение — без уведомления: уведомления SMS отключены")
            return
        }
        // Переписка без уведомлений (2.11.13, SmsSettings.isMuted): то же, только для одной
        if (SmsSettings.isMuted(context, address)) {
            cancelId(context, thread?.let(::idFor) ?: idForAddress(address))
            if (incoming != null) Logger.i(TAG, "Новое сообщение — без уведомления: переписка без уведомлений")
            return
        }
        val stored = thread?.let { MessageStore.unreadInThread(context, it) }.orEmpty()
        val unread = withIncoming(stored, incoming, address, thread)
        val id = thread?.let(::idFor) ?: idForAddress(address)
        if (unread.isEmpty()) {
            cancelId(context, id)
            return
        }
        ensureChannel(context)
        val contact = contactInfo(context, address)
        val name = contact?.name ?: PhoneFormatter.format(address)
        /*
         * Без фото — значок «SMS» (2.7.5, автор: «можно ли уведомления смс
         * выводить со значками смс?»). Было: без фото на месте собеседника
         * Android и прошивки рисуют букву или значок приложения — трубку
         * звонилки. Значок тот же, что у ярлыка «SMS» на главном экране
         * (ic_shortcut_sms). Шапку уведомления (значок и имя приложения) Android
         * берёт у приложения целиком, её из одного приложения не поменять.
         */
        val photo = contact?.photo?.let { loadIcon(context, it) }
            // 2.8.2: своя картинка из настроек («Где показывать картинки» = «Везде»)
            ?: com.ogneliss.dialer.call.CallerCard.placeholder(context, known = contact != null)
                ?.let { IconCompat.createWithBitmap(it) }
            ?: runCatching { IconCompat.createWithResource(context, R.drawable.ic_shortcut_sms) }.getOrNull()
        val dialable = address.any { it.isDigit() } && address.none { it.isLetter() }
        val me = Person.Builder().setName(context.getString(R.string.sms_me)).build()
        val them = Person.Builder()
            .setName(name)
            .setKey(address)
            // tel: — по нему «Не беспокоить» узнаёт избранного (2.1.0)
            .apply { if (dialable) setUri("tel:$address") }
            .setImportant(contact?.starred == true)
            .apply { photo?.let { setIcon(it) } }
            .build()
        /*
         * СКРЫТЫЙ ТЕКСТ (2.9.1, форум, eXense: «прятать текст смс из всплывающих
         * уведомлений, как в Fossify, коды подтверждения могут попасть не на те
         * глаза»). Отправитель виден, вместо текста — «Новое сообщение» или
         * «Новых сообщений: N»; кнопка кода — без цифр. Открыть переписку,
         * ответить и удалить можно, как всегда.
         */
        /*
         * 2.9.12 — ТРИ ВАРИАНТА (SmsTextMode; форум, eXense: «если развернуть — тоже
         * „Новое сообщение“, ожидалось, что хоть развернуть можно будет текст»).
         * «Разговор» (MessagingStyle) показывает одно и то же свёрнутым и раскрытым,
         * поэтому «до раскрытия» — обычное уведомление с длинным текстом (BigTextStyle):
         * свёрнутое и всплывающее — «Новое сообщение», раскрытое — текст; портрет —
         * крупным значком. В разделе «Разговоры» шторки такого нет — это цена.
         * Кнопка кода без цифр в обоих вариантах со скрытием: она видна и свёрнутой.
         */
        val textMode = SmsSettings.textMode(context)
        val hideText = textMode != SmsTextMode.SHOW
        val hiddenText = if (unread.size > 1) context.getString(R.string.sms_new_messages_count, unread.size)
        else context.getString(R.string.sms_new_message)
        val style: NotificationCompat.Style = if (textMode == SmsTextMode.UNTIL_EXPANDED) {
            NotificationCompat.BigTextStyle()
                .setBigContentTitle(name)
                .bigText(unread.joinToString("\n") { m -> textOf(context, m) })
        } else NotificationCompat.MessagingStyle(me).also { messaging ->
            if (hideText) {
                messaging.addMessage(hiddenText, unread.last().date, them)
            } else unread.forEach { m ->
                messaging.addMessage(textOf(context, m), m.date, them)
            }
        }
        // 2.10.4: входящее участника группы откроется лентой группы (ExternalRequestEffects)
        val open = PendingIntent.getActivity(
            context, id,
            openIntent(context, address).putExtra(com.ogneliss.dialer.ui.conversation.ConversationRequest.EXTRA_INCOMING, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val subId = unread.lastOrNull()?.subId
        val actionIntent = { action: String ->
            Intent(context, ActionReceiver::class.java).setAction(action)
                .putExtra(EXTRA_ADDRESS, address)
                .putExtra(EXTRA_THREAD, thread ?: -1L)
                .putExtra(EXTRA_SUB, subId ?: -1)
                .putExtra(EXTRA_NOTIFY_ID, id)
        }
        // Ответ из шторки: изменяемое намерение — в него система кладёт текст
        val replyFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val replyPending = PendingIntent.getBroadcast(context, id, actionIntent(ACTION_REPLY), replyFlags)
        val readPending = PendingIntent.getBroadcast(
            context, id + ID_RANGE, actionIntent(ACTION_READ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // Карта, с которой уйдёт ответ, — рядом с полем, когда карт две (2.12.4)
        val line = SmsSender.lineName(context, subId)
        val remote = RemoteInput.Builder(KEY_REPLY)
            .setLabel(line?.let { context.getString(R.string.sms_reply_from, it) } ?: context.getString(R.string.sms_reply_hint))
            .build()
        /*
         * «Ответ и удаление без разблокировки» выключены (2.12.4): с Android 12 кнопки просят
         * разблокировку сами; раньше система так не умеет — «Ответить» открывает переписку,
         * «Удалить» в уведомлении нет.
         */
        val lockedActions = SmsSettings.lockedActions(context)
        val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val reply = if (lockedActions || canAsk) {
            NotificationCompat.Action.Builder(0, context.getString(R.string.sms_reply), replyPending)
                .addRemoteInput(remote)
                .setAllowGeneratedReplies(true)
                .setAuthenticationRequired(!lockedActions)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .build()
        } else NotificationCompat.Action.Builder(0, context.getString(R.string.sms_reply), open).build()
        val read = NotificationCompat.Action.Builder(0, context.getString(R.string.sms_mark_read), readPending)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
        /*
         * «УДАЛИТЬ» (2.1.0, автор: «в оповещении о SMS должно быть ещё
         * „Удалить“»). Как в стандартном приложении сообщений: удаляются
         * сообщения, показанные в уведомлении, а не вся переписка. Не
         * записанное в хранилище удалять нечем — кнопка тогда только
         * снимает уведомление.
         *
         * 2.10.8 (автор: «при удалении сообщения из шторки приложение
         * пытается открыться и скрывается»): было — setAuthenticationRequired,
         * чтобы с экрана блокировки чужая рука не стёрла сообщение. Шторка
         * Android такую кнопку ведёт как запуск приложения: снимает блокировку
         * и сворачивается — и на разблокированном телефоне тоже. Стало: кнопка
         * обычная, шторка остаётся на месте, уведомление исчезает в ней.
         *
         * 2.10.9 (автор: «если хотите удалять и с экрана блокировки — делай»):
         * удаляет и на заблокированном телефоне. В 2.10.8 приёмник там не
         * удалял ничего, и кнопка выглядела сломанной. Кто скрыл содержимое
         * уведомлений на экране блокировки, видит там «Новое сообщение» без
         * кнопок (setPublicVersion) — удалить оттуда нечем.
         */
        val deletePending = PendingIntent.getBroadcast(
            context, id + 3 * ID_RANGE,
            actionIntent(ACTION_DELETE).putExtra(EXTRA_KEYS, unread.mapNotNull { m -> m.key.takeIf { m.id > 0 } }.toTypedArray()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val delete = NotificationCompat.Action.Builder(0, context.getString(R.string.sms_delete), deletePending)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_DELETE)
            .setAuthenticationRequired(!lockedActions)
            .setShowsUserInterface(false)
            .build()
        val code = unread.lastOrNull()?.body?.let(OtpDetector::code)
        val copy = code?.let {
            val copyPending = PendingIntent.getBroadcast(
                context, id + 2 * ID_RANGE,
                actionIntent(ACTION_COPY_CODE).putExtra(EXTRA_CODE, it),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action.Builder(
                0,
                if (hideText) context.getString(R.string.sms_copy_code_hidden) else context.getString(R.string.sms_copy_code_action, it),
                copyPending
            )
                .setShowsUserInterface(false)
                // Код с заблокированного экрана — только после разблокировки (Android 12+)
                .setAuthenticationRequired(true)
                .build()
        }
        val shortcut = conversationShortcut(context, address, name, them, photo)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            // 2.9.10: в шапке — «Ogneliss • SMS» (автор: «писать на локальном языке звонок или SMS»)
            .setSubText(listOfNotNull(context.getString(R.string.notif_source_sms), line).joinToString(" • "))
            .setStyle(style)
            .setContentTitle(name)
            .setContentText(if (hideText) hiddenText else textOf(context, unread.last()))
            // Без «разговора» портрета у сообщения нет — крупным значком (2.9.12)
            .apply {
                if (textMode == SmsTextMode.UNTIL_EXPANDED) photo?.let { setLargeIcon(it.toIcon(context)) }
            }
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setNumber(unread.size)
            .apply { shortcut?.let { setShortcutInfo(it) } }
            /*
             * Экран блокировки: если человек скрыл там содержимое уведомлений,
             * видно только «Новое сообщение» — без имени, текста и кода.
             */
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_message)
                    // 2.9.10: в шапке — «Ogneliss • SMS» (автор: «писать на локальном языке звонок или SMS»)
                    .setSubText(context.getString(R.string.notif_source_sms))
                    .setContentTitle(context.getString(R.string.sms_new_message))
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setNumber(unread.size)
                    .build()
            )
            /*
             * Видно не больше трёх кнопок. С кодом — «Копировать код»
             * (он же отмечает прочитанным), «Ответить», «Удалить». Без кода —
             * «Ответить», «Прочитано», «Удалить».
             *
             * 2.10.8: отправителю с буквами в адресе («BANK», «Почта»)
             * ответить нельзя — SMS на такой адрес не уходит. Вместо «Ответить»
             * у него «Прочитано»: было — с кодом от такого отправителя
             * отметить прочитанным из шторки было нечем.
             */
            .apply {
                buttonsFor(copy != null, canReply = dialable, canDelete = lockedActions || canAsk).forEach { button ->
                    when (button) {
                        Button.COPY -> copy?.let { addAction(it) }
                        Button.REPLY -> addAction(reply)
                        Button.READ -> addAction(read)
                        Button.DELETE -> addAction(delete)
                    }
                }
            }
            .build()
        NotificationPermission.notify(context, id, notification, "новое сообщение")
    }

    /** Кнопки уведомления о сообщении. */
    internal enum class Button { COPY, REPLY, READ, DELETE }

    /**
     * Какие кнопки и в каком порядке (разбор — у уведомления в [showForAddress]):
     * не больше трёх, «Удалить» последней, «Прочитано» — всегда, когда
     * ответить нельзя.
     */
    internal fun buttonsFor(hasCode: Boolean, canReply: Boolean, canDelete: Boolean = true): List<Button> = buildList {
        if (hasCode) add(Button.COPY)
        if (canReply) add(Button.REPLY)
        if (!hasCode || !canReply) add(Button.READ)
        if (canDelete) add(Button.DELETE)
    }

    /**
     * Непрочитанные из хранилища и только что пришедшее — одним списком.
     * Пришедшее уже записано и прочитано вместе со всеми — не повторяется;
     * не записано или хранилище его не отдало (MIUI) — добавляется само.
     */
    private fun withIncoming(stored: List<Message>, incoming: Incoming?, address: String, thread: Long?): List<Message> {
        if (incoming == null) return stored
        if (incoming.key != null && stored.any { it.key == incoming.key }) return stored
        val id = incoming.key?.substringAfter(':')?.toLongOrNull() ?: -1L
        val own = Message(
            id = id,
            isMms = incoming.isMms,
            threadId = thread ?: -1L,
            address = address,
            body = incoming.body,
            date = incoming.date,
            outgoing = false,
            status = Message.Status.RECEIVED,
            read = false,
            subId = incoming.subId,
            attachments = if (incoming.hasPicture) listOf(Message.Attachment("", "image/*", null)) else emptyList()
        )
        return (stored + own).sortedBy { it.date }.takeLast(8)
    }

    private fun textOf(context: Context, m: Message): String {
        // Визитка (2.11.2) — «Контакт: имя», а не строки BEGIN:VCARD…
        VCards.previewName(m)?.let { name ->
            return if (name.isEmpty()) context.getString(R.string.sms_contact)
            else context.getString(R.string.sms_contact_card, name)
        }
        return when {
            m.body.isNotBlank() -> m.body
            m.attachments.isNotEmpty() -> context.getString(R.string.sms_picture)
            else -> context.getString(R.string.sms_mms)
        }
    }

    /**
     * Ярлык переписки для «Разговоров» Android 11+: долгоживущий, с собеседником.
     * В меню значка приложения его нет (Android 13+), там — ярлыки звонков.
     * Не вышло — уведомление всё равно показывается, просто обычным.
     */
    private fun conversationShortcut(
        context: Context,
        address: String,
        name: String,
        person: Person,
        icon: IconCompat?
    ): ShortcutInfoCompat? = runCatching {
        val shortcut = ShortcutInfoCompat.Builder(context, "sms:" + smsPinKey(address))
            .setShortLabel(name)
            .setLongLived(true)
            .setIsConversation()
            .setPerson(person)
            .setIntent(openIntent(context, address))
            .setRank(SHORTCUT_RANK)
            /*
             * Не в меню значка — только с Android 13 (2.8.3, снимок автора: SMS
             * в шторке обычным уведомлением с квадратным портретом, а не
             * «разговором», как у мессенджеров). До 13 androidx такой ярлык
             * в систему не отдаёт вовсе (ShortcutManagerCompat.pushDynamicShortcut:
             * исключённый из лаунчера при SDK ≤ 32 — только слушателям), и
             * уведомление ссылалось на ярлык, которого в системе нет. На Android
             * 11–12 ярлык переписки теперь бывает и в меню значка — в конце
             * списка (ранг SHORTCUT_RANK).
             */
            .apply { if (Build.VERSION.SDK_INT >= 33) setExcludedFromSurfaces(ShortcutInfoCompat.SURFACE_LAUNCHER) }
            .apply { icon?.let { setIcon(it) } }
            .build()
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        shortcut
    }.onFailure { Logger.w(TAG, "Ярлык переписки не создан", it) }.getOrNull()

    fun cancel(context: Context, threadId: Long) = cancelId(context, idFor(threadId))

    private fun cancelId(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    /**
     * Снять все уведомления о входящих (2.8.6: «Отключить уведомления SMS»).
     * Только окно номеров переписок: «не отправлено», отложенные и не скачанные
     * MMS — свои номера, они остаются.
     */
    fun cancelAllIncoming(context: Context) {
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.activeNotifications
                // И канал, и окно номеров: у других уведомлений приложения
                // (псевдозвонок, пропущенные) номера могут попасть в это окно
                .filter { it.notification.channelId == CHANNEL && it.id in ID_BASE until ID_BASE + ID_RANGE }
                .forEach { nm.cancel(it.tag, it.id) }
        }.onFailure { Logger.w(TAG, "Уведомления о входящих не сняты: ${it.message}") }
    }

    // ── Не отправлено ──────────────────────────────────────────────────────

    /**
     * Сообщение не ушло — человек мог уже закрыть переписку.
     *
     * 2.1.0: было — касание открывало главный экран, и переписку с неотправленным
     * приходилось искать. Стало: если адрес известен ([address]), открывается
     * сразу она (openIntent); без адреса — как раньше, главный экран.
     * Переписка с этим адресом на экране — не показывается: пузырь
     * «Не отправлено» с повтором уже перед глазами.
     */
    fun sendFailed(context: Context, address: String? = null) {
        if (isConversationVisible(address)) {
            Logger.i(TAG, "Не отправлено — переписка открыта, без уведомления")
            return
        }
        ensureChannel(context)
        val target = address?.takeIf { it.isNotBlank() }?.let { openIntent(context, it) }
            ?: Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(
            context, ID_SEND_FAILED, target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            // 2.9.10: в шапке — «Ogneliss • SMS» (автор: «писать на локальном языке звонок или SMS»)
            .setSubText(context.getString(R.string.notif_source_sms))
            .setContentTitle(context.getString(R.string.sms_send_failed))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationPermission.notify(context, ID_SEND_FAILED, n, "не отправлено")
    }

    // ── Отложенное SMS вернулось в черновик (2.4.2) ─────────────────────────

    private fun idForQueued(address: String) = ID_QUEUE_BASE + Math.floorMod(smsPinKey(address).hashCode(), ID_QUEUE_RANGE)

    /**
     * Отложенное SMS (или ждавшее окна «Отменить») не ушло, текст — в черновике
     * переписки (SmsQueue). Критично по правилу автора: человек уверен, что
     * сообщение отправлено, а без его действия оно не уйдёт никогда. Было
     * (2.2.0–2.4.1) — молча. [interrupted] — процесс закрыли посреди отправки:
     * ушло ли SMS, неизвестно, поэтому «могло не уйти». [scheduled] — время
     * выбирал человек («Отложенное SMS…»); иначе это окно «Отменить» после
     * «Отправить» («Сообщение…»). Открыта эта переписка — без уведомления:
     * текст и так появился в поле.
     */
    fun queuedToDraft(context: Context, address: String, interrupted: Boolean, scheduled: Boolean) {
        if (isConversationVisible(address)) {
            Logger.i(TAG, "SMS из очереди в черновике — переписка открыта, без уведомления")
            return
        }
        ensureChannel(context)
        val id = idForQueued(address)
        val who = contactInfo(context, address)?.name ?: PhoneFormatter.format(address)
        val open = PendingIntent.getActivity(
            context, id, openIntent(context, address),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            // 2.9.10: в шапке — «Ogneliss • SMS» (автор: «писать на локальном языке звонок или SMS»)
            .setSubText(context.getString(R.string.notif_source_sms))
            .setContentTitle(
                context.getString(
                    when {
                        interrupted && scheduled -> R.string.sms_queue_maybe_unsent
                        interrupted -> R.string.sms_maybe_unsent
                        scheduled -> R.string.sms_queue_unsent
                        else -> R.string.sms_send_failed
                    }
                )
            )
            .setContentText(context.getString(R.string.sms_queue_in_draft, who))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationPermission.notify(context, id, n, "отложенное SMS в черновике")
    }

    // ── MMS не скачано ─────────────────────────────────────────────────────

    private fun idForMms(key: String) = ID_MMS_BASE + Math.floorMod(key.hashCode(), ID_MMS_RANGE)

    /**
     * MMS не скачалось и после всех повторов (MmsDownloads, 2.1.0) — одно
     * уведомление: от кого и «Загрузить». Критично по правилу автора:
     * без действия человека сообщение потеряется (центр MMS хранит его
     * ограниченный срок). Было: «MMS не скачано» без отправителя и кнопки
     * после первой же неудачи.
     */
    fun mmsNotDownloaded(context: Context, key: String, from: String?) {
        ensureChannel(context)
        val id = idForMms(key)
        val who = from?.takeIf { it.isNotBlank() }
            ?.let { contactInfo(context, it)?.name ?: PhoneFormatter.format(it) }
            ?: context.getString(R.string.sms_unknown_sender)
        val open = PendingIntent.getActivity(
            context, id,
            from?.takeIf { it.isNotBlank() }?.let { openIntent(context, it) }
                ?: Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val download = PendingIntent.getBroadcast(
            context, id,
            Intent(context, ActionReceiver::class.java).setAction(ACTION_MMS_DOWNLOAD)
                .putExtra(EXTRA_MMS_KEY, key)
                .putExtra(EXTRA_NOTIFY_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            // 2.9.10: в шапке — «Ogneliss • SMS» (автор: «писать на локальном языке звонок или SMS»)
            .setSubText(context.getString(R.string.notif_source_sms))
            .setContentTitle(who)
            .setContentText(context.getString(R.string.sms_mms_not_downloaded))
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(
                NotificationCompat.Action.Builder(0, context.getString(R.string.sms_mms_download), download)
                    .setShowsUserInterface(false)
                    .build()
            )
            .build()
        NotificationPermission.notify(context, id, n, "MMS не скачано")
    }

    fun cancelMmsNotDownloaded(context: Context, key: String) = cancelId(context, idForMms(key))

    // ── Книга ──────────────────────────────────────────────────────────────

    /** Кто это по книге: имя, снимок, избранный. */
    private class ContactInfo(val name: String?, val photo: String?, val starred: Boolean)

    private fun contactInfo(context: Context, number: String): ContactInfo? {
        if (!PermissionGuard.canReadContacts(context) || number.isBlank()) return null
        return runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(
                    ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI,
                    ContactsContract.PhoneLookup.STARRED
                ),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) ContactInfo(c.getString(0), c.getString(1), c.getInt(2) != 0) else null
            }
        }.getOrNull()
    }

    /** Имя из книги по номеру; null — нет в книге или нет разрешения. */
    fun contactName(context: Context, number: String): String? = contactInfo(context, number)?.name

    /** Снимок контакта — значком собеседника и ярлыка; не открылся — без него. */
    /** Портрет собеседника — круглый и уменьшенный (2.8.3, CallerCard.portrait). */
    private fun loadIcon(context: Context, photoUri: String): IconCompat? = runCatching {
        com.ogneliss.dialer.call.CallerCard.portrait(context, Uri.parse(photoUri))
            ?.let { IconCompat.createWithBitmap(it) }
    }.getOrNull()

    /**
     * «Копировать код», «Ответить», «Прочитано», «Удалить», «Загрузить» из шторки.
     *
     * Всё — здесь, без окон приложения (2.10.8, автор: «нельзя удалить или
     * пометить прочитанным без открытия приложения»): с Android 12 кнопка
     * уведомления не может открыть окно из приёмника, а кнопка, которая
     * открывает окно, сворачивает шторку. Работа — вне главного потока,
     * процесс живёт до её конца (runInBackground).
     */
    class ActionReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Текст ответа — до goAsync: намерение читается здесь же
            val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()
            runInBackground(TAG, "Кнопка уведомления ${intent.action}") { handle(context, intent, text) }
        }

        private suspend fun handle(context: Context, intent: Intent, text: String?) {
            val notifyId = intent.getIntExtra(EXTRA_NOTIFY_ID, -1)
            if (intent.action == ACTION_MMS_DOWNLOAD) {
                intent.getStringExtra(EXTRA_MMS_KEY)?.let { MmsDownloads.retryNow(context, it) }
                if (notifyId >= 0) cancelId(context, notifyId)
                return
            }
            val address = intent.getStringExtra(EXTRA_ADDRESS) ?: return
            val subId = intent.getIntExtra(EXTRA_SUB, -1).takeIf { it >= 0 }
            when (intent.action) {
                ACTION_COPY_CODE -> intent.getStringExtra(EXTRA_CODE)?.let { code ->
                    // Буфер обмена — с главного потока
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        SmsClipboard.copy(context, code, SmsClipboard.Kind.CODE)
                    }
                }
                ACTION_DELETE -> {
                    // Уведомление — до записи в хранилище: шторка отзывается на кнопку сразу
                    if (notifyId >= 0) cancelId(context, notifyId)
                    val keys = intent.getStringArrayExtra(EXTRA_KEYS).orEmpty().toList()
                    if (keys.isNotEmpty()) MessageStore.delete(context, keys)
                    else Logger.i(TAG, "«Удалить»: в уведомлении нет записанных сообщений — только снято")
                    com.ogneliss.dialer.widget.SectionWidgets.awaitUpdates()
                    return
                }
                ACTION_REPLY -> if (!text.isNullOrBlank() && !SmsSender.send(context, address, text, subId)) {
                    if (!SmsQueue.keepUnsent(context, address, text)) sendFailed(context, address)
                }
            }
            // Уведомление — до записи в хранилище: шторка отзывается на кнопку сразу
            if (notifyId >= 0) cancelId(context, notifyId)
            /*
             * Нить — на момент нажатия, если при показе её не нашлось (2.10.8):
             * было — тогда «Прочитано» только снимало уведомление, а сообщения
             * оставались непрочитанными и возвращались со следующим SMS.
             */
            val thread = intent.getLongExtra(EXTRA_THREAD, -1L).takeIf { it >= 0 }
                ?: MessageStore.threadIdOf(context, address)
            if (thread != null) MessageStore.markRead(context, thread)
            com.ogneliss.dialer.widget.SectionWidgets.awaitUpdates()
        }

    }
}

/**
 * «ОТВЕТИТЬ СООБЩЕНИЕМ» НА ВХОДЯЩИЙ ВЫЗОВ (2.0.0).
 *
 * Обязательная часть приложения SMS по умолчанию: шаблон ответа
 * на экране вызова (своём и системном) отправляет SMS через эту службу.
 * Номер — в адресе намерения (smsto:…), текст — в EXTRA_TEXT.
 */
class RespondViaMessageService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.data?.schemeSpecificPart?.substringBefore('?')?.takeIf { it.isNotBlank() }
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (intent?.action != TelephonyManager.ACTION_RESPOND_VIA_MESSAGE || number == null || text.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        /*
         * 2.1.0: было — карта null (SIM по умолчанию для SMS). При двух SIM
         * ответ на звонок, пришедший на вторую карту, уходил с первой — с
         * другого номера. Стало: подписка из намерения (Telecom кладёт её
         * в «subscription»/SUBSCRIPTION_INDEX), иначе — по умолчанию.
         */
        val subId = SmsDeliverReceiver.subscriptionOf(intent)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val sent = SmsSender.send(applicationContext, number, text, subId)
            if (!sent) SmsQueue.keepUnsent(applicationContext, number, text)
            Logger.i("SmsRespond", if (sent) "Ответ на вызов отправлен" else "Ответ на вызов не отправлен")
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }
}
