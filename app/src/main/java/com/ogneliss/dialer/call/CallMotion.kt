package com.ogneliss.dialer.call

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import android.telecom.Call
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.recede
import kotlin.math.PI
import kotlin.math.sin

/*
 * ДВИЖЕНИЕ ЭКРАНА ВЫЗОВА (2.12.4, просьба владельца: «анимации входящего звонка, исходящего,
 * удержания, сброса»). Скорости — общие (Motion). Каждое движение что-то сообщает:
 *
 *   входящий   — портрет проявляется, от «Ответить» один раз расходится волна: сюда;
 *   исходящий  — в «Соединение…» бегут точки: звоним, ещё не ответили;
 *   ответили   — плашка зеленеет и сжимается до таймера, кнопки разговора раскрываются;
 *   удержание  — портрет отходит и бледнеет, в плашке пауза; сняли — возвращается;
 *   завершение — портрет гаснет, «Вызов завершён», и экран растворяется.
 *
 * Кнопки при этом стоят: двигается то, что вокруг них, и палец не промахнётся. Волна и точки —
 * только рисунок, без пересчёта экрана. Команды уходят сразу и движения не ждут.
 */

/** Портрет: пришёл, на удержании, вызов окончен. */
internal fun Modifier.callPortraitStage(state: Int): Modifier = when (state) {
    Call.STATE_HOLDING, Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> recede(alpha = 0.5f, scale = 0.92f)
    else -> recede(alpha = 1f, scale = 1f, alphaFrom = 0f, scaleFrom = 0.92f)
}

/** Имя — только бледнее и не слишком: его читают и на удержании. */
internal fun Modifier.callNameStage(state: Int): Modifier = when (state) {
    Call.STATE_HOLDING, Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> recede(alpha = 0.75f, scale = 1f)
    else -> recede(alpha = 1f, scale = 1f)
}

/**
 * Один взмах волны — когда вызов появился (2.12.4). Бесконечной она не стала: фон уже пульсирует
 * в такт звонку, и вторая волна рядом только спорила бы с именем.
 */
@Composable
internal fun rememberCallWave(callId: Long): State<Float> {
    val wave = remember(callId) { Animatable(0f) }
    LaunchedEffect(callId) { wave.animateTo(1f, Motion.light()) }
    return wave.asState()
}

/** 0 → 1 раз за [periodMs]; null — движение выключено в Android или телефон бережёт заряд. */
@Composable
internal fun rememberCallCycle(periodMs: Int): State<Float>? {
    if (!Motion.allowed || rememberPowerSaveMode()) return null
    return rememberInfiniteTransition(label = "callCycle").animateFloat(0f, 1f, Motion.cycle(periodMs), label = "callCycle")
}

/** Волна от кнопки или круга: контур уходит наружу и гаснет. Сама кнопка стоит. */
internal fun Modifier.callWave(wave: State<Float>, color: Color): Modifier = drawBehind {
    val p = wave.value
    if (p <= 0f || p >= 1f) return@drawBehind
    val out = WAVE_REACH.toPx() * p
    drawRoundRect(
        color.copy(alpha = WAVE_ALPHA * (1f - p)),
        topLeft = Offset(-out, -out),
        size = Size(size.width + 2 * out, size.height + 2 * out),
        cornerRadius = CornerRadius(size.minDimension / 2f + out),
        style = Stroke(2.dp.toPx())
    )
}

/** Три точки «Соединение…» — на месте многоточия: слово не сдвигается. [baseline] — линия строки. */
internal fun Modifier.callingDots(run: State<Float>, color: Color, baseline: () -> Float): Modifier = drawBehind {
    val step = DOTS_WIDTH.toPx() / 3f
    repeat(3) { i ->
        val lit = sin((run.value - i * 0.18f) * 2f * PI.toFloat()).coerceAtLeast(0f)
        drawCircle(
            color.copy(alpha = 0.35f + 0.65f * lit), radius = 1.5.dp.toPx(),
            center = Offset(size.width - DOTS_WIDTH.toPx() + step * (i + 0.6f), baseline() - 1.5.dp.toPx())
        )
    }
}

internal val DOTS_WIDTH = 18.dp
internal const val DOTS_MS = 1_400
private val WAVE_REACH = 16.dp
private const val WAVE_ALPHA = 0.5f
