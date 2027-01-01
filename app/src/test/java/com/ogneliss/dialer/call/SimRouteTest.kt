package com.ogneliss.dialer.call

import com.ogneliss.dialer.call.SimRouter.Route
import com.ogneliss.dialer.data.SimAccounts
import com.ogneliss.dialer.data.SimAccounts.Account
import com.ogneliss.dialer.data.SimSlot
import org.junit.Assert.assertEquals
import org.junit.Test

/** С какой карты уйдёт звонок (2.12.4, ревью 08, сценарии T17–T22). */
class SimRouteTest {

    private fun sim(slot: Int, sub: Int = slot + 1, name: String? = null) =
        SimSlot(subscriptionId = sub, slotIndex = slot, label = "SIM ${slot + 1}", number = null, systemName = name)

    private val both = listOf(sim(0), sim(1))

    // ── Решение ─────────────────────────────────────────────────────────────

    @Test
    fun `карта для звонков главнее запомненной и правила`() {
        assertEquals(Route.Card(0), SimRouter.decide(listOf(0, 1, 1), both))
        assertEquals(Route.Card(1), SimRouter.decide(listOf(1, 0), both))
    }

    @Test
    fun `выбранной карты нет — вопрос, а не звонок с другой`() {
        val left = listOf(sim(0))
        assertEquals(Route.Ask(left), SimRouter.decide(listOf(1), left))
        // Запасное правило рабочую линию на личную не меняет
        assertEquals(Route.Ask(left), SimRouter.decide(listOf(1, 0), left))
    }

    @Test
    fun `ничего не выбрано или карт не видно — решает система`() {
        assertEquals(Route.System, SimRouter.decide(emptyList(), both))
        assertEquals(Route.System, SimRouter.decide(listOf(1), emptyList()))
    }

    // ── Карта и аккаунт телефонии ───────────────────────────────────────────

    @Test
    fun `аккаунты в другом порядке — по подписке, а не по месту`() {
        assertEquals(mapOf(0 to "1", 1 to "2"), SimAccounts.match(both, listOf(Account("2"), Account("1"))))
        assertEquals(
            mapOf(0 to "a", 1 to "b"),
            SimAccounts.match(both, listOf(Account("b", subId = 2), Account("a", subId = 1)))
        )
    }

    @Test
    fun `старый Android — по номеру карты`() {
        val icc = mapOf(1 to "8970101", 2 to "8970202")
        assertEquals(
            mapOf(0 to "8970101", 1 to "8970202"),
            SimAccounts.match(both, listOf(Account("8970202"), Account("8970101")), icc)
        )
    }

    @Test
    fun `название — только если оно одно`() {
        val named = listOf(sim(0, name = "Работа"), sim(1, name = "Дом"))
        assertEquals(
            mapOf(0 to "y", 1 to "x"),
            SimAccounts.match(named, listOf(Account("x", label = "Дом"), Account("y", label = "Работа")), guess = false)
        )
        val same = listOf(sim(0, name = "MTS"), sim(1, name = "MTS"))
        assertEquals(
            emptyMap<Int, String>(),
            SimAccounts.match(same, listOf(Account("x", label = "MTS"), Account("y", label = "MTS")), guess = false)
        )
    }

    @Test
    fun `карта без голоса чужой аккаунт не получает`() {
        // Две карты, звонить умеет одна, и какая — неизвестно: по месту не угадываем
        assertEquals(emptyMap<Int, String>(), SimAccounts.match(both, listOf(Account("x"))))
        // Известно, что аккаунт — второй карты
        assertEquals(mapOf(1 to "x"), SimAccounts.match(both, listOf(Account("x", subId = 2))))
        // Аккаунт карты, которой в списке уже нет
        assertEquals(emptyMap<Int, String>(), SimAccounts.match(listOf(sim(0)), listOf(Account("x", subId = 2))))
    }

    @Test
    fun `сведений нет, но карт и аккаунтов поровну — по месту, журналу — без метки`() {
        val accounts = listOf(Account("x"), Account("y"))
        assertEquals(mapOf(0 to "x", 1 to "y"), SimAccounts.match(both, accounts))
        assertEquals(emptyMap<Int, String>(), SimAccounts.match(both, accounts, guess = false))
    }
}
