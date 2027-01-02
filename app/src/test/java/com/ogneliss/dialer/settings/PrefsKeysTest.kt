package com.ogneliss.dialer.settings

import androidx.datastore.preferences.core.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type

/**
 * КЛЮЧИ ХРАНЕНИЯ НАСТРОЕК НЕ МЕНЯЮТСЯ (2.9.24, техдолг, этап 5г).
 *
 * Строка ключа — то, под чем значение лежит в файле настроек на телефоне. Переименуют
 * ключ — у человека настройка молча сбросится к умолчанию; поменяют тип — чтение старого
 * значения упадёт. Поэтому при разборе Prefs.kt по файлам ключи сверяются со списком,
 * записанным ДО переноса: имя поля, тип значения и строка ключа — все 81.
 *
 * Список меняется только вместе с новой настройкой — и тогда вместе с ней же, глядя
 * на него: старые строки трогать нельзя.
 */
class PrefsKeysTest {

    /** Объект с ключами: до 2.9.24 — Prefs\$Keys, после переноса — PrefsKeys. */
    private val keysClass = "com.ogneliss.dialer.settings.PrefsKeys"

    @Test
    fun `ключи хранения — те же имена, типы и строки`() {
        val cls = Class.forName(keysClass)
        val actual = cls.declaredFields
            .filter { Preferences.Key::class.java.isAssignableFrom(it.type) }
            .associate { field ->
                field.isAccessible = true
                val key = field.get(null) as Preferences.Key<*>
                val valueType = (field.genericType as ParameterizedType).actualTypeArguments[0]
                field.name to "${typeName(valueType)}:${key.name}"
            }
            .toSortedMap()
        assertEquals(GOLDEN.toSortedMap(), actual)
    }

    @Test
    fun `строки ключей не повторяются`() {
        val names = GOLDEN.values.map { it.substringAfter(':') }
        assertEquals(names.size, names.toSet().size)
    }

    // Рефлексия отдаёт тип из Preferences.Key<Int> обёрткой java.lang.Integer —
    // это и есть Int::class.javaObjectType (писать java.lang.Integer в Kotlin не советуют)
    private fun typeName(type: Type): String = when (type) {
        is ParameterizedType -> (type.rawType as Class<*>).simpleName
        Int::class.javaObjectType -> "Int"
        Long::class.javaObjectType -> "Long"
        Boolean::class.javaObjectType -> "Boolean"
        Float::class.javaObjectType -> "Float"
        else -> (type as Class<*>).simpleName
    }

