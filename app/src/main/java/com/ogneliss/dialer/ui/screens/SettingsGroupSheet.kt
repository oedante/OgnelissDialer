package com.ogneliss.dialer.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.ui.components.ChoiceSheet
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.SettingsSwitchRow
import com.ogneliss.dialer.ui.components.SheetChoiceRow
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.settings.SettingEntry
import com.ogneliss.dialer.ui.settings.SettingKind
import com.ogneliss.dialer.ui.settings.SettingsCategory
import com.ogneliss.dialer.ui.settings.SettingsRegistry
import com.ogneliss.dialer.ui.settings.settingIcon
import com.ogneliss.dialer.ui.theme.Space

/**
 * ШТОРКА СВОДНОГО ПУНКТА НАСТРОЕК (2.12.0, SettingKind.Group): переключатели — группой строк,
 * как в разделе, каждый выбор — своей группой с заголовком. Применяется сразу; закрывается
 * смахиванием: частей несколько, и закрывать после первой было бы рано (одиночный выбор —
 * SettingsChoiceDialog — закрывается сам).
 *
 * Недействующий сейчас переключатель погашен, а варианты недействующего выбора не показываются
 * (SettingsRegistry.enabledFor): «Попытки автодозвона» при выключенном автодозвоне — список
 * строк, который ничего не меняет.
 */
@Composable
internal fun SettingsGroupSheet(entry: SettingEntry, vm: DialerViewModel, onDismiss: () -> Unit) {
    val group = entry.kind as? SettingKind.Group ?: return
    val state by vm.settingsState.collectAsStateWithLifecycle()
    val defaults = remember { SettingsState() }

    // «Свой снимок», «Своя картинка» — системное окно выбора фото; для какой части — здесь
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val key = picking
        picking = null
        if (uri != null && key != null) vm.setCallBackground(key, uri)
    }

    ChoiceSheet(title = stringResource(entry.titleRes), onDismiss = onDismiss, scrollable = true) {
        val switches = group.parts.filter { it.kind is SettingKind.Switch }
        val choices = group.parts.filter { it.kind is SettingKind.Choice && SettingsRegistry.enabledFor(it, state) }

        @Composable
        fun Switches() {
            if (switches.isEmpty()) return
            SheetGroup {
                switches.forEachIndexed { index, part ->
                    val setting = (part.kind as SettingKind.Switch).setting
                    SettingsSwitchRow(
                        title = stringResource(part.titleRes),
                        summary = part.summaryRes?.let { stringResource(it) },
                        checked = state[setting],
                        changed = state[setting] != defaults[setting],
                        icon = settingIcon(part.id),
                        enabled = SettingsRegistry.enabledFor(part, state)
                    ) { vm.setSwitch(setting.key, it) }
                    if (index < switches.lastIndex) RowDivider(Modifier.padding(start = Space.l))
                }
            }
        }

        // Попробовать, не дожидаясь звонка (2.12.4)
        if (entry.id == "call_control") com.ogneliss.dialer.call.CallControlPreview(
            state.answerMode, state[SwitchSetting.SWAP_ANSWER], state[SwitchSetting.SLIDE_TO_HANGUP]
        )

        // Порядок — как в реестре: главный переключатель сверху, дополнительный — под выбором
        val switchesFirst = group.parts.first().kind is SettingKind.Switch
        if (switchesFirst) Switches()
        choices.forEach { part ->
            val key = (part.kind as SettingKind.Choice).key
            val options = choiceOptions(key)
            val current = vm.choiceValueOf(key, state)
            // Заголовок шторки уже назвал первый выбор — второй раз не повторяем
            SheetGroup(title = if (part.titleRes == entry.titleRes) null else stringResource(part.titleRes)) {
                options.forEachIndexed { index, (value, label) ->
                    SheetChoiceRow(
                        selected = value == current,
                        label = label,
                        supporting = choiceHint(key, value),
                        onClick = {
                            if (value == SettingsCommands.CALL_BG_CUSTOM) {
                                picking = key
                                pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            } else vm.setChoice(key, value)
                        }
                    )
                    if (index < options.lastIndex) SheetDivider()
                }
            }
        }
        if (!switchesFirst) Switches()
        // Вид экрана вызова — посмотреть, не закрывая шторку (2.9.12)
        if (entry.category == SettingsCategory.CALL_SCREEN || entry.id == "call_control") CallPreviewButton()
    }
}
