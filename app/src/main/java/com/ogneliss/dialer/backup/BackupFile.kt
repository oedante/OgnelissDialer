package com.ogneliss.dialer.backup

import com.ogneliss.dialer.data.NumberNote
import com.ogneliss.dialer.data.NumberRule
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.data.RuleSim
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.data.SpamMark
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.data.SpeedDialEntry
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * РАЗБОР ФАЙЛА КОПИИ ДО ЗАПИСИ (2.12.4, ревью 14).
 *
 * Было: раздел за разделом читался и тут же записывался; `{}` считался удачным импортом, а
 * неизвестный вид правила становился запретом. Стало: файл проверяется целиком, негодные записи
 * пропускаются и считаются, базу до конца разбора не трогаем.
 */
internal object BackupFile {

    /** Версия формата. Увеличивать при несовместимых изменениях. */
    const val SCHEMA_VERSION = 1

    /** Больше не читаем: копия в тысячу заметок — сотни килобайт. */
    const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_ITEMS = 20_000
    private const val MAX_TEXT = 20_000
    private const val MAX_NUMBER = 64

    class Content(
        val notes: List<NumberNote>,
        val marks: List<SpamMark>,
        val rules: List<NumberRule>,
        val speedDial: List<SpeedDialEntry>,
        /** Записи, которые не прочитать. */
        val skipped: Int
    ) {
        val size get() = notes.size + marks.size + rules.size + speedDial.size
    }

    /** Содержимое или null — файл не копия, от новой версии программы или слишком велик. */
    fun parse(text: String, now: Long = System.currentTimeMillis()): Content? {
        val root = try { JSONObject(text) } catch (_: JSONException) { return null }
        if (root.optInt("schemaVersion", 0) !in 1..SCHEMA_VERSION) return null
        // Раздел другого вида (не список) — файл испорчен или чужой
        if (SECTIONS.any { root.has(it) && root.optJSONArray(it) == null } || SECTIONS.none(root::has)) return null
        if (SECTIONS.sumOf { root.optJSONArray(it)?.length() ?: 0 } > MAX_ITEMS) return null

        var skipped = 0
        fun <T> read(section: String, one: (JSONObject) -> T?): List<T> {
            val array = root.optJSONArray(section) ?: JSONArray()
            return (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let(one) ?: null.also { skipped++ }
            }
        }

        val oldMarks = mutableListOf<SpamMark>()
        val notes = read("notes") { o ->
            val e164 = number(o, "e164") ?: return@read null
            val tags = o.optJSONArray("tags")?.let { t -> (0 until t.length()).map { t.optString(it) } }.orEmpty()
            /*
             * СТАРАЯ КОПИЯ: ОТМЕТКИ ВНУТРИ ЗАМЕТОК. До 1.1.1 «spam» и «fraud» лежали в метках заметки.
             * Они уходят в отметки, в заметке остаются прочие — как у миграции базы 5 → 6.
             */
            when {
                "fraud" in tags -> SpamMarkType.FRAUD
                "spam" in tags -> SpamMarkType.SPAM
                else -> null
            }?.let { oldMarks += SpamMark(e164, it, now) }
            NumberNote(
                e164 = e164,
                note = text(o, "note").orEmpty(),
                // В базе метки — одной строкой через запятую
                tags = tags.filter { it.isNotBlank() && it != "spam" && it != "fraud" && ',' !in it },
                customLabel = text(o, "label")
            )
        }
        val marks = read("spamMarks") { o ->
            val type = SpamMarkType.fromKey(o.optString("type")) ?: return@read null
            SpamMark(number(o, "e164") ?: return@read null, type, o.optLong("markedAt").coerceIn(0, now))
        }
        val rules = read("rules", ::rule)
        val speedDial = read("speedDial") { o ->
            val digit = o.optInt("digit").takeIf { it in 2..9 } ?: return@read null
            SpeedDialEntry(digit, number(o, "number")?.takeIf { '|' !in it } ?: return@read null, text(o, "name")?.replace('|', ' '))
        }
        return Content(
            // Заметка, которая существовала только ради метки, не нужна
            notes = notes.filterNot { it.note.isEmpty() && it.tags.isEmpty() && it.customLabel == null }.lastBy { it.e164 },
            marks = (oldMarks + marks).lastBy { it.e164 },
            rules = rules.lastBy { it.pattern },
            speedDial = speedDial.lastBy { it.digit },
            skipped = skipped
        )
    }

    private fun rule(o: JSONObject): NumberRule? {
        val pattern = number(o, "pattern") ?: return null
        // Вид не наш — пропустить: было — любой неизвестный становился запретом
        val kind = RuleKind.entries.firstOrNull { it.key == o.optString("kind") } ?: return null
        // «*» или «+7*» заблокировали бы всех: редактор правил такого тоже не сохраняет
        if (pattern.any { it == '*' || it == '?' } && RulePattern.parse(pattern) !is RulePattern.Result.Valid) return null
        val sim = when (val key = text(o, "sim")) {
            null -> RuleSim.BOTH
            else -> RuleSim.entries.firstOrNull { it.key == key } ?: return null
        }
        val timed = o.has("from") || o.has("to")
        val time = if (timed) RuleTime.of(o.optInt("from", -1), o.optInt("to", -1)) ?: return null else null
        return NumberRule(pattern, kind.key, text(o, "comment"), sim = sim, time = time)
    }

    private fun number(o: JSONObject, key: String): String? =
        text(o, key)?.takeIf { it.length <= MAX_NUMBER && it.none(Char::isISOControl) }

    private fun text(o: JSONObject, key: String): String? =
        if (o.isNull(key)) null else o.optString(key).trim().take(MAX_TEXT).takeIf { it.isNotEmpty() && it != "null" }

    private fun <T, K> List<T>.lastBy(key: (T) -> K): List<T> = associateBy(key).values.toList()

    private val SECTIONS = listOf("notes", "spamMarks", "rules", "speedDial")
}

/** Что сделает импорт: показывается до записи. */
@androidx.compose.runtime.Immutable
class ImportPlan internal constructor(
    internal val content: BackupFile.Content,
    val added: Int,
    val replaced: Int
) {
    val skipped: Int get() = content.skipped
    val isEmpty: Boolean get() = content.size == 0
}
