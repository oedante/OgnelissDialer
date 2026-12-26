package com.ogneliss.dialer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * ВЫСОТА НИЖНЕЙ ПАНЕЛИ ЭКРАНА — ДЛЯ СООБЩЕНИЯ «ОТМЕНИТЬ» (2.11.14).
 *
 * Поле сообщений одно на всё приложение и стоит в корне (RootScreen), поверх экранов.
 * Было: оно отступало только от кнопок навигации — ложилось на панель разделов, на
 * кнопки карточки и на строку ввода, а с открытой клавиатурой оказывалось под ней:
 * «Отменить» четыре секунды было не достать. Панель сообщает свою высоту сюда,
 * и сообщение встаёт над ней.
 *
 * Панелей может быть две сразу: при переходе новый экран появляется раньше, чем
 * уходит старый, — поэтому считаем по владельцам и берём большую.
 */
@Stable
class BottomPanelInset {
    private val heights = mutableStateMapOf<Any, Int>()

    /** Высота самой высокой панели на экране, px. */
    val px: Int get() = heights.values.maxOrNull() ?: 0

    internal fun report(owner: Any, height: Int) {
        if (heights[owner] != height) heights[owner] = height
    }

    internal fun forget(owner: Any) {
        heights.remove(owner)
    }
}

/** null — вне главного окна (превью, другие активности). */
val LocalBottomPanelInset = staticCompositionLocalOf<BottomPanelInset?> { null }

/** Поставить на нижнюю панель экрана: сообщение «Отменить» встанет над ней. */
@Composable
internal fun Modifier.reportsBottomPanel(): Modifier {
    val inset = LocalBottomPanelInset.current ?: return this
    val owner = remember { Any() }
    DisposableEffect(inset, owner) { onDispose { inset.forget(owner) } }
    return onGloballyPositioned { c ->
        // Панель сбоку (набор лёжа, список рядом с карточкой) сообщению не мешает:
        // оно стоит по центру низа, поднимать его над узкой колонкой незачем
        val wide = c.size.width * 10 >= c.findRootCoordinates().size.width * WIDE_TENTHS
        inset.report(owner, if (wide) c.size.height else 0)
    }
}

/** Панель во всю ширину — от шести десятых окна. */
private const val WIDE_TENTHS = 6
