package com.ogneliss.dialer.t9

/**
 * Двухалфавитный T9 (RU + EN) по раскладке, привычной пользователям ExDialer:
 * 2 ABC/АБВГ, 3 DEF/ДЕЖЗ, 4 GHI/ИЙКЛ, 5 JKL/МНОП,
 * 6 MNO/РСТУ, 7 PQRS/ФХЦЧ, 8 TUV/ШЩЪЫ, 9 WXYZ/ЬЭЮЯ.
 */
object T9Engine {

    private val map: Map<Char, Char> = buildMap {
        fun bind(digit: Char, letters: String) = letters.forEach { put(it, digit) }
        bind('2', "abcабвг")
        bind('3', "defдежзё")
        bind('4', "ghiийкл")
        bind('5', "jklмноп")
        bind('6', "mnoрсту")
        bind('7', "pqrsфхцч")
        bind('8', "tuvшщъы")
        bind('9', "wxyzьэюя")
        put('0', '0'); put(' ', '0')
    }

    /** Переводит имя в цифровую строку: "Андрей" -> "236337" */
    fun toDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            val d = map[ch]
            if (d != null) sb.append(d) else if (ch.isDigit()) sb.append(ch)
        }
        return sb.toString()
    }

    fun normalizeNumber(number: String): String = number.filter { it.isDigit() }

    /**
     * Возвращает индекс начала совпадения в исходном тексте (для подсветки) или -1.
     * Приоритет — совпадение с началом любого слова.
     */
    /**
     * КЭШ ПЕРЕВОДА ИМЁН В ЦИФРЫ.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Перевод имени в последовательность цифр — посимвольный обход
     * с поиском по таблице раскладки. Сам по себе он дёшев, но при
     * поиске выполняется для КАЖДОГО контакта на КАЖДУЮ введённую цифру.
     *
     * При тысяче контактов и наборе из пяти цифр это пять тысяч
     * переводов одних и тех же имён — а имена между нажатиями
     * не меняются.
     *
     * ── Почему ограничен ───────────────────────────────────────────────────
     * Телефонная книга редко превышает пару тысяч записей, но полагаться
     * на это нельзя: у людей с корпоративными аккаунтами бывает
     * и больше. 2048 покрывает подавляющее большинство книг целиком,
     * а при переполнении вытесняется самая давняя запись — она
     * с наибольшей вероятностью не участвует в текущем поиске.
     *
     * ── Про потокобезопасность ─────────────────────────────────────────────
     * Поиск идёт в фоновом потоке, индексация T9 — в другом. Доступ
     * синхронизирован: блокировка короткая, а чтение из map несопоставимо
     * дешевле повторного перевода.
     */
    private const val DIGITS_CACHE_SIZE = 2048

    private val digitsCache = object : LinkedHashMap<String, String>(
        DIGITS_CACHE_SIZE, 0.75f, /* accessOrder = */ true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) =
            size > DIGITS_CACHE_SIZE
    }

    private val cacheLock = Any()

    /** Перевод с кэшированием. Для разовых вызовов используйте toDigits. */
    fun toDigitsCached(text: String): String {
        if (text.length > MAX_CACHED_LENGTH) return toDigits(text)

        synchronized(cacheLock) { digitsCache[text] }?.let { return it }
        val result = toDigits(text)
        synchronized(cacheLock) { digitsCache[text] = result }
        return result
    }

    /**
     * Длиннее этого не кэшируем: длинные строки встречаются редко
     * и занимали бы место в кэше без пользы.
     */
    private const val MAX_CACHED_LENGTH = 64

    /** Сброс кэша. Нужен при смене языка: раскладка может отличаться. */
    fun clearCache() {
        synchronized(cacheLock) { digitsCache.clear() }
    }

    fun matchIndex(query: String, name: String): Int {
        if (query.isEmpty()) return 0
        val words = words(name)

        for ((offset, word) in words) {
            if (toDigitsCached(word).startsWith(query)) return offset
        }
        val idx = toDigitsCached(name).indexOf(query)
        return if (idx >= 0) nameIndexOf(name, idx) else -1
    }

    /** Слова имени с их началом в строке: буквы и цифры подряд. */
    internal fun words(name: String): List<Pair<Int, String>> {
        val words = mutableListOf<Pair<Int, String>>()
        var start = -1
        name.forEachIndexed { i, c ->
            if (c.isLetterOrDigit()) { if (start == -1) start = i }
            else if (start != -1) { words += start to name.substring(start, i); start = -1 }
        }
        if (start != -1) words += start to name.substring(start)
        return words
    }

    /*
     * ИМЯ И ФАМИЛИЯ ПОДРЯД (2.10.9, письмо пользователя: «когда после имени
     * начинать набирать фамилию, пишет, что контакт не найден»).
     *
     * ══════════════════════════════════════════════════════════════════════
     * ЧТО БЫЛО НЕ ТАК
     * ══════════════════════════════════════════════════════════════════════
     * matchIndex ищет набранное внутри ОДНОГО слова или в цифрах всего
     * имени, где пробел — «0». Набрав «Иван» и продолжив фамилию без нуля,
     * человек получал «не найдено»; так же — набрав фамилию, когда в книге
     * имя стоит первым («Петр…» при «Иван Петров»).
     *
     * ── Как теперь ─────────────────────────────────────────────────────────
     * Набранное делится на начала РАЗНЫХ слов имени в любом порядке: «Ив»
     * + «Пет», «Петр» + «Ив». Слов не меньше двух (одно — это matchIndex),
     * «0» между частями можно набрать, можно нет. Возвращаются совпавшие
     * куски имени — для подсветки; null — так не складывается.
     *
     * ── Почему не по одной букве ───────────────────────────────────────────
     * Цифра — это три-четыре буквы, и «две цифры = два инициала» нашли бы
     * половину книги. Поэтому каждая часть, кроме последней, — не короче
     * двух цифр: «Ив» + «П» находит, «И» + «П» — нет. И такое совпадение
     * в выдаче идёт как начало слова, а не имени (SearchRanker.t9Quality):
     * цифры неоднозначны, «4225» — это и «Иван», и «Ива» + «П».
     *
     * Перебор с запоминанием неудач (позиция в наборе × занятые слова):
     * слов не больше MAX_WORDS, так что состояний — сотни, а не перебор
     * всех разбиений.
     */
    fun wordPrefixRanges(query: String, name: String): List<IntRange>? {
        if (query.length < MIN_PART + 1) return null
        val words = words(name).take(MAX_WORDS)
        if (words.size < 2) return null
        val digits = words.map { toDigitsCached(it.second) }
        val failed = HashSet<Int>()
        val picks = IntArray(query.length)
        val lengths = IntArray(query.length)
        var used = 0

        fun search(pos: Int, mask: Int, depth: Int): Boolean {
            if (pos == query.length) {
                if (depth < 2) return false
                used = depth
                return true
            }
            val key = pos * (1 shl MAX_WORDS) + mask
            if (key in failed) return false
            // «0» между частями — пробел, его можно набрать
            if (depth > 0 && query[pos] == '0' && search(pos + 1, mask, depth)) return true
            for (w in words.indices) {
                if (mask and (1 shl w) != 0) continue
                val d = digits[w]
                var common = 0
                while (common < d.length && pos + common < query.length && d[common] == query[pos + common]) common++
                for (k in common downTo 1) {
                    if (k < MIN_PART && pos + k < query.length) continue
                    picks[depth] = w
                    lengths[depth] = k
                    if (search(pos + k, mask or (1 shl w), depth + 1)) return true
                }
            }
            failed += key
            return false
        }

        if (!search(0, 0, 0)) return null
        return (0 until used).mapNotNull { i ->
            val (offset, word) = words[picks[i]]
            val last = charOfDigit(word, lengths[i] - 1)
            if (last < 0) null else offset..offset + last
        }.sortedBy { it.first }
    }

    /** Сколько слов имени смотрит wordPrefixRanges: дальше — уже не имя. */
    private const val MAX_WORDS = 8

    /** Самая короткая часть, кроме последней (разбор у wordPrefixRanges). */
    private const val MIN_PART = 2

    /** Позиция в слове символа, давшего цифру номер [digitIndex]; −1 — нет. */
    private fun charOfDigit(word: String, digitIndex: Int): Int = nameIndexOf(word, digitIndex)

    /*
     * ПОЗИЦИЯ В ИМЕНИ ПО ПОЗИЦИИ В ЦИФРАХ (2.9.13, техдолг, этап 1.3).
     *
     * Было: совпадение в середине слова возвращалось позицией в цифровой
     * строке. Знаки без цифры (дефис, точка, скобка) в цифры не попадают,
     * поэтому после них позиции расходились: у «Ab-cde» по «33» подсвечивалось
     * «cd» вместо «de». Нашёл перебор в InvariantsTest.
     *
     * Стало: шагаем по имени и считаем символы, которые дают цифру, —
     * так же, как toDigits. Считается только при найденном совпадении.
     */
    private fun nameIndexOf(name: String, digitIndex: Int): Int {
        var seen = 0
        name.forEachIndexed { i, ch ->
            if (map[ch.lowercaseChar()] != null || ch.isDigit()) {
                if (seen == digitIndex) return i
                seen++
            }
        }
        return -1
    }
}
