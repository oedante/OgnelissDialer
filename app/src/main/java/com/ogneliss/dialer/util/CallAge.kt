package com.ogneliss.dialer.util

/**
 * СКОЛЬКО ПРОШЛО С ВЫЗОВА (2.9.36; форум, oleg_p: «индикация времени, прошедшего
 * с момента последнего звонка абонента в журнале. Так проще контролировать задачи,
 * привязанные ко времени звонка. Сейчас приходится высчитывать в уме — бывают ошибки»).
 *
 * Настройка «Сколько прошло с вызова» в «Расширенных» (автор: «кому-то из
 * пользователей нужно»), по умолчанию выключена. Точность — по задаче: в первый
 * час — минуты, в первые сутки — часы и минуты («2 ч 15 мин»: «через два часа
 * перезвонить» сверяют именно так), в первую неделю — дни и часы, дальше — дни.
 *
 * Здесь только счёт, без ресурсов — для тестов; текст — CallAgeLabel.
 */
object CallAge {

    sealed interface Value {
        /** Меньше минуты — или часы телефона «отстают» от записи журнала. */
        data object Now : Value
        data class Minutes(val minutes: Int) : Value
        data class Hours(val hours: Int, val minutes: Int) : Value
        data class DaysHours(val days: Int, val hours: Int) : Value
        data class Days(val days: Int) : Value
    }

    fun of(nowMillis: Long, thenMillis: Long): Value {
        val minutes = (nowMillis - thenMillis) / MINUTE
        return when {
            minutes < 1 -> Value.Now
            minutes < 60 -> Value.Minutes(minutes.toInt())
            minutes < DAY_MINUTES -> Value.Hours((minutes / 60).toInt(), (minutes % 60).toInt())
            minutes < WEEK_MINUTES -> Value.DaysHours((minutes / DAY_MINUTES).toInt(), (minutes % DAY_MINUTES / 60).toInt())
            else -> Value.Days((minutes / DAY_MINUTES).toInt())
        }
    }

    private const val MINUTE = 60_000L
    private const val DAY_MINUTES = 24 * 60L
    private const val WEEK_MINUTES = 7 * DAY_MINUTES
}
