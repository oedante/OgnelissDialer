package com.ogneliss.dialer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.collectLatest

/**
 * ОТТЕНОК НАЖАТОЙ КЛАВИШИ (2.11.14): 1 — нажата, 0 — в покое.
 *
 * Появляется сразу, гаснет плавно — и на самом коротком касании виден целиком: нажатие и
 * отпускание приходят почти вместе, но гаснуть оттенок начинает с полного. Читать — только
 * в отрисовке (drawBehind): клавиша перерисовывается, а не составляется заново на каждом кадре.
 */
@Composable
internal fun rememberPressTint(source: InteractionSource): State<Float> {
    val tint = remember { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collectLatest { interaction ->
            when (interaction) {
                is PressInteraction.Press -> tint.snapTo(1f)
                is PressInteraction.Release, is PressInteraction.Cancel ->
                    tint.animateTo(0f, tween(PRESS_FADE_MS))
            }
        }
    }
    return tint.asState()
}

private const val PRESS_FADE_MS = 220
