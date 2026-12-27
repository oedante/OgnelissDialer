package com.ogneliss.dialer.data

import android.content.Context
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.widget.PinnedWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Закреплённые абоненты (1.3.4, фаза 4 — деление DialerViewModel).
 *
 * Было: всё жило в DialerViewModel. Стало: запись в настройки — здесь,
 * а перевод старых записей (migrate) и сборка списка для экрана (entries) —
 * чистые функции без Android: их проверяют модульные тесты. Устройство
 * записей и причины «контакт, а не номер» — PinnedContacts.
 *
 * ViewModel передаёт текущий список, контакты и журнал параметрами,
 * сама обновляет журнал после записи.
 */
@Singleton
class PinnedController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: Prefs,
    private val contactsRepo: ContactsRepository
) {

    /** Закрепить номер или его контакт. false — предел или пустой номер. */
    suspend fun pin(current: List<String>, e164: String, lookupKey: String?): Boolean {
        val updated = PinnedContacts.pinSubscriber(current, e164, lookupKey) ?: return false
        prefs.setPinnedNumbers(updated)
        return true
    }

    /** Снять записи [keys] (PinnedPeople.keysToUnpin). */
    suspend fun unpin(current: List<String>, keys: Set<String>) =
        prefs.setPinnedNumbers(current.filterNot { it in keys })

    /** Открепление из списка «Закреплённые» — по записи, а не по номеру. */
    suspend fun unpinKey(current: List<String>, key: String) =
        prefs.setPinnedNumbers(current.filterNot { it == key })

    /** «Отменить» открепление (2.11.14): запись — на прежнее место; закреплена снова сама — ничего. */
    suspend fun restore(current: List<String>, before: List<String>, key: String) {
        if (key in current) return
        prefs.setPinnedNumbers(PinnedContacts.restored(current, before, key))
    }

    suspend fun move(current: List<String>, key: String, up: Boolean) =
        prefs.setPinnedNumbers(PinnedContacts.move(current, key, up))

    /**
     * Закрепления — вслед за книгой (PinnedContacts.migrate). Пишет в настройки
     * только при изменении (migrate возвращает тот же список, если менять
     * нечего) — поэтому подписка на настройки не зацикливается.
     *
     * Ключ, которого в книге больше нет, сначала спрашивается у самой книги:
     * Android узнаёт контакт и по прежнему ключу. Не узнал — по номеру.
     * @return сколько записей было и стало, или null — ничего не менялось
     */
    suspend fun migrateIfNeeded(pins: List<String>, contacts: List<Contact>): Pair<Int, Int>? {
        val renewed = staleKeys(pins, contacts).mapNotNull { old ->
            contactsRepo.currentLookupKey(old)?.let { old to it }
        }.toMap()
        val migrated = migrate(pins, contacts, renewed)
        if (migrated == null) {
            // Записи те же, но имя или фото контакта могли смениться — виджет показывает их
            if (pins.isNotEmpty()) PinnedWidget.update(context)
            return null
        }
        prefs.setPinnedNumbers(migrated)
        return pins.size to migrated.size
    }

    /**
     * Снять все закрепления удалённого контакта (1.3.4, 04.10.2026).
     * @return true — что-то было закреплено и снято
     */
    suspend fun unpinContact(current: List<String>, contact: Contact): Boolean {
        val updated = withoutContact(current, contact)
        if (updated.size == current.size) return false
        prefs.setPinnedNumbers(updated)
        return true
    }

    companion object {

        /**
         * Список без закреплений контакта: по ключу контакта и по каждому
         * его номеру — закрепления из версий до 1.3.2 могли быть по номеру.
         */
        fun withoutContact(pins: List<String>, contact: Contact): List<String> =
            contact.numbers.fold(PinnedContacts.unpinSubscriber(pins, "", contact.lookupKey)) { acc, number ->
                PinnedContacts.unpinSubscriber(acc, number.e164, contact.lookupKey)
            }

        fun isContactPinned(pins: List<String>, contact: Contact): Boolean =
            withoutContact(pins, contact).size != pins.size

        /**
         * Книга прочитана, а не взята из кэша: в кэше ключей нет (ContactCache.load),
         * и переводить закрепления по нему нельзя — ключ записался бы пустым.
         */
        private fun hasKeys(contacts: List<Contact>): Boolean = contacts.any { it.lookupKey.isNotBlank() }

        /** Ключи закреплений, которых в прочитанной книге нет. */
        fun staleKeys(pins: List<String>, contacts: List<Contact>): List<String> {
            if (pins.isEmpty() || !hasKeys(contacts)) return emptyList()
            val known = contacts.mapTo(HashSet()) { it.lookupKey }
            return pins.mapNotNull { PinnedContacts.parse(it).lookupKey }.filter { it.isNotBlank() && it !in known }
        }

        /**
         * Новый список или null, если менять нечего.
         * @param renewed прежний ключ → нынешний (ContactsRepository.currentLookupKey)
         */
        fun migrate(
            pins: List<String>,
            contacts: List<Contact>,
            renewed: Map<String, String> = emptyMap()
        ): List<String>? {
            if (pins.isEmpty() || !hasKeys(contacts)) return null
            val byKey = contacts.filter { it.lookupKey.isNotBlank() }.associateBy { it.lookupKey }
            val migrated = PinnedContacts.migrate(pins) { pin ->
                val key = pin.lookupKey.orEmpty()
                val current = renewed[key]
                when {
                    key in byKey -> byKey[key]
                    // Книга контакт знает, а на экране его нет (скрытая книга) — не подменять другим
                    current != null -> byKey[current]
                    else -> ContactMatch.bestFor(contacts, pin.e164)
                }
            }
            return if (migrated === pins) null else migrated
        }

        /**
         * Строки экрана «Закреплённые»: имя и фото — из книги, номер —
         * последнего звонка этого контакта (с любого его номера).
         */
        fun entries(
            pins: List<String>,
            contacts: List<Contact>,
            callLog: List<CallLogGroup>,
            ownCards: List<Contact> = emptyList()
        ): List<PinnedEntry> {
            val pinned = PinnedPeople.of(pins, contacts, ownCards)
            // Последний звонок каждого: строки журнала идут от новых к старым
            val latest = HashMap<Int, CallLogGroup>()
            callLog.forEach { g -> pinned.indexOf(g.e164, g.contactId).let { if (it >= 0) latest.putIfAbsent(it, g) } }
            return pinned.people.mapIndexed { index, person ->
                val contact = person.contact
                val group = latest[index]
                val number = group?.number
                    ?: contact?.numbers?.firstOrNull { it.e164 == person.e164 }?.value ?: person.e164
                PinnedEntry(
                    key = person.pin.raw,
                    e164 = group?.e164 ?: person.e164,
                    displayName = contact?.displayName ?: group?.displayName,
                    formattedNumber = PhoneFormatter.format(number),
                    photoUri = contact?.photoUri ?: group?.photoUri
                )
            }
        }
    }
}

/** Строка экрана «Закреплённые». */
data class PinnedEntry(
    /** Запись в настройках — для перестановки и открепления. */
    val key: String,
    val e164: String,
    val displayName: String?,
    val formattedNumber: String,
    val photoUri: String?
)
