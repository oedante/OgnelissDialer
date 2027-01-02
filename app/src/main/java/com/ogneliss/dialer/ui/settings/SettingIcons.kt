package com.ogneliss.dialer.ui.settings

import androidx.compose.ui.graphics.vector.ImageVector
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * ЗНАЧКИ НАСТРОЕК (2.2.2) — как в настройках Ogneliss Mail.
 *
 * Автор, 12.11.2026: «посмотри UI… настройки» (за образец взята почта).
 * В почте у каждой строки настроек слева значок цвета акцента
 * (`SettingsItem`, `SettingsSwitchItem`): строку находят глазом по значку
 * раньше, чем читают заголовок. В диалере значки были только у разделов
 * на главном экране настроек, а строки внутри — голым текстом.
 *
 * Значки — отдельной таблицей, а не полем реестра: реестр — чистые данные
 * без Compose (его читают поиск и тесты), а значок — векторная картинка.
 * Тест SettingIconsTest следит, чтобы значок был у каждой настройки.
 */
internal fun settingIcon(id: String): ImageVector? = when (id) {
    // Оформление
    "language" -> OgnelissIcons.Forum
    "theme" -> OgnelissIcons.DarkMode
    "theme_preset" -> OgnelissIcons.Palette
    "dynamic_color" -> OgnelissIcons.Image
    "font_scale" -> OgnelissIcons.EditNote
    "sms_text_scale" -> OgnelissIcons.EditNote
    "ui_scale" -> OgnelissIcons.Smartphone
    "ui_font" -> OgnelissIcons.Article
    "corner_size" -> OgnelissIcons.RadioButtonUnchecked
    "list_density" -> OgnelissIcons.List
    "animation_speed" -> OgnelissIcons.Bolt
    "vision_mode" -> OgnelissIcons.Visibility
    "sys_accessibility" -> OgnelissIcons.OpenInNew
    "favourite_photo_scale" -> OgnelissIcons.PersonFilled
    "large_buttons" -> OgnelissIcons.TouchApp
    "dialpad_height" -> OgnelissIcons.Dialpad
    "button_labels" -> OgnelissIcons.Edit
    "contact_name_format" -> OgnelissIcons.Person
    "contact_sort" -> OgnelissIcons.FilterList
    "show_photo" -> OgnelissIcons.Image
    // 2.10.3: размер имён и фото в списках, «Избранное» в контактах, пропущенные жирным
    "list_name_scale" -> OgnelissIcons.Contacts
    "list_photo_scale" -> OgnelissIcons.PersonFilled
    "contacts_favourites" -> OgnelissIcons.Star
    "list_name_two_lines" -> OgnelissIcons.WrapText
    "conversation_journal" -> OgnelissIcons.Forum
    // SIM
    "sim_labels" -> OgnelissIcons.SimCard
    "sim_rules" -> OgnelissIcons.CallSplit
    "remember_sim" -> OgnelissIcons.CheckCircle
    "outgoing_sim" -> OgnelissIcons.CallMade
    "own_number" -> OgnelissIcons.Person
    "sys_sim" -> OgnelissIcons.OpenInNew
    // Жесты
    "swipe_right" -> OgnelissIcons.Swipe
    "swipe_left" -> OgnelissIcons.SwipeLeft
    "swipe_tuning" -> OgnelissIcons.Settings
    "panel_swipe_nav" -> OgnelissIcons.SwipeUp
    "haptic" -> OgnelissIcons.Smartphone
    "key_tones" -> OgnelissIcons.MusicNote
    // Журнал
    "grouping" -> OgnelissIcons.MergeType
    "carrier_info" -> OgnelissIcons.Info
    "dialpad_open_at_start" -> OgnelissIcons.Dialpad
    "sort_order" -> OgnelissIcons.Search
    "stats" -> OgnelissIcons.BarChart
    "notes_retention" -> OgnelissIcons.StickyNote2
    "notes_retention_scope" -> OgnelissIcons.Rule
    // SMS
    "sms_default_app" -> OgnelissIcons.Textsms
    "sms_delivery_reports" -> OgnelissIcons.MarkChatRead
    "sms_notifications_off" -> OgnelissIcons.NotificationsOff
    "sms_text_mode" -> OgnelissIcons.Lock
    "sms_locked_actions" -> OgnelissIcons.Lock
    "sms_undo_send" -> OgnelissIcons.Restore
    "sms_calls_in_thread" -> OgnelissIcons.Call
    "sms_otp_cleanup" -> OgnelissIcons.DeleteSweep
    "sms_folders" -> OgnelissIcons.Forum
    "sms_backup" -> OgnelissIcons.Save
    "sms_restore" -> OgnelissIcons.FileUpload
    "sms_swipe_right" -> OgnelissIcons.Swipe
    "sms_swipe_left" -> OgnelissIcons.SwipeLeft
    "messengers_any_number" -> OgnelissIcons.Chat
    // Быстрый доступ
    "panel_slots" -> OgnelissIcons.TouchApp
    "fake_call_button", "fake_call_number" -> OgnelissIcons.MobileVibrate
    "pinned" -> OgnelissIcons.PushPin
    "speed_dial" -> OgnelissIcons.Bolt
    "widget_shape", "pin_sms", "pin_contacts" -> OgnelissIcons.AddToHomeScreen
    // Вызовы
    "incoming_banner" -> OgnelissIcons.Notifications
    "call_bubble" -> OgnelissIcons.Call
    "answer_mode", "call_control" -> OgnelissIcons.TouchApp
    "swap_answer" -> OgnelissIcons.SwapCalls
    "dialpad_latin" -> OgnelissIcons.Dialpad
    // 2.11.13: отбой сдвигом
    "slide_to_hangup" -> OgnelissIcons.Swipe
    // 2.9.16: «Не поворачивать экран»
    "lock_portrait" -> OgnelissIcons.ScreenLockRotation
    "smart_speaker" -> OgnelissIcons.VolumeUp
    "proximity_screen_off" -> OgnelissIcons.PhonelinkLock
    "vibrate_on_connect" -> OgnelissIcons.CallMade
    "vibrate_on_end" -> OgnelissIcons.CallEnd
    "vibrate_on_cancel" -> OgnelissIcons.MobileVibrate
    "section_icons" -> OgnelissIcons.AddToHomeScreen
    "colored_call_arrows" -> OgnelissIcons.CallReceived
    "call_log_duration" -> OgnelissIcons.Schedule
    "call_log_number" -> OgnelissIcons.Dialpad
    // 2.11.7: основной номер отмечен в карточке той же галочкой
    "call_log_primary" -> OgnelissIcons.CheckCircle
    "call_log_age" -> OgnelissIcons.History
    "start_section" -> OgnelissIcons.OpenInNew
    "call_hide_contact_number" -> OgnelissIcons.Lock
    "call_status_labels" -> OgnelissIcons.Info
    "call_notification_number_type" -> OgnelissIcons.Person
    "call_photo_style" -> OgnelissIcons.Image
    "call_ambient_style" -> OgnelissIcons.Palette
    "spam_sim_scope" -> OgnelissIcons.SimCard
    "call_photo_size" -> OgnelissIcons.AccountCircle
    "call_animation" -> OgnelissIcons.Bolt
    // Сводные пункты (2.12.0)
    "at_start" -> OgnelissIcons.OpenInNew
    "vibration" -> OgnelissIcons.MobileVibrate
    "post_call_screen" -> OgnelissIcons.Checklist
    "redial" -> OgnelissIcons.RestartAlt
    "call_photo" -> OgnelissIcons.Image
    "call_live_background" -> OgnelissIcons.Bolt
    "call_backgrounds" -> OgnelissIcons.AddPhotoAlternate
    "call_texts" -> OgnelissIcons.Info
    "log_row" -> OgnelissIcons.List
    "avatars" -> OgnelissIcons.AccountCircle
    "notes_cleanup" -> OgnelissIcons.StickyNote2
    "call_bg_incoming", "call_bg_outgoing" -> OgnelissIcons.AddPhotoAlternate
    // 2.8.0: картинки вместо фото
    "avatar_no_photo" -> OgnelissIcons.Person
    "avatar_unknown" -> OgnelissIcons.PersonOff
    "avatar_scope" -> OgnelissIcons.Tune
    "post_call" -> OgnelissIcons.Checklist
    "post_call_unknown" -> OgnelissIcons.PersonOff
    "callback_suggestion" -> OgnelissIcons.PhoneCallback
    "auto_redial" -> OgnelissIcons.RestartAlt
    "auto_redial_pace" -> OgnelissIcons.Schedule
    // Система
    "sys_dnd" -> OgnelissIcons.NotificationsOff
    "sys_sound" -> OgnelissIcons.MusicNote
    "sys_notifications" -> OgnelissIcons.Notifications
    "sys_default_apps" -> OgnelissIcons.PhoneAndroid
    "battery" -> OgnelissIcons.BatteryAlert
    "incoming_screen" -> OgnelissIcons.Smartphone
    "permissions" -> OgnelissIcons.Lock
    // Защита
    "spam_overview" -> OgnelissIcons.Shield
    "block_tagged" -> OgnelissIcons.Report
    "block_hidden" -> OgnelissIcons.PhoneDisabled
    "block_unknown" -> OgnelissIcons.PersonOff
    // 2.11.13: кроме контактов и своего региона — «дома», значок своего края
    "block_other_regions" -> OgnelissIcons.Home
    "call_log_blocked" -> OgnelissIcons.Visibility
    "quiet_hours" -> OgnelissIcons.Schedule
    // 2.9.12: свои правила второй карты
    "spam_sim2" -> OgnelissIcons.SimCard
    "call_preview" -> OgnelissIcons.Smartphone
    "block_list" -> OgnelissIcons.Block
    "sys_blocked" -> OgnelissIcons.OpenInNew
    "external_lookup" -> OgnelissIcons.Search
    "scam_memo" -> OgnelissIcons.PrivacyTip
    // Обслуживание
    "backup_export" -> OgnelissIcons.Archive
    "backup_import" -> OgnelissIcons.Restore
    "contacts_import" -> OgnelissIcons.Contacts
    "calllog_export" -> OgnelissIcons.History
    "file_logging" -> OgnelissIcons.Code
    "log_save" -> OgnelissIcons.FileDownload
    "log_share" -> OgnelissIcons.Share
    "log_clear" -> OgnelissIcons.Delete
    "reset" -> OgnelissIcons.RestartAlt
    // О приложении
    "privacy" -> OgnelissIcons.PrivacyTip
    "terms" -> OgnelissIcons.Gavel
    "license" -> OgnelissIcons.Article
    "source_code" -> OgnelissIcons.Code
    "licenses" -> OgnelissIcons.List
    "rate_app" -> OgnelissIcons.Star
    "version" -> OgnelissIcons.Info
    else -> null
}
