package com.ogneliss.dialer.ui.components

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * СКРУГЛЁННЫЕ УГЛЫ ЭКРАНА (2.12.4, ревью 20; автор: «учитывать, что у некоторых телефонов
 * скруглённые края»).
 *
 * Системная навигация обычно сама поднимает нижнюю панель на 24–48 dp, и до дуги она
 * не достаёт. Но полоску жестов можно скрыть (Samsung, Xiaomi), а лёжа кнопки навигации стоят
 * сбоку — тогда снизу отступа нет, и крайние «Журнал» и «Меню» уходили наружным углом
 * за дугу экрана.
 *
 * Радиус не угадываем по модели телефона: с Android 12 его и центр дуги сообщает система,
 * в координатах окна. Угол окна не совпал с углом экрана (половина экрана, свободное окно) —
 * система отвечает «угла нет». Раньше Android 12 спросить нельзя — поля прежние.
 *
 * Все размеры здесь — в пикселях: масштаб интерфейса (UiScale) меняет dp, но не стекло.
 */
internal data class DisplayCorner(
    /** Радиус дуги. */
    val radius: Float,
    /** Центр дуги: сколько до него от ближайшего бокового и от нижнего края окна. */
    val fromSide: Float = radius,
    val fromBottom: Float = radius
) {
    /**
     * На сколько поднять элемент, чтобы его наружный угол встал внутрь дуги.
     * [x], [y] — отступы элемента от бокового и нижнего края окна, [rounding] — его собственное
     * скругление: скруглённый угол помещается там, где прямой уже нет.
     */
    fun lift(x: Float, y: Float, rounding: Float = 0f): Float {
        // Сам элемент круглее экрана — сдвигать нечего: его угол внутри дуги при любых полях
        val q = rounding.coerceIn(0f, radius)
        val dx = fromSide - x - q
        if (dx <= 0f) return 0f
        val room = radius - q
        // По вертикали центр скругления элемента должен быть не дальше room от центра дуги.
        // Сбоку не помещается ни при какой высоте (поля меньше, чем срез) — поднимаем до центра дуги
        val reach = if (dx < room) sqrt(room * room - dx * dx) else 0f
        return max(0f, fromBottom - reach - q - y)
    }

    /** Точка [x], [y] видна: не за дугой. */
    fun shows(x: Float, y: Float): Boolean =
        x >= fromSide || y >= fromBottom || hypot(fromSide - x, fromBottom - y) <= radius + 0.01f
}

/** Нижние углы экрана под окном; null — прямой, чужой или неизвестный. */
internal data class BottomCorners(val left: DisplayCorner? = null, val right: DisplayCorner? = null) {
    companion object {
        val NONE = BottomCorners()

        fun of(view: View): BottomCorners =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) read(view) else NONE

        @RequiresApi(Build.VERSION_CODES.S)
        private fun read(view: View): BottomCorners {
            val insets = view.rootWindowInsets ?: return NONE
            val root = view.rootView
            fun corner(position: Int): DisplayCorner? {
                val c = insets.getRoundedCorner(position)?.takeIf { it.radius > 0 } ?: return null
                val side = if (position == RoundedCorner.POSITION_BOTTOM_LEFT) c.center.x else root.width - c.center.x
                return DisplayCorner(c.radius.toFloat(), side.toFloat(), (root.height - c.center.y).toFloat())
            }
            return BottomCorners(corner(RoundedCorner.POSITION_BOTTOM_LEFT), corner(RoundedCorner.POSITION_BOTTOM_RIGHT))
        }
    }
}

/**
 * Добавка снизу, чтобы нижняя панель не заходила за дугу экрана. [side] и [bottom] — поля
 * панели, [rounding] — её скругление, [cellInset] — отступ крайней ячейки от края панели:
 * проверяются и сама панель, и прямой угол ячейки. Отступы системы учтены: есть навигация
 * или открыта клавиатура — добавка обычно нулевая.
 */
internal fun Modifier.clearOfDisplayCorners(
    side: Dp,
    bottom: Dp,
    rounding: CornerSize,
    cellInset: Dp,
    corners: (View) -> BottomCorners = BottomCorners::of
): Modifier = composed {
    val view = LocalView.current
    val insets = WindowInsets.safeDrawing
    layout { measurable, constraints ->
        // Верхний отступ читаем ради подписки: до первых отступов окна система об углах не знает,
        // а нижний при скрытой навигации так и остаётся нулём — без подписки добавка не пришла бы
        insets.getTop(this)
        val found = corners(view)
        val y = insets.getBottom(this) + bottom.toPx()
        fun need(corner: DisplayCorner?, systemSide: Int): Float {
            if (corner == null) return 0f
            val x = systemSide + side.toPx()
            return max(corner.lift(x, y, rounding.toPx(Size.Zero, this)), corner.lift(x + cellInset.toPx(), y))
        }
        val extra = ceil(
            max(
                need(found.left, insets.getLeft(this, layoutDirection)),
                need(found.right, insets.getRight(this, layoutDirection))
            )
        ).toInt()
        val placeable = measurable.measure(constraints.copy(maxHeight = constraints.maxHeight.let {
            if (constraints.hasBoundedHeight) (it - extra).coerceAtLeast(constraints.minHeight) else it
        }))
        layout(placeable.width, placeable.height + extra) { placeable.place(0, 0) }
    }
}
