package com.ogneliss.dialer.call

import com.ogneliss.dialer.util.EmergencyNumbers
import android.telecom.Call
import android.os.Build
import androidx.annotation.RequiresApi
import android.telecom.CallScreeningService
import com.ogneliss.dialer.background.BlockedCallNotice
import com.ogneliss.dialer.concurrency.Deadline
import com.ogneliss.dialer.data.BlockedCallLog
import com.ogneliss.dialer.di.ApplicationScope
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.PhoneFormatter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * СЕРВИС ФИЛЬТРАЦИИ ВХОДЯЩИХ ВЫЗОВОВ (Android 10+).
 *
 * Назначение: система передаёт сюда каждый входящий вызов ДО того, как
 * телефон зазвонит, и ждёт ответа — пропустить или отклонить.
 * Работает только когда приложение выбрано телефоном по умолчанию.
 *
 * Сам класс решений не принимает: вся логика в [SpamPolicy], чтобы её
 * можно было тестировать отдельно от Android.
 *
 * ── Ограничение по времени ─────────────────────────────────────────────────
 * Система даёт на ответ несколько секунд. Если не уложиться, вызов
 * пропускается по умолчанию. Поэтому здесь нет тяжёлых операций,
 * а ошибки трактуются в пользу пропуска вызова: лучше принять спам,
 * чем потерять нужный звонок.
 *
 * ── Соответствие правилам Google Play ──────────────────────────────────────
 * Блокировка выполняется исключительно по правилам, заданным самим
 * пользователем, и по его локальной истории. Никакие данные о вызовах
 * не передаются наружу.
 */
@AndroidEntryPoint
class OgnelissCallScreeningService : CallScreeningService() {

    @Inject lateinit var collector: SpamInputCollector

    /**
     * Журнал причин блокировки.
     *
     * Заблокированный вызов выглядит в системном журнале как обычный
     * пропущенный: почему телефон не зазвонил, узнать неоткуда.
     * Здесь причина запоминается, чтобы показать её в списке.
     */
    @Inject lateinit var blockedCallLog: BlockedCallLog

    /** Слот SIM вызова — для «Правила — для SIM» (2.9.8, SpamSimScope). */
    @Inject lateinit var sims: com.ogneliss.dialer.data.SimRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Запись причины переживает службу: после ответа система её закрывает. */
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    private companion object {
        const val TAG = "Screening"
        const val DECISION_MS = 3_000L
        const val RECORD_MS = 300L
    }

    override fun onScreenCall(callDetails: Call.Details) {
        // С ролью определителя система присылает и исходящие (Android 10+). Правила — для входящих:
        // было — свой звонок на номер из чёрного списка попадал в «Заблокированные» (2.12.4)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection == Call.Details.DIRECTION_OUTGOING
        ) return respondSafely(callDetails, allowResponse())

        val number = callDetails.handle?.schemeSpecificPart
        Logger.d(TAG, "Проверка входящего ${Logger.mask(number)}")

