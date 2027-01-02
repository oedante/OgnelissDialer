package com.ogneliss.dialer.call

import android.telecom.Call
import android.telecom.CallAudioState

/**
 * ПРАВИЛА ЭКРАНА ВЫЗОВА, КОТОРЫЕ ПРОВЕРЯЮТСЯ БЕЗ ТЕЛЕФОНА (1.8.1).
 *
 * Чистые функции: состояние и размеры на входе, решение на выходе.
 * Проверяет CallScreenRulesTest.
 */
internal object CallScreenRules {

    /*
     * ВЫСОТА КЛАВИШ ТОНОВОГО НАБОРА ПО МЕСТУ.
     *
     * Панель клавиш со своей строкой и полями — около 360 dp. На телефоне
     * 16 : 9 вместе с кнопками разговора она не помещалась, и «Завершить»
     * уезжала за край. Теперь при открытых клавишах кнопки разговора убраны
     * (как в системном диалере), а клавиши ниже, если места мало.
     *
     * Четыре ряда, у каждой клавиши ещё по 3 dp полей сверху и снизу. Сколько
     * места отдать остальному: стоя — имя и состояние (~110 dp), отступ панели,
     * строка набранного и поля панели клавиш (~100 dp), главная кнопка
     * с отступом (~96 dp); лёжа — поля экрана и строка набранного.
     */
    const val DTMF_RESERVED_PORTRAIT_DP = 320
    const val DTMF_RESERVED_LANDSCAPE_DP = 130

    /** Обычная высота клавиши — как на главном экране (Dimens.dialKeyHeight). */
    const val DTMF_KEY_PREFERRED_DP = 60

    /** Ниже — промахи пальцем (Dimens.MIN_TOUCH_TARGET). */
    const val DTMF_KEY_MIN_DP = 48

    private const val DTMF_KEY_PADDING_DP = 6

    /** Высота клавиши, dp: не выше обычной и не ниже удобной для пальца. */
    fun dtmfKeyHeightDp(windowHeightDp: Int, reservedDp: Int): Int =
        ((windowHeightDp - reservedDp) / 4 - DTMF_KEY_PADDING_DP)
            .coerceIn(DTMF_KEY_MIN_DP, DTMF_KEY_PREFERRED_DP)

    /**
     * ДАТЧИК ПРИБЛИЖЕНИЯ — ТОЛЬКО У УХА (разбор в ProximityLock).
     *
     * Набор или разговор, и звук в разговорном динамике. Звонит, громкая
     * связь, Bluetooth, проводная гарнитура — экран не гасится: так
     * в системном диалере.
     *
     * 2.4.4: проводная гарнитура — тоже без датчика. Было: с ней экран гас,
     * как у уха, хотя с наушниками телефон держат в руке или в кармане:
     * палец у верхнего края гасил экран посреди разговора, а карман
     * и так защищает тайм-аут экрана.
     *
     * @param state состояние главного вызова (Call.STATE_*), null — вызова нет
     * @param route маршрут звука (CallAudioState.ROUTE_*), null — ещё неизвестен
     */
    fun proximityWanted(state: Int?, route: Int?): Boolean {
        val atEar = route == null || route == CallAudioState.ROUTE_EARPIECE
        val offHook = state == Call.STATE_DIALING ||
            state == Call.STATE_CONNECTING ||
            state == Call.STATE_ACTIVE ||
            state == Call.STATE_HOLDING ||
            state == Call.STATE_PULLING_CALL
        return offHook && atEar
    }

    /**
     * ПЛАШКА ВХОДЯЩЕГО — ТОЛЬКО ГДЕ ОНА НАВЕРНЯКА ВСПЛЫВЁТ (2.1.0, разбор
     * в IncomingScreen.bannerSafe). Иначе — экран вызова целиком.
     *
     * @param restrictiveShell MIUI/HyperOS, vivo, ColorOS — свои запреты
     *        на всплытие и окна из фона
     * @param channelImportance важность канала входящих (NotificationManager.IMPORTANCE_*)
     * @param interruptionFilterAll «Не беспокоить» выключен
     * @param headsUpOn всплывающие уведомления не отключены в системе
     * @param fullScreenAllowed полноэкранные уведомления разрешены (Android 14+
     *        их можно отнять). Плашка вызова с полноэкранной частью держится,
     *        пока звонит; без неё система убирает плашку в шторку через
     *        несколько секунд — и ответить быстро нечем.
     */
    fun incomingBannerAllowed(
        restrictiveShell: Boolean,
        notificationsEnabled: Boolean,
        channelImportance: Int,
        interruptionFilterAll: Boolean,
        headsUpOn: Boolean,
        fullScreenAllowed: Boolean = true
    ): Boolean = !restrictiveShell && notificationsEnabled &&
        channelImportance >= android.app.NotificationManager.IMPORTANCE_HIGH &&
        interruptionFilterAll && headsUpOn && fullScreenAllowed

