package com.ogneliss.dialer.ui.conversation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Панель смайлов (2.11.6): вставка в место курсора, «Стереть» целым смайлом,
 * недавние и набор разделов. Разбор — EmojiCatalog.kt.
 */
class EmojiEditingTest {

    @Test
    fun `смайл встаёт у курсора, курсор — за ним`() {
        assertEquals(EmojiEditing.Edit("Привет 👋", 9), EmojiEditing.insert("Привет ", 7, 7, "👋"))
        assertEquals(EmojiEditing.Edit("👍до", 2), EmojiEditing.insert("до", 0, 0, "👍"))
    }

    @Test
    fun `смайл заменяет выделение в любом порядке концов`() {
        assertEquals(EmojiEditing.Edit("Да 🙂!", 5), EmojiEditing.insert("Да ok!", 3, 5, "🙂"))
        assertEquals(EmojiEditing.Edit("Да 🙂!", 5), EmojiEditing.insert("Да ok!", 5, 3, "🙂"))
    }

    @Test
    fun `курсор за концом текста не роняет вставку`() {
        assertEquals(EmojiEditing.Edit("ab😀", 4), EmojiEditing.insert("ab", 10, 10, "😀"))
    }

    @Test
    fun `стереть — целый смайл, а не половину`() {
        assertEquals(EmojiEditing.Edit("Ок ", 3), EmojiEditing.deleteBefore("Ок 👍", 5, 5))
        assertEquals(EmojiEditing.Edit("a", 1), EmojiEditing.deleteBefore("a❤️", 3, 3))
        assertEquals(EmojiEditing.Edit("Дa", 2), EmojiEditing.deleteBefore("Дa!", 3, 3))
    }

    @Test
    fun `стереть — выделение целиком, в начале — ничего`() {
        assertEquals(EmojiEditing.Edit("Дом", 1), EmojiEditing.deleteBefore("Д!!ом", 1, 3))
        assertEquals(EmojiEditing.Edit("abc", 0), EmojiEditing.deleteBefore("abc", 0, 0))
    }

    @Test
    fun `недавние — выбранный первым, без повторов, не больше предела`() {
        assertEquals(listOf("😀"), EmojiEditing.pushRecent(emptyList(), "😀"))
        assertEquals(listOf("👍", "😀", "🙂"), EmojiEditing.pushRecent(listOf("😀", "👍", "🙂"), "👍"))
        val full = (1..EmojiCatalog.RECENT_MAX).map { "e$it" }
        val pushed = EmojiEditing.pushRecent(full, "🙂")
        assertEquals(EmojiCatalog.RECENT_MAX, pushed.size)
        assertEquals("🙂", pushed.first())
        assertEquals("e${EmojiCatalog.RECENT_MAX - 1}", pushed.last())
    }

    @Test
    fun `разделы — непустые, без повторов, без пробелов внутри смайла`() {
        EmojiCatalog.Section.entries.forEach { section ->
            val list = EmojiCatalog.of(section)
            assertTrue("$section пуст", list.size >= 50)
            assertEquals("$section: повторы", list.size, list.toSet().size)
            list.forEach { assertTrue("$section: «$it»", it.none { c -> c.isWhitespace() }) }
        }
    }
}
