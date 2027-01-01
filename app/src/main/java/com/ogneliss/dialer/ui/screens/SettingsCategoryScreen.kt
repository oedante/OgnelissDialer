package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.dimmedIf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.ui.components.DialogConfirmButton
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.theme.Space

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ogneliss.dialer.ui.SettingsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.BuildConfig
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.*
import com.ogneliss.dialer.ui.settings.*
import com.ogneliss.dialer.util.AppPermissions
import com.ogneliss.dialer.util.InstallSource

/**
 * ЭКРАН ОДНОЙ КАТЕГОРИИ НАСТРОЕК.
 *
 * Не содержит собственной вёрстки под каждую настройку: берёт список
 * из реестра и рисует по типу элемента. Добавление настройки в реестр
 * автоматически добавляет её сюда.
 *
 * ── Обработка опасных настроек ─────────────────────────────────────────────
 * Настройки с dangerous = true при ВКЛЮЧЕНИИ показывают диалог
 * с конкретным объяснением последствий. Выключение подтверждения
 * не требует — возврат к безопасному состоянию не нуждается в защите.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsCategoryScreen(
    category: SettingsCategory,
    vm: DialerViewModel,
    onBack: () -> Unit,
    /*
     * Поля для коротких сообщений (snackbar) больше нет (2.1.0): выгрузки
     * из раздела заканчиваются молча — успех видно по файлу, неудача
     * уходит в журнал разработчика (правило автора 07.11.2026).
     */
    /** Стрелка «назад»: разбор у ScreenScaffold.showBack. */
    showBack: Boolean = true,
    /** Настройка, найденная поиском: показать её (1.5.8). */
    reveal: SettingReveal? = null,
    /** Просьба исполнена — снять её, чтобы не сработала при следующем входе. */
    onRevealConsumed: () -> Unit = {},
    /**
     * Ссылка «Ещё в „Расширенных настройках“» внизу раздела (2.8.6): открыть
     * «Расширенные» и показать первый дополнительный пункт этого раздела.
     * null — ссылки нет (сами «Расширенные», галерея снимков).
     */
    onOpenAdvanced: ((entryId: String) -> Unit)? = null,
    /**
     * «Расширенные» одного раздела (2.11.14): из раздела — только его пункты (не больше
     * восьми). Было: общая страница на полсотни пунктов, прокрученная к первому.
     * null — все: с главной настроек и из поиска.
     */
    advancedOf: SettingsCategory? = null,
    onAction: (String) -> Unit
) {
    val ctx = LocalContext.current
    val fromGooglePlay = remember { InstallSource.isGooglePlay(ctx) }
    // Без Google Play «Оценить» не показывается (2.1.0): разбор у SettingsRegistry.shown
    val allEntries = remember(category, advancedOf) {
        val own = advancedOf?.let(SettingsRegistry::advancedOf) ?: SettingsRegistry.byCategory(category)
        SettingsRegistry.shown(own, fromGooglePlay, canPin = com.ogneliss.dialer.widget.SectionWidgets.pinSupported(ctx))
    }

    /*
     * «Работа в фоне» уже разрешена (2.1.0) — так и написано в строке.
     * Было: нажатие отвечало сообщением «Уже разрешено». Состояние
     * перечитывается при возвращении: разрешение выдают в системном окне.
     */
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val hasBattery = remember(allEntries) { allEntries.any { it.id == "battery" } }
    var batteryAllowed by remember { mutableStateOf(hasBattery && AppPermissions.isIgnoringBatteryOptimizations(ctx)) }
    /*
     * «Кнопка вызова поверх приложений» (2.9.36) включена только вместе с разрешением
     * «Поверх других приложений»: без него кнопки нет, и пункт так и показан —
     * выключенным. Включение ведёт в системное окно разрешения; вернулись —
     * перечитываем, как «Работу в фоне».
     */
    val hasBubble = remember(allEntries) { allEntries.any { it.id == SwitchSetting.CALL_BUBBLE.key } }
    var overlayAllowed by remember { mutableStateOf(hasBubble && AppPermissions.canDrawOverlays(ctx)) }
    DisposableEffect(lifecycle, hasBattery, hasBubble) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (hasBattery) batteryAllowed = AppPermissions.isIgnoringBatteryOptimizations(ctx)
                if (hasBubble) overlayAllowed = AppPermissions.canDrawOverlays(ctx)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Диалог подтверждения опасной настройки: null — закрыт
    // Сохраняются (2.11.14): поворот экрана закрывал открытое окно
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    var openChoice by rememberSaveable { mutableStateOf<String?>(null) }
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    var editingSimLabels by rememberSaveable { mutableStateOf(false) }

    val state by vm.settingsState.collectAsStateWithLifecycle()
    // 2.9.12: пункты, зависящие от другой настройки («Правила для SIM 2»), — SettingsRegistry.visibleFor
    val dialerState by vm.state.collectAsStateWithLifecycle()
    val simCount = dialerState.sims.size
    val simRules by vm.simRules.collectAsStateWithLifecycle()
    val entries = allEntries.filter { SettingsRegistry.visibleFor(it, state, simCount, simRules.isNotEmpty()) }
    val pendingDangerous = pendingId?.let(SettingsRegistry::byId)

    /*
     * ОТМЕТКИ И «ВЕРНУТЬ КАК БЫЛО» (1.5.8, обзор, У7).
     *
     * Изменённое отмечено точкой (ChangedDot): «изменено» — значит,
     * отличается от SettingsState() — тех же значений, что Prefs отдаёт,
     * пока ничего не выбрано (их совпадение держит DefaultsTest).
     * Внизу раздела — «Вернуть как было»: изменённые пункты этого раздела
     * получают исходные значения; другие разделы, заметки и списки
     * не трогаются. Язык не отмечается и не сбрасывается: это не вкус
     * оформления, а выбор человека, и сбросить его заодно с темой — обидно.
     *
     * Все пункты — на виду (1.8.0, автор: «в настройках не надо прятать
     * пункты, их у нас не так много»). Свёрнутая группа «Дополнительно»
     * (1.5.8–1.7.0) убрана: в самом длинном разделе одиннадцать строк,
     * а спрятанный пункт приходилось искать поиском.
     *
     * 2.8.6 — снова два уровня, но иначе (автор: «в основных категориях
     * оставить важные и основные настройки… а всё дополнительное убрать
     * в „Расширенные настройки“»). Не свёрнутая группа внутри раздела,
     * а свой экран «Расширенные настройки» с разделами; внизу раздела —
     * ссылка с названиями того, что ушло туда, поиск находит всё.
     *
     * Найдено поиском — или кнопкой в «Вопросах и ответах» (1.6.0):
     * раздел прокручивается к пункту и на секунду подсвечивает его.
     */
    val entryRequesters = remember(entries) { entries.associate { it.id to BringIntoViewRequester() } }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    val highlight = remember { Animatable(0f) }
    val highlightScope = rememberCoroutineScope()
    LaunchedEffect(reveal) {
        if (reveal == null) return@LaunchedEffect
        val id = reveal.entryId
        // Кадр — чтобы строки легли на место
        withFrameNanos { }
        entryRequesters[id]?.bringIntoView()
        // Подсветка — своей корутиной: снятая просьба перезапускает этот
        // эффект, и гаснуть на полпути подсветке незачем
        onRevealConsumed()
        highlightScope.launch {
            highlightedId = id
            highlight.snapTo(1f)
            kotlinx.coroutines.delay(REVEAL_HOLD_MS)
            highlight.animateTo(0f, com.ogneliss.dialer.ui.components.Motion.light())
            highlightedId = null
        }
    }
    val highlightColor = MaterialTheme.colorScheme.primary
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val defaults = remember { SettingsState() }
    // Дополнительные действия свайпа: исходно их нет — есть, значит, изменено
    val rightExtra by vm.swipeRightExtra.collectAsStateWithLifecycle()
    val leftExtra by vm.swipeLeftExtra.collectAsStateWithLifecycle()
    val smsRightExtra by vm.smsSwipeRightExtra.collectAsStateWithLifecycle()
    val smsLeftExtra by vm.smsSwipeLeftExtra.collectAsStateWithLifecycle()
    val partChanged: (SettingEntry) -> Boolean = { entry ->
        when (val k = entry.kind) {
            is SettingKind.Switch -> state.switchValue(k.key) != defaults.switchValue(k.key)
            is SettingKind.Slider -> sliderValue(k.key, state) != sliderValue(k.key, defaults)
            is SettingKind.Choice -> k.key !in NOT_RESETTABLE && (
                vm.choiceValueOf(k.key, state) != vm.choiceValueOf(k.key, defaults) ||
                    (k.key == "swipe_right" && rightExtra.isNotEmpty()) ||
                    (k.key == "swipe_left" && leftExtra.isNotEmpty()) ||
                    (k.key == "sms_swipe_right" && smsRightExtra.isNotEmpty()) ||
                    (k.key == "sms_swipe_left" && smsLeftExtra.isNotEmpty())
                )
            else -> false
        }
    }
    // Сводный пункт (2.12.0) изменён, если изменена хоть одна его часть
    val isChanged: (SettingEntry) -> Boolean = { entry -> SettingsRegistry.partsOf(entry).any(partChanged) }
    val changedEntries = entries.filter(isChanged)
    // «Расширенные» одного раздела — с его именем: «Вызовы: расширенные» (2.11.14)
    val screenTitle = advancedOf?.let {
        stringResource(R.string.settings_advanced_of, stringResource(SettingsRegistry.advancedTitleRes(it)))
    } ?: stringResource(category.titleRes)

    /*
     * Пункты раздела подгруппами — одна вёрстка для пунктов на виду
     * и для «Дополнительно».
     *
     * ПОДГРУППЫ ВНУТРИ РАЗДЕЛА.
     *
     * Раньше весь раздел шёл одной группой. Когда пунктов стало
     * семь-восемь о разных функциях, настройки одной функции
     * терялись среди соседей. Теперь список режется на части
     * по полю groupRes — подряд идущие пункты с одинаковой
     * подгруппой идут вместе, под общим заголовком.
     *
     * Пункты без подгруппы идут без заголовка — как раньше.
     */
    /*
     * 2.8.6: в «Расширенных настройках» заголовок группы — раздел пункта
     * («Оформление», «Вызовы»…), а не его подгруппа: SettingsRegistry.groupKey.
     */
    val renderEntries: @Composable (List<SettingEntry>) -> Unit = { list ->
        val chunks = buildList<Pair<Int?, List<SettingEntry>>> {
            list.forEach { entry ->
                val key = SettingsRegistry.groupKey(category, entry, advancedOf)
                val last = lastOrNull()
                if (last != null && last.first == key) {
                    this[lastIndex] = last.first to (last.second + entry)
                } else {
                    add(key to listOf(entry))
                }
            }
        }

        chunks.forEach { (groupRes, chunkEntries) ->
            // Зазор между подгруппами — только отступ над заголовком
            // в SettingsGroup (12 dp). Был ещё и этот, 16 dp: вместе 36 —
            // группы разъезжались, и раздел занимал полтора экрана
            SettingsGroup(title = groupRes?.let { stringResource(it) }) {
            chunkEntries.forEachIndexed { entryIndex, entry ->
                val title = stringResource(entry.titleRes)
                /*
                 * У пункта «Версия» подпись с подстановкой.
                 *
                 * Номер версии живёт в BuildConfig, а реестр настроек —
                 * это список без кода: подставить значение он не может,
                 * поэтому единственное исключение сделано здесь.
                 */
                val summary = when {
                    // Только номер (2.9.29, этап 7, А16): заголовок строки уже «Версия»,
                    // было «Версия · Версия 2.9.27 (122)»
                    entry.id == "version" -> "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                    // Выдано — «Уже разрешено» вместо пояснения (2.1.0, разбор выше)
                    entry.id == "battery" && batteryAllowed ->
                        stringResource(R.string.settings_battery_already)
                    // 2.8.6: уведомления SMS отключены — так и написано, красной строкой
                    entry.id == "sms_notifications_off" && state[SwitchSetting.SMS_NOTIFICATIONS_OFF] ->
                        stringResource(R.string.settings_sms_notifications_off_on)
                    // Прошивка может не пропустить плашку (2.2.2) — что разрешить в телефоне
                    entry.id == "incoming_banner" &&
                        com.ogneliss.dialer.util.IncomingCallAccess.restrictiveShell ->
                        stringResource(R.string.settings_incoming_banner_text_shell)
                    // Текущее значение вместо пояснения (2.11.14): SettingValues.kt
                    else -> com.ogneliss.dialer.ui.settings.settingValue(entry.id, vm, state)
                        ?: entry.summaryRes?.let { stringResource(it) }
                }

                // Значок строки — как в настройках почты (2.2.2, SettingIcons.kt)
                val rowIcon = com.ogneliss.dialer.ui.settings.settingIcon(entry.id)
                // Строка-цель поиска: к ней прокручивают и её подсвечивают
                val lit = entry.id == highlightedId
                val enabled = SettingsRegistry.enabledFor(entry, state)
                Box(
                    Modifier
                        .bringIntoViewRequester(entryRequesters.getValue(entry.id))
                        .drawBehind {
                            if (lit) drawRect(highlightColor.copy(alpha = REVEAL_HIGHLIGHT_ALPHA * highlight.value))
                        }
                ) {
                when (val kind = entry.kind) {
                    is SettingKind.Switch -> {
                        val needsOverlay = kind.setting == SwitchSetting.CALL_BUBBLE
                        val checked = state.switchValue(kind.key) && (!needsOverlay || overlayAllowed)
                        SettingsSwitchRow(
                            title = title,
                            summary = summary,
                            checked = checked,
                            dangerous = entry.dangerous,
                            changed = isChanged(entry),
                            icon = rowIcon,
                            enabled = enabled
                        ) { newValue ->
                            // Подтверждение только при включении опасной настройки
                            if (newValue && entry.dangerous) pendingId = entry.id
                            else {
                                vm.setSwitch(kind.key, newValue)
                                if (newValue && needsOverlay && !overlayAllowed) AppPermissions.requestOverlay(ctx)
                            }
                        }
                    }

                    // Размер шрифта (2.2.1) — ползунком на месте, как в настройках почты
                    is SettingKind.Slider -> {
                        val free = freeSlider(kind.key)
                        FontScaleRow(
                            icon = rowIcon,
                            title = title,
                            value = sliderValue(kind.key, state),
                            changed = isChanged(entry),
                            range = free?.range ?: (com.ogneliss.dialer.settings.FontScale.MIN..com.ogneliss.dialer.settings.FontScale.MAX),
                            steps = if (free != null) 0 else com.ogneliss.dialer.settings.FontScale.STEPS,
                            clamp = free?.clamp ?: com.ogneliss.dialer.settings.FontScale::clamp,
                            enabled = enabled,
                            onChange = { vm.setSlider(kind.key, it) }
                        )
                    }

                    // Масштаб (2.2.1) — вариантами в ряд на месте, как в настройках почты
                    is SettingKind.Choice -> if (kind.key == "ui_scale") UiScaleRow(
                        icon = rowIcon,
                        title = title,
                        current = state.uiScale,
                        nowPercent = com.ogneliss.dialer.settings.SettingsCommands.currentScalePercent(ctx, state),
                        changed = isChanged(entry),
                        onSelect = { vm.setChoice("ui_scale", it.name) }
                    ) else SettingsChoiceRow(
                        title = title,
                        // Красят обои — тема «Классика» в подписи обманывала (2.11.14)
                        currentValue = if (kind.key == "theme_preset" && SettingsRegistry.systemColors(state)) {
                            stringResource(R.string.settings_theme_from_system)
                        } else {
                            vm.choiceLabel(ctx, kind.key)
                        },
                        changed = isChanged(entry),
                        icon = rowIcon,
                        enabled = enabled,
                        onClick = { openChoice = kind.key }
                    )

                    // Сводный пункт (2.12.0): что выбрано — под названием, выбор — в шторке
                    is SettingKind.Group -> SettingsChoiceRow(
                        title = title,
                        currentValue = com.ogneliss.dialer.ui.settings.groupValue(
                            kind, state, text = ctx::getString, label = { vm.choiceLabel(ctx, it) }
                        ),
                        changed = isChanged(entry),
                        icon = rowIcon,
                        enabled = enabled,
                        onClick = { openGroup = entry.id }
                    )

                    is SettingKind.Action -> SettingsActionRow(
                        title = title,
                        summary = summary,
                        dangerous = entry.dangerous,
                        icon = rowIcon,
                        opensScreen = kind.key in SettingsRegistry.OPENS_SCREEN,
                        /*
                         * «Версия» не из Google Play — только сведения (2.9.38, Б22).
                         * Вела на второй экран «О приложении» с другим списком тех же
                         * документов; тот экран убран, а номер версии и так в подписи.
                         */
                        onClick = if (kind.key == "version" && !fromGooglePlay) null else {
                            {
                                when {
                                    entry.dangerous -> pendingId = entry.id
                                    kind.key == "sim_labels" -> editingSimLabels = true
                                    else -> onAction(kind.key)
                                }
                            }
                        }
                    )

                    is SettingKind.SystemLink -> SettingsActionRow(
                        icon = rowIcon,
                        title = title,
                        summary = summary ?: stringResource(R.string.settings_system_settings),
                        onClick = { onAction("system:${kind.key}") }
                    )
                }
                } // Box — цель поиска
                if (entryIndex < chunkEntries.lastIndex) {
                    // От начала текста, как в списках (1.5.3)
                    RowDivider(Modifier.padding(start = Space.l))
                }
            }
            }
        }
    }

    ScreenScaffold(
        // Как настройки Ogneliss Mail: серо-голубая страница, группы — карточками (1.5.6)
        tone = com.ogneliss.dialer.ui.theme.PageTone.TINTED,
        title = screenTitle,
        onBack = onBack,
        showBack = showBack,
        /*
         * Панель закреплена.
         *
         * Разделы настроек похожи друг на друга: десяток переключателей
         * с подписями. Заголовок — единственное, что отличает «Вызовы»
         * от «Защиты от спама», и когда он уезжал при прокрутке,
         * человек терял понимание, где находится.
         *
         * В длинных текстах (документы, лицензии) прокручивающаяся
         * панель уместна и осталась.
         */
        pinnedTopBar = true
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(Space.s))

            /*
             * «О ПРИЛОЖЕНИИ» — ОДИН СПИСОК (2.9.38, обзор окон Б22).
             *
             * Было два: этот раздел (документы на сайте) и отдельный экран
             * «О приложении» с теми же документами в другом порядке, со встроенным
             * текстом, — туда попадали, когда браузер не открылся. Человек видел
             * два разных «О приложении». Стало: один раздел; без браузера документ
             * открывается встроенным текстом сразу (SettingsCategoryHost), а главное,
             * что было на том экране, — «нет доступа в интернет» — здесь, сверху.
             */
            if (category == SettingsCategory.ABOUT) {
                OgnelissPanel(color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(com.ogneliss.dialer.ui.theme.OgnelissIcons.WifiOff, contentDescription = null)
                        Spacer(Modifier.width(Space.m))
                        Text(
                            stringResource(R.string.about_no_internet),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            renderEntries(entries)

            /*
             * «ЕЩЁ В „РАСШИРЕННЫХ НАСТРОЙКАХ“» (2.8.6). Дополнительные пункты
             * ушли из раздела, но человек ищет их здесь, где они лежали годами.
             * Строка внизу называет их (до четырёх) и ведёт прямо к ним.
             */
            val advanced = remember(category) { SettingsRegistry.advancedOf(category) }
            if (onOpenAdvanced != null && advanced.isNotEmpty()) {
                val names = advanced.take(ADVANCED_NAMES_SHOWN).map { stringResource(it.titleRes) }
                val more = if (advanced.size > ADVANCED_NAMES_SHOWN) " · …" else ""
                SettingsGroup(title = null) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_advanced_more),
                        summary = names.joinToString(" · ") + more,
                        icon = SettingsCategory.ADVANCED.icon,
                        opensScreen = true,
                        onClick = { onOpenAdvanced(advanced.first().id) }
                    )
                }
            }

            if (changedEntries.isNotEmpty()) {
                SettingsGroup(title = null) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_reset_section),
                        summary = stringResource(R.string.settings_reset_section_text, changedEntries.size),
                        icon = com.ogneliss.dialer.ui.theme.OgnelissIcons.Restore,
                        onClick = { confirmReset = true }
                    )
                }
            }
            Spacer(Modifier.height(Space.xxl))
        }
    }

    // ── Подтверждение опасной настройки ────────────────────────────────────
    pendingDangerous?.let { entry ->
        DangerousSettingDialog(
            // Вопрос и глагол — о самом действии (2.11.14). Было: «Вы уверены?» и «Включить»
            // у всех, в том числе у сброса настроек
            title = stringResource(dangerTitleRes(entry.id)),
            explanation = stringResource(dangerExplanationRes(entry.id)),
            confirmText = stringResource(dangerActionRes(entry.id)),
            destructive = entry.id == "reset",
            onConfirm = {
                when (val k = entry.kind) {
                    is SettingKind.Switch -> vm.setSwitch(k.key, true)
                    is SettingKind.Action -> onAction(k.key)
                    else -> Unit
                }
            },
            onDismiss = { pendingId = null }
        )
    }

    // ── «Вернуть как было» — только изменённые пункты этого раздела ────────
    if (confirmReset) {
        OgnelissDialog(
            onDismissRequest = { confirmReset = false },
            title = stringResource(R.string.settings_reset_section),
            content = {
                Text(
                    stringResource(
                        R.string.settings_reset_section_confirm,
                        screenTitle,
                        changedEntries.size
                    )
                )
            },
            confirmButton = {
                DialogConfirmButton(stringResource(R.string.settings_reset_section_action), onClick = {
                    changedEntries.flatMap(SettingsRegistry::partsOf).filter(partChanged).forEach { entry ->
                        when (val k = entry.kind) {
                            is SettingKind.Switch -> vm.setSwitch(k.key, defaults.switchValue(k.key))
                            is SettingKind.Slider -> vm.setSlider(k.key, sliderValue(k.key, defaults))
                            // Вместе с дополнительными действиями свайпа
                            is SettingKind.Choice -> vm.resetChoice(k.key)
                            else -> Unit
                        }
                    }
                    confirmReset = false
                })
            },
            dismissButton = {
                DialogTextButton(stringResource(R.string.nav_cancel), onClick = { confirmReset = false })
            }
        )
    }

    if (editingSimLabels) {
        val uiState by vm.state.collectAsStateWithLifecycle()
        SimLabelsDialog(
            sims = uiState.sims,
            currentLabels = state.simLabels,
            onSave = { slot, label -> vm.setSimLabel(slot, label) },
            onDismiss = { editingSimLabels = false },
            // 2.11.10: и цвет карты (SimFill)
            currentFills = state.simFills,
            onSaveFill = { slot, fill -> vm.setSimFill(slot, fill) }
        )
    }

    // ── Диалог выбора значения ─────────────────────────────────────────────
    openChoice?.let { key ->
        SettingsChoiceDialog(
            settingKey = key,
            vm = vm,
            onDismiss = { openChoice = null }
        )
    }
    openGroup?.let(SettingsRegistry::byId)?.let { entry ->
        SettingsGroupSheet(entry = entry, vm = vm, onDismiss = { openGroup = null })
    }
}

