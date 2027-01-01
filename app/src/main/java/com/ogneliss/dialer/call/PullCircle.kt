package com.ogneliss.dialer.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * ТРУБКА ИЗ КРУГА — ОДНА НА ОТВЕТ, ОТКАЗ И ОТБОЙ (2.12.4, владелец: «пользователям очень не
 * нравились слайдеры, не похожи на другие диалеры. Например, от самсунг»).
 *
 * Было: дорожка во всю ширину, по ней ездит ручка; у ответа два исхода на одной ручке. Такого
 * нет ни у одного знакомого диалера, и жест приходилось разгадывать, пока телефон звонит.
 *
 * Стало, как на Samsung: зелёный круг — ответить, красный — отклонить. Трубку тянут из круга в
 * любую сторону; от круга расходится ореол, и когда палец ушёл достаточно далеко — короткая
 * вибрация и «Отпустите, чтобы ответить». Отпустил раньше или вернул палец — ничего. Случайно
 * так не получается: ладонь в кармане касается, но не тянет.
 *
 * Просто коснулись — круг отзывается и появляется «Показать кнопки»: человек ждал кнопку.
 *
 * Жест принадлежит вызову ([PullState] — на один callId): сменился вызов — начатый жест отменён.
 */
@Stable
internal class PullState {
    /** Круг под пальцем; 0 — никакой. */
    var held by mutableIntStateOf(0)
    /** Отпустить — сработает. */
    var armed by mutableStateOf(false)
    /** Коснулись и не потянули. */
    var tapped by mutableStateOf(false)
    /** Команда ушла, ждём систему. */
    var sent by mutableStateOf(false)
}

@Composable
internal fun rememberPullState(callId: Long): PullState = remember(callId) { PullState() }

@Composable
internal fun PullCircle(
    state: PullState,
    /** Какой это круг для [state]: у ответа и отказа — разные. */
    side: Int,
    label: String,
    icon: ImageVector,
    fill: Color,
    callId: Long,
    onFire: () -> Unit,
    modifier: Modifier = Modifier,
    /** Что написано под кругом, если не [label]: «Отпустите, чтобы завершить» — когда места над кругом нет. */
    caption: String = label,
    /** Зовёт: вызов появился — от круга один раз расходится волна. */
    calls: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fire by rememberUpdatedState(onFire)
    // Насколько палец ушёл (1 — сработает) и куда; читаются только в отрисовке
    val pull = remember(callId) { Animatable(0f) }
    val press = remember(callId) { Animatable(0f) }
    val toward = remember(callId) { PullDirection() }
    val dim = animateFloatAsState(if (state.held != 0 && state.held != side) DIMMED else 1f, Motion.fade(), label = "pullDim")

    fun send() {
        state.sent = true
        fire()
        scope.launch {
            // Вызов на месте — система команду не приняла: дать повторить
            delay(RETRY_MS)
            state.sent = false
        }
    }

    Column(modifier.graphicsLayer { alpha = dim.value }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .then(if (calls) Modifier.callWave(rememberCallWave(callId), fill) else Modifier)
                .drawBehind {
                    val radius = size.minDimension / 2f
                    val out = pull.value.coerceIn(0f, 1f)
                    val halo = HALO_TOUCH.toPx() * press.value + (HALO - HALO_TOUCH).toPx() * out
                    if (halo > 0f) drawCircle(fill.copy(alpha = HALO_ALPHA + HALO_ALPHA * out), radius + halo)
                }
                .size(CIRCLE)
                .clip(CircleShape)
                .background(fill)
                // Switch Access и голос: тянуть нечем — действие называется прямо
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick(label) { if (!state.sent) send(); true }
                }
                .pointerInput(callId) {
                    val reach = REACH.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (state.sent || state.held != 0) return@awaitEachGesture
                        down.consume()
                        state.held = side
                        state.tapped = false
                        scope.launch { press.animateTo(1f, Motion.moveFast()) }
                        var far = 0f
                        var fired = false
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                change.consume()
                                if (!change.pressed) {
                                    fired = state.armed
                                    if (!fired && far < viewConfiguration.touchSlop) state.tapped = true
                                    break
                                }
                                val way = change.position - down.position
                                far = way.getDistance()
                                toward.set(way)
                                val to = far / reach
                                scope.launch { pull.snapTo(to) }
                                val now = far >= reach
                                if (now != state.armed) {
                                    if (now) haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                    state.armed = now
                                }
                            }
                        } finally {
                            // И отпустили, и отняла система, и сменился вызов
                            state.held = 0
                            state.armed = false
                            scope.launch { press.animateTo(0f, Motion.move()) }
                            scope.launch { pull.animateTo(0f, Motion.settle()) }
                        }
                        if (fired) send()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = null, tint = inkOn(fill),
                modifier = Modifier.size(32.dp).graphicsLayer {
                    // Трубка тянется за пальцем, но из круга не уходит
                    val out = pull.value.coerceIn(0f, 1f)
                    translationX = toward.x * ICON_WAY.toPx() * out
                    translationY = toward.y * ICON_WAY.toPx() * out
                }
            )
        }
        FitText(
            caption,
            style = MaterialTheme.typography.titleMedium.copy(shadow = callTextShadow()),
            textAlign = TextAlign.Center, minScale = HINT_MIN_SCALE,
            // Круг уже назвался; при ореоле подпись остаётся на месте
            modifier = Modifier.padding(top = Space.m).clearAndSetSemantics {}
        )
    }
}

/** Куда ушёл палец, единичной длины. Не состояние: вместе с ним меняется ход — он и перерисует. */
private class PullDirection {
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set

    fun set(way: Offset) {
        val length = way.getDistance().coerceAtLeast(1f)
        x = way.x / length
        y = way.y / length
    }
}

/** Знак на заливке любого цвета: белый, пока он виден (3 : 1), иначе чёрный (2.12.4). */
internal fun inkOn(fill: Color): Color = if (1.05f / (fill.luminance() + 0.05f) >= 3f) Color.White else Color.Black

private val CIRCLE = 76.dp
/** Сколько тянуть: дальше, чем сдвигается палец при обычном касании, ближе, чем край экрана. */
internal val REACH = 72.dp
/** Ореол у порога и сразу под пальцем. */
private val HALO = 24.dp
private val HALO_TOUCH = 8.dp
private val ICON_WAY = 12.dp
private const val HALO_ALPHA = 0.16f
internal const val DIMMED = 0.4f
/** Сколько ждать ответа системы на команду, прежде чем дать повторить (2.12.4). */
internal const val RETRY_MS = 3_000L
