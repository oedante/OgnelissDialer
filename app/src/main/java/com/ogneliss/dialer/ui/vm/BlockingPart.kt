package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.concurrency.suspendRunCatching

/**
 * БЛОКИРОВКА И ПРАВИЛА (вынесено из DialerViewModel в 2.9.17, техдолг, этап 4):
 * «Блок» и «Разблокировать» из карточки и окон, списки блокировки и разрешений.
 * Решение о входящем — BlockingController и RulesRepository.
 */
interface BlockingActions {
    val numberRules: StateFlow<List<NumberRule>>
    fun blockNumber(e164: String, comment: String? = null): Job
    fun allowNumber(e164: String): Job
    fun blockGroups(groups: Collection<CallLogGroup>): Job
    fun removeRules(patterns: Collection<String>): Job
    fun deleteRules(patterns: Collection<String>): Job
    /** «Проверить номер» (2.12.4): что будет, если он позвонит сейчас, — строкой внизу экрана. */
    fun checkNumber(number: String): Job
    val rules: StateFlow<List<NumberRule>>
    /** [sim] — для какой карты правило, [time] — в какое время суток (2.9.22, RuleSim, RuleTime). */
    fun addRule(
        pattern: String,
        kind: RuleKind,
        comment: String?,
        sim: RuleSim = RuleSim.BOTH,
        time: RuleTime? = null
    ): Job
    /**
     * Правка правила из списка (2.9.22): шаблон, пометка, карта, время. Шаблон — ключ
     * правила: сменили его — прежнее правило уходит, новое встаёт на его место.
     */
    fun editRule(
        oldPattern: String,
        pattern: String,
        kind: RuleKind,
        comment: String?,
        sim: RuleSim,
        time: RuleTime? = null
    ): Job
    fun removeRule(pattern: String): Job
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class BlockingPart @Inject constructor(
    private val blocking: BlockingController,
    /** Пометки «заблокирован» в журнале: снимаются вместе с правилом. */
    private val blockedCallLog: BlockedCallLog,
    private val app: android.app.Application,
    private val spamInput: com.ogneliss.dialer.call.SpamInputCollector,
    ctx: VmContext
) : VmPart(ctx), BlockingActions {
    /** Правила блокировки (2.8.5): папка «Заблокированные» в SMS — SmsFolders.isBlocked. */
    override val numberRules: StateFlow<List<com.ogneliss.dialer.data.NumberRule>> = blocking.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /*
     * «Блок» из карточки, карточек по удержанию и окна после звонка.
     *
     * Было: «Номер заблокирован» без отмены, а при неудаче (пустой номер
     * скрытого вызова) — «Не удалось заблокировать». Стало (2.1.0, правило
     * автора 07.11.2026): как у свайпа «Заблокировать» — «Номер
     * заблокирован · Отменить»; неудача — только в журнал разработчика:
     * исправить её человек всё равно не может.
     *
     * «Отменить» возвращает прежнее правило номера: у номера из белого
     * списка оно не снимается, а снова становится разрешением (правило
     * у шаблона одно — новое заменило старое).
     */
    override fun blockNumber(e164: String, comment: String?) =
        viewModelScope.launch {
            val before = suspendRunCatching {
                blocking.allRules.first().firstOrNull { it.pattern == e164 }
            }.getOrNull()
            val ok = blocking.block(e164, comment)

            Logger.i("Block", "Блокировка ${Logger.mask(e164)}: ${if (ok) "ок" else "не удалась"}")

            // Пометка о блокировке появляется в журнале сразу,
            // а не после следующего звонка с этого номера
            refresh()
            if (!ok) return@launch

            notify(R.string.msg_blocked) {
                viewModelScope.launch {
                    blockedCallLog.forget(e164)
                    if (before?.isAllow == true) blocking.allow(e164, before.comment, before.sim, before.time)
                    else blocking.removeRule(e164)
                    refresh()
                }
            }
        }

    /*
     * НОМЕР ПОД МАСКОЙ — «РАЗБЛОКИРОВАТЬ» СРАЗУ (2.1.0).
     *
     * Было: своего правила у номера нет, он попал под маску вида «8800*»,
     * и кнопка открывала окно «Заблокирован правилом… Откройте список
     * блокировки». Стало (правило автора 07.11.2026 «не объяснять —
     * выполнить»): номер уходит в белый список — тот сильнее маски
     * (RulesRepository.decide), а сама маска и остальной диапазон
     * не трогаются. Снизу — «Номер разблокирован · Отменить».
     */
    override fun allowNumber(e164: String) = viewModelScope.launch {
        if (e164.isBlank()) return@launch
        blocking.allow(e164)
        Logger.i("Block", "Разрешён поверх маски: ${Logger.mask(e164)}")
        refresh()
        notify(R.string.msg_unblocked) {
            viewModelScope.launch {
                blocking.removeRule(e164)
                refresh()
            }
        }
    }

    /**
     * Блокировка нескольких номеров разом.
     *
     * Идёт в наши правила, а не в системный список: системный требует
     * отдельного подтверждения на каждый номер на части прошивок,
     * и массовая операция превратилась бы в череду диалогов.
     */
    override fun blockGroups(groups: Collection<CallLogGroup>) = viewModelScope.launch {
        blocking.blockAll(groups)
        refresh()
    }

    /** Удаление нескольких правил из списков блокировки. */
    /**
     * Снятие правил убирает и пометки в журнале.
     *
     * Иначе запись продолжала бы говорить «Заблокирован — в вашем чёрном
     * списке» после того, как номер оттуда убрали: человек исправил
     * правило, а приложение утверждает обратное.
     */
    override fun removeRules(patterns: Collection<String>) = viewModelScope.launch {
        patterns.forEach { blockedCallLog.forget(it) }
        blocking.removeRules(patterns)
    }

    /**
     * Удаление из «Правил номеров» — с «Отменить» (2.11.14). Было: корзина в строке стирала
     * правило вместе с пометкой, картой и временем от одного касания, вернуть было нельзя.
     * Пометки в журнале снимаются, когда сообщение погасло: по «Отменить» правило
     * возвращается целиком, и снятую пометку было бы уже не восстановить.
     */
    /*
     * То же решение, что у настоящего вызова (SpamInputCollector, SpamPolicy), а не своя копия
     * правил: иначе ответ однажды разошёлся бы с делом. Без роли определителя «без звука»
     * невозможно — такой вызов прозвонит (OgnelissCallScreeningService.responseFor).
     */
    override fun checkNumber(number: String) = viewModelScope.launch {
        val typed = number.trim()
        if (typed.isEmpty()) return@launch
        val e164 = com.ogneliss.dialer.util.PhoneFormatter.toE164(typed)
        Logger.i("RuleCheck", "Проверка номера из правил — не вызов")
        // Ни телефон, ни определитель по умолчанию — вызовы до правил не доходят
        val screens = com.ogneliss.dialer.call.ScreeningRoleInfo.state(app).let { it.weAreDialer || it.weAreScreener }
        val decisions = (0 until state.value.sims.size.coerceAtLeast(1)).map { slot ->
            val simSlot = slot.takeIf { state.value.sims.size > 1 }
            val decision = com.ogneliss.dialer.call.SpamPolicy.evaluate(spamInput.collect(typed, e164, simSlot))
            val quiet = decision.action == com.ogneliss.dialer.call.SpamPolicy.Action.SILENCE
            // Системный список держит сам телефон — он действует и без наших ролей
            val ours = decision.reason != com.ogneliss.dialer.call.SpamPolicy.Reason.SYSTEM_BLOCK_LIST
            val rings = (ours && !screens) || (quiet && !com.ogneliss.dialer.call.ScreeningRoleInfo.canSilenceCalls(app))
            if (!rings) decision else com.ogneliss.dialer.call.SpamPolicy.Decision(
                com.ogneliss.dialer.call.SpamPolicy.Action.ALLOW,
                com.ogneliss.dialer.call.SpamPolicy.Reason.NO_RULE_MATCHED
            )
        }
        notify(R.string.rule_check_now, com.ogneliss.dialer.ui.components.BlockedReasonText.checked(app, decisions))
    }

    override fun deleteRules(patterns: Collection<String>) = viewModelScope.launch {
        // Копия: выбор на экране очищается сразу после вызова
        val gone = patterns.toSet()
        val before = suspendRunCatching { blocking.allRules.first().filter { it.pattern in gone } }
            .getOrDefault(emptyList())
        blocking.removeRules(gone)
        refresh()
        if (before.isEmpty()) return@launch
        notify(
            if (before.size == 1) R.string.msg_rule_deleted else R.string.msg_rules_deleted,
            arg = before.size.toString().takeIf { before.size > 1 },
            onTimeout = {
                viewModelScope.launch {
                    gone.forEach { blockedCallLog.forget(it) }
                    refresh()
                }
            }
        ) {
            viewModelScope.launch {
                before.forEach { rule ->
                    if (rule.isAllow) blocking.allow(rule.pattern, rule.comment, rule.sim, rule.time)
                    else blocking.block(rule.pattern, rule.comment, rule.sim, rule.time)
                }
                refresh()
            }
        }
    }

    // ── Правила фильтрации ─────────────────────────────────────────────────

    /** Чёрный и белый списки. Поток из базы: экран обновится сам. */
    override val rules = blocking.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override fun addRule(pattern: String, kind: RuleKind, comment: String?, sim: RuleSim, time: RuleTime?) =
        viewModelScope.launch {
            when (kind) {
                RuleKind.BLOCK -> blocking.block(pattern, comment, sim, time)
                RuleKind.ALLOW -> blocking.allow(pattern, comment, sim, time)
            }
            // Правило меняет вид записей в журнале: пометка о блокировке
            // появляется или исчезает
            refresh()
        }

    override fun editRule(
        oldPattern: String,
        pattern: String,
        kind: RuleKind,
        comment: String?,
        sim: RuleSim,
        time: RuleTime?
    ) =
        viewModelScope.launch {
            blocking.editRule(oldPattern, pattern, kind, comment, sim, time)
            refresh()
        }

    /*
     * Снятие правила. 2.1.0: без «Номер разблокирован» — кнопка
     * и строка списка меняются сами. Было ещё хуже: то же сообщение
     * выходило и при удалении номера из БЕЛОГО списка (BlockListScreen) —
     * «разблокирован» про номер, который как раз перестал быть разрешённым.
     */
    override fun removeRule(pattern: String) = viewModelScope.launch {
        // Пометка в журнале снимается вместе с правилом
        blockedCallLog.forget(pattern)
        blocking.removeRule(pattern)

        Logger.i("Block", "Правило снято: ${Logger.mask(pattern)}")

        refresh()
    }
}
