package com.ogneliss.dialer.ui.vm

import android.app.Application
import android.content.Context
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.ui.SettingsState
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.util.AppPermissions

/**
 * НАСТРОЙКИ ДЛЯ ЭКРАНОВ (вынесено из DialerViewModel в 2.9.17, техдолг, этап 4).
 * Снимок, переключатели, ползунки, подписи и заголовки выборов, действия пунктов.
 * Сама таблица «ключ → запись» — SettingsCommands. Выбор с перестройкой журнала
 * (setChoice: группировка, сортировка) и его сброс — пока в DialerViewModel:
 * им нужен журнал (этап 4б).
 */
interface SettingsActions {
    val settingsState: StateFlow<SettingsState>
    fun setSwitch(key: String, value: Boolean): Job
    val localeChanged: StateFlow<Boolean>
    fun onLocaleChangeHandled()
    fun setFontScale(value: Float): Job
    fun setSmsTextScale(value: Float): Job
    fun setSlider(key: String, value: Float): Job
    fun setCallBackground(key: String, uri: android.net.Uri): Job
    fun setSimLabel(slotIndex: Int, label: String): Job
    /** Шрифт телефона и свой файл шрифта (2.11.13, DeviceFonts). */
    fun setPhoneFont(path: String): Job
    fun importUiFont(uri: android.net.Uri): Job
    /** Цвет карты (2.11.10, SimFill). */
    fun setSimFill(slotIndex: Int, fill: com.ogneliss.dialer.settings.SimFill): Job
    fun choiceValue(key: String): String
    fun choiceValueOf(key: String, settings: SettingsState): String
    fun choiceLabel(context: Context, key: String): String
    fun choiceTitle(context: Context, key: String): String
    fun handleSettingsAction(key: String)
    fun openSystemBlockList()
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class SettingsPart @Inject constructor(
    private val app: Application,
    settingsSource: com.ogneliss.dialer.settings.SettingsStateSource,
    private val settingsCommands: com.ogneliss.dialer.settings.SettingsCommands,
    private val systemBlock: SystemBlockRepository,
    /** Подпись свайпа с дополнительными действиями: «SMS, WhatsApp». */
    private val swipe: SwipeSettingsPart,
    ctx: VmContext
) : VmPart(ctx), SettingsActions {
    // ── Настройки для декларативных экранов ────────────────────────────────

    /**
     * Единый снимок всех настроек. Экран категории подписывается на него
     * и рисует переключатели по ключам из реестра.
     */
    /**
     * Снимок настроек.
     *
     * Сборка вынесена в SettingsStateSource: прежняя цепочка combine
     * передавала значения списком и разбирала их по индексу, из-за чего
     * перестановка любой строки молча меняла смысл соседних.
     */
    override val settingsState: StateFlow<SettingsState> = settingsSource.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsState())

    /*
     * ── РАБОТА С НАСТРОЙКАМИ ДЕЛЕГИРУЕТСЯ SettingsCommands ─────────────────
     *
     * Экраны обращаются сюда по строковым ключам из декларативного реестра,
     * а соответствие «ключ → сеттер» — механическая таблица на две сотни
     * строк, которой не место рядом с журналом вызовов и контактами.
     *
     * Здесь остаются только тонкие обёртки: они переводят вызов в корутину
     * и добавляют то, что известно лишь ViewModel — например, что смена
     * группировки требует перестроения списка.
     */

    override fun setSwitch(key: String, value: Boolean) = viewModelScope.launch {
        settingsCommands.setSwitch(key, value)
    }

    /** Язык изменён — активность нужно пересоздать, см. SettingsCommands. */
    override val localeChanged = settingsCommands.localeChanged

    override fun onLocaleChangeHandled() = settingsCommands.onLocaleChangeHandled()

    /** Размер шрифта (2.2.1): ползунок «Оформления». */
    override fun setFontScale(value: Float) = viewModelScope.launch { settingsCommands.setFontScale(value) }

    override fun setSmsTextScale(value: Float) = viewModelScope.launch { settingsCommands.setSmsTextScale(value) }

    /** Ползунок настроек по ключу (2.8.5): размер шрифта, текста SMS, высота клавиатуры (2.9.36), имён и фото в списках (2.10.3). */
    override fun setSlider(key: String, value: Float) = when (key) {
        "sms_text_scale" -> setSmsTextScale(value)
        com.ogneliss.dialer.settings.DialpadHeight.KEY ->
            viewModelScope.launch { settingsCommands.setDialpadHeight(value) }
        com.ogneliss.dialer.settings.ListNameScale.KEY ->
            viewModelScope.launch { settingsCommands.setListNameScale(value) }
        com.ogneliss.dialer.settings.ListPhotoScale.KEY ->
            viewModelScope.launch { settingsCommands.setListPhotoScale(value) }
        com.ogneliss.dialer.settings.FavouritePhotoScale.KEY ->
            viewModelScope.launch { settingsCommands.setFavouritePhotoScale(value) }
        else -> setFontScale(value)
    }