    private companion object {
        /** Записано из Prefs.kt 2.9.23, до разбора файла: поле → «тип:строка ключа». */
        val GOLDEN = mapOf(
        "ACCENT_COLOR" to "Int:accent_color",
        "ANSWER_MODE" to "String:answer_mode",
        "AUTO_REDIAL" to "String:auto_redial",
        "AUTO_REDIAL_PACE" to "String:auto_redial_pace",
        "AVATAR_NO_PHOTO" to "Long:avatar_no_photo",
        "AVATAR_SCOPE" to "String:avatar_scope",
        "AVATAR_UNKNOWN" to "Long:avatar_unknown",
        "CALL_AMBIENT_STYLE" to "String:call_ambient_style",
        "CALL_ARCHIVED" to "String:call_archived",
        "CALL_BG_INCOMING" to "Long:call_bg_incoming",
        "CALL_BG_OUTGOING" to "Long:call_bg_outgoing",
        "CALL_PHOTO_SIZE" to "String:call_photo_size",
        "CALL_PHOTO_STYLE" to "String:call_photo_style",
        "CARRIER_INFO" to "String:carrier_info",
        "CONSENT_VERSION" to "Int:consent_version",
        "CONTACT_ACCOUNT" to "String:contact_account",
        "CONTACT_FILTER" to "String:contact_filter",
        "CONTACT_FOLDERS" to "String:contact_folders",
        "CONTACT_NAME_FORMAT" to "String:contact_name_format",
        "CONTACT_SORT" to "String:contact_sort",
        "CORNER_SIZE" to "String:corner_size",
        "DEFAULT_SIM" to "Int:default_sim",
        "DIALPAD_HEIGHT" to "Float:dialpad_height",
        "EMOJI_RECENT" to "String:emoji_recent",
        "EXTERNAL_LOOKUP_IDS" to "Set:external_lookup_ids",
        "FAKE_CALL_AT" to "Long:fake_call_at",
        "FAKE_CALL_NUMBER" to "String:fake_call_number",
        "FONT_SCALE" to "Float:font_scale",
        "GESTURE_HINT_SHOWN" to "Boolean:gesture_hint_shown",
        "GROUPING_MODE" to "String:grouping_mode",
        "HIDDEN_CONTACT_BOOKS" to "Set:hidden_contact_books",
        "HOLD_HINT_DONE" to "Boolean:hold_hint_done",
        "INSTALL_ID" to "String:install_id",
        "JOURNAL_FOLDERS" to "String:journal_folders",
        "JOURNAL_STYLE" to "String:journal_style",
        "LANGUAGE" to "String:language",
        "LAST_SECTION" to "String:last_section",
        "MALACHITE_MOVED" to "Boolean:malachite_moved",
        "LIST_DENSITY" to "String:list_density",
        "ANIMATION_SPEED" to "String:animation_speed",
        "LIST_NAME_SCALE" to "Float:list_name_scale",
        "LIST_PHOTO_SCALE" to "Float:list_photo_scale",
        "FAVOURITE_PHOTO_SCALE" to "Float:favourite_photo_scale",
        "VISION_MODE_BEFORE" to "String:vision_mode_before",
        "MENU_TOOLS" to "String:menu_tools",
        "NOTES_RETENTION" to "String:notes_retention",
        "NOTES_RETENTION_SCOPE" to "String:notes_retention_scope",
        "ONBOARDING_DONE" to "Boolean:onboarding_done",
        "OWN_NUMBER" to "String:own_number",
        "PANEL_SLOTS" to "String:panel_slots",
        "PANEL_SLOTS_OWN" to "String:panel_slots_own",
        "PINNED_NUMBERS" to "String:pinned_numbers",
        "QUIET_FROM" to "Int:quiet_hours_from",
        "QUIET_HOURS" to "String:quiet_hours",
        "QUIET_TO" to "Int:quiet_hours_to",
        "RAIL_ITEMS" to "String:rail_items",
        "SCHEMA_VERSION" to "Int:schema_version",
        "SIM_CACHE" to "String:sim_cache",
        "SIM_FILL_1" to "String:sim_fill_1",
        "SIM_FILL_2" to "String:sim_fill_2",
        "SIM_LABEL_1" to "String:sim_label_1",
        "SIM_LABEL_2" to "String:sim_label_2",
        "SIM_RULES" to "String:sim_rules",
        "SMS_ARCHIVED" to "String:sms_archived",
        "SMS_FOLDERS" to "String:sms_folders",
        "SMS_GROUPS" to "String:sms_groups",
        "SMS_HIDE_TEXT" to "Boolean:sms_hide_text",
        "SMS_OTP_CLEANUP" to "String:sms_otp_cleanup",
        "SMS_PINNED" to "String:sms_pinned",
        "SMS_SWIPE_LEFT" to "String:sms_swipe_left",
        "SMS_SWIPE_LEFT_EXTRA" to "String:sms_swipe_left_extra",
        "SMS_SWIPE_RIGHT" to "String:sms_swipe_right",
        "SMS_SWIPE_RIGHT_EXTRA" to "String:sms_swipe_right_extra",
        "SMS_TEXT_MODE" to "String:sms_text_mode",
        "SMS_TEXT_SCALE" to "Float:sms_text_scale",
        "SMS_UNDO_SEND" to "String:sms_undo_send",
        "SORT_ORDER" to "String:sort_order",
        "SPAM_SIM2_HIDDEN" to "Boolean:spam_sim2_block_hidden",
        "SPAM_SIM2_NOT_IN_CONTACTS" to "Boolean:spam_sim2_block_not_in_contacts",
        "SPAM_SIM2_QUIET" to "String:spam_sim2_quiet_hours",
        "SPAM_SIM2_QUIET_FROM" to "Int:spam_sim2_quiet_hours_from",
        "SPAM_SIM2_QUIET_TO" to "Int:spam_sim2_quiet_hours_to",
        "SPAM_SIM2_TAGGED" to "Boolean:spam_sim2_block_tagged_spam",
        "SPAM_SIM_SCOPE" to "String:spam_sim_scope",
        "START_SECTION" to "String:start_section",
        "SWIPE_HINT_DONE" to "Boolean:swipe_hint_done",
        "SWIPE_HORIZONTAL_START" to "Boolean:swipe_horizontal_start",
        "SWIPE_LEFT" to "String:swipe_left",
        "SWIPE_LEFT_EXTRA" to "String:swipe_left_extra",
        "SWIPE_POSITIONAL" to "Int:swipe_positional",
        "SWIPE_RIGHT" to "String:swipe_right",
        "SWIPE_RIGHT_EXTRA" to "String:swipe_right_extra",
        "SWIPE_TRIGGER_DP" to "Int:swipe_trigger_dp",
        "SWIPE_VELOCITY" to "Int:swipe_velocity",
        "THEME" to "String:theme",
        "THEME_PRESET" to "String:theme_preset",
        "UI_FONT" to "String:ui_font",
        "UI_FONT_FILE" to "String:ui_font_file",
        "UI_SCALE" to "String:ui_scale",
        "WIDGET_SHAPE" to "String:widget_shape"
        )
    }
}
