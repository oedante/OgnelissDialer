package com.ogneliss.dialer.ui.vm

import androidx.compose.runtime.Stable
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.UiState
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/**
 * ОБЩЕЕ ДЛЯ DialerViewModel И ЕЁ ЧАСТЕЙ (2.9.17, техдолг, этап 4).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * DialerViewModel разросся до 3700 строк и 30 зависимостей (аудит 28.11.2026).
 * Его разделы — архив, закреплённые, блокировка, напоминания, настройки…
 * вынесены в части (ui/vm (файлы …Part.kt)), а VM реализует их интерфейсы делегированием
 * (`ArchiveActions by archive`): экраны по-прежнему зовут `vm.archiveSms(...)`,
 * ни один вызов не поменялся.
 *
 * Частям нужно то же, что было у VM под рукой: область корутин, общее состояние
 * журнала (UiState), сообщения с «Отменить» и «перечитать журнал». Это всё здесь,
 * один экземпляр на одну VM (@ViewModelScoped): Hilt отдаёт его и VM, и всем её
 * частям.
 *
 * ── Область ────────────────────────────────────────────────────────────────
 * Как viewModelScope: SupervisorJob и главный поток без лишней диспетчеризации.
 * Закрывается вместе с VM (DialerViewModel.addCloseable).
 *
 * ── «Перечитать журнал» ────────────────────────────────────────────────────
 * Перечитывает сама VM (refresh); она отдаёт его сюда первой строкой своего
 * init. Части зовут его только из действий человека — после создания VM.
 */
/*
 * @Stable (2.9.17): части VM — долгоживущие объекты одной VM; публичное у них —
 * неизменные ссылки и потоки (StateFlow), изменяемого публичного нет. Компилятор
 * Compose вывел бы их неустойчивыми (держат репозитории и Application), и проверка
 * стабильности считала бы их, хотя в составные функции они не передаются —
 * экраны получают саму VM.
 */
@Stable
@ViewModelScoped
class VmContext @Inject constructor() : AutoCloseable {

    /** Область VM и её частей. Главный поток — как у viewModelScope; нет его (тесты JVM) — без диспетчера. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + mainImmediate())

    /** Состояние журнала и контактов — одно на VM и части. */
    val state: MutableStateFlow<UiState> = MutableStateFlow(UiState())

    /*
     * Сообщения с «Отменить» — разбор у DialerViewModel.UserMessage.
     * Channel, а не StateFlow: сообщение показывается один раз.
     */
    private val _messages = Channel<DialerViewModel.UserMessage>(Channel.BUFFERED)
    val messages: Flow<DialerViewModel.UserMessage> = _messages.receiveAsFlow()

    fun notify(
        textRes: Int,
        arg: String? = null,
        onTimeout: (() -> Unit)? = null,
        undo: (() -> Unit)? = null
    ) {
        _messages.trySend(DialerViewModel.UserMessage(textRes, arg, undo, onTimeout))
    }

    /** Перечитать журнал — отдаёт DialerViewModel (refresh) первой строкой своего init. */
    private var onRefresh: () -> Unit = { Logger.w("DialerVM", "Перечитывание до готовности VM — пропущено") }

    fun bindRefresh(refresh: () -> Unit) {
        onRefresh = refresh
    }

    fun refresh() = onRefresh()

    override fun close() {
        scope.cancel()
    }

    private companion object {
        /** Как у viewModelScope: без главного потока (чистые тесты JVM) — без диспетчера. */
        fun mainImmediate(): CoroutineContext = try {
            Dispatchers.Main.immediate
        } catch (e: NotImplementedError) {
            EmptyCoroutineContext
        } catch (e: IllegalStateException) {
            EmptyCoroutineContext
        }
    }
}

/**
 * ОСНОВА ЧАСТИ VM (2.9.17).
 *
 * Перенесённый код обращается к viewModelScope, state, _state, notify и refresh,
 * как обращался внутри DialerViewModel, — здесь они ведут в VmContext. Так разделы
 * перенесены без правок: меньше шансов, что при переносе что-то поменялось.
 */
@Stable
abstract class VmPart(private val ctx: VmContext) {
    /** Область VM — VmContext.scope (закрывается вместе с VM). */
    protected val viewModelScope: CoroutineScope get() = ctx.scope
    protected val _state: MutableStateFlow<UiState> get() = ctx.state
    protected val state: StateFlow<UiState> get() = ctx.state

    /** Сообщение с «Отменить» — разбор у DialerViewModel.UserMessage. */
    protected fun notify(
        textRes: Int,
        arg: String? = null,
        onTimeout: (() -> Unit)? = null,
        undo: (() -> Unit)? = null
    ) = ctx.notify(textRes, arg, onTimeout, undo)

    /** Перечитать журнал (DialerViewModel.refresh). */
    protected fun refresh() = ctx.refresh()
}
