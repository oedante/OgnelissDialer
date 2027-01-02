package com.ogneliss.dialer.call

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.theme.MalachiteCallTones as Tones
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * ФОН ВЫЗОВА «МАЛАХИТ» (2.12.4, концепция владельца) — облик по умолчанию.
 *
 * Тёмная сине-зелёная глубина, мягкий свет справа сверху и пучок тонких линий под именем.
 * Кто звонит и что нажать — светлое на тёмном; фон молчит: движутся только линии (медленно,
 * на четыре процента ширины) и ореолы вокруг портрета, пока вызов звонит.
 *
 *   входящий  — два ореола дышат в такт звонку (GlassBeat: вибрация 1 с, пауза 1 с);
 *   исходящий — один, тише;
 *   разговор  — без ореолов, через 12 с линии идут реже (10 кадров в секунду);
 *   удержание и завершение — свет приглушён.
 *
 * Лёгкий: кисти и контуры создаются на размер экрана, в кадре — сдвиг и заливка. «Без
 * анимаций», экономия энергии и свёрнутый экран — фон стоит, а ореолы видны неподвижными:
 * что телефон звонит, понятно и так.
 */
@Composable
internal fun MalachiteAmbientBackground(
    mood: AmbientMood,
    modifier: Modifier = Modifier,
    focus: () -> AmbientFocus? = { null },
    /** Начало звонка (uptimeMillis) — от него такт ореолов; null — с появления экрана. */
    beatOrigin: Long? = null,
    /** Середина волны — доля высоты экрана; null — места между подписями и кнопками нет, волны тоже. */
    wave: () -> Float? = { null }
) {
    val light = animateFloatAsState(
        when (mood) {
            AmbientMood.ENDED -> 0.35f
            AmbientMood.HOLDING -> 0.5f
            else -> 1f
        },
        Motion.fadeSlow(), label = "malachiteLight"
    )
    val halo = animateFloatAsState(
        when (mood) {
            AmbientMood.INCOMING -> 1f
            AmbientMood.CONNECTING -> 0.55f
            else -> 0f
        },
        Motion.fadeSlow(), label = "malachiteHalo"
    )
    /*
     * ВОЛНА — ТОЛЬКО НА СВОБОДНОМ МЕСТЕ (2.12.4, проверка макета). Было: всегда на 58,5 % высоты —
     * с двумя рядами кнопок линии шли за кружками, а под длинным именем — за номером.
     */
    val waveAt = remember { Animatable(LINES_Y) }
    val waveLight = remember { Animatable(0f) }
    val waveNow by rememberUpdatedState(wave)
    LaunchedEffect(Unit) {
        snapshotFlow { waveNow() }.collectLatest { at ->
            when {
                at == null -> waveLight.animateTo(0f, Motion.fade())
                // Не видна — появляется сразу на месте; видна — переезжает
                waveLight.value == 0f -> {
                    waveAt.snapTo(at)
                    waveLight.animateTo(1f, Motion.fadeSlow())
                }
                else -> coroutineScope {
                    launch { waveLight.animateTo(1f, Motion.fadeSlow()) }
                    waveAt.animateTo(at, Motion.moveSlow())
                }
            }
        }
    }
    val moodSince = remember(mood) { SystemClock.uptimeMillis() }
    val origin = if (mood == AmbientMood.INCOMING) beatOrigin?.takeIf { it <= moodSince } ?: moodSince else moodSince
    val beat = remember(mood) { GlassBeat.of(mood) }

    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val powerSave = rememberPowerSaveMode()
    val running = Motion.allowed && !powerSave && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    // Время движения копится по кадрам: после паузы линии продолжают, а не прыгают
    val motion = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running, mood) {
        if (!running) return@LaunchedEffect
        var last = -1L
        while (true) {
            withFrameMillis { now ->
                if (last >= 0) motion.floatValue += (now - last).coerceAtMost(MAX_STEP_MS) / 1000f
                last = now
            }
            val calm = mood == AmbientMood.HOLDING ||
                mood == AmbientMood.ACTIVE && SystemClock.uptimeMillis() - moodSince > CALM_AFTER_MS
            delay(if (calm) CALM_PAUSE_MS else PAUSE_MS)
        }
    }

    Spacer(
        modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val page = Brush.linearGradient(
                0f to Tones.pageTop, 0.8f to Tones.pageBottom,
                start = Offset(w * 0.37f, 0f), end = Offset(w * 0.63f, h)
            )
            val glow = Brush.radialGradient(0f to Tones.glow, 1f to Tones.glow.copy(alpha = 0f), center = Offset.Zero, radius = w)
            val side = Brush.radialGradient(0f to Tones.side, 1f to Tones.side.copy(alpha = 0f), center = Offset.Zero, radius = w)
            val lines = waveLines(w, h)
            val lineBrush = Brush.horizontalGradient(
                0f to Tones.line.copy(alpha = 0.25f), 0.4f to Tones.line, 0.75f to Tones.line.copy(alpha = 0.55f), 1f to Tones.line.copy(alpha = 0.1f),
                startX = 0f, endX = w
            )
            val stroke = Stroke(0.8.dp.toPx())
            val breath = Brush.radialGradient(0f to Tones.halo, 1f to Tones.halo.copy(alpha = 0f), center = Offset.Zero, radius = w)
            onDrawBehind {
                val t = motion.floatValue
                val power = light.value
                drawRect(page)
                spot(glow, Offset(w * 0.73f, h * 0.10f), 0.96f, h * 0.55f / w, w, power)
                spot(side, Offset(w * 0.07f, h * 0.22f), 0.60f, 0.9f, w, power)
                // Пучок плывёт вбок и едва заметно «дышит» по высоте; контуры те же
                val middle = h * LINES_Y
                if (waveLight.value > 0f) translate(left = w * LINES_DRIFT * sin(t / 3.1f), top = h * (waveAt.value - LINES_Y)) {
                    scale(1f, 1f + 0.18f * sin(t / 2.3f), pivot = Offset(w / 2f, middle)) {
                        lines.forEachIndexed { i, path ->
                            val k = i / (LINES - 1f)
                            drawPath(path, lineBrush, alpha = power * waveLight.value * (0.34f - 0.26f * k), style = stroke)
                        }
                    }
                }
                val target = focus()
                if (halo.value > 0f && target != null) {
                    val env = if (running) beat?.envelope((SystemClock.uptimeMillis() - origin) / 1000f) ?: 0f else 0f
                    if (target.edge) {
                        val r = target.radius
                        drawCircle(Tones.halo, r * (1.28f + 0.05f * env), target.center, alpha = halo.value * (0.10f + 0.07f * env))
                        drawCircle(Tones.halo, r * (1.62f + 0.09f * env), target.center, alpha = halo.value * (0.06f + 0.05f * env))
                    } else {
                        // Номер без портрета: кругу не за что держаться, и его край резал бы цифры — мягкий свет
                        spot(breath, target.center, 0.62f + 0.05f * env, 0.34f + 0.04f * env, w, halo.value * (0.10f + 0.12f * env))
                    }
                }
            }
        }
    )
}

