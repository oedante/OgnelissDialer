package com.ogneliss.dialer.ui.conversation

import android.content.Context
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.MessageStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * УДАЛЕНИЕ СООБЩЕНИЙ С «ОТМЕНИТЬ» (2.11.14) — у беседы и ленты группы.
 *
 * Было: «Удалить» в действиях сообщения и в выборе стирало SMS из хранилища сразу и без
 * возврата, хотя переписка целиком удалялась с «Отменить». Стало так же: сообщения
 * пропадают из ленты сразу, из хранилища — когда «Сообщение удалено» погаснет.
 *
 * Стирает своя область, а не модель экрана: вышли из беседы раньше, чем погасло, —
 * удаление всё равно выполнится. Приложение закрыто системой в эти секунды — сообщения
 * останутся: лучше неудалённое, чем удалённое без спроса.
 */
internal class MessageDeletes(
    private val app: Context,
    private val io: CoroutineDispatcher,
    /** Набор скрытых изменился — перечитать ленту. */
    private val onChanged: () -> Unit
) {
    private val hidden: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Лента без удаляемых. */
    fun visible(messages: List<Message>): List<Message> =
        if (hidden.isEmpty()) messages else messages.filterNot { it.key in hidden }

    /** @return что выполнить по исходу сообщения: (погасло, «Отменить»); null — удалять нечего. */
    fun start(messages: List<Message>): Pair<() -> Unit, () -> Unit>? {
        val keys = messages.filter { it.id > 0 }.map { it.key }
        if (keys.isEmpty()) return null
        hidden += keys
        onChanged()
        val settled = AtomicBoolean(false)
        val commit: () -> Unit = {
            if (settled.compareAndSet(false, true)) scope.launch(io) {
                suspendRunCatching { MessageStore.delete(app, keys) }
                    .onFailure { Logger.w(TAG, "Сообщения не удалены", it) }
                // Хранилище ответит изменением, и лента перечитается уже без них
                hidden -= keys.toSet()
                onChanged()
            }
        }
        val undo: () -> Unit = {
            if (settled.compareAndSet(false, true)) {
                hidden -= keys.toSet()
                onChanged()
            }
        }
        return commit to undo
    }

    private companion object {
        const val TAG = "MessageDeletes"
        val scope = CoroutineScope(SupervisorJob())
    }
}
