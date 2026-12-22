package com.ogneliss.dialer.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.ogneliss.dialer.di.IoDispatcher
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.sms.VCard
import com.ogneliss.dialer.sms.VCardFile
import com.ogneliss.dialer.sms.VCards
import com.ogneliss.dialer.util.PermissionGuard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ИМПОРТ КОНТАКТОВ ИЗ ФАЙЛА .vcf (2.11.11).
 *
 * Форум, пользователь с 4PDA: «Как из .vcf файла восстановить контакты?» — он удалил
 * системные «Контакты», а файл открывали только они. Теперь файл открывает приложение:
 * из проводника и «Поделиться» (намерения VIEW и SEND, AndroidManifest), из меню
 * «Контактов» и из «Настроек → Данные».
 *
 * Два прохода по файлу:
 *  1. [read] — список визиток без фото (быстро и без снимков в памяти) и какие из них
 *     уже есть в контактах (ContactImportPlan). Фото читается только у первой визитки:
 *     файл с одной визиткой открывается сразу в редакторе, с фото.
 *  2. [import] — отмеченные визитки по номеру в файле, уже с фото, пачками в книгу.
 * Файл не копируется: доступ к нему, выданный намерением или окном выбора файла, держится,
 * пока открыто приложение, — оба прохода идут за эти минуты.
 *
 * Ошибки — в журнал, без сообщений (правило владельца 08.11.2026): файл не читается —
 * экран импорта говорит это сам (нужно действие человека: открыть файл снова); пачка
 * не записалась — её контакты пишутся по одному, не записавшиеся пропускаются.
 */
