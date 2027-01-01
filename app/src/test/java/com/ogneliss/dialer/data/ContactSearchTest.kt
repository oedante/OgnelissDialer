package com.ogneliss.dialer.data

import com.ogneliss.dialer.settings.SortOrder
import com.ogneliss.dialer.util.RussianNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * ТЕСТЫ ПОИСКА.
 *
 * Поиск срабатывает на каждое нажатие цифры — чаще любой другой функции
 * приложения. При этом до выноса из ViewModel он был непроверяем:
 * пришлось бы поднимать весь граф зависимостей ради проверки, что «5546»
 * находит «Клинова».
 */
class ContactSearchTest {

    @get:Rule val russianNumbers = RussianNumbers()

    private val now = 1_700_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun contact(
        id: Long,
        name: String,
        number: String = "+7900111$id",
        starred: Boolean = false
    ) = Contact(
        id = id, lookupKey = "k$id", displayName = name,
        photoUri = null, starred = starred,
        numbers = listOf(PhoneNumber(number, "Mobile", number))
    )

    private fun group(
        number: String,
        name: String? = null,
        count: Int = 1,
        lastDate: Long = now
    ) = CallLogGroup(
        key = "g$number", lastCallId = 1, number = number, e164 = number,
        displayName = name, photoUri = null, contactId = null,
        lastType = CallType.INCOMING, lastDate = lastDate, durationSec = 10,
        count = count, incomingCount = count, outgoingCount = 0,
        missedCount = 0, rejectedCount = 0, totalDurationSec = 10,
        numbers = listOf(number), subscriptionLabel = null, subscriptionId = null
    )

    // ── Базовое поведение ──────────────────────────────────────────────────

    @Test
    fun `пустой запрос ничего не ищет`() {
        val result = ContactSearch.search(
            listOf(contact(1, "Андрей")), emptyList(), "", SortOrder.RELEVANCE, nowMillis = now
        )
        assertTrue(result.isEmpty)
    }

    @Test
    fun `запрос без цифр ничего не ищет`() {
        // В поле набора могут оказаться «+», «*» и «,» — сами по себе
        // они искать не должны
        val result = ContactSearch.search(
            listOf(contact(1, "Андрей")), emptyList(), "+*,", SortOrder.RELEVANCE, nowMillis = now
        )
        assertTrue(result.isEmpty)
    }

