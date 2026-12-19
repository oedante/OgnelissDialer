package com.ogneliss.dialer.data

import com.ogneliss.dialer.settings.SortOrder
import com.ogneliss.dialer.t9.T9Engine

/**
 * РАНЖИРОВАНИЕ РЕЗУЛЬТАТОВ ПОИСКА.
 *
 * ── Почему порядок важнее, чем кажется ─────────────────────────────────────
 * При T9-поиске по трём цифрам находятся десятки контактов. Нужный обычно
 * один, и он должен быть первым — иначе пользователь набирает ещё цифры,
 * то есть поиск не сэкономил ему ни одного нажатия.
 *
 * До этого результаты выдавались в порядке телефонной книги, то есть
 * по алфавиту. «Абрамов», которому не звонили никогда, оказывался выше
 * «Любимой», которой звонят ежедневно.
 *
 * Настройка порядка сортировки существовала в Prefs, но нигде
 * не применялась — очередная настройка без эффекта.
 *
 * ── Что такое «релевантность» ──────────────────────────────────────────────
 * Комбинация трёх сигналов, а не один:
 *
 *   1. КАЧЕСТВО СОВПАДЕНИЯ. Совпадение с начала имени сильнее, чем
 *      с середины: набирая «526», человек обычно имеет в виду «Клинов»,
 *      а не «Александр Клин».
 *   2. ЧАСТОТА. С кем звонили чаще, тот и нужен вероятнее.
 *   3. ДАВНОСТЬ. Недавний собеседник вероятнее давнего, даже если
 *      суммарно звонков меньше.
 *
 * Один сигнал работает плохо: только по частоте наверх лезет служба
 * такси, только по давности — случайный вчерашний номер.
 */
object SearchRanker {

    /** Найденный контакт с сигналами для ранжирования. */
    data class Candidate(
        val displayName: String,
        val number: String,
        val e164: String,
        /** Число вызовов с этим номером. */
        val callCount: Int = 0,
        /** Время последнего вызова; 0 — звонков не было. */
        val lastCallDate: Long = 0,
        val starred: Boolean = false,
        /**
         * Качество совпадения имени, если его уже знает вызывающий
         * (поиск буквами, 2.10.9): 0 — с начала имени или имя и фамилия
         * вместе, 1 — с начала другого слова, 2 — внутри слова, 3 — имя
         * не совпало (нашлось по организации или заметке). −1 — считать
         * по T9 из запроса.
         */
        val quality: Int = -1
    )

    /**
     * Вес совпадения с начала слова.
     * Такое совпадение почти всегда и есть искомое.
     */
    private const val PREFIX_MATCH_BONUS = 1000.0

    /*
     * ВЕС СОВПАДЕНИЯ С НАЧАЛА ДРУГОГО СЛОВА (2.10.9, письмо пользователя:
     * «даже если недавно разговаривали, нужный контакт в конце списка»).
     *
     * Было: всё, что не с начала имени, получало половину — 500, наравне
     * с совпадением внутри слова. Набирая имя, человек находил всех, у кого
     * имя стоит первым, а нужного «Петрова Ивана» — ниже них: разницу в 500
     * не перекрывали ни свежий звонок (до 90), ни частота (около 90 у сотни
     * звонков).
     *
     * Стало: начало другого слова — почти как начало имени (разница 50:
     * при прочих равных имя первым всё же выше), а внутри слова — 400.
     * Свежий собеседник теперь обгоняет тёзку, которому не звонили.
     */
    private const val WORD_START_BONUS = 950.0
    private const val INSIDE_WORD_BONUS = 400.0

    /** Вес избранного: пользователь уже отметил, что человек важен. */
    private const val STARRED_BONUS = 500.0

    /** Насколько сильно частота влияет на позицию. */
    private const val FREQUENCY_WEIGHT = 20.0

    /** Окно, в котором давность ещё что-то значит. */
    private const val RECENCY_WINDOW_DAYS = 90

