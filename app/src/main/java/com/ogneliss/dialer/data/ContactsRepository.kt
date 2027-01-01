package com.ogneliss.dialer.data

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.concurrency.cancellableQuery
import com.ogneliss.dialer.util.PhoneFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ogneliss.dialer.di.IoDispatcher
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.PermissionGuard
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ЧТЕНИЕ КОНТАКТОВ.
 *
 * ── О стоимости операций ───────────────────────────────────────────────────
 * loadAll() читает всю телефонную книгу: у активного пользователя это
 * тысячи строк курсора плюс отдельный запрос за адресами почты.
 * Операция дорогая, вызывать её на горячих путях нельзя.
 *
 * Для проверки «есть ли номер в контактах» существует lookupByNumber():
 * точечный запрос к PhoneLookup, который система обслуживает по индексу
 * за миллисекунды и с нормализацией номера на своей стороне.
 */
@Singleton
class ContactsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher
) {

    /**
     * ИДЕНТИФИКАТОРЫ ИЗБРАННЫХ КОНТАКТОВ.
     *
     * ── Почему отдельным запросом ──────────────────────────────────────────
     * В таблице Phone поле STARRED присоединяется из таблицы контактов,
     * и присоединение выполняет провайдер. Часть прошивок делает это
     * неверно и возвращает единицу для всех строк — тогда «избранными»
     * оказываются все контакты подряд, что и наблюдалось.
     *
     * Прямой запрос к таблице контактов такой неоднозначности не имеет:
     * STARRED там собственное поле, а не результат присоединения.
     *
     * Запрос дешёвый: возвращает только идентификаторы и только
     * отмеченных, то есть обычно единицы записей.
     */
    private fun loadStarredIds(): Set<Long> = runCatching {
        // Без разрешения запрос вернул бы SecurityException со стеком
        // в логе. Отсутствие доступа — штатное состояние до его выдачи,
        // и ошибкой в журнале выглядеть не должно
        if (!PermissionGuard.canReadContacts(context)) return@runCatching emptySet()

        val ids = mutableSetOf<Long>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID),
            "${ContactsContract.Contacts.STARRED} = 1",
            null,
            null
        )?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }
        ids
    }.getOrElse {
        Logger.w("Contacts", "Не удалось прочитать избранные", it)
        emptySet()
    }

    /** Есть ли доступ к книге. Нет — прежде прочитанное тоже не показывать (2.12.4). */
    val allowed: Boolean get() = PermissionGuard.canReadContacts(context)

    /**
     * Вся книга. Нет доступа — пусто ([allowed] скажет почему); провайдер не ответил — исключение:
     * было — тоже «пусто», и сбой выглядел очищенной книгой (2.12.4).
     */
    suspend fun loadAll(): List<Contact> = withContext(io) {
        // Проверка до запроса: без разрешения провайдер бросает
        // SecurityException, а список остаётся пустым без объяснения
        if (!PermissionGuard.canReadContacts(context)) {
            PermissionGuard.logDenied("чтение контактов", "READ_CONTACTS")
            return@withContext emptyList()
        }
        val byId = LinkedHashMap<Long, MutableList<PhoneNumber>>()
        // Пара «имя, фото»: признак избранного теперь берётся отдельным
        // запросом, потому что в таблице Phone он присоединяется провайдером
        // и на части прошивок возвращается неверно
        val meta = LinkedHashMap<Long, Pair<String, String?>>()
        val lookup = HashMap<Long, String>()
        // «Фамилия Имя» (1.6.2): форму собирает провайдер из частей имени
        val altNames = HashMap<Long, String>()

        val proj = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_ALTERNATIVE,
            // 2.11.7: основной номер — «По умолчанию» книги (разбор у PrimaryNumber)
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj, null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE LOCALIZED ASC"
        ).let { it ?: throw java.io.IOException("contacts provider returned no cursor") }.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                lookup[id] = c.getString(1).orEmpty()
                meta.getOrPut(id) { c.getString(2).orEmpty() to c.getString(3) }
                if (id !in altNames) altNames[id] = c.getString(7).orEmpty()
                val number = c.getString(4).orEmpty()
                val label = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, c.getInt(5), c.getString(6)).toString()
                byId.getOrPut(id) { mutableListOf() }
                    .add(PhoneNumber(number, label, PhoneFormatter.toE164(number), primary = c.getInt(8) != 0))
            }
        }

        val emails = loadEmails()
        val events = loadEvents()
        // 2.6.0: организация — для поиска и карточки (разбор у Contact.company)
        val orgs = loadOrganizations()
        // 2.1.2: «Фамилия Имя» из частей имени — разбор у ContactNames.fromParts
        val parts = loadNameParts()

        val starredIds = loadStarredIds()
        // 2.9.36: книги контактов — для фильтра «Адресные книги» (разбор у ContactBooks)
        var books = loadBooks()
        /*
         * 2.11.10 (форум: «эпизодически слетает фильтр»): книги — вторым запросом, после
         * номеров. Сбой этого запроса или книга, которую прошивка в эту секунду
         * перезаписывает (SIM перечитывается после включения и смены карты — у её
         * контактов новые id), оставляли контакты без книг, а такие фильтр не прячет:
         * скрытая SIM появлялась в списке. Не хватает — ещё раз, чуть позже; чего
         * нет и тогда, не помечается прочитанным (ContactBooks.allKnown, JournalPart):
         * следующее обновление перечитает книгу.
         */
        if (meta.keys.any { books[it].isNullOrEmpty() }) {
            delay(BOOKS_RETRY_MS)
            books = books + loadBooks()
        }
        meta.keys.count { books[it].isNullOrEmpty() }.takeIf { it > 0 }?.let { missing ->
            Logger.w("Contacts", "Книги не известны у $missing из ${meta.size} контактов — фильтр книг их не прячет")
        }

        meta.map { (id, m) ->
            Contact(
                id = id,
                lookupKey = lookup[id].orEmpty(),
                displayName = m.first,
                photoUri = m.second,
                // Избранное из таблицы контактов, а не из присоединённого
                // поля таблицы данных — см. пояснение в loadStarredIds
                starred = id in starredIds,
                // 2.11.7: без повторов и основной первым — PrimaryNumber.merge
                numbers = byId[id]?.let(PrimaryNumber::merge) ?: emptyList(),
                emails = emails[id].orEmpty(),
                events = events[id].orEmpty(),
                // Пусто, если совпадает с основной формой: меньше в кэше.
                // 2.1.2: сначала из частей имени, затем вторая форма книги
                nameAlt = (parts[id]?.let { (g, mid, f) -> ContactNames.fromParts(m.first, g, mid, f) }
                    ?: altNames[id].orEmpty())
                    .takeIf { it != m.first }.orEmpty(),
                company = orgs[id]?.company.orEmpty(),
                department = orgs[id]?.department.orEmpty(),
                jobTitle = orgs[id]?.title.orEmpty(),
                books = books[id].orEmpty()
            )
        }.also { list ->
            Logger.i("Contacts", "Контактов: ${list.size}, с формой «Фамилия Имя»: ${list.count { it.nameAlt.isNotEmpty() }}")
        }
    }

    private companion object {
        /** Повтор чтения книг, когда у части контактов их нет (2.11.10). */
        const val BOOKS_RETRY_MS = 400L
    }

    /**
     * Подписи книг последнего чтения: ключ ContactBooks → «Телефон», адрес Google,
     * «DAVx⁵ · Nextcloud», «WhatsApp», «SIM 1». Обновляются вместе со списком (loadAll),
     * так что к новому списку контактов подписи уже готовы.
     */
    @Volatile
    var bookLabels: Map<String, String> = emptyMap()
        private set

    /**
     * КНИГИ КОНТАКТОВ (2.9.36): по каждой записи книги — её аккаунт. Запрос дешёвый —
     * три столбца RawContacts без данных. Ошибка — пусто: фильтр тогда никого не прячет.
     * Имена аккаунтов (адреса почты) в журнал не пишутся — только число книг.
     */
    private fun loadBooks(): Map<Long, Set<String>> = runCatching {
        val rules = ContactAccountRules.read(context)
        val out = HashMap<Long, MutableSet<String>>()
        val labels = HashMap<String, String>()
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts.CONTACT_ID,
                ContactsContract.RawContacts.ACCOUNT_TYPE,
                ContactsContract.RawContacts.ACCOUNT_NAME
            ),
            "${ContactsContract.RawContacts.DELETED} = 0", null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val type = c.getString(1)
                val name = c.getString(2)
                val key = ContactBooks.keyOf(rules, type, name)
                out.getOrPut(c.getLong(0)) { HashSet() } += key
                if (key !in labels) labels[key] = bookLabel(rules, key, type, name)
            }
        }
        // Несколько SIM — «SIM 1», «SIM 2» по порядку ключей: имена записей SIM у прошивок
        // служебные («primary.sim.account_name»), показывать их нельзя
        val sims = labels.keys.filter(ContactBooks::isSim).sorted()
        if (sims.size > 1) sims.forEachIndexed { i, key -> labels[key] = "SIM ${i + 1}" }
        bookLabels = labels
        Logger.d("Contacts", "Адресных книг: ${labels.size}")
        out
    }.getOrElse {
        Logger.w("Contacts", "Книги контактов не прочитаны — фильтр по книгам не работает", it)
        emptyMap()
    }

    private fun bookLabel(rules: ContactAccountRules, key: String, type: String?, name: String?): String = when {
        key == ContactBooks.DEVICE -> context.getString(com.ogneliss.dialer.R.string.contact_account_device)
        ContactBooks.isSim(key) -> "SIM"
        type == ContactAccountRules.GOOGLE -> name ?: "Google"
        else -> ContactAccountRules.SOURCE_NAMES[type]
            ?: listOfNotNull(ContactAccountRules.authenticatorLabel(context, type), name?.takeIf { it.isNotBlank() })
                .distinct().joinToString(" · ").ifBlank { type.orEmpty() }
    }

    /**
     * Части имени (имя, отчество, фамилия) по контактам — StructuredName
     * (2.1.2, разбор у ContactNames.fromParts). Без разрешения или при ошибке
     * книги — пусто: остаётся вторая форма книги.
     */
    private fun loadNameParts(): Map<Long, Triple<String?, String?, String?>> = runCatching {
        val out = HashMap<Long, Triple<String?, String?, String?>>()
        val sn = ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
            ),
            "${ContactsContract.Data.MIMETYPE} = ?", arrayOf(sn), null
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val parts = Triple(c.getString(1), c.getString(2), c.getString(3))
                // Несколько сырых записей у одного контакта — берём ту, где есть фамилия
                if (id !in out || out[id]?.third.isNullOrBlank()) out[id] = parts
            }
        }
        out
    }.getOrElse {
        Logger.w("Contacts", "Части имён не прочитаны — остаётся вторая форма книги", it)
        emptyMap()
    }

    /**
     * ПРОФИЛЬ «Я» СИСТЕМНЫХ КОНТАКТОВ (2.1.0).
     *
     * Свой контакт, заведённый в «Контактах» как «Я», живёт в отдельной
     * таблице ContactsContract.Profile и в общую выборку книги не входит —
     * диалер его не видел вовсе. Читается по READ_CONTACTS (с Android 6
     * READ_PROFILE не нужен; minSdk 26). Нет профиля или разрешения — null.
     */
    suspend fun loadProfile(): Contact? = withContext(io) {
        if (!PermissionGuard.canReadContacts(context)) return@withContext null
        runCatching {
            var id = -1L
            var lookupKey = ""
            var name = ""
            var photo: String? = null
            context.contentResolver.query(
                ContactsContract.Profile.CONTENT_URI,
                arrayOf(
                    ContactsContract.Profile._ID,
                    ContactsContract.Profile.LOOKUP_KEY,
                    ContactsContract.Profile.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Profile.PHOTO_URI
                ),
                null, null, null
            )?.use { c ->
                if (!c.moveToFirst()) return@runCatching null
                id = c.getLong(0)
                lookupKey = c.getString(1).orEmpty()
                name = c.getString(2).orEmpty()
                photo = c.getString(3)
            } ?: return@runCatching null

            val numbers = mutableListOf<PhoneNumber>()
            val emails = mutableListOf<String>()
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.Profile.CONTENT_URI, ContactsContract.Contacts.Data.CONTENT_DIRECTORY),
                arrayOf(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA2,
                    ContactsContract.Data.DATA3
                ),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val value = c.getString(1).orEmpty()
                    if (value.isBlank()) continue
                    when (c.getString(0)) {
                        ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> {
                            val label = ContactsContract.CommonDataKinds.Phone
                                .getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString()
                            numbers += PhoneNumber(value, label, PhoneFormatter.toE164(value))
                        }
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> emails += value
                    }
                }
            }
            Contact(
                id = id,
                lookupKey = lookupKey,
                displayName = name,
                photoUri = photo,
                starred = false,
                numbers = numbers.distinctBy { com.ogneliss.dialer.util.DialTarget.key(it.value) },
                emails = emails.distinct()
            )
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать профиль «Я»", it)
            null
        }
    }

    /**
     * Нынешний ключ контакта по прежнему (28.12.2026): после правки, объединения или
     * синхронизации ключ меняется, но книга узнаёт контакт и по старому. null — не узнала.
     */
    suspend fun currentLookupKey(old: String): String? = withContext(io) {
        if (old.isBlank() || !PermissionGuard.canReadContacts(context)) return@withContext null
        runCatching {
            context.contentResolver.query(
                Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, old),
                arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null }
        }.getOrElse {
            Logger.w("Contacts", "Контакт по прежнему ключу не найден", it)
            null
        }
    }

    /** Организация контакта: название, отдел, должность (2.6.0). */
    private class Org(val company: String, val department: String, val title: String)

    /**
     * ОРГАНИЗАЦИИ КОНТАКТОВ (2.6.0, поиск по организации — разбор
     * у Contact.company). У контакта из нескольких учётных записей
     * Organization бывает несколько — берётся первая, где хоть что-то
     * заполнено. Ошибка книги — без организаций: поиск по имени и номеру
     * от этого не страдает.
     */
    private fun loadOrganizations(): Map<Long, Org> {
        val out = HashMap<Long, Org>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Organization.COMPANY,
                    ContactsContract.CommonDataKinds.Organization.DEPARTMENT,
                    ContactsContract.CommonDataKinds.Organization.TITLE
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (id in out) continue
                    val org = Org(
                        c.getString(1)?.trim().orEmpty(),
                        c.getString(2)?.trim().orEmpty(),
                        c.getString(3)?.trim().orEmpty()
                    )
                    if (org.company.isNotEmpty() || org.department.isNotEmpty() || org.title.isNotEmpty()) out[id] = org
                }
            }
        }.onFailure { Logger.w("Contacts", "Не удалось прочитать организации контактов", it) }
        return out
    }

    private fun loadEmails(): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                ContactsContract.CommonDataKinds.Email.ADDRESS
            ), null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val addr = c.getString(1) ?: continue
                out.getOrPut(c.getLong(0)) { mutableListOf() }.add(addr)
            }
        }
        return out
    }

    /**
     * ДАТЫ ИЗ КНИГИ: ДЕНЬ РОЖДЕНИЯ И ГОДОВЩИНЫ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПРО ФОРМАТ ХРАНЕНИЯ
     * ══════════════════════════════════════════════════════════════════════
     * Провайдер отдаёт дату строкой, и она бывает двух видов:
     *
     *     1988-12-05   — с годом
     *     --12-05      — без года
     *
     * Второй вид — не порча данных, а обычное дело: люди помнят число
     * и месяц, а год не спрашивают. Поэтому дата не разбирается
     * в календарь ради возраста: показываем то, что записано, приведя
     * к виду локали.
     *
     * ⚠️ Встречается и третий вид — произвольная строка, введённая руками
     * в другом приложении. Она отдаётся как есть: лучше показать «зимой»
     * так, как человек написал, чем не показать ничего.
     */
    private fun loadEvents(): Map<Long, List<ContactEvent>> {
        val out = HashMap<Long, MutableList<ContactEvent>>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Event.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Event.START_DATE,
                    ContactsContract.CommonDataKinds.Event.TYPE,
                    ContactsContract.CommonDataKinds.Event.LABEL
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val raw = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val label = ContactsContract.CommonDataKinds.Event
                        .getTypeLabel(context.resources, c.getInt(2), c.getString(3))
                        .toString()
                    /*
                     * ДУБЛИ ИЗ РАЗНЫХ УЧЁТНЫХ ЗАПИСЕЙ.
                     *
                     * Контакт нередко синхронизирован дважды — например,
                     * с Google и с почтовым сервисом. День рождения
                     * тогда приходит двумя записями, и в карточке
                     * он стоял два раза подряд.
                     *
                     * Сводим по паре «подпись + дата»: одинаковая дата
                     * с одинаковой подписью — это одно событие,
                     * от какого бы источника оно ни пришло. Разные даты
                     * с одной подписью остаются обе: это может быть
                     * годовщина свадьбы и годовщина знакомства.
                     */
                    val event = ContactEvent(label = label, date = formatEventDate(raw))
                    val list = out.getOrPut(c.getLong(0)) { mutableListOf() }
                    if (list.none { it.label == event.label && it.date == event.date }) {
                        list.add(event)
                    }
                }
            }
        }.onFailure { Logger.w("Contacts", "Не удалось прочитать даты контактов", it) }
        return out
    }

    /**
     * Дата события в виде локали.
     *
     * «1988-12-05» → «5 декабря 1988 г.», «--12-05» → «5 декабря».
     * Всё, что не разобралось, возвращается как есть.
     */
    private fun formatEventDate(raw: String): String = runCatching {
        /*
         * ТРЕТИЙ ФОРМАТ: ПОЛНАЯ ОТМЕТКА ВРЕМЕНИ.
         *
         * Часть учётных записей (Exchange, некоторые почтовые сервисы)
         * записывает дату целиком: 1988-12-05T00:00:00.000Z. Разбор
         * этого не знал, и на экран попадала сырая строка — рядом
         * с правильно разобранной датой того же события.
         *
         * Берём первые десять символов: дальше идёт время, которого
         * у дня рождения нет по смыслу, а часовой пояс сдвинул бы
         * дату на сутки у тех, кто восточнее Гринвича.
         */
        val iso = Regex("^(\\d{4})-(\\d{2})-(\\d{2})T").find(raw)
        val normalized = if (iso != null) raw.take(10) else raw

        val withYear = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(normalized)
        val noYear = Regex("^--(\\d{2})-(\\d{2})$").find(normalized)

        when {
            withYear != null -> {
                val (y, m, d) = withYear.destructured
                val cal = java.util.Calendar.getInstance().apply {
                    set(y.toInt(), m.toInt() - 1, d.toInt(), 0, 0, 0)
                }
                java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG)
                    .format(cal.time)
            }

            noYear != null -> {
                val (m, d) = noYear.destructured
                val cal = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.MONTH, m.toInt() - 1)
                    set(java.util.Calendar.DAY_OF_MONTH, d.toInt())
                }
                /*
                 * Формат «день и месяц» без года берётся у локали:
                 * собирать его строкой вручную нельзя — порядок дня
                 * и месяца в разных языках разный.
                 */
                java.text.SimpleDateFormat(
                    android.text.format.DateFormat.getBestDateTimePattern(
                        java.util.Locale.getDefault(), "d MMMM"
                    ),
                    java.util.Locale.getDefault()
                ).format(cal.time)
            }

            else -> raw
        }
    }.getOrDefault(raw)

    /**
     * ТОЧЕЧНАЯ ПРОВЕРКА НОМЕРА.
     *
     * Используется на входящем вызове, где счёт идёт на миллисекунды:
     * система даёт CallScreeningService всего несколько секунд, и за это
     * время нельзя вычитывать всю книгу.
     *
     * PhoneLookup сам нормализует номер и ищет по индексу, поэтому работает
     * одинаково для "+79001234567", "89001234567" и "8 (900) 123-45-67".
     *
     * @return имя контакта или null, если номер незнаком
     */
    suspend fun lookupByNumber(number: String): String? = withContext(io) {
        if (number.isBlank()) return@withContext null
        if (!PermissionGuard.canReadContacts(context)) return@withContext null

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
        )
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrElse {
            Logger.w("Contacts", "Точечный поиск контакта не удался", it)
            null
        }
    }

    /**
     * ИМЯ «ФАМИЛИЯ ИМЯ» ПО НОМЕРУ — ДЛЯ ЭКРАНА ВЫЗОВА (1.6.2).
     *
     * Система отдаёт экрану вызова имя только в основной форме. При
     * настройке «Фамилия Имя» ищем контакт по номеру тем же PhoneLookup,
     * что и [lookupByNumber], и берём вторую форму из таблицы контактов.
     *
     * [shown] — имя, которое дала система: подменяем, только если это
     * имя того же контакта. Номер может быть записан у двоих, и чужое
     * имя на входящем хуже, чем непереставленные слова.
     *
     * @return «Фамилия Имя» или null — оставить как есть
     */
    /** Части имени одного контакта (2.1.2) или null. */
    private fun namePartsOf(contactId: Long): Triple<String?, String?, String?>? = runCatching {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME,
                ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME,
                ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME
            ),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(contactId.toString(), ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE),
            null
        )?.use { c ->
            var best: Triple<String?, String?, String?>? = null
            while (c.moveToNext()) {
                val t = Triple(c.getString(0), c.getString(1), c.getString(2))
                if (best == null || best.third.isNullOrBlank()) best = t
            }
            best
        }
    }.getOrNull()

    suspend fun familyFirstName(number: String, shown: String): String? = withContext(io) {
        if (number.isBlank() || shown.isBlank()) return@withContext null
        if (!PermissionGuard.canReadContacts(context)) return@withContext null
        runCatching {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
            )
            val ids = mutableListOf<Long>()
            context.contentResolver.query(
                uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null
            )?.use { c -> while (c.moveToNext()) ids += c.getLong(0) }

            ids.firstNotNullOfOrNull { id ->
                context.contentResolver.query(
                    ContactsContract.Contacts.CONTENT_URI,
                    arrayOf(
                        ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                        ContactsContract.Contacts.DISPLAY_NAME_ALTERNATIVE
                    ),
                    "${ContactsContract.Contacts._ID} = ?",
                    arrayOf(id.toString()),
                    null
                )?.use { c ->
                    if (!c.moveToFirst() || c.getString(0) != shown) null
                    // 2.1.2: сначала из частей имени (на Xiaomi вторая форма книги
                    // совпадает с основной), затем вторая форма
                    else namePartsOf(id)?.let { (g, m, f) -> ContactNames.fromParts(shown, g, m, f) }
                        ?: ContactNames.familyFirst(shown, c.getString(1).orEmpty())
                }
            }?.takeIf { it != shown }
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать имя «Фамилия Имя»", it)
            null
        }
    }

    /**
     * ОТМЕТКА СОСТОЯНИЯ КНИГИ (2.8.8; до того — lastUpdatedTimestamp, только время правки).
     *
     * ══════════════════════════════════════════════════════════════════════
     * ЗАЧЕМ
     * ══════════════════════════════════════════════════════════════════════
     * Лог автора (nubia, 18–22.11.2026): «Контактов: 488…» — 85 раз за четыре
     * дня, по два-три после каждого звонка. Книга перечитывалась целиком
     * (номера, почта, даты, организации, части имени — шесть запросов по всем
     * контактам) при каждом обновлении журнала, хотя сама не менялась.
     * Теперь DialerViewModel.doRefresh сравнивает эту отметку с отметкой
     * последнего чтения и читает книгу, только когда они разошлись.
     *
     * ── Из чего ───────────────────────────────────────────────────────────
     * Четыре коротких запроса вместо полного чтения:
     * • число контактов — добавили или удалили;
     * • число избранных — отметили звёздочкой или сняли;
     * • последнее время правки (CONTACT_LAST_UPDATED_TIMESTAMP) — изменили
     *   имя, номер, фото, почту: правка любых данных контакта его двигает;
     * • последнее время удаления (DeletedContacts) — удаление время правки
     *   оставшихся не двигает, а число могло совпасть, если в тот же миг
     *   добавили другой.
     * Прежняя проверка (только время правки) пропускала удаление и звёздочку —
     * пока книга читалась при каждом обновлении, это не было заметно.
     *
     * @return отметка; null — прочитать не удалось (тогда книгу читаем:
     *         лучше лишний раз, чем пропустить настоящее изменение)
     */
    suspend fun changeStamp(): String? = withContext(io) {
        if (!PermissionGuard.canReadContacts(context)) return@withContext ContactsStamp.NO_ACCESS
        runCatching {
            val resolver = context.contentResolver
            val contacts = ContactsContract.Contacts.CONTENT_URI
            val count = resolver.query(contacts, arrayOf(ContactsContract.Contacts._ID), null, null, null)
                ?.use { it.count } ?: return@runCatching null
            val starred = resolver.query(
                contacts, arrayOf(ContactsContract.Contacts._ID),
                "${ContactsContract.Contacts.STARRED} = 1", null, null
            )?.use { it.count } ?: 0
            val updated = resolver.query(
                contacts, arrayOf(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP), null, null,
                "${ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP} DESC LIMIT 1"
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } ?: 0L
            val deleted = resolver.query(
                ContactsContract.DeletedContacts.CONTENT_URI,
                arrayOf(ContactsContract.DeletedContacts.CONTACT_DELETED_TIMESTAMP), null, null,
                "${ContactsContract.DeletedContacts.CONTACT_DELETED_TIMESTAMP} DESC LIMIT 1"
            )?.use { c -> if (c.moveToFirst()) c.getLong(0) else 0L } ?: 0L
            ContactsStamp.of(count, starred, updated, deleted)
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать отметку изменения книги", it)
            null
        }
    }

    /**
     * ФОТОГРАФИЯ КОНТАКТА ПО НОМЕРУ.
     *
     * Нужна экрану вызова: лицо узнаётся быстрее имени, и на экране,
     * где решение принимается за пару секунд, это имеет значение.
     *
     * Запрос точечный, по индексу PhoneLookup — тот же путь, что
     * и для имени. Читать всю книгу ради одной фотографии в момент
     * входящего вызова недопустимо: там счёт идёт на миллисекунды.
     */
    suspend fun photoUriForNumber(number: String): String? = withContext(io) {
        if (number.isBlank()) return@withContext null
        if (!PermissionGuard.canReadContacts(context)) return@withContext null

        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
        )
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.PHOTO_URI),
                null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать фото контакта", it)
            null
        }
    }

    /**
     * Тип номера в книге — «Мобильный», «Рабочий», своя подпись.
     *
     * Для настройки «Номер у контактов на экране вызова»: вместо номера
     * показываем его тип, и видно, с какого из номеров контакта звонят.
     * null — номера нет в книге или тип не прочитался.
     */
    suspend fun numberTypeLabel(number: String): String? = withContext(io) {
        if (number.isBlank()) return@withContext null
        if (!PermissionGuard.canReadContacts(context)) return@withContext null
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)
        )
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.TYPE, ContactsContract.PhoneLookup.LABEL),
                null, null, null
            )?.use { c ->
                if (!c.moveToFirst()) null
                else ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, c.getInt(0), c.getString(1))
                    ?.toString()
                    ?.takeIf { it.isNotBlank() }
            }
        }.getOrElse {
            Logger.w("Contacts", "Не удалось прочитать тип номера", it)
            null
        }
    }

    /** Есть ли номер в книге; null — не узнать: нет доступа или провайдер не ответил (2.12.4). */
    suspend fun isKnownNumber(number: String): Boolean? = withContext(io) {
        if (!PermissionGuard.canReadContacts(context)) return@withContext null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        suspendRunCatching {
            cancellableQuery { signal ->
                context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null, signal)
                    ?.use { it.moveToFirst() }
            }
        }.onFailure { Logger.w("Contacts", "Точечный поиск контакта не удался", it) }.getOrNull()
    }

    /*
     * Изменяющие операции вынесены в ContactQuickActions (безопасные)
     * и ContactEditor (переадресация в системное приложение).
     * Здесь остаётся только чтение — так проще следить за тем,
     * кто и что пишет в системные контакты.
     * Обоснование разделения: docs/CONTACTS_STRATEGY.md
     */
}