/**
 * Текст предупреждения для конкретной опасной настройки.
 * Общее «вы уверены?» бесполезно — пользователь должен понять,
 * что именно сломается.
 */
private fun dangerExplanationRes(entryId: String): Int = when (entryId) {
    "block_unknown" -> R.string.confirm_block_unknown
    "block_other_regions" -> R.string.confirm_block_other_regions
    "reset" -> R.string.confirm_reset
    "sms_notifications_off" -> R.string.confirm_sms_notifications_off
    // «Внешние справочники» — без этого окна с 2.1.0: вопрос задаёт сам экран (SettingsRegistry)
    else -> R.string.confirm_title
}

/** Вопрос окна — о самом действии. */
private fun dangerTitleRes(entryId: String): Int = when (entryId) {
    "block_unknown" -> R.string.confirm_block_unknown_title
    "block_other_regions" -> R.string.confirm_block_other_regions_title
    "reset" -> R.string.confirm_reset_title
    "sms_notifications_off" -> R.string.confirm_sms_notifications_off_title
    else -> R.string.confirm_title
}

/** Кнопка окна — глагол действия, а не «Включить» на всё. */
private fun dangerActionRes(entryId: String): Int = when (entryId) {
    "block_unknown", "block_other_regions" -> R.string.confirm_block_action
    "reset" -> R.string.confirm_reset_action
    "sms_notifications_off" -> R.string.confirm_turn_off
    else -> R.string.confirm_enable
}

