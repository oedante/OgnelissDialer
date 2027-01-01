package com.ogneliss.dialer.call

import com.ogneliss.dialer.data.NotesRepository
import com.ogneliss.dialer.data.SpamMarksRepository
import com.ogneliss.dialer.data.db.NumberNoteEntity
import com.ogneliss.dialer.fake.MemoryNoteDao
import com.ogneliss.dialer.fake.MemorySpamMarkDao
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ЗАМЕТКА НА ЭКРАНЕ ВЫЗОВА НЕ ТЕРЯЕТСЯ САМА (2.12.4).
 *
 * До 2.12.4 выход с экрана вызова всегда сохранял поле. Человек ничего не вводил —
 * а запись из одних меток и подписи удалялась, и любая, если база ответить не успела.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class InCallNoteStateTest {

    private val courier = NumberNoteEntity(NUMBER, "Курьер", tags = "bank", customLabel = "Доставка", updatedAt = 100L)

    private fun TestScope.state(dao: MemoryNoteDao) =
        InCallNoteState(NotesRepository(dao), SpamMarksRepository(MemorySpamMarkDao()), this)

    private fun MemoryNoteDao.assertUntouched(row: NumberNoteEntity) {
        assertEquals(row, rows.value[NUMBER])
        assertEquals("записей", 0, upserts)
        assertEquals("удалений", 0, deletes)
    }

    @Test
    fun `ничего не вводили — заметка и её дата прежние`() = runTest {
        val dao = MemoryNoteDao(courier)
        val state = state(dao)
        state.load(NUMBER)
        advanceUntilIdle()
        assertEquals("Курьер", state.text)
        state.saveNow()
        advanceUntilIdle()
        dao.assertUntouched(courier)
    }

    @Test
    fun `только метки и подпись — запись остаётся`() = runTest {
        val row = courier.copy(note = "")
        val dao = MemoryNoteDao(row)
        val state = state(dao)
        state.load(NUMBER)
        advanceUntilIdle()
        state.saveNow()
        advanceUntilIdle()
        dao.assertUntouched(row)
    }

    @Test
    fun `вызов кончился раньше, чем база ответила, — запись остаётся`() = runTest {
        val dao = MemoryNoteDao(courier).apply { gate = CompletableDeferred() }
        val state = state(dao)
        state.load(NUMBER)
        runCurrent()
        state.saveNow()
        runCurrent()
        dao.gate?.complete(Unit)
        advanceUntilIdle()
        dao.assertUntouched(courier)
    }

    @Test
    fun `база не читается — запись остаётся, даже если человек писал`() = runTest {
        val dao = MemoryNoteDao(courier).apply { readFails = true }
        val state = state(dao)
        state.load(NUMBER)
        advanceUntilIdle()
        state.saveNow()
        state.onTextChange("Новое")
        state.saveNow()
        advanceUntilIdle()
        dao.assertUntouched(courier)
        assertEquals("набранное на экране", "Новое", state.text)

        // База ожила — сохраняются и прежняя запись, и набранное
        dao.readFails = false
        state.saveNow()
        advanceUntilIdle()
        assertEquals("Новое\nКурьер", dao.rows.value[NUMBER]?.note)
    }

    @Test
    fun `писать начали раньше, чем база ответила, — целы и ввод, и прежнее`() = runTest {
        val dao = MemoryNoteDao(courier).apply { gate = CompletableDeferred() }
        val state = state(dao)
        state.load(NUMBER)
        runCurrent()
        state.onTextChange("Код 42")
        dao.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals("Код 42\nКурьер", state.text)
        val saved = dao.rows.value.getValue(NUMBER)
        assertEquals("Код 42\nКурьер", saved.note)
        assertEquals("bank", saved.tags)
        assertEquals("Доставка", saved.customLabel)
    }

    @Test
    fun `изменённый текст сохраняется, метки и подпись — прежние`() = runTest {
        val dao = MemoryNoteDao(courier)
        val state = state(dao)
        state.load(NUMBER)
        advanceUntilIdle()
        // Пока идёт разговор, метки поправили в карточке
        dao.rows.value = mapOf(NUMBER to courier.copy(tags = "work"))
        state.onTextChange("Курьер, привезёт во вторник")
        state.saveNow()
        advanceUntilIdle()
        val saved = dao.rows.value.getValue(NUMBER)
        assertEquals("Курьер, привезёт во вторник", saved.note)
        assertEquals("work", saved.tags)
        assertEquals("Доставка", saved.customLabel)
        assertEquals(1, dao.upserts)
    }

    @Test
    fun `текст стёрли сами — метки остаются, а голая заметка удаляется`() = runTest {
        val dao = MemoryNoteDao(courier)
        val state = state(dao)
        state.load(NUMBER)
        advanceUntilIdle()
        state.onTextChange("")
        advanceUntilIdle()
        assertEquals("", dao.rows.value[NUMBER]?.note)
        assertEquals("bank", dao.rows.value[NUMBER]?.tags)

        val bare = MemoryNoteDao(NumberNoteEntity(NUMBER, "Курьер"))
        val second = state(bare)
        second.load(NUMBER)
        advanceUntilIdle()
        second.onTextChange("")
        advanceUntilIdle()
        assertNull(bare.rows.value[NUMBER])
    }

    @Test
    fun `линии A, B, снова A — ввод в A виден`() = runTest {
        val dao = MemoryNoteDao(courier)
        val first = state(dao)
        first.load(NUMBER)
        advanceUntilIdle()
        first.onTextChange("Курьер, 2-й подъезд")
        first.saveNow()
        val again = state(dao)
        again.load(NUMBER)
        advanceUntilIdle()
        assertEquals("Курьер, 2-й подъезд", again.text)
    }

    private companion object {
        const val NUMBER = "+79001234567"
    }
}
