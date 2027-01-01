package com.ogneliss.dialer.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** До чтения книги список стоит в порядке книги (2.12.4, ревью 17). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactCacheOrderTest {

    private fun contact(id: Long, name: String, photo: String? = null) = Contact(
        id = id, lookupKey = "", displayName = name, photoUri = photo, starred = false,
        numbers = listOf(PhoneNumber(value = "$id", label = "", e164 = "$id"))
    )

    @Test
    fun `строчные русские имена и фото порядка не меняют`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java).build()
        val cache = ContactCache(db.contactCache())
        cache.save(listOf(contact(5, "анна"), contact(1, "Борис", "content://1"), contact(3, "Яна"), contact(2, "Zoe")))
        assertEquals(listOf("анна", "Борис", "Яна", "Zoe"), cache.load().map { it.displayName })
        db.close()
    }
}
