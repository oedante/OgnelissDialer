package com.ogneliss.dialer.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey

/**
 * КЛЮЧИ ХРАНЕНИЯ НАСТРОЕК (2.9.24, техдолг, этап 5г: из Prefs.kt, был private object Keys).
 *
 * Строковые константы — часть контракта совместимости: переименование ключа равносильно
 * сбросу настройки у пользователя, смена типа — сбою чтения старого значения. Поэтому
 * все ключи сверяет PrefsKeysTest со списком, записанным до переноса.
 *
 * internal, а не private: читает и пишет их по-прежнему только Prefs; переключатели
 * (SwitchSetting) и выборы (ChoiceSetting) держат свои ключи сами.
 */
internal object PrefsKeys {
    // Жесты
    val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
    val SWIPE_TRIGGER_DP = intPreferencesKey("swipe_trigger_dp")
    val SWIPE_POSITIONAL = intPreferencesKey("swipe_positional")
    val SWIPE_VELOCITY = intPreferencesKey("swipe_velocity")
    val SWIPE_HORIZONTAL_START = booleanPreferencesKey("swipe_horizontal_start")
    val SWIPE_RIGHT_EXTRA = stringPreferencesKey("swipe_right_extra")
    val SWIPE_LEFT_EXTRA = stringPreferencesKey("swipe_left_extra")
    val SWIPE_LEFT = stringPreferencesKey("swipe_left")
    // 2.1.0: свайпы раздела «SMS» — свои, отдельно от журнала
    val SMS_SWIPE_RIGHT = stringPreferencesKey("sms_swipe_right")
    val SMS_SWIPE_LEFT = stringPreferencesKey("sms_swipe_left")
    val SMS_SWIPE_RIGHT_EXTRA = stringPreferencesKey("sms_swipe_right_extra")
    val SMS_SWIPE_LEFT_EXTRA = stringPreferencesKey("sms_swipe_left_extra")
    // 2.1.0: закреплённые переписки — свои, отдельно от журнала
    val SMS_PINNED = stringPreferencesKey("sms_pinned")
    // 2.1.0: архив — переписки («ключ|время» строками) и записи журнала (id через запятую)
    val SMS_ARCHIVED = stringPreferencesKey("sms_archived")
    // 2.10.4: группы SMS — как чат (SmsGroups: строка на группу)
    val SMS_GROUPS = stringPreferencesKey("sms_groups")
    val CALL_ARCHIVED = stringPreferencesKey("call_archived")
    // Оформление
    val THEME = stringPreferencesKey("theme")
    val THEME_PRESET = stringPreferencesKey("theme_preset")
    // 1.9.0: оформление как в Ogneliss Mail
    val ACCENT_COLOR = intPreferencesKey("accent_color")
    val CORNER_SIZE = stringPreferencesKey("corner_size")
    val LIST_DENSITY = stringPreferencesKey("list_density")
    val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
    val UI_FONT = stringPreferencesKey("ui_font")
    /** Файл шрифта телефона или свой (2.11.13, UiFont.PHONE и FILE). */
    val UI_FONT_FILE = stringPreferencesKey("ui_font_file")
    val LANGUAGE = stringPreferencesKey("language")
    val CARRIER_INFO = stringPreferencesKey("carrier_info")
    val JOURNAL_STYLE = stringPreferencesKey("journal_style")

    /**
     * Номер, с которого «звонят» при псевдозвонке.
     *
     * Пусто — берётся случайный контакт. Это и значение
     * по умолчанию: тот, кто нажмёт кнопку в неудобный момент,
     * ничего заранее не настраивал.
     */
    val FAKE_CALL_NUMBER = stringPreferencesKey("fake_call_number")

    /**
     * Показывать ли круглую кнопку псевдозвонка на экранах.
     *
     * Включена по умолчанию: без кнопки функцию найдёт только тот,
     * кто уже знает про неё. Но она видна всем, кто смотрит
     * на экран, и человеку, которому эта функция не нужна,
     * её лучше убрать.
     */

    /**
     * Время назначенного псевдозвонка, RTC. 0 — не назначен.
     *
     * Будильник в системе о себе не рассказывает: спросить
     * AlarmManager «а что там назначено» нельзя. Без своей записи
     * окно псевдозвонка не может показать, установлен ли он
     * и на когда, — а без этого «Отменить» нажимают вслепую.
     */
    val FAKE_CALL_AT = longPreferencesKey("fake_call_at")

