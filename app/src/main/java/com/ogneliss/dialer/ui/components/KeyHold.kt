package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput

/** Держат ли клавишу пальцем: отличает касание от нажатия с TalkBack или кнопкой (2.12.4). */
@Stable
internal class KeyHold {
    var byTouch by mutableStateOf(false)
}

/**
 * КЛАВИША НАЖАТА И ОТПУЩЕНА (2.12.4, ревью 09) — для тонов во время разговора.
 *
 * clickable сообщает только о состоявшемся нажатии, когда палец уже поднят, а тон должен
 * звучать, пока клавишу держат. Палец, поехавший прокручивать панель, клавишу не нажимает:
 * первые [SETTLE_MS] ждём, не сдвинулся ли он. Поднят раньше — это короткое нажатие.
 * Увели палец с клавиши, жест прервала система, экран закрылся — «отпущена» придёт всегда.
 */
internal fun Modifier.reportHold(
    hold: KeyHold,
    digit: Char,
    onDown: (Char) -> Unit,
    onUp: (Char) -> Unit
): Modifier = composed {
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    pointerInput(digit) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            hold.byTouch = true
            try {
                val early = withTimeoutOrNull(SETTLE_MS) { awaitEnd(first.id, first.position) }
                when (early) {
                    End.MOVED -> Unit
                    End.LIFTED -> { down(digit); up(digit) }
                    null -> try {
                        down(digit)
                        awaitEnd(first.id, null)
                    } finally {
                        up(digit)
                    }
                }
                // Нажатие самой клавиши разбирается в этом же событии после нас — дождаться его
                if (early == End.LIFTED || early == null) awaitPointerEvent(PointerEventPass.Final)
            } finally {
                hold.byTouch = false
            }
        }
    }
}

private enum class End { LIFTED, MOVED }

/** До отпускания или ухода: [from] задан — сдвиг дальше порога прокрутки, нет — за край клавиши. */
private suspend fun AwaitPointerEventScope.awaitEnd(id: PointerId, from: Offset?): End {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return End.LIFTED
        if (!change.pressed) return End.LIFTED
        val at = change.position
        val moved = if (from != null) (at - from).getDistance() > viewConfiguration.touchSlop
        else at.x < 0f || at.y < 0f || at.x > size.width || at.y > size.height
        if (moved) return End.MOVED
    }
}

private const val SETTLE_MS = 60L
