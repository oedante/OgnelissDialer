package com.ogneliss.dialer.data

import androidx.compose.runtime.Immutable

/** Тип вызова в журнале. */
enum class CallType { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, VOICEMAIL }

/**
 * ОДНА ЗАПИСЬ ЖУРНАЛА, как её отдаёт система.
 * Сырые данные до группировки.
 */
/*
 * ══════════════════════════════════════════════════════════════════════════
 * ПРО @Immutable НА МОДЕЛЯХ
 * ══════════════════════════════════════════════════════════════════════════
 * Compose делит типы на стабильные и нестабильные. Для стабильных он
 * сравнивает значения и пропускает перерисовку, если ничего не изменилось.
 * Нестабильные считаются изменившимися ВСЕГДА.
 *
 * Класс считается нестабильным, если у него есть поле нестабильного типа.
 * `List` — интерфейс: за ним может стоять изменяемая реализация, поэтому
 * Compose считает его нестабильным по умолчанию.
 *
 * Следствие: класс с одним полем `List` делает нестабильным всё,
 * что его содержит. При любом обновлении данных перерисовывались ВСЕ
 * строки списка, а не только изменившиеся, — и вся работа по подготовке
 * строк заранее пропадала впустую.
 *
 * `@Immutable` — обещание компилятору: поля не меняются после создания,
 * можно сравнивать по значению. Обещание нужно держать: если внутрь
 * попадёт изменяемый список и его кто-то поменяет, Compose об этом
 * не узнает и покажет устаревшие данные.
 *
 * У нас списки создаются один раз при чтении из провайдера и дальше
 * не меняются — заменяются новыми объектами целиком. Обещание выполнимо.
 * ══════════════════════════════════════════════════════════════════════════
 */

@Immutable
data class CallLogEntry(
    val id: Long,
    val number: String,
    val e164: String,
    val cachedName: String?,
    val photoUri: String?,
    val type: CallType,
    val date: Long,
    val durationSec: Long,
    val phoneAccountId: String?,
    val contactId: Long?,
    /** Как сеть показала номер (2.6.0): скрытый — без номера, разбор у NumberPresentation. */
    val presentation: NumberPresentation = NumberPresentation.ALLOWED
)

/**
 * КАК СЕТЬ ПОКАЗАЛА НОМЕР ЗВОНЯЩЕГО (2.6.0) — CallLog.Calls.NUMBER_PRESENTATION.
 *
 * Автор, 14.11.2026, снимок карточки пропущенного: «Неизвестный номер никак
 * не определяется». Было: признак не читался вовсе — у вызова со скрытого
 * номера пустой заголовок в журнале и в карточке, пустая строка «Номера»,
 * и кнопки «Позвонить», «Написать», «В контакты», «Отметка» — на пустоту.
 * Системный диалер (снимок того же вызова) пишет «Номер скрыт», кнопки
 * вызова нет, «Добавить» и «Отправить сообщение» — серые.
 *
 * • ALLOWED — номер есть;
 * • RESTRICTED — звонящий скрыл номер («Номер скрыт»);
 * • UNKNOWN — сеть номер не передала («Номер не определён»), в том числе
 *   UNAVAILABLE (5, Android 13) и пустой номер без признака;
 * • PAYPHONE — таксофон.
 * Старые прошивки вместо признака пишут в номер «-1», «-2», «-3» — тоже
 * узнаются здесь, и номер тогда считается пустым.
 */
enum class NumberPresentation {
    ALLOWED, RESTRICTED, UNKNOWN, PAYPHONE;

    /** Номера нет: звонить, писать, заносить в книгу и отмечать нечего. */
    val hidden: Boolean get() = this != ALLOWED

    companion object {
        // Значения CallLog.Calls.PRESENTATION_* (без Android: проверяется тестами)
        private const val CODE_RESTRICTED = 2
        private const val CODE_UNKNOWN = 3
        private const val CODE_PAYPHONE = 4
        private const val CODE_UNAVAILABLE = 5

        fun of(code: Int?, number: String?): NumberPresentation {
            val raw = number?.trim().orEmpty()
            return when {
                code == CODE_RESTRICTED || raw == "-2" -> RESTRICTED
                code == CODE_PAYPHONE || raw == "-3" -> PAYPHONE
                code == CODE_UNKNOWN || code == CODE_UNAVAILABLE || raw == "-1" -> UNKNOWN
                raw.isEmpty() -> UNKNOWN
                else -> ALLOWED
            }
        }
    }
}

