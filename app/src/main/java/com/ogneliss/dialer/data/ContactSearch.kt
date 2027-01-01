package com.ogneliss.dialer.data

import com.ogneliss.dialer.settings.SortOrder
import com.ogneliss.dialer.t9.T9Engine
import com.ogneliss.dialer.util.DialDigits
import com.ogneliss.dialer.util.TextFold

/**
 * ПОИСК ПО КОНТАКТАМ И ЖУРНАЛУ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧИСТАЯ ФУНКЦИЯ БЕЗ ЗАВИСИМОСТЕЙ
 * ══════════════════════════════════════════════════════════════════════════
 * Принимает списки, возвращает списки. Ни Android, ни репозиториев,
 * ни состояния — поэтому проверяется тестами полностью.
 *
 * Пока поиск жил во ViewModel, протестировать его было нельзя: пришлось бы
 * поднимать весь граф зависимостей ради проверки, что «5546» находит
 * «Клинова». А это самая часто используемая функция приложения —
 * она срабатывает на каждое нажатие цифры.
 *
 * ── Два вида результатов ───────────────────────────────────────────────────
 * Контакты и записи журнала ищутся отдельно и показываются раздельно.
 * Смешивать их нельзя: один человек встречался бы дважды — как контакт
 * и как запись о звонке, — и пользователь не понял бы, почему.
 *
 * ── Совпадение по номеру ищется как подстрока ──────────────────────────────
 * Человек часто помнит середину или окончание номера: «который на 0512».
 * Поиск только по началу отсёк бы этот сценарий, хотя он не реже,
 * чем набор с первой цифры.
 * ══════════════════════════════════════════════════════════════════════════
 */
object ContactSearch {

    /** Результат поиска: два независимых списка. */
    data class Result(
        val contacts: List<Contact>,
        val callLog: List<CallLogGroup>
    ) {
        val isEmpty: Boolean get() = contacts.isEmpty() && callLog.isEmpty()

        companion object {
            val EMPTY = Result(emptyList(), emptyList())
        }
    }

    /**
     * @param query введённые цифры — поиск по T9 и номеру; если в запросе
     *   есть буквы — поиск по тексту имени и заметки (1.6.0, разбор
     *   у searchText). Знаки набора без цифр («+», «*») не ищут ничего
     * @param order порядок выдачи контактов
     */
    /**
     * @param notes заметки пользователя — по ним тоже ищем
     */
    fun search(
        contacts: List<Contact>,
        callLog: List<CallLogGroup>,
        query: String,
        order: SortOrder,
        notes: Map<String, NumberNote> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): Result {
        if (TextFold.isTextQuery(query)) return searchText(contacts, callLog, query.trim(), notes, order, nowMillis)

        val digits = query.filter { it.isDigit() }
        if (digits.isEmpty()) return Result.EMPTY

        val matchedContacts = contacts.filter { contact -> matches(contact, digits, notes) }

        // Порядок выдачи важен не меньше самого поиска: если нужный
        // контакт не первый, пользователь набирает ещё цифры,
        // то есть поиск не сэкономил ни одного нажатия
        val ranked = rank(matchedContacts, callLog, digits, order, nowMillis)

        val matchedLog = callLog.filter { logMatchesT9(it, digits, notes) }

        // 2.8.5: записи журнала — по качеству совпадения и выбранному порядку (rankLog)
        return Result(ranked, rankLog(matchedLog, order) { group -> t9Tier(group, digits, notes) })
    }

    /*
     * ПОРЯДОК НАЙДЕННЫХ ЗАПИСЕЙ ЖУРНАЛА (2.8.5, форум: «настройки поиска в журнале
     * не влияют на результаты… вхождения в середину слова показываются выше, чем
     * вхождения с начала слова»). Было: записи журнала шли как в журнале — по дате
     * звонка, без учёта совпадения и настройки «Порядок результатов».
     *
     * Стало: «По алфавиту» — по имени (без имени — в конце), остальное — сначала
     * качество совпадения (0 — с начала имени, 1 — с начала слова или номера,
     * 2 — в середине слова или в заметке), внутри — выбранный порядок:
     * «Частые» — по числу звонков, «Недавние» и «По релевантности» — свежие выше.
     */
    internal fun rankLog(
        groups: List<CallLogGroup>,
        order: SortOrder,
        tier: (CallLogGroup) -> Int
    ): List<CallLogGroup> {
        if (groups.size <= 1) return groups
        return when (order) {
            SortOrder.ALPHABET -> groups.sortedWith(
                compareBy<CallLogGroup> { it.displayName.isNullOrBlank() }
                    .thenBy { it.displayName.orEmpty().lowercase() }
                    .thenByDescending { it.lastDate }
            )
            SortOrder.FREQUENCY -> groups.sortedWith(
                compareBy(tier).thenByDescending<CallLogGroup> { it.count }.thenByDescending { it.lastDate }
            )
            SortOrder.RECENCY, SortOrder.RELEVANCE -> groups.sortedWith(
                compareBy(tier).thenByDescending<CallLogGroup> { it.lastDate }
            )
        }
    }

