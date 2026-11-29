package com.ogneliss.dialer.data

import com.ogneliss.dialer.data.db.NumberRuleEntity
import com.ogneliss.dialer.fake.MemoryRuleDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * ВРЕМЯ ДЕЙСТВИЯ ПРАВИЛА СПИСКА (2.9.22, RuleTime).
 *
 * Автор: «включение правил по времени суток, например с 7:00 по 18:00». Здесь —
 * что значит «действует в эту минуту» (начало включается, конец — нет; через
 * полночь тоже) и как решает хранилище: правило не своего времени не участвует
 * ни разрешением, ни запретом; время не передано — правило действует.
 */
class RuleTimeTest {

    private fun m(hour: Int, minute: Int = 0) = hour * 60 + minute

    @Test
    fun `с 7 00 до 18 00 — начало включается, конец нет`() {
        val day = RuleTime(m(7), m(18))
        assertTrue(day.contains(m(7)))
        assertTrue(day.contains(m(12, 30)))
        assertTrue(day.contains(m(17, 59)))
        assertFalse(day.contains(m(18)))
        assertFalse(day.contains(m(6, 59)))
        assertFalse(day.contains(m(23)))
    }

    @Test
    fun `с 22 00 до 7 00 — через полночь`() {
        val night = RuleTime(m(22), m(7))
        assertTrue(night.contains(m(22)))
        assertTrue(night.contains(m(23, 59)))
        assertTrue(night.contains(0))
        assertTrue(night.contains(m(6, 59)))
        assertFalse(night.contains(m(7)))
        assertFalse(night.contains(m(12)))
        assertFalse(night.contains(m(21, 59)))
    }

    @Test
    fun `время из базы и копии — неполное, вне суток и круглые сутки значат всегда`() {
        assertEquals(RuleTime(m(7), m(18)), RuleTime.of(m(7), m(18)))
        assertEquals(RuleTime(m(22), m(7)), RuleTime.of(m(22), m(7)))
        assertNull(RuleTime.of(null, null))
        assertNull(RuleTime.of(m(7), null))
        assertNull(RuleTime.of(null, m(18)))
        assertNull(RuleTime.of(-1, m(18)))
        assertNull(RuleTime.of(m(7), 24 * 60))
        assertNull(RuleTime.of(m(9), m(9)))
    }

    @Test
    fun `минута суток — по часам телефона`() {
        val c = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 29, 17, 45, 30)
        }
        assertEquals(m(17, 45), RuleTime.minuteOf(c.timeInMillis))
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        assertEquals(0, RuleTime.minuteOf(c.timeInMillis))
    }

    @Test
    fun `правило без времени — всегда, время не передано — тоже действует`() {
        val always = NumberRule("+79001112233", RuleKind.BLOCK.key)
        assertNull(always.time)
        assertTrue(always.appliesTo(null, m(3)))
        val day = NumberRule("+79001112233", RuleKind.BLOCK.key, time = RuleTime(m(7), m(18)))
        assertTrue(day.appliesTo(null, m(10)))
        assertFalse(day.appliesTo(null, m(20)))
        assertTrue(day.appliesTo(null, null))
    }

    @Test
    fun `карта и время вместе — нужны оба`() {
        val rule = NumberRule("+7910*", RuleKind.BLOCK.key, sim = RuleSim.SIM1, time = RuleTime(m(7), m(18)))
        assertTrue(rule.appliesTo(0, m(10)))
        assertFalse(rule.appliesTo(1, m(10)))
        assertFalse(rule.appliesTo(0, m(20)))
    }

    // ── Решение хранилища ────────────────────────────────────────────────

    @Test
    fun `чёрный список с 7 до 18 — днём блокирует, вечером нет`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+7910*", RuleKind.BLOCK, "рассылки", RuleSim.BOTH, RuleTime(m(7), m(18)))

        assertEquals(RuleKind.BLOCK, repo.decide("+79101234567", slot = 0, minuteOfDay = m(10)))
        assertNull(repo.decide("+79101234567", slot = 0, minuteOfDay = m(20)))
        // Время не передано — правило действует (карточка, «Разблокировать»)
        assertEquals(RuleKind.BLOCK, repo.decide("+79101234567", slot = 0, minuteOfDay = null))
    }

    @Test
    fun `белый список в рабочие часы — сильнее маски только в них`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+7495*", RuleKind.BLOCK, null, RuleSim.BOTH, null)
        repo.add("+74951112233", RuleKind.ALLOW, "офис", RuleSim.BOTH, RuleTime(m(9), m(18)))

        assertEquals(RuleKind.ALLOW, repo.decide("+74951112233", slot = null, minuteOfDay = m(11)))
        assertEquals(RuleKind.BLOCK, repo.decide("+74951112233", slot = null, minuteOfDay = m(19)))
    }

    @Test
    fun `ночное правило — после полуночи тоже`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+79001112233", RuleKind.BLOCK, null, RuleSim.BOTH, RuleTime(m(22), m(7)))

        assertEquals(RuleKind.BLOCK, repo.decide("+79001112233", minuteOfDay = m(2)))
        assertNull(repo.decide("+79001112233", minuteOfDay = m(9)))
    }

    @Test
    fun `время хранится и возвращается моделью, правка заменяет правило`() = runBlocking {
        val dao = MemoryRuleDao()
        val repo = RulesRepository(dao)
        repo.add("+7910*", RuleKind.BLOCK, null, RuleSim.BOTH, RuleTime(m(7), m(18)))
        assertEquals(m(7), dao.rows.value.single().fromMinute)
        assertEquals(m(18), dao.rows.value.single().toMinute)
        assertEquals(RuleTime(m(7), m(18)), repo.all.first().single().time)

        repo.add("+7910*", RuleKind.BLOCK, null, RuleSim.BOTH, null)
        assertEquals(1, dao.rows.value.size)
        assertNull(repo.all.first().single().time)

        // Строка, записанная до 2.9.22 (миграция оставила время пустым), — всегда
        dao.upsert(NumberRuleEntity("+78005553535", RuleKind.BLOCK.key, null, 0))
        assertNull(repo.all.first().first { it.pattern == "+78005553535" }.time)
        assertEquals(RuleKind.BLOCK, repo.decide("+78005553535", minuteOfDay = m(4)))
    }
}
