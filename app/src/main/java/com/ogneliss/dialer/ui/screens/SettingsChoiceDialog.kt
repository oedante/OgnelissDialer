package com.ogneliss.dialer.ui.screens


import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.QuietHours
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.ChoiceSheet
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.components.SheetChoiceRow
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.util.LocaleManager

/**
 * ВЫБОР ЗНАЧЕНИЯ НАСТРОЙКИ — С 2.7.0 ШТОРКА СНИЗУ (имя прежнее, чтобы
 * не трогать вызовы).
 *
 * Было окно по центру с кружками, стало шторка выбора (ChoiceSheet): обзор
 * вида 15.11.2026, владелец: «шторка снизу не всегда удобна; где используется
 * выбор по долгому нажатию и всплывающая форма (журнал, контакты, SMS) —
 * оставить, остальное поменять на шторку». Настройки — «остальное».
 * Значки у вариантов действий свайпа убраны вместе с ветвью: свайпы всегда
 * уходили в SwipeActionsDialog раньше, и значки в этом списке не показывались.
 *
 * Одна шторка на все настройки типа Choice — язык, тема, действия свайпов.
 * Варианты берутся по ключу настройки.
 *
 * Доступность: строка SheetChoiceRow — RadioButton с `selectable` на всей строке
 * и role = RadioButton. TalkBack тогда сообщает «выбрано» / «не выбрано»
 * и позволяет переключаться свайпами, а не только точным попаданием
 * в кружок диаметром 20 dp.
 */
