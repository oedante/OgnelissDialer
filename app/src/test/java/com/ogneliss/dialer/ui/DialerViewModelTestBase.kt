package com.ogneliss.dialer.ui

import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.robolectric.shadows.ShadowLooper

/**
 * ОСНОВА ТЕСТОВ DialerViewModel (2.9.18, техдолг, этап 4б).
 *
 * Настоящая VM из Hilt, как в приложении; содержимое окна заменено пустым —
 * иначе поток сообщений собирал бы RootScreen, а не тест. VM живёт на главном
 * потоке, поэтому всё ждём, прокручивая его (await), а не блокируя.
 * Тесты: DialerViewModelActionsTest (2.9.17), DialerViewModelJournalTest (2.9.18).
 */
abstract class DialerViewModelTestBase {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    protected lateinit var vm: DialerViewModel
    protected val scope = CoroutineScope(Dispatchers.Main.immediate)
    protected val messages = mutableListOf<DialerViewModel.UserMessage>()

    @Before
    fun setUpVm() {
        rule.activity.runOnUiThread { rule.activity.setContent { } }
        vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        scope.launch { vm.messages.collect { messages += it } }
        idle()
    }

    @After
    fun tearDownVm() {
        val reset = Job()
        scope.launch { vm.prefs.resetAll(keepData = false); reset.complete() }
        await("сброс настроек") { reset.isCompleted }
        scope.cancel()
    }

    protected fun idle() {
        repeat(3) { ShadowLooper.idleMainLooper(); Thread.sleep(5) }
    }

    /*
     * Часы главного потока Robolectric сами не идут: delay() на нём (пауза
     * перед обновлением журнала, перед поиском) не наступил бы никогда.
     * Каждый шаг ожидания сдвигает их на 10 мс — как будто прошло время.
     */
    protected fun await(what: String, timeoutMs: Long = 5_000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(10))
            if (ok()) return
            if (System.currentTimeMillis() > end) fail("не дождались: $what")
            Thread.sleep(10)
        }
    }

    /** Дать VM поработать [ms] времени главного потока — когда ждать нечего видимого. */
    protected fun settle(ms: Long = 300) {
        var t = 0L
        while (t < ms) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(10))
            Thread.sleep(5)
            t += 10
        }
    }

    /** Поток с подпиской «пока смотрят» — держим подписчика, пока идёт проверка. */
    protected fun keep(flow: Flow<*>): Job = scope.launch { flow.collect { } }

    /** Вызов suspend-функции VM из теста. */
    protected fun <T> call(block: suspend () -> T): T {
        var result: Result<T>? = null
        scope.launch { result = runCatching { block() } }
        await("вызов") { result != null }
        return result!!.getOrThrow()
    }

    protected fun lastMessage(): DialerViewModel.UserMessage {
        await("сообщение") { messages.isNotEmpty() }
        return messages.last()
    }

    /** Подставить состояние журнала, как это делает галерея (поле _state). */
    @Suppress("UNCHECKED_CAST")
    protected fun setState(transform: (UiState) -> UiState) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<UiState>
        flow.value = transform(flow.value)
        idle()
    }

    protected fun group(number: String, id: Long, numbers: List<String> = listOf(number)) = CallLogGroup(
        key = "g$id", lastCallId = id, number = number, e164 = number,
        displayName = null, photoUri = null, contactId = null,
        lastType = CallType.INCOMING, lastDate = 1_000, durationSec = 0,
        count = 1, incomingCount = 1, outgoingCount = 0, missedCount = 0,
        rejectedCount = 0, totalDurationSec = 0, numbers = numbers,
        subscriptionLabel = null, subscriptionId = null,
        entries = listOf(
            CallLogEntry(id, number, number, null, null, CallType.INCOMING, 1_000, 0, null, null)
        )
    )
}
