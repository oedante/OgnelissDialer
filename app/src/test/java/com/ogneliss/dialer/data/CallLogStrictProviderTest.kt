package com.ogneliss.dialer.data

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteQueryBuilder
import android.net.Uri
import android.provider.CallLog
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ЖУРНАЛ БЕЗ РОЛИ ЗВОНИЛКИ (2.12.3). Пока приложение не звонилка по умолчанию,
 * Android проверяет запросы к журналу строго: LIMIT в сортировке и функции
 * в условии отвергаются. Журнал пользователя: «Invalid token LIMIT»,
 * «Invalid token PHONE_NUMBERS_EQUAL» — история в карточке была пустой.
 * Провайдер здесь проверяет запросы настоящим SQLiteQueryBuilder Android —
 * так же, как CallLogProvider.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CallLogStrictProviderTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val repo = CallLogRepository(
        app, SimRepository(app, Dispatchers.Unconfined), Dispatchers.Unconfined, Dispatchers.Unconfined
    )

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALL_LOG)
        Robolectric.buildContentProvider(StrictCallLog::class.java).create(CallLog.AUTHORITY)
        StrictCallLog.add("+79001234567", 1_000L)
        StrictCallLog.add("+79007654321", 2_000L)
        StrictCallLog.add("+79001234567", 3_000L)
    }

    @After
    fun tearDown() = StrictCallLog.close()

    @Test
    fun `без роли журнал читается целиком и страницами`() = runBlocking {
        assertEquals(listOf(3_000L, 2_000L, 1_000L), repo.loadEntries(50, 0).map { it.date })
        assertEquals(listOf(2_000L), repo.loadEntries(1, 1).map { it.date })
        assertTrue(StrictCallLog.rejected.toString(), StrictCallLog.rejected.any { "LIMIT" in it })
    }

    @Test
    fun `без роли история по номеру не пустая и только этого номера`() = runBlocking {
        assertEquals(listOf(3_000L, 1_000L), repo.historyFor("+79001234567", 20).map { it.date })
        assertEquals(listOf(3_000L), repo.historyFor("+79001234567", 1).map { it.date })
        assertTrue(StrictCallLog.rejected.toString(), StrictCallLog.rejected.any { "PHONE_NUMBERS_EQUAL" in it })
    }

    class StrictCallLog : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
            val qb = SQLiteQueryBuilder().apply {
                tables = "calls"
                isStrict = true
                isStrictGrammar = true
                // Без перечня столбцов строгая проверка пропускает любые слова
                projectionMap = COLUMNS.keys.associateWith { it }
            }
            // Адрес calls/filter/<номер>: условие ставит сам провайдер
            uri.pathSegments.getOrNull(2)?.let {
                qb.appendWhere("number = ")
                qb.appendWhereEscapeString(it)
            }
            return try {
                qb.query(db, projection, selection, args, null, null, sort)
            } catch (e: IllegalArgumentException) {
                rejected += e.message.orEmpty()
                throw e
            }
        }

        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0

        companion object {
            private val COLUMNS = mapOf(
                CallLog.Calls._ID to "INTEGER PRIMARY KEY",
                CallLog.Calls.NUMBER to "TEXT",
                CallLog.Calls.CACHED_NAME to "TEXT",
                CallLog.Calls.CACHED_PHOTO_URI to "TEXT",
                CallLog.Calls.TYPE to "INTEGER",
                CallLog.Calls.DATE to "INTEGER",
                CallLog.Calls.DURATION to "INTEGER",
                CallLog.Calls.PHONE_ACCOUNT_ID to "TEXT",
                CallLog.Calls.CACHED_LOOKUP_URI to "TEXT",
                CallLog.Calls.NUMBER_PRESENTATION to "INTEGER",
                CallLog.Calls.POST_DIAL_DIGITS to "TEXT"
            )
            val rejected = mutableListOf<String>()
            private var base: SQLiteDatabase? = null
            private val db: SQLiteDatabase
                get() = base ?: SQLiteDatabase.create(null).also { base = it }.apply {
                    execSQL("CREATE TABLE calls (${COLUMNS.entries.joinToString { "${it.key} ${it.value}" }})")
                }

            fun add(number: String, date: Long) {
                db.insertOrThrow("calls", null, ContentValues().apply {
                    put(CallLog.Calls.NUMBER, number)
                    put(CallLog.Calls.DATE, date)
                    put(CallLog.Calls.TYPE, CallLog.Calls.OUTGOING_TYPE)
                    put(CallLog.Calls.NUMBER_PRESENTATION, CallLog.Calls.PRESENTATION_ALLOWED)
                })
            }

            fun close() {
                base?.close()
                base = null
                rejected.clear()
            }
        }
    }
}