@Composable
fun SettingsChoiceDialog(
    settingKey: String,
    vm: DialerViewModel,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current

    val options = choiceOptions(settingKey)

    /*
     * Текущее значение читается через состояние настроек.
     *
     * Раньше здесь стоял простой вызов vm.choiceValue(): Compose
     * не видел зависимости от настроек и не перерисовывал диалог
     * после выбора. Отметка оставалась на прежнем пункте, хотя
     * настройка уже применилась — так вели себя и тема, и язык.
     */
    val settingsSnapshot by vm.settingsState.collectAsStateWithLifecycle()
    val current = remember(settingsSnapshot, settingKey) { vm.choiceValue(settingKey) }

    // Свайпы — своё окно: до трёх действий на сторону (разбор там)
    // 2.1.0: и свайпы раздела «SMS» — тем же окном, со своими ключами
    if (settingKey in SWIPE_KEYS) {
        val extra by vm.swipeExtraOf(settingKey).collectAsStateWithLifecycle()
        SwipeActionsDialog(
            vm = vm,
            settingKey = settingKey,
            primary = SwipeAction.from(current),
            extra = extra,
            onDismiss = onDismiss
        )
        return
    }

    // Цветовая тема и свой акцент — своё окно (1.9.0): плитки тем и кружки
    // акцентов, как «Оформление» Ogneliss Mail (разбор в ColorThemeDialog)
    if (settingKey == "theme_preset") {
        ColorThemeDialog(vm = vm, current = current, onDismiss = onDismiss)
        return
    }

    // Язык — своё окно: 48 вариантов, поиск, два названия (разбор там)
    if (settingKey == "language") {
        LanguagePickerDialog(vm = vm, current = current, onDismiss = onDismiss)
        return
    }

    /*
     * ШТОРКА СНИЗУ ВМЕСТО ОКНА ПО ЦЕНТРУ (2.7.0, обзор вида 15.11.2026).
     *
     * Было — OgnelissDialog с кружками (до этого — AlertDialog, чьи отступы
     * 24 dp выглядели чужими). Стало — шторка выбора, как фильтр контактов
     * и напоминания (SingleChoiceSheet): решение владельца «остальное
     * поменять на шторку». Поведение прежнее: нажатие по варианту применяет
     * его сразу и закрывает шторку; кнопки «Закрыть» нет — шторку смахивают.
     *
     * Высоту ограничивать вручную не нужно: шторка не выше экрана, длинный
     * список прокручивается внутри (weight + verticalScroll), заголовок
     * остаётся на месте. Раньше было heightIn(max = 400.dp) в диалоге.
     */
    /*
     * 2.7.4: «Свой снимок» открывает системное окно выбора фото (разрешений
     * не нужно, как в редакторе контакта). Шторка остаётся под окном, пока
     * не придёт ответ: закрытая раньше, она увела бы с собой и приёмник
     * ответа. Выбрал — сохраняем; отменил — ничего не меняется.
     */
    val pickBackground = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setCallBackground(settingKey, uri)
        onDismiss()
    }

    /*
     * ПРЕДПРОСМОТР ПРИ ВЫБОРЕ (2.9.12, форум, Bublikov34: «настройки отображения
     * вызовов как-то просматривать при выборе, до применения»). У настроек вида
     * экрана вызова шторка после выбора не закрывается, а внизу — «Посмотреть
     * экран вызова» (FakeCall.preview): выбрал — посмотрел — вернулся в ту же
     * шторку и выбрал другое. Закрывается, как всегда, смахиванием и касанием мимо.
     */
    val previewable = settingKey in CALL_PREVIEW_KEYS

    /*
     * СВОЁ ВРЕМЯ ТИХИХ ЧАСОВ (2.11.5): «Своё время» открывает окно с полями «С» и «До»
     * вместо шторки. Сохранил — вариант и промежуток записываются разом, шторка
     * закрывается; отменил — остаётся шторка и прежний выбор. Под вариантом —
     * сохранённый промежуток: видно, что включится.
     */
    val quietKey = settingKey == com.ogneliss.dialer.settings.Choices.QUIET_HOURS.key
    var choosingQuietTime by remember { mutableStateOf(false) }
    val quietCustomHint = if (quietKey) {
        SettingsCommands.quietCustomLabel(ctx, settingsSnapshot.quietCustom)
    } else null
    if (choosingQuietTime) {
        QuietHoursDialog(
            initial = settingsSnapshot.quietCustom,
            onSave = { time ->
                vm.setQuietCustom(time)
                choosingQuietTime = false
                onDismiss()
            },
            onDismiss = { choosingQuietTime = false }
        )
        // Без шторки под окном (2.11.14): было три слоя — шторка, окно, часы. Отменил —
        // шторка возвращается
        return
    }

    /*
     * ШРИФТ ТЕЛЕФОНА И СВОЙ ФАЙЛ (2.11.13, DeviceFonts). «Шрифт телефона…» — шторка
     * со шрифтами системы, каждый своим шрифтом; «Из файла…» — системное окно выбора
     * файла (.ttf, .otf), разрешений не нужно. Под вариантом — выбранный шрифт.
     */
    val fontKey = settingKey == "ui_font"
    var choosingPhoneFont by remember { mutableStateOf(false) }
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importUiFont(uri)
        onDismiss()
    }
    if (choosingPhoneFont) {
        PhoneFontSheet(
            current = settingsSnapshot.uiFontFile.takeIf { settingsSnapshot.uiFont == com.ogneliss.dialer.settings.UiFont.PHONE },
            onPick = { path -> vm.setPhoneFont(path); onDismiss() },
            onDismiss = { choosingPhoneFont = false }
        )
        return
    }
    val fontFileHint = if (fontKey) when (settingsSnapshot.uiFont) {
        com.ogneliss.dialer.settings.UiFont.PHONE -> com.ogneliss.dialer.ui.theme.DeviceFonts.nameOf(settingsSnapshot.uiFontFile)
        com.ogneliss.dialer.settings.UiFont.FILE -> com.ogneliss.dialer.ui.theme.DeviceFonts.importedName(settingsSnapshot.uiFontFile)
        else -> null
    } else null

    ChoiceSheet(title = vm.choiceTitle(ctx, settingKey), onDismiss = onDismiss) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            SheetGroup {
                options.forEachIndexed { index, (value, label) ->
                    SheetChoiceRow(
                        selected = value == current,
                        label = label,
                        supporting = when {
                            quietKey && value == QuietHours.CUSTOM.name -> quietCustomHint
                            // Выбранный шрифт телефона или файл — его имя вместо пояснения
                            fontKey && value == current && fontFileHint != null -> fontFileHint
                            else -> choiceHint(settingKey, value)
                        },
                        // Шрифт — каждый вариант своим шрифтом (как в почте); шрифт телефона
                        // и файл — выбранным, если выбран
                        labelFont = if (fontKey) {
                            val font = com.ogneliss.dialer.settings.UiFont.from(value)
                            com.ogneliss.dialer.ui.theme.uiFontFamily(
                                font, settingsSnapshot.uiFontFile.takeIf { font == settingsSnapshot.uiFont }
                            )
                        } else null,
                        onClick = {
                            if (fontKey && value == com.ogneliss.dialer.settings.UiFont.PHONE.name) {
                                choosingPhoneFont = true
                            } else if (fontKey && value == com.ogneliss.dialer.settings.UiFont.FILE.name) {
                                pickFont.launch(FONT_TYPES)
                            } else if (quietKey && value == QuietHours.CUSTOM.name) {
                                choosingQuietTime = true
                            } else if (value == SettingsCommands.CALL_BG_CUSTOM) {
                                pickBackground.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } else {
                                vm.setChoice(settingKey, value)
                                if (!previewable) onDismiss()
                            }
                        }
                    )
                    if (index < options.lastIndex) SheetDivider()
                }
            }
            if (previewable) CallPreviewButton()
        }
    }
}

