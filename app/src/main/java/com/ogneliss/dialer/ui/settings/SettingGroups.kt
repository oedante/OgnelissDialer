package com.ogneliss.dialer.ui.settings

import androidx.annotation.StringRes
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.SettingsState

/**
 * ЗНАЧЕНИЕ СВОДНОГО ПУНКТА ПОД НАЗВАНИЕМ (2.11.15): включённые части и выбранные варианты через
 * « · »: «Длительность разговора · Номер в строке», «Предлагать · 3 попытки, каждые 10 с».
 * Недействующие сейчас части (попытки при выключенном автодозвоне) не перечисляются.
 *
 * [text] — строка ресурса, [label] — подпись выбранного варианта по ключу (vm.choiceLabel).
 */
internal fun groupValue(
    group: SettingKind.Group,
    state: SettingsState,
    text: (Int) -> String,
    label: (String) -> String
): String {
    @StringRes val off = R.string.a11y_setting_off
    fun isOn(part: SettingEntry) = (part.kind as? SettingKind.Switch)?.let { state[it.setting] } == true

    if (group.master && !isOn(group.parts.first())) return text(off)
    val parts = (if (group.master) group.parts.drop(1) else group.parts)
        .filter { SettingsRegistry.enabledFor(it, state) }

    if (group.labelled) {
        val labels = parts.mapNotNull { p -> (p.kind as? SettingKind.Choice)?.let { text(p.titleRes) to label(it.key) } }
        labels.map { it.second }.distinct().singleOrNull()?.let { return it }
        return labels.joinToString(SEPARATOR) { (title, value) -> "$title: $value" }
    }
    val values = parts.mapNotNull { p ->
        when (val kind = p.kind) {
            is SettingKind.Switch -> text(p.titleRes).takeIf { isOn(p) }
            is SettingKind.Choice -> label(kind.key)
            else -> null
        }
    }
    return when {
        values.isNotEmpty() -> values.joinToString(SEPARATOR)
        group.master -> text(R.string.a11y_setting_on)
        else -> text(off)
    }
}

private const val SEPARATOR = " · "
