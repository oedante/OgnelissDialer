package com.ogneliss.dialer.call

import android.telecom.Call
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ВТОРОЙ ВЫЗОВ, УДЕРЖАНИЕ, КОНФЕРЕНЦИЯ (2.4.2) — сценариями, без Telecom.
 *
 * Каждый тест — то, что человек видит и нажимает на экране вызова:
 * второй входящий во время разговора, «Ответить и удержать», «Завершить
 * и ответить», «Добавить вызов», «Переключить», «Объединить», конференция.
 * Линии называются по ролям: «мама» говорит, «работа» звонит и т. п.
 */
@Suppress("DEPRECATION")
class CallLinesTest {

    private val hold = Call.Details.CAPABILITY_HOLD
    private val supportHold = Call.Details.CAPABILITY_SUPPORT_HOLD
    private val mergeConf = Call.Details.CAPABILITY_MERGE_CONFERENCE
    private val swapConf = Call.Details.CAPABILITY_SWAP_CONFERENCE

    private fun active(key: String, caps: Int = hold, with: Set<String> = emptySet()) = Line(key, Call.STATE_ACTIVE, capabilities = caps, conferenceable = with)
    private fun held(key: String, caps: Int = hold, with: Set<String> = emptySet()) = Line(key, Call.STATE_HOLDING, capabilities = caps, conferenceable = with)
    private fun ringing(key: String) = Line(key, Call.STATE_RINGING)
    private fun dialing(key: String) = Line(key, Call.STATE_DIALING)

    // ── Один вызов ─────────────────────────────────────────────────────────

    @Test
    fun `один разговор — он текущий, второй линии и ждущего нет`() {
        val lines = listOf(active("мама"))
        assertEquals("мама", CallLines.primary(lines)?.key)
        assertNull(CallLines.secondary(lines))
        assertNull(CallLines.waiting(lines))
        assertFalse(CallLines.hasIncoming(lines))
    }

    @Test
    fun `удержать можно только при CAPABILITY_HOLD — SUPPORT_HOLD значит «сейчас нельзя»`() {
        assertTrue(CallLines.canHold(listOf(active("мама", caps = hold))))
        assertFalse(CallLines.canHold(listOf(active("мама", caps = supportHold))))
        // Удержанный снять можно всегда, иначе с ним не вернуться
        assertTrue(CallLines.canHold(listOf(held("мама", caps = 0))))
    }

    @Test
    fun `кнопка «Удержать» — удерживает идущий и снимает удержанный`() {
        assertEquals(CallLines.HoldAction.Hold("мама"), CallLines.holdAction(listOf(active("мама"))))
        assertEquals(CallLines.HoldAction.Unhold("мама"), CallLines.holdAction(listOf(held("мама"))))
        assertNull(CallLines.holdAction(emptyList<Line<String>>()))
    }

    @Test
    fun `завершённые и завершающиеся вызовы не считаются`() {
        val lines = listOf(
            Line("старый", Call.STATE_DISCONNECTED),
            Line("уходит", Call.STATE_DISCONNECTING),
            held("мама")
        )
        assertEquals("мама", CallLines.primary(lines)?.key)
        assertEquals(listOf("мама"), CallLines.topLevel(lines).map { it.key })
    }

    @Test
    fun `трубку кладут — вызов ещё на экране, но кнопки уже не его`() {
        val leaving = Line("мама", Call.STATE_DISCONNECTING)
        assertEquals("мама", CallLines.ending(listOf(leaving))?.key)
        assertNull(CallLines.primary(listOf(leaving)))
        // Есть живой — на экране он
        assertNull(CallLines.ending(listOf(leaving, held("работа"))))
        // Участник выходит из конференции — это не конец вызова; завершённый — уже не «завершается»
        assertNull(CallLines.ending(listOf(leaving.copy(hasParent = true))))
        assertNull(CallLines.ending(listOf(Line("мама", Call.STATE_DISCONNECTED))))
    }

    // ── Завершён, а Telecom не снял (2.10.3) ───────────────────────────────

    @Test
    fun `собеседник сбросил, а вызов остался в списке — текущего нет, убрать есть что`() {
        // Экран «Вызов завершён»: «Завершить» должна убрать именно этот вызов
        val lines = listOf(Line("курьер", Call.STATE_DISCONNECTED))
        assertNull(CallLines.primary(lines))
        assertEquals(listOf("курьер"), CallLines.ended(lines))
    }

    @Test
    fun `завершающийся не убирается — сеть ещё кладёт трубку`() {
        val lines = listOf(Line("уходит", Call.STATE_DISCONNECTING), active("мама"))
        assertTrue(CallLines.ended(lines).isEmpty())
    }

