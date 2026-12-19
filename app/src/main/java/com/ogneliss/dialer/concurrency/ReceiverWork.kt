package com.ogneliss.dialer.concurrency

import android.content.BroadcastReceiver
import com.ogneliss.dialer.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * РАБОТА ПРИЁМНИКА ВНЕ ГЛАВНОГО ПОТОКА (2.10.8).
 *
 * Кнопки уведомлений, будильники и ответы системы приходят в приёмники.
 * onReceive идёт в главном потоке и обязан вернуться сразу; работа с базой,
 * хранилищем SMS или журналом — в фоне. Но процесс, у которого не осталось
 * работающего приёмника, Android 11+ «замораживает» через несколько секунд
 * (а без экранов и служб может и закрыть): фоновая корутина, запущенная
 * без goAsync, ждёт следующего пробуждения приложения, а то и не доходит
 * до конца. Так смахнутый пропущенный мог остаться «новым» в журнале,
 * а в уведомлении о пропущенном — номер без имени и портрета.
 *
 * Здесь — один способ на все приёмники: goAsync держит процесс живым,
 * пока [block] не закончится, сбой — в журнал (только журнал: кнопка
 * в шторке сообщить об ошибке не может, а человек не просил).
 *
 * Звать только из onReceive и не больше раза за вызов: goAsync действует,
 * пока onReceive не вернулся, а второй вызов отдаёт null (тогда работа
 * всё равно идёт, но процесс за неё уже не держится).
 */
fun BroadcastReceiver.runInBackground(tag: String, what: String, block: suspend CoroutineScope.() -> Unit) {
    val pending: BroadcastReceiver.PendingResult? = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            suspendRunCatching { block() }
                .onFailure { Logger.e(tag, "$what: сбой", it) }
        } finally {
            pending?.finish()
        }
    }
}
