package com.ogneliss.dialer.call

import com.ogneliss.dialer.data.NumberingPlan
import com.ogneliss.dialer.data.SimPreferenceRepository
import com.ogneliss.dialer.data.SimRepository
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.settings.NumberFacts
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.SimRules
import com.ogneliss.dialer.util.PhoneFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * С КАКОЙ КАРТЫ ЗВОНИТЬ, КОГДА КАРТУ НЕ ВЫБРАЛИ ЯВНО (2.9.11, «Карта по номеру»).
 *
 * Ogneliss — телефон по умолчанию, поэтому ограничения Android для сторонних
 * «менеджеров SIM» его не касаются: он сам передаёт карту в вызов
 * (EXTRA_PHONE_ACCOUNT_HANDLE) и сам отвечает системе на вопрос «с какой SIM?».
 *
 * Что главнее (сверху вниз):
 *  1. карта, выбранная явно: кнопка «SIM 1/2» на клавиатуре, окно выбора карты,
 *     долгое нажатие, свайп «Позвонить с SIM N» — сюда не доходит;
 *  2. «Карта для звонков и SMS» (2.9.1) — все исходящие с неё, правила не нужны;
 *  3. запомненная для номера карта («Запоминать SIM для номера», DialerViewModel.call) —
 *     выбор человека для этого номера, а маска — для многих;
 *  4. правило «Карты по номеру» ([SimRules.match]): начало номера, регион или оператор
 *     по реестру Россвязи ([NumberingPlan] — тот же, что подписи в журнале);
 *  5. ничего — в приложении вопрос (2.12.4: и у простого касания), из уведомлений, ярлыков и
 *     виджетов решает система.
 *
 * ОДИН РЕШАТЕЛЬ НА ВСЕ ВХОДЫ (2.12.4, ревью 08). Было: 2 и 4 решали здесь, 3 — в DialingPart, а из
 * ярлыка, уведомления и чужого приложения запомненная карта не учитывалась. Карты, которую выбрали,
 * уже нет — звонок молча уходил с другой: с рабочей линии на личную. Стало: [route] знает всё
 * и по свежему списку карт; выбранной нет — [Route.Ask], вопрос человеку. Экстренному карту
 * всегда выбирает система.
 *
 * Где действует: DialingPart (журнал, контакты, карточка, набор, свайп, трубка), CallNumberActivity
 * (уведомления, ярлыки, виджеты), ответ на «с какой SIM?» системы (OgnelissInCallService).
 */
@Singleton
class SimRouter @Inject constructor(
    private val prefs: Prefs,
    /** Регион и оператор номера — для правил с названием («Краснодар*», «МТС»). */
    private val numberingPlan: NumberingPlan,
    private val remembered: SimPreferenceRepository,
    private val sims: SimRepository
) {
    sealed interface Route {
        /** Звонить с этой карты без вопроса. */
        data class Card(val slot: Int) : Route
        /** Выбранной карты нет; [sims] — что есть. */
        data class Ask(val sims: List<SimSlot>) : Route
        /** Ничего не выбрано, или карт система не сообщила. */
        data object System : Route
        data object Emergency : Route
    }

    /*
     * Реестр читается, только если есть правило с названием, и один раз на звонок
     * (SimRules.match). Файл реестра отображён в память и обычно уже открыт.
     */
    private fun facts(number: String): NumberFacts? {
        val entry = numberingPlan.lookup(PhoneFormatter.toE164(number)) ?: return null
        return NumberFacts(
            region = entry.region.takeIf { it.isNotBlank() },
            operator = NumberingPlan.shortOperatorName(entry.operator).takeIf { it.isNotBlank() }
        )
    }

    /**
     * С какой карты звонить на [number]; [slot] ≥ 0 — её выбрали сейчас, остаётся проверить, что она
     * на месте. [voice] — нужна карта с голосовой связью; для SMS годится любая.
     */
    suspend fun route(number: String, slot: Int = -1, voice: Boolean = true): Route {
        if (sims.isEmergency(number)) return Route.Emergency
        val present = if (voice) sims.callableSlots() else sims.freshSlots()
        if (slot >= 0) return decide(listOf(slot), present)
        val list = prefs.simRules.first()
        return decide(
            listOfNotNull(
                prefs.defaultSim.first().takeIf { it >= 0 },
                remembered.slotFor(PhoneFormatter.toE164(number)),
                withContext(Dispatchers.Default) { SimRules.match(number, list) { facts(number) }?.slot }
            ),
            present
        )
    }

    companion object {
        /**
         * [wanted] — слоты от главного к запасному. Главного нет на месте — следующий за него не решает:
         * правило для многих номеров не повод сменить карту, которую человек выбрал.
         */
        internal fun decide(wanted: List<Int>, present: List<SimSlot>): Route {
            val slot = wanted.firstOrNull() ?: return Route.System
            return when {
                present.isEmpty() -> Route.System
                present.any { it.slotIndex == slot } -> Route.Card(slot)
                else -> Route.Ask(present)
            }
        }
    }
}