        scope.launch {
            /*
             * СРОК — НА ВСЮ ПРОВЕРКУ (2.12.4). Было: 1,5 с держались только на сборе признаков,
             * а журнал экстренных, SIM и запись причины шли без срока. Система ждёт около 5 с;
             * не решили к сроку или ошибка — вызов звонит: молчащий телефон хуже спама.
             */
            val verdict = Deadline(scope, DECISION_MS).ask<Verdict?>("verdict", null) { decide(callDetails, number) }.answer()
            if (verdict != null) {
                /*
                 * Тихий вызов (1.8.0, тихие часы) — метка для службы вызовов: без роли определителя
                 * звук уберёт она. До ответа: после него служба вызовов уже начнёт. Не тихий —
                 * снять старую метку с того же номера. Разбор — QuietCallGate.
                 */
                if (verdict.action == SpamPolicy.Action.SILENCE) QuietCallGate.mark(verdict.input.e164)
                else QuietCallGate.clear(verdict.input.e164)
            }
            val saved = verdict?.takeIf { it.action != SpamPolicy.Action.ALLOW }?.let { appScope.launch { record(it) } }
            /*
             * После ответа система может остановить процесс — даём записи причины немного времени,
             * но ответ её не ждёт дольше: запись не главное.
             */
            if (saved != null) withTimeoutOrNull(RECORD_MS) { saved.join() }
            respondSafely(callDetails, responseFor(verdict?.action ?: SpamPolicy.Action.ALLOW))
        }
    }

    private class Verdict(val input: SpamPolicy.SpamInput, val decision: SpamPolicy.Decision) {
        val action get() = decision.action
    }

    /** Решение по вызову; null — пропустить без проверки. */
    private suspend fun decide(callDetails: Call.Details, number: String?): Verdict? {
        /*
         * Обратный звонок экстренной службы (1.3.2, 01.10.2026).
         * Он приходит с незнакомого номера, и «блокировка всех
         * незнакомых» могла бы его отклонить. Два часа после
         * исходящего на экстренный номер пропускаем всё.
         */
        if (callDetails.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            EmergencyNumbers.recentlyCalled(applicationContext)
        ) {
            Logger.i(TAG, "Недавно был экстренный вызов — входящий пропущен без проверки")
            return null
        }
        val e164 = PhoneFormatter.toE164(number.orEmpty())
        // Карта вызова (2.9.8): одна SIM или аккаунта нет — null, правила как обычно
        val simSlot = runCatching { sims.slotForAccountId(callDetails.accountHandle?.id) }.getOrNull()
        val input = collector.collect(number, e164, simSlot)
        return Verdict(input, SpamPolicy.evaluate(input))
    }

    /** Причина — в журнал заблокированных; о блокировке — уведомление: следа в шторке больше нет. */
    private suspend fun record(verdict: Verdict) {
        val blocked = verdict.action == SpamPolicy.Action.BLOCK
        blockedCallLog.record(
            e164 = verdict.input.e164,
            reason = verdict.decision.reason,
            outcome = if (blocked) BlockedCallLog.Outcome.BLOCKED else BlockedCallLog.Outcome.SILENCED
        )
        // hasOwnRule — будет ли кнопка отмены: снять маску из шторки нельзя, вместе с ней
        // разблокируется весь диапазон
        if (blocked) BlockedCallNotice.show(
            context = applicationContext, e164 = verdict.input.e164, hasOwnRule = verdict.input.inBlockList
        )
    }

    /** Беззвучно — только с ролью определителя; проверка версии — явная, иначе lint её не видит. */
    private fun responseFor(action: SpamPolicy.Action): CallResponse = when (action) {
        SpamPolicy.Action.BLOCK -> blockResponse()
        SpamPolicy.Action.SILENCE ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && ScreeningRoleInfo.canSilenceCalls(this)) silenceResponse()
            else allowResponse()
        SpamPolicy.Action.ALLOW -> allowResponse()
    }

    private fun respondSafely(callDetails: Call.Details, response: CallResponse) {
        runCatching { respondToCall(callDetails, response) }
            .onFailure { Logger.e(TAG, "Не удалось ответить системе", it) }
    }

    private fun allowResponse(): CallResponse = CallResponse.Builder().build()

    /**
     * Отклонение вызова.
     * skipCallLog = false — запись в журнале ОСТАЁТСЯ намеренно: пользователь
     * должен видеть, что звонок был и был заблокирован, иначе возникает
     * ощущение, что приложение «съедает» звонки.
     */
    /**
     * Беззвучный пропуск.
     *
     * Вызов проходит и попадает в журнал, но телефон не звонит.
     * Уведомление показываем: иначе человек не узнает о звонке вовсе,
     * а смысл именно в том, чтобы он мог перезвонить.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun silenceResponse(): CallResponse = CallResponse.Builder()
        .setSilenceCall(true)
        .setSkipCallLog(false)
        .setSkipNotification(false)
        .build()

    private fun blockResponse(): CallResponse = CallResponse.Builder()
        .setDisallowCall(true)
        .setRejectCall(true)
        .setSkipCallLog(false)
        .setSkipNotification(true)
        .build()
}
