package com.ogneliss.dialer.settings

/*
 * ЗНАЧЕНИЯ НАСТРОЕК: ПОВЕДЕНИЕ (2.9.24, техдолг, этап 5г: из Prefs.kt).
 *
 * Свайпы, карта для исходящих, оператор и регион, SMS (отмена отправки, автоудаление
 * кодов), ответ на вызов, имена и порядок контактов, группировка журнала, порядок поиска.
 * Оформление — AppearanceValues.kt; хранение — Prefs.
 *
 * Перенесено без правок: имена значений хранятся строками, менять их нельзя (разбор
 * у каждого перечисления). Комментарии, оторвавшиеся за прошлые выпуски от своих
 * перечислений, возвращены к ним: «Ответ на вызов» — к AnswerMode.
 */

/**
 * ДЕЙСТВИЯ ДЛЯ ЖЕСТОВ.
 * Каждое значение имеет строковый ключ, который и сохраняется на диск.
 * Ключи менять нельзя — иначе у существующих пользователей слетят настройки.
 * Порядок элементов при этом можно менять свободно.
 */
enum class SwipeAction(val key: String) {
    NONE("none"),
    CALL("call"),

    /**
     * Позвонить с SIM 1 / SIM 2 (2.9.8, форум, Bublikov34: «свайп в одну сторону —
     * сим-карта 1 с её значком в момент свайпа, в другую — сим-карта 2»). Без
     * вопроса и без настройки «С какой SIM звонить свайпом»: карта — в самом
     * действии. Карты в этом слоте нет — звонок по общим правилам (CALL).
     */
    CALL_SIM1("call_sim1"),
    CALL_SIM2("call_sim2"),
    SMS("sms"),
    WHATSAPP("whatsapp"),
    TELEGRAM("telegram"),
    VIBER("viber"),
    EMAIL("email"),
    DELETE_FROM_LOG("delete_log"),
    BLOCK_NUMBER("block"),
    VIEW_CONTACT("view_contact"),
    EDIT_BEFORE_CALL("edit_before_call"),
    COPY_NUMBER("copy"),
    SHARE_NUMBER("share"),
    REMIND_CALLBACK("remind"),

    /**
     * Записать заметку к номеру.
     *
     * Самое частое желание после разговора с незнакомого номера —
     * пометить, кто это был. Свайпом это делается на месте,
     * не открывая карточку абонента.
     */
    ADD_NOTE("note");

    companion object {
        /**
         * Max убран (2.9.8, автор: «свайпы и звонки для мессенджера Max убираем,
         * у них так и не заработал выбор абонента по номеру»; форум, galadij:
         * «ссылка устарела или не действует»). Сохранённый ключ «max» —
         * «SMS»: свайп «написать» остаётся «написать», а не пропадает молча.
         */
        private const val RETIRED_MAX = "max"

        /** Слот SIM действия «Позвонить с SIM N» (0, 1); null — действие не про карту. */
        fun simSlotOf(action: SwipeAction): Int? = when (action) {
            CALL_SIM1 -> 0
            CALL_SIM2 -> 1
            else -> null
        }

        /**
         * Действие кнопки-трубки в строке по свайпам журнала (2.9.11,
         * DialerViewModel.handsetAction): звонящие свайпы — только «Позвонить
         * с SIM N» одной карты — эта карта; иначе «Позвонить».
         */
        fun handsetCall(right: SwipeAction, left: SwipeAction): SwipeAction {
            val calls = listOf(right, left)
                .filter { it == CALL || simSlotOf(it) != null }
                .distinct()
            return calls.singleOrNull()?.takeIf { simSlotOf(it) != null } ?: CALL
        }

        fun from(key: String?) = if (key == RETIRED_MAX) SMS else entries.firstOrNull { it.key == key } ?: NONE
    }
}

/*
 * Здесь была «SIM для действий свайпа» (enum SwipeSimMode: ASK, FIRST, SECOND).
 * 2.9.11: убрана — карта в самом действии свайпа (CALL_SIM1/CALL_SIM2, 2.9.8),
 * сохранённый выбор переносится один раз (SwipeSimMigration).
 */
/**
 * КАРТА ДЛЯ ЗВОНКОВ И SMS (2.9.1, форум, Hosato: «Как назначить действия
 * (звонки, смс) только на одну симку? Вторая симка нужна только для приёма
 * входящих звонков»).
 *
 * ASK — как было: при двух картах две кнопки вызова, выбор карты в журнале
 * и карточке. SIM1/SIM2 — все исходящие с этой карты: одна кнопка вызова на
 * клавиатуре, журнал, карточка и свайпы звонят без вопроса, новое SMS — с неё.
 * Входящие приходят на обе — это настройка исходящих.
 *
 * Хранится в прежнем ключе default_sim (номер слота, −1 — спрашивать): его
 * давно читает вызов (DialerViewModel.call), но выставить его было негде.
 */
enum class OutgoingSim(val slot: Int) {
    ASK(-1), SIM1(0), SIM2(1);

    companion object {
        fun fromSlot(slot: Int): OutgoingSim = entries.firstOrNull { it.slot == slot } ?: ASK
        fun from(name: String?): OutgoingSim = entries.firstOrNull { it.name == name } ?: ASK
    }
}

