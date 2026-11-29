package com.ogneliss.dialer.data

import com.ogneliss.dialer.data.db.NumberRuleDao
import com.ogneliss.dialer.data.db.NumberRuleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SIM У ПРАВИЛА СПИСКА (2.9.22, RuleSim).
 *
 * Автор: «каждое правило (шаблон 8910*, +7910*, *495 или полный номер) белого или
 * чёрного списка может действовать для двух SIM, или только для первой, или только
 * для второй». Здесь — что значит «действует на карту» и как решает хранилище:
 * правило другой карты не участвует ни разрешением, ни запретом; карта неизвестна —
 * правило действует; белый список по-прежнему сильнее чёрного.
 */
class RuleSimTest {

    @Test
    fun `обе SIM — на любую карту и на неизвестную`() {
        assertTrue(RuleSim.BOTH.covers(0))
        assertTrue(RuleSim.BOTH.covers(1))
        assertTrue(RuleSim.BOTH.covers(null))
    }

    @Test
    fun `только SIM 1 — на первую и на неизвестную, не на вторую`() {
        assertTrue(RuleSim.SIM1.covers(0))
        assertFalse(RuleSim.SIM1.covers(1))
        assertTrue(RuleSim.SIM1.covers(null))
    }

    @Test
    fun `только SIM 2 — на вторую и на неизвестную, не на первую`() {
        assertFalse(RuleSim.SIM2.covers(0))
        assertTrue(RuleSim.SIM2.covers(1))
        assertTrue(RuleSim.SIM2.covers(null))
    }

    @Test
    fun `ключ из базы и копии — неизвестный и пустой значат обе SIM`() {
        assertEquals(RuleSim.SIM1, RuleSim.from("sim1"))
        assertEquals(RuleSim.SIM2, RuleSim.from("sim2"))
        assertEquals(RuleSim.BOTH, RuleSim.from("both"))
        assertEquals(RuleSim.BOTH, RuleSim.from(null))
        assertEquals(RuleSim.BOTH, RuleSim.from("sim3"))
        // Ключи хранятся в базе и в резервной копии — менять их нельзя
        assertEquals(listOf("both", "sim1", "sim2"), RuleSim.entries.map { it.key })
    }

    @Test
    fun `правило без SIM — для обеих, как до 2_9_22`() {
        val rule = NumberRule("+79001112233", RuleKind.BLOCK.key)
        assertEquals(RuleSim.BOTH, rule.sim)
        assertTrue(rule.appliesTo(1))
    }

    // ── Решение хранилища ────────────────────────────────────────────────

    /** Таблица правил в памяти: Room с REPLACE по шаблону. */
    private class MemoryRuleDao : NumberRuleDao {
        val rows = MutableStateFlow<List<NumberRuleEntity>>(emptyList())
        override fun observeAll(): Flow<List<NumberRuleEntity>> = rows
        override suspend fun byKind(kind: String) = rows.value.filter { it.kind == kind }
        override suspend fun upsert(entity: NumberRuleEntity) {
            rows.value = rows.value.filterNot { it.pattern == entity.pattern } + entity
        }
        override suspend fun delete(pattern: String) {
            rows.value = rows.value.filterNot { it.pattern == pattern }
        }
    }

    @Test
    fun `чёрный список только для SIM 1 — блокирует вызов SIM 1, не SIM 2`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+7910*", RuleKind.BLOCK, "рассылки", RuleSim.SIM1)

        assertEquals(RuleKind.BLOCK, repo.decide("+79101234567", slot = 0))
        assertNull(repo.decide("+79101234567", slot = 1))
        // Карту не узнать — правило действует: защита не пропадает от недостатка сведений
        assertEquals(RuleKind.BLOCK, repo.decide("+79101234567", slot = null))
    }

    @Test
    fun `белый список только для SIM 2 — сильнее маски, но только на SIM 2`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+7495*", RuleKind.BLOCK, null, RuleSim.BOTH)
        repo.add("+74951112233", RuleKind.ALLOW, "офис", RuleSim.SIM2)

        assertEquals(RuleKind.ALLOW, repo.decide("+74951112233", slot = 1))
        assertEquals(RuleKind.BLOCK, repo.decide("+74951112233", slot = 0))
        assertEquals(RuleKind.BLOCK, repo.decide("+74959998877", slot = 1))
    }

    @Test
    fun `полный номер для SIM 2 — на SIM 1 вызов проходит`() = runBlocking {
        val repo = RulesRepository(MemoryRuleDao())
        repo.add("+79001112233", RuleKind.BLOCK, null, RuleSim.SIM2)

        assertEquals(RuleKind.BLOCK, repo.decide("+79001112233", slot = 1))
        assertNull(repo.decide("+79001112233", slot = 0))
    }

    @Test
    fun `SIM хранится и возвращается моделью, старое правило — обе SIM`() = runBlocking {
        val dao = MemoryRuleDao()
        val repo = RulesRepository(dao)
        repo.add("+7910*", RuleKind.BLOCK, null, RuleSim.SIM1)
        assertEquals("sim1", dao.rows.value.single().sim)
        assertEquals(RuleSim.SIM1, repo.all.first().single().sim)

        // Строка, записанная до 2.9.22 (миграция поставила 'both')
        dao.upsert(NumberRuleEntity("+78005553535", RuleKind.BLOCK.key, null, 0, sim = "both"))
        assertEquals(RuleSim.BOTH, repo.all.first().first { it.pattern == "+78005553535" }.sim)
        assertEquals(RuleKind.BLOCK, repo.decide("+78005553535", slot = 1))
    }

    @Test
    fun `правка SIM у правила заменяет его, а не плодит второе`() = runBlocking {
        val dao = MemoryRuleDao()
        val repo = RulesRepository(dao)
        repo.add("+7910*", RuleKind.BLOCK, null, RuleSim.BOTH)
        repo.add("+7910*", RuleKind.BLOCK, null, RuleSim.SIM2)
        assertEquals(1, dao.rows.value.size)
        assertNull(repo.decide("+79101234567", slot = 0))
    }
}
