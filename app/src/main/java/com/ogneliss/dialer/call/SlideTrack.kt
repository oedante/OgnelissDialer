package com.ogneliss.dialer.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Край дорожки: что случится, если дотянуть до него. */
@androidx.compose.runtime.Immutable
internal data class SlideEnd(
    /** Действие словами — для Switch Access и голоса. */
    val label: String,
    /** Знак на краю дорожки. */
    val icon: ImageVector,
    val tint: Color,
    /** Цвет ручки и дорожки по пути к этому краю. */
    val fill: Color,
    /** Знак на ручке по пути к этому краю. */
    val knobIcon: ImageVector
)

/**
 * ДОРОЖКА СДВИГА — ОДНА НА ОТВЕТ И ОТБОЙ (2.12.4, ревью: «Слайдеры ответа, отказа и завершения»).
 *
 * Было: дорожка во весь экран, у ответа и отбоя — своя копия жеста. Подписи стояли внутри и
 * бледнели, пока тянут: как раз когда нужно убедиться, что сторона та. На экране 320 dp слову
 * оставалось 58 dp, а «Отклонить» — 72. Ручка в покое была зелёной — как кнопка «Ответить»,
 * хотя исходов два.
 *
 * Стало: подписи — над дорожкой ([above], ей же — сторона, на которой отпускание сработает),
 * на краях остались знаки. Ручка нейтральная и красится по пути. Длина ограничена [maxTrack]:
 * на широком телефоне большому пальцу не приходится перехватывать.
 *
 * Сработает, только если отпустить дальше 70 % пути; на пороге — короткая вибрация. Ушёл назад,
 * отпустил раньше, жест отняла система — ничего. [callId] сменился — жест отменён (CallManager.idOf).
 */
