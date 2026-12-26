package com.ogneliss.dialer.data

import android.accounts.AccountManager
import android.content.ContentResolver
import android.content.Context
import android.provider.ContactsContract
import com.ogneliss.dialer.log.Logger

/**
 * КАКОЙ АККАУНТ У ЗАПИСИ КНИГИ (1.7.0, вынесено из ContactEditRepository в 2.9.36).
 *
 * Одни и те же правила нужны двоим: редактору контакта (какие записи можно
 * менять, куда сохранять новый) и фильтру «Адресные книги» в контактах
 * (форум, eXense: «сейчас все контакты из всех книг в одной куче»). Чтобы
 * «Телефон», Google и DAVx⁵ назывались в обоих местах одинаково, правила —
 * в одном месте.
 *
 * Аккаунты, которые синхронизируют контакты и ПРИНИМАЮТ правки
 * (supportsUploading), и аккаунты без синхронизации («Телефон») — можно менять.
 * Синхронизация без выгрузки (WhatsApp, Telegram) — нет: мессенджер
 * перезапишет запись при следующей синхронизации. SIM — нет: на карте
 * помещаются имя и один номер, остальное потерялось бы молча.
 */
internal class ContactAccountRules(
    val readOnly: Set<String>,
    val synced: Set<String>,
    /** Типы, у которых есть приложение-владелец аккаунта (2.8.5). */
    val owned: Set<String> = emptySet()
) {
    fun isSim(type: String?) = type?.contains("sim", ignoreCase = true) == true
    fun isWritable(type: String?) = !isSim(type) && (type == null || type !in readOnly)

    /*
     * 2.8.5 (форум: «видит только телефон, контакты из DAVx не видит»): тип,
     * у которого есть приложение-владелец (DAVx⁵, Xiaomi, почта), — свой
     * источник, даже если адаптер синхронизации не виден. Было: всё, чего
     * нет среди видимых адаптеров, считалось «Телефоном» и сливалось в одну
     * строку «Телефон».
     */
    fun kind(type: String?): ContactAccount.Kind = when {
        type == GOOGLE -> ContactAccount.Kind.GOOGLE
        type == null -> ContactAccount.Kind.DEVICE
        type in synced || type in owned -> ContactAccount.Kind.OTHER
        else -> ContactAccount.Kind.DEVICE
    }

    /** Куда класть новые строки: Google, другой синхронизируемый, «Телефон». */
    fun rank(type: String?) = when (kind(type)) {
        ContactAccount.Kind.GOOGLE -> 0
        ContactAccount.Kind.OTHER -> 1
        ContactAccount.Kind.DEVICE -> 2
    }

    companion object {
        const val GOOGLE = "com.google"

        /** Мессенджеры — по типу аккаунта, для подписи «что здесь не меняется». */
        val SOURCE_NAMES = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.thunderdog.challegram" to "Telegram X",
            "com.viber.voip" to "Viber",
            "ru.oneme.app" to "MAX"
        )

        /** Правила по адаптерам синхронизации и владельцам аккаунтов — без разрешений. */
        fun read(context: Context): ContactAccountRules = runCatching {
            val adapters = ContentResolver.getSyncAdapterTypes()
                .filter { it.authority == ContactsContract.AUTHORITY }
            ContactAccountRules(
                readOnly = adapters.filter { !it.supportsUploading() }.mapTo(HashSet()) { it.accountType },
                synced = adapters.filter { it.supportsUploading() }.mapTo(HashSet()) { it.accountType },
                owned = runCatching {
                    AccountManager.get(context).authenticatorTypes.mapTo(HashSet()) { it.type }
                }.getOrDefault(emptySet())
            )
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать адаптеры синхронизации", it)
            ContactAccountRules(emptySet(), setOf(GOOGLE))
        }

        /** Название сервиса аккаунта: «Samsung account», «Exchange»… — без разрешений. */
        fun authenticatorLabel(context: Context, type: String?): String? = type?.let { wanted ->
            runCatching {
                val auth = AccountManager.get(context).authenticatorTypes.firstOrNull { it.type == wanted }
                    ?: return@runCatching null
                context.packageManager.getResourcesForApplication(auth.packageName).getString(auth.labelId)
            }.getOrNull()
        }
    }
}
