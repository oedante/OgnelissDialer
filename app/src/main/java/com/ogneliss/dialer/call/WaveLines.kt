package com.ogneliss.dialer.call

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ТОНКИЕ ЛИНИИ ВМЕСТО КОЛЕЦ (2.10.5).
 *
 * Владелец: «в живом фоне мне не нравились расходящиеся волны, они были
 * слишком геометрически ровными. Может откажемся от них или заменим на тонкие
 * линии». Было: мягкая полоса с градиентом поперёк, правильный круг (у прежнего
 * фона — овал, чуть «дышащий»). Стало:
 *
 * • Линия тонкая: 1,6 dp у рождения, к краю экрана — около 0,9 dp.
 * • Контур не циркулем: радиус по кругу колышется тремя гармониками (2, 3 и 5
 *   волн на оборот) со своей фазой у каждой волны; фазы медленно плывут. У
 *   аватара — почти круг (отклонение 1,5 % радиуса: не задевает ободок), а
 *   отойдя, быстро теряет форму — к краю до 8 %, как рябь на воде.
 * • Яркость по кругу неровная: развёрточный градиент — линия ярче с одной
 *   стороны и почти тает с другой; сторона у каждой волны своя и медленно
 *   поворачивается. Глаз не видит замкнутого кольца — видит блик на воде.
 * • За ведущей линией — вторая, тише и тоньше: у рождения они сливаются,
 *   по пути расходятся. Пара читается как гребень волны, а не как обводка.
 *
 * Цвет — фильтром (белый профиль × тон колец), как было у полос. Контур —
 * 72 точки, сглаженные квадратичными кривыми через середины отрезков; на
 * кадр — две-шесть линий, работа на микросекунды.
 */
internal class WaveLines(private val dp: Float) {
    private val path = Path()
    private val radii = FloatArray(WaveShape.POINTS)
    private val xs = FloatArray(WaveShape.POINTS)
    private val ys = FloatArray(WaveShape.POINTS)
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    /** Белый профиль по кругу: яркая сторона → почти ничего напротив → яркая. */
    private val glint = SweepGradient(
        0f, 0f,
        intArrayOf(white(1f), white(0.85f), white(0.35f), white(0.10f), white(0.35f), white(0.85f), white(1f)),
        floatArrayOf(0f, 0.16f, 0.36f, 0.50f, 0.64f, 0.84f, 1f)
    )
    private var filter: PorterDuffColorFilter? = null
    private var tint = 0

    fun tint(argb: Int) {
        if (filter == null || tint != argb) {
            filter = PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN)
            tint = argb
        }
    }

    /**
     * Одна волна: ведущая линия радиусом [radius] и тише за ней. [p] — пройденная
     * доля пути (0…1), [seed] — своя форма у каждой волны, [t] — время движения, с.
     */
    fun wave(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Float, p: Float, seed: Float, t: Float) {
        val path01 = p.coerceIn(0f, 1f)
        val width = LEAD_DP * dp * (1f - WIDTH_LOSS * path01)
        line(canvas, cx, cy, radius, alpha, path01, seed, t, width)
        // Вторая линия: у рождения сливается с первой, по пути отстаёт
        val apart = sqrt(path01)
        val trailAlpha = alpha * TRAIL_ALPHA * apart
        if (trailAlpha >= MIN_ALPHA) {
            line(canvas, cx, cy, radius * (1f - TRAIL_GAP * apart), trailAlpha, path01, seed + TRAIL_SHIFT, t, width * TRAIL_WIDTH)
        }
    }

    private fun line(canvas: Canvas, cx: Float, cy: Float, radius: Float, alpha: Float, p: Float, seed: Float, t: Float, width: Float) {
        val a = alpha.coerceIn(0f, 1f)
        if (a < MIN_ALPHA || radius <= 0f) return
        WaveShape.radii(radius, p, seed, t, radii)
        val n = WaveShape.POINTS
        for (i in 0 until n) {
            xs[i] = cx + radii[i] * WaveShape.COS[i]
            ys[i] = cy + radii[i] * WaveShape.SIN[i]
        }
        // Гладкий замкнутый контур: кривые через середины отрезков, точки — опорные
        path.rewind()
        path.moveTo((xs[n - 1] + xs[0]) / 2f, (ys[n - 1] + ys[0]) / 2f)
        for (i in 0 until n) {
            val j = if (i == n - 1) 0 else i + 1
            path.quadTo(xs[i], ys[i], (xs[i] + xs[j]) / 2f, (ys[i] + ys[j]) / 2f)
        }
        path.close()
        matrix.setRotate(seed * GLINT_SEED_DEG + t * GLINT_TURN_DEG)
        matrix.postTranslate(cx, cy)
        glint.setLocalMatrix(matrix)
        paint.shader = glint
        paint.colorFilter = filter
        paint.strokeWidth = width
        paint.alpha = (a * 255f).roundToInt()
        canvas.drawPath(path, paint)
    }

    private companion object {
        fun white(alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF

        /** Толщина ведущей линии у рождения, dp; к краю — тоньше на 45 %. */
        const val LEAD_DP = 1.6f
        const val WIDTH_LOSS = 0.45f
        /** Вторая линия: тише, тоньше, отстаёт до 6 % радиуса, своя форма. */
        const val TRAIL_ALPHA = 0.45f
        const val TRAIL_WIDTH = 0.7f
        const val TRAIL_GAP = 0.06f
        const val TRAIL_SHIFT = 0.8f
        /** Яркая сторона: своя у каждой волны и поворачивается на 9° в секунду. */
        const val GLINT_SEED_DEG = 97f
        const val GLINT_TURN_DEG = 9f
        const val MIN_ALPHA = 0.004f
    }
}

/**
 * Форма волны — без Android: проверяет WaveShapeTest.
 */
internal object WaveShape {
    /** Точек на контуре. */
    const val POINTS = 72

    /** Шаг между волнами в [seed]: золотой угол, соседние волны не похожи. */
    const val SEED_STEP = 2.39996f

    val COS = FloatArray(POINTS) { cos(2.0 * PI * it / POINTS).toFloat() }
    val SIN = FloatArray(POINTS) { sin(2.0 * PI * it / POINTS).toFloat() }

    /**
     * Отклонение от круга — доля радиуса: у рождения и у края экрана; растёт
     * как √p — форма теряется сразу, как только волна отошла от аватара.
     */
    const val WOBBLE_BIRTH = 0.015f
    const val WOBBLE_EDGE = 0.08f

    /**
     * Радиусы контура по [POINTS] направлениям в [out]: [radius] ± отклонение,
     * которое растёт с путём [p] (как √p). Три гармоники с весами 0,55 / 0,30 / 0,15 —
     * в сумме не больше 1, так что отклонение не выходит за свою долю радиуса.
     */
    fun radii(radius: Float, p: Float, seed: Float, t: Float, out: FloatArray) {
        val k = sqrt(p.coerceIn(0f, 1f))
        val amp = radius * (WOBBLE_BIRTH + (WOBBLE_EDGE - WOBBLE_BIRTH) * k)
        val f2 = seed * 1.0f + t * 0.23f
        val f3 = seed * 1.9f - t * 0.31f
        val f5 = seed * 3.1f + t * 0.47f
        for (i in out.indices) {
            val th = (2.0 * PI * i / out.size).toFloat()
            out[i] = radius + amp * (
                0.55f * sin(2f * th + f2) +
                    0.30f * sin(3f * th + f3) +
                    0.15f * sin(5f * th + f5)
                )
        }
    }
}
