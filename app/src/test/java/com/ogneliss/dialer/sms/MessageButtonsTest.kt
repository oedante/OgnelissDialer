package com.ogneliss.dialer.sms

import com.ogneliss.dialer.sms.MessageNotifications.Button
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Кнопки уведомления о сообщении (2.10.8): не больше трёх, «Удалить»
 * последней, «Прочитано» — всегда, когда ответить нельзя (отправитель
 * с буквами в адресе).
 */
class MessageButtonsTest {

    @Test fun `обычное SMS — ответить, прочитано, удалить`() =
        assertEquals(
            listOf(Button.REPLY, Button.READ, Button.DELETE),
            MessageNotifications.buttonsFor(hasCode = false, canReply = true)
        )

    @Test fun `код с номера — копировать, ответить, удалить`() =
        assertEquals(
            listOf(Button.COPY, Button.REPLY, Button.DELETE),
            MessageNotifications.buttonsFor(hasCode = true, canReply = true)
        )

    @Test fun `код от буквенного отправителя — прочитано вместо ответа`() =
        assertEquals(
            listOf(Button.COPY, Button.READ, Button.DELETE),
            MessageNotifications.buttonsFor(hasCode = true, canReply = false)
        )

    @Test fun `буквенный отправитель без кода — без ответа`() =
        assertEquals(
            listOf(Button.READ, Button.DELETE),
            MessageNotifications.buttonsFor(hasCode = false, canReply = false)
        )

    @Test fun `во всех случаях не больше трёх и удалить последней`() {
        for (code in listOf(false, true)) for (reply in listOf(false, true)) {
            val buttons = MessageNotifications.buttonsFor(code, reply)
            assertTrue(buttons.size <= 3)
            assertEquals(Button.DELETE, buttons.last())
            // Отметить прочитанным можно всегда: кнопкой или копированием кода
            assertTrue(Button.READ in buttons || Button.COPY in buttons)
        }
    }

    @Test fun `удаление требует разблокировки, а система её не просит — кнопки нет`() =
        assertEquals(
            listOf(Button.REPLY, Button.READ),
            MessageNotifications.buttonsFor(hasCode = false, canReply = true, canDelete = false)
        )
}
