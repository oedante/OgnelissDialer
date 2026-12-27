package com.ogneliss.dialer.util

/**
 * СРАВНЕНИЕ ТЕКСТА ДЛЯ ПОИСКА БУКВАМИ (1.6.0).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * До 1.6.0 журнал искал только цифрами — T9 на клавиатуре набора. В 1.6.0
 * у панели появилась кнопка «Поиск» с обычной клавиатурой, и запрос
 * буквами («сантехник», «Ольга») должен находить имена и заметки.
 *
 * Сравнение — без учёта регистра и с «ё» = «е»: «Семён» находится
 * по «семен», как в системной книге контактов. Букву «ё» пишут не все,
 * и запрос без неё не должен проигрывать имени с ней — и наоборот.
 *
 * ── Почему посимвольно, а не lowercase() всей строки ───────────────────────
 * lowercase() строки может изменить её длину (турецкая «İ» становится
 * двумя символами), и позиция совпадения разошлась бы с исходной
 * строкой — а по ней подсвечивается найденное в имени (HighlightedName).
 * Посимвольное сравнение держит позиции один к одному.
 */
object TextFold {

    /** Символ для сравнения: строчный, «ё» — как «е». */
    fun fold(c: Char): Char = when (val lower = c.lowercaseChar()) {
        'ё' -> 'е'
        else -> lower
    }

    /**
     * Позиция первого вхождения [query] в [text] без учёта регистра
     * и с «ё» = «е»; −1 — нет. Пустой запрос не находит ничего:
     * «совпадение с пустотой» подсветило бы пустой кусок.
     */
    fun indexOf(text: String, query: String, from: Int = 0): Int {
        if (query.isEmpty() || query.length > text.length) return -1
        outer@ for (i in from.coerceAtLeast(0)..text.length - query.length) {
            for (j in query.indices) {
                if (fold(text[i + j]) != fold(query[j])) continue@outer
            }
            return i
        }
        return -1
    }

    /** Есть ли [query] в [text] — разбор у [indexOf]. */
    fun contains(text: String?, query: String): Boolean =
        text != null && indexOf(text, query) >= 0

    /**
     * Запрос — текст, а не номер: в нём есть буквы. Цифры и знаки набора
     * («+», «*», «#») ищутся как раньше — по T9 и номеру.
     */
    fun isTextQuery(query: String): Boolean = query.any { it.isLetter() }

    /*
     * НЕСКОЛЬКО СЛОВ В ЛЮБОМ ПОРЯДКЕ (2.10.9, письмо пользователя: «когда
     * после имени начинать набирать фамилию, пишет, что контакт не найден»).
     *
     * Запрос «Иван Пет» искался одной подстрокой и находил «Иван Петров»,
     * но не «Петров Иван» — а в какой форме имя хранится в книге, человек
     * не помнит и помнить не должен. Теперь каждое слово запроса — начало
     * своего, отдельного слова имени, порядок любой: «иван пет», «пет иван»,
     * «и п». Слов в запросе не меньше двух (одно ищет indexOf); возвращаются
     * совпавшие куски — для подсветки; null — не подходит.
     */
    fun wordPrefixRanges(text: String?, query: String): List<IntRange>? {
        if (text == null) return null
        val tokens = query.split(SEPARATOR).filter { it.isNotEmpty() }
        if (tokens.size !in 2..MAX_WORDS) return null
        val words = SEPARATOR.findAll(text).let { seps ->
            val list = mutableListOf<IntRange>()
            var start = 0
            for (sep in seps) {
                if (sep.range.first > start) list += start until sep.range.first
                start = sep.range.last + 1
            }
            if (start < text.length) list += start until text.length
            // Дальше восьми слов — уже не имя; и перебор остаётся коротким
            list.take(MAX_WORDS)
        }
        if (words.size < tokens.size) return null
        val chosen = IntArray(tokens.size)

        fun prefixOf(word: IntRange, token: String): Boolean =
            token.length <= word.last - word.first + 1 &&
                token.indices.all { fold(text[word.first + it]) == fold(token[it]) }

        // Неудачи запоминаются (слово запроса × занятые слова): перебор короткий
        val failed = HashSet<Int>()
        fun assign(t: Int, used: Int): Boolean {
            if (t == tokens.size) return true
            val key = t * (1 shl MAX_WORDS) + used
            if (key in failed) return false
            for (w in words.indices) {
                if (used and (1 shl w) != 0) continue
                if (!prefixOf(words[w], tokens[t])) continue
                chosen[t] = w
                if (assign(t + 1, used or (1 shl w))) return true
            }
            failed += key
            return false
        }

        if (!assign(0, 0)) return null
        return tokens.indices
            .map { words[chosen[it]].first.let { start -> start until start + tokens[it].length } }
            .sortedBy { it.first }
    }

    /**
     * Все слова запроса есть в тексте — в любом порядке, каждое началом слова (2.11.14).
     * Для поиска по настройкам и вопросам: «тема тёмная» и «звонок отмена» находят то же,
     * что «тёмная тема» и «отмена звонка». Одна подстрока целиком — тоже совпадение
     * (середина слова: «домлен» → «Уведомления»), как в [contains].
     */
    fun containsWords(text: String, query: String): Boolean {
        if (contains(text, query)) return true
        val tokens = query.split(SEPARATOR).filter { it.isNotEmpty() }
        return tokens.size > 1 && tokens.all { token ->
            var at = indexOf(text, token)
            while (at > 0 && text[at - 1].isLetterOrDigit()) at = indexOf(text, token, at + 1)
            at >= 0
        }
    }

    private const val MAX_WORDS = 8

    /** Разделитель слов: всё, что не буква и не цифра. */
    private val SEPARATOR = Regex("[^\\p{L}\\p{N}]+")

    /**
     * Насколько хорошо имя подходит к запросу — для порядка выдачи:
     * 0 — имя начинается с запроса, 1 — с него начинается слово в имени
     * («петр» → «Иван Петров»), 2 — совпадение внутри слова, 3 — нет
     * совпадения. Смотрятся все вхождения: в «Иван Ванин» запрос «ван»
     * сначала встречается внутри «Иван», но «Ванин» с него начинается.
     */
    fun rank(name: String, query: String): Int {
        var best = 3
        var at = indexOf(name, query)
        while (at >= 0 && best > 0) {
            val r = when {
                at == 0 -> 0
                !name[at - 1].isLetterOrDigit() -> 1
                else -> 2
            }
            if (r < best) best = r
            at = indexOf(name, query, at + 1)
        }
        return best
    }
}
