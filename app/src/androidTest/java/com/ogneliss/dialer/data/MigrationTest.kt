package com.ogneliss.dialer.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ogneliss.dialer.data.db.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ТЕСТЫ МИГРАЦИЙ БАЗЫ ДАННЫХ.
 *
 * ── Зачем это критично ─────────────────────────────────────────────────────
 * В базе лежат данные, которые пользователь создавал руками: заметки
 * к номерам, метки, чёрный и белый списки. Ошибка в миграции означает
 * их безвозвратную потерю при обновлении приложения — и пользователь
 * узнает об этом уже после установки апдейта, когда откатиться нельзя.
 *
 * Ручное тестирование здесь не работает: разработчик обычно ставит
 * приложение поверх чистой установки и миграцию просто не выполняет.
 *
 * ── Как это работает ───────────────────────────────────────────────────────
 * MigrationTestHelper создаёт базу СТАРОЙ версии по экспортированной схеме
 * из app/schemas, наполняет данными, прогоняет миграцию и проверяет,
 * что данные на месте.
 *
 * ⚠️ ТРЕБОВАНИЕ: файлы схем из app/schemas ОБЯЗАТЕЛЬНО коммитить
 * в репозиторий. Они генерируются при сборке (ksp room.schemaLocation)
 * и без них тест не запустится, а Room не сможет проверить миграцию.
 *
 * ── Что здесь, а что в MigrationChainTest (2.12.4) ─────────────────────────
 * Здесь — только версии, чьи схемы сохранены (6, 8, 9, 10): остальных в истории
 * репозитория нет, и тесты 1 → 2, 5 → 6, 6 → 7 и 7 → 8 упали бы на первой строке.
 * Путь с каждой версии 1–9 проверяет MigrationChainTest — в обычном прогоне, без телефона.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private companion object {
        const val TEST_DB = "migration-test.db"
    }

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    /**
     * 8 → 9 (2.2.0): черновики, очередь и избранное SMS — новые пустые
     * таблицы; заметки на месте.
     */
    @Test
    fun таблицыSmsСоздаютсяПустыми() {
        helper.createDatabase(TEST_DB, 8).use { db ->
            db.execSQL(
                "INSERT INTO number_notes (e164, note, tags, customLabel, updatedAt) " +
                    "VALUES ('+79000000001', 'Курьер', '', NULL, 0)"
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 9, true, AppDatabase.MIGRATION_8_9)

        db.query("SELECT note FROM number_notes WHERE e164 = '+79000000001'").use { c ->
            assertTrue("Заметка потерялась", c.moveToFirst())
        }
        db.execSQL("INSERT INTO sms_drafts (address, body, updatedAt) VALUES ('+79000000002', 'Привет', 1)")
        db.execSQL(
            "INSERT INTO sms_scheduled (address, addressKey, body, subId, atMillis, scheduled) " +
                "VALUES ('89000000002', '+79000000002', 'Позже', NULL, 5, 1)"
        )
        db.execSQL(
            "INSERT INTO sms_starred (msgKey, address, body, date, outgoing, starredAt) " +
                "VALUES ('sms:1', '+79000000002', 'Важно', 1, 0, 2)"
        )
        db.query("SELECT COUNT(*) FROM sms_scheduled").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
    }

    /**
     * 9 → 10 (2.9.22): SIM и время у правила списка. Прежние правила — на обе карты
     * («both») и круглые сутки (время пустое), шаблон, вид и пометка на месте.
     */
    @Test
    fun правилаПолучаютОбеSim() {
        helper.createDatabase(TEST_DB, 9).use { db ->
            db.execSQL(
                "INSERT INTO number_rules (pattern, kind, comment, createdAt) " +
                    "VALUES ('+7910*', 'block', 'рассылки', 0)"
            )
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 10, true, AppDatabase.MIGRATION_9_10)

        db.query("SELECT kind, comment, sim, fromMinute, toMinute FROM number_rules WHERE pattern = '+7910*'").use { c ->
            assertTrue("Правило потерялось", c.moveToFirst())
            assertEquals("block", c.getString(0))
            assertEquals("рассылки", c.getString(1))
            assertEquals("both", c.getString(2))
            assertTrue("Время у прежнего правила — пустое", c.isNull(3) && c.isNull(4))
        }
    }

    /** Подряд от самой старой сохранённой схемы до текущей — на SQLite телефона. */
    @Test
    fun миграцииПрименяютсяПоследовательно() {
        helper.createDatabase(TEST_DB, 6).use { db ->
            db.execSQL(
                "INSERT INTO number_notes (e164, note, tags, customLabel, updatedAt) " +
                    "VALUES ('+79000000001', 'Курьер', '', NULL, 0)"
            )
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 10, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT note FROM number_notes WHERE e164 = '+79000000001'").use { c ->
            assertTrue("Заметка потерялась", c.moveToFirst())
            assertEquals("Курьер", c.getString(0))
        }
    }

    /** 10 → 11 (2.12.4): таблицы t9_index нет, имена от оператора на месте. */
    @Test
    fun лишняяКопияКнигиУдаляется() {
        helper.createDatabase(TEST_DB, 10).use { db ->
            db.execSQL("INSERT INTO network_names (e164, name, seenAt) VALUES ('+79000000001', 'Банк', 5)")
        }
        val db = helper.runMigrationsAndValidate(TEST_DB, 11, true, AppDatabase.MIGRATION_10_11)
        db.query("SELECT name FROM network_names").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Банк", c.getString(0))
        }
    }
}
