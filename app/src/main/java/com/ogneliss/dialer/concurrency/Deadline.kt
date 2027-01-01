package com.ogneliss.dialer.concurrency

import android.os.CancellationSignal
import com.ogneliss.dialer.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ОТВЕТ К СРОКУ, ДАЖЕ ЕСЛИ ЧТЕНИЕ ЗАВИСЛО (2.12.4, ревью 10).
 *
 * withTimeout вокруг coroutineScope срока не держит: чтение книги или журнала отмены не слышит, и
 * withTimeout ждёт, пока оно вернётся само. Здесь чтения идут в [scope] — отдельной от ждущего:
 * срок вышел — берём, что готово, а зависшее дочитывается без нас.
 *
 * [scope] — с SupervisorJob: сбой одного чтения не отменяет остальные.
 */
internal class Deadline(private val scope: CoroutineScope, private val budgetMs: Long) {

    private val started = System.nanoTime()
    private fun left() = budgetMs - (System.nanoTime() - started) / 1_000_000

    /** Вопрос с ответом на случай сбоя и опоздания — [otherwise]. */
    inner class Question<T>(private val what: String, private val otherwise: T, private val work: Deferred<T>) {
        suspend fun answer(): T {
            if (!work.isCompleted) withTimeoutOrNull(left().coerceAtLeast(1)) { work.join() }
            if (!work.isCompleted) {
                Logger.w(TAG, "No answer in time: $what")
                work.cancel()
                return otherwise
            }
            return try {
                work.await()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                Logger.w(TAG, "Read failed: $what", t)
                otherwise
            }
        }
    }

    fun <T> ask(what: String, otherwise: T, block: suspend () -> T): Question<T> =
        Question(what, otherwise, scope.async { block() })

    private companion object { const val TAG = "Deadline" }
}

/** Запрос к провайдеру, который прекращается вместе с корутиной: ContentResolver сам отмены не видит. */
internal suspend fun <T> cancellableQuery(block: (CancellationSignal) -> T): T = coroutineScope {
    val signal = CancellationSignal()
    // UNDISPATCHED — ждёт отмены уже здесь: отмена, пришедшая до запуска обычной корутины,
    // не дала бы ей начаться, и запрос остался бы висеть
    val watcher = launch(Dispatchers.Default, CoroutineStart.UNDISPATCHED) {
        try { awaitCancellation() } finally { signal.cancel() }
    }
    try { block(signal) } finally { watcher.cancel() }
}
