package com.ogneliss.dialer.call

import androidx.compose.foundation.layout.Arrangement
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.theme.callAccent
import com.ogneliss.dialer.ui.theme.danger
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import android.view.accessibility.AccessibilityManager
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ОТВЕТ НА ВЫЗОВ СДВИГОМ (1.5.8, обзор интерфейса, У6).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Телефон звонит в кармане, его достают — и ладонь касается экрана.
 * С кнопками «Ответить» и «Отклонить» такое касание отвечает на вызов
 * или сбрасывает его. Сдвиг случайно не получается: нужно провести
 * пальцем почти до края.
 *
 * Включается настройкой «Ответ на вызов» (AnswerMode); по умолчанию —
 * кнопки, как было.
 *
 * ── Как устроено ───────────────────────────────────────────────────────────
 * Дорожка и жест — [SlideTrack], общие с отбоем. Здесь — что написано над ней: подсказка
 * и названия сторон. Дотянули до порога — подсказка говорит, что сработает: «Отпустите,
 * чтобы ответить», вторая сторона бледнеет.
 *
 * ── Справа налево ───────────────────────────────────────────────────────────
 * В раскладке справа налево (арабский, иврит в системе) дорожка
 * зеркальна: «Ответить» слева, и ответ —
 * сдвигом влево, как любой ползунок в такой раскладке. Ручку двигает
 * offset — он сам зеркалит сдвиг, а жест приходит в экранных
 * координатах; поэтому знак жеста в RTL меняется (toward).
 *
 * ── Доступность ────────────────────────────────────────────────────────────
 * С TalkBack экран вызова показывает обычные кнопки (useSlideToAnswer):
 * у него случайных касаний и так нет — нажатие требует двойного касания.
 * Для остальных способов управления (Switch Access, голос) у ручки два
 * действия — «Ответить» и «Отклонить» — и описание жеста.
 */
@Composable
internal fun SlideToAnswer(
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /**
     * Чей это жест (2.12.4, CallManager.idOf). Сменился вызов — начатый жест отменён, ручка
     * посередине: сдвиг, начатый для Бориса, не ответит Анне.
     */
    callId: Long = 0L,
    modifier: Modifier = Modifier,
    /**
     * «Ответить» слева (2.1.1, Prefs.swapAnswer): ответ — сдвигом к другому
     * краю, подписи и цвета по краям — зеркально. Как справа налево, только
     * при обычной раскладке.
     */
    swapped: Boolean = false
) {
    // Сдвиг «к ответу» — вправо, а справа налево — влево (разбор выше). Сторона ответа
    // на экране: «справа налево» и «ответ слева» гасят друг друга
    val mirrored = (LocalLayoutDirection.current == LayoutDirection.Rtl) != swapped
    val answerLabel = stringResource(R.string.incall_answer)
    val declineLabel = stringResource(R.string.incall_decline)

    SlideTrack(
        end = SlideEnd(answerLabel, OgnelissIcons.Call, MaterialTheme.colorScheme.callAccent, CallGreen, OgnelissIcons.Call),
        start = SlideEnd(declineLabel, OgnelissIcons.CallEnd, MaterialTheme.colorScheme.danger, DeclineRed, OgnelissIcons.CallEnd),
        maxTrack = ANSWER_TRACK, callId = callId,
        // Подсказка называет стороны — в зеркальной раскладке они другие
        description = stringResource(if (mirrored) R.string.incall_slide_hint_rtl else R.string.incall_slide_hint),
        mirrored = mirrored, swapped = swapped,
        onFire = { side -> if (side > 0) onAnswer() else onDecline() },
        modifier = modifier
    ) { armed ->
        SlideHint(
            when (armed) {
                1 -> R.string.incall_release_answer
                -1 -> R.string.incall_release_decline
                else -> R.string.incall_slide_idle
            }
        )
        Row(
            Modifier.fillMaxWidth().padding(start = Space.s, end = Space.s, bottom = Space.s),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val answerDim = if (armed < 0) DIMMED else 1f
            val declineDim = if (armed > 0) DIMMED else 1f
            SlideSideLabel(if (swapped) answerLabel else declineLabel, if (swapped) answerDim else declineDim, Modifier.weight(1f, fill = false))
            SlideSideLabel(if (swapped) declineLabel else answerLabel, if (swapped) declineDim else answerDim, Modifier.weight(1f, fill = false))
        }
    }
}

