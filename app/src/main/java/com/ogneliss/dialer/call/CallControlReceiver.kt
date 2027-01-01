package com.ogneliss.dialer.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ogneliss.dialer.concurrency.runInBackground

/** Кнопки на уведомлении вызова работают, даже когда UI не запущен. */
class CallControlReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ANSWER = "com.ogneliss.dialer.ANSWER"
        const val ACTION_REJECT = "com.ogneliss.dialer.REJECT"
        const val ACTION_HANGUP = "com.ogneliss.dialer.HANGUP"

        /** Переключатели в уведомлении разговора (2.1.0): громкая связь и микрофон. */
        const val ACTION_SPEAKER = "com.ogneliss.dialer.SPEAKER"
        const val ACTION_MUTE = "com.ogneliss.dialer.MUTE"

        /** Уведомление о пропущенных смахнули (2.1.0): сбросить счётчик на значке. */
        const val ACTION_CLEAR_MISSED = "com.ogneliss.dialer.CLEAR_MISSED"

        /** Вызов, о котором уведомление (2.12.4): CallManager.idOf. */
        const val EXTRA_CALL = "call"

        // Для журнала
        private const val MISSED_TAG = "Missed"
        private const val CLEAR_MISSED_WHAT = "Сброс смахнутых пропущенных"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val call = intent.getLongExtra(EXTRA_CALL, CallManager.NO_CALL)
        when (intent.action) {
            /*
             * Ответ, отклонение и отбой — ровно для вызова из уведомления (2.12.4, ревью 06).
             *
             * Было: вызов выбирался заново при нажатии — второй входящий, а нет его, текущий.
             * Борис сбросил, позвонила Анна, а в шторке ещё его уведомление — «Отклонить»
             * доставалось ей.
             */
            // 2.12.4: ответ оборвал бы разговор — выбор на экране вызова (CallLines.noticeAnswer).
            // Обычно туда ведёт уже сама кнопка; сюда — если возможности линии сменились только что
            ACTION_ANSWER -> if (!CallManager.answerFromNotice(call)) {
                IncomingScreen.followAnswer(context)
                IncomingScreen.openChoice(context)
            }
            ACTION_REJECT -> CallManager.reject(call)
            ACTION_HANGUP -> CallManager.hangup(call)
            // «Выключить динамик» — гарнитура, если вставлена, иначе трубка (2.1.0)
            ACTION_SPEAKER -> CallManager.setAudioRoute(
                if (CallManager.isSpeakerOn) android.telecom.CallAudioState.ROUTE_WIRED_OR_EARPIECE
                else android.telecom.CallAudioState.ROUTE_SPEAKER
            )
            ACTION_MUTE -> CallManager.setMuted(!CallManager.isMuted)
            /*
             * Смахнули пропущенные: отметка в журнале — запрос к базе, вне
             * главного потока. Процесс живёт, пока она не закончена (2.10.8):
             * было — корутина без goAsync, и в закрытом приложении Android
             * мог заморозить процесс раньше отметки — тогда после перезагрузки
             * пропущенный возвращался в шторку.
             */
            ACTION_CLEAR_MISSED -> runInBackground(MISSED_TAG, CLEAR_MISSED_WHAT) {
                MissedCallsNotifier.clear(context)?.join()
            }
        }
    }
}