/**
 * КАРТОЧКА ЖУРНАЛА — несколько вызовов одного абонента, объединённые вместе.
 *
 * ── Что считается «одним абонентом» ────────────────────────────────────────
 * Если номер принадлежит контакту, группировка идёт по КОНТАКТУ, а не по
 * номеру. У «Любимой» в телефонной книге может быть три номера — звонки
 * с них должны попасть в одну карточку, иначе история разваливается
 * на три ленты и пользователь не видит целостной картины общения.
 *
 * Для номеров вне контактов ключ — сам номер в формате E.164.
 *
 * ── Счётчики по типам ──────────────────────────────────────────────────────
 * Карточка показывает не просто «(8)», а сколько из них входящих,
 * исходящих и пропущенных. Это отвечает на вопрос, который человек
 * задаёт себе, глядя в журнал: «это я ему звонил или он мне?».
 */
@Immutable
data class CallLogGroup(
    /** Стабильный ключ группы: "contact:123" или "number:+79001234567". */
    val key: String,
    /** Id последнего вызова — для операций удаления. */
    val lastCallId: Long,
    val number: String,
    val e164: String,
    val displayName: String?,
    val photoUri: String?,
    val contactId: Long?,

    /** Тип последнего вызова — определяет иконку карточки. */
    val lastType: CallType,
    val lastDate: Long,
    /** Длительность последнего вызова. */
    val durationSec: Long,

    /** Общее число вызовов в группе. */
    val count: Int,
    val incomingCount: Int,
    val outgoingCount: Int,
    val missedCount: Int,
    val rejectedCount: Int,
    /**
     * Сколько последних вызовов группы подряд — пропущенные (2.9.32, обзор окон Б8; автор: «только
     * если подряд несколько пропущенных, например „символ пропущенного 3“»). 0 или 1 — числа нет.
     */
    val missedStreak: Int = 0,

    /** Суммарная длительность всех разговоров группы. */
    val totalDurationSec: Long,
    /** Все номера абонента, попавшие в группу (у контакта их может быть несколько). */
    val numbers: List<String>,
    val subscriptionLabel: String?,
    val subscriptionId: String?,
    /** Как сеть показала номер последнего вызова (2.6.0, NumberPresentation). */
    val presentation: NumberPresentation = NumberPresentation.ALLOWED,
    /** Все записи группы — нужны для экрана истории по абоненту. */
    val entries: List<CallLogEntry> = emptyList()
) {
    /** Есть ли непросмотренные пропущенные — карточка подсвечивается. */
    /**
     * В истории общения ЕСТЬ пропущенные.
     *
     * ── Не путать с тревожной меткой в журнале ─────────────────────────────
     * Она загорается, только когда пропущен ПОСЛЕДНИЙ вызов:
     * см. CallLogRowMapper. Здесь же — факт за всю историю, и годится
     * он для фильтров и статистики, но не для окраски карточки.
     *
     * Иначе у человека, с которым созваниваются годами, карточка
     * горела бы красным всегда — и метка перестала бы что-либо
     * означать.
     */
    val hasAnyMissed: Boolean get() = missedCount > 0

    /** Односторонняя ли связь: только входящие или только исходящие. */
    val isOneWay: Boolean
        get() = (incomingCount + missedCount == 0) || (outgoingCount == 0)
}

@Immutable
data class Contact(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val photoUri: String?,
    val starred: Boolean,
    val numbers: List<PhoneNumber>,
    val emails: List<String> = emptyList(),
    /**
     * Даты: день рождения, годовщины.
     *
     * Хранятся как есть из книги — приложение их не толкует и не считает
     * возраст: у половины записей год не указан вовсе, а достраивать
     * его значило бы показывать выдуманное.
     */
    val events: List<ContactEvent> = emptyList(),
    /**
     * Имя в форме «Фамилия Имя» из книги (DISPLAY_NAME_ALTERNATIVE, 1.6.2)
     * — для настроек «Как показывать имя» и «Сортировка контактов».
     * Пусто — такое же, как displayName. Показывать — через ContactNames.
     */
    val nameAlt: String = "",
    /**
     * ОРГАНИЗАЦИЯ ИЗ КНИГИ (2.6.0, форум, oleg_p: «добавить поиск по
     * организации — для деловых контактов это важно»): название, отдел,
     * должность — первая заполненная запись Organization. По ним ищет
     * ContactSearch, строку для показа даёт [organizationLine].
     *
     * В кэш контактов (ContactCache) не попадает: кэш показывается до
     * первого чтения книги — доли секунды, — а лишний столбец значил бы
     * миграцию базы ради них.
     */
    val company: String = "",
    val department: String = "",
    val jobTitle: String = "",
    /**
     * АДРЕСНЫЕ КНИГИ КОНТАКТА (2.9.36) — ключи ContactBooks.keyOf его записей: Google,
     * «Телефон», DAVx⁵, WhatsApp… Для фильтра «Адресные книги» в контактах. Пусто —
     * не известны (кэш, как у организации, без них) — фильтр контакт не прячет.
     */
    val books: Set<String> = emptySet()
) {
    /**
     * Организация одной строкой: «Газпромбанк, ведущий специалист». Отдел
     * не показывается — строка вышла бы длиннее имени; искать по нему можно.
     */
    val organizationLine: String
        get() = listOf(company, jobTitle).filter { it.isNotBlank() }.joinToString(", ")
}

