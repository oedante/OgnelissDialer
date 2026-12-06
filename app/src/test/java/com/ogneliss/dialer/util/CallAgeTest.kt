package com.ogneliss.dialer.util

import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.settings.DialpadHeight
import com.ogneliss.dialer.ui.theme.Appearance
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * «Сколько прошло с вызова» и «Высота клавиатуры» (2.9.36; форум, oleg_p).
 */
class CallAgeTest {

    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private val now = 100 * day

    @Test
    fun `меньше минуты и время из будущего — только что`() {
        assertEquals(CallAge.Value.Now, CallAge.of(now, now - 59_000))
        // Часы телефона перевели назад — запись журнала «позже», чем сейчас
        assertEquals(CallAge.Value.Now, CallAge.of(now, now + 5 * min))
    }

    @Test
    fun `в первый час — минуты, в первые сутки — часы и минуты`() {
        assertEquals(CallAge.Value.Minutes(1), CallAge.of(now, now - min))
        assertEquals(CallAge.Value.Minutes(59), CallAge.of(now, now - 59 * min - 30_000))
        assertEquals(CallAge.Value.Hours(1, 0), CallAge.of(now, now - hour))
        assertEquals(CallAge.Value.Hours(2, 15), CallAge.of(now, now - 2 * hour - 15 * min))
        assertEquals(CallAge.Value.Hours(23, 59), CallAge.of(now, now - day + min))
    }

    @Test
    fun `в первую неделю — дни и часы, дальше — дни`() {
        assertEquals(CallAge.Value.DaysHours(1, 0), CallAge.of(now, now - day))
        assertEquals(CallAge.Value.DaysHours(3, 4), CallAge.of(now, now - 3 * day - 4 * hour - 10 * min))
        assertEquals(CallAge.Value.Days(7), CallAge.of(now, now - 7 * day))
        assertEquals(CallAge.Value.Days(45), CallAge.of(now, now - 45 * day - 5 * hour))
    }

    @Test
    fun `высота клавиатуры — в пределах и по множителю`() {
        assertEquals(DialpadHeight.MIN, DialpadHeight.clamp(0.1f))
        assertEquals(DialpadHeight.MAX, DialpadHeight.clamp(9f))
        assertEquals(1.17f, DialpadHeight.clamp(1.1666f))
        // Как было — 60 dp; выше и ниже — множителем
        assertEquals(60.dp, Appearance().dialKeyHeight)
        assertEquals(72.dp, Appearance(dialKeyScale = 1.2f).dialKeyHeight)
        assertEquals(48.dp, Appearance(dialKeyScale = 0.8f).dialKeyHeight)
        // Крупные кнопки: ниже — можно, выше 100 dp — нет (клавиатура не вытесняет журнал)
        assertEquals(92.dp, Appearance(largeButtons = true).dialKeyHeight)
        assertEquals(100.dp, Appearance(largeButtons = true, dialKeyScale = 1.4f).dialKeyHeight)
        assertEquals(84.dp, Appearance(dialKeyScale = 1.4f).dialKeyHeight)
    }
}
