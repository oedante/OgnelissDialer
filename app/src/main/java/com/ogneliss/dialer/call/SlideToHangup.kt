package com.ogneliss.dialer.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import android.telecom.Call
import android.os.SystemClock
import com.ogneliss.dialer.ui.theme.danger
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * ОТБОЙ СДВИГОМ (2.11.13, переписка владельца с пользователем).
 *
 * Пользователь: «круто было бы иметь не кнопку отбоя, а слайдер. Может, опционально»;
 * и позже: «и конечно слайдер на завершение — это самые сильные фичи». Во время
 * разговора телефон держат у уха и перекладывают — щека или ладонь задевает «Завершить».
 * Сдвиг случайно не получается: ручку нужно провести почти до края.
 *
 * Включается настройкой «Отбой сдвигом» (SwitchSetting.SLIDE_TO_HANGUP), по умолчанию
 * выключена — кнопка, как было. Читается экраном вызова через [LocalSlideToHangup]:
 * её задаёт InCallActivity, и три раскладки (стоя, лёжа, «ноутбук») не тянут флаг
 * через параметры.
 *
 * ── Как устроено ───────────────────────────────────────────────────────────
 * Дорожка и жест — [SlideTrack], общие с ответом: короткая, по центру, красная ручка у начала,
 * подпись — над ней.
 *
 * С TalkBack — обычная кнопка (useSlideToAnswer): у него случайных касаний нет. Для
 * Switch Access и голоса у ручки действие «Завершить».
 */
@Composable
internal fun SlideToHangup(
    onHangup: () -> Unit,
    /** Кого завершит, когда линий две или это конференция (2.12.4) — второй строкой; null — одна линия. */
    target: String? = null,
    /** Чей это жест — как у [SlideToAnswer] (2.12.4). */
    callId: Long = 0L,
    modifier: Modifier = Modifier,
    /** Ещё не соединились: «отменить», а не «завершить» (2.12.4). */
    dialing: Boolean = false
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val hint = stringResource(if (dialing) R.string.incall_slide_cancel_hint else R.string.incall_slide_hangup_hint)
    SlideTrack(
        end = SlideEnd(
            stringResource(if (dialing) R.string.incall_cancel_call else R.string.incall_hangup),
            OgnelissIcons.KeyboardArrowRight, MaterialTheme.colorScheme.danger, DeclineRed, OgnelissIcons.CallEnd
        ),
        start = null, maxTrack = HANGUP_TRACK, callId = callId,
        description = if (target == null) hint else "$hint, $target",
        mirrored = rtl, swapped = false, onFire = { onHangup() }, modifier = modifier
    ) { armed ->
        // Тесно — слова только под пальцем, «отпустите…»: место нужнее таймеру (2.12.4). Чей это
        // вызов, там видно вверху: имя и таймер; второй абонент — отдельно, со знаком паузы
        if (target != null && !isTightCallScreen()) com.ogneliss.dialer.ui.components.FitText(
            // Ужимается, а не обрывается: у номера различают последние цифры
            target, style = MaterialTheme.typography.titleMedium.copy(shadow = callTextShadow()),
            textAlign = TextAlign.Center, minScale = 0.6f, modifier = Modifier.clearAndSetSemantics {}
        )
        if (armed != 0 || !isTightCallScreen()) SlideHint(
            when {
                armed != 0 && dialing -> R.string.incall_release_cancel
                armed != 0 -> R.string.incall_release_hangup
                dialing -> R.string.incall_slide_cancel_hint
                else -> R.string.incall_slide_hangup_hint
            }
        )
    }
}

/**
 * КОГО ЗАВЕРШИТ КНОПКА (2.12.4, ревью 07). Одна линия — и так понятно. Линий две — имя того,
 * кто на экране; конференция — слово «конференция»: отбой кладёт трубку всем.
 */
@androidx.compose.runtime.Immutable
internal data class HangupTarget(val name: String? = null, val conference: Boolean = false)

/**
 * «Завершить» — кнопкой или сдвигом (с TalkBack — всегда кнопка), одна на все раскладки.
 * Ещё не соединились — «Отменить вызов»: завершать нечего. Сеть уже кладёт трубку — кнопка
 * гаснет, второе нажатие ничего не добавит. Сдвигом трудно — «Показать кнопку», на этот вызов.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HangupControl(callId: Long, target: HangupTarget, state: Int) {
    val ending = state == Call.STATE_DISCONNECTING
    val dialing = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_SELECT_PHONE_ACCOUNT
    var asButton by rememberShownButtons(callId)
    /*
     * ВТОРОЕ КАСАНИЕ «ОТВЕТИТЬ» — НЕ «ЗАВЕРШИТЬ» (2.12.4). Ответили — на том же месте сразу
     * встаёт «Завершить»: двойное касание клало трубку, едва сняв.
     */
    val shownAt = remember(callId) { SystemClock.uptimeMillis() }
    val hangup = { if (SystemClock.uptimeMillis() - shownAt >= DOUBLE_TAP_MS) CallManager.hangup(callId) }

    if (!ending && !asButton && useSlideToAnswer(LocalSlideToHangup.current)) {
        // Лёжа — рядом: под дорожкой «Показать кнопку» вытесняла «Записать заметку»
        FlowRow(
            horizontalArrangement = Arrangement.Center,
            maxItemsInEachRow = if (LocalWindowLayout.current.isShort) 2 else 1
        ) {
            SlideToHangup(
                onHangup = { CallManager.hangup(callId) }, target = target.name, callId = callId,
                modifier = Modifier.align(Alignment.Bottom), dialing = dialing
            )
            ShowButtons(R.string.incall_show_button, Modifier.align(Alignment.Bottom)) { asButton = true }
        }
    } else BigButton(
        text = when {
            target.conference -> stringResource(R.string.incall_hangup_conference)
            target.name != null -> stringResource(R.string.incall_hangup_who).format(target.name)
            dialing -> stringResource(R.string.incall_cancel_call)
            else -> stringResource(R.string.incall_hangup)
        },
        color = DeclineRed,
        icon = OgnelissIcons.CallEnd,
        enabled = !ending,
        onClick = hangup
    )
}

/**
 * Телефон стоя, шрифт очень крупный: подписям над панелью остаётся меньше двух строк имени.
 * Лёжа — нет: подписи там в своей колонке, кнопкам они не мешают.
 */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
internal fun isTightCallScreen(): Boolean = !LocalWindowLayout.current.isShort &&
    LocalWindowLayout.current.heightDp / androidx.compose.ui.platform.LocalDensity.current.fontScale < TIGHT_CALL_DP

/** 640 dp при шрифте 160 %. */
private const val TIGHT_CALL_DP = 400

/** Дольше двойного касания, короче, чем успевает решить человек. */
private const val DOUBLE_TAP_MS = 500L

/** Отбой сдвигом выбран (2.11.13): задаёт InCallActivity из SwitchSetting.SLIDE_TO_HANGUP. */
internal val LocalSlideToHangup = staticCompositionLocalOf { false }
