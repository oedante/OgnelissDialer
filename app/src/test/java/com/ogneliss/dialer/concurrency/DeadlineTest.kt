package com.ogneliss.dialer.concurrency

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Фильтр входящих отвечает к сроку (2.12.4, ревью 10, сценарий T25). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeadlineTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Test
    fun `зависшее чтение срок не держит, остальные ответы — в деле`() = runBlocking {
        val hang = CountDownLatch(1)
        val started = System.nanoTime()
        val reads = Deadline(scope, 200)
        // Поток стоит и отмены не слышит — так ведёт себя провайдер книги
        val stuck = reads.ask<String?>("stuck", null) { hang.await(20, TimeUnit.SECONDS); "late" }
        val ready = reads.ask("ready", "none") { "rule" }
        assertEquals(null, stuck.answer())
        assertEquals("срок вышел, но ответ готов", "rule", ready.answer())
        val ms = (System.nanoTime() - started) / 1_000_000
        hang.countDown()
        assertTrue("ждали $ms мс", ms < 5_000)
    }

    @Test
    fun `сбой одного чтения — его запасной ответ`() = runBlocking {
        val reads = Deadline(scope, 2_000)
        val failed = reads.ask("failed", -1) { error("provider") }
        val ok = reads.ask("ok", -1) { 7 }
        assertEquals(-1, failed.answer())
        assertEquals(7, ok.answer())
    }

    @Test
    fun `отмена доходит до запроса`() = runBlocking {
        val inQuery = CountDownLatch(1)
        val cancelled = CountDownLatch(1)
        val job = scope.launch {
            cancellableQuery { signal ->
                signal.setOnCancelListener { cancelled.countDown() }
                inQuery.countDown()
                cancelled.await(20, TimeUnit.SECONDS)
            }
        }
        assertTrue(inQuery.await(10, TimeUnit.SECONDS))
        job.cancelAndJoin()
        assertEquals(0L, cancelled.count)
    }
}
