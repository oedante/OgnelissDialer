package com.ogneliss.dialer.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * «НАЗАД» ЗА ПАЛЬЦЕМ В СВОИХ ПАНЕЛЯХ (2.9.38, обзор окон Б3).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * С Android 14 жест «Назад» показывает, что закроется, пока палец ещё ведёт:
 * системные экраны и шторки Material уменьшаются за пальцем, и жест можно
 * передумать — отпустить у края. Наши панели — «Меню», карточка справа на
 * планшете и клавиатура набора — закрывались скачком, только когда палец
 * отпущен: видно не было, что именно закроет жест.
 *
 * Стало: пока палец ведёт, панель уменьшается к своему краю (до 90 %, как
 * у Material); отпустил — закрывается, передумал — плавно возвращается.
 * PredictiveBackHandler — из activity-compose, она уже подключена;
 * новой зависимости нет. До Android 14 жест без хода — как раньше:
 * панель закрывается сразу.
 *
 * [enabled] — панель открыта и «Назад» закрывает именно её. Возвращает
 * ход жеста 0…1 для [predictiveBackScale]: чтение — при отрисовке, без
 * перекомпоновки на каждый кадр. Ход сбрасывается, когда панель снова
 * открыта: закрытая доигрывает свой уход с того размера, где отпустили.
 */
@Composable
fun rememberPredictiveBack(enabled: Boolean, onBack: () -> Unit): () -> Float {
    val progress = rememberPredictiveBackProgress()
    PredictiveBackEffect(progress, enabled, onBack)
    return progress.reader
}

/**
 * Ход жеста «Назад» отдельно от обработчика — когда обработчик должен стоять
 * ниже панели, которую уменьшает (карточка справа: «Назад» спрашивает её раньше
 * списка, а рисуется она внутри строки панелей).
 */
@Stable
class PredictiveBackProgress internal constructor() {
    internal val animatable = Animatable(0f)

    /** Чтение хода для [predictiveBackScale]. */
    val reader: () -> Float = { animatable.value }
}

@Composable
fun rememberPredictiveBackProgress(): PredictiveBackProgress = remember { PredictiveBackProgress() }

/** Обработчик «Назад» за пальцем, ход пишется в [progress]. Разбор — у [rememberPredictiveBack]. */
@Composable
fun PredictiveBackEffect(progress: PredictiveBackProgress, enabled: Boolean, onBack: () -> Unit) {
    val anim = progress.animatable
    val scope = rememberCoroutineScope()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(enabled) { if (enabled) anim.snapTo(0f) }
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event -> anim.snapTo(event.progress) }
            currentOnBack()
        } catch (cancelled: CancellationException) {
            // Передумали — панель возвращается на место (корутина жеста уже отменена)
            scope.launch { anim.animateTo(0f, tween(Motion.QUICK_MS)) }
            throw cancelled
        }
    }
}

/** Панель уменьшается за жестом «Назад» к [origin] — своему краю (2.9.38, Б3). */
fun Modifier.predictiveBackScale(progress: () -> Float, origin: TransformOrigin): Modifier = graphicsLayer {
    val scale = 1f - PREDICTIVE_BACK_SHRINK * progress()
    scaleX = scale
    scaleY = scale
    transformOrigin = origin
}

/** Насколько панель уменьшается к концу жеста: до 90 %, как шторки Material. */
private const val PREDICTIVE_BACK_SHRINK = 0.1f
