package com.ogneliss.dialer.fake

import com.ogneliss.dialer.data.db.NumberNoteDao
import com.ogneliss.dialer.data.db.NumberNoteEntity
import com.ogneliss.dialer.data.db.SpamMarkDao
import com.ogneliss.dialer.data.db.SpamMarkEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Таблица заметок в памяти (2.12.4): считает записи и удаления, чтение можно задержать или сломать. */
class MemoryNoteDao(vararg rows: NumberNoteEntity) : NumberNoteDao {
    val rows = MutableStateFlow(rows.associateBy { it.e164 })
    var upserts = 0
    var deletes = 0
    /** Чтение ждёт, пока не завершат. */
    var gate: CompletableDeferred<Unit>? = null
    var readFails = false

    override fun observeAll(): Flow<List<NumberNoteEntity>> = flowOf(rows.value.values.toList())
    override suspend fun get(e164: String): NumberNoteEntity? {
        gate?.await()
        if (readFails) error("база не ответила")
        return rows.value[e164]
    }
    override suspend fun upsert(entity: NumberNoteEntity) {
        upserts++
        rows.value = rows.value + (entity.e164 to entity)
    }
    override suspend fun delete(e164: String) {
        deletes++
        rows.value = rows.value - e164
    }
    override suspend fun search(q: String) = rows.value.values.filter { q in it.note || q in it.tags }
}

class MemorySpamMarkDao : SpamMarkDao {
    val rows = mutableMapOf<String, SpamMarkEntity>()
    override fun all(): Flow<List<SpamMarkEntity>> = flowOf(rows.values.toList())
    override suspend fun snapshot() = rows.values.toList()
    override suspend fun get(e164: String) = rows[e164]
    override suspend fun upsert(item: SpamMarkEntity) { rows[item.e164] = item }
    override suspend fun delete(e164: String) { rows.remove(e164) }
}
