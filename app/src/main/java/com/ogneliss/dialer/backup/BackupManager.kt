package com.ogneliss.dialer.backup

import com.ogneliss.dialer.concurrency.suspendRunCatching

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.ogneliss.dialer.BuildConfig
import com.ogneliss.dialer.data.NotesRepository
import com.ogneliss.dialer.data.SpamMarksRepository
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.data.RulesRepository
import com.ogneliss.dialer.data.db.AppDatabase
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.SpeedDialStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * РЕЗЕРВНОЕ КОПИРОВАНИЕ ПОЛЬЗОВАТЕЛЬСКИХ ДАННЫХ.
 *
 * ── Зачем это нужно именно нам ─────────────────────────────────────────────
 * В манифесте стоит allowBackup="false", и облачное копирование Android
 * для нас отключено намеренно — мы обещали, что данные не покидают устройство.
 * Обратная сторона: при смене телефона пользователь потеряет заметки, метки
 * и списки блокировки. Ручной экспорт закрывает эту дыру, не нарушая обещания:
 * файл создаёт сам пользователь и сам решает, куда его положить.
 *
 * ── Формат ─────────────────────────────────────────────────────────────────
 * Обычный JSON, человекочитаемый, с версией схемы. Не проприетарный формат
 * и не зашифрованный архив: пользователь должен иметь возможность открыть
 * файл и убедиться, что там нет ничего лишнего. Это часть доверия.
 *
 * ── Что НЕ попадает в резервную копию ──────────────────────────────────────
 * Журнал вызовов и контакты. Они принадлежат системным провайдерам Android
 * и восстанавливаются самим Android при переносе устройства.
 * Дублировать их означало бы создать файл с чужими персональными данными,
 * чего мы делать не хотим.
 *
 * ── Как файл выбирается ────────────────────────────────────────────────────
 * Через Storage Access Framework (системный диалог выбора файла).
 * Разрешения на доступ ко всему хранилищу приложению не нужны —
 * пользователь сам указывает конкретный файл. Это и требование Play,
 * и минимально необходимый доступ.
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notes: NotesRepository,
    private val spamMarks: SpamMarksRepository,
    private val rules: RulesRepository,
    private val speedDial: SpeedDialStore,
    private val db: AppDatabase
) {

    private companion object {
        const val TAG = "Backup"
        const val FILE_NAME_PREFIX = "ogneliss-backup"
    }

    /** Имя файла по умолчанию с датой — чтобы копии не перезаписывали друг друга. */
    fun suggestedFileName(): String {
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date())
        return "$FILE_NAME_PREFIX-$date.json"
    }

    /**
     * Записывает резервную копию в выбранный пользователем файл.
     * @return true при успехе
     */
    suspend fun export(target: Uri): Boolean = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val json = buildJson()
            context.contentResolver.openOutputStream(target)?.use { out ->
                out.write(json.toString(2).toByteArray())
            } ?: error("Не удалось открыть файл для записи")
            Logger.i(TAG, "Резервная копия сохранена")
            true
        }.getOrElse {
            Logger.e(TAG, "Ошибка при создании резервной копии", it)
            false
        }
    }

    /** Прочитать и проверить файл, ничего не меняя; null — это не копия приложения (2.12.4). */
    suspend fun read(source: Uri): ImportPlan? = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val bytes = context.contentResolver.openInputStream(source)?.use { readLimited(it) }
            val content = bytes?.decodeToString()?.let { BackupFile.parse(it) }
            if (content == null) {
                Logger.w(TAG, "Выбранный файл — не резервная копия приложения")
                return@suspendRunCatching null
            }
            val noted = notes.all.first().keys
            val marked = spamMarks.snapshot().mapTo(HashSet()) { it.e164 }
            val ruled = rules.all.first().mapTo(HashSet()) { it.pattern }
            val digits = speedDial.entries.first().mapTo(HashSet()) { it.digit }
            val replaced = content.notes.count { it.e164 in noted } + content.marks.count { it.e164 in marked } +
                content.rules.count { it.pattern in ruled } + content.speedDial.count { it.digit in digits }
            ImportPlan(content, added = content.size - replaced, replaced = replaced)
        }.getOrElse {
            Logger.e(TAG, "Не удалось прочитать файл копии", it)
            null
        }
    }

    private fun readLimited(input: java.io.InputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > BackupFile.MAX_BYTES) return null
        }
    }

    /**
     * ДОБАВИТЬ прочитанное к текущим данным. Того, чего в файле нет, не трогает; совпавшее
     * перезаписывает. Заметки, отметки и правила — одной транзакцией: сбой посередине не оставит
     * половину (2.12.4). Быстрый набор — в другом хранилище, одной записью после них.
     */
    suspend fun apply(plan: ImportPlan): Boolean = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val content = plan.content
            db.withTransaction {
                content.notes.forEach { notes.save(it.e164, it.note, it.tags, it.customLabel) }
                // Дата отметки — из копии, а не сегодняшняя: разбор в restore()
                content.marks.forEach { spamMarks.restore(it) }
                content.rules.forEach { r ->
                    rules.add(r.pattern, if (r.isAllow) RuleKind.ALLOW else RuleKind.BLOCK, r.comment, r.sim, r.time)
                }
            }
            speedDial.assignAll(content.speedDial)
            Logger.i(TAG, "Резервная копия восстановлена: ${content.size}, пропущено ${content.skipped}")
            true
        }.getOrElse {
            Logger.e(TAG, "Ошибка при восстановлении резервной копии", it)
            false
        }
    }

    // ── Сборка JSON ────────────────────────────────────────────────────────

    private suspend fun buildJson(): JSONObject {
        val root = JSONObject()
        root.put("schemaVersion", BackupFile.SCHEMA_VERSION)
        root.put("appVersion", BuildConfig.VERSION_NAME)
        root.put("createdAt", System.currentTimeMillis())

        // Заметки и метки
        val notesArray = JSONArray()
        notes.all.first().values.forEach { n ->
            notesArray.put(JSONObject().apply {
                put("e164", n.e164)
                put("note", n.note)
                put("tags", JSONArray(n.tags))
                put("label", n.customLabel ?: JSONObject.NULL)
            })
        }
        root.put("notes", notesArray)

        /*
         * ОТМЕТКИ «СПАМ» И «МОШЕННИКИ» — ОТДЕЛЬНЫМ МАССИВОМ.
         *
         * С 1.1.1 они не внутри заметок. Без этого массива перенос
         * на новый телефон молча терял бы все отметки: заметки бы
         * восстановились, а номера мошенников снова звонили бы.
         *
         * Версия формата не поднимается: массив новый, и старая
         * программа его просто пропустит, а не упадёт.
         */
        val marksArray = JSONArray()
        spamMarks.snapshot().forEach { m ->
            marksArray.put(JSONObject().apply {
                put("e164", m.e164)
                put("type", m.type.key)
                put("markedAt", m.markedAt)
            })
        }
        root.put("spamMarks", marksArray)

        // Чёрный и белый списки
        val rulesArray = JSONArray()
        rules.all.first().forEach { r ->
            rulesArray.put(JSONObject().apply {
                put("pattern", r.pattern)
                put("kind", r.kind)
                put("comment", r.comment ?: JSONObject.NULL)
                // 2.9.22: для какой SIM правило (RuleSim.key); в старой копии поля нет — обе
                put("sim", r.sim.key)
                // 2.9.22: время действия (RuleTime), минуты от полуночи; нет — всегда
                r.time?.let { t ->
                    put("from", t.fromMinute)
                    put("to", t.toMinute)
                }
            })
        }
        root.put("rules", rulesArray)

        // Быстрый набор
        val speedArray = JSONArray()
        speedDial.entries.first().forEach { e ->
            speedArray.put(JSONObject().apply {
                put("digit", e.digit)
                put("number", e.number)
                put("name", e.name ?: JSONObject.NULL)
            })
        }
        root.put("speedDial", speedArray)

        return root
    }
}