    @Test
    fun `из конференции убираются и сама она, и участники — живые остаются`() {
        val lines = listOf(
            Line("конференция", Call.STATE_DISCONNECTED, conference = true),
            Line("мама", Call.STATE_DISCONNECTED, hasParent = true),
            Line("работа", Call.STATE_DISCONNECTED, hasParent = true),
            ringing("курьер")
        )
        assertEquals(listOf("конференция", "мама", "работа"), CallLines.ended(lines))
        assertEquals("курьер", CallLines.primary(lines)?.key)
    }

    // ── Второй входящий во время разговора ─────────────────────────────────

    @Test
    fun `второй входящий — ждёт ответа, текущим остаётся разговор`() {
        val lines = listOf(active("мама"), ringing("работа"))
        assertEquals("мама", CallLines.primary(lines)?.key)
        assertEquals("работа", CallLines.waiting(lines)?.key)
        assertTrue(CallLines.hasIncoming(lines))
    }

    @Test
    fun `«Завершить и ответить» — сначала завершить текущий, ответить после`() {
        val lines = listOf(active("мама"), ringing("работа"))
        assertEquals(CallLines.EndAndAnswer.ReleaseFirst("мама", "работа"), CallLines.endAndAnswer(lines))
    }

    @Test
    fun `ответ после завершения — только когда завершился тот самый и второй ещё звонит`() {
        val pending = "мама" to "работа"
        assertTrue(CallLines.answerAfterRelease(pending, "мама", Call.STATE_RINGING))
        // Завершился другой вызов — не наш случай
        assertFalse(CallLines.answerAfterRelease(pending, "сосед", Call.STATE_RINGING))
        // Второй уже сбросили — отвечать не на что
        assertFalse(CallLines.answerAfterRelease(pending, "мама", Call.STATE_DISCONNECTED))
        assertFalse(CallLines.answerAfterRelease(null, "мама", Call.STATE_RINGING))
    }

    @Test
    fun `звонит один вызов — «Завершить и ответить» ничего не ждёт`() {
        // Ждущего нет: единственный звонящий — текущий
        assertNull(CallLines.endAndAnswer(listOf(ringing("работа"))))
        assertNull(CallLines.endAndAnswer(listOf(active("мама"))))
    }

    @Test
    fun `второй входящий при удержанном — текущим становится звонящий, отвечать сразу`() {
        // Говорили с мамой, удержали, и звонит работа: активного нет
        val lines = listOf(held("мама"), ringing("работа"))
        assertEquals("работа", CallLines.primary(lines)?.key)
        assertNull(CallLines.waiting(lines))
        assertEquals("мама", CallLines.secondary(lines)?.key)
    }

    // ── Добавить вызов ─────────────────────────────────────────────────────

    @Test
    fun `«Добавить вызов» — при идущем разговоре, если его можно удержать и Telecom не против`() {
        assertTrue(CallLines.canAddCall(listOf(active("мама")), telecomAllows = true))
        assertFalse(CallLines.canAddCall(listOf(active("мама")), telecomAllows = false))
        assertFalse(CallLines.canAddCall(listOf(active("мама", caps = supportHold)), telecomAllows = true))
        assertFalse(CallLines.canAddCall(listOf(dialing("мама")), telecomAllows = true))
        // Вторая линия уже есть или кто-то звонит — третью не даём
        assertFalse(CallLines.canAddCall(listOf(active("мама"), held("работа")), telecomAllows = true))
        assertFalse(CallLines.canAddCall(listOf(active("мама"), ringing("работа")), telecomAllows = true))
    }

    @Test
    fun `набор второго номера — экран показывает набираемый, первый на удержании`() {
        val lines = listOf(held("мама"), dialing("работа"))
        assertEquals("работа", CallLines.primary(lines)?.key)
        assertEquals("мама", CallLines.secondary(lines)?.key)
    }

    // ── Переключить ────────────────────────────────────────────────────────

    @Test
    fun `«Переключить» — только снять удержанный, текущий удержит Telecom`() {
        val lines = listOf(active("мама"), held("работа"))
        assertEquals(CallLines.Swap.Unhold("работа"), CallLines.swap(lines))
    }

    @Test
    fun `«Переключить» у конференции, которая умеет сама, — просим её`() {
        val lines = listOf(active("конференция", caps = hold or swapConf), held("работа"))
        assertEquals(CallLines.Swap.Conference("конференция"), CallLines.swap(lines))
    }

    @Test
    fun `«Переключить» без второй линии — ничего`() {
        assertNull(CallLines.swap(listOf(active("мама"))))
    }

    // ── Объединить ─────────────────────────────────────────────────────────

