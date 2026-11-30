package com.ogneliss.dialer.ui.screens

/**
 * ПОЛИТИКА И УСЛОВИЯ — АБЗАЦАМИ, А НЕ СЫРЫМ ТЕКСТОМ (2.9.29, техдолг, этап 7, обзор окон А13).
 *
 * Файлы `assets/legal/{ru,en}/privacy_policy.txt` и `terms_of_use.txt` — те же, что на сайте:
 * строки в них перенесены по ширине около 80 знаков, а таблица «какие данные и покидают ли
 * устройство» записана строками с отступом и колонками через три пробела. Экран показывал файл
 * как есть: фразы разрезаны посередине, таблица — «--- --- ---». Файлы не правим (их правят и для
 * сайта), а разбираем здесь, без библиотек:
 *
 *  - пустая строка разделяет группы;
 *  - строка, продолжающая фразу (предыдущая не кончается на . ! ? : ; а эта начинается со строчной
 *    буквы или цифры), склеивается с предыдущей;
 *  - первая короткая строка группы из нескольких строк («Кратко», «1. Кто мы») — заголовок;
 *  - группа строк с отступом, где есть колонки через три и больше пробелов, — таблица;
 *    первая — шапка, строка из «---» пропускается.
 *
 * Чистый Kotlin — проверяется тестом (LegalTextTest).
 */
internal object LegalText {

    sealed interface Block {
        data class Heading(val text: String) : Block
        data class Paragraph(val text: String) : Block
        /** Строка таблицы; [header] — шапка таблицы (те же колонки) или null. */
        data class TableRow(val cells: List<String>, val header: List<String>?) : Block
    }

    private val COLUMN_GAP = Regex("\\s{3,}")
    private val NUMBERED = Regex("^\\d+(\\.\\d+)*\\.?\\s+\\S.*")
    private const val HEADING_MAX = 70

    fun blocks(text: String): List<Block> {
        val out = mutableListOf<Block>()
        groups(text).forEach { group ->
            if (group.all { it.startsWith(" ") } && group.any { COLUMN_GAP.containsMatchIn(it.trim()) }) {
                table(group, out)
                return@forEach
            }
            var lines = group
            if (lines.size > 1 && isHeading(lines.first())) {
                out += Block.Heading(lines.first().trim())
                lines = lines.drop(1)
            }
            joinWrapped(lines).forEach { out += Block.Paragraph(it) }
        }
        return out
    }

    private fun groups(text: String): List<List<String>> {
        val result = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        text.replace("\r", "").lines().forEach { line ->
            if (line.isBlank()) {
                if (current.isNotEmpty()) result += current
                current = mutableListOf()
            } else current += line.trimEnd()
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun isHeading(line: String): Boolean {
        val t = line.trim()
        if (t.length > HEADING_MAX) return false
        return NUMBERED.matches(t) || t.last() !in ".,:;!?"
    }

    private fun joinWrapped(lines: List<String>): List<String> {
        val out = mutableListOf<String>()
        lines.map { it.trim() }.forEach { line ->
            val prev = out.lastOrNull()
            val continues = prev != null && prev.last() !in ".!?:;" &&
                (line.first().isLowerCase() || line.first().isDigit())
            if (continues) out[out.lastIndex] = "$prev $line" else out += line
        }
        return out
    }

    private fun table(group: List<String>, out: MutableList<Block>) {
        var header: List<String>? = null
        group.forEach { line ->
            val cells = line.trim().split(COLUMN_GAP).map { it.trim() }.filter { it.isNotEmpty() }
            // Черта под шапкой — «--- --- ---»: только дефисы и пробелы
            if (cells.isEmpty() || line.all { it == '-' || it.isWhitespace() }) return@forEach
            if (header == null) header = cells else out += Block.TableRow(cells, header)
        }
    }
}
