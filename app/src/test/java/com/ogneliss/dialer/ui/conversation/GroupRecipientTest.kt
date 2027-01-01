package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.util.PhoneFormatter
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** КОМУ УЙДЁТ ЧЕРНОВИК В ГРУППЕ (2.12.4, GroupRecipient): написанное Анне Борису не достаётся. */
class GroupRecipientTest {

    private val both = setOf(ANNA, BORIS)
    private val region = PhoneFormatter.defaultRegion

    // Страна — одна на процесс, соседние тесты её меняют
    @Before fun setUp() = PhoneFormatter.setDefaultRegion("RU")
    @After fun tearDown() = PhoneFormatter.setDefaultRegion(region)

    private fun resolve(
        pinned: String? = null, current: String? = null, draft: Boolean = false,
        members: Set<String> = both, lastFrom: String? = BORIS
    ) = GroupRecipient.resolve(pinned, current, draft, members, lastFrom, members.firstOrNull())

    @Test
    fun `без черновика — кто прислал последнее, а выбранный остаётся`() {
        assertEquals(BORIS, resolve())
        assertEquals(ANNA, resolve(lastFrom = null))
        assertEquals(ANNA, resolve(current = ANNA))
        assertEquals(ANNA, resolve(pinned = ANNA))
    }

    @Test
    fun `экран создан заново — черновик Анны остаётся Анне, хотя последним писал Борис`() {
        assertEquals(ANNA, resolve(pinned = ANNA, draft = true))
    }

    @Test
    fun `Анну убрали из группы — черновик Борису не переходит`() {
        val left = setOf(BORIS)
        assertNull(resolve(pinned = ANNA, draft = true, members = left))
        assertNull(resolve(current = ANNA, draft = true, members = left))
        // Лента перечиталась ещё раз — решение то же
        assertNull(resolve(pinned = ANNA, current = null, draft = true, members = left))
    }

    @Test
    fun `Анну убрали, а черновика нет — обычный выбор`() {
        assertEquals(BORIS, resolve(pinned = ANNA, current = ANNA, members = setOf(BORIS)))
    }

    @Test
    fun `номер в другой записи — тот же участник`() {
        assertEquals("8 900 111-00-01", resolve(pinned = "8 900 111-00-01", draft = true))
    }

    private companion object {
        const val ANNA = "+79001110001"
        const val BORIS = "+79001110002"
    }
}