    /** «Свой снимок» для фона вызова (2.7.4): сохранить выбранное в окне выбора фото. */
    override fun setCallBackground(key: String, uri: android.net.Uri) = viewModelScope.launch {
        settingsCommands.setCallBackground(key, uri)
    }

    override fun setPhoneFont(path: String) = viewModelScope.launch { settingsCommands.setPhoneFont(path) }

    override fun importUiFont(uri: android.net.Uri) = viewModelScope.launch { settingsCommands.importUiFont(uri) }

    override fun setSimLabel(slotIndex: Int, label: String) = viewModelScope.launch {
        settingsCommands.setSimLabel(slotIndex, label)
    }

    override fun setSimFill(slotIndex: Int, fill: com.ogneliss.dialer.settings.SimFill) = viewModelScope.launch {
        settingsCommands.setSimFill(slotIndex, fill)
    }

    override fun choiceValue(key: String): String =
        settingsCommands.currentChoice(key, settingsState.value)

    /**
     * Значение варианта в данном снимке настроек — в том числе в исходном,
     * SettingsState(): по нему экран раздела видит, что изменено (1.5.8).
     */
    override fun choiceValueOf(key: String, settings: SettingsState): String =
        settingsCommands.currentChoice(key, settings)

    override fun choiceLabel(context: Context, key: String): String {
        // Свайп с несколькими действиями — все через запятую: «SMS, WhatsApp»
        val extra = when (key) {
            "swipe_right" -> swipe.swipeRightExtra.value
            "swipe_left" -> swipe.swipeLeftExtra.value
            "sms_swipe_right" -> swipe.smsSwipeRightExtra.value
            "sms_swipe_left" -> swipe.smsSwipeLeftExtra.value
            else -> emptyList()
        }
        val base = settingsCommands.choiceLabel(context, key, settingsState.value)
        if (extra.isEmpty()) return base
        val forSms = key.startsWith("sms_")
        return (listOf(base) + extra.map { context.getString(SettingsCommands.swipeActionLabelRes(it, forSms)) })
            .joinToString(", ")
    }

    override fun choiceTitle(context: Context, key: String): String =
        settingsCommands.choiceTitle(context, key)

    /**
     * Обработка действий с экранов настроек.
     * Ключи совпадают с SettingKind.Action и SettingKind.SystemLink в реестре.
     */
    override fun handleSettingsAction(key: String) {
        when {
            key.startsWith("system:") -> openSystemLink(key.removePrefix("system:"))
            key == "log_share" -> com.ogneliss.dialer.log.LogExporter.share(app)
            key == "log_clear" -> com.ogneliss.dialer.log.Logger.clear()
            key == "reset" -> viewModelScope.launch { settingsCommands.resetAll() }
            key == "blocked_numbers" -> openSystemBlockList()
            /*
             * Выбор приложения-определителя.
             *
             * Системный диалог показывает все установленные кандидаты
             * и предупреждает о последствиях. Молча забрать роль нельзя,
             * и это правильно: роль влияет на то, какое приложение
             * видит все входящие номера.
             */
            key == "battery" -> {
                /*
                 * Исключение из энергосбережения.
                 *
                 * Без него система усыпляет процесс, и наблюдатель
                 * за журналом не просыпается: пропущенный звонок
                 * не появится, пока человек сам не откроет приложение.
                 *
                 * 2.1.0: было — при выданном исключении сообщение «Уже
                 * разрешено» вместо перехода. Стало: «Уже разрешено»
                 * написано в самой строке (SettingsCategoryScreen), а нажатие
                 * всегда открывает системный экран — там его и отзывают.
                 */
                AppPermissions.requestIgnoreBatteryOptimizations(app)
            }
            // Экран входящего на прошивках (1.8.1): нужный экран телефона
            key == "incoming_screen" -> {
                com.ogneliss.dialer.util.IncomingCallAccess.dismissNotice(app)
                com.ogneliss.dialer.util.IncomingCallAccess.open(app)
            }
            key == "sim_labels" -> Unit   // диалог открывает экран настроек
            // Остальные действия обрабатывает навигация в RootScreen:
            // им нужен доступ к NavController, которого у ViewModel нет
            else -> Unit
        }
    }

    private fun openSystemLink(which: String) {
        val links = com.ogneliss.dialer.util.SystemLinks
        when (which) {
            "sim" -> links.simCards(app)
            "dnd" -> links.doNotDisturb(app)
            "sound" -> links.sound(app)
            "accessibility" -> links.accessibility(app)
            "notifications" -> links.appNotifications(app)
            "default_apps" -> links.defaultApps(app)
            "blocked_numbers" -> openSystemBlockList()
        }
    }

    override fun openSystemBlockList() = systemBlock.openSystemScreen()
}
