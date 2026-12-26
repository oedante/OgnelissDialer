package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/*
 * ЩИПОК — «ЧТО ОСТАЛОСЬ» (2.11.13, переписка владельца с пользователем).
 *
 * Пользователь: «если бы можно было, как в мейле, щипком сделать непрочитанные…
 * можно в принципе и для пропущенных вызовов… жест, чтобы остались непрочитанные
 * сообщения и пропущенные звонки, на которые не перезвонил». Владелец: «Согласен.
 * Сделаем». Жест — как в Ogneliss Mail (_PinchFilter списка писем): свести два
 * пальца над списком — остаётся то, что ждёт ответа; развести — фильтр снят.
 * Журнал — «Ждут ответа» (пропущенные без перезвона), SMS — «Непрочитанные».
 *
 * Касания читаются на первом проходе и не поглощаются: прокрутка, свайпы строк
 * и выбор протягиванием работают, как работали. Сработав, жест ждёт, пока пальцы
 * поднимутся: одно сведение — одно переключение.
 *
 * Пороги — те же, что в Mail: 0,8 и 1,25 от начального расстояния (там «на весь
 * экран» — 0,65 и 1,5 — казалось, что жест не работает). Пальцы ближе 40 dp друг
 * к другу — не щипок, а неловкое касание.
 */

private val MIN_SPAN = 40.dp
private const val PINCH_IN = 0.8f
private const val PINCH_OUT = 1.25f

/**
 * Модификатор щипка над списком. [onPinchIn] и [onPinchOut] возвращают, изменилось ли
 * что-то: да — короткий отзыв вибрацией (фильтр уже стоит — без отзыва, как в Mail).
 */
@Composable
fun rememberPinchFilter(onPinchIn: () -> Boolean, onPinchOut: () -> Boolean): Modifier {
    val pinchIn = rememberUpdatedState(onPinchIn)
    val pinchOut = rememberUpdatedState(onPinchOut)
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        Modifier.pointerInput(Unit) {
            val minSpan = MIN_SPAN.toPx()
            awaitPointerEventScope {
                var start = -1f
                var fired = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    when {
                        // Все пальцы подняты — следующий щипок снова может сработать
                        pressed.isEmpty() -> { start = -1f; fired = false }
                        // Один палец или три — не щипок; отсчёт заново, когда пальцев станет два
                        pressed.size != 2 -> start = -1f
                        else -> {
                            val span = (pressed[0].position - pressed[1].position).getDistance()
                            if (start < 0f) {
                                start = span
                            } else if (!fired && start >= minSpan) {
                                val ratio = span / start
                                val changed = when {
                                    ratio < PINCH_IN -> { fired = true; pinchIn.value() }
                                    ratio > PINCH_OUT -> { fired = true; pinchOut.value() }
                                    else -> false
                                }
                                if (changed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }
                }
            }
        }
    }
}