    @Test
    fun `объединить — указаны друг у друга (GSM)`() {
        val lines = listOf(active("мама", with = setOf("работа")), held("работа"))
        assertTrue(CallLines.canMerge(lines))
        assertEquals(CallLines.Merge.Conference("мама", "работа"), CallLines.merge(lines))
    }

    @Test
    fun `объединить — вызов сам собирает конференцию (CDMA, часть IMS)`() {
        val a = listOf(active("мама", caps = hold or mergeConf), held("работа"))
        assertEquals(CallLines.Merge.MergeConference("мама"), CallLines.merge(a))
        val b = listOf(active("мама"), held("работа", caps = hold or mergeConf))
        assertEquals(CallLines.Merge.MergeConference("работа"), CallLines.merge(b))
    }

    @Test
    fun `объединить — сеть ничего не сказала, ни кнопки, ни попытки`() {
        val lines = listOf(active("мама"), held("работа"))
        assertFalse(CallLines.canMerge(lines))
        assertNull(CallLines.merge(lines))
    }

    @Test
    fun `объединить — разрешила только удержанная, просим её (ревью 05)`() {
        val lines = listOf(active("мама"), Line("работа", Call.STATE_HOLDING, conferenceable = setOf("мама")))
        assertTrue(CallLines.canMerge(lines))
        assertEquals(CallLines.Merge.Conference("работа", "мама"), CallLines.merge(lines))
    }

    @Test
    fun `одна конференция с вызовами внутри — переключает и объединяет сама (ревью 05)`() {
        val lines = listOf(
            Line("конференция", Call.STATE_ACTIVE, capabilities = swapConf or mergeConf, conference = true),
            Line("мама", Call.STATE_ACTIVE, hasParent = true),
            Line("работа", Call.STATE_HOLDING, hasParent = true)
        )
        assertNull(CallLines.secondary(lines))
        assertEquals(CallLines.Swap.Conference("конференция"), CallLines.swap(lines))
        assertTrue(CallLines.canMerge(lines))
        assertEquals(CallLines.Merge.MergeConference("конференция"), CallLines.merge(lines))
    }

    // ── Вторая линия не на удержании (ревью 07) ─────────────────────────────

    @Test
    fun `говорим, а второй номер ещё набирается — он виден, третий не набрать`() {
        val lines = listOf(active("мама"), dialing("работа"))
        assertEquals("мама", CallLines.primary(lines)?.key)
        assertEquals("работа", CallLines.secondary(lines)?.key)
        assertFalse(CallLines.canAddCall(lines, telecomAllows = true))
        // Переключать и объединять не с кем: ещё не соединились
        assertNull(CallLines.swap(lines))
        assertNull(CallLines.merge(listOf(active("мама", with = setOf("работа")), dialing("работа"))))
    }

    @Test
    fun `обе линии говорят разом — видна и вторая, удержанная важнее`() {
        assertEquals("работа", CallLines.secondary(listOf(active("мама"), active("работа")))?.key)
        assertNull(CallLines.swap(listOf(active("мама"), active("работа"))))
        assertEquals("банк", CallLines.secondary(listOf(active("мама"), active("работа"), held("банк")))?.key)
    }

    // ── Кнопка — для своего вызова (ревью 06) ───────────────────────────────

    @Test
    fun `звонивший сбросил, звонит другой — кнопки прежнего к нему не относятся`() {
        val lines = listOf(active("мама"), ringing("Анна"))
        assertEquals("Анна", CallLines.ringing(lines, "Анна")?.key)
        assertNull(CallLines.ringing(lines, "Борис"))
        assertNull(CallLines.ringing(lines, null))
        assertNull("разговор — не звонящий", CallLines.ringing(lines, "мама"))
        assertEquals(CallLines.NoticeAnswer.NOTHING, CallLines.noticeAnswer(lines, "Борис"))
    }

    @Test
    fun `«Завершить» — для живого верхнего вызова, не для участника конференции`() {
        val lines = listOf(
            Line("конференция", Call.STATE_ACTIVE, conference = true),
            Line("мама", Call.STATE_ACTIVE, hasParent = true), held("работа")
        )
        assertEquals("работа", CallLines.endable(lines, "работа")?.key)
        assertNull(CallLines.endable(lines, "мама"))
        assertNull(CallLines.endable(lines, "ушедший"))
    }

    @Test
    fun `объединить одну линию нельзя`() {
        assertFalse(CallLines.canMerge(listOf(active("мама"))))
        assertNull(CallLines.merge(listOf(active("мама"))))
    }

    // ── Конференция ────────────────────────────────────────────────────────

