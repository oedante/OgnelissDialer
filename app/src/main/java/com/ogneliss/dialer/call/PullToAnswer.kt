package com.ogneliss.dialer.call

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.theme.callAccent
import com.ogneliss.dialer.ui.theme.danger
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import android.view.accessibility.AccessibilityManager
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ОТВЕТ НА ВЫЗОВ: ТРУБКУ ТЯНУТ ИЗ КРУГА (1.5.8, обзор интерфейса, У6; с 2.12.4 — круги).
 *
 * ── Зачем ──────────────────────────────────────────────────────────────────
 * Телефон звонит в кармане, его достают — и ладонь касается экрана. С кнопками «Ответить»
 * и «Отклонить» такое касание отвечает на вызов или сбрасывает его. Вытянуть трубку из круга
 * случайно не получается.
 *
 * Включается настройкой «Ответ на вызов» (AnswerMode); по умолчанию — кнопки, как было.
 * Жест и вид — [PullCircle].
 *
 * ── Доступность ────────────────────────────────────────────────────────────
 * С TalkBack экран вызова показывает обычные кнопки (useSlideToAnswer): у него случайных
 * касаний и так нет — нажатие требует двойного касания. Для Switch Access и голоса у каждого
 * круга — своё действие.
 */
@Composable
internal fun PullToAnswer(
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /** Чей это жест (2.12.4, CallManager.idOf): сменился вызов — начатый жест отменён. */
    callId: Long,
    state: PullState,
    modifier: Modifier = Modifier,
    /** «Ответить» слева (2.1.1, Prefs.swapAnswer). */
    swapped: Boolean = false
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SlideHint(
            when {
                !state.armed -> R.string.incall_slide_idle
                state.held == PULL_ANSWER -> R.string.incall_release_answer
                else -> R.string.incall_release_decline
            }
        )
        Spacer(Modifier.height(Space.m))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            val decline: @Composable () -> Unit = {
                PullCircle(
                    state, DECLINE, stringResource(R.string.incall_decline), OgnelissIcons.CallEnd, DeclineRed, callId, onDecline,
                    Modifier.weight(1f)
                )
            }
            val answer: @Composable () -> Unit = {
                PullCircle(
                    state, PULL_ANSWER, stringResource(R.string.incall_answer), OgnelissIcons.Call, CallGreen, callId, onAnswer,
                    Modifier.weight(1f), calls = true
                )
            }
            if (swapped) { answer(); decline() } else { decline(); answer() }
        }
    }
}

private const val PULL_ANSWER = 1
private const val DECLINE = 2

/** Строка над кругом: что делать, а у порога — что случится (2.12.4). Цвет — по фону под ней. */
@Composable
internal fun SlideHint(textRes: Int) = Box(
    // Высота строки — постоянная (2.12.4): «Потяните…» → «Отпустите…» ужимаются по-разному,
    // и круг сдвигался бы под пальцем
    Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() } + Space.s),
    contentAlignment = Alignment.TopCenter
) { FitText(
    stringResource(textRes),
    style = MaterialTheme.typography.bodyMedium.copy(shadow = callTextShadow()),
    // TalkBack прочтёт жест и стороны у самой ручки
    modifier = Modifier.clearAndSetSemantics {},
    // Одной строкой: при шрифте 200 % вторая вытесняла состояние вызова
    minScale = HINT_MIN_SCALE
) }

/** При шрифте 200 % — это обычный размер. */
internal const val HINT_MIN_SCALE = 0.5f

/**
 * ОТВЕТ И СБРОС СВАЙПОМ ВВЕРХ И ВНИЗ (2.8.5, форум: «пользователи просят ответ
 * и сброс вертикальным свайпом»). Круглая ручка посередине: вверх — ответить,
 * вниз — отклонить. Как у сдвига вбок: срабатывает, только если отпустить
 * дальше 70 % пути, на пороге — короткая вибрация, не дотянули — ручка
 * возвращается. Дорожки под ней нет (2.12.4): куда тянуть, говорят стрелки сверху и снизу. Цвет ручки — к зелёному или красному по мере сдвига.
 * С TalkBack — обычные кнопки (useSlideToAnswer); для Switch Access и голоса —
 * два действия у ручки.
 */