/** Дата из карточки контакта: подпись типа и сама дата в читаемом виде. */
@Immutable
data class ContactEvent(val label: String, val date: String)

@Immutable
data class PhoneNumber(
    val value: String,
    val label: String,
    val e164: String,
    /**
     * Основной номер контакта (2.11.7, разбор у PrimaryNumber): флаг книги
     * IS_SUPER_PRIMARY — тот же, что ставят «Контакты» телефона («По умолчанию»)
     * и «Запомнить выбор» при звонке. Основной стоит в списке первым.
     */
    val primary: Boolean = false
)

/**
 * SIM-карта в слоте.
 *
 * label — то, что показываем на кнопках: своё название, если задано,
 * иначе системное.
 *
 * carrier и systemName — чтобы человек мог понять, какая карта где,
 * когда подписывает слоты. «Слот 1» и «Слот 2» сами по себе ничего
 * не говорят: где у него какой номер, пользователь не знает (вопрос
 * пришёл от пользователя). По умолчанию null: сохранённый на диске
 * список карт этих полей не хранит, и после первого живого чтения
 * они появятся сами.
 */
@Immutable
data class SimSlot(
    val subscriptionId: Int,
    val slotIndex: Int,
    val label: String,
    val number: String?,
    /** Оператор, как его сообщает карта: «Beeline», «MTS RUS». */
    val carrier: String? = null,
    /** Имя карты в системе — то, что видно в настройках телефона. */
    val systemName: String? = null,
    /**
     * Встроенная eSIM, а не пластиковая карта. Не у всех два физических
     * слота: часто вторая «карта» — eSIM, и «Слот 2» человеку ни о чём
     * не говорит, а «eSIM» — сразу понятно.
     */
    val embedded: Boolean = false
)

data class SpeedDialEntry(val digit: Int, val number: String, val name: String?)


/**
 * ПРАВИЛО БЛОКИРОВКИ ИЛИ РАЗРЕШЕНИЯ.
 *
 * Модель, а не сущность Room: экранам и контроллерам не нужно знать,
 * что данные лежат в базе, а тестовым заглушкам — тащить за собой
 * аннотации Room.
 *
 * @param pattern номер в E.164 или маска вида «+7800*»
 * @param comment пометка пользователя: «холодные обзвоны», «курьер»
 * @param sim для какой SIM правило (2.9.22): обе, только первая или только вторая
 * @param time в какое время суток правило действует (2.9.22); null — всегда
 */
@Immutable
data class NumberRule(
    val pattern: String,
    val kind: String,
    val comment: String? = null,
    val createdAt: Long = 0,
    val sim: RuleSim = RuleSim.BOTH,
    val time: RuleTime? = null
) {
    val isAllow: Boolean get() = kind == RuleKind.ALLOW.key
    val isBlock: Boolean get() = kind == RuleKind.BLOCK.key

    /** Маска, а не точный номер: под неё попадает целый диапазон. */
    val isMask: Boolean get() = pattern.contains('*') || pattern.contains('?')

    /**
     * Действует ли правило на вызов или SMS со слота [slot] в минуту суток [minuteOfDay]:
     * разбор в RuleSim.covers и RuleTime.contains. Минута не передана — время не проверяется.
     */
    fun appliesTo(slot: Int?, minuteOfDay: Int? = null): Boolean =
        sim.covers(slot) && (minuteOfDay == null || time == null || time.contains(minuteOfDay))
}

/**
 * В КАКОЕ ВРЕМЯ СУТОК ДЕЙСТВУЕТ ПРАВИЛО СПИСКА (2.9.22).
 *
 * Автор, 29.11.2026, вслед за SIM у правила: «Так же можно предусмотреть включение
 * правил по времени суток, например с 7:00 по 18:00». Правило с временем вне своего
 * промежутка не участвует ни разрешением, ни запретом — как правило другой SIM.
 *
 * Минуты от полуночи по часам телефона; начало включается, конец — нет: «с 7:00
 * до 18:00» действует с 7:00 и до 17:59. Начало позже конца — промежуток через
 * полночь («с 22:00 до 7:00»), так же считают тихие часы (QuietHours.contains).
 * Начало, равное концу, — круглосуточно: такое правило хранится без времени (of).
 *
 * Время вызова или SMS — их собственное: входящий — сейчас, SMS — время получения,
 * журнал и папка «Заблокированные» — время последнего звонка или сообщения.
 * Иначе запись меняла бы пометку и папку в течение дня, хотя с ней ничего не случилось.
 */