    @Test
    fun `конференция — текущая она, а не участник`() {
        val lines = listOf(
            Line("мама", Call.STATE_ACTIVE, hasParent = true),
            Line("работа", Call.STATE_ACTIVE, hasParent = true),
            active("конференция")
        )
        assertEquals("конференция", CallLines.primary(lines)?.key)
        assertNull(CallLines.secondary(lines))
        assertEquals(listOf("конференция"), CallLines.topLevel(lines).map { it.key })
    }

    @Test
    fun `конференция на удержании и новый разговор — вторая линия конференция`() {
        val lines = listOf(
            Line("мама", Call.STATE_HOLDING, hasParent = true),
            Line("работа", Call.STATE_HOLDING, hasParent = true),
            held("конференция"),
            active("сосед")
        )
        assertEquals("сосед", CallLines.primary(lines)?.key)
        assertEquals("конференция", CallLines.secondary(lines)?.key)
        assertEquals(CallLines.Swap.Unhold("конференция"), CallLines.swap(lines))
    }

    // ── Ответ на второй входящий (2.4.3) ───────────────────────────────────

    @Test
    fun `второй входящий — «Ответить и удержать», когда текущий можно удержать`() {
        val lines = listOf(active("мама", caps = hold), ringing("работа"))
        assertEquals(CallLines.WaitingAnswer.HOLD_CURRENT, CallLines.waitingAnswer(lines))
    }

    @Test
    fun `второй входящий — только «Завершить и ответить», когда удержать нельзя`() {
        // Сеть не держит удержание или «сейчас нельзя»: Telecom завершил бы текущий сам
        assertEquals(CallLines.WaitingAnswer.END_CURRENT, CallLines.waitingAnswer(listOf(active("мама", caps = 0), ringing("работа"))))
        assertEquals(CallLines.WaitingAnswer.END_CURRENT, CallLines.waitingAnswer(listOf(active("мама", caps = supportHold), ringing("работа"))))
        // Набирается исходящий — удерживать нечего
        assertEquals(CallLines.WaitingAnswer.END_CURRENT, CallLines.waitingAnswer(listOf(dialing("мама"), ringing("работа"))))
    }

    @Test
    fun `«Ответить» в уведомлении — разговор без спроса не обрывает`() {
        val answer = { lines: List<Line<String>> -> CallLines.noticeAnswer(lines, "работа") }
        assertEquals(CallLines.NoticeAnswer.ANSWER, answer(listOf(ringing("работа"))))
        assertEquals(CallLines.NoticeAnswer.HOLD_AND_ANSWER, answer(listOf(active("мама"), ringing("работа"))))
        // Удержать нельзя, текущий набирается, идёт конференция без удержания — выбор на экране
        assertEquals(CallLines.NoticeAnswer.ASK, answer(listOf(active("мама", caps = 0), ringing("работа"))))
        assertEquals(CallLines.NoticeAnswer.ASK, answer(listOf(dialing("мама"), ringing("работа"))))
        assertEquals(CallLines.NoticeAnswer.ASK, answer(listOf(
            Line("конференция", Call.STATE_ACTIVE, conference = true), ringing("работа")
        )))
        // Звонящий ушёл или его принял кто-то другой — кнопка относилась не к разговору
        assertEquals(CallLines.NoticeAnswer.NOTHING, answer(listOf(active("мама", caps = 0))))
        assertEquals(CallLines.NoticeAnswer.NOTHING, answer(listOf(held("мама"), active("работа"))))
        assertEquals(CallLines.NoticeAnswer.NOTHING, answer(emptyList()))
    }

    @Test
    fun `ждущего нет — решать нечего`() {
        assertNull(CallLines.waitingAnswer(listOf(active("мама"))))
        assertNull(CallLines.waitingAnswer(listOf(ringing("работа"))))
    }

    @Test
    fun `идёт конференция, звонит третий — «Ответить и удержать» по её возможностям`() {
        val lines = listOf(
            Line("мама", Call.STATE_ACTIVE, hasParent = true),
            Line("конференция", Call.STATE_ACTIVE, capabilities = hold, conference = true),
            ringing("сосед")
        )
        assertEquals("конференция", CallLines.primary(lines)?.key)
        assertEquals(CallLines.WaitingAnswer.HOLD_CURRENT, CallLines.waitingAnswer(lines))
    }

    @Test
    fun `«Переключить» — не пока второй номер набирается`() {
        val lines = listOf(held("мама"), dialing("работа"))
        assertNull(CallLines.swap(lines))
        assertFalse(CallLines.canSwap(lines))
        assertTrue(CallLines.canSwap(listOf(active("работа"), held("мама"))))
    }
}
