package com.ogneliss.dialer.call

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Волны живого фона — тонкие линии неровного контура (2.10.5).
 * Владелец: прежние волны «слишком геометрически ровные». Разбор — WaveLines.kt.
 */
class WaveShapeTest {

    private fun radii(radius: Float, p: Float, seed: Float, t: Float) =
        FloatArray(WaveShape.POINTS).also { WaveShape.radii(radius, p, seed, t, it) }

    private fun spread(r: FloatArray, radius: Float) = r.maxOf { abs(it - radius) } / radius

    @Test
    fun `у рождения — почти круг, не задевает ободок аватара`() {
        val r = radii(100f, 0f, 1.3f, 4f)
        assertTrue(spread(r, 100f) <= WaveShape.WOBBLE_BIRTH + 1e-4f)
    }

    @Test
    fun `к краю экрана — не круг, но в своих пределах`() {
        for (seed in 0 until 6) {
            val r = radii(500f, 1f, seed * WaveShape.SEED_STEP, 7f)
            val s = spread(r, 500f)
            assertTrue("волна $seed: отклонение $s", s <= WaveShape.WOBBLE_EDGE + 1e-4f)
            assertTrue("волна $seed: почти круг ($s)", s >= WaveShape.WOBBLE_EDGE * 0.4f)
        }
    }

    @Test
    fun `соседние волны — разной формы`() {
        val a = radii(300f, 0.6f, 0f, 2f)
        val b = radii(300f, 0.6f, WaveShape.SEED_STEP, 2f)
        val diff = a.indices.maxOf { abs(a[it] - b[it]) }
        assertTrue("формы совпали: $diff", diff > 300f * 0.01f)
    }

    @Test
    fun `форма плывёт со временем`() {
        val a = radii(300f, 0.6f, 1f, 0f)
        val b = radii(300f, 0.6f, 1f, 3f)
        val diff = a.indices.maxOf { abs(a[it] - b[it]) }
        assertTrue("форма стоит: $diff", diff > 300f * 0.005f)
    }

    @Test
    fun `контур замкнут без ступеньки`() {
        val r = radii(300f, 1f, 2f, 5f)
        // Соседние точки, включая последнюю и первую, — без скачка
        val steps = r.indices.map { abs(r[it] - r[(it + 1) % r.size]) }
        val worst = steps.max()
        val seam = steps.last()
        assertTrue("шов $seam при шаге до $worst", seam <= worst + 1e-3f)
    }
}
