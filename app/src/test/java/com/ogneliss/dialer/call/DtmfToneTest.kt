package com.ogneliss.dialer.call

import org.junit.Assert.assertEquals
import org.junit.Test

/** Тон клавиши (2.12.4, ревью 09): длится, пока держат, и принадлежит одной линии. */
class DtmfToneTest {

    private val log = mutableListOf<String>()
    private var clock = 0L
    private val waiting = mutableListOf<Pair<Long, () -> Unit>>()
    private val tone = DtmfTone<String>(
        start = { line, c -> log += "$line+$c" },
        stop = { line -> log += "$line-" },
        now = { clock },
        later = { ms, action -> waiting += (clock + ms) to action }
    )

    private fun pass(ms: Long) {
        clock += ms
        waiting.filter { it.first <= clock }.forEach { waiting.remove(it); it.second() }
    }

    @Test
    fun `держат — тон идёт, отпустили — кончился`() {
        tone.press("банк", '5')
        pass(900)
        assertEquals(listOf("банк+5"), log)
        tone.release('5')
        assertEquals(listOf("банк+5", "банк-"), log)
    }

    @Test
    fun `короткое касание — тон не короче предела`() {
        tone.press("банк", '5')
        pass(20)
        tone.release('5')
        pass(DtmfTone.MIN_MS - 21)
        assertEquals(listOf("банк+5"), log)
        pass(1)
        assertEquals(listOf("банк+5", "банк-"), log)
    }

    @Test
    fun `две пятёрки подряд — два тона, отложенная остановка первого второй не обрывает`() {
        tone.press("банк", '5'); tone.release('5')
        pass(50)
        tone.press("банк", '5')
        pass(DtmfTone.MIN_MS - 50)
        assertEquals(listOf("банк+5", "банк-", "банк+5"), log)
        pass(500)
        tone.release('5')
        assertEquals(listOf("банк+5", "банк-", "банк+5", "банк-"), log)
    }

    @Test
    fun `нажали второй палец — отпускание первого не обрывает его тон`() {
        tone.press("банк", '1')
        pass(200)
        tone.press("банк", '2')
        tone.release('1')
        pass(500)
        assertEquals(listOf("банк+1", "банк-", "банк+2"), log)
    }

    @Test
    fun `вызов ушёл — тон кончился, чужой вызов его не трогает`() {
        tone.press("банк", '9')
        tone.drop("мама")
        assertEquals(listOf("банк+9"), log)
        tone.drop("банк")
        tone.release('9')
        assertEquals(listOf("банк+9", "банк-"), log)
    }
}
