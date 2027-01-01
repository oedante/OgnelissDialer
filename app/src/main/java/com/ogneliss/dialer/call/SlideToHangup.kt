package com.ogneliss.dialer.call

import com.ogneliss.dialer.ui.theme.danger
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
 * Как сдвиг ответа (SlideToAnswer): дорожка во всю ширину высотой с кнопку, красная
 * ручка с трубкой у начала, посередине — «Сдвиньте, чтобы завершить». Дорожка краснеет
 * по мере сдвига, на 70 % пути — короткий отклик вибрацией, отпустили дальше —
 * разговор завершён; не дотянули — ручка пружиной возвращается.
 * Справа налево — зеркально: offset сам зеркалит сдвиг, знак жеста меняется.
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
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drag = remember(callId) { Animatable(0f) }
    var armed by remember(callId) { mutableStateOf(false) }
    var done by remember(callId) { mutableStateOf(false) }
    val label = stringResource(R.string.incall_hangup)
    val hint = stringResource(R.string.incall_slide_hangup_hint)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(TRACK_HEIGHT)
            .ambientEdge(LocalControlsOnAmbient.current, OgnelissShapeTokens.callScreenButton, MaterialTheme.colorScheme.outlineVariant)
            .clip(OgnelissShapeTokens.callScreenButton)
            .background(PanelColors.key())
    ) {
        val knob = TRACK_HEIGHT - KNOB_INSET * 2
        val maxTravel = with(LocalDensity.current) { (maxWidth - knob - KNOB_INSET * 2).toPx() }.coerceAtLeast(1f)
        val progress = (drag.value / maxTravel).coerceIn(0f, 1f)

        Box(Modifier.matchParentSize().background(DeclineRed.copy(alpha = FILL_ALPHA * progress)))
        Text(
            if (target == null) hint else hint + "\n" + target,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.danger,
            maxLines = if (target == null) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(start = knob + Space.l, end = Space.l)
                .graphicsLayer { alpha = 1f - progress }
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = KNOB_INSET)
                .offset { IntOffset(drag.value.roundToInt(), 0) }
                .size(knob)
                .clip(OgnelissShapeTokens.callScreenButton)
                .background(DeclineRed)
                .semantics {
                    contentDescription = if (target == null) hint else "$hint, $target"
                    customActions = listOf(CustomAccessibilityAction(label) { done = true; onHangup(); true })
                }
                .pointerInput(maxTravel, rtl, callId) {
                    // Положение — здесь, а не по drag.value: snapTo выполнится позже (как в SlideToAnswer)
                    var current = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { current = drag.value },
                        onDragEnd = end@{
                            if (done) return@end
                            armed = false
                            if (current / maxTravel < TRIGGER) {
                                scope.launch { drag.animateTo(0f, spring()) }
                                return@end
                            }
                            // Команда — сразу, движение — следом; не сработала — дать повторить (2.12.4)
                            done = true
                            onHangup()
                            scope.launch {
                                drag.animateTo(maxTravel, tween(Q_MS))
                                delay(RETRY_MS)
                                done = false
                                drag.animateTo(0f, spring())
                            }
                        },
                        onDragCancel = {
                            if (!done) scope.launch { drag.animateTo(0f, spring()) }
                            armed = false
                        },
                        onHorizontalDrag = move@{ change, delta ->
                            if (done) return@move
                            change.consume()
                            current = (current + if (rtl) -delta else delta).coerceIn(0f, maxTravel)
                            val target = current
                            scope.launch { drag.snapTo(target) }
                            val nowArmed = target >= TRIGGER * maxTravel
                            if (nowArmed && !armed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            armed = nowArmed
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(OgnelissIcons.CallEnd, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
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
 * [ending] — сеть уже кладёт трубку: кнопка гаснет, второе нажатие ничего не добавит.
 */
@Composable
internal fun HangupControl(callId: Long, target: HangupTarget, ending: Boolean) {
    if (!ending && useSlideToAnswer(LocalSlideToHangup.current)) {
        SlideToHangup(
            onHangup = { CallManager.hangup(callId) }, callId = callId,
            target = target.name
        )
    } else BigButton(
        text = when {
            target.conference -> stringResource(R.string.incall_hangup_conference)
            target.name != null -> stringResource(R.string.incall_hangup_who).format(target.name)
            else -> stringResource(R.string.incall_hangup)
        },
        color = DeclineRed,
        icon = OgnelissIcons.CallEnd,
        enabled = !ending
    ) { CallManager.hangup(callId) }
}

/** Отбой сдвигом выбран (2.11.13): задаёт InCallActivity из SwitchSetting.SLIDE_TO_HANGUP. */
internal val LocalSlideToHangup = staticCompositionLocalOf { false }

/** Высота дорожки — как у дорожки ответа. */
private val TRACK_HEIGHT = FlowUi.primaryActionHeight + 16.dp
private val KNOB_INSET = 6.dp
/** Доля пути, после которой отпускание срабатывает. */
private const val TRIGGER = 0.7f
private const val FILL_ALPHA = 0.35f
private const val Q_MS = 150