@Composable
internal fun SlideTrack(
    end: SlideEnd,
    /** Второй край; null — ручка стоит у начала и ходит в одну сторону. */
    start: SlideEnd?,
    maxTrack: Dp,
    callId: Long,
    description: String,
    /** «К концу» — влево: справа налево или «Ответить» слева. */
    mirrored: Boolean,
    /** Стороны поменяли местами настройкой: сдвиг раскладки тут ни при чём. */
    swapped: Boolean,
    /** 1 — дотянули до [end], −1 — до [start]. */
    onFire: (Int) -> Unit,
    modifier: Modifier = Modifier,
    above: @Composable (armed: Int) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val drag = remember(callId) { Animatable(0f) }
    var armed by remember(callId) { mutableStateOf(0) }
    var done by remember(callId) { mutableStateOf(false) }

    Column(
        modifier.widthIn(max = maxTrack).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        above(armed)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(TRACK_HEIGHT)
                // Над живым фоном без панели — тень и ободок (1.6.0)
                .ambientEdge(LocalControlsOnAmbient.current, OgnelissShapeTokens.callScreenButton, MaterialTheme.colorScheme.outlineVariant)
                .clip(OgnelissShapeTokens.callScreenButton)
                .background(PanelColors.key())
        ) {
            val space = maxWidth - KNOB - KNOB_INSET * 2
            val travel = with(LocalDensity.current) { (if (start != null) space / 2 else space).toPx() }.coerceAtLeast(1f)
            val progress = (drag.value / travel).coerceIn(if (start != null) -1f else 0f, 1f)
            val toward = if (progress < 0f && start != null) start else end

            // Дорожка наливается цветом стороны, к которой тянут
            Box(Modifier.matchParentSize().background(toward.fill.copy(alpha = FILL_ALPHA * abs(progress))))

            // Знаки по краям: бледнеет только тот, от которого уходят
            val endSide = if (swapped) Alignment.CenterStart else Alignment.CenterEnd
            val startSide = if (swapped) Alignment.CenterEnd else Alignment.CenterStart
            EndMark(end, progress.coerceAtMost(0f), Modifier.align(endSide))
            if (start != null) EndMark(start, progress.coerceAtLeast(0f), Modifier.align(startSide))

            // В покое — нейтральная, если исходов два; у отбоя исход один — красная сразу
            val idle = if (start != null) MaterialTheme.colorScheme.onSurface else DeclineRed
            val knobColor = lerp(idle, toward.fill, (abs(progress) * 2f).coerceAtMost(1f))
            Box(
                Modifier
                    .align(if (start != null) Alignment.Center else startSide)
                    .padding(horizontal = if (start != null) 0.dp else KNOB_INSET)
                    .offset { IntOffset((if (swapped) -drag.value else drag.value).roundToInt(), 0) }
                    .size(KNOB)
                    .clip(OgnelissShapeTokens.callScreenButton)
                    .background(knobColor)
                    .semantics {
                        contentDescription = description
                        customActions = listOfNotNull(
                            CustomAccessibilityAction(end.label) { done = true; onFire(1); true },
                            start?.let { CustomAccessibilityAction(it.label) { done = true; onFire(-1); true } }
                        )
                    }
                    .pointerInput(travel, mirrored, callId) {
                        // Положение считаем здесь, а не по drag.value: snapTo выполнится позже,
                        // и несколько событий одного кадра сложились бы с устаревшим значением
                        var current = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { current = drag.value },
                            onDragEnd = end@{
                                armed = 0
                                if (done) return@end
                                val p = current / travel
                                if (abs(p) < TRIGGER) {
                                    scope.launch { drag.animateTo(0f, spring()) }
                                    return@end
                                }
                                // Команда — сразу, движение ручки — следом: за его 150 мс линия могла смениться
                                done = true
                                val side = if (p > 0f) 1 else -1
                                onFire(side)
                                scope.launch {
                                    drag.animateTo(side * travel, tween(FINISH_MS))
                                    // Вызов на месте — система команду не приняла: дать повторить
                                    delay(RETRY_MS)
                                    done = false
                                    drag.animateTo(0f, spring())
                                }
                            },
                            onDragCancel = {
                                armed = 0
                                if (!done) scope.launch { drag.animateTo(0f, spring()) }
                            },
                            onHorizontalDrag = move@{ change, delta ->
                                if (done) return@move
                                change.consume()
                                current = (current + if (mirrored) -delta else delta)
                                    .coerceIn(if (start != null) -travel else 0f, travel)
                                val target = current
                                scope.launch { drag.snapTo(target) }
                                val now = when {
                                    target >= TRIGGER * travel -> 1
                                    target <= -TRIGGER * travel -> -1
                                    else -> 0
                                }
                                if (now != armed && now != 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                armed = now
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (start == null || abs(progress) > KNOB_ICON_TURN) toward.knobIcon else OgnelissIcons.Call,
                    contentDescription = null,
                    tint = if (knobColor.luminance() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun EndMark(end: SlideEnd, away: Float, modifier: Modifier) = Icon(
    end.icon, contentDescription = null, tint = end.tint,
    modifier = modifier.padding(horizontal = Space.xl).size(24.dp).graphicsLayer { alpha = 1f - abs(away) }
)

/** Дорожка ответа: до порога 88 dp, на экране 320 dp — 74. */
internal val ANSWER_TRACK = 328.dp
/** Дорожка отбоя: ход один, поэтому короче; до порога 98 dp. */
internal val HANGUP_TRACK = 216.dp

private val TRACK_HEIGHT = 76.dp
private val KNOB = 64.dp
private val KNOB_INSET = 6.dp
/** Доля пути, после которой отпускание срабатывает; общая с вертикальным свайпом. */
internal const val TRIGGER = 0.7f
private const val KNOB_ICON_TURN = 0.15f
private const val FILL_ALPHA = 0.35f
private const val FINISH_MS = 150
/** Сколько ждать ответа системы на команду, прежде чем вернуть ручку (2.12.4). */
internal const val RETRY_MS = 3_000L
