package com.ogneliss.dialer.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * ОБНОВЛЕНИЕ БАЗЫ С ЛЮБОЙ ПРЕЖНЕЙ ВЕРСИИ (2.12.4, ревью 15).
 *
 * Идёт в обычном прогоне, без телефона. База прежней версии собирается из app/schemas и открывается
 * настоящим Room: он выполняет миграции и сам сверяет итог с нынешней схемой.
 *
 * Схем 1–5 и 7 в истории репозитория нет: он начинается с шестой. Первые пять — те же таблицы
 * шестой без добавленных позже (до 6 → 7 миграции прежних таблиц не меняли), седьмая — шестая
 * после своей миграции.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationChainTest {

    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val current = 10

    /** Таблицы, которых ещё не было в версии. */
    private val addedIn = mapOf(
        "sim_preferences" to 2, "blocked_calls" to 3, "contact_cache" to 4, "callback_reminders" to 5, "spam_marks" to 6
    )

    private fun schema(version: Int): JSONObject =
        JSONObject(File("schemas/com.ogneliss.dialer.data.db.AppDatabase/$version.json").readText()).getJSONObject("database")

    private fun create(version: Int, more: (SQLiteDatabase) -> Unit = {}): String {
        val name = "migration-$version.db"
        app.deleteDatabase(name)
        val file = app.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema(if (version < 8) 6 else version).getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                if ((addedIn[table] ?: 1) > version) continue
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = e.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            if (version == 7) db.execSQL("ALTER TABLE contact_cache ADD COLUMN nameAlt TEXT NOT NULL DEFAULT ''")
            db.execSQL("INSERT INTO number_notes (e164, note, tags, customLabel, updatedAt) VALUES ('+79001112233', 'Курьер', 'банк', 'Сосед', 100)")
            if (version < 6) db.execSQL("INSERT INTO number_notes (e164, note, tags, customLabel, updatedAt) VALUES ('+79005550000', '', 'fraud', NULL, 200)")
            db.execSQL("INSERT INTO number_rules (pattern, kind, comment, createdAt) VALUES ('+7800*', 'allow', 'Банк', 300)")
            if (version >= 2) db.execSQL("INSERT INTO sim_preferences (e164, slotIndex, updatedAt) VALUES ('+79001112233', 1, 400)")
            if (version >= 4) {
                val alt = if (version >= 7) ", nameAlt" to ", ''" else "" to ""
                db.execSQL("INSERT INTO contact_cache (id, displayName, photoUri, starred, numbers, e164${alt.first}) VALUES (1, 'Анна', NULL, 1, '8', '+79001112233'${alt.second})")
            }
            more(db)
            db.version = version
        }
        return name
    }

    private fun open(name: String): AppDatabase = Room.databaseBuilder(app, AppDatabase::class.java, name)
        .addMigrations(*AppDatabase.MIGRATIONS).allowMainThreadQueries().build()

    @Test
    fun `данные человека доходят с каждой версии`() = runBlocking {
        assertEquals(current, schema(current).getInt("version"))
        for (from in 1 until current) {
            val db = open(create(from))
            val note = db.notes().get("+79001112233")
            assertEquals("с версии $from", listOf("Курьер", "банк", "Сосед", 100L), note?.run { listOf(this.note, tags, customLabel, updatedAt) })
            val rule = db.rules().observeAll().first().single()
            assertEquals("с версии $from", listOf("+7800*", "allow", "Банк", "both", null), rule.run { listOf(pattern, kind, comment, sim, fromMinute) })
            if (from >= 2) assertEquals("с версии $from", 1, db.simPreferences().get("+79001112233")?.slotIndex)
            if (from >= 4) assertEquals("с версии $from", "Анна", db.contactCache().all().single().displayName)
            // Отметка мошенника до версии 6 лежала в метках заметки
            if (from < 6) {
                assertEquals("с версии $from", "fraud", db.spamMarks().get("+79005550000")?.type)
                assertEquals("с версии $from", null, db.notes().get("+79005550000"))
            }
            db.query("PRAGMA integrity_check", null).use { c -> c.moveToFirst(); assertEquals("ok", c.getString(0)) }
            db.close()
        }
    }

    /** Шесть случаев, на которых 5 → 6 проверялась перед выпуском: текст не теряется, чужие метки остаются. */
    @Test
    fun `отметки спама переезжают из заметок`() = runBlocking {
        val db = open(create(5) { db ->
            fun note(e164: String, note: String, tags: String, label: String?) = db.execSQL(
                "INSERT INTO number_notes (e164, note, tags, customLabel, updatedAt) VALUES (?, ?, ?, ?, 100)",
                arrayOf<Any?>(e164, note, tags, label)
            )
            note("+71", "Замер мебели", "spam", null)
            note("+72", "", "spam", null)
            note("+73", "", "spam,fraud", null)
            note("+74", "Курьер", "банк,fraud", null)
            note("+75", "Просто заметка", "", null)
            note("+76", "", " spam ", "Сосед")
        })
        val cases = (1..6).map { "+7$it" }
        assertEquals(
            listOf("spam", "spam", "fraud", "fraud", null, "spam"), cases.map { db.spamMarks().get(it)?.type }
        )
        // +72 и +73 существовали только ради отметки
        assertEquals(
            listOf("Замер мебели" to "", null, null, "Курьер" to "банк", "Просто заметка" to "", "" to ""),
            cases.map { n -> db.notes().get(n)?.let { it.note to it.tags } }
        )
        db.close()
    }

    @Test
    fun `столбцы и индексы после обновления — как на чистой установке`() {
        val clean = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val expected = shape(clean.openHelper.writableDatabase)
        assertTrue(expected.isNotEmpty())
        for (from in 1 until current) {
            val db = open(create(from))
            assertEquals("с версии $from", expected, shape(db.openHelper.writableDatabase))
            db.close()
        }
        clean.close()
    }

    /** Таблица → столбцы (имя, тип, обязательность, ключ) и индексы. */
    private fun shape(db: SupportSQLiteDatabase): Map<String, Set<String>> {
        fun rows(sql: String) = buildList {
            db.query(sql).use { c -> while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) }
        }
        return rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')")
            .map { it[0]!! }.associateWith { table ->
                rows("PRAGMA table_info(`$table`)").map { "${it[1]} ${it[2]} ${it[3]} ${it[5]}" }.toSet() +
                    rows("PRAGMA index_list(`$table`)").filterNot { it[1]!!.startsWith("sqlite_") }.map { "index ${it[1]}" }
            }
    }
}