/**
 * Пары «значение → подпись» для настройки. 2.9.15 (техдолг, этап 2б): однотипные — из
 * описания (Choices: варианты по порядку и их подписи, те же, что у строки настройки);
 * здесь — особые. 2.11.15: и для шторки сводного пункта (SettingsGroupSheet).
 */
@Composable
internal fun choiceOptions(settingKey: String): List<Pair<String, String>> {
    val ctx = LocalContext.current
    return com.ogneliss.dialer.settings.Choices.of(settingKey)?.let { c ->
        c.optionNames.map { it to stringResource(c.labelResOf(it)) }
    } ?: when (settingKey) {
        "language" -> LocaleManager.options(ctx).map { it.tag to it.nativeName }
        "theme_preset" -> com.ogneliss.dialer.settings.ThemePreset.entries.map {
            it.name to stringResource(SettingsCommands.themePresetLabelRes(it))
        }
        // 2.7.4: фон вызова — обычный или свой снимок (из окна выбора фото)
        "call_bg_incoming", "call_bg_outgoing" -> listOf(
            SettingsCommands.CALL_BG_DEFAULT to stringResource(R.string.call_bg_default),
            SettingsCommands.CALL_BG_CUSTOM to stringResource(R.string.call_bg_custom)
        )
        // 2.8.0: картинки вместо фото — обычное или своя картинка (окно выбора фото)
        "avatar_no_photo", "avatar_unknown" -> listOf(
            SettingsCommands.CALL_BG_DEFAULT to stringResource(SettingsCommands.avatarPictureLabelRes(settingKey, SettingsCommands.CALL_BG_DEFAULT)),
            SettingsCommands.CALL_BG_CUSTOM to stringResource(R.string.avatar_custom)
        )
        "swipe_right", "swipe_left", "sms_swipe_right", "sms_swipe_left" ->
            // Подписи берутся из единого места: у настроек и панели свайпа
            // они обязаны совпадать
            SwipeAction.entries.map {
                it.key to stringResource(SettingsCommands.swipeActionLabelRes(it, settingKey.startsWith("sms_")))
            }
        else -> emptyList()
    }
}

