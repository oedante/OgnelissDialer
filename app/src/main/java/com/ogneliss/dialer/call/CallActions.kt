package com.ogneliss.dialer.call

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.annotation.SuppressLint
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import com.ogneliss.dialer.log.Logger
import androidx.core.content.ContextCompat
import com.ogneliss.dialer.data.SimRepository

/**
 * ВНЕШНИЕ ДЕЙСТВИЯ ПО НОМЕРУ.
 *
 * Назначение: единая точка для всего, что можно сделать с номером,
 * кроме самого вызова — SMS, мессенджеры, почта, редактирование.
 *
 * ── Зачем собрано в один класс ─────────────────────────────────────────────
 * Свайпы настраиваемые: пользователь назначает любое из этих действий
 * на любую сторону. Разбросав их по экранам, пришлось бы дублировать
 * обработку в журнале, карточке абонента и шторке выбора номера.
 *
 * ── Общий принцип ──────────────────────────────────────────────────────────
 * Действия с чужими приложениями (мессенджеры, почта, правка контакта) —
 * намерением системе: завершает действие человек в том приложении.
 * SMS — своё: с 2.0.0 Ogneliss сам приложение SMS (роль, SEND_SMS; разбор —
 * sms/SmsRole.kt). 2.9.13 (техдолг): здесь было «приложение не отправляет
 * сообщения само… не нужны ни SEND_SMS, ни роль» — устарело.
 *
 * Отсутствующее приложение не должно ронять диалер: все запуски
 * обёрнуты и при неудаче просто ничего не делают.
 */