    /**
     * Качество совпадения записи журнала при наборе цифрами (разбор у rankLog).
     * 2.10.9: имя и фамилия подряд — как начало слова; внутри слова — ниже
     * начала слова (было — наравне с ним).
     */
    private fun t9Tier(group: CallLogGroup, digits: String, notes: Map<String, NumberNote>): Int {
        val quality = group.displayName?.let { SearchRanker.t9Quality(digits, it) } ?: SearchRanker.NO_MATCH
        return when {
            quality == SearchRanker.NAME_START -> 0
            quality == SearchRanker.WORD_START -> 1
            DialDigits.matches(group.number, digits) -> 1
            else -> 2
        }
    }

    /** Качество совпадения записи журнала при поиске буквами (разбор у rankLog). */
    private fun textTier(group: CallLogGroup, query: String): Int =
        textQuality(group.displayName, query).coerceAtMost(2)

    /*
     * СОВПАДЕНИЕ ИМЕНИ (2.10.9): одно слово или подстрока, как раньше, либо
     * имя и фамилия вместе в любом порядке — T9Engine.wordPrefixRanges и
     * TextFold.wordPrefixRanges, разбор там. Общие для поиска, догрузки
     * журнала (SearchPart.hasMatches) и экрана контактов: расхождение дало
     * бы «не найдено» там, где совпадение есть.
     */

    /** Имя совпадает с набранными цифрами. */
    fun nameMatchesT9(name: String?, digits: String): Boolean =
        name != null && (T9Engine.matchIndex(digits, name) >= 0 || T9Engine.wordPrefixRanges(digits, name) != null)

    /** Имя совпадает с запросом буквами. */
    fun nameMatchesText(name: String?, query: String): Boolean =
        TextFold.contains(name, query) || TextFold.wordPrefixRanges(name, query) != null

    /** Качество совпадения буквами — шкала SearchRanker (0 лучше, 3 — нет). */
    internal fun textQuality(name: String?, query: String): Int {
        if (name == null) return SearchRanker.NO_MATCH
        val single = TextFold.rank(name, query)
        if (single == SearchRanker.NAME_START) return single
        return if (TextFold.wordPrefixRanges(name, query) != null) SearchRanker.NAME_START else single
    }

    /**
     * СОВПАДЕНИЕ КОНТАКТА: ИМЯ, НОМЕР ИЛИ ЗАМЕТКА.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ЗАМЕТКА ЗДЕСЬ ТОЖЕ НУЖНА
     * ══════════════════════════════════════════════════════════════════════
     * По заметкам искали только в журнале. Но человек не различает,
     * где лежит номер — в книге или в истории звонков: он помнит
     * «я записывал что-то про сантехника» и набирает.
     *
     * Если сантехник заведён контактом, но заметка привязана к номеру,
     * поиск его не находил. Причём именно тогда, когда заметка нужнее
     * всего: имя вроде «Иван» ничего не говорит через полгода,
     * а «сантехник» говорит.
     *
     * ── Как ищем ───────────────────────────────────────────────────────────
     * Заметка привязана к номеру, у контакта их может быть несколько —
     * проверяем каждый. Совпадение по любому означает совпадение
     * контакта: это один человек.
     */
    private fun matches(
        contact: Contact,
        digits: String,
        notes: Map<String, NumberNote>
    ): Boolean {
        if (nameMatchesT9(contact.displayName, digits)) return true
        // 2.6.0: организация — по началу слова (разбор у orgMatchesT9)
        if (orgMatchesT9(contact, digits)) return true

        return contact.numbers.any { number ->
            if (DialDigits.matches(number.value, digits)) return@any true

            val note = notes[number.e164]?.note ?: return@any false
            T9Engine.matchIndex(digits, note) >= 0
        }
    }

