package com.ogneliss.dialer.data

/** Адресная книга в фильтре контактов: ключ, подпись и сколько в ней контактов списка. */
data class ContactBook(val key: String, val label: String, val count: Int)

/**
 * ФИЛЬТР «АДРЕСНЫЕ КНИГИ» (2.9.36; форум, eXense: «сейчас все контакты из всех книг
 * в одной куче» — со снимком Fossify, где у каждого аккаунта флажок и число контактов).
 *
 * ── Что такое книга ────────────────────────────────────────────────────────
 * Аккаунт записи книги (RawContacts: ACCOUNT_TYPE + ACCOUNT_NAME): Google с адресом,
 * DAVx⁵, Samsung, WhatsApp… Всё, что ContactAccountRules считает «Телефоном»
 * (записи без аккаунта и записи прошивки), — одна книга «Телефон», как в выборе
 * «Куда сохранить» редактора. SIM-карты — каждая своей книгой.
 *
 * ── Контакт из нескольких книг ─────────────────────────────────────────────
 * Система склеивает записи разных аккаунтов в один контакт (Google + WhatsApp).
 * Контакт виден, если хоть одна его запись — в видимой книге: скрыв WhatsApp,
 * человек убирает тех, кто есть только там, а не всех, у кого есть WhatsApp.
 * Поэтому и в числах один контакт может считаться в нескольких книгах.
 *
 * Хранятся СКРЫТЫЕ книги (Prefs.hiddenContactBooks): новая книга — новый аккаунт
 * в телефоне — видна сразу, а не пропадает молча.
 */
object ContactBooks {

    /** Ключ книги «Телефон». */
    const val DEVICE = "device"

    private const val SIM_PREFIX = "sim\u0000"
    private const val GOOGLE_PREFIX = ContactAccountRules.GOOGLE + "\u0000"

    /** Ключ книги записи с аккаунтом [type]/[name]. */
    internal fun keyOf(rules: ContactAccountRules, type: String?, name: String?): String = when {
        rules.isSim(type) -> SIM_PREFIX + type.orEmpty() + "\u0000" + name.orEmpty()
        // Мессенджер и прочие «только для чтения» — своя книга, даже без приложения-владельца
        type != null && (type in ContactAccountRules.SOURCE_NAMES || type in rules.readOnly) ->
            type + "\u0000" + name.orEmpty()
        rules.kind(type) == ContactAccount.Kind.DEVICE -> DEVICE
        else -> type + "\u0000" + name.orEmpty()
    }

    internal fun isSim(key: String) = key.startsWith(SIM_PREFIX)

    /**
     * Контакты, видимые при скрытых книгах [hidden]. Книги контакта не известны
     * (список из кэша до первого чтения книги) — контакт виден: лучше лишний на долю
     * секунды, чем пустой список.
     */
    fun visible(contacts: List<Contact>, hidden: Set<String>): List<Contact> =
        if (hidden.isEmpty()) contacts
        else contacts.filter { c -> c.books.isEmpty() || c.books.any { it !in hidden } }

    /**
     * Книги контактов [contacts] с числом контактов в каждой. Порядок — как в выборе
     * «Куда сохранить»: Google, прочие по подписи, «Телефон», SIM.
     */
    fun list(contacts: List<Contact>, labels: Map<String, String>): List<ContactBook> {
        val counts = LinkedHashMap<String, Int>()
        contacts.forEach { c -> c.books.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        return counts.map { (key, n) -> ContactBook(key, labels[key] ?: fallbackLabel(key), n) }
            .sortedWith(compareBy<ContactBook>({ rank(it.key) }, { it.label.lowercase() }))
    }

    /**
     * У всех контактов [contacts] книги известны (2.11.10). Нет — список из кэша или
     * чтение книг не удалось целиком (ContactsRepository.loadAll): такой список
     * не помечается прочитанным, следующее обновление читает книгу снова.
     */
    fun allKnown(contacts: List<Contact>): Boolean = contacts.none { it.books.isEmpty() }

    /** Сколько книг из списка скрыто — для числа на кнопке «Фильтры» (0 или 1). */
    fun hiddenAmong(books: List<ContactBook>, hidden: Set<String>): Int =
        if (books.any { it.key in hidden }) 1 else 0

    private fun rank(key: String) = when {
        key.startsWith(GOOGLE_PREFIX) -> 0
        key == DEVICE -> 2
        isSim(key) -> 3
        else -> 1
    }

    /** Подписи нет (книга появилась между чтениями) — тип аккаунта. */
    private fun fallbackLabel(key: String) =
        key.removePrefix(SIM_PREFIX).substringBefore('\u0000').ifBlank { key }
}
