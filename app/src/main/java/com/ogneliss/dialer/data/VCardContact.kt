package com.ogneliss.dialer.data

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import com.ogneliss.dialer.sms.VCard

/**
 * ВИЗИТКА → НОВЫЙ КОНТАКТ (2.11.2 в редакторе; 2.11.11 — общее с импортом .vcf).
 *
 * Черновик ([draft]) — то, что показывает и правит редактор: N по частям (без N — FN
 * целиком в имя), номера и почта с ближайшими типами книги Android. Остальное, что
 * несёт визитка, — [extraRows]: адреса, сайты, прозвище; редактор их не показывает,
 * но новый контакт получает и их — иначе импорт копии терял бы адреса.
 */
object VCardContact {

    /** [nextKey] — ключи строк черновика; без номеров — одна пустая строка, если [emptyPhoneRow]. */
    fun draft(card: VCard, nextKey: () -> Long, emptyPhoneRow: Boolean = true): ContactDraft {
        val named = card.given.isNotBlank() || card.middle.isNotBlank() || card.family.isNotBlank()
        val phones = card.phones.map { EditableValue(nextKey(), it.value, phoneType(it.kind)) }
            .ifEmpty { if (emptyPhoneRow) listOf(EditableValue(nextKey(), "", Phone.TYPE_MOBILE)) else emptyList() }
        return ContactDraft(
            given = if (named) card.given else card.formattedName,
            middle = if (named) card.middle else "",
            family = if (named) card.family else "",
            phones = phones,
            emails = card.emails.map { EditableValue(nextKey(), it.value, emailType(it.kind)) },
            company = card.company,
            title = card.title,
            birthday = card.birthday,
            note = card.note
        )
    }

    /** Строки, которых нет в черновике: прозвище, адреса, сайты. */
    fun extraRows(card: VCard): List<RowValue> = buildList {
        card.nickname.trim().takeIf { it.isNotEmpty() }?.let { add(RowValue.Nickname(it)) }
        card.addresses.filterNot { it.isEmpty }.forEach { a ->
            add(
                RowValue.Address(
                    street = a.street.trim(), poBox = a.poBox.trim(), city = a.city.trim(), region = a.region.trim(),
                    postcode = a.postcode.trim(), country = a.country.trim(), type = addressType(a.kind)
                )
            )
        }
        card.websites.map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(RowValue.Website(it)) }
    }

    private fun phoneType(kind: VCard.Kind): Int = when (kind) {
        VCard.Kind.MOBILE -> Phone.TYPE_MOBILE
        VCard.Kind.HOME -> Phone.TYPE_HOME
        VCard.Kind.WORK -> Phone.TYPE_WORK
        VCard.Kind.FAX -> Phone.TYPE_FAX_WORK
        VCard.Kind.OTHER -> Phone.TYPE_OTHER
    }

    private fun emailType(kind: VCard.Kind): Int = when (kind) {
        VCard.Kind.HOME -> Email.TYPE_HOME
        VCard.Kind.WORK -> Email.TYPE_WORK
        else -> Email.TYPE_OTHER
    }

    private fun addressType(kind: VCard.Kind): Int = when (kind) {
        VCard.Kind.HOME -> StructuredPostal.TYPE_HOME
        VCard.Kind.WORK -> StructuredPostal.TYPE_WORK
        else -> StructuredPostal.TYPE_OTHER
    }
}
