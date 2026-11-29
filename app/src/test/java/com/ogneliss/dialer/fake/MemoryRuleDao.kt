package com.ogneliss.dialer.fake

import com.ogneliss.dialer.data.db.NumberRuleDao
import com.ogneliss.dialer.data.db.NumberRuleEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Таблица правил списков в памяти: Room с REPLACE по шаблону (2.9.22).
 * Нужна тестам решения хранилища — RulesRepository — без базы:
 * RuleSimTest и RuleTimeTest.
 */
class MemoryRuleDao : NumberRuleDao {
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