@Composable
internal fun VerticalSwipeToAnswer(
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /** Чей это жест — CallManager.idOf (2.12.4). */
    callId: Long = 0L,
    modifier: Modifier = Modifier,
    /** Коснулись и не потянули. */
    onTap: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val drag = remember(callId) { Animatable(0f) }
    // 1 — у порога ответа, -1 — у порога сброса, 0 — между
    var armed by remember(callId) { mutableStateOf(0) }
    var done by remember(callId) { mutableStateOf(false) }
    val rangePx = with(LocalDensity.current) { V_RANGE.toPx() }

    val answerLabel = stringResource(R.string.incall_answer)
    val declineLabel = stringResource(R.string.incall_decline)
    val hint = stringResource(R.string.incall_swipe_vertical_hint)
    // Вверх — отрицательный сдвиг: progress < 0 — к ответу
    val progress = (drag.value / rangePx).coerceIn(-1f, 1f)
    val neutral = PanelColors.key()
    val knobColor = when {
        progress < 0f -> lerp(neutral, CallGreen, -progress)
        progress > 0f -> lerp(neutral, DeclineRed, progress)
        else -> neutral
    }
    // По нынешней заливке, а не по ходу (2.12.4): на полпути белый знак на бледно-зелёном пропадал
    val knobContent = inkOn(knobColor)

    Column(
        modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = hint
                customActions = listOf(
                    CustomAccessibilityAction(answerLabel) { onAnswer(); true },
                    CustomAccessibilityAction(declineLabel) { onDecline(); true }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SwipeEdgeLabel(
            OgnelissIcons.ArrowUpward, if (armed == 1) stringResource(R.string.incall_release_answer) else answerLabel,
            MaterialTheme.colorScheme.callAccent, Modifier.graphicsLayer { alpha = 1f - progress.coerceAtLeast(0f) * (1f - DIMMED) }
        )
        Spacer(Modifier.height(Space.s))
        Box(Modifier.height(V_RANGE * 2 + V_KNOB), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .size(V_KNOB)
                    .clip(CircleShape)
                    .background(knobColor)
                    .pointerInput(callId) { detectTapGestures { onTap() } }
                    .pointerInput(rangePx, callId) {
                        // Положение — здесь, а не по drag.value (2.12.4): snapTo выполнится позже,
                        // и от быстрого взмаха терялась часть пути — как было у сдвига вбок
                        var current = 0f
                        detectVerticalDragGestures(
                            onDragStart = { current = drag.value },
                            onDragEnd = end@{
                                armed = 0
                                if (done) return@end
                                val p = current / rangePx
                                if (abs(p) < TRIGGER) {
                                    scope.launch { drag.animateTo(0f, Motion.settle()) }
                                    return@end
                                }
                                done = true
                                if (p < 0f) onAnswer() else onDecline()
                                scope.launch {
                                    // Вызов всё ещё звонит — дать повторить
                                    delay(RETRY_MS)
                                    done = false
                                    drag.animateTo(0f, Motion.settle())
                                }
                            },
                            onDragCancel = {
                                armed = 0
                                if (!done) scope.launch { drag.animateTo(0f, Motion.settle()) }
                            },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                if (done) return@detectVerticalDragGestures
                                current = (current + dy).coerceIn(-rangePx, rangePx)
                                val next = current
                                scope.launch { drag.snapTo(next) }
                                val p = next / rangePx
                                val now = when {
                                    p <= -TRIGGER -> 1
                                    p >= TRIGGER -> -1
                                    else -> 0
                                }
                                if (now != armed) {
                                    if (now != 0) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    armed = now
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(OgnelissIcons.Call, contentDescription = null, tint = knobContent, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(Space.s))
        SwipeEdgeLabel(
            OgnelissIcons.ArrowDownward, if (armed == -1) stringResource(R.string.incall_release_decline) else declineLabel,
            MaterialTheme.colorScheme.danger, Modifier.graphicsLayer { alpha = 1f + progress.coerceAtMost(0f) * (1f - DIMMED) }
        )
    }
}

/**
 * Подпись края вертикального свайпа: стрелка и действие. В полный цвет сразу
 * (2.11.14): было 60 % с усилением по мере сдвига — в покое подпись едва читалась.
 */
@Composable
private fun SwipeEdgeLabel(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Space.xs))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Доля пути, после которой отпускание срабатывает. */
private const val TRIGGER = 0.7f
/** Путь ручки от середины до порога-края, вверх и вниз. */
private val V_RANGE = 64.dp
/** Ручка вертикального свайпа — как круг кнопки вызова. */
private val V_KNOB = 64.dp

/**
 * Показывать ли сдвиг вместо кнопок: выбран в настройках и не включён
 * TalkBack (разбор — у PullToAnswer).
 */
@Composable
internal fun useSlideToAnswer(slideChosen: Boolean): Boolean {
    val context = LocalContext.current
    val accessibility = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)
    }
    // TalkBack включили, пока телефон звонит, — кнопки появляются сразу
    var touchExploration by remember(accessibility) {
        mutableStateOf(accessibility?.isTouchExplorationEnabled == true)
    }
    DisposableEffect(accessibility) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            touchExploration = enabled
        }
        accessibility?.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility?.removeTouchExplorationStateChangeListener(listener) }
    }
    return slideChosen && !touchExploration
}