    /**
     * ИСХОДЯЩИЙ ПО СОСТОЯНИЮ — ANDROID 8–9 (2.1.0).
     *
     * До Android 10 направления вызова в Details нет, и в onCallAdded его
     * угадывают по состоянию. Было: только «набирается» и «соединяется», —
     * исходящий с выбором SIM («Спрашивать каждый раз») приходил
     * в SELECT_PHONE_ACCOUNT и считался входящим: пропущенные сбрасывались
     * не тогда, а после сброса выходило «Перезвонить?».
     */
    fun outgoingOnAdd(state: Int): Boolean =
        state == Call.STATE_DIALING ||
            state == Call.STATE_CONNECTING ||
            state == Call.STATE_SELECT_PHONE_ACCOUNT

    /**
     * Второе касание того же «Ответить» (2.12.4): на его месте уже стоит «Завершить». Только после
     * ответа ЗДЕСЬ и на ЭТОТ вызов: исходящий и ответ с гарнитуры отбоя не задерживают.
     */
    fun isDoubleTap(sameCall: Boolean, sinceAnswerMs: Long): Boolean =
        sameCall && sinceAnswerMs in 0 until DOUBLE_TAP_MS

    /**
     * Касание нацелено в прежнюю кнопку (2.12.4): линии сменились [since] (uptimeMillis), и на её
     * месте уже другая команда — «Переключить» вместо «Удержать», «Завершить текущий и ответить»
     * вместо «Добавить вызов». Полсекунды такие кнопки молчат.
     */
    fun isStale(since: Long, now: Long = android.os.SystemClock.uptimeMillis()): Boolean = isDoubleTap(true, now - since)

    /**
     * Двух тёзок на линиях различает конец номера (2.12.4): «Анна · …82»; совпали две цифры —
     * четыре, совпали и они (один офис, два добавочных) — номер целиком.
     */
    fun tellApart(name: String, number: String, other: String): String {
        val digits = number.filter { it.isDigit() }
        val others = other.filter { it.isDigit() }
        val size = listOf(2, 4).firstOrNull { digits.length >= it && digits.takeLast(it) != others.takeLast(it) }
        return when {
            digits.isEmpty() -> name
            size != null -> "$name · …${digits.takeLast(size)}"
            else -> "$name · ${com.ogneliss.dialer.util.PhoneFormatter.format(number)}"
        }
    }

    /**
     * Где волне фона место (2.12.4): середина свободной полосы между подписями и кнопками, долей
     * высоты экрана. null — полоса уже волны: длинное имя, вторая линия, крупный шрифт.
     */
    fun waveCentre(textBottom: Float, controlsTop: Float, height: Float): Float? =
        if (height <= 0f || textBottom <= 0f || controlsTop - textBottom < height * WAVE_ROOM) null
        else (textBottom + controlsTop) / 2f / height

    /** Волна с её дыханием — 11 % высоты экрана (MalachiteAmbient). */
    private const val WAVE_ROOM = 0.12f

    /** Кнопки не менялись: [isStale] — нет. */
    const val NEVER = -500L

    /** Дольше двойного касания, короче, чем успевает решить человек. */
    private const val DOUBLE_TAP_MS = 500L

    /**
     * Вызов, к которому можно вернуться полосой «Вернуться к вызову» (2.1.0):
     * идёт, удержан, набирается, ждёт выбора SIM или звонит. Участник
     * конференции не в счёт — к ней ведёт сама конференция.
     */
    fun returnable(state: Int, isConferenceChild: Boolean): Boolean =
        !isConferenceChild && state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING

    /**
     * ТАЙМЕР РАЗГОВОРА (2.4.3): «05:07», с часа — «1:05:07». Было «%02d:%02d»
     * всегда: после часа — «65:07». Locale.ROOT — цифры латинские в любой
     * локали (в арабской %02d рисовался местными цифрами).
     */
    fun timer(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return if (s >= 3600) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        else String.format(java.util.Locale.ROOT, "%02d:%02d", s / 60, s % 60)
    }

    /**
     * С какого времени считать разговор (2.4.3): время соединения от сети,
     * а если его нет (0 — у конференции на части сетей, на части прошивок
     * в первые мгновения) — когда экран увидел разговор [seenActiveAt].
     * Было: «connectTimeMillis ?: сейчас» ловило только null, а 0 давал
     * таймер от 1970 года — «29384756:12».
     */
    fun connectedSince(connectTimeMillis: Long?, seenActiveAt: Long): Long =
        connectTimeMillis?.takeIf { it > 0 } ?: seenActiveAt
}
