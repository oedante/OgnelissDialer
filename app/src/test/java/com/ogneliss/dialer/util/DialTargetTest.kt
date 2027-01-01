package com.ogneliss.dialer.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Один номер или два (2.12.4, повторная ревью): спутать — позвонить не туда. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DialTargetTest {

    @get:Rule val russianNumbers = RussianNumbers()

    @Test
    fun `одни цифры, разные страны — два номера`() {
        val us = "+1 415 555 2671"
        val uk = "+44 415 555 2671"
        assertFalse(DialTarget.same(us, uk))
        assertEquals(listOf(us, uk), DialTarget.distinct(listOf(us, uk)))
    }

    @Test
    fun `запись одного номера по-разному — один`() {
        assertTrue(DialTarget.same("+7 (495) 123-45-67", "+74951234567"))
        assertTrue(DialTarget.same("8 495 123-45-67", "+7 495 123-45-67"))
        assertEquals(1, DialTarget.distinct(listOf("+74951234567", "8 (495) 123-45-67")).size)
    }

    @Test
    fun `добавочный — часть номера`() {
        assertFalse(DialTarget.same("+74951234567", "+74951234567,12"))
        assertFalse(DialTarget.same("+74951234567,12", "+74951234567,13"))
        assertFalse("пауза и вопрос перед тоном — разное", DialTarget.same("+74951234567,12", "+74951234567;12"))
        assertEquals(3, DialTarget.distinct(listOf("+74951234567", "+74951234567,12", "+74951234567,13", "+74951234567")).size)
    }

    /** Без кода страны подходит к двум — не гадаем, к какому. */
    @Test
    fun `подходит к двум — остаётся отдельно`() {
        assertEquals(3, DialTarget.distinct(listOf("+1 415 555 2671", "+44 415 555 2671", "415 555 2671")).size)
    }

    @Test
    fun `короткие и пустые`() {
        assertFalse(DialTarget.same("112", "+74950000112"))
        assertEquals(listOf("112"), DialTarget.distinct(listOf("112", "", " ", "112")))
    }
}
