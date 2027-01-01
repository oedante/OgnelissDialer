package com.ogneliss.dialer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

/** Скруглённые углы экрана (2.12.4, ревью 20): числа — из расчёта ревью, 1 px = 1 dp. */
class DisplayCornersTest {

    @Test
    fun `крайняя ячейка без нижнего отступа — подъём как в расчёте ревью`() {
        fun lift(radius: Float) = ceil(DisplayCorner(radius).lift(19.14f, 6.96f)).toInt()
        assertEquals(listOf(0, 0, 3, 7, 12), listOf(0f, 24f, 48f, 56f, 64f).map(::lift))
    }

    @Test
    fun `есть системная навигация — поднимать нечего`() {
        listOf(48f, 56f, 64f).forEach { assertEquals(0f, DisplayCorner(it).lift(19.14f, 6.96f + 24f), 0f) }
    }

    @Test
    fun `скруглённая панель поднимается меньше прямой, и после подъёма угол виден`() {
        val corner = DisplayCorner(64f)
        val square = corner.lift(14f, 8f)
        val round = corner.lift(14f, 8f, rounding = 28f)
        assertTrue("$round < $square", round < square)
        assertTrue(corner.shows(14f, 8f + square))
        // Круглее самого экрана — внутри дуги при любых полях
        assertEquals(0f, corner.lift(0f, 0f, rounding = 80f), 0f)
    }

    @Test
    fun `дуга за краем окна — окно не во весь экран, отсчёт от настоящего центра`() {
        // Окно не доходит до низа экрана на 40: дуга начинается выше лишь на остаток
        assertEquals(0f, DisplayCorner(56f, fromSide = 56f, fromBottom = 16f).lift(19.14f, 6.96f), 0f)
    }
}