    /**
     * Последний известный список SIM-карт, строкой JSON.
     *
     * Нужен, чтобы кнопки выбора карты были на экране с первого
     * кадра. Разбор — в DialerViewModel, рядом с cachedSims.
     */
    val SIM_CACHE = stringPreferencesKey("sim_cache")
    val PINNED_NUMBERS = stringPreferencesKey("pinned_numbers")
    /** «Написать»: установленные мессенджеры для любого номера (1.3.5, выкл.). */
    /** Подписи «Входящий вызов» и «Соединение…» на экране вызова (2.9.7, вкл.). */
    /** Живой фон экрана вызова (1.5.1, по умолчанию вкл.). */
    /**
     * Свой фон экрана вызова (2.7.4): отметка — время сохранения снимка,
     * 0 или нет ключа — снимка нет. Сами файлы — call/CallBackgrounds.kt.
     */
    val CALL_BG_INCOMING = longPreferencesKey("call_bg_incoming")
    val CALL_BG_OUTGOING = longPreferencesKey("call_bg_outgoing")
    /** Картинки вместо фото (2.8.0): отметки, как у фона вызова; где показывать. */
    val AVATAR_NO_PHOTO = longPreferencesKey("avatar_no_photo")
    val AVATAR_UNKNOWN = longPreferencesKey("avatar_unknown")
    val AVATAR_SCOPE = stringPreferencesKey("avatar_scope")
    /** Фото звонящего: на весь экран, круг или квадрат (1.5.5). */
    val CALL_PHOTO_STYLE = stringPreferencesKey("call_photo_style")
    // 2.9.5: облик живого фона — тоны темы или «Пламя» (AmbientStyle)
    val CALL_AMBIENT_STYLE = stringPreferencesKey("call_ambient_style")
    /** Правила защиты от спама — для какой SIM (2.9.8, SpamSimScope). */
    val SPAM_SIM_SCOPE = stringPreferencesKey("spam_sim_scope")
    // 2.9.12: свои правила SIM 2 («Свои для каждой SIM»); нет ключа — как у общих
    val SPAM_SIM2_HIDDEN = booleanPreferencesKey("spam_sim2_block_hidden")
    val SPAM_SIM2_NOT_IN_CONTACTS = booleanPreferencesKey("spam_sim2_block_not_in_contacts")
    val SPAM_SIM2_TAGGED = booleanPreferencesKey("spam_sim2_block_tagged_spam")
    val SPAM_SIM2_QUIET = stringPreferencesKey("spam_sim2_quiet_hours")
    // 2.11.5: своё время тихих часов SIM 2; нет ключа — как у общих
    val SPAM_SIM2_QUIET_FROM = intPreferencesKey("spam_sim2_quiet_hours_from")
    val SPAM_SIM2_QUIET_TO = intPreferencesKey("spam_sim2_quiet_hours_to")
    /** Размер портрета на экране вызова (1.5.7). */
    val CALL_PHOTO_SIZE = stringPreferencesKey("call_photo_size")
    /** Ответ на вызов: касанием или сдвигом (1.5.8). */
    val ANSWER_MODE = stringPreferencesKey("answer_mode")
    val WIDGET_SHAPE = stringPreferencesKey("widget_shape")
    /** Отдельные значки «SMS» и «Контакты» в списке приложений (2.6.0, SectionIcons). */
    /** Цветные стрелки типа вызова (2.7.0, форум, 21vasya; выкл.): разбор в CallArrowColor. */
    /** Длительность разговора в строке журнала (2.9.8, форум, Bublikov34; выкл.). */
    /** «При запуске открывать» (2.7.0, форум, oleg_p): разбор в StartSection. */
    val START_SECTION = stringPreferencesKey("start_section")
    /** Последний открытый главный раздел — для «Последний раздел» (2.7.0). */
    val LAST_SECTION = stringPreferencesKey("last_section")
    /** Имя контакта: «Имя Фамилия» или «Фамилия Имя» (1.6.2). */
    val CONTACT_NAME_FORMAT = stringPreferencesKey("contact_name_format")
    /** Порядок контактов: по имени или по фамилии (1.6.2). */
    val CONTACT_SORT = stringPreferencesKey("contact_sort")
    /** Аккаунт последнего созданного контакта (1.7.0): «тип\u0000имя». */
    val CONTACT_ACCOUNT = stringPreferencesKey("contact_account")
    /** Масштаб интерфейса (1.5.6). */
    val UI_SCALE = stringPreferencesKey("ui_scale")
    // 2.2.1: размер шрифта, как в Ogneliss Mail
    val FONT_SCALE = floatPreferencesKey("font_scale")
    /** Размер текста SMS в переписке (2.8.5), отдельно от размера шрифта приложения. */
    val SMS_TEXT_SCALE = floatPreferencesKey("sms_text_scale")
    /** Недавние смайлы панели строки ввода (2.11.6): через пробел, последний выбранный — первым. */
    val EMOJI_RECENT = stringPreferencesKey("emoji_recent")
    /** Высота клавиатуры набора (2.9.36), множитель высоты клавиши — DialpadHeight. */
    val DIALPAD_HEIGHT = floatPreferencesKey("dialpad_height")
    /** Размер имён и фото в списках (2.10.3), множители 0,8…1,6 — ListNameScale. */
    val LIST_NAME_SCALE = floatPreferencesKey("list_name_scale")
    val LIST_PHOTO_SCALE = floatPreferencesKey("list_photo_scale")
    /** Размер портретов избранных (27.12.2026) — FavouritePhotoScale. */
    val FAVOURITE_PHOTO_SCALE = floatPreferencesKey("favourite_photo_scale")
    /** Что было до режима для слабого зрения — строками «ключ=значение» (VisionMode). */
    val VISION_MODE_BEFORE = stringPreferencesKey("vision_mode_before")
    // 2.2.2: подсказка о свайпах в журнале показана
    val SWIPE_HINT_DONE = booleanPreferencesKey("swipe_hint_done")
    val HOLD_HINT_DONE = booleanPreferencesKey("hold_hint_done")
    val GROUPING_MODE = stringPreferencesKey("grouping_mode")
    val SORT_ORDER = stringPreferencesKey("sort_order")
    val DEFAULT_SIM = intPreferencesKey("default_sim")
    // 2.9.11: «Карта по номеру» — правила «слот|маска» строками (SimRules)
    val SIM_RULES = stringPreferencesKey("sim_rules")
    /** Пользовательские имена слотов: "Рабочая", "Личная". */
    val SIM_LABEL_1 = stringPreferencesKey("sim_label_1")
    val SIM_LABEL_2 = stringPreferencesKey("sim_label_2")
    /** Цвет карты по слоту (2.11.10): SimFill, разбор там же. */
    val SIM_FILL_1 = stringPreferencesKey("sim_fill_1")
    val SIM_FILL_2 = stringPreferencesKey("sim_fill_2")
    /** Автодозвон (1.8.0): выключен, предлагать, сразу — разбор в RedialPolicy. */
    val AUTO_REDIAL = stringPreferencesKey("auto_redial")
    /** Сколько раз и как часто (1.8.0): готовые сочетания RedialPace. */
    val AUTO_REDIAL_PACE = stringPreferencesKey("auto_redial_pace")
    /**
     * Сообщения (2.0.0): разбор в sms/SmsRole.kt (SmsSettings).
     * «sms_in_app» убран в 2.1.0 — сохранённое значение больше не читается.
     */
    // 2.9.1: «Скрывать текст в уведомлениях» — разбор в SettingsRegistry
    val SMS_HIDE_TEXT = booleanPreferencesKey("sms_hide_text")
    // 2.9.12: вместо переключателя — выбор из трёх (SmsTextMode); без него решает прежний
    val SMS_TEXT_MODE = stringPreferencesKey("sms_text_mode")
    // 2.9.2: конструктор нижней панели — разбор в PanelSlots
    val PANEL_SLOTS = stringPreferencesKey("panel_slots")
    /** 2.12.4: своя раскладка, с которой ушли на готовый набор, — к ней можно вернуться. */
    val PANEL_SLOTS_OWN = stringPreferencesKey("panel_slots_own")
    // 2.9.3: порядок и показ «Инструментов» меню (FolderOrder). «Разделы справа» (panel_side) —
    // убраны в 2.11.0: значение в файле настроек осталось, его больше никто не читает
    val MENU_TOOLS = stringPreferencesKey("menu_tools")
    /** 2.9.9: порядок и показ пунктов колонки справа (RailItem, FolderOrder). */
    val RAIL_ITEMS = stringPreferencesKey("rail_items")
    // 2.2.0
    val SMS_UNDO_SEND = stringPreferencesKey("sms_undo_send")
    val SMS_OTP_CLEANUP = stringPreferencesKey("sms_otp_cleanup")
    val SMS_FOLDERS = stringPreferencesKey("sms_folders")
    /**
     * Порядок и показ папок журнала и контактов (2.5.0, FolderOrder). С 2.9.36 не читаются:
     * «Папок» в меню нет. Ключи оставлены — имя не должно достаться новой настройке,
     * у кого-то в хранилище старое значение.
     */
    val JOURNAL_FOLDERS = stringPreferencesKey("journal_folders")
    val CONTACT_FOLDERS = stringPreferencesKey("contact_folders")
    /** 2.9.36: скрытые адресные книги в контактах — ключи ContactBooks (разбор там же). */
    val HIDDEN_CONTACT_BOOKS = stringSetPreferencesKey("hidden_contact_books")
    /** 2.11.10: отбор контактов («Все», «Избранные», «Часто»…) — ContactFilter, разбор в Prefs. */
    val CONTACT_FILTER = stringPreferencesKey("contact_filter")
    val NOTES_RETENTION = stringPreferencesKey("notes_retention")
    val NOTES_RETENTION_SCOPE = stringPreferencesKey("notes_retention_scope")
    /** Тихие часы для незнакомых (1.8.0): разбор в call/QuietHours.kt. */
    val QUIET_HOURS = stringPreferencesKey("quiet_hours")
    /** Своё время тихих часов (2.11.5, QuietHours.CUSTOM): начало и конец, минуты от полуночи. */
    val QUIET_FROM = intPreferencesKey("quiet_hours_from")
    val QUIET_TO = intPreferencesKey("quiet_hours_to")
    val EXTERNAL_LOOKUP_IDS = stringSetPreferencesKey("external_lookup_ids")
    // Служебное
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    // 2.7.0: не читается и не пишется — шторка жестов при первом запуске удалена
    // (обзор вида 15.11.2026); ключ оставлен, у кого он уже лежит в хранилище
    val GESTURE_HINT_SHOWN = booleanPreferencesKey("gesture_hint_shown")
    val OWN_NUMBER = stringPreferencesKey("own_number")
    /** Метка установки (2.7.1): разбор у DeviceTransfer. */
    val INSTALL_ID = stringPreferencesKey("install_id")
    val CONSENT_VERSION = intPreferencesKey("consent_version")
    val SCHEMA_VERSION = intPreferencesKey("schema_version")
    /** Разовый перевод на «Малахит» сделан (2.12.4, MalachiteMigration). */
    val MALACHITE_MOVED = booleanPreferencesKey("malachite_moved")

    /**
     * НЕ НАСТРОЙКИ, А ДАННЫЕ И СЛУЖЕБНЫЕ ОТМЕТКИ (2.11.14): «Сбросить настройки» их не трогает.
     * Новый ключ, в котором лежит то, что человек создал или собрал (список, название, правило),
     * — добавить сюда: тест ResetKeepsDataTest напомнит о «sms_groups» и остальных.
     */
    val DATA: Set<String> = setOf(
        SMS_PINNED, SMS_ARCHIVED, SMS_GROUPS, CALL_ARCHIVED, PINNED_NUMBERS,
        SIM_RULES, SIM_LABEL_1, SIM_LABEL_2, SIM_CACHE, OWN_NUMBER, FAKE_CALL_AT,
        LAST_SECTION, CONTACT_ACCOUNT, EMOJI_RECENT, SWIPE_HINT_DONE, HOLD_HINT_DONE, GESTURE_HINT_SHOWN,
        // Язык — выбор человека, а не оформление: и «Вернуть как было» его не меняет
        LANGUAGE,
        ONBOARDING_DONE, INSTALL_ID, CONSENT_VERSION, SCHEMA_VERSION, MALACHITE_MOVED
    ).mapTo(HashSet()) { it.name }
}