/**
 * ГДЕ ПОКАЗЫВАТЬ ОПЕРАТОРА И РЕГИОН.
 *
 * Сведения берутся из выгрузки Россвязи и есть у любого российского
 * номера, включая записанные в книге. Но нужны они не всем и не везде:
 *
 * • UNKNOWN_ONLY — только у незнакомых. Значение по умолчанию: у контакта
 *   с именем «Мама» оператор ничего не добавляет, а у номера без имени
 *   это единственное, за что можно зацепиться.
 * • ALL — у всех. Кому-то важно видеть, на какой номер звонили
 *   с рабочего, а на какой с личного.
 * • HIDDEN — не показывать. Строка под номером остаётся пустой,
 *   список становится спокойнее.
 */
enum class CarrierInfoMode {
    UNKNOWN_ONLY,
    ALL,
    HIDDEN;

    companion object {
        fun from(name: String?): CarrierInfoMode =
            entries.firstOrNull { it.name == name } ?: UNKNOWN_ONLY
    }
}

/**
 * ОТМЕНА ОТПРАВКИ SMS (2.2.0): сколько секунд после «Отправить» сообщение
 * ждёт в очереди с «Отменить» под пузырём (SmsQueue). OFF — сразу.
 */
enum class UndoSend(val seconds: Int) {
    OFF(0), S3(3), S5(5), S10(10);

    companion object {
        fun from(name: String?): UndoSend = entries.firstOrNull { it.name == name } ?: S5
    }
}

/**
 * АВТОУДАЛЕНИЕ КОДОВ (2.2.0): входящие с кодом подтверждения удаляются
 * через [hours] после прихода (OtpCleanup в sms). OFF — не удалять.
 */
enum class OtpCleanup(val hours: Int) {
    OFF(0), H1(1), H24(24);

    companion object {
        fun from(name: String?): OtpCleanup = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/**
 * ОТВЕТ НА ВЫЗОВ: КАСАНИЕМ ИЛИ СДВИГОМ (1.5.8, обзор интерфейса, У6).
 *
 * «Ответить» и «Отклонить» — большие кнопки, и это правильно для того,
 * кто смотрит на экран. Но телефон, вынутый из кармана со звонком, может
 * ответить или сбросить вызов случайным касанием ладони. Системные
 * диалеры поэтому отвечают сдвигом.
 *
 * По умолчанию — касанием, как было: менять привычку без спроса нельзя.
 * Сдвиг — по выбору; разбор жеста — в call/SlideToAnswer.kt.
 */
enum class AnswerMode {
    TAP,
    SLIDE,
    /** Вверх — ответить, вниз — отклонить (2.8.5, форум; VerticalSwipeToAnswer). */
    SWIPE_VERTICAL;

    companion object {
        fun from(name: String?): AnswerMode =
            entries.firstOrNull { it.name == name } ?: TAP
    }
}

/**
 * КАК ПОКАЗЫВАТЬ ИМЯ КОНТАКТА (1.6.2).
 *
 * Отзыв в Google Play: «сильно не хватает … сортировки по фамилии»;
 * автор, 23.10: «отображение имени контакта можно сделать настраиваемым
 * и предлагать пользователю выбор, как показывать».
 *
 * GIVEN_FIRST — «Имя Фамилия», как записано в книге (DISPLAY_NAME_PRIMARY);
 * FAMILY_FIRST — «Фамилия Имя» (DISPLAY_NAME_ALTERNATIVE: провайдер
 * собирает его из частей имени сам, запятую после фамилии убираем).
 * У записи без частей имени — организации, почты, одного слова —
 * обе формы совпадают. Разбор — data/ContactNames.kt.
 */
enum class ContactNameFormat {
    GIVEN_FIRST,
    FAMILY_FIRST;

    companion object {
        fun from(name: String?): ContactNameFormat =
            entries.firstOrNull { it.name == name } ?: GIVEN_FIRST
    }
}

/**
 * ПОРЯДОК СПИСКА КОНТАКТОВ (1.6.2): по имени или по фамилии.
 *
 * Отдельно от формата имени, как в системных «Контактах»: можно
 * показывать «Андрей Петров», а искать его под «П». Буква раздела —
 * по тому, по чему отсортировано.
 */
enum class ContactSort {
    GIVEN,
    FAMILY;

    companion object {
        fun from(name: String?): ContactSort =
            entries.firstOrNull { it.name == name } ?: GIVEN
    }
}

/**
 * Режим группировки журнала. Значения совпадают с CallLogGrouper.Mode.
 * Хранится строкой, поэтому имена менять нельзя.
 *
 * BY_CONTACT_DAY (2.9.36; форум, oleg_p: «в группировку вызовов добавить, кроме
 * абонента, ещё и дату, а то вся группировка собирается в один день») — вызовы
 * абонента одной строкой за каждый день.
 */
enum class GroupingMode { CONSECUTIVE, BY_CONTACT, BY_CONTACT_DAY, NONE }

/** Порядок результатов T9-поиска. */
enum class SortOrder { RELEVANCE, RECENCY, FREQUENCY, ALPHABET }