@Singleton
class ContactImportRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
    private val edit: ContactEditRepository
) {

    /** Визитка файла: [index] — её место в файле (номер блока, VCardFile.blocks). Строка списка экрана. */
    @Immutable
    data class Entry(val index: Int, val card: VCard, val duplicate: Boolean = false)

    class Preview(
        val fileName: String?,
        val entries: List<Entry>,
        /** Фото первой визитки (квадрат JPEG) — для файла с одной визиткой; иначе null. */
        val singlePhoto: ByteArray?
    )

    private companion object {
        const val TAG = "ContactImport"
        /** Операций в пачке: провайдер контактов принимает не больше 500. */
        const val MAX_OPS = 400
        /** Контактов в пачке: ход записи на экране — не реже. */
        const val MAX_CONTACTS = 50
    }

    /** Список визиток файла; null — файл не прочитался. */
    suspend fun read(uri: Uri): Preview? = withContext(io) {
        runCatching {
            val entries = ArrayList<Entry>()
            var firstPhoto: ByteArray? = null
            var unreadable = 0
            forEachBlock(uri) { index, block ->
                val parsed = VCards.parseWithPhoto(block, withPhoto = entries.isEmpty())
                if (parsed == null) {
                    unreadable++
                } else {
                    if (entries.isEmpty()) firstPhoto = parsed.photo
                    entries += Entry(index, parsed.card)
                }
            }
            val duplicates = ContactImportPlan.duplicates(entries.map { it.card }, existing())
            Logger.i(
                TAG,
                "Файл прочитан: визиток ${entries.size}, уже в контактах ${duplicates.count { it }}, не разобрано $unreadable"
            )
            Preview(
                fileName = fileName(uri),
                entries = entries.mapIndexed { i, e -> e.copy(duplicate = duplicates[i]) },
                singlePhoto = firstPhoto?.takeIf { entries.size == 1 }?.let(ContactPhotos::fromBytes)
            )
        }.getOrElse {
            Logger.w(TAG, "Файл визиток не прочитался", it)
            null
        }
    }

    /**
     * Записать визитки с номерами [indices] в [account]. [onProgress] — сколько из
     * отмеченных обработано. Возвращает, сколько контактов добавлено.
     */
    suspend fun import(
        uri: Uri,
        account: ContactAccount,
        indices: Set<Int>,
        onProgress: (Int) -> Unit
    ): Int = withContext(io) {
        if (!PermissionGuard.canWriteContacts(context)) return@withContext 0
        val writer = BatchWriter(account)
        runCatching {
            forEachBlock(uri) { index, block ->
                if (index !in indices) return@forEachBlock
                val parsed = VCards.parseWithPhoto(block)
                if (parsed == null) {
                    writer.skip()
                } else {
                    val draft = VCardContact.draft(parsed.card, { 0L }, emptyPhoneRow = false)
                    val rows = edit.newContactRows(draft, VCardContact.extraRows(parsed.card))
                    writer.add(rows, parsed.photo?.let(ContactPhotos::fromBytes))
                }
                onProgress(writer.done)
            }
            writer.flush()
            onProgress(writer.done)
        }.onFailure { Logger.w(TAG, "Импорт прерван: файл перестал читаться", it) }
        Logger.i(TAG, "Импорт: добавлено ${writer.added} из ${indices.size}, аккаунт ${account.kind}")
        writer.added
    }

    /** Пачки записи: контакт — запись и её строки; фото — после, ему нужен id записи. */
    private class Pending(val rows: List<RowValue>, val photo: ByteArray?)

    private inner class BatchWriter(private val account: ContactAccount) {
        private val pending = ArrayList<Pending>()
        private var ops = 0
        var added = 0
            private set
        var done = 0
            private set

        fun skip() {
            done++
        }

        fun add(rows: List<RowValue>, photo: ByteArray?) {
            if (pending.isNotEmpty() && (ops + rows.size + 1 > MAX_OPS || pending.size >= MAX_CONTACTS)) flush()
            pending += Pending(rows, photo)
            ops += rows.size + 1
        }

        fun flush() {
            if (pending.isEmpty()) return
            val batch = pending.toList()
            pending.clear()
            ops = 0
            val written = runCatching { write(batch) }.getOrElse { e ->
                Logger.w(TAG, "Пачка из ${batch.size} не записалась — по одному", e)
                batch.sumOf { one -> runCatching { write(listOf(one)) }.getOrElse { 0 } }
            }
            added += written
            done += batch.size
        }

        private fun write(batch: List<Pending>): Int {
            val list = ArrayList<ContentProviderOperation>()
            val rawAt = batch.map { p ->
                list.size.also { edit.addNewContactOps(list, account, p.rows) }
            }
            val results = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, list)
            var written = 0
            batch.forEachIndexed { i, p ->
                val rawId = results.getOrNull(rawAt[i])?.uri?.let(ContentUris::parseId) ?: return@forEachIndexed
                written++
                p.photo?.let { edit.writePhoto(rawId, it) }
            }
            return written
        }
    }

    /** Блоки визиток файла по порядку, с их номером; кодировка — по началу файла. */
    private fun forEachBlock(uri: Uri, action: (Int, String) -> Unit) {
        val stream = context.contentResolver.openInputStream(uri) ?: error("Файл не открылся")
        BufferedInputStream(stream, 64 * 1024).use { input ->
            input.mark(VCardFile.SNIFF_BYTES + 1)
            val head = readHead(input)
            input.reset()
            input.bufferedReader(VCardFile.charsetOf(head)).useLines { lines ->
                VCardFile.blocks(lines).forEachIndexed(action)
            }
        }
    }

    private fun readHead(input: InputStream): ByteArray {
        val buffer = ByteArray(VCardFile.SNIFF_BYTES)
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n < 0) break
            read += n
        }
        return buffer.copyOf(read)
    }

    /** Номера и имена контактов книги — для пометки «Уже есть»; без разрешения — пусто. */
    private fun existing(): ContactImportPlan.Existing {
        if (!PermissionGuard.canReadContacts(context)) return ContactImportPlan.Existing.NONE
        val phones = HashSet<String>()
        val names = HashSet<String>()
        val resolver = context.contentResolver
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null
            )?.use { c -> while (c.moveToNext()) ContactImportPlan.phoneKey(c.getString(0).orEmpty())?.let(phones::add) }
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null
            )?.use { c -> while (c.moveToNext()) ContactImportPlan.nameKey(c.getString(0).orEmpty())?.let(names::add) }
        }.onFailure { Logger.w(TAG, "Контакты для сравнения не прочитались", it) }
        return ContactImportPlan.Existing(phones, names)
    }

    private fun fileName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment
}
