package com.ogneliss.dialer.call

/*
 * Плашка состояния вызова: «Входящий вызов», «Соединение…», таймер разговора
 * (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.components.Motion
import android.telecom.Call
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import kotlinx.coroutines.delay

/**
 * СОСТОЯНИЕ ВЫЗОВА И ТАЙМЕР.
 *
 * Таймер тикает раз в секунду, только когда вызов активен.
 *
 * ── Почему плашка, а не просто строка ──────────────────────────────────────
 * Голый текст между именем и кнопками терялся: на пустом экране глазу
 * не за что зацепиться, и «Соединение…» читалось как часть имени.
 * Плашка отделяет состояние от того, кому звонишь.
 *
 * ── Почему у разговора зелёный, а у остального нет ─────────────────────────
 * Зелёный в приложении означает ровно одно — «связь есть, разговор идёт».
 * Гудки, удержание и завершение зелёными быть не должны: человек читает
 * цвет раньше текста, и зелёный на «Соединение…» сообщал бы, что
 * соединились, когда ещё нет.
 */
@Composable
internal fun CallStatusLine(
    state: Int,
    /** CallManager.idOf: у нового вызова отсчёт свой. */
    callId: Long,
    /** Время соединения от сети; null — сеть не сказала. */
    connectTimeMillis: Long?
) {
    val active = state == Call.STATE_ACTIVE

    val text = if (active) {
        // Нет времени от сети — от момента, когда экран увидел разговор (2.4.3, CallScreenRules.connectedSince)
        val seenActiveAt = remember(callId, active) { System.currentTimeMillis() }
        val connectTime = CallScreenRules.connectedSince(connectTimeMillis, seenActiveAt)
        var elapsed by remember { mutableLongStateOf(0L) }
        LaunchedEffect(connectTime) {
            while (true) {
                elapsed = (System.currentTimeMillis() - connectTime) / 1000
                delay(1000)
            }
        }
        /*
         * Locale указывается явно.
         *
         * Без него формат берёт язык системы, а в арабской и некоторых
         * индийских локалях %02d рисуется местными цифрами: таймер
         * разговора превращался в набор незнакомых знаков.
         * ROOT — потому что это часы и минуты, а не текст.
         */
        CallScreenRules.timer(elapsed)
    } else {
        when (state) {
            Call.STATE_RINGING -> stringResource(R.string.incall_incoming)
            Call.STATE_DIALING, Call.STATE_CONNECTING -> stringResource(R.string.incall_connecting)
            Call.STATE_HOLDING -> stringResource(R.string.incall_on_hold)
            Call.STATE_DISCONNECTING -> stringResource(R.string.incall_ending)
            Call.STATE_DISCONNECTED -> stringResource(R.string.incall_ended)
            else -> ""
        }
    }

    // Пустое состояние плашки не рисуем: пустая пилюля выглядит
    // как незагрузившийся элемент
    if (text.isBlank()) return

    // Подписи «Входящий вызов» и «Соединение…» — по настройке (2.9.7, CallStatusLabels)
    CallStatusPill(
        active, text, shown = CallStatusLabels.shown(state, LocalCallStatusLabels.current),
        paused = state == Call.STATE_HOLDING,
        calling = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING
    )
}

/**
 * Плашка состояния: «Соединение…», «Входящий вызов», таймер на зелёном.
 * Общая с псевдозвонком (1.5.1): он должен выглядеть как настоящий вызов,
 * а своя строка у него отличалась и видом, и форматом таймера (0:05 вместо 00:05).
 */
@Composable
internal fun CallStatusPill(
    active: Boolean,
    text: String,
    /**
     * Что произнесёт TalkBack (1.8.0): у отсчёта автодозвона текст меняется
     * каждую секунду, а вслух нужен только этап. null — то же, что на экране.
     */
    spoken: String? = null,
    /** false — подпись скрыта настройкой «Подписи состояния вызова» (2.9.7). */
    shown: Boolean = true,
    /** На удержании — знак паузы (2.12.4). */
    paused: Boolean = false,
    /** Звоним: многоточие бежит (2.12.4, callingDots). */
    calling: Boolean = false
) {
    /*
     * ЦВЕТ ПЛАШКИ МЕНЯЕТСЯ ПЛАВНО.
     *
     * Переход «Соединение…» → таймер — момент, когда собеседник взял
     * трубку. Мгновенная смена серого на зелёный читалась как подмена
     * элемента: глаз замечал вспышку, но не связывал её с событием.
     *
     * 300 мс: достаточно, чтобы движение заметили, и не настолько
     * долго, чтобы плашка «догоняла» уже идущий разговор.
     */
    val inks = LocalCallInks.current
    val background by animateColorAsState(
        if (active) inks.live else inks.idle.takeOrElse { MaterialTheme.colorScheme.surfaceContainerHighest },
        animationSpec = Motion.fade(),
        label = "statusBackground"
    )
    val foreground by animateColorAsState(
        if (active) inks.onLive else MaterialTheme.colorScheme.onSurface,
        animationSpec = Motion.fade(),
        label = "statusForeground"
    )

    /*
     * СМЕНА СОСТОЯНИЯ — ВСЛУХ (1.5.1, проход по TalkBack).
     *
     * Человек с экранным диктором не видел, что вызов соединился, встал
     * на удержание или завершился: строка менялась молча. Теперь плашка —
     * «живая область»: TalkBack сам произносит новое состояние.
     *
     * Произносится только состояние («Идёт разговор», «На удержании»),
     * а не таймер: он внутри, отдельным текстом, и меняется каждую
     * секунду — живой областью он бы говорил без остановки. Время
     * разговора слышно, если коснуться плашки.
     */
    val stateLabel = spoken ?: if (active) stringResource(R.string.incall_ongoing) else text
    Surface(
        // Пилюля (1.5.3 — снова, как до 1.5.1)
        shape = CircleShape,
        color = background,
        contentColor = foreground,
        // Скрыта только видом (2.9.7, CallStatusLabels): место остаётся, TalkBack слышит
        modifier = Modifier.alpha(if (shown) 1f else 0f).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = stateLabel
        }
    ) {
        Row(
            // «Соединение…» → «00:00»: плашка сжимается, а не перескакивает (2.12.4)
            modifier = Modifier.animateContentSize(Motion.move(IntSize.VisibilityThreshold)).padding(horizontal = Space.l, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Значок — только у идущего разговора, рядом с его временем (2.11.14). Часы стояли
            // и у «Входящий», и у «Завершён» — время там ни при чём
            if (active || paused) {
                Icon(
                    if (paused) OgnelissIcons.Pause else OgnelissIcons.Call,
                    contentDescription = null,
                    // 20 dp вместо 18: значок рядом с titleMedium,
                    // и размер по сетке смотрится ровнее с текстом
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(Space.s))
            }
            // Цифры одной ширины (2.12.4): иначе плашка вздрагивала каждую секунду
            val style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
            val run = if (calling) rememberCallCycle(DOTS_MS) else null
            if (run == null) Text(text, style = style) else {
                var baseline by remember { mutableFloatStateOf(0f) }
                Text(
                    text.trimEnd('…'), style = style, onTextLayout = { baseline = it.firstBaseline },
                    modifier = Modifier.callingDots(run, foreground) { baseline }.padding(end = DOTS_WIDTH)
                )
            }
        }
    }
}
