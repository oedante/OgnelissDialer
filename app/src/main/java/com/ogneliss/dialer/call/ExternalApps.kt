package com.ogneliss.dialer.call

import com.ogneliss.dialer.util.DialString
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.ogneliss.dialer.R

/**
 * Открытие внешних приложений по номеру/адресу.
 * Приложение передаёт намерение системе, пользователь завершает действие
 * в приложении по умолчанию. Исключение — SMS (2.0.0): по выбору человека
 * переписка открывается в самом диалере (см. [sms]).
 */
object ExternalApps {

    private const val PKG_WHATSAPP = "com.whatsapp"
    private const val PKG_TELEGRAM = "org.telegram.messenger"

    /*
     * TELEGRAM — НЕ ТОЛЬКО ОФИЦИАЛЬНЫЙ (2.11.13, форум: «добавьте, пожалуйста,
     * Telegram X, это ведь тоже официальное приложение»; «чтобы неофициальные
     * клиенты Telegram тоже виделись»). Чат по номеру открывает ссылка t.me —
     * её понимает любой из них, пакет важен только для вопроса «установлен ли».
     * Telegram X, версия с сайта, Plus, Nekogram, NekoX, Forkgram, Cherrygram.
     */
    private val TELEGRAM_PACKAGES = listOf(
        PKG_TELEGRAM,
        "org.thunderdog.challegram",
        "org.telegram.messenger.web",
        "org.telegram.plus",
        "tw.nekomimi.nekogram",
        "nekox.messenger",
        "org.forkgram.messenger",
        "uz.unnarsx.cherrygram"
    )

    private fun anyInstalled(context: Context, packages: List<String>): Boolean =
        packages.any { isInstalled(context, it) }
    private const val PKG_VIBER = "com.viber.voip"

    private fun isInstalled(context: Context, pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0); true
    }.getOrDefault(false)

    /**
     * «НАПИСАТЬ» (2.0.0): переписка в диалере или приложение сообщений.
     *
     * Было: только намерение системе — SMS писало приложение сообщений.
     * Стало: диалер — приложение SMS по умолчанию — намерение адресовано
     * себе (setPackage): открывается своя переписка, без окна «Открыть
     * с помощью». Иначе — приложению SMS по умолчанию, тоже без окна выбора.
     *
     * 2.1.0: выбора «Писать SMS в диалере» больше нет — решает роль SMS
     * (SmsRole.composeTarget): без неё своя переписка не открывается
     * никогда, даже при роли телефона.
     */
    fun sms(context: Context, number: String, body: String? = null) = launch(
        context,
        smsIntent(context, number).apply {
            body?.let { putExtra("sms_body", it) }
        }
    )

    /**
     * Намерение «написать на [number]» — себе (роль SMS у нас) или приложению
     * SMS по умолчанию, если оно его принимает; иначе без адресата — выберет система.
     */
    fun smsIntent(context: Context, number: String): Intent =
        // Добавочный («,4567») — только для звонка: SMS и мессенджеры — на основной номер (2.9.34)
        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", DialString.primaryNumber(number), null)).apply {
            com.ogneliss.dialer.sms.SmsRole.composeTarget(context)?.let { setPackage(it) }
        }

    /**
     * SMS С ВЫБРАННОЙ SIM (1.7.0) — ПОДСКАЗКОЙ, А НЕ ПРИКАЗОМ.
     *
     * 2.0.0: переписка в диалере понимает номер подписки сама
     * (MainActivity → «conversation»), карта выбирается точно.
     *
     * Для приложения сообщений — по-прежнему подсказка. Общего способа сказать
     * ему «с этой карты» Android не даёт. Кладём в намерение подсказки,
     * которые понимают разные приложения сообщений: номер подписки
     * (subscription, android.telephony.extra.SUBSCRIPTION_INDEX) и слот.
     * Кто их не понимает — откроет переписку как обычно, и карту
     * человек выберет в самом приложении: там такая кнопка есть всегда.
     */
    fun smsFromSim(context: Context, number: String, subscriptionId: Int, slotIndex: Int) = launch(
        context,
        smsIntent(context, number).apply {
            putExtra("subscription", subscriptionId)
            putExtra("subscription_id", subscriptionId)
            putExtra("android.telephony.extra.SUBSCRIPTION_INDEX", subscriptionId)
            putExtra("slot", slotIndex)
            putExtra("simSlot", slotIndex)
            putExtra("com.android.phone.extra.slot", slotIndex)
        }
    )

    fun whatsapp(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_VIEW,
            Uri.parse("https://wa.me/${chatDigits(number)}")))

    fun telegram(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_VIEW,
            Uri.parse("https://t.me/+${chatDigits(number)}")))

    fun viber(context: Context, number: String) =
        launch(context, Intent(Intent.ACTION_VIEW,
            Uri.parse("viber://chat?number=${chatDigits(number)}")))

    /** Цифры номера для чата — без добавочного: «89123456789,4567» → «89123456789». */
    private fun chatDigits(number: String): String = DialString.primaryNumber(number).filter { it.isDigit() }

    /*
     * Max (ссылка max.ru/<номер>) убран в 2.9.8: чат по номеру у него так
     * и не открывается — «ссылка устарела или не действует» (форум, galadij).
     */

    /**
     * Установленные мессенджеры — для «Написать» по любому номеру (1.3.5,
     * настройка «Мессенджеры для любого номера»). Порядок — как в выборе
     * мессенджеров контакта (ContactMessengers): Telegram, WhatsApp, Viber.
     */
    fun installedMessengers(context: Context): List<com.ogneliss.dialer.settings.SwipeAction> = listOf(
        com.ogneliss.dialer.settings.SwipeAction.TELEGRAM to TELEGRAM_PACKAGES,
        com.ogneliss.dialer.settings.SwipeAction.WHATSAPP to listOf(PKG_WHATSAPP),
        com.ogneliss.dialer.settings.SwipeAction.VIBER to listOf(PKG_VIBER)
    ).filter { (_, packages) -> anyInstalled(context, packages) }.map { it.first }

    /** Чат по номеру в выбранном мессенджере (без записи в книге). */
    fun messengerByNumber(context: Context, kind: com.ogneliss.dialer.settings.SwipeAction, number: String) {
        when (kind) {
            com.ogneliss.dialer.settings.SwipeAction.WHATSAPP -> whatsapp(context, number)
            com.ogneliss.dialer.settings.SwipeAction.TELEGRAM -> telegram(context, number)
            com.ogneliss.dialer.settings.SwipeAction.VIBER -> viber(context, number)
            else -> Unit
        }
    }

    fun email(context: Context, address: String) =
        launch(context, Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$address")))

    fun share(context: Context, text: String) = launch(
        context,
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
            context.getString(R.string.action_share_number)
        )
    )

    /** Если приложения нет — тихо ничего не делаем, а не падаем. */
    private fun launch(context: Context, intent: Intent) {
        val i = intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i.resolveActivity(context.packageManager) != null ||
            context.packageManager.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY).isNotEmpty()
        ) {
            runCatching { context.startActivity(i) }
        }
    }
}
