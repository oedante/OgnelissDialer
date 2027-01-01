package com.ogneliss.dialer.call

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.data.SimRepository
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.EmergencyNumbers
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * «ПОЗВОНИТЬ» ИЗ УВЕДОМЛЕНИЙ И ЯРЛЫКОВ — СВОИМ ПРИЛОЖЕНИЕМ (2.1.1).
 *
 * Отзыв с форума (Samsung S23, 09.11.2026): «напоминание срабатывает, жму
 * „Позвонить“ — открывается выбор приложения, а Ogneliss Dialer в списке
 * нет». Было: кнопка отдавала системе общее намерение ACTION_CALL. На части
 * прошивок (Samsung) его перехватывает окно выбора среди приложений, которые
 * объявили себя «звонилками» (Телефон Samsung, True Phone, Zoom), — мы
 * такого намерения не объявляем, и человека уводило в чужое приложение.
 *
 * Стало: кнопка открывает это окно — без интерфейса (Theme.NoDisplay), оно
 * звонит само через Telecom (TelecomManager.placeCall — как набор номера
 * в приложении) и закрывается. Нет разрешения «Телефон» (приложение не
 * диалер по умолчанию) — открывается наш набор с этим номером: позвонить
 * одним нажатием. Уведомление, из которого позвонили, снимается.
 *
 * Тем же путём — «Перезвонить» у пропущенных и ярлыки контактов.
 */
class CallNumberActivity : Activity() {

    companion object {
        private const val TAG = "CallNumber"
        private const val EXTRA_NUMBER = "number"
        private const val ROUTE_BUDGET_MS = 1_000L
        private const val EXTRA_NOTIFICATION = "notification_id"

        /** Действие ярлыков: у намерения ярлыка оно обязано быть. */
        const val ACTION = "com.ogneliss.dialer.CALL_NUMBER"

        /** Вход из манифеста для чужих приложений (ACTION_CALL, по CALL_PHONE). */
        private const val OTHER_APP_ENTRY = ".call.CallFromOtherApp"

        /**
         * Намерение «позвонить на [number]».
         * @param notificationId уведомление, которое снять после касания (0 — нет)
         */
        fun intent(context: Context, number: String, notificationId: Int = 0): Intent =
            Intent(context, CallNumberActivity::class.java)
                .setAction(ACTION)
                // Разные номера — разные намерения: иначе ярлыки и кнопки
                // уведомлений с одинаковым кодом запроса склеивались бы
                .setData(Uri.fromParts("tel", number, null))
                .putExtra(EXTRA_NUMBER, number)
                .putExtra(EXTRA_NOTIFICATION, notificationId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Чужое приложение (вход CallFromOtherApp) — номер только из tel:,
        // наши экстры не читаются (2.7.0, обзор безопасности): иначе оно
        // подсунуло бы номер, расходящийся с tel:, или сняло бы наше
        // уведомление по номеру. Явное намерение на вход проходит мимо
        // фильтра манифеста, поэтому проверка — по входу, а не по действию.
        val own = intent?.action == ACTION &&
            intent?.component?.className?.endsWith(OTHER_APP_ENTRY) != true
        val number = (if (own) intent?.getStringExtra(EXTRA_NUMBER) else null)
            ?: intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
        val notificationId = if (own) intent?.getIntExtra(EXTRA_NOTIFICATION, 0) ?: 0 else 0
        if (notificationId != 0) {
            runCatching { NotificationManagerCompat.from(this).cancel(notificationId) }
        }
        if (!number.isNullOrBlank()) {
            val emergency = EmergencyNumbers.isEmergency(this, number)
            val placed = if (emergency) placeCall(number, null) else call(number)
            // Экстренный — сразу в набор прошивки (2.12.4): наш только что получил отказ
            if (!placed && (!emergency || !SystemEmergencyDialer.open(this, number))) openDialpad(number)
        }
        finish()
    }

    /**
     * Карта — та же, что у звонка из приложения (2.12.4, SimRouter). Было: вызов уходил без карты,
     * и запомненная для номера не учитывалась. Выбранной нет или ответа нет за секунду — false:
     * откроется набор с номером, и карту выберет человек.
     */
    private fun call(number: String): Boolean {
        val entry = EntryPointAccessors.fromApplication(applicationContext, CallEntryPoint::class.java)
        val route = runCatching { runBlocking { withTimeoutOrNull(ROUTE_BUDGET_MS) { entry.simRouter().route(number) } } }
            .onFailure { Logger.w(TAG, "Карта для звонка не определена", it) }
            .getOrNull()
        return when (route) {
            is SimRouter.Route.Card -> when (val account = entry.simRepository().accountFor(route.slot)) {
                is SimRepository.CardAccount.Found -> placeCall(number, account.handle)
                SimRepository.CardAccount.Unknown -> placeCall(number, null)
                SimRepository.CardAccount.Gone -> false
            }
            SimRouter.Route.System, SimRouter.Route.Emergency -> placeCall(number, null)
            is SimRouter.Route.Ask, null -> false
        }
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface CallEntryPoint {
        fun simRouter(): SimRouter
        fun simRepository(): SimRepository
    }

    /** Вызов через Telecom; false — нельзя (нет разрешения) или система отказала. */
    private fun placeCall(number: String, account: PhoneAccountHandle?): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) return false
        val tm = getSystemService(TelecomManager::class.java) ?: return false
        val extras = Bundle()
        account?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return runCatching { tm.placeCall(Uri.fromParts("tel", number, null), extras); true }
            .onFailure { Logger.w(TAG, "Вызов не передан системе — открываю набор", it) }
            .getOrDefault(false)
    }

    /** Наш набор с номером: позвонить — одно касание. */
    private fun openDialpad(number: String) {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(Intent.ACTION_DIAL)
                    .setData(Uri.fromParts("tel", number, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }.onFailure { Logger.w(TAG, "Набор не открылся", it) }
    }
}
