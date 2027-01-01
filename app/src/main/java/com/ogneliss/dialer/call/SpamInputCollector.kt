package com.ogneliss.dialer.call

import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import com.ogneliss.dialer.concurrency.Deadline
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.di.IoDispatcher
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

/**
 * СБОРЩИК ДАННЫХ ДЛЯ ПОЛИТИКИ ФИЛЬТРАЦИИ.
 *
 * ── Это самый горячий путь в приложении ────────────────────────────────────
 * Система вызывает CallScreeningService при КАЖДОМ входящем звонке и ждёт
 * ответа ограниченное время (порядка 5 секунд, на части прошивок меньше).
 * Не уложились — вызов проходит без нашего решения, а телефон уже звонит.
 *
 * Отсюда три требования, определившие устройство класса:
 *
 * 1. НИКАКИХ полных выборок. Раньше здесь вызывался contacts.loadAll(),
 *    который читает всю телефонную книгу — тысячи строк курсора плюс
 *    отдельный запрос за адресами почты. На книге в 2000 контактов это
 *    сотни миллисекунд, а на слабом устройстве под нагрузкой — секунды.
 *    Заменено на точечный PhoneLookup: система ищет по индексу.
 *
 * 2. ПАРАЛЛЕЛЬНОЕ чтение. Проверка контактов, правил, системного списка
 *    и меток независимы. Последовательно это сумма задержек, параллельно —
 *    максимум из них.
 *
 * 3. ЖЁСТКИЙ ТАЙМАУТ. Если что-то зависло (провайдер контактов на MIUI
 *    иногда отвечает секундами), лучше отдать решение по неполным данным,
 *    чем не ответить вовсе.
 *
 * ── Принцип при любой ошибке ───────────────────────────────────────────────
 * Пропустить вызов. Молчащий телефон вредит сильнее, чем один принятый
 * спам-звонок, поэтому все catch трактуются в пользу пропуска.
 */
