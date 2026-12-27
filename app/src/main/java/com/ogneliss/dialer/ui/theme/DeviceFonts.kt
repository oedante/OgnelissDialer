package com.ogneliss.dialer.ui.theme

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.ogneliss.dialer.log.Logger
import java.io.File

/**
 * ШРИФТЫ ТЕЛЕФОНА И СВОЙ ФАЙЛ (2.11.13).
 *
 * Форум: «добавить возможность использовать системные шрифты или которые установлены
 * на телефоне». «Системный» (по умолчанию) уже берёт шрифт, выбранный в настройках
 * телефона, — у Samsung, Xiaomi и других свой. Здесь — остальные шрифты, что лежат
 * в системе (Noto Serif, Roboto, шрифты оболочки производителя), и свой файл .ttf или
 * .otf. Приложение их не распространяет: читает файлы телефона или копию файла,
 * который человек выбрал сам, — лицензионных условий у приложения не появляется.
 *
 * ── Список ─────────────────────────────────────────────────────────────────
 * Android 10+ — SystemFonts.getAvailableFonts() (и шрифты оболочки, и обновляемые);
 * раньше — файлы /system/fonts. Семейство и начертание — из самого файла (2.12.0, FontFile);
 * не прочиталось — по имени файла до «-»: «NotoSerif-Bold.ttf» → «Noto Serif». В список — только семейства с буквами образца (латиница и буквы
 * языка приложения, R.string.ui_font_sample): шрифты письменностей (арабский, тайский…),
 * значки и эмодзи русский или английский текст не наберут. Сборники .ttc — нет:
 * это CJK на десятки мегабайт.
 *
 * ── Начертания ────────────────────────────────────────────────────────────
 * Хранится путь обычного (Regular) файла. При сборке семейства рядом ищутся файлы
 * того же семейства с весом в имени (Medium, Bold…) — полужирный тогда настоящий,
 * а не дорисованный. Вариативный файл (2.12.0) — один на всю насыщенность: из него берутся
 * и обычное, и полужирное, в том числе у своего файла. Нет ни того, ни другого — Compose
 * дорисует сам.
 *
 * ── Битый или пропавший файл ──────────────────────────────────────────────
 * Каждый файл проверяется сборкой Typeface до того, как попадёт в FontFamily: файл,
 * который не читается, Compose уронил бы при первой отрисовке текста. Нет файла
 * (шрифт удалили, обновилась прошивка, настройки перенесли на другой телефон) —
 * семейства нет, интерфейс — системным шрифтом, молча (только журнал).
 */
object DeviceFonts {

    private const val TAG = "DeviceFonts"

    /** Шрифт телефона в списке: подпись и путь обычного начертания. */
    data class Entry(val name: String, val path: String)

    /** Шрифты телефона с буквами [sample], по алфавиту. Долго — только не на главном потоке. */
    fun list(sample: String): List<Entry> {
        val files = fontFiles().filter { it.extension.lowercase() in EXTENSIONS }
        return files.groupBy { familyKey(it) }
            .mapNotNull { (key, group) ->
                val regular = group.minByOrNull { file ->
                    // Вариативный — раньше: в нём есть и обычное начертание, и полужирное
                    val off = if (infoOf(file)?.weights?.contains(400) == true) 0 else kotlin.math.abs(weightOf(file).weight - 400) * 2 + 2
                    off + if (isItalic(file)) 1 else 0
                }
                    ?: return@mapNotNull null
                if (!covers(regular, sample)) return@mapNotNull null
                Entry(key, regular.absolutePath)
            }
            .distinctBy { it.name }
            .sortedBy { it.name.lowercase() }
    }

    /** Подпись файла шрифта: «Noto Serif»; для своего файла — имя без расширения. */
    fun nameOf(path: String?): String? = path?.let { familyKey(File(it)) }

    /**
     * Семейство для интерфейса: [path] и (для шрифта телефона) соседние начертания.
     * null — файла нет или он не читается: интерфейс — системным шрифтом.
     */
    fun family(path: String?, siblings: Boolean): FontFamily? {
        val main = path?.let(::File)?.takeIf { usable(it) } ?: run {
            if (path != null) Logger.w(TAG, "Файл шрифта не читается, оставлен системный")
            return null
        }
        val fonts = mutableListOf<Font>()
        fonts += fontsOf(main)
        if (siblings) {
            val key = familyKey(main)
            val stem = stemOf(main)
            main.parentFile?.listFiles()
                // Сначала по имени: заголовки двухсот файлов системы ради темы не читаются
                ?.filter { it != main && it.extension.lowercase() in EXTENSIONS && stemOf(it) == stem && familyKey(it) == key }
                ?.filter { usable(it) }
                ?.forEach { fonts += fontsOf(it) }
        }
        // Два файла с одним весом и наклоном — Compose взял бы первый; дубли не нужны
        return FontFamily(fonts.distinctBy { (it.weight to it.style) })
    }

    /**
     * Начертания из одного файла: у вариативного — все, что есть на оси (Compose сам ставит
     * её по насыщенности из Font), у обычного — одно.
     */
    internal fun weightsOf(file: File): List<FontWeight> {
        val axis = infoOf(file)?.weights ?: return listOf(weightOf(file))
        return VARIABLE_WEIGHTS.filter { it.weight in axis }.ifEmpty { listOf(weightOf(file)) }
    }

    private fun fontsOf(file: File): List<Font> = weightsOf(file).map { Font(file, it, styleOf(file)) }

    /** Насыщенность, которая встречается в оформлении (Type.kt). */
    private val VARIABLE_WEIGHTS =
        listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