/** Сколько названий дополнительных пунктов показать в ссылке на «Расширенные» (2.8.6). */
private const val ADVANCED_NAMES_SHOWN = 4

/** Варианты, которые «Вернуть как было» не трогает: разбор у отметок «изменено» в начале экрана. */
private val NOT_RESETTABLE = setOf("language")

/**
 * ПОКАЗАТЬ НАЙДЕННОЕ ПОИСКОМ (1.5.8).
 *
 * Поиск по настройкам открывает раздел найденной. С «Дополнительно»
 * этого стало мало: редкий пункт лежит в свёрнутой группе внизу, и поиск
 * приводил туда, где найденного не видно. Просьба говорит разделу, что
 * показать: он раскрывает группу и прокручивает к ней.
 *
 * Класс, а не строка: каждая просьба — новый объект (сравнение по
 * ссылке), и та же настройка, найденная второй раз, — снова просьба,
 * даже если группу успели свернуть.
 */
@Stable
class SettingReveal(val entryId: String)


/**
 * Подсветка найденного пункта (1.6.0): держится чуть больше полсекунды
 * и гаснет за девятьсот миллисекунд — хватает, чтобы глаз нашёл строку,
 * и не мешает сразу ею пользоваться. Цвет — primary, 16 %: заметно
 * на белой карточке и на тёмной, текст читается.
 */
