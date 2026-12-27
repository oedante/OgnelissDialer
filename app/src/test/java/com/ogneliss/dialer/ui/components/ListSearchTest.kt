package com.ogneliss.dialer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ПОИСК В РАЗДЕЛЕ НЕ ЗАСТРЕВАЕТ (2.11.14).
 *
 * «В контактах поиск иногда застревает и не пропадает»: на экран возвращались — а на панели
 * вместо кнопок стояла пустая строка поиска. Пустой поиск больше не восстанавливается.
 */
class ListSearchTest {

    @Test
    fun `вернулись к найденному — поиск на месте`() {
        val search = ListSearch.restored(open = true, query = "ан")
        assertTrue(search.open)
        assertEquals("ан", search.query)
    }

    @Test
    fun `вернулись к пустому поиску — он закрыт`() {
        assertFalse(ListSearch.restored(open = true, query = "").open)
        assertFalse(ListSearch.restored(open = true, query = "  ").open)
    }

    @Test
    fun `закрыли — запрос не остаётся`() {
        val search = ListSearch()
        search.start()
        search.query = "ан"
        search.close()
        assertFalse(search.open)
        assertEquals("", search.query)
    }
}
