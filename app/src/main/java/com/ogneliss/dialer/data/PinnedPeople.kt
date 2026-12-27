package com.ogneliss.dialer.data

/**
 * КТО СТОИТ ЗА ЗАКРЕПЛЕНИЕМ (28.12.2026).
 *
 * Было: журнал, карточки действий и экран «Закреплённые» каждый по-своему
 * сопоставляли звонок с закреплением — по ключу контакта или по одному
 * номеру из записи. Ключ контакта в книге Android меняется при правке
 * (у контактов без аккаунта он собран из имени), при объединении карточек
 * и при переносе на другой телефон. После этого закрепление держалось за
 * один запасной номер: строка «Закреплённые» стояла без звонков, а звонок
 * с другого номера того же человека шёл отдельной строкой ниже.
 *
 * Стало: сначала находится человек (по ключу, а если ключ устарел — по
 * номеру), и к закреплению относятся звонки с ЛЮБОГО его номера. Правило
 * одно на журнал, карточки и экран «Закреплённые».
 */
class PinnedPeople private constructor(
    val people: List<Person>,
    /** Имена контактов книги по id: чья это строка журнала. */
    private val names: Map<Long, String>
) {
    class Person internal constructor(
        val pin: PinnedContacts.Pin,
        /** Контакт книги; null — закреплён номер не из книги. */
        val contact: Contact?,
        /** Номер для показа и звонка, пока истории нет. */
        val e164: String,
        /** Карточки этого человека: одна, у владельца телефона — все со своими номерами. */
        internal val ids: Set<Long>,
        internal val numbers: Set<String>
    )

    /**
     * Какому закреплению принадлежит строка журнала; -1 — никакому.
     *
     * Порядок: контакт строки; номер самого закрепления; любой номер
     * закреплённого человека. Последнее — только если строка не подписана
     * другим именем: домашний номер бывает у двоих, и звонок «Папы»
     * не должен вставать на место закреплённой «Мамы».
     */
    fun indexOf(e164: String, contactId: Long? = null): Int {
        val name = contactId?.let { names[it] }
        if (name != null) {
            val byContact = people.indexOfFirst { contactId in it.ids }
            if (byContact >= 0) return byContact
        }
        if (e164.isBlank()) return -1
        val keys = keysOf(e164)
        val byPin = people.indexOfFirst { p -> p.pin.e164.isNotBlank() && keysOf(p.pin.e164).any { it in keys } }
        if (byPin >= 0) return byPin
        return people.indexOfFirst { p ->
            keys.any { it in p.numbers } && (name == null || name.equals(p.contact?.displayName, ignoreCase = true))
        }
    }

    /** Записи настроек, к которым относится номер: их снимает «Открепить». */
    fun keysToUnpin(e164: String, contactId: Long?): Set<String> {
        val person = people.getOrNull(indexOf(e164, contactId)) ?: return emptySet()
        // Один человек мог быть закреплён дважды, по двум номерам, до перевода на контакты
        return people.filter { it === person || (it.contact != null && it.contact.id in person.ids) }
            .mapTo(HashSet()) { it.pin.raw }
    }

    companion object {

        /** E.164 и последние десять цифр: «8 912…» в книге и «+7 912…» в журнале — один номер. */
        private fun keysOf(e164: String): List<String> = listOfNotNull(e164, CallLogGrouper.tailKey(e164))

        /**
         * @param ownCards карточки книги со своими номерами (ContactMatch.ownCards): это один
         *        человек — владелец телефона, даже если номера записаны в разных карточках
         */
        fun of(pins: List<String>, contacts: List<Contact>, ownCards: List<Contact> = emptyList()): PinnedPeople {
            val ownIds = ownCards.mapTo(HashSet()) { it.id }
            return PinnedPeople(
                people = pins.map(PinnedContacts::parse).map { pin ->
                    val contact = ownerOf(pin, contacts)
                    val cards = when {
                        contact == null -> emptyList()
                        contact.id in ownIds -> ownCards
                        else -> listOf(contact)
                    }
                    Person(
                        pin = pin,
                        contact = contact,
                        e164 = currentNumber(pin, contact),
                        ids = cards.mapTo(HashSet()) { it.id },
                        numbers = cards.flatMap { it.numbers }.filter { it.e164.isNotBlank() }
                            .flatMapTo(HashSet()) { keysOf(it.e164) }
                    )
                },
                names = if (pins.isEmpty()) emptyMap() else contacts.associate { it.id to it.displayName }
            )
        }

        /** Контакт закрепления: по ключу, а если такого ключа в книге нет — по номеру. */
        private fun ownerOf(pin: PinnedContacts.Pin, contacts: List<Contact>): Contact? =
            pin.lookupKey?.takeIf { it.isNotBlank() }?.let { key -> contacts.firstOrNull { it.lookupKey == key } }
                ?: ContactMatch.bestFor(contacts, pin.e164)

        /**
         * Номер закрепления сегодня: записанный, если он ещё есть у контакта, иначе первый
         * (он же основной) номер контакта. Номер в контакте исправили — звонить надо на новый.
         */
        internal fun currentNumber(pin: PinnedContacts.Pin, contact: Contact?): String = when {
            contact == null -> pin.e164
            pin.e164.isNotBlank() && ContactMatch.matches(contact, pin.e164) -> pin.e164
            else -> contact.numbers.firstOrNull { it.e164.isNotBlank() }?.e164 ?: pin.e164
        }
    }
}