@Singleton
class SpamInputCollector @Inject constructor(
    private val rules: RulesRepository,
    /*
     * Отметки о спаме, а не заметки: с версии 1.1.1 это разные
     * хранилища. Заметка — то, что человек написал себе, и на решение
     * о блокировке она не влияет никак.
     */
    private val marks: SpamMarksRepository,
    private val contacts: ContactsRepository,
    private val systemBlock: SystemBlockRepository,
    private val numberInfo: NumberInfoRepository,
    private val prefs: Prefs,
    /** Тихие часы (1.8.0): звонил ли номер без звука за последние 15 минут. */
    private val blockedCalls: BlockedCallLog,
    @IoDispatcher private val io: CoroutineDispatcher
) {

    private companion object {
        const val TAG = "SpamInput"

        /**
         * Бюджет на сбор данных. Взят с запасом относительно системного
         * лимита: остаток нужен на само решение и на ответ системе.
         */
        const val BUDGET_MS = 1500L
    }

    suspend fun collect(
        number: String?,
        e164: String,
        /** Слот SIM вызова (2.9.8, SpamSimScope); null — неизвестно. */
        simSlot: Int? = null
    ): SpamPolicy.SpamInput {
        val started = System.currentTimeMillis()
        // Все чтения сразу: время сбора — самое медленное из них, а не сумма. Не успело одно —
        // остальные в деле (2.12.4): было — решали совсем без списков
        val reads = Deadline(scope, BUDGET_MS)
        // 2.9.22: правило списка — только своей карты (RuleSim) и своего времени (RuleTime).
        // Минута одна на весь сбор: правилам и тихим часам — одно и то же «сейчас»
        val minuteOfDay = minuteOfDayNow()

        val settings = reads.ask("settings", SpamPolicy.Settings()) { collectSettings() }
        // null — не узнать: «не в книге» и «книга не ответила» — разное
        val known = reads.ask<Boolean?>("contact", null) { if (number == null) false else contacts.isKnownNumber(number) }
        val rule = reads.ask<RuleAnswer?>("rules", null) { RuleAnswer(rules.decide(e164, simSlot, minuteOfDay)) }
        val system = reads.ask("system block", false) { number != null && systemBlock.isBlocked(number) }
        // Повтор нужен только тихим часам; запрос по ключу — дешёвый
        val repeat = reads.ask("repeat", false) {
            e164.isNotBlank() && blockedCalls.silencedQuietlySince(e164, started - QuietHours.REPEAT_WINDOW_MS)
        }
        // Отметка переводится в прежний вид — список ключей: SpamPolicy
        // проверяет «tags содержит spam или fraud», и менять правило
        // решения ради смены хранилища незачем
        val tags = reads.ask("marks", emptyList<String>()) { listOfNotNull(marks.get(e164)?.type?.key) }
        // Свой регион (2.11.13): реестр в памяти — поиск быстрый; своего номера нет — null
        val region = reads.ask<Boolean?>("region", null) {
            val own = prefs.ownNumber.first()
            if (own.isBlank()) null
            else numberInfo.sameRegion(e164, com.ogneliss.dialer.util.PhoneFormatter.toE164(own))
        }

        val inBook = known.answer()
        val decided = rule.answer()
        val input = SpamPolicy.SpamInput(
            number = number,
            e164 = e164,
            isInContacts = inBook == true,
            inAllowList = decided?.kind == RuleKind.ALLOW,
            inBlockList = decided?.kind == RuleKind.BLOCK,
            inSystemBlockList = system.answer(),
            tags = tags.answer(),
            // Категория номера в решении не участвует: платные опасны при исходящем,
            // и предупреждение перед набором — там
            category = NumberCategory.UNKNOWN,
            settings = settings.answer(),
            minuteOfDay = minuteOfDay,
            repeatCall = repeat.answer(),
            simSlot = simSlot,
            sameRegion = region.answer(),
            unsure = inBook == null || decided == null
        )
        Logger.d(TAG, "Данные собраны за ${System.currentTimeMillis() - started} мс")
        return input
    }

    /** Ответ списков: [kind] null — правила нет; сам ответ null — списки не прочитались. */
    private class RuleAnswer(val kind: RuleKind?)

    /** Чтения живут здесь, а не в ждущей их корутине, — разбор у [Deadline]. */
    private val scope = CoroutineScope(SupervisorJob() + io)

    /** Минута суток по часам телефона — в его часовом поясе (2.9.22: общий расчёт в RuleTime). */
    private fun minuteOfDayNow(): Int = com.ogneliss.dialer.data.RuleTime.minuteOf(System.currentTimeMillis())

    /** Настройки читаются одним заходом, тоже параллельно. */
    private suspend fun collectSettings(): SpamPolicy.Settings = coroutineScope {
        val hidden = async { safe("blockHidden", false) { prefs.flow(SwitchSetting.BLOCK_HIDDEN).first() } }
        val unknown = async {
            safe("blockNotInContacts", false) { prefs.flow(SwitchSetting.BLOCK_NOT_IN_CONTACTS).first() }
        }
        val regions = async { safe("blockOtherRegions", false) { prefs.flow(SwitchSetting.BLOCK_OTHER_REGIONS).first() } }
        val tagged = async { safe("blockTaggedSpam", true) { prefs.flow(SwitchSetting.BLOCK_TAGGED_SPAM).first() } }
        val quiet = async { safe("quietHours", QuietHours.OFF) { prefs.quietHours.first() } }
        val quietCustom = async { safe("quietCustom", QuietHours.DEFAULT_CUSTOM) { prefs.quietCustom.first() } }
        val scope = async { safe("spamSimScope", SpamSimScope.ALL) { prefs.spamSimScope.first() } }
        // 2.9.12: свои правила SIM 2 — для «Свои для каждой SIM»; не прочитались — общие
        val sim2 = async { safe<SpamPolicy.Settings?>("spamSim2Rules", null) { prefs.spamSim2Rules.first() } }

        val simScope = scope.await()
        SpamPolicy.Settings(
            blockHidden = hidden.await(),
            blockNotInContacts = unknown.await(),
            blockOtherRegions = regions.await(),
            blockTaggedSpam = tagged.await(),
            quietHours = quiet.await(),
            quietCustom = quietCustom.await(),
            simScope = simScope,
            // Регион — одно правило на обе карты: свой номер у человека один
            sim2 = if (simScope == SpamSimScope.SEPARATE) sim2.await()?.copy(blockOtherRegions = regions.await()) else null
        )
    }

    /**
     * Обёртка: сбой при чтении не должен приводить к блокировке вызова.
     * Отмену корутины (таймаут) пробрасываем дальше — её глотать нельзя,
     * иначе withTimeout перестанет работать.
     */
    private suspend inline fun <T> safe(what: String, fallback: T, block: suspend () -> T): T =
        try {
            block()
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (t: Throwable) {
            Logger.w(TAG, "Не удалось прочитать «$what», беру значение по умолчанию", t)
            fallback
        }
}