/** «Посмотреть экран вызова» внизу шторки (2.9.12, FakeCall.preview). */
@Composable
internal fun CallPreviewButton() {
    val ctx = LocalContext.current
    androidx.compose.material3.FilledTonalButton(
        onClick = { com.ogneliss.dialer.call.FakeCall.preview(ctx) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = com.ogneliss.dialer.ui.theme.FlowUi.screenPadding, vertical = com.ogneliss.dialer.ui.theme.Space.m)
    ) {
        androidx.compose.material3.Text(stringResource(R.string.settings_call_preview))
    }
}

/**
 * Настройки вида экрана вызова, у которых в шторке есть «Посмотреть экран вызова»
 * (2.9.12). Свой фон («Свой снимок») — нет: после выбора снимка шторка закрывается сама.
 */
private val CALL_PREVIEW_KEYS = setOf("call_photo_style", "call_photo_size", "call_ambient_style", "answer_mode")

/**
 * Пояснение под вариантом (1.9.0) — как подписи вариантов в «Оформлении»
 * почты: плотность — что меняется, шрифт — откуда он.
 */
@Composable
internal fun choiceHint(key: String, value: String): String? =
    // 2.9.15: пояснения вариантов — в описании настройки (Choices)
    com.ogneliss.dialer.settings.Choices.of(key)?.hintResOf(value)?.let { stringResource(it) }

/**
 * Типы файлов шрифта для окна выбора (2.11.13). У .ttf и .otf в разных хранилищах
 * разный тип — от font/ttf до application/octet-stream; шрифт ли это, проверяет
 * DeviceFonts.import.
 */
private val FONT_TYPES = arrayOf(
    "font/*", "font/ttf", "font/otf", "font/sfnt",
    "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt",
    "application/vnd.ms-opentype", "application/octet-stream"
)

/**
 * Шрифты телефона (2.11.13): каждый — своим шрифтом. Список собирается в фоне
 * (проверка букв у каждого файла — доли секунды на сотню файлов); пока его нет —
 * «Ищем шрифты…». Пусто (старый телефон без доступа к шрифтам) — так и сказано.
 */
@Composable
private fun PhoneFontSheet(current: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val sample = stringResource(R.string.ui_font_sample)
    val fonts by androidx.compose.runtime.produceState<List<com.ogneliss.dialer.ui.theme.DeviceFonts.Entry>?>(null, sample) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.ogneliss.dialer.ui.theme.DeviceFonts.list(sample) }.getOrDefault(emptyList())
        }
    }
    ChoiceSheet(title = stringResource(R.string.ui_font_phone_title), onDismiss = onDismiss) {
        val list = fonts
        if (list == null || list.isEmpty()) {
            Text(
                stringResource(if (list == null) R.string.ui_font_phone_loading else R.string.ui_font_phone_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    horizontal = com.ogneliss.dialer.ui.theme.FlowUi.screenPadding,
                    vertical = com.ogneliss.dialer.ui.theme.Space.l
                )
            )
            return@ChoiceSheet
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false)) {
            items(list.size, key = { list[it].path }) { index ->
                val entry = list[index]
                // Образец — одним файлом, без соседних начертаний: строка списка, не тема
                val family = remember(entry.path) {
                    com.ogneliss.dialer.ui.theme.DeviceFonts.family(entry.path, siblings = false)
                }
                com.ogneliss.dialer.ui.components.GroupedRow(com.ogneliss.dialer.ui.components.GroupPosition.of(index, list.size)) {
                    SheetChoiceRow(
                        selected = entry.path == current,
                        label = entry.name,
                        labelFont = family,
                        onClick = { onPick(entry.path) }
                    )
                }
            }
        }
    }
}

/** Настройки свайпа — журнал и раздел «SMS» (2.1.0). */
internal val SWIPE_KEYS = setOf("swipe_right", "swipe_left", "sms_swipe_right", "sms_swipe_left")