class CallActions(
    private val context: Context,
    private val simRepository: SimRepository
) {

    /** Последний переданный номер; не передан — не запоминаем: повторить можно сразу. */
    @Volatile private var last: PlacedCall? = null

    /** Чем кончилась просьба позвонить (2.12.4). NO_CARD — выбранной карты нет, звонка не было. */
    enum class Placed { SENT, NO_CARD, DENIED, FAILED }

    /*
     * ВЫЗОВ БЕЗ РАЗРЕШЕНИЯ «ТЕЛЕФОН» (2.1.0).
     *
     * Было: без CALL_PHONE функция молча выходила — и на экстренный номер
     * тоже: «112» не набирался вовсе. Стало:
     * • экстренный номер — звоним всё равно: Telecom пускает диалер
     *   по умолчанию к экстренному вызову и без разрешения
     *   (TelecomServiceImpl.placeCall: «default dialer is always allowed
     *   to attempt to place a call… in case it turns out to be an emergency
     *   call»). Не вышло (мы не диалер по умолчанию) — системный набор
     *   с этим номером ([SystemEmergencyDialer]);
     * • обычный номер — системное окно разрешения, после «Разрешить» —
     *   тот же вызов (PermissionPrompt).
     *
     * @SuppressLint("MissingPermission"): без разрешения placeCall
     * вызывается только для экстренного номера — разбор выше; отказ
     * системы (SecurityException) ловим.
     */
    @SuppressLint("MissingPermission")
    fun placeCall(number: String, slotIndex: Int = -1, onResult: (Placed) -> Unit = {}) {
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        /*
         * 2.12.4: экстренность — по номеру, а не по разрешению. Было «нет разрешения И номер
         * экстренный»: с выданным разрешением отказ Telecom запасного пути не включал, и 112
         * не уходил никуда.
         */
        val emergency = com.ogneliss.dialer.util.EmergencyNumbers.isEmergency(context, number)
        if (!allowed && !emergency) {
            com.ogneliss.dialer.util.PermissionPrompt.ask(arrayOf(Manifest.permission.CALL_PHONE)) { granted ->
                if (granted) placeCall(number, slotIndex, onResult) else onResult(Placed.DENIED)
            }
            return
        }
        // Экстренный — всегда: лишний запрос здесь дешевле пропущенного
        if (!emergency && last?.isRepeatedBy(number, android.os.SystemClock.elapsedRealtime()) == true) {
            Logger.w("Call", "Второе касание: этот номер уже набирается")
            return onResult(Placed.SENT)
        }
        val uri = Uri.fromParts("tel", number, null)
        val extras = Bundle()
        /*
         * Карту решает SimRouter до вызова. Экстренному её выбирает система: она знает, какая сеть
         * сейчас доступна, — и когда слот передан вместе с номером (2.12.4).
         */
        if (slotIndex >= 0 && !emergency) {
            when (val account = simRepository.accountFor(slotIndex)) {
                is SimRepository.CardAccount.Found ->
                    extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account.handle)
                // Было: звонок уходил без карты, то есть с другой
                SimRepository.CardAccount.Gone -> {
                    Logger.w("Call", "Карты в слоте ${slotIndex + 1} нет — не звоним")
                    return onResult(Placed.NO_CARD)
                }
                SimRepository.CardAccount.Unknown ->
                    Logger.w("Call", "Аккаунт карты не известен — карту выберет система")
            }
        }
        val tm = context.getSystemService(TelecomManager::class.java)
        val placed = tm != null && runCatching { tm.placeCall(uri, extras); true }
            .onFailure { Logger.w("Call", "Вызов не передан системе", it) }
            .getOrDefault(false)
        if (placed) last = PlacedCall(number, android.os.SystemClock.elapsedRealtime())
        // Передан — не повторяем: второй запрос сбил бы первый
        if (!placed && emergency) SystemEmergencyDialer.open(context, number)
        onResult(if (placed) Placed.SENT else Placed.FAILED)
    }

    /*
     * ГОЛОСОВАЯ ПОЧТА — ДОЛГОЕ НАЖАТИЕ «1» (2.1.0).
     *
     * Было: долгое «1» ничего не делало, хотя подсказка быстрого набора
     * говорит, что цифра 1 занята под почту. Стало: вызов адреса
     * «voicemail:» — Telecom сам подставит номер почты выбранной SIM
     * (без номера в настройках оператора система покажет своё окно).
     */
    fun placeVoicemail() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            // 2.1.0: как у обычного вызова — системное окно, затем звонок
            com.ogneliss.dialer.util.PermissionPrompt.ask(arrayOf(Manifest.permission.CALL_PHONE)) { granted ->
                if (granted) placeVoicemail()
            }
            return
        }
        val tm = context.getSystemService(TelecomManager::class.java) ?: return
        runCatching { tm.placeCall(Uri.fromParts("voicemail", "", null), Bundle()) }
            .onFailure { Logger.w("Call", "Не удалось позвонить на голосовую почту", it) }
    }

    /*
     * СЕКРЕТНЫЕ КОДЫ НАБОРА (2.1.0).
     *
     * Было: «*#06#» и «*#*#…#*#*» уходили обычным вызовом. Стало:
     * • *#*#код#*#* — TelephonyManager.sendDialerSpecificSecretCode: система
     *   рассылает код приложениям, которые его ждут (сервисные меню и т. п.).
     *   Разрешено только телефону по умолчанию — мы им и являемся.
     * • *#06# (IMEI/MEID) — прочитать IMEI сами мы не можем: с Android 10
     *   он доступен только привилегированным приложениям. Передаём код
     *   системе (TelecomManager.handleMmi — телефону по умолчанию разрешено).
     *
     * @return true — код обработан, обычный вызов не нужен
     */
    @SuppressLint("MissingPermission")
    fun handleSecretCode(query: String): Boolean {
        val code = query.trim()
        ServiceCodes.SECRET.matchEntire(code)?.let { match ->
            val tm = context.getSystemService(TelephonyManager::class.java) ?: return false
            /*
             * Через отражение: метод открыт с API 26, но из заглушек
             * compileSdk 37 его убрали (в android.jar его нет) — прямой
             * вызов не компилируется. На устройствах он есть. Не нашёлся —
             * false, и код уйдёт обычным вызовом, как раньше.
             */
            /*
             * 2.9.5 (автор: «не работают»): в новых Android метод переименован —
             * sendDialerSpecialCode (он и есть в заглушках compileSdk 37), прежнее
             * имя sendDialerSpecificSecretCode на них может отсутствовать. До 2.9.5
             * искали только прежнее: метода нет — код молча не уходил. Теперь — оба
             * имени по очереди; какое сработало — в журнал (код без цифр не нужен).
             */
            for (name in SECRET_CODE_METHODS) {
                val sent = runCatching {
                    TelephonyManager::class.java.getMethod(name, String::class.java).invoke(tm, match.groupValues[1])
                }
                if (sent.isSuccess) {
                    Logger.i("Call", "Сервисный код передан системе ($name)")
                    return true
                }
                Logger.w("Call", "Сервисный код: $name не сработал — ${sent.exceptionOrNull()?.javaClass?.simpleName}")
            }
            return false
        }
        // *#06# — сначала свой показ (DialerViewModel.onQueryChange, readImeis); сюда —
        // когда прочитать IMEI нельзя: вдруг система покажет сама
        if (code == ServiceCodes.IMEI) {
            val tm = context.getSystemService(TelecomManager::class.java) ?: return false
            return runCatching { tm.handleMmi(code) }
                .onFailure { Logger.w("Call", "Код IMEI не обработан системой", it) }
                .getOrDefault(false)
        }
        return false
    }


    /*
     * IMEI ДЛЯ *#06# (2.9.5, автор: «сервисные коды не работают»).
     *
     * Было (2.1.0–2.9.4): *#06# уходил в TelecomManager.handleMmi — но Android
     * разбирает там только коды PIN/PUK (**04*…, **05*…), а IMEI системная
     * звонилка показывает сама. Ответ — false, и ничего не происходило.
     *
     * Теперь показываем сами: с Android 10 IMEI отдаётся приложению SMS
     * по умолчанию (а не только системным). Не по умолчанию — SecurityException,
     * null: окно скажет, где посмотреть IMEI. В журнал IMEI не пишется.
     */
    @SuppressLint("MissingPermission", "HardwareIds")
    fun readImeis(): List<String>? = runCatching {
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        val slots = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) tm.activeModemCount else tm.phoneCount
        (0 until slots.coerceAtLeast(1)).mapNotNull { slot -> tm.getImei(slot)?.takeIf { it.isNotBlank() } }
    }.onFailure { Logger.i("Call", "IMEI недоступен: ${it.javaClass.simpleName}") }
        .getOrNull()?.takeIf { it.isNotEmpty() }

    /** «Написать»: переписка в диалере или приложение SMS (см. ExternalApps.sms). */
    fun openSms(number: String, body: String? = null) = start(
        ExternalApps.smsIntent(context, number).apply {
            if (body != null) putExtra("sms_body", body)
        }
    )

    fun openWhatsApp(number: String) {
        val digits = number.filter { it.isDigit() }
        start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")))
    }

    /*
     * Было (до 1.3.2): Uri.parse("mailto:$address") и молчаливый провал,
     * если почтового приложения нет. Стало (1.3.2, 01.10.2026):
     * Uri.fromParts — адрес с «+», «?» или «#» не ломает ссылку;
     * возвращается, удалось ли открыть, — карточка скажет, что почтового
     * приложения нет, а не промолчит.
     */
    fun openEmail(address: String): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess

    fun viewContact(contactId: Long) = start(
        Intent(Intent.ACTION_VIEW,
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId))
    )

    fun editBeforeCall(number: String) = start(
        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
    )

    private fun start(intent: Intent) {
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/**
 * Имена метода передачи сервисного кода (2.9.5): новое — в Android с compileSdk 37,
 * прежнее — в старых. Пробуются по очереди (CallActions.handleSecretCode).
 */
private val SECRET_CODE_METHODS = listOf("sendDialerSpecialCode", "sendDialerSpecificSecretCode")
