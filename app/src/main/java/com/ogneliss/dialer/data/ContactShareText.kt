package com.ogneliss.dialer.data

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * КОНТАКТ ТЕКСТОМ В SMS (2.11.13, форум: «отправить контакт в SMS, как в других звонилках»).
 *
 * Скрепка беседы → «Контакт»: выбранный в книге человек встаёт в поле ввода текстом —
 * имя и номера, каждый строкой. Текстом, а не визиткой .vcf: визитка уходит только MMS,
 * а MMS есть не у всех операторов и стоит дороже; текст читается на любом телефоне,
 * а номер в нём у получателя — ссылка (MessageLinks). Принять визитку приложение умеет
 * (2.11.2) — отправка визиткой может прийти позже.
 */
object ContactShareText {
    private const val TAG = "ContactShareText"

    /** Имя и номера строками; без номеров — null (отправлять нечего). Повторы убираются. */
    fun format(name: String?, numbers: List<String>): String? {
        val distinct = numbers.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { com.ogneliss.dialer.util.DialTarget.key(it) }
        if (distinct.isEmpty()) return null
        val lines = buildList {
            name?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            distinct.forEach { add(PhoneFormatter.format(it)) }
        }
        return lines.joinToString("\n")
    }

    /** Текст контакта по ссылке из выбора контакта (ActivityResultContracts.PickContact). */
    fun read(context: Context, contactUri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        var id: Long? = null
        var name: String? = null
        resolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            if (c.moveToFirst()) {
                id = c.getLong(0)
                name = c.getString(1)
            }
        }
        val contactId = id ?: return@runCatching null
        val numbers = mutableListOf<String>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            // Основной номер (2.11.7) — первым
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC, ${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC"
        )?.use { c -> while (c.moveToNext()) c.getString(0)?.let(numbers::add) }
        format(name, numbers)
    }.onFailure { Logger.w(TAG, "Контакт для SMS не прочитан: ${it.javaClass.simpleName}") }.getOrNull()
}