    fun rank(
        candidates: List<Candidate>,
        query: String,
        order: SortOrder,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Candidate> = rankBy(candidates, query, order, nowMillis) { it }

    /**
     * То же для любых элементов (2.10.9): контакт ранжируется сам, а не через
     * номер. Раньше выдача собиралась обратно по основному номеру, и два
     * контакта с одним номером путались местами.
     */
    fun <T> rankBy(
        items: List<T>,
        query: String,
        order: SortOrder,
        nowMillis: Long = System.currentTimeMillis(),
        candidate: (T) -> Candidate
    ): List<T> {
        if (items.size <= 1) return items
        val pairs = items.map { it to candidate(it) }
        val sorted = when (order) {
            SortOrder.ALPHABET -> pairs.sortedBy { it.second.displayName.lowercase() }

            SortOrder.FREQUENCY -> pairs.sortedWith(
                compareByDescending<Pair<T, Candidate>> { it.second.callCount }
                    .thenBy { it.second.displayName.lowercase() }
            )

            SortOrder.RECENCY -> pairs.sortedWith(
                compareByDescending<Pair<T, Candidate>> { it.second.lastCallDate }
                    .thenBy { it.second.displayName.lowercase() }
            )

            SortOrder.RELEVANCE -> pairs
                .map { it to score(it.second, query, nowMillis) }
                .sortedByDescending { it.second }
                .map { it.first }
        }
        return sorted.map { it.first }
    }

    /**
     * Оценка кандидата. Больше — выше в списке.
     *
     * Сигналы складываются, а не перемножаются: перемножение обнулило бы
     * вклад качества совпадения для контакта без единого звонка,
     * а именно ему поиск и нужнее всего.
     */
    fun score(candidate: Candidate, query: String, nowMillis: Long): Double {
        var score = 0.0
        val digits = query.filter { it.isDigit() }

        // 1. Качество совпадения
        val quality = when {
            candidate.quality >= 0 -> candidate.quality
            digits.isNotEmpty() -> t9Quality(digits, candidate.displayName)
            else -> NO_MATCH
        }
        score += when (quality) {
            NAME_START -> PREFIX_MATCH_BONUS
            WORD_START -> WORD_START_BONUS
            INSIDE_WORD -> INSIDE_WORD_BONUS
            else -> 0.0
        }
        // Совпадение с началом номера тоже сильный сигнал:
        // человек часто помнит первые цифры
        if (digits.isNotEmpty() && T9Engine.normalizeNumber(candidate.number).startsWith(digits)) {
            score += PREFIX_MATCH_BONUS / 2
        }

        // 2. Избранное
        if (candidate.starred) score += STARRED_BONUS

        // 3. Частота. Логарифм, а не линейная зависимость: разница между
        // 1 и 5 звонками важнее, чем между 100 и 105
        if (candidate.callCount > 0) {
            score += FREQUENCY_WEIGHT * kotlin.math.ln(1.0 + candidate.callCount)
        }

        // 4. Давность в пределах окна
        if (candidate.lastCallDate > 0) {
            val daysAgo = (nowMillis - candidate.lastCallDate) / DAY_MILLIS
            if (daysAgo < RECENCY_WINDOW_DAYS) {
                score += (RECENCY_WINDOW_DAYS - daysAgo).toDouble()
            }
        }

        return score
    }

    /**
     * Качество совпадения имени по T9 (разбор у Candidate.quality).
     * Имя и фамилия, набранные подряд (T9Engine.wordPrefixRanges), — как
     * начало слова: цифры неоднозначны, и «4225» — это и «Иван», и «Ива» +
     * «П»; целое слово с начала надёжнее. Буквами (ContactSearch.textQuality)
     * неоднозначности нет — там это как начало имени.
     */
    fun t9Quality(digits: String, name: String): Int {
        val at = T9Engine.matchIndex(digits, name)
        val single = when {
            at == 0 -> NAME_START
            at > 0 && !name[at - 1].isLetterOrDigit() -> WORD_START
            at > 0 -> INSIDE_WORD
            else -> NO_MATCH
        }
        if (single <= WORD_START) return single
        return if (T9Engine.wordPrefixRanges(digits, name) != null) WORD_START else single
    }

    const val NAME_START = 0
    const val WORD_START = 1
    const val INSIDE_WORD = 2
    const val NO_MATCH = 3

    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
}