    @Test
    fun `контакт находится по T9 имени`() {
        /*
         * 4445 — это «Клин» на клавиатуре.
         *
         * Раскладка в T9Engine: 4 — ИЙКЛ, 5 — МНОП. Значит «Клинов» —
         * это 444552, а не 5545, как считал этот тест: он был написан
         * под другую раскладку и все годы не запускался, потому что
         * тестовый исходник не собирался.
         */
        val result = ContactSearch.search(
            listOf(contact(1, "Клинов"), contact(2, "Петров")),
            emptyList(), "4445", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(1, result.contacts.size)
        assertEquals("Клинов", result.contacts.first().displayName)
    }

    @Test
    fun `контакт находится по середине номера`() {
        // Человек помнит окончание: «который на 2233».
        // Поиск только по началу отсёк бы этот сценарий
        val result = ContactSearch.search(
            listOf(contact(1, "Кто-то", number = "+79671112233")),
            emptyList(), "2233", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(1, result.contacts.size)
    }

    // ── Раздельные результаты ──────────────────────────────────────────────

    @Test
    fun `контакты и журнал возвращаются отдельно`() {
        // Смешивать нельзя: один человек встречался бы дважды —
        // как контакт и как запись о звонке
        val result = ContactSearch.search(
            contacts = listOf(contact(1, "Клинов", number = "+79001112233")),
            callLog = listOf(group("+79001112233", "Клинов")),
            query = "4445", order = SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(1, result.contacts.size)
        assertEquals(1, result.callLog.size)
    }

    @Test
    fun `запись журнала находится по номеру без имени`() {
        val result = ContactSearch.search(
            contacts = emptyList(),
            callLog = listOf(group("+79001234567")),
            query = "1234", order = SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(1, result.callLog.size)
    }

    // ── Порядок выдачи ─────────────────────────────────────────────────────

    @Test
    fun `частый собеседник выше редкого`() {
        // Если нужный контакт не первый, пользователь набирает ещё цифры,
        // и поиск не сэкономил ни одного нажатия
        val contacts = listOf(
            contact(1, "Абрамов", number = "+7900111A"),
            contact(2, "Аверин", number = "+7900111B")
        )
        val log = listOf(group("+7900111B", count = 50, lastDate = now - day))

        val result = ContactSearch.search(
            contacts, log, "2", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals("Аверин", result.contacts.first().displayName)
    }

    @Test
    fun `контакт без звонков не выпадает из выдачи`() {
        // За него говорит качество совпадения имени
        val result = ContactSearch.search(
            listOf(contact(1, "Клинов")), emptyList(), "4445", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(1, result.contacts.size)
    }

    @Test
    fun `алфавитный порядок соблюдается когда выбран`() {
        val contacts = listOf(
            contact(1, "Яковлев", number = "+7900111A"),
            contact(2, "Абрамов", number = "+7900111B")
        )
        val log = listOf(group("+7900111A", count = 100))

        val result = ContactSearch.search(contacts, log, "2", SortOrder.ALPHABET, nowMillis = now)
        assertEquals("Абрамов", result.contacts.first().displayName)
    }

    @Test
    fun `один результат не требует ранжирования`() {
        val result = ContactSearch.search(
            listOf(contact(1, "Клинов")), emptyList(), "4445", SortOrder.FREQUENCY, nowMillis = now
        )
        assertEquals(1, result.contacts.size)
    }

    @Test
    fun `ничего не найдено — оба списка пусты`() {
        val result = ContactSearch.search(
            listOf(contact(1, "Андрей")),
            listOf(group("+79001234567")),
            "99999", SortOrder.RELEVANCE, nowMillis = now
        )
        assertTrue(result.isEmpty)
    }

    // ── Поиск по заметкам ──────────────────────────────────────────────────

    @Test
    fun `контакт находится по заметке`() {
        /*
         * Ради этого случая всё и делалось: человек помнит «я записывал
         * что-то про сантехника», а имя «Иван» через полгода ничего
         * не говорит.
         *
         * Раньше по заметкам искали только в журнале. Если человек
         * заведён контактом, поиск его не находил — именно тогда,
         * когда заметка нужнее всего.
         */
        val ivan = contact(1, "Иван", "+79001112233")
        val notes = mapOf(
            "+79001112233" to NumberNote(
                e164 = "+79001112233",
                note = "сантехник",
                tags = emptyList(),
                customLabel = null
            )
        )

        // 625637544 — «сантехник» на клавиатуре (7 — ФХЦЧ, 6 — РСТУ)
        val result = ContactSearch.search(
            listOf(ivan), emptyList(), "625637544", SortOrder.RELEVANCE, notes, now
        )

        assertTrue("Контакт должен найтись по заметке", result.contacts.contains(ivan))
    }

    @Test
    fun `контакт по-прежнему находится по имени и номеру`() {
        // Заметки не должны подменить прежние способы: человек ищет
        // и по имени, и по цифрам номера
        val ivan = contact(1, "Иван", "+79001112233")

        val byName = ContactSearch.search(
            listOf(ivan), emptyList(), "4225", SortOrder.RELEVANCE, nowMillis = now
        )
        val byNumber = ContactSearch.search(
            listOf(ivan), emptyList(), "1112233", SortOrder.RELEVANCE, nowMillis = now
        )

        assertTrue("По имени", byName.contacts.contains(ivan))
        assertTrue("По номеру", byNumber.contacts.contains(ivan))
    }

    @Test
    fun `заметка другого номера не находит контакт`() {
        // Заметки привязаны к номерам: чужая заметка не должна
        // вытаскивать посторонний контакт
        val ivan = contact(1, "Иван", "+79001112233")
        val notes = mapOf(
            "+79009998877" to NumberNote(
                e164 = "+79009998877",
                note = "сантехник",
                tags = emptyList(),
                customLabel = null
            )
        )

        val result = ContactSearch.search(
            listOf(ivan), emptyList(), "625637544", SortOrder.RELEVANCE, notes, now
        )

        assertTrue("Чужая заметка не должна находить контакт", result.contacts.isEmpty())
    }

    // ── Поиск буквами (1.6.0, кнопка «Поиск» на панели) ────────────────────

    @Test
    fun `буквы ищут по имени, без учёта регистра`() {
        val olga = contact(1, "Ольга Сергеевна")
        val boris = contact(2, "Борис")
        val result = ContactSearch.search(
            listOf(olga, boris), emptyList(), "ольга", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(listOf(olga), result.contacts)
    }

    @Test
    fun `ё и е при поиске буквами — одно и то же`() {
        // «Семён» находится по «семен», и наоборот: «ё» пишут не все
        val semyon = contact(1, "Семён")
        val fedor = contact(2, "Федор")
        val bySemen = ContactSearch.search(
            listOf(semyon, fedor), emptyList(), "семен", SortOrder.RELEVANCE, nowMillis = now
        )
        val byFyodor = ContactSearch.search(
            listOf(semyon, fedor), emptyList(), "фёдор", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(listOf(semyon), bySemen.contacts)
        assertEquals(listOf(fedor), byFyodor.contacts)
    }

    @Test
    fun `буквы находят заметку — и в журнале, и у контакта`() {
        // Номер не в книге, но с заметкой «сантехник»: находится запись
        // журнала. Тот же номер у контакта — находится и контакт
        val number = "+79001234500"
        val notes = mapOf(
            number to NumberNote(e164 = number, note = "Сантехник, после 18:00", tags = emptyList())
        )
        val ivan = contact(1, "Иван", number)
        val result = ContactSearch.search(
            listOf(ivan), listOf(group(number)), "сантех", SortOrder.RELEVANCE, notes, now
        )
        assertEquals(listOf(ivan), result.contacts)
        assertEquals(1, result.callLog.size)
    }

    @Test
    fun `буквами имя, которое с запроса начинается, — выше`() {
        // «ан»: «Анна» начинается с запроса, у «Иван Анохин» с него
        // начинается второе слово (хотя первое вхождение — внутри «Иван»),
        // у «Светлана» — совпадение внутри слова
        val svetlana = contact(1, "Светлана")
        val ivan = contact(2, "Иван Анохин")
        val anna = contact(3, "Анна")
        val result = ContactSearch.search(
            listOf(svetlana, ivan, anna), emptyList(), "ан", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(listOf(anna, ivan, svetlana), result.contacts)
    }

    @Test
    fun `цифры по-прежнему ищут по T9, даже если поле поиска текстовое`() {
        // В поле «Поиск» можно набрать и цифры: это тот же поиск, что
        // на клавиатуре набора
        val ivan = contact(1, "Иван", "+79001112233")
        val result = ContactSearch.search(
            listOf(ivan), emptyList(), "1112233", SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(listOf(ivan), result.contacts)
    }

    @Test
    fun `запрос из пробелов ничего не ищет`() {
        val result = ContactSearch.search(
            listOf(contact(1, "Андрей")), emptyList(), "   ", SortOrder.RELEVANCE, nowMillis = now
        )
        assertTrue(result.isEmpty)
    }

    // ── Организация (2.6.0, форум: «добавить поиск по организации») ─────────

    private fun business(id: Long, name: String, company: String, title: String = "") =
        contact(id, name).copy(company = company, jobTitle = title)

    @Test
    fun `буквами находит по названию организации и по должности`() {
        val petrov = business(1, "Иван Петров", "Газпромбанк", "ведущий специалист")
        val other = contact(2, "Андрей")
        val byCompany = ContactSearch.search(listOf(petrov, other), emptyList(), "газпром", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(petrov), byCompany.contacts)
        val byTitle = ContactSearch.search(listOf(petrov, other), emptyList(), "специалист", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(petrov), byTitle.contacts)
    }

    @Test
    fun `совпавшие именем — раньше совпавших только организацией`() {
        val byOrg = business(1, "Иван Петров", "Сбер")
        val byName = contact(2, "Сбербанк Онлайн")
        val result = ContactSearch.search(listOf(byOrg, byName), emptyList(), "сбер", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(byName, byOrg), result.contacts)
    }

    @Test
    fun `T9 находит организацию с начала слова, но не цифры внутри слова`() {
        val petrov = business(1, "Иван Петров", "Газпромбанк")
        val fromStart = ContactSearch.search(
            listOf(petrov), emptyList(), com.ogneliss.dialer.t9.T9Engine.toDigits("газп"), SortOrder.RELEVANCE, nowMillis = now
        )
        assertEquals(listOf(petrov), fromStart.contacts)
        // «промб» — середина слова: подсказкой при наборе номера не всплывает
        val middle = ContactSearch.search(
            listOf(petrov.copy(numbers = emptyList())), emptyList(),
            com.ogneliss.dialer.t9.T9Engine.toDigits("промб"), SortOrder.RELEVANCE, nowMillis = now
        )
        assertTrue(middle.contacts.isEmpty())
    }

    @Test
    fun `организация в одну строку — название и должность, без отдела`() {
        val c = contact(1, "Иван").copy(company = "Газпромбанк", department = "Кредиты", jobTitle = "менеджер")
        assertEquals("Газпромбанк, менеджер", c.organizationLine)
        assertEquals("", contact(2, "Пётр").organizationLine)
    }

    // ── Поиск экрана «Контакты» (2.6.0) ─────────────────────────────────────

    @Test
    fun `экран контактов — имя, организация, заметка и номер`() {
        val ivan = contact(1, "Иван", "+79001112233").copy(company = "Газпромбанк")
        val notes = mapOf("+79001112233" to NumberNote("+79001112233", "сантехник", emptyList()))
        assertTrue(ContactSearch.matchesListQuery(ivan, "ива"))
        assertTrue(ContactSearch.matchesListQuery(ivan, "газпром"))
        assertTrue(ContactSearch.matchesListQuery(ivan, "сантех", notes))
        // Номер — подстрокой, и «8» вместо «+7» — тот же номер
        assertTrue(ContactSearch.matchesListQuery(ivan, "2233"))
        assertTrue(ContactSearch.matchesListQuery(ivan, "8 900 111"))
        assertTrue(!ContactSearch.matchesListQuery(ivan, "сбер"))
        assertTrue(!ContactSearch.matchesListQuery(ivan, "5555"))
        // Пустой запрос — все
        assertTrue(ContactSearch.matchesListQuery(ivan, "  "))
    }

    // ── 2.8.5: порядок найденных записей журнала ───────────────────────────

    @Test
    fun `журнал буквами — начало имени, потом начало слова, потом середина`() {
        val log = listOf(
            group("+79000000001", "Аспетрович", lastDate = now),            // середина слова — свежий
            group("+79000000002", "Иван Петров", lastDate = now - day),     // начало слова
            group("+79000000003", "Петров Сантехник", lastDate = now - 5 * day) // начало имени — старый
        )
        val result = ContactSearch.search(emptyList(), log, "петр", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(
            listOf("Петров Сантехник", "Иван Петров", "Аспетрович"),
            result.callLog.map { it.displayName }
        )
    }

    @Test
    fun `журнал по алфавиту — по имени, без имени в конце`() {
        val log = listOf(
            group("+79000000001", "Яков Петров"),
            group("+79000000002", null),
            group("+79000000003", "Борис Петров")
        )
        val result = ContactSearch.search(emptyList(), log, "9000", SortOrder.ALPHABET, nowMillis = now)
        assertEquals(listOf("Борис Петров", "Яков Петров", null), result.callLog.map { it.displayName })
    }

    @Test
    fun `журнал частые — при равном совпадении чаще выше`() {
        val log = listOf(
            group("+79000000001", "Пётр А", count = 2, lastDate = now),
            group("+79000000002", "Пётр Б", count = 9, lastDate = now - day)
        )
        val result = ContactSearch.search(emptyList(), log, "пётр", SortOrder.FREQUENCY, nowMillis = now)
        assertEquals(listOf("Пётр Б", "Пётр А"), result.callLog.map { it.displayName })
    }

    @Test
    fun `контакты буквами по алфавиту — без учёта совпадения`() {
        val result = ContactSearch.search(
            listOf(contact(1, "Яна Петрова"), contact(2, "Аспетрович"), contact(3, "Петров")),
            emptyList(), "петр", SortOrder.ALPHABET, nowMillis = now
        )
        assertEquals(listOf("Аспетрович", "Петров", "Яна Петрова"), result.contacts.map { it.displayName })
    }

    // ── 2.10.9: письмо пользователя — порядок и имя с фамилией ────────────

    private val t9 = com.ogneliss.dialer.t9.T9Engine::toDigits

    @Test
    fun `звонки считаются по всем группам номера, а не по самой старой`() {
        // Было: associateBy оставлял последнюю группу списка — самую старую,
        // и вчерашний разговор в счёт не шёл
        val andrey = contact(1, "Андрей", number = "+79000000001")
        val anna = contact(2, "Анна", number = "+79000000002")
        val log = listOf(
            group("+79000000002", count = 1, lastDate = now - day),
            group("+79000000001", count = 3, lastDate = now - 100 * day),
            group("+79000000002", count = 1, lastDate = now - 200 * day)
        )
        val result = ContactSearch.search(listOf(andrey, anna), log, "2", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals("Анна", result.contacts.first().displayName)
    }

    @Test
    fun `звонки на второй номер контакта тоже в счёт`() {
        val alla = contact(1, "Алла", number = "+79000000001")
        val andrey = Contact(
            id = 2, lookupKey = "k2", displayName = "Андрей", photoUri = null, starred = false,
            numbers = listOf(
                PhoneNumber("+79000000002", "Mobile", "+79000000002"),
                PhoneNumber("+79000000003", "Work", "+79000000003")
            )
        )
        val log = listOf(group("+79000000003", count = 4, lastDate = now - day))
        val result = ContactSearch.search(listOf(alla, andrey), log, "2", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals("Андрей", result.contacts.first().displayName)
    }

    @Test
    fun `недавний собеседник с фамилией первой — выше тёзок без звонков`() {
        // «Делаю поиск по имени — даже если недавно разговаривали, нужный
        // контакт в конце списка»: начало второго слова проигрывало 500 очков
        val contacts = listOf(
            contact(1, "Иван Абрамов", number = "+79000000001"),
            contact(2, "Иван Борисов", number = "+79000000002"),
            contact(3, "Петров Иван", number = "+79000000003")
        )
        val log = listOf(group("+79000000003", count = 1, lastDate = now - 2 * day))
        val result = ContactSearch.search(contacts, log, t9("иван"), SortOrder.RELEVANCE, nowMillis = now)
        assertEquals("Петров Иван", result.contacts.first().displayName)
    }

    @Test
    fun `буквами недавний собеседник выше давнего при равном совпадении`() {
        val contacts = listOf(
            contact(1, "Ольга Старая", number = "+79000000001"),
            contact(2, "Ольга Новая", number = "+79000000002")
        )
        val log = listOf(
            group("+79000000002", count = 1, lastDate = now - day),
            group("+79000000001", count = 1, lastDate = now - 300 * day)
        )
        val result = ContactSearch.search(contacts, log, "ольга", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals("Ольга Новая", result.contacts.first().displayName)
    }

    @Test
    fun `имя и фамилия подряд находят контакт и запись журнала`() {
        // «Когда после имени начинать набирать фамилию, пишет, что контакт
        // не найден»
        val ivan = contact(1, "Иван Петров")
        val other = contact(2, "Иван Сидоров")
        val log = listOf(group("+79000000009", "Иван Петров"))
        val byDigits = ContactSearch.search(listOf(ivan, other), log, t9("иванпе"), SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(ivan), byDigits.contacts)
        assertEquals(1, byDigits.callLog.size)

        val reversed = ContactSearch.search(listOf(ivan, other), log, t9("петрив"), SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(ivan), reversed.contacts)

        val byText = ContactSearch.search(listOf(ivan, other), log, "пет иван", SortOrder.RELEVANCE, nowMillis = now)
        assertEquals(listOf(ivan), byText.contacts)
        assertEquals(1, byText.callLog.size)
    }

    @Test
    fun `экран контактов находит имя и фамилию в любом порядке`() {
        val ivan = contact(1, "Иван Петров")
        assertTrue(ContactSearch.matchesListQuery(ivan, "петров иван"))
        assertTrue(ContactSearch.matchesListQuery(ivan, "ив пе"))
        assertTrue(!ContactSearch.matchesListQuery(ivan, "иван сидоров"))
    }

    /** По anyContact и anyLog решается, догружать ли журнал (2.12.4, ревью 16). */
    @Test
    fun `проверка перед догрузкой отвечает то же, что поиск`() {
        val contacts = listOf(contact(1, "Андрей Клинов"), contact(2, "Вера"))
        val log = listOf(group("+79005550101"), group("+79005550202", "Сантехник"))
        val notes = mapOf("+79005550101" to NumberNote(e164 = "+79005550101", note = "доставка", tags = emptyList()))
        for (q in listOf("5546", "клин", "доставка", "34275", "0202", "сантех", "ёж", "99999")) {
            val found = ContactSearch.search(contacts, log, q, SortOrder.RELEVANCE, notes, now)
            assertEquals(q, found.contacts.isNotEmpty(), ContactSearch.anyContact(contacts, q, notes))
            assertEquals(q, found.callLog.isNotEmpty(), ContactSearch.anyLog(log, q, notes))
        }
    }

    /** 2.12.4: нашли по второму номеру — звонить на него. Было: всегда на первый. */
    @Test
    fun `номер найденного контакта — тот, что набрали`() {
        val person = contact(1, "Борис").copy(
            numbers = listOf(
                PhoneNumber("+79008880001", "Мобильный", "+79008880001"),
                PhoneNumber("+74951234567", "Рабочий", "+74951234567"),
                PhoneNumber("+74957654321", "Дом", "+74957654321")
            )
        )
        fun found(q: String) = ContactSearch.numbersFor(person, q).map { it.label }
        assertEquals("совпал один", listOf("Рабочий"), found("495123"))
        assertEquals("совпали два — они первые, выбирать человеку", listOf("Рабочий", "Дом", "Мобильный"), found("495"))
        assertEquals("без запроса", listOf("Мобильный", "Рабочий", "Дом"), found(""))
        assertEquals("по имени буквами", listOf("Мобильный", "Рабочий", "Дом"), found("Бор"))
        val one = contact(2, "Анна")
        assertEquals(one.numbers, ContactSearch.numbersFor(one, "999"))
    }
}
