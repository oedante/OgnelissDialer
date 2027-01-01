package com.ogneliss.dialer.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.data.NotesRepository
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.data.RulesRepository
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.data.SpamMarksRepository
import com.ogneliss.dialer.data.db.AppDatabase
import com.ogneliss.dialer.settings.SpeedDialStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Импорт копии: сначала проверка, запись — целиком или никак (2.12.4, ревью 14, T37–T39). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupImportTest {

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
    private val notes = NotesRepository(db.notes())
    private val rules = RulesRepository(db.rules())
    private val backup = BackupManager(app, notes, SpamMarksRepository(db.spamMarks()), rules, SpeedDialStore(app), db)

    @After
    fun close() = db.close()

    private fun file(text: String): Uri = Uri.fromFile(File.createTempFile("copy", ".json", app.cacheDir).apply { writeText(text) })

    @Test
    fun `не копия — не импорт`() {
        for (text in listOf(
            "{}", "[]", "PK zip", """{"schemaVersion":1}""", """{"notes":[]}""",
            """{"schemaVersion":99,"notes":[]}""", """{"schemaVersion":1,"notes":"x"}"""
        )) assertNull(text, BackupFile.parse(text))
    }

    @Test
    fun `негодные записи пропущены и сосчитаны`() {
        val c = BackupFile.parse(
            """{"schemaVersion":1,
            "notes":[{"e164":"+79001112233","note":"Курьер","tags":["банк","spam"]},{"note":"без номера"},7],
            "rules":[{"pattern":"+7*","kind":"block"},{"pattern":"+7495*","kind":"later"},
                     {"pattern":"900","kind":"block"},{"pattern":"+7800*","kind":"allow","from":540,"to":9999},
                     {"pattern":"+7812*","kind":"allow","sim":"sim2","from":540,"to":600}],
            "speedDial":[{"digit":1,"number":"5"},{"digit":2,"number":"+79001112233"}]}"""
        )!!
        assertEquals(listOf("банк"), c.notes.single().tags)
        assertEquals(SpamMarkType.SPAM, c.marks.single().type)
        assertEquals(listOf("900", "+7812*"), c.rules.map { it.pattern })
        assertEquals(2, c.speedDial.single().digit)
        assertEquals(6, c.skipped)
    }

    @Test
    fun `итог известен до записи, своё остаётся`() = runBlocking {
        notes.save("+79001112233", "Моя", emptyList(), null)
        notes.save("+79005550000", "Другая", emptyList(), null)
        val plan = backup.read(
            file("""{"schemaVersion":1,"notes":[{"e164":"+79001112233","note":"Из копии"},{"e164":"+79007770000","note":"Новая"}]}""")
        )!!
        assertEquals(1, plan.added)
        assertEquals(1, plan.replaced)
        assertEquals("чтение ничего не меняет", "Моя", notes.get("+79001112233")?.note)
        assertTrue(backup.apply(plan))
        assertEquals("Из копии", notes.get("+79001112233")?.note)
        assertEquals("Другая", notes.get("+79005550000")?.note)
    }

    @Test
    fun `сбой посередине не оставляет половину`() = runBlocking {
        // База откажет на правилах — заметки к этому времени уже записаны
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER broken BEFORE INSERT ON number_rules BEGIN SELECT RAISE(ABORT, 'broken'); END"
        )
        val plan = backup.read(
            file("""{"schemaVersion":1,"notes":[{"e164":"+79007770000","note":"Новая"}],"rules":[{"pattern":"+7495*","kind":"block"}]}""")
        )!!
        assertFalse(backup.apply(plan))
        assertNull(notes.get("+79007770000"))
    }

    @Test
    fun `экспорт читается обратно без потерь`() = runBlocking {
        notes.save("+79001112233", "Заметка", listOf("банк"), "Подпись")
        rules.add("+7800*", RuleKind.ALLOW, "Пометка")
        val target = file("")
        assertTrue(backup.export(target))
        val plan = backup.read(target)!!
        assertEquals(0, plan.skipped)
        assertEquals(2, plan.replaced)
        assertEquals("Подпись", plan.content.notes.single().customLabel)
        assertEquals("+7800*", plan.content.rules.single().pattern)
        assertEquals(1, rules.all.first().size)
    }
}