    /*
     * Заголовок файла — один раз на запуск: подписи и начертания спрашивают его и из вёрстки.
     * Файлы не меняются: системные — до обновления прошивки, свой — под новым именем.
     */
    private val infos = java.util.concurrent.ConcurrentHashMap<String, FontFile>()
    private val UNKNOWN = FontFile(null, null, false, null)

    private fun infoOf(file: File): FontFile? =
        infos.getOrPut(file.absolutePath) { FontFile.read(file) ?: UNKNOWN }.takeIf { it !== UNKNOWN }

    /**
     * Свой файл: копия в папке приложения (fonts/ui_<время>.ttf), прежняя копия удаляется.
     * null — не шрифт или не прочитался.
     */
    fun import(context: Context, uri: Uri): String? {
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        val ext = name?.substringAfterLast('.', "")?.lowercase()?.takeIf { it in EXTENSIONS } ?: "ttf"
        // Имя файла — из имени, что выбрал человек: по нему подпись под вариантом
        val base = name?.substringBeforeLast('.')?.replace(Regex("[^\\p{L}\\p{N} _-]"), "")?.take(60)
            ?.takeIf { it.isNotBlank() } ?: "font"
        val target = File(dir, "ui_${System.currentTimeMillis()}_$base.$ext")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } != null
        }.getOrDefault(false)
        if (!copied || !usable(target)) {
            Logger.w(TAG, "Выбранный файл — не шрифт или не прочитан")
            target.delete()
            return null
        }
        dir.listFiles()?.filter { it != target && it.name.startsWith("ui_") }?.forEach { it.delete() }
        return target.absolutePath
    }

    /** Подпись своего файла: имя, которое выбрал человек, без служебного «ui_<время>_». */
    fun importedName(path: String?): String? =
        path?.let { File(it).nameWithoutExtension.replace(Regex("^ui_\\d+_"), "") }

    private val EXTENSIONS = setOf("ttf", "otf")

    private fun fontFiles(): List<File> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                return android.graphics.fonts.SystemFonts.getAvailableFonts()
                    .mapNotNull { it.file }
                    .distinct()
            }.onFailure { Logger.w(TAG, "Список шрифтов системы не получен", it) }
        }
        return File("/system/fonts").listFiles()?.toList().orEmpty()
    }

    private fun usable(file: File): Boolean =
        file.isFile && file.canRead() && runCatching { Typeface.Builder(file).build() != null }.getOrDefault(false)

    /**
     * Есть ли в шрифте буквы образца. Android 10+ — сам шрифт без запасных (CustomFallbackBuilder
     * без setSystemFallback): иначе hasGlyph нашёл бы буквы в Roboto. Раньше так проверить
     * нельзя — отсеиваются шрифты письменностей по имени (Noto Sans Arabic, Noto Sans Thai…).
     */
    private fun covers(file: File, sample: String): Boolean {
        val letters = sample.filter { it.isLetter() }.toSet()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return runCatching {
                val font = android.graphics.fonts.Font.Builder(file).build()
                val family = android.graphics.fonts.FontFamily.Builder(font).build()
                val typeface = Typeface.CustomFallbackBuilder(family).build()
                val paint = Paint().apply { this.typeface = typeface }
                letters.all { paint.hasGlyph(it.toString()) }
            }.getOrDefault(false)
        }
        val key = familyKey(file).replace(" ", "")
        return usable(file) && !(key.startsWith("Noto") && key !in LEGACY_NOTO) &&
            !key.contains("Emoji") && !key.contains("Symbol")
    }

    private val LEGACY_NOTO = setOf("NotoSerif", "NotoSans", "NotoSansMono")

    /** Семейство: как назвал себя файл; иначе — по имени файла. */
    private fun familyKey(file: File): String =
        if (file.name.startsWith("ui_")) importedName(file.absolutePath).orEmpty() else infoOf(file)?.family ?: prettyName(stemOf(file))

    /** «NotoSerif-BoldItalic.ttf» → «NotoSerif»; «Roboto[wght].ttf» → «Roboto». */
    private fun stemOf(file: File): String =
        file.nameWithoutExtension.substringBefore('-').substringBefore('[').substringBefore('_')
            .ifBlank { file.nameWithoutExtension }

    /** «NotoSerif» → «Noto Serif», «SECRobotoLight» → «SEC Roboto Light». */
    private fun prettyName(key: String): String =
        key.replace(Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"), " ").trim()

    /** Начертание из имени файла: «-Bold», «-SemiBoldItalic»; нет пометки — обычное. */
    private fun style(file: File): String =
        file.nameWithoutExtension.substringAfter('-', "").lowercase()

    private fun isItalic(file: File): Boolean = infoOf(file)?.italic == true || style(file).contains("italic")

    private fun styleOf(file: File): FontStyle = if (isItalic(file)) FontStyle.Italic else FontStyle.Normal

    private fun weightOf(file: File): FontWeight {
        infoOf(file)?.weight?.let { return FontWeight(it) }
        val s = style(file).replace("italic", "")
        return when {
            s.contains("thin") || s.contains("hairline") -> FontWeight.Thin
            s.contains("extralight") || s.contains("ultralight") -> FontWeight.ExtraLight
            s.contains("light") -> FontWeight.Light
            s.contains("semibold") || s.contains("demibold") -> FontWeight.SemiBold
            s.contains("extrabold") || s.contains("ultrabold") -> FontWeight.ExtraBold
            s.contains("bold") -> FontWeight.Bold
            s.contains("medium") -> FontWeight.Medium
            s.contains("black") || s.contains("heavy") -> FontWeight.Black
            else -> FontWeight.Normal
        }
    }
}
