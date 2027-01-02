package com.ogneliss.dialer.settings

import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.AutoRedialMode
import com.ogneliss.dialer.call.CallBackgrounds
import com.ogneliss.dialer.call.QuietHours
import com.ogneliss.dialer.call.RedialPace
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.util.LocaleManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * КОМАНДЫ ИЗМЕНЕНИЯ НАСТРОЕК.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ ВЫНЕСЕНО ИЗ VIEWMODEL
 * ══════════════════════════════════════════════════════════════════════════
 * Экраны настроек строятся из декларативного реестра и обращаются к ним
 * по строковым ключам. Соответствие «ключ → сеттер» — механическая
 * таблица на две сотни строк, которая не имеет отношения ни к журналу
 * вызовов, ни к контактам, ни к чему-либо ещё во ViewModel.
 *
 * Пока она лежала там, ViewModel рос, а таблицу нельзя было проверить
 * отдельно: пришлось бы поднимать весь граф зависимостей ради того,
 * чтобы убедиться, что ключ «large_buttons» доходит до нужного сеттера.
 *
 * ── Про строковые ключи ────────────────────────────────────────────────────
 * Ключи строковые, потому что реестр настроек декларативный, а декларация
 * не может ссылаться на функции. Опечатка в таком ключе не даёт ошибки
 * компиляции — переключатель просто молча не работает.
 *
 * Именно так пять настроек оказались мёртвыми. Защита от этого —
 * тест согласованности реестра и состояния, который сверяет наборы ключей
 * и падает при расхождении.
 * ══════════════════════════════════════════════════════════════════════════
 */
