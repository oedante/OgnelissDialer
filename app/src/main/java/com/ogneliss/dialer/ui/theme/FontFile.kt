package com.ogneliss.dialer.ui.theme

import androidx.compose.runtime.Immutable
import java.io.File
import java.io.RandomAccessFile

/**
 * ЧТО ФАЙЛ ШРИФТА ГОВОРИТ О СЕБЕ (2.12.0): семейство, насыщенность, наклон, ось насыщенности.
 *
 * Было — по имени файла: «NotoSerif-Bold.ttf» → «Noto Serif», полужирный. У оболочек
 * производителей имена другие: «HarmonyOS_Sans_Light.ttf» давал семейство «HarmonyOS»
 * с начертанием наугад. А вариативный файл (вся насыщенность в одном: Roboto на Android 12+,
 * многие шрифты из сети) выглядел обычным начертанием, и полужирный Compose дорисовывал.
 *
 * Читаются только заголовки (таблицы name, OS/2 и fvar формата OpenType), сам шрифт — нет.
 * Непонятный файл — null: тогда, как раньше, по имени.
 *
 * @Immutable: все поля — val, но IntRange компилятор Compose сам неизменяемым не считает.
 */
@Immutable
internal data class FontFile(
    val family: String?,
    /** Насыщенность 1…1000; null — в файле её нет или она бессмысленна. */
    val weight: Int?,
    val italic: Boolean,
    /** Ось «wght» вариативного шрифта — от и до; null — насыщенность одна. */
    val weights: IntRange?
) {
    companion object {

        fun read(file: File): FontFile? = runCatching {
            RandomAccessFile(file, "r").use { f ->
                val tables = tables(f)
                FontFile(
                    family = tables["name"]?.let { family(f, it) },
                    weight = tables["OS/2"]?.let { f.u16(it.first + 4) }?.takeIf { it in 100..1000 },
                    italic = tables["OS/2"]?.let { f.u16(it.first + 62) and 1 } == 1,
                    weights = tables["fvar"]?.let { weightAxis(f, it.first) }
                )
            }
        }.getOrNull()

        /** Таблица → место и длина. Первые 4 байта — вид файла: TrueType, OpenType CFF. */
        private fun tables(f: RandomAccessFile): Map<String, Pair<Long, Int>> {
            f.seek(0)
            require(f.readInt() in SFNT)
            val count = f.u16(4)
            return (0 until count).associate { i ->
                val at = 12L + 16 * i
                f.text(at, 4, Charsets.ISO_8859_1) to (f.u32(at + 8) to f.u32(at + 12).toInt())
            }
        }

        /**
         * Имя семейства: 16 — общее для всех начертаний, 1 — у старых файлов с начертанием
         * в имени («Roboto Medium»): слова начертания в конце отбрасываются. Английское —
         * раньше прочих: у китайских шрифтов бывают и местные имена.
         */
        private fun family(f: RandomAccessFile, table: Pair<Long, Int>): String? {
            val (start, length) = table
            val storage = start + f.u16(start + 4)
            var best: Pair<Int, String>? = null
            repeat(f.u16(start + 2)) { i ->
                val at = start + 6 + 12L * i
                val id = f.u16(at + 6)
                if (f.u16(at) != WINDOWS || (id != 16 && id != 1)) return@repeat
                val rank = (if (id == 16) 0 else 2) + if (f.u16(at + 4) == ENGLISH) 0 else 1
                if (best?.let { it.first <= rank } == true) return@repeat
                val size = f.u16(at + 8)
                val from = storage + f.u16(at + 10)
                if (size == 0 || from + size > start + length) return@repeat
                f.text(from, size, Charsets.UTF_16BE).trim().takeIf { it.isNotEmpty() }?.let { best = rank to it }
            }
            return best?.second?.let(::withoutStyle)
        }

        internal fun withoutStyle(name: String): String {
            val words = name.split(' ').filter { it.isNotEmpty() }.toMutableList()
            while (words.size > 1 && words.last().lowercase() in STYLE_WORDS) words.removeAt(words.lastIndex)
            return words.joinToString(" ")
        }

        private fun weightAxis(f: RandomAccessFile, start: Long): IntRange? {
            val axes = start + f.u16(start + 4)
            val size = f.u16(start + 10)
            return (0 until f.u16(start + 8)).firstNotNullOfOrNull { i ->
                val at = axes + size.toLong() * i
                // Границы оси — числа 16.16: целая часть — первые два байта
                if (f.text(at, 4, Charsets.ISO_8859_1) == "wght") f.u16(at + 4)..f.u16(at + 12) else null
            }?.takeIf { it.first < it.last }
        }

        private fun RandomAccessFile.u16(at: Long): Int { seek(at); return readUnsignedShort() }
        private fun RandomAccessFile.u16(at: Int): Int = u16(at.toLong())
        private fun RandomAccessFile.u32(at: Long): Long { seek(at); return readInt().toLong() and 0xFFFFFFFFL }
        private fun RandomAccessFile.text(at: Long, size: Int, charset: java.nio.charset.Charset): String {
            seek(at)
            return String(ByteArray(size).also { readFully(it) }, charset)
        }

        private val SFNT = setOf(0x00010000, 0x4F54544F /* OTTO */, 0x74727565 /* true */)
        private const val WINDOWS = 3
        private const val ENGLISH = 0x409
        private val STYLE_WORDS = setOf(
            "thin", "hairline", "extralight", "ultralight", "light", "regular", "normal", "book", "medium",
            "semibold", "demibold", "bold", "extrabold", "ultrabold", "heavy", "black", "italic", "oblique"
        )
    }
}