    /**
     * НОМЕРА НАЙДЕННОГО КОНТАКТА: на какой звонить (2.12.4). Первый — в строке и под трубкой.
     *
     * Было: в строке и в звонке всегда первый номер контакта. Набрали цифры рабочего — нашёлся
     * человек с мобильным, и трубка звонила на мобильный.
     *
     * Набранное есть ровно в одном номере — он и нужен, остальные не возвращаются. Человек найден
     * по имени (цифры — это буквы T9) или совпало несколько — вернутся все, выбирать ему.
     */
    fun numbersFor(contact: Contact, query: String): List<PhoneNumber> {
        val all = contact.numbers
        if (all.size < 2 || TextFold.isTextQuery(query)) return all
        val digits = query.filter { it.isDigit() }
        if (digits.isEmpty() || nameMatchesT9(contact.displayName, digits)) return all
        val hits = all.filter { DialDigits.matches(it.value, digits) }
        return if (hits.size == 1) hits else hits + (all - hits.toSet())
    }

    /**
     * Ранжирование через SearchRanker.
     *
     * Сигналы берутся из журнала: сколько раз звонили и когда в последний.
     * Контакт без единого звонка не выпадает из выдачи — за него говорит
     * качество совпадения имени.
     */
    private fun rank(
        matched: List<Contact>,
        callLog: List<CallLogGroup>,
        digits: String,
        order: SortOrder,
        nowMillis: Long
    ): List<Contact> {
        if (matched.size <= 1) return matched
        val stats = callStats(callLog)
        return SearchRanker.rankBy(matched, digits, order, nowMillis) { contact ->
            // Номер, который начинается с набранного, — для прибавки за начало номера
            val number = contact.numbers.firstOrNull {
                T9Engine.normalizeNumber(it.value).startsWith(digits)
            } ?: contact.numbers.firstOrNull()
            candidate(contact, stats, number)
        }
            // Контакты без номера в конец: позвонить им нельзя,
            // но и терять нельзя — у контакта может быть только почта
            .sortedBy { it.numbers.isEmpty() }
    }

    /*
     * ЗВОНКИ КОНТАКТА — ПО ВСЕМУ ЖУРНАЛУ И ВСЕМ ЕГО НОМЕРАМ (2.10.9, письмо
     * пользователя: «даже если недавно разговаривали, нужный контакт в конце
     * списка»).
     *
     * Было: число звонков и последний звонок брались из ОДНОЙ группы журнала
     * по номеру (associateBy) — а групп у номера много: журнал группирует
     * звонки подряд или по дням, и оставалась последняя из списка, то есть
     * самая СТАРАЯ. Свежий разговор в счёт не шёл. И смотрелся только
     * основной номер контакта: звонки на второй не учитывались вовсе.
     *
     * Стало: по каждому номеру — сумма звонков всех групп и самый поздний
     * звонок; у контакта — по всем его номерам.
     */
    private class CallStats(var count: Int = 0, var last: Long = 0L)

    private fun callStats(callLog: List<CallLogGroup>): Map<String, CallStats> {
        val stats = HashMap<String, CallStats>()
        for (group in callLog) {
            if (group.e164.isBlank()) continue
            val s = stats.getOrPut(group.e164) { CallStats() }
            s.count += group.count
            if (group.lastDate > s.last) s.last = group.lastDate
        }
        return stats
    }

    private fun candidate(
        contact: Contact,
        stats: Map<String, CallStats>,
        number: PhoneNumber? = contact.numbers.firstOrNull(),
        quality: Int = -1
    ): SearchRanker.Candidate {
        var count = 0
        var last = 0L
        contact.numbers.asSequence().map { it.e164 }.filter { it.isNotBlank() }.distinct().forEach { e164 ->
            stats[e164]?.let {
                count += it.count
                if (it.last > last) last = it.last
            }
        }
        return SearchRanker.Candidate(
            displayName = contact.displayName,
            number = number?.value.orEmpty(),
            e164 = number?.e164.orEmpty(),
            callCount = count,
            lastCallDate = last,
            starred = contact.starred,
            quality = quality
        )
    }