@Singleton
class SettingsCommands @Inject constructor(
    private val prefs: Prefs,
    /**
     * Контекст приложения.
     *
     * Нужен смене языка: системный LocaleManager запрашивается через
     * него. Раньше класс обходился без контекста — подписи настроек
     * получают его параметром, — но смена языка вызывается изнутри,
     * и передавать его туда пришлось бы через всю цепочку.
     *
     * Именно контекст ПРИЛОЖЕНИЯ, а не активности: класс живёт
     * в графе Hilt дольше любого экрана, и ссылка на активность
     * стала бы утечкой.
     */
    @ApplicationContext private val appContext: Context
) {

    /**
     * ЯЗЫК ТОЛЬКО ЧТО ИЗМЕНЁН.
     *
     * Признак для интерфейса: активность нужно пересоздать.
     * setApplicationLocales меняет конфигурацию, но композиция Compose
     * читает строки один раз при первой отрисовке и запоминает —
     * без пересоздания интерфейс остаётся на прежнем языке.
     *
     * Сбрасывается сразу после обработки: иначе пересоздание
     * повторялось бы при каждом возвращении на экран.
     */
    private val _localeChanged = MutableStateFlow(false)
    val localeChanged: StateFlow<Boolean> = _localeChanged

    fun onLocaleChangeHandled() {
        _localeChanged.value = false
    }

    /**
     * Установка переключателя по ключу из реестра.
     *
     * Ветка `else` намеренно логирует, а не молчит: неизвестный ключ
     * означает расхождение реестра и этой таблицы, и такое должно
     * оставлять след, а не проходить незамеченным.
     */
    suspend fun setSwitch(key: String, value: Boolean) {
        /*
         * 2.9.14 (техдолг, этап 2): запись — по описанию (SwitchSetting), здесь
         * только побочные действия. Было: ветка на каждый из 34 переключателей.
         */
        val setting = SwitchSetting.of(key) ?: run {
            Logger.w(TAG, "Неизвестный ключ переключателя: $key")
            return
        }
        // 2.6.0: сначала сами значки (Android), потом настройка — разбор в SectionIcons
        if (setting == SwitchSetting.SECTION_ICONS) {
            com.ogneliss.dialer.widget.SectionIcons.apply(appContext, value)
        }
        // Режим для слабого зрения — не одно значение, а набор (VisionMode)
        if (setting == SwitchSetting.VISION_MODE) {
            val phone = appContext.resources.configuration
            prefs.setVisionMode(value, systemFont = phone.fontScale, systemDark = 
                phone.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES)
            return
        }
        prefs.set(setting, value)
        when (setting) {
            // 2.8.6: выключили — висящие уведомления о входящих снимаются сразу
            SwitchSetting.SMS_NOTIFICATIONS_OFF ->
                if (value) com.ogneliss.dialer.sms.MessageNotifications.cancelAllIncoming(appContext)
            SwitchSetting.FILE_LOGGING -> Logger.setFileLogging(value)
            else -> Unit
        }
    }

    /** Установка значения из списка вариантов. */
    suspend fun setChoice(key: String, value: String) {
        /*
         * 2.9.15 (техдолг, этап 2б): однотипные выборы — по описанию (Choices);
         * здесь остались особые: язык, свайпы, свои фоны и картинки, тема с акцентом.
         */
        Choices.of(key)?.let {
            it.set(prefs, appContext, value)
            return
        }
        when (key) {
            /*
             * Язык сохраняется И применяется.
             *
             * Раньше вызывался только LocaleManager: система язык меняла,
             * но наше состояние об этом не знало, и переключатель
             * оставался на «Как в системе».
             */
            "language" -> {
                prefs.setLanguage(value)
                /*
                 * Системный путь на Android 13+: там язык меняет
                 * LocaleManager, и он же пересоздаёт активность.
                 * Если система взяла это на себя, ручное пересоздание
                 * не нужно — оно только вызвало бы лишнее мигание.
                 */
                val handledBySystem = LocaleManager.applyViaSystem(appContext, value)
                /*
                 * Признак для интерфейса: нужно пересоздать активность.
                 *
                 * Без этого строки остаются на прежнем языке до следующего
                 * запуска: композиция читает ресурсы один раз и запоминает,
                 * а смена конфигурации сама по себе её не перестраивает.
                 */
                _localeChanged.value = !handledBySystem
            }
            "swipe_right" -> prefs.setSwipeRight(SwipeAction.from(value))
            "swipe_left" -> prefs.setSwipeLeft(SwipeAction.from(value))
            // 2.1.0: свайпы раздела «SMS» — свои
            "sms_swipe_right" -> prefs.setSmsSwipeRight(SwipeAction.from(value))
            "sms_swipe_left" -> prefs.setSmsSwipeLeft(SwipeAction.from(value))
            /*
             * Свой фон вызова (2.7.4): сюда доходит только «Обычный» — убрать
             * снимок и отметку. «Свой снимок» требует выбора файла и идёт
             * через setCallBackground (окно выбора фото открывает шторка).
             */
            "call_bg_incoming" ->
                if (value != CALL_BG_CUSTOM) removeCallBackground(CallBackgrounds.Kind.INCOMING)
            "call_bg_outgoing" ->
                if (value != CALL_BG_CUSTOM) removeCallBackground(CallBackgrounds.Kind.OUTGOING)
            // 2.8.0: картинки вместо фото — так же, как фон вызова
            "avatar_no_photo" ->
                if (value != CALL_BG_CUSTOM) removeCallBackground(CallBackgrounds.Kind.AVATAR_NO_PHOTO)
            "avatar_unknown" ->
                if (value != CALL_BG_CUSTOM) removeCallBackground(CallBackgrounds.Kind.AVATAR_UNKNOWN)
            /*
             * Цветовая тема и свой акцент (1.9.0) — одна настройка, как
             * в «Оформлении» почты: значение «ТЕМА» или «ТЕМА|#AARRGGBB»
             * ([themeChoice]). Выбор темы без акцента сбрасывает свой акцент —
             * у темы свой (pickPreset почты). Выбрали тему или акцент при
             * цветах из обоев — обои выключаются: иначе выбор не был бы
             * виден. Возврат к «Классике» без акцента обои не трогает.
             */
            "theme_preset" -> {
                val (preset, accent) = parseThemeChoice(value)
                prefs.setThemePreset(preset)
                prefs.setAccentColor(accent)
                if ((preset != ThemePreset.CLASSIC || accent != null) && prefs.flow(SwitchSetting.DYNAMIC_COLOR).first()) {
                    prefs.set(SwitchSetting.DYNAMIC_COLOR, false)
                }
            }
            else -> Logger.w(TAG, "Неизвестный ключ выбора: $key")
        }
    }

    /** «Обычный» фон вызова: файл удаляется, отметка — 0 (2.7.4). */
    private suspend fun removeCallBackground(kind: CallBackgrounds.Kind) {
        CallBackgrounds.delete(appContext, kind)
        when (kind) {
            CallBackgrounds.Kind.INCOMING -> prefs.setCallBgIncoming(0L)
            CallBackgrounds.Kind.OUTGOING -> prefs.setCallBgOutgoing(0L)
            CallBackgrounds.Kind.AVATAR_NO_PHOTO -> prefs.setAvatarNoPhoto(0L)
            CallBackgrounds.Kind.AVATAR_UNKNOWN -> prefs.setAvatarUnknown(0L)
        }
    }

    /**
     * «Свой снимок» (2.7.4): сохранить выбранный человеком снимок и записать
     * отметку. Не сохранился — ничего не меняется, прежний снимок (если был)
     * остаётся; ошибка только в журнале (CallBackgrounds.save).
     */
    suspend fun setCallBackground(key: String, uri: android.net.Uri) {
        val kind = when (key) {
            "call_bg_incoming" -> CallBackgrounds.Kind.INCOMING
            "call_bg_outgoing" -> CallBackgrounds.Kind.OUTGOING
            "avatar_no_photo" -> CallBackgrounds.Kind.AVATAR_NO_PHOTO
            "avatar_unknown" -> CallBackgrounds.Kind.AVATAR_UNKNOWN
            else -> {
                Logger.w(TAG, "Неизвестный ключ фона вызова: $key")
                return
            }
        }
        if (!CallBackgrounds.save(appContext, kind, uri)) return
        // Время — всегда новое, чтобы замена снимка перечитывалась и при том же значении
        val mark = System.currentTimeMillis().coerceAtLeast(1L)
        when (kind) {
            CallBackgrounds.Kind.INCOMING -> prefs.setCallBgIncoming(mark)
            CallBackgrounds.Kind.OUTGOING -> prefs.setCallBgOutgoing(mark)
            CallBackgrounds.Kind.AVATAR_NO_PHOTO -> prefs.setAvatarNoPhoto(mark)
            CallBackgrounds.Kind.AVATAR_UNKNOWN -> prefs.setAvatarUnknown(mark)
        }
    }

    /** Шрифт телефона (2.11.13, DeviceFonts.list): вариант и путь разом. */
    suspend fun setPhoneFont(path: String) = prefs.setUiFontFile(UiFont.PHONE, path)

    /** Свой файл шрифта (2.11.13): копия в папке приложения; не шрифт — ничего не меняется. */
    suspend fun importUiFont(uri: android.net.Uri) {
        val path = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.ogneliss.dialer.ui.theme.DeviceFonts.import(appContext, uri)
        } ?: return
        prefs.setUiFontFile(UiFont.FILE, path)
    }

    suspend fun setSimLabel(slotIndex: Int, label: String) =
        prefs.setSimLabel(slotIndex, label.trim())

    suspend fun setSimFill(slotIndex: Int, fill: SimFill) = prefs.setSimFill(slotIndex, fill)

    suspend fun resetAll() = prefs.resetAll()

    /** Размер шрифта (2.2.1): множитель 0,8…1,6. */
    suspend fun setFontScale(value: Float) = prefs.setFontScale(value)

    /** Размер текста SMS (2.8.5): 0,8…1,6, только текст сообщений в переписке. */
    suspend fun setSmsTextScale(value: Float) = prefs.setSmsTextScale(value)

    /** Высота клавиатуры набора (2.9.36): 0,8…1,4, без шагов — DialpadHeight. */
    suspend fun setDialpadHeight(value: Float) = prefs.setDialpadHeight(value)

    /** Размер имён и фото в списках (2.10.3): 0,8…1,6 — ListNameScale. */
    suspend fun setListNameScale(value: Float) = prefs.setListNameScale(value)
    suspend fun setListPhotoScale(value: Float) = prefs.setListPhotoScale(value)

    /** Размер портретов избранных (27.12.2026): 0,8…2,4, без шагов — FavouritePhotoScale. */
    suspend fun setFavouritePhotoScale(value: Float) = prefs.setFavouritePhotoScale(value)

    /**
     * Выбранное сейчас значение настройки с выбором — то, что сравнивает шторка.
     * 2.9.15: однотипные — по описанию (Choices), здесь — особые.
     */
    fun currentChoice(key: String, state: SettingsState): String {
        Choices.of(key)?.let { return it.currentName(state) }
        return when (key) {
            "language" -> state.language
            "swipe_right" -> state.swipeRight.key
            "swipe_left" -> state.swipeLeft.key
            "sms_swipe_right" -> state.smsSwipeRight.key
            "sms_swipe_left" -> state.smsSwipeLeft.key
            // 2.7.4: свой фон вызова — «Свой снимок» (CUSTOM), если отметка есть
            "call_bg_incoming" -> if (state.callBgIncoming > 0L) CALL_BG_CUSTOM else CALL_BG_DEFAULT
            "call_bg_outgoing" -> if (state.callBgOutgoing > 0L) CALL_BG_CUSTOM else CALL_BG_DEFAULT
            "avatar_no_photo" -> if (state.avatarNoPhoto > 0L) CALL_BG_CUSTOM else CALL_BG_DEFAULT
            "avatar_unknown" -> if (state.avatarUnknown > 0L) CALL_BG_CUSTOM else CALL_BG_DEFAULT
            "theme_preset" -> themeChoice(state.themePreset, state.accentColor)
            else -> ""
        }
    }

    /**
     * Подпись текущего значения для строки настройки.
     *
     * ── Почему не возвращаем ключ ──────────────────────────────────────────
     * Раньше для свайпов возвращался ключ хранения, и пользователь видел
     * «call» и «sms» вместо «Позвонить» и «Отправить SMS». Ключ существует
     * для базы и никогда не должен попадать на экран.
     *
     * 2.9.15: однотипные — по описанию (Choices), здесь — особые и «Авто» масштаба.
     */
    fun choiceLabel(context: Context, key: String, state: SettingsState): String {
        // «Авто» — с тем, что выбрано для этого экрана: видно, что оно делает
        if (key == Choices.UI_SCALE.key && state.uiScale == UiScale.AUTO) {
            return context.getString(R.string.ui_scale_auto_now, currentScalePercent(context, state))
        }
        // Своё время тихих часов — сам промежуток, а не «Своё время» (2.11.5)
        if (key == Choices.QUIET_HOURS.key) return quietHoursLabel(context, state.quietHours, state.quietCustom)
        Choices.of(key)?.let { return context.getString(it.currentLabelRes(state)) }
        return when (key) {
            // Подпись берётся по сохранённому значению, а не по состоянию
            // AppCompatDelegate: иначе она не обновляется вместе с настройкой
            "language" -> LocaleManager.options(context)
                .firstOrNull { it.tag == state.language }?.nativeName
                ?: context.getString(R.string.settings_language_system)
            "theme_preset" -> state.accentColor?.let { accent ->
                context.getString(themePresetLabelRes(state.themePreset)) + " · " + accentLabel(context, accent)
            } ?: context.getString(themePresetLabelRes(state.themePreset))
            "swipe_right" -> context.getString(swipeActionLabelRes(state.swipeRight))
            "swipe_left" -> context.getString(swipeActionLabelRes(state.swipeLeft))
            "sms_swipe_right" -> context.getString(swipeActionLabelRes(state.smsSwipeRight, forSms = true))
            "sms_swipe_left" -> context.getString(swipeActionLabelRes(state.smsSwipeLeft, forSms = true))
            "call_bg_incoming", "call_bg_outgoing" ->
                context.getString(callBgLabelRes(currentChoice(key, state)))
            "avatar_no_photo", "avatar_unknown" ->
                context.getString(avatarPictureLabelRes(key, currentChoice(key, state)))
            else -> ""
        }
    }

    /** Заголовок шторки выбора. 2.9.15: однотипные — по описанию (Choices). */
    fun choiceTitle(context: Context, key: String): String = context.getString(
        Choices.of(key)?.titleRes ?: when (key) {
            "language" -> R.string.settings_language
            "theme_preset" -> R.string.settings_theme_preset
            "swipe_right" -> R.string.settings_swipe_right
            "swipe_left" -> R.string.settings_swipe_left
            "sms_swipe_right" -> R.string.settings_sms_swipe_right
            "sms_swipe_left" -> R.string.settings_sms_swipe_left
            "call_bg_incoming" -> R.string.settings_call_bg_incoming
            "call_bg_outgoing" -> R.string.settings_call_bg_outgoing
            "avatar_no_photo" -> R.string.settings_avatar_no_photo
            "avatar_unknown" -> R.string.settings_avatar_unknown
            else -> R.string.nav_settings
        }
    )

    companion object {

        private const val TAG = "Settings"

        /** Подпись цветовой темы — для строки настройки и диалога (1.8.4). */
        fun themePresetLabelRes(preset: ThemePreset): Int = when (preset) {
            ThemePreset.MALACHITE -> R.string.theme_preset_malachite
            ThemePreset.CLASSIC -> R.string.theme_preset_classic
            ThemePreset.SKY -> R.string.theme_preset_sky
            ThemePreset.OCEAN -> R.string.theme_preset_ocean
            ThemePreset.FOREST -> R.string.theme_preset_forest
            ThemePreset.SUNSET -> R.string.theme_preset_sunset
            ThemePreset.GRAPHITE -> R.string.theme_preset_graphite
            ThemePreset.MIDNIGHT -> R.string.theme_preset_midnight
        }

        /** Значение настройки «Цветовая тема» (1.9.0): тема и, если задан, свой акцент. */
        fun themeChoice(preset: ThemePreset, accent: Int?): String =
            // Locale.ROOT: цифры латинские при любом языке телефона
            if (accent == null) preset.name else preset.name + "|#" + String.format(java.util.Locale.ROOT, "%08X", accent)

        /** Обратно: тема и свой акцент (null — акцент темы). Испорченное — «Классика». */
        fun parseThemeChoice(value: String): Pair<ThemePreset, Int?> {
            val preset = ThemePreset.from(value.substringBefore('|'))
            val accent = value.substringAfter('|', "").removePrefix("#")
                .takeIf { it.length == 8 }
                ?.toLongOrNull(16)?.toInt()
            return preset to accent
        }

        /** Названия двенадцати готовых акцентов — в порядке ThemePresetMath.ACCENTS. */
        val ACCENT_NAMES = intArrayOf(
            R.string.accent_blue, R.string.accent_sky, R.string.accent_teal, R.string.accent_green,
            R.string.accent_olive, R.string.accent_amber, R.string.accent_orange, R.string.accent_red,
            R.string.accent_raspberry, R.string.accent_purple, R.string.accent_indigo, R.string.accent_blue_grey
        )

        /** Подпись своего акцента: имя готового или «Свой, #RRGGBB». */
        fun accentLabel(context: Context, accent: Int): String {
            val i = com.ogneliss.dialer.ui.theme.ThemePresetMath.ACCENTS.indexOf(accent)
            return if (i >= 0) context.getString(ACCENT_NAMES[i])
            else context.getString(
                R.string.accent_custom_named,
                String.format(java.util.Locale.ROOT, "#%06X", accent and 0xFFFFFF)
            )
        }

        fun cornerSizeLabelRes(v: CornerSize): Int = when (v) {
            CornerSize.SMALL -> R.string.corner_size_small
            CornerSize.MEDIUM -> R.string.corner_size_medium
            CornerSize.LARGE -> R.string.corner_size_large
        }

        fun animationSpeedLabelRes(v: AnimationSpeed): Int = when (v) {
            AnimationSpeed.OFF -> R.string.animation_speed_off
            AnimationSpeed.FAST -> R.string.animation_speed_fast
            AnimationSpeed.NORMAL -> R.string.animation_speed_normal
            AnimationSpeed.SLOW -> R.string.animation_speed_slow
        }

        fun listDensityLabelRes(v: ListDensity): Int = when (v) {
            ListDensity.COMPACT -> R.string.list_density_compact
            ListDensity.NORMAL -> R.string.list_density_normal
            ListDensity.COMFORTABLE -> R.string.list_density_comfortable
        }

        fun uiFontLabelRes(v: UiFont): Int = when (v) {
            UiFont.SYSTEM -> R.string.ui_font_system
            UiFont.ROBOTO -> R.string.ui_font_roboto
            UiFont.SERIF -> R.string.ui_font_serif
            UiFont.CONDENSED -> R.string.ui_font_condensed
            UiFont.PHONE -> R.string.ui_font_phone
            UiFont.FILE -> R.string.ui_font_file
        }

        /**
         * Масштаб, с которым приложение рисуется сейчас, в процентах —
         * для подписи «Сейчас: N %» под выбором (как в настройках почты).
         */
        fun currentScalePercent(context: Context, state: SettingsState): Int {
            val config = context.resources.configuration
            val text = com.ogneliss.dialer.ui.theme.UiScaleMath.textScale(config.fontScale, state.fontScale)
            return Math.round(
                com.ogneliss.dialer.ui.theme.UiScaleMath.factor(state.uiScale, config.smallestScreenWidthDp, text) * 100
            )
        }

        /** Подпись варианта масштаба — для строки настройки и диалога. */
        /** Подпись «Карты для звонков и SMS» (2.9.1). */
        fun outgoingSimLabelRes(sim: OutgoingSim): Int = when (sim) {
            OutgoingSim.ASK -> R.string.outgoing_sim_ask
            OutgoingSim.SIM1 -> R.string.outgoing_sim_1
            OutgoingSim.SIM2 -> R.string.outgoing_sim_2
        }

        fun uiScaleLabelRes(scale: UiScale): Int = when (scale) {
            UiScale.AUTO -> R.string.ui_scale_auto
            UiScale.S85 -> R.string.ui_scale_85
            UiScale.S90 -> R.string.ui_scale_90
            UiScale.S95 -> R.string.ui_scale_95
            UiScale.S100 -> R.string.ui_scale_100
            UiScale.S110 -> R.string.ui_scale_110
        }

        /** Подпись варианта «При запуске открывать» (2.7.0). */
        fun startChoiceLabelRes(choice: StartChoice): Int = when (choice) {
            StartChoice.JOURNAL -> R.string.start_section_journal
            StartChoice.MESSAGES -> R.string.start_section_messages
            StartChoice.CONTACTS -> R.string.start_section_contacts
            StartChoice.LAST -> R.string.start_section_last
        }

        /** Подпись варианта фото на экране вызова — для строки настройки и диалога. */
        fun callPhotoStyleLabelRes(style: CallPhotoStyle): Int = when (style) {
            CallPhotoStyle.FULL_SCREEN -> R.string.call_photo_full_screen
            CallPhotoStyle.CIRCLE -> R.string.call_photo_circle
            CallPhotoStyle.SQUARE -> R.string.call_photo_square
            CallPhotoStyle.WIDTH -> R.string.call_photo_width
        }

        /** Подпись «Правила — для SIM» (2.9.8) — для строки настройки и окна выбора. */
        /** Подпись варианта «Текст SMS в уведомлениях» (2.9.12). */
        fun smsTextModeLabelRes(mode: com.ogneliss.dialer.sms.SmsTextMode): Int = when (mode) {
            com.ogneliss.dialer.sms.SmsTextMode.SHOW -> R.string.sms_text_show
            com.ogneliss.dialer.sms.SmsTextMode.UNTIL_EXPANDED -> R.string.sms_text_until_expanded
            com.ogneliss.dialer.sms.SmsTextMode.HIDE -> R.string.sms_text_hide
        }

        fun spamSimScopeLabelRes(scope: com.ogneliss.dialer.call.SpamSimScope): Int = when (scope) {
            com.ogneliss.dialer.call.SpamSimScope.ALL -> R.string.spam_sim_scope_all
            com.ogneliss.dialer.call.SpamSimScope.SIM1 -> R.string.spam_sim_scope_sim1
            com.ogneliss.dialer.call.SpamSimScope.SIM2 -> R.string.spam_sim_scope_sim2
            com.ogneliss.dialer.call.SpamSimScope.SEPARATE -> R.string.spam_sim_scope_separate
        }

        /** Подпись облика живого фона (2.9.5) — для строки настройки и окна выбора. */
        fun ambientStyleLabelRes(style: com.ogneliss.dialer.call.AmbientStyle): Int = when (style) {
            com.ogneliss.dialer.call.AmbientStyle.MALACHITE -> R.string.call_ambient_malachite
            com.ogneliss.dialer.call.AmbientStyle.THEME -> R.string.call_ambient_theme
            com.ogneliss.dialer.call.AmbientStyle.FLAME -> R.string.call_ambient_flame
            // 2.9.10: облики без картинок — та же анимация в других цветах (AmbientPalettes)
            com.ogneliss.dialer.call.AmbientStyle.ABSTRACT -> R.string.call_ambient_abstract
            com.ogneliss.dialer.call.AmbientStyle.SUNSET -> R.string.call_ambient_sunset
            com.ogneliss.dialer.call.AmbientStyle.NIGHT -> R.string.call_ambient_night
        }

        /** Значения выбора «Фон вызова» (2.7.4): обычный или свой снимок. */
        const val CALL_BG_DEFAULT = "DEFAULT"
        const val CALL_BG_CUSTOM = "CUSTOM"

        /** Подпись варианта «Фон вызова» — для строки настройки и шторки. */
        fun callBgLabelRes(value: String): Int =
            if (value == CALL_BG_CUSTOM) R.string.call_bg_custom else R.string.call_bg_default

        /** Подпись варианта картинки вместо фото (2.8.0): обычное — буквы или силуэт. */
        fun avatarPictureLabelRes(key: String, value: String): Int = when {
            value == CALL_BG_CUSTOM -> R.string.avatar_custom
            key == "avatar_unknown" -> R.string.avatar_default_silhouette
            else -> R.string.avatar_default_initials
        }

        /** Подпись «Где показывать картинки» (2.8.0). */
        fun avatarScopeLabelRes(scope: AvatarScope): Int = when (scope) {
            AvatarScope.EVERYWHERE -> R.string.avatar_scope_everywhere
            AvatarScope.CALL_SCREEN -> R.string.avatar_scope_call
            AvatarScope.LISTS -> R.string.avatar_scope_lists
        }

        /** Подпись размера портрета на экране вызова (1.5.7). */
        fun callPhotoSizeLabelRes(size: CallPhotoSize): Int = when (size) {
            CallPhotoSize.NORMAL -> R.string.call_photo_size_normal
            CallPhotoSize.LARGE -> R.string.call_photo_size_large
        }

        /** Подпись способа ответа на вызов (1.5.8). */
        fun answerModeLabelRes(mode: AnswerMode): Int = when (mode) {
            AnswerMode.TAP -> R.string.answer_mode_tap
            AnswerMode.SLIDE -> R.string.answer_mode_slide
            AnswerMode.SWIPE_VERTICAL -> R.string.answer_mode_swipe_vertical
        }

        /** Отмена отправки SMS (2.2.0). */
        fun undoSendLabelRes(v: UndoSend): Int = when (v) {
            UndoSend.OFF -> R.string.undo_send_off
            UndoSend.S3 -> R.string.undo_send_3
            UndoSend.S5 -> R.string.undo_send_5
            UndoSend.S10 -> R.string.undo_send_10
        }

        /** Автоудаление кодов (2.2.0). */
        fun otpCleanupLabelRes(v: OtpCleanup): Int = when (v) {
            OtpCleanup.OFF -> R.string.otp_cleanup_off
            OtpCleanup.H1 -> R.string.otp_cleanup_1h
            OtpCleanup.H24 -> R.string.otp_cleanup_24h
        }

        /** Подпись формы значков-виджетов (2.1.3). */
        fun widgetShapeLabelRes(shape: WidgetShape): Int = when (shape) {
            WidgetShape.AUTO -> R.string.widget_shape_auto
            WidgetShape.CIRCLE -> R.string.widget_shape_circle
            WidgetShape.ROUND_LARGE -> R.string.widget_shape_round_large
            WidgetShape.ROUND_MEDIUM -> R.string.widget_shape_round_medium
            WidgetShape.ROUND_SMALL -> R.string.widget_shape_round_small
            WidgetShape.SQUARE -> R.string.widget_shape_square
        }

        /** Подпись формата имени контакта (1.6.2). */
        fun contactNameFormatLabelRes(format: ContactNameFormat): Int = when (format) {
            ContactNameFormat.GIVEN_FIRST -> R.string.contact_name_given_first
            ContactNameFormat.FAMILY_FIRST -> R.string.contact_name_family_first
        }

        /** Подпись режима автодозвона (1.8.0). */
        fun autoRedialLabelRes(mode: AutoRedialMode): Int = when (mode) {
            AutoRedialMode.OFF -> R.string.auto_redial_off
            AutoRedialMode.OFFER -> R.string.auto_redial_offer
            AutoRedialMode.AUTO -> R.string.auto_redial_auto
        }

        /** Подпись числа и частоты попыток автодозвона (1.8.0). */
        fun redialPaceLabelRes(pace: RedialPace): Int = when (pace) {
            RedialPace.P3_10 -> R.string.redial_pace_3_10
            RedialPace.P5_10 -> R.string.redial_pace_5_10
            RedialPace.P5_30 -> R.string.redial_pace_5_30
            RedialPace.P10_60 -> R.string.redial_pace_10_60
        }

        /** Подпись тихих часов для незнакомых (1.8.0). */
        fun quietHoursLabelRes(hours: QuietHours): Int = when (hours) {
            QuietHours.OFF -> R.string.quiet_hours_off
            QuietHours.NIGHT_22_08 -> R.string.quiet_hours_22_08
            QuietHours.NIGHT_23_07 -> R.string.quiet_hours_23_07
            QuietHours.ALWAYS -> R.string.quiet_hours_always
            QuietHours.CUSTOM -> R.string.quiet_hours_custom
        }

        /**
         * Своё время тихих часов строкой (2.11.5): «С 21:30 до 06:45» — в формате часов
         * телефона, 12 или 24 часа, как время правила списка.
         */
        fun quietCustomLabel(context: Context, time: com.ogneliss.dialer.data.RuleTime): String {
            val is24Hour = android.text.format.DateFormat.is24HourFormat(context)
            return context.getString(
                R.string.quiet_hours_custom_value,
                com.ogneliss.dialer.ui.screens.formatRuleMinute(time.fromMinute, is24Hour),
                com.ogneliss.dialer.ui.screens.formatRuleMinute(time.toMinute, is24Hour)
            )
        }

        /** Подпись тихих часов у строки настройки: у своего времени — сам промежуток (2.11.5). */
        fun quietHoursLabel(context: Context, hours: QuietHours, custom: com.ogneliss.dialer.data.RuleTime): String =
            if (hours == QuietHours.CUSTOM) quietCustomLabel(context, custom)
            else context.getString(quietHoursLabelRes(hours))

        /** Подпись порядка списка контактов (1.6.2). */
        fun contactSortLabelRes(sort: ContactSort): Int = when (sort) {
            ContactSort.GIVEN -> R.string.contact_sort_given
            ContactSort.FAMILY -> R.string.contact_sort_family
        }
        /**
         * Единственное место сопоставления действия свайпа с подписью.
         * Публично, потому что то же соответствие нужно панели свайпа.
         */
        fun swipeActionLabelRes(action: SwipeAction, forSms: Boolean): Int =
            // В разделе «SMS» журнала нет: «Удалить» там удаляет переписку (2.1.0)
            if (forSms && action == SwipeAction.DELETE_FROM_LOG) R.string.action_delete_thread
            else swipeActionLabelRes(action)

        fun swipeActionLabelRes(action: SwipeAction): Int = when (action) {
            SwipeAction.NONE -> R.string.action_none
            SwipeAction.CALL -> R.string.action_call
            SwipeAction.CALL_SIM1 -> R.string.action_call_sim1
            SwipeAction.CALL_SIM2 -> R.string.action_call_sim2
            SwipeAction.SMS -> R.string.action_sms
            SwipeAction.WHATSAPP -> R.string.action_whatsapp
            SwipeAction.TELEGRAM -> R.string.action_telegram
            SwipeAction.VIBER -> R.string.action_viber
            SwipeAction.EMAIL -> R.string.action_email
            SwipeAction.DELETE_FROM_LOG -> R.string.action_delete_from_log
            SwipeAction.BLOCK_NUMBER -> R.string.action_block
            SwipeAction.VIEW_CONTACT -> R.string.action_view_contact
            SwipeAction.EDIT_BEFORE_CALL -> R.string.action_edit_before_call
            SwipeAction.COPY_NUMBER -> R.string.action_copy_number
            SwipeAction.SHARE_NUMBER -> R.string.action_share_number
            SwipeAction.REMIND_CALLBACK -> R.string.action_remind
            SwipeAction.ADD_NOTE -> R.string.action_add_note
        }

        /**
         * Ключи, которые обрабатывает setSwitch — выводятся из описаний
         * (2.9.14; был список из 34 строк, сверявшийся тестом с реестром).
         */
        val SWITCH_KEYS: Set<String> get() = SwitchSetting.KEYS

        /**
         * Ключи, которые обрабатывает setChoice (2.9.15): однотипные — из описаний
         * (Choices), особые — списком. «journal_style» снят из реестра в 1.5.3 (вид
         * журнала один) — его ветки убраны вместе с переходом на описания.
         */
        val CHOICE_KEYS: Set<String> get() = Choices.KEYS + setOf(
            "language", "theme_preset", "swipe_right", "swipe_left", "sms_swipe_right", "sms_swipe_left",
            "call_bg_incoming", "call_bg_outgoing", "avatar_no_photo", "avatar_unknown"
        )
    }
}