@Immutable
data class RuleTime(
    /** Начало, минуты от полуночи: 0…1439. */
    val fromMinute: Int,
    /** Конец, не включается: 0…1439. */
    val toMinute: Int
) {
    /** Попадает ли минута суток [minuteOfDay] в промежуток (как QuietHours.contains). */
    fun contains(minuteOfDay: Int): Boolean = when {
        fromMinute == toMinute -> true
        fromMinute < toMinute -> minuteOfDay in fromMinute until toMinute
        else -> minuteOfDay >= fromMinute || minuteOfDay < toMinute
    }

    companion object {
        const val MINUTES_IN_DAY = 24 * 60

        /** Промежуток по умолчанию в окне правила: рабочий день, 9:00–18:00. */
        val DEFAULT = RuleTime(9 * 60, 18 * 60)

        /**
         * Время из базы или копии: нет одного из концов, вне суток или «круглосуточно»
         * (начало равно концу) — null, правило действует всегда.
         */
        fun of(fromMinute: Int?, toMinute: Int?): RuleTime? {
            if (fromMinute == null || toMinute == null) return null
            if (fromMinute !in 0 until MINUTES_IN_DAY || toMinute !in 0 until MINUTES_IN_DAY) return null
            if (fromMinute == toMinute) return null
            return RuleTime(fromMinute, toMinute)
        }

        /** Минута суток для момента [millis] — в часовом поясе телефона. */
        fun minuteOf(millis: Long): Int {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = millis }
            return c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        }
    }
}

/**
 * ДЛЯ КАКОЙ SIM ПРАВИЛО СПИСКА (2.9.22).
 *
 * Автор, 29.11.2026: «каждое правило (шаблон 8910*, +7910*, или *495, или полный
 * номер) белого или чёрного списка может действовать для двух SIM, или только для
 * первой, или только для второй». До 2.9.22 списки действовали на обе карты, а выбор
 * SIM был только у общих правил защиты (скрытые, не из контактов, с метками, тихие
 * часы — SpamSimScope). Теперь у каждого правила списка — своя карта; общие правила
 * по-прежнему настраиваются отдельно.
 *
 * Карту вызова или SMS сказать нельзя (одна SIM, система не передала её) — правило
 * действует: защита, которую включили, не должна пропасть от недостатка сведений.
 * Так же решает и SpamSimScope.
 *
 * key — то, что хранится в базе и в резервной копии; переименовывать нельзя.
 */
enum class RuleSim(val key: String) {
    /** На обеих картах — как у всех правил до 2.9.22, по умолчанию. */
    BOTH("both"),
    SIM1("sim1"),
    SIM2("sim2");

    /** Действует ли на слот [slot] (0 — SIM 1, 1 — SIM 2; null — карта неизвестна). */
    fun covers(slot: Int?): Boolean = when (this) {
        BOTH -> true
        SIM1 -> slot == null || slot == 0
        SIM2 -> slot == null || slot == 1
    }

    companion object {
        /** Неизвестное значение (старая копия, ошибка) — обе карты: так было до 2.9.22. */
        fun from(key: String?): RuleSim = entries.firstOrNull { it.key == key } ?: BOTH
    }
}

/**
 * ИТОГИ ПО АБОНЕНТУ ЗА ВСЮ ИСТОРИЮ.
 *
 * Считаются отдельным лёгким запросом, а не по загруженным страницам:
 * иначе числа в карточках растут по мере подгрузки, и человек видит,
 * как «5 вызовов» превращаются в «47».
 */
data class CallTotals(
    val total: Int,
    val incoming: Int,
    val outgoing: Int,
    val missed: Int,
    val rejected: Int,
    val durationSec: Long
) {
    /** Накопитель: считать в одном проходе дешевле, чем фильтровать список. */
    class Builder {
        private var total = 0
        private var incoming = 0
        private var outgoing = 0
        private var missed = 0
        private var rejected = 0
        private var duration = 0L

        fun add(type: Int, durationSec: Long) {
            total++
            duration += durationSec

            when (type) {
                android.provider.CallLog.Calls.INCOMING_TYPE -> incoming++
                android.provider.CallLog.Calls.OUTGOING_TYPE -> outgoing++
                android.provider.CallLog.Calls.MISSED_TYPE -> missed++
                android.provider.CallLog.Calls.REJECTED_TYPE -> rejected++
            }
        }

        fun build() = CallTotals(total, incoming, outgoing, missed, rejected, duration)
    }
}