    /**
     * ПОИСК БУКВАМИ (1.6.0).
     *
     * ══════════════════════════════════════════════════════════════════════
     * ЗАЧЕМ
     * ══════════════════════════════════════════════════════════════════════
     * С 1.6.0 у журнала есть кнопка «Поиск» с обычной клавиатурой
     * (вариант «Б» обзора интерфейса). T9 на ней бессмыслен: человек
     * печатает «сантехник» буквами и ждёт найти и контакт, и заметку
     * к номеру, который в книгу не заносили.
     *
     * ── Что сравнивается ───────────────────────────────────────────────────
     * Имя и заметка — подстрокой, без учёта регистра, «ё» = «е»
     * (TextFold). Номер — нет: в запросе с буквами цифры номера не ищут,
     * для номера есть клавиатура набора.
     *
     * ── Порядок ────────────────────────────────────────────────────────────
     * Тот же счёт, что при наборе цифрами (SearchRanker, 2.10.9): качество
     * совпадения — имя с запроса или имя и фамилия вместе (буквы, в отличие
     * от цифр, однозначны), начало другого
     * слова («петр» → «Иван Петров»), середина слова, — плюс избранное,
     * частота и давность звонков. Было: качество строго первым, потом
     * избранное и частота, давности не было вовсе.
     */
    private fun searchText(
        contacts: List<Contact>,
        callLog: List<CallLogGroup>,
        query: String,
        notes: Map<String, NumberNote>,
        order: SortOrder = SortOrder.RELEVANCE,
        nowMillis: Long = System.currentTimeMillis()
    ): Result {
        if (query.isEmpty()) return Result.EMPTY

        val matched = contacts.filter { contactMatchesText(it, query, notes) }
        val matchedLog = callLog.filter { logMatchesText(it, query, notes) }
        return Result(
            rankText(matched, callLog, query, order, nowMillis),
            rankLog(matchedLog, order) { group -> textTier(group, query) }
        )
    }

    /** Порядок выдачи при поиске буквами: разбор у searchText. */
    private fun rankText(
        matched: List<Contact>,
        callLog: List<CallLogGroup>,
        query: String,
        order: SortOrder = SortOrder.RELEVANCE,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Contact> {
        if (matched.size <= 1) return matched
        // 2.10.9: звонки — по всему журналу и всем номерам (разбор у callStats)
        val stats = callStats(callLog)
        val candidates = matched.map { candidate(it, stats, quality = textQuality(it.displayName, query)) }
        val byIndex = matched.indices.toList()
        val c = { i: Int -> candidates[i] }
        val quality = compareBy<Int> { c(it).quality }
        // 2.8.5: «Порядок результатов» и при поиске буквами (было — всегда по релевантности)
        val sorted = when (order) {
            SortOrder.ALPHABET -> byIndex.sortedBy { matched[it].displayName.lowercase() }
            SortOrder.FREQUENCY -> byIndex.sortedWith(
                quality.thenByDescending { c(it).callCount }.thenBy { matched[it].displayName.lowercase() }
            )
            SortOrder.RECENCY -> byIndex.sortedWith(
                quality.thenByDescending { c(it).lastCallDate }.thenBy { matched[it].displayName.lowercase() }
            )
            SortOrder.RELEVANCE -> SearchRanker.rankBy(byIndex, "", order, nowMillis, c)
        }
        return sorted.map { matched[it] }
    }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * ОРГАНИЗАЦИЯ (2.6.0)
     * ══════════════════════════════════════════════════════════════════════
     * Форум, oleg_p: «добавить поиск по организации — для деловых контактов
     * это важно». Человек помнит «кто-то из Газпромбанка», а не имя
     * менеджера. Ищутся название, отдел и должность (Contact.company).
     *
     * Буквами — подстрокой, как имя. Цифрами (T9 на клавиатуре набора) —
     * только с начала слова: «4276» находит «Газпромбанк», но цифры внутри
     * длинного названия не всплывают подсказками, пока набирают номер.
     * Совпавшие только организацией идут после совпавших именем: у них нет
     * прибавки за совпадение имени (SearchRanker, TextFold.rank).
     */

    /** Совпадает ли организация с запросом буквами. */
    fun orgMatchesText(contact: Contact, query: String): Boolean =
        TextFold.contains(contact.company, query) ||
            TextFold.contains(contact.department, query) ||
            TextFold.contains(contact.jobTitle, query)

    private fun orgMatchesT9(contact: Contact, digits: String): Boolean =
        sequenceOf(contact.company, contact.department, contact.jobTitle)
            .filter { it.isNotBlank() }
            .flatMap { it.split(NON_WORD).asSequence() }
            .any { word -> word.isNotEmpty() && T9Engine.matchIndex(digits, word) == 0 }

    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    /**
     * СОВПАДЕНИЕ В ПОИСКЕ ЭКРАНА «КОНТАКТЫ» (2.6.0).
     *
     * Было: только имя — «0512» и «сантехник» ничего не находили, хотя
     * поиск по клавиатуре набора находит и номер, и заметку. Теперь то же,
     * что там: имя, организация, заметка к номеру; запрос из одних цифр
     * (и знаков набора) — ещё и номер, подстрокой, как DialDigits:
     * «8961…» и «+7961…» — один номер.
     */
    fun matchesListQuery(
        contact: Contact,
        query: String,
        notes: Map<String, NumberNote> = emptyMap()
    ): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        if (nameMatchesText(contact.displayName, q)) return true
        if (orgMatchesText(contact, q)) return true
        if (contact.numbers.any { TextFold.contains(notes[it.e164]?.note, q) }) return true
        if (TextFold.isTextQuery(q)) return false
        val digits = q.filter { it.isDigit() }
        return digits.isNotEmpty() && contact.numbers.any { DialDigits.matches(it.value, digits) }
    }

