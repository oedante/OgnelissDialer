package com.ogneliss.dialer.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Журнал по дням (1.8.1): разбор в JournalDays. */
class JournalDaysTest {

    private val zone = TimeZone.getTimeZone("Europe/Moscow")
    private val ru = Locale.forLanguageTag("ru")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, minute)
        }.timeInMillis

    // Суббота, 31 октября 2026, 23:00
    private val now = at(2026, 10, 31, 23)

    private fun label(millis: Long, nowMillis: Long = now, locale: Locale = ru, dayMonth: String = "d MMMM") =
        JournalDays.label(
            JournalDays.dayStart(millis, nowMillis, zone), nowMillis, locale,
            today = "Сегодня", yesterday = "Вчера",
            dayMonth = dayMonth, dayMonthYear = "d MMMM y", zone = zone
        )

    @Test
    fun `сегодня и вчера — прописными, как в почте`() {
        assertEquals("СЕГОДНЯ", label(at(2026, 10, 31, 0, 5)))
        assertEquals("ВЧЕРА", label(at(2026, 10, 30, 23, 50)))
    }

    @Test
    fun `вчера — календарное, а не 24 часа назад`() {
        // Час ночи: звонок в 23:50 — вчерашний, хотя прошло 40 минут
        val night = at(2026, 11, 1, 0, 30)
        assertEquals("ВЧЕРА", label(at(2026, 10, 31, 23, 50), nowMillis = night))
        assertEquals("СЕГОДНЯ", label(at(2026, 11, 1, 0, 10), nowMillis = night))
    }

    @Test
    fun `этот год — число, месяц и день недели`() {
        assertEquals("29 ОКТЯБРЯ · ЧЕТВЕРГ", label(at(2026, 10, 29, 12)))
        assertEquals("1 ЯНВАРЯ · ЧЕТВЕРГ", label(at(2026, 1, 1, 9)))
    }

    @Test
    fun `прошлый год — с годом и без дня недели`() {
        assertEquals("29 ОКТЯБРЯ 2025", label(at(2025, 10, 29, 12)))
    }

    @Test
    fun `звонок из будущего — сегодняшний`() {
        assertEquals("СЕГОДНЯ", label(at(2026, 11, 2, 10)))
    }

    @Test
    fun `порядок числа и месяца — по языку`() {
        assertEquals(
            "OCTOBER 29 · THURSDAY",
            label(at(2026, 10, 29, 12), locale = Locale.US, dayMonth = "MMMM d")
        )
    }

    @Test
    fun `звонки одного дня — одна группа`() {
        val morning = JournalDays.dayStart(at(2026, 10, 29, 0, 1), now, zone)
        val evening = JournalDays.dayStart(at(2026, 10, 29, 23, 59), now, zone)
        val nextDay = JournalDays.dayStart(at(2026, 10, 30, 0, 0), now, zone)
        assertEquals(morning, evening)
        assertEquals(true, nextDay > evening)
    }

    // ── Группы SMS среди звонков (2.11.3, interleave) ─────────────────────────

    private fun days(vararg times: Long): List<Pair<Long, List<Long>>> =
        times.toList().groupBy { JournalDays.dayStart(it, now, zone) }.toList().sortedByDescending { it.first }

    private fun interleave(rows: List<Pair<Long, List<Long>>>, extra: List<String>, times: Map<String, Long>) =
        JournalDays.interleave(rows, extra, { it }, { times.getValue(it) }, now, zone)

    @Test
    fun `группа встаёт в свой день по времени`() {
        val call18 = at(2026, 10, 31, 18)
        val call10 = at(2026, 10, 31, 10)
        val times = mapOf("семья" to at(2026, 10, 31, 12))
        val result = interleave(days(call18, call10), listOf("семья"), times)
        assertEquals(1, result.size)
        assertEquals(listOf<Any>(call18, "семья", call10), result[0].second)
    }

    @Test
    fun `день только с группой — свой, между днями звонков`() {
        val today = at(2026, 10, 31, 9)
        val older = at(2026, 10, 28, 9)
        val times = mapOf("работа" to at(2026, 10, 30, 15))
        val result = interleave(days(today, older), listOf("работа"), times)
        assertEquals(
            listOf(
                JournalDays.dayStart(today, now, zone),
                JournalDays.dayStart(times.getValue("работа"), now, zone),
                JournalDays.dayStart(older, now, zone)
            ),
            result.map { it.first }
        )
        assertEquals(listOf<Any>("работа"), result[1].second)
    }

    @Test
    fun `группы одного дня — от новой к старой, новее всех — первой`() {
        val call = at(2026, 10, 31, 12)
        val times = mapOf("а" to at(2026, 10, 31, 8), "б" to at(2026, 10, 31, 20), "в" to at(2026, 10, 31, 10))
        val result = interleave(days(call), listOf("а", "б", "в"), times)
        assertEquals(listOf<Any>("б", call, "в", "а"), result.single().second)
    }

    @Test
    fun `при равном времени звонок выше группы`() {
        val call = at(2026, 10, 31, 12)
        val result = interleave(days(call), listOf("г"), mapOf("г" to call))
        assertEquals(listOf<Any>(call, "г"), result.single().second)
    }

    @Test
    fun `без групп — те же дни`() {
        val rows = days(at(2026, 10, 31, 12))
        assertEquals(true, JournalDays.interleave(rows, emptyList<String>(), { it }, { 0L }, now, zone) === rows)
    }
}