/** Пятно света: круг ширины экрана, сжатый до эллипса. */
private fun DrawScope.spot(brush: Brush, at: Offset, rx: Float, ry: Float, w: Float, alpha: Float) {
    translate(at.x, at.y) {
        scale(rx, ry, pivot = Offset.Zero) { drawCircle(brush, w, Offset.Zero, alpha = alpha) }
    }
}

/**
 * Пучок линий: одна волна с разной высотой — у общих нулей они сходятся в узлы.
 * Шире экрана на запас сдвига, чтобы край не показался.
 */
private fun waveLines(w: Float, h: Float): List<Path> = List(LINES) { i ->
    val k = i / (LINES - 1f)
    val amp = h * 0.045f
    Path().apply {
        val from = -w * LINES_DRIFT * 1.5f
        val span = w - 2 * from
        for (p in 0..POINTS) {
            val x = from + span * p / POINTS
            val a = x / w * 2f * PI.toFloat()
            val y = h * LINES_Y + amp * ((1f - 1.25f * k) * sin(a * 0.95f + 2.4f) + 0.35f * k * sin(a * 1.7f + 0.6f))
            if (p == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
}

private const val LINES = 12
private const val POINTS = 48
private const val LINES_Y = 0.585f
private const val LINES_DRIFT = 0.04f
/** ~30 кадров в секунду; в спокойном разговоре — около десяти. */
private const val PAUSE_MS = 24L
private const val CALM_PAUSE_MS = 90L
private const val CALM_AFTER_MS = 12_000L
private const val MAX_STEP_MS = 120L
