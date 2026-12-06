package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.util.CallAge
import kotlinx.coroutines.delay

/**
 * «СЕЙЧАС» ДЛЯ «СКОЛЬКО ПРОШЛО С ВЫЗОВА» (2.9.36, CallAge).
 *
 * null — настройка выключена, строки журнала подписи не показывают. Иначе — время,
 * которое обновляется в начале каждой минуты: «5 мин назад» не застывает, пока
 * журнал открыт. Местное значение, а не параметр: строка журнала глубоко,
 * и читают его только строки — раз в минуту перерисовываются они, а не весь экран.
 */
val LocalCallAgeNow = compositionLocalOf<Long?> { null }

/** Часы с шагом в минуту; [enabled] = false — null, и часы стоят. */
@Composable
fun rememberCallAgeNow(enabled: Boolean): Long? {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(enabled) {
        while (enabled) {
            now = System.currentTimeMillis()
            delay(MINUTE_MS - now % MINUTE_MS)
        }
    }
    return if (enabled) now else null
}

/** «2 ч 15 мин назад» — для времени [thenMillis] при «сейчас» [nowMillis]. */
@Composable
fun callAgeLabel(nowMillis: Long, thenMillis: Long): String = when (val age = CallAge.of(nowMillis, thenMillis)) {
    CallAge.Value.Now -> stringResource(R.string.call_age_now)
    is CallAge.Value.Minutes -> stringResource(R.string.call_age_minutes, age.minutes)
    is CallAge.Value.Hours -> stringResource(R.string.call_age_hours, age.hours, age.minutes)
    is CallAge.Value.DaysHours -> stringResource(R.string.call_age_days_hours, age.days, age.hours)
    is CallAge.Value.Days -> stringResource(R.string.call_age_days, age.days)
}

private const val MINUTE_MS = 60_000L
