package com.ogneliss.dialer.call

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ВЫСОТА ФОТО «ПО ШИРИНЕ ЭКРАНА» (2.6.0; 2.10.3 — ширина всегда экранная, CallPhotoTop).
 *
 * Телефон 392 dp шириной, строка состояния 30 dp, имя с подписями 150 dp.
 * Верхняя часть экрана (над кнопками) зависит от состояния вызова: при наборе
 * кнопок мало, после ответа — второй ряд, у входящего — ползунок ответа.
 */
class PhotoTopHeightTest {

    private fun height(topArea: Dp) = photoTopHeight(
        screenWidth = 392.dp,
        topArea = topArea,
        statusBar = 30.dp,
        identity = 150.dp,
        gap = 12.dp,
        min = PHOTO_TOP_MIN
    )

    @Test
    fun `набор номера — места много, фото квадратное во всю ширину`() {
        assertEquals(392.dp, height(topArea = 600.dp))
    }

    @Test
    fun `разговор и входящий — места меньше, фото ниже, но во всю ширину`() {
        // 380 + 30 + 24 (уходит под имя) − 150 − 12
        assertEquals(272.dp, height(topArea = 380.dp))
    }

    @Test
    fun `места под фото меньше минимума — фото нет, имя важнее`() {
        assertEquals(0.dp, height(topArea = 200.dp))
    }

    @Test
    fun `до первого измерения фото нет`() {
        assertEquals(0.dp, height(topArea = 0.dp))
    }
}
