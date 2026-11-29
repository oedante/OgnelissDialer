package com.ogneliss.dialer.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Папки SMS (2.2.0): разбор строки настройки и раскладка переписок. */
class SmsFoldersTest {

    @Test
    fun пустаяСтрока_всеПапкиПоПорядку() {
        assertEquals(SmsFolders.DEFAULT, SmsFolders.parse(null))
        assertEquals(SmsFolders.DEFAULT, SmsFolders.parse(""))
    }

    @Test
    fun порядокИСкрытыеСохраняются() {
        val list = SmsFolders.parse("UNREAD,ALL,-SERVICE")
        assertEquals(SmsFolder.UNREAD, list[0].first)
        assertEquals(SmsFolder.ALL, list[1].first)
        assertEquals(SmsFolder.SERVICE to false, list[2])
        // Не упомянутые — в конце, видимыми
        assertEquals(SmsFolder.entries.size, list.size)
        assertTrue(list.drop(3).all { it.second })
        assertEquals(list, SmsFolders.parse(SmsFolders.encode(list)))
    }

    @Test
    fun всеНельзяСкрыть() {
        assertTrue(SmsFolders.parse("-ALL,PERSONAL").first { it.first == SmsFolder.ALL }.second)
        assertFalse(SmsFolders.encode(listOf(SmsFolder.ALL to false)).startsWith("-"))
    }

    @Test
    fun мусорВСтрокеПропускается() {
        val list = SmsFolders.parse("FOO,,-BAR,PERSONAL,PERSONAL")
        assertEquals(SmsFolder.PERSONAL, list[0].first)
        assertEquals(SmsFolder.entries.size, list.size)
    }

    @Test
    fun сервисы_буквенныеИКороткие() {
        assertTrue(SmsFolders.isService("Sberbank"))
        assertTrue(SmsFolders.isService("900"))
        assertTrue(SmsFolders.isService("4444"))
        assertFalse(SmsFolders.isService("+7 912 345-67-89"))
    }

    @Test
    fun раскладкаПереписок() {
        assertTrue(SmsFolders.matches(SmsFolder.PERSONAL, "+79123456789", hasContact = true, unread = 0))
        assertTrue(SmsFolders.matches(SmsFolder.UNKNOWN, "+79123456789", hasContact = false, unread = 0))
        assertFalse(SmsFolders.matches(SmsFolder.UNKNOWN, "Bank", hasContact = false, unread = 0))
        assertTrue(SmsFolders.matches(SmsFolder.SERVICE, "Bank", hasContact = false, unread = 0))
        assertTrue(SmsFolders.matches(SmsFolder.UNREAD, "Bank", hasContact = false, unread = 2))
        assertFalse(SmsFolders.matches(SmsFolder.STARRED, "Bank", hasContact = false, unread = 2))
    }

    // ── 2.8.5: папка «Заблокированные» ────────────────────────────────────

    private val rules = listOf(
        com.ogneliss.dialer.data.NumberRule("+79001112233", "block"),
        com.ogneliss.dialer.data.NumberRule("+7800*", "block"),
        com.ogneliss.dialer.data.NumberRule("+78005553535", "allow")
    )

    @Test
    fun `заблокированный номер — только в папке Заблокированные`() {
        val blocked = SmsFolders.isBlocked("+79001112233", rules)
        org.junit.Assert.assertTrue(blocked)
        org.junit.Assert.assertTrue(SmsFolders.matches(SmsFolder.BLOCKED, "+79001112233", false, 0, blocked))
        org.junit.Assert.assertFalse(SmsFolders.matches(SmsFolder.ALL, "+79001112233", false, 0, blocked))
        org.junit.Assert.assertFalse(SmsFolders.matches(SmsFolder.UNKNOWN, "+79001112233", false, 0, blocked))
    }

    @Test
    fun `маска блокирует, разрешение важнее маски`() {
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+78001234567", rules))
        org.junit.Assert.assertFalse(SmsFolders.isBlocked("+78005553535", rules))
        org.junit.Assert.assertFalse(SmsFolders.isBlocked("+79005554433", rules))
    }

    @Test
    fun `правило одной SIM — по карте последнего сообщения переписки`() {
        val simRules = listOf(
            com.ogneliss.dialer.data.NumberRule("+7910*", "block", sim = com.ogneliss.dialer.data.RuleSim.SIM1),
            com.ogneliss.dialer.data.NumberRule("+79101112233", "allow", sim = com.ogneliss.dialer.data.RuleSim.SIM2)
        )
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+79104445566", simRules, slot = 0))
        org.junit.Assert.assertFalse(SmsFolders.isBlocked("+79104445566", simRules, slot = 1))
        // Карта неизвестна — правило действует, как и у вызова
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+79104445566", simRules, slot = null))
        // Разрешение только для SIM 2 на SIM 1 не действует
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+79101112233", simRules, slot = 0))
        org.junit.Assert.assertFalse(SmsFolders.isBlocked("+79101112233", simRules, slot = 1))
    }

    @Test
    fun `правило со временем — по времени последнего сообщения переписки`() {
        val timeRules = listOf(
            com.ogneliss.dialer.data.NumberRule(
                "+7910*", "block", time = com.ogneliss.dialer.data.RuleTime(7 * 60, 18 * 60)
            )
        )
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+79104445566", timeRules, minuteOfDay = 10 * 60))
        org.junit.Assert.assertFalse(SmsFolders.isBlocked("+79104445566", timeRules, minuteOfDay = 20 * 60))
        // Время не передано — правило действует
        org.junit.Assert.assertTrue(SmsFolders.isBlocked("+79104445566", timeRules))
    }

    @Test
    fun `сохранённый порядок без новой папки — она добавляется видимой`() {
        val parsed = SmsFolders.parse("ALL,PERSONAL,UNKNOWN,SERVICE,UNREAD,STARRED")
        org.junit.Assert.assertEquals(SmsFolder.BLOCKED to true, parsed.last())
    }
}
