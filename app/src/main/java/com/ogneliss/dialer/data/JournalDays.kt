package com.ogneliss.dialer.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * ЖУРНАЛ ПО ДНЯМ — КАК ЛЕНТА OGNELISS MAIL (1.8.1).
 *
 * Чистая логика без Android — покрыта тестами (JournalDaysTest).
 *
 * ── Было ───────────────────────────────────────────────────────────────────
 * С 1.0 журнал делился на «Сегодня», «Вчера», «На этой неделе»,
 * «На прошлой неделе» и «Раньше» (CallLogDateGroup — он остался у истории
 * в карточке). Кто листал далеко, видел под «Раньше» месяцы звонков
 * без единой подписи дня.
 *
 * ── Стало (автор: «добавим плашку с датой в журнал… можно сделать UI
 * одинаковыми» с Ogneliss Mail) ─────────────────────────────────────────────
 * Каждый день — своя подпись, как в почте: «Сегодня», «Вчера»,
 * «29 октября · четверг»; прошлый год — «29 октября 2025» (день недели
 * давнего дня бесполезен, а год без подписи не узнать). При прокрутке
 * подпись верхнего дня висит плашкой вверху (FloatingDatePill).
 *
 * ── Границы календарные ────────────────────────────────────────────────────
 * Звонок вчера в 23:50 — «Вчера», даже если сейчас час ночи. Сутки
 * отсчитываются календарём, а не вычитанием 24 часов: в день перевода
 * часов в них 23 или 25 часов.
 *
 * Звонок «из будущего» (сбитые часы, запись из другого часового пояса) —
 * сегодняшний, как и прежде: прятать его в завтрашний день незачем.
 */
object JournalDays {

    /** Начало календарного дня, в который попал [millis]; будущее — сегодня. */
    fun dayStart(millis: Long, nowMillis: Long, zone: TimeZone = TimeZone.getDefault()): Long =
        startOfDay(minOf(millis, nowMillis), zone)

    /**
     * Подпись дня.
     *
     * @param dayStart начало дня (из [dayStart])
     * @param dayMonth шаблон «число и месяц» для языка: на Android —
     *        DateFormat.getBestDateTimePattern(locale, "dMMMM"): «d MMMM»
     *        по-русски, «MMMM d» по-английски
     * @param dayMonthYear то же с годом («dMMMMy»)
     */
    fun label(
        dayStart: Long,
        nowMillis: Long,
        locale: Locale,
        today: String,
        yesterday: String,
        dayMonth: String,
        dayMonthYear: String,
        zone: TimeZone = TimeZone.getDefault()
    ): String {
        val todayStart = startOfDay(nowMillis, zone)
        if (dayStart >= todayStart) return today
        val yesterdayStart = Calendar.getInstance(zone).apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_MONTH, -1)
        }.timeInMillis
        if (dayStart >= yesterdayStart) return yesterday

        val date = Date(dayStart)
        val sameYear = year(dayStart, zone) == year(nowMillis, zone)
        // Обычным регистром, как подписи всех разделов приложения (2.11.14). С 2.4.0 —
        // прописными: «СЕГОДНЯ» рядом с «Избранные» и «Закреплённые» было вторым видом подписи
        if (!sameYear) return format(dayMonthYear, locale, zone, date).capitalized(locale)
        val weekday = format("EEEE", locale, zone, date)
        return (format(dayMonth, locale, zone, date) + " · " + weekday).capitalized(locale)
    }

    private fun String.capitalized(locale: Locale): String =
        replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

    /**
     * Строки другого рода — в дни журнала, по времени (2.11.3: группы SMS среди звонков).
     *
     * Владелец, 20.12.2026: «группы SMS в журнале, как и в SMS, должны отображаться по времени
     * последнего звонка или SMS». [days] — дни, как их разбил журнал: по убыванию, и строки дня
     * тоже от новых к старым. Каждая из [extra] встаёт в свой день перед первой строкой, что
     * старше её; при равном времени — после строки журнала. День, где есть только [extra], —
     * свой, на своём месте среди дней.
     *
     * Без [extra] возвращаются те же [days] — без копий.
     */
    fun <A : Any, B : Any> interleave(
        days: List<Pair<Long, List<A>>>,
        extra: List<B>,
        dateOfRow: (A) -> Long,
        dateOfExtra: (B) -> Long,
        nowMillis: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): List<Pair<Long, List<Any>>> {
        if (extra.isEmpty()) return days
        val extraByDay = extra.sortedByDescending(dateOfExtra).groupBy { dayStart(dateOfExtra(it), nowMillis, zone) }
        val merged = days.map { (day, rows) ->
            val add = extraByDay[day] ?: return@map day to rows
            val out = ArrayList<Any>(rows.size + add.size)
            var next = 0
            rows.forEach { row ->
                val time = dateOfRow(row)
                while (next < add.size && dateOfExtra(add[next]) > time) out += add[next++]
                out += row
            }
            while (next < add.size) out += add[next++]
            day to out
        }
        val rowDays = days.mapTo(HashSet()) { it.first }
        val extraOnly = extraByDay.filterKeys { it !in rowDays }.toList()
        return if (extraOnly.isEmpty()) merged else (merged + extraOnly).sortedByDescending { it.first }
    }

    private fun format(pattern: String, locale: Locale, zone: TimeZone, date: Date): String =
        SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(date)

    private fun year(millis: Long, zone: TimeZone): Int =
        Calendar.getInstance(zone).apply { timeInMillis = millis }.get(Calendar.YEAR)

    private fun startOfDay(millis: Long, zone: TimeZone): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