/** Строка над дорожкой: что делать, а у порога — что случится (2.12.4). Цвет — по фону под ней. */
@Composable
internal fun SlideHint(textRes: Int) = FitText(
    stringResource(textRes),
    style = MaterialTheme.typography.bodyMedium.copy(shadow = callTextShadow()),
    // TalkBack прочтёт жест и стороны у самой ручки
    modifier = Modifier.padding(bottom = Space.s).clearAndSetSemantics {},
    // Одной строкой: при шрифте 200 % вторая вытесняла состояние вызова
    minScale = HINT_MIN_SCALE
)

@Composable
private fun SlideSideLabel(text: String, alpha: Float, modifier: Modifier) = FitText(
    text,
    style = MaterialTheme.typography.titleMedium.copy(shadow = callTextShadow()),
    modifier = modifier.graphicsLayer { this.alpha = alpha }.clearAndSetSemantics {},
    minScale = HINT_MIN_SCALE
)

/** При шрифте 200 % — это обычный размер. */
private const val HINT_MIN_SCALE = 0.5f

/** Сторона, от которой ушли. */
private const val DIMMED = 0.4f

/**
 * ОТВЕТ И СБРОС СВАЙПОМ ВВЕРХ И ВНИЗ (2.8.5, форум: «пользователи просят ответ
 * и сброс вертикальным свайпом»). Круглая ручка посередине: вверх — ответить,
 * вниз — отклонить. Как у сдвига вбок: срабатывает, только если отпустить
 * дальше 70 % пути, на пороге — короткая вибрация, не дотянули — ручка
 * возвращается. Цвет ручки — к зелёному или красному по мере сдвига.
 * С TalkBack — обычные кнопки (useSlideToAnswer); для Switch Access и голоса —
 * два действия, как у SlideToAnswer.
 */
@Composable
internal fun VerticalSwipeToAnswer(
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /** Чей это жест — как у [SlideToAnswer] (2.12.4). */
    callId: Long = 0L,
    modifier: Modifier = Modifier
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
    val knobContent = if (abs(progress) > 0.35f) Color.White else MaterialTheme.colorScheme.onSurface

    androidx.compose.foundation.layout.Column(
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
            // Дорожка — куда тянуть
            Box(
                Modifier
                    .width(V_KNOB + 12.dp)
                    .height(V_RANGE * 2 + V_KNOB)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            )
            Box(
                Modifier
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .size(V_KNOB)
                    .clip(CircleShape)
                    .background(knobColor)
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
                                    scope.launch { drag.animateTo(0f, spring()) }
                                    return@end
                                }
                                done = true
                                if (p < 0f) onAnswer() else onDecline()
                                scope.launch {
                                    // Вызов всё ещё звонит — дать повторить
                                    delay(RETRY_MS)
                                    done = false
                                    drag.animateTo(0f, spring())
                                }
                            },
                            onDragCancel = {
                                armed = 0
                                if (!done) scope.launch { drag.animateTo(0f, spring()) }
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

/** Путь ручки от середины до порога-края, вверх и вниз. */
private val V_RANGE = 64.dp
/** Ручка вертикального свайпа — как круг кнопки вызова. */
private val V_KNOB = 64.dp

/**
 * Показывать ли сдвиг вместо кнопок: выбран в настройках и не включён
 * TalkBack (разбор — у SlideToAnswer).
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