    /*
     * НАШЛОСЬ ЛИ ЧТО-НИБУДЬ — до ранжирования (2.12.4, ревью 16): по ответу решается, догружать
     * ли журнал. Условия — те же, что у самого поиска. Было: своя копия условий, без заметок:
     * найденное по заметке журнал всё равно догружало до конца.
     */
    fun anyContact(contacts: List<Contact>, query: String, notes: Map<String, NumberNote>): Boolean {
        if (TextFold.isTextQuery(query)) return query.trim().let { q -> contacts.any { contactMatchesText(it, q, notes) } }
        val digits = query.filter { it.isDigit() }
        // Без цифр искать нечего — и догружать тоже
        return digits.isEmpty() || contacts.any { matches(it, digits, notes) }
    }

    fun anyLog(callLog: List<CallLogGroup>, query: String, notes: Map<String, NumberNote>): Boolean {
        if (TextFold.isTextQuery(query)) return query.trim().let { q -> callLog.any { logMatchesText(it, q, notes) } }
        val digits = query.filter { it.isDigit() }
        return digits.isEmpty() || callLog.any { logMatchesT9(it, digits, notes) }
    }

    private fun contactMatchesText(contact: Contact, query: String, notes: Map<String, NumberNote>): Boolean =
        nameMatchesText(contact.displayName, query) ||
            contact.numbers.any { TextFold.contains(notes[it.e164]?.note, query) } ||
            orgMatchesText(contact, query)

    private fun logMatchesText(group: CallLogGroup, query: String, notes: Map<String, NumberNote>): Boolean =
        nameMatchesText(group.displayName, query) || TextFold.contains(notes[group.e164]?.note, query)

    private fun logMatchesT9(group: CallLogGroup, digits: String, notes: Map<String, NumberNote>): Boolean {
        val nameMatches = nameMatchesT9(group.displayName, digits)

        /*
         * ПОИСК ПО ЗАМЕТКАМ.
         *
         * Тот же T9-механизм, что для имён: заметка — обычный текст,
         * и набор «34275» находит «доставка» так же, как нашёл бы
         * фамилию.
         *
         * Это делает заметки полноценной заменой контактам: человек
         * помнит «я записывал что-то про доставку», набирает несколько
         * цифр и находит номер, не заводя контакт в книге.
         */
        val noteMatches = notes[group.e164]?.note
            ?.let { T9Engine.matchIndex(digits, it) >= 0 } ?: false

        /*
         * Сравнение через DialDigits: «8961…» и «+7961…» — один
         * и тот же номер, и поиск обязан так считать. Разбор —
         * в самом DialDigits.
         */
        return nameMatches || noteMatches || DialDigits.matches(group.number, digits)
    }
}
