package com.ogneliss.dialer.call

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.ogneliss.dialer.ui.components.appearOn
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import android.telecom.Call
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
 * Красный круг, трубку из него тянут, — как ответ ([PullCircle]). Над кругом — что случится
 * и с кем; подпись одна у круга, кнопки и TalkBack ([hangupLabel]).
 *
 * С TalkBack — обычная кнопка (useSlideToAnswer): у него случайных касаний нет. Для
 * Switch Access и голоса у круга действие.
 */
@Composable
internal fun PullToHangup(
    onHangup: () -> Unit,
    label: String,
    /** Чей это жест (2.12.4, CallManager.idOf). */
    callId: Long,
    state: PullState,
    modifier: Modifier = Modifier,
    /** Ещё не соединились: «отменить», а не «завершить» (2.12.4). */
    dialing: Boolean = false
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Тесно — место нужнее таймеру (2.12.4): «Отпустите…» встаёт на место подписи круга
        val tight = isTightCallScreen()
        val hint = when {
            state.armed && dialing -> R.string.incall_release_cancel
            state.armed -> R.string.incall_release_hangup
            dialing -> R.string.incall_slide_cancel_hint
            else -> R.string.incall_slide_hangup_hint
        }
        if (!tight) {
            SlideHint(hint)
            Spacer(Modifier.height(Space.m))
        }
        PullCircle(
            state, 1, label, OgnelissIcons.CallEnd, DeclineRed, callId, onHangup,
            caption = if (tight && state.armed) stringResource(hint) else label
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
 * Подпись отбоя (2.12.4, повторная ревью) — одна у кнопки, круга и TalkBack. Ещё не соединились —
 * «Отменить вызов», и у второго исходящего тоже: было «Завершить: Борис», хотя завершать нечего.
 */
@Composable
internal fun hangupLabel(target: HangupTarget, dialing: Boolean): String = when {
    dialing && target.name != null -> stringResource(R.string.incall_cancel_who, target.name)
    dialing -> stringResource(R.string.incall_cancel_call)
    target.conference -> stringResource(R.string.incall_hangup_conference)
    target.name != null -> stringResource(R.string.incall_hangup_who, target.name)
    else -> stringResource(R.string.incall_hangup)
}

/**
 * «Завершить» — кнопкой или кругом (с TalkBack — всегда кнопка), одна на все раскладки.
 * Ещё не соединились — «Отменить вызов»: завершать нечего. Сеть уже кладёт трубку — кнопка
 * гаснет, второе нажатие ничего не добавит. Тянуть трудно — «Показать кнопку», на этот вызов.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HangupControl(callId: Long, target: HangupTarget, state: Int) {
    val ending = state == Call.STATE_DISCONNECTING
    val dialing = state == Call.STATE_DIALING || state == Call.STATE_CONNECTING || state == Call.STATE_SELECT_PHONE_ACCOUNT
    var asButton by rememberShownButtons(callId)
    val label = hangupLabel(target, dialing)
    /*
     * ВТОРОЕ КАСАНИЕ «ОТВЕТИТЬ» — НЕ «ЗАВЕРШИТЬ» (2.12.4). Ответили — на том же месте сразу
     * встаёт «Завершить»: двойное касание клало трубку, едва сняв. Отсчёт — от самого ответа
     * (CallManager.justAnswered): было от появления кнопки, и у исходящего первые полсекунды
     * «Отменить» не работала — как раз когда заметили, что звонок не туда.
     */
    val hangup = { if (!CallManager.justAnswered(callId)) CallManager.hangup(callId) }
    // «Ответить» → «Завершить»: новая кнопка проявляется, а не подменяет прежнюю рывком
    val arrives = Modifier.appearOn(callId, scaleFrom = 0.92f)

    if (!ending && !asButton && useSlideToAnswer(LocalSlideToHangup.current)) {
        val pull = rememberPullState(callId)
        // Лёжа — рядом: под кругом «Показать кнопку» вытесняла «Записать заметку»
        FlowRow(
            arrives,
            horizontalArrangement = Arrangement.Center,
            maxItemsInEachRow = if (LocalWindowLayout.current.isShort) 2 else 1
        ) {
            // Ответили, пока трубку тянут, — слова не меняются под пальцем
            val held = pull.held != 0
            val shownLabel = if (held) remember { label } else label
            val shownDialing = if (held) remember { dialing } else dialing
            PullToHangup(hangup, shownLabel, callId, pull, Modifier.align(Alignment.Bottom), shownDialing)
            ShowButtons(R.string.incall_show_button, pull, Modifier.align(Alignment.Bottom)) { asButton = true }
        }
    } else BigButton(text = label, color = DeclineRed, icon = OgnelissIcons.CallEnd, modifier = arrives, enabled = !ending, onClick = hangup)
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

/** Отбой сдвигом выбран (2.11.13): задаёт InCallActivity из SwitchSetting.SLIDE_TO_HANGUP. */
internal val LocalSlideToHangup = staticCompositionLocalOf { false }
