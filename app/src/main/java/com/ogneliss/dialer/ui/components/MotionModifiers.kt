package com.ogneliss.dialer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * ДВИЖЕНИЕ НАЖАТИЯ, УДЕРЖАНИЯ И ПОЯВЛЕНИЯ (2.12.4, разбор — Motion).
 *
 * Меняется только слой: размер и прозрачность уже нарисованного. Строка не составляется и не
 * меряется заново ни на одном кадре, поэтому отклик можно дать и строкам длинного списка.
 */

/**
 * Кнопка под пальцем чуть меньше — рядом с обычной волной Material. Касание короче самого
 * движения доигрывается: иначе от быстрого нажатия не осталось бы ничего.
 */
fun Modifier.pressScale(source: InteractionSource): Modifier =
    this then PressElement(source, PRESSED_BUTTON, holdAfterMs = 0L)

/**
 * Строка под удержанием чуть отходит, пока палец ждёт, — видно, что удержание замечено; потом
 * открываются карточки. Обычное касание и прокрутка её не трогают: отсчёт — с [HOLD_AFTER_MS].
 */
fun Modifier.holdScale(source: InteractionSource): Modifier =
    this then PressElement(source, HELD_ROW, holdAfterMs = HOLD_AFTER_MS)

/** Проявляется при появлении и при каждой смене [key]: «Ответить» → «Завершить», ожидание → список. */
fun Modifier.appearOn(key: Any?, scaleFrom: Float = 1f, atStart: Boolean = true): Modifier =
    this then StageElement(1f, 1f, 0f, scaleFrom, key, atStart)

/** Отходит на второй план и возвращается: удержание вызова, конец разговора. */
fun Modifier.recede(alpha: Float, scale: Float, alphaFrom: Float = alpha, scaleFrom: Float = scale): Modifier =
    this then StageElement(alpha, scale, alphaFrom, scaleFrom, Unit, atStart = true)

private const val PRESSED_BUTTON = 0.95f
private const val HELD_ROW = 0.98f
private const val HOLD_AFTER_MS = 120L

private data class PressElement(
    val source: InteractionSource,
    val pressed: Float,
    val holdAfterMs: Long
) : ModifierNodeElement<PressNode>() {
    override fun create() = PressNode(source, pressed, holdAfterMs)
    override fun update(node: PressNode) = node.follow(source, pressed, holdAfterMs)
    override fun InspectorInfo.inspectableProperties() { name = "pressScale" }
}

private class PressNode(
    private var source: InteractionSource,
    private var pressed: Float,
    private var holdAfterMs: Long
) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var listening: Job? = null

    override fun onAttach() = listen()

    override fun onDetach() {
        listening = null
    }

    fun follow(source: InteractionSource, pressed: Float, holdAfterMs: Long) {
        this.pressed = pressed
        this.holdAfterMs = holdAfterMs
        if (source == this.source) return
        this.source = source
        listen()
    }

    private fun listen() {
        listening?.cancel()
        listening = coroutineScope.launch {
            var down: Job? = null
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        down?.cancel()
                        down = launch {
                            if (holdAfterMs > 0) delay(holdAfterMs)
                            scale.animateTo(pressed, if (holdAfterMs > 0) Motion.moveSlow() else Motion.moveFast())
                        }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val before = down
                        down = launch {
                            // Касание — дождаться низа; удержание — сразу назад
                            if (holdAfterMs > 0) before?.cancel()
                            before?.join()
                            if (scale.value != 1f) scale.animateTo(1f, Motion.move())
                        }
                    }
                }
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                scaleX = scale.value
                scaleY = scale.value
            }
        }
    }
}

private data class StageElement(
    val alpha: Float,
    val scale: Float,
    val alphaFrom: Float,
    val scaleFrom: Float,
    val key: Any?,
    val atStart: Boolean
) : ModifierNodeElement<StageNode>() {
    override fun create() = StageNode(this)
    override fun update(node: StageNode) = node.update(this)
    override fun InspectorInfo.inspectableProperties() { name = "recede" }
}

private class StageNode(private var now: StageElement) : Modifier.Node(), LayoutModifierNode {
    private val alpha = Animatable(if (now.atStart) now.alphaFrom else now.alpha)
    private val scale = Animatable(if (now.atStart) now.scaleFrom else now.scale)

    override fun onAttach() = play(restart = false)

    fun update(next: StageElement) {
        val restart = next.key != now.key
        now = next
        play(restart)
    }

    private fun play(restart: Boolean) {
        val to = now
        coroutineScope.launch {
            if (restart) alpha.snapTo(to.alphaFrom)
            if (alpha.value != to.alpha) alpha.animateTo(to.alpha, Motion.fadeSlow())
        }
        coroutineScope.launch {
            if (restart) scale.snapTo(to.scaleFrom)
            if (scale.value != to.scale) scale.animateTo(to.scale, Motion.move())
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                alpha = this@StageNode.alpha.value.coerceIn(0f, 1f)
                scaleX = scale.value
                scaleY = scale.value
            }
        }
    }
}