private const val REVEAL_HOLD_MS = 600L
private const val REVEAL_HIGHLIGHT_ALPHA = 0.16f

/**
 * РАЗМЕР ШРИФТА — ПОЛЗУНКОМ (2.2.1), как «Размер шрифта · 100 %» в настройках
 * Ogneliss Mail: 80…160 % с шагом 10 %, значение — в заголовке. Меняется
 * сразу, пока палец ведёт: видно, каким станет текст вокруг.
 */
@Composable
private fun FontScaleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    title: String,
    value: Float,
    changed: Boolean,
    range: ClosedFloatingPointRange<Float> = com.ogneliss.dialer.settings.FontScale.MIN..com.ogneliss.dialer.settings.FontScale.MAX,
    steps: Int = com.ogneliss.dialer.settings.FontScale.STEPS,
    clamp: (Float) -> Float = com.ogneliss.dialer.settings.FontScale::clamp,
    /** Действует ли сейчас: фото в списках выключены — их размер погашен (2.11.14). */
    enabled: Boolean = true,
    onChange: (Float) -> Unit
) {
    /*
     * Без шагов (высота клавиатуры, 2.9.36) значение меняется на каждом кадре
     * перетаскивания: записывать его каждый раз — десятки записей настроек
     * и перерисовок всего приложения в секунду. Пока тянут — значение здесь,
     * записывается, когда отпустили; новое из настроек сменяет его.
     */
    var dragged by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(value) { dragged = null }
    val shown = dragged ?: value
    val percent = Math.round(shown * 100)
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)
    ) {
        Row(
            Modifier.dimmedIf(!enabled),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                com.ogneliss.dialer.ui.components.SettingLeadingIcon(icon)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(start = Space.l))
            }
            Text(
                stringResource(R.string.settings_value_percent, title, percent),
                style = MaterialTheme.typography.bodyLarge
            )
            if (changed) com.ogneliss.dialer.ui.components.ChangedDot()
        }
        androidx.compose.material3.Slider(
            value = shown,
            onValueChange = { if (steps > 0) onChange(clamp(it)) else dragged = clamp(it) },
            onValueChangeFinished = { if (steps == 0) dragged?.let(onChange) },
            valueRange = range,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

/**
 * МАСШТАБ ИНТЕРФЕЙСА — ВАРИАНТАМИ В РЯД (2.2.1), как в настройках Ogneliss
 * Mail: «Авто · 85 % · 90 % · 95 % · 100 % · 110 %», под ними — что делает
 * «Авто» и с каким масштабом приложение рисуется сейчас. Без окна выбора:
 * нажал — и сразу видно на этом же экране.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun UiScaleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    title: String,
    current: com.ogneliss.dialer.settings.UiScale,
    nowPercent: Int,
    changed: Boolean,
    onSelect: (com.ogneliss.dialer.settings.UiScale) -> Unit
) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                com.ogneliss.dialer.ui.components.SettingLeadingIcon(icon)
                androidx.compose.foundation.layout.Spacer(Modifier.padding(start = Space.l))
            }
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (changed) com.ogneliss.dialer.ui.components.ChangedDot()
        }
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s),
            modifier = Modifier.padding(top = Space.xs)
        ) {
            com.ogneliss.dialer.settings.UiScale.entries.forEach { option ->
                androidx.compose.material3.FilterChip(
                    selected = option == current,
                    onClick = { onSelect(option) },
                    label = { Text(stringResource(com.ogneliss.dialer.settings.SettingsCommands.uiScaleLabelRes(option))) }
                )
            }
        }
        Text(
            stringResource(R.string.settings_ui_scale_text, nowPercent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.xs)
        )
    }
}

/** Ползунок без шагов: свои пределы вместо общих 0,8…1,6. */
@androidx.compose.runtime.Immutable
private class FreeSlider(val range: ClosedFloatingPointRange<Float>, val clamp: (Float) -> Float)

/** Без шагов (форум: «лучше бесступенчато»): высота клавиатуры (2.9.36), фото избранных; null — с шагом 0,1. */
private fun freeSlider(key: String): FreeSlider? = when (key) {
    com.ogneliss.dialer.settings.DialpadHeight.KEY -> com.ogneliss.dialer.settings.DialpadHeight.run { FreeSlider(MIN..MAX, ::clamp) }
    com.ogneliss.dialer.settings.FavouritePhotoScale.KEY ->
        com.ogneliss.dialer.settings.FavouritePhotoScale.run { FreeSlider(MIN..MAX, ::clamp) }
    else -> null
}

/** Значение ползунка по ключу (2.8.5): размер шрифта, текста SMS, высота клавиатуры, имён и фото в списках. */
private fun sliderValue(key: String, state: com.ogneliss.dialer.ui.SettingsState): Float = when (key) {
    "sms_text_scale" -> state.smsTextScale
    com.ogneliss.dialer.settings.DialpadHeight.KEY -> state.dialpadHeight
    com.ogneliss.dialer.settings.ListNameScale.KEY -> state.listNameScale
    com.ogneliss.dialer.settings.ListPhotoScale.KEY -> state.listPhotoScale
    com.ogneliss.dialer.settings.FavouritePhotoScale.KEY -> state.favouritePhotoScale
    else -> state.fontScale
}
