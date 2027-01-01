package com.ogneliss.dialer.ui

import androidx.compose.runtime.saveable.SaverScope
import com.ogneliss.dialer.util.RussianNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** SMS на планшете (2.12.0): что открыто справа от списка — ключи панели и строки. */
class OpenedSmsTest {

    @get:Rule val russianNumbers = RussianNumbers()

    private val anna = "+79001110001"

    @Test
    fun `обычная переписка — панель и строка по номеру`() {
        val opened = OpenedSms(address = anna)
        assertEquals(smsRowKey(anna), opened.key)
        assertEquals(smsRowKey(anna), opened.rowKey)
        // Тот же номер, записанный иначе, — та же строка списка
        assertEquals(smsRowKey(anna), smsRowKey("8 900 111-00-01"))
    }

    @Test
    fun `пересылка тому же человеку открывает панель заново, строка та же`() {
        val plain = OpenedSms(address = anna)
        val forwarded = OpenedSms(address = anna, body = "Текст", visit = 2)
        assertNotEquals(plain.key, forwarded.key)
        assertEquals(plain.rowKey, forwarded.rowKey)
    }

    @Test
    fun `переписка из ленты группы — отмечена строка группы`() {
        assertEquals(smsGroupRowKey("g1"), OpenedSms(group = "g1").key)
        assertEquals(smsGroupRowKey("g1"), OpenedSms(address = anna, group = "g1").rowKey)
        assertEquals(smsRowKey(anna), OpenedSms(address = anna, group = "g1").key)
    }

    @Test
    fun `поворот сохраняет открытое`() {
        val scope = SaverScope { true }
        for (o in listOf(OpenedSms(address = anna, body = "Текст", messageKey = "s1", visit = 3), OpenedSms(group = "g1"))) {
            val saved = with(OpenedSms.Saver) { scope.save(o) }
            assertEquals(o, OpenedSms.Saver.restore(saved!!))
        }
        assertNull(with(OpenedSms.Saver) { scope.save(null) }?.let { OpenedSms.Saver.restore(it) })
    }
}
