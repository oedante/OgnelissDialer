package com.ogneliss.dialer.ui.settings

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.ogneliss.dialer.util.AppPermissions
import com.ogneliss.dialer.sms.SmsFolders
import com.ogneliss.dialer.log.Logger
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.ogneliss.dialer.sms.smsPinKey
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.ui.components.LocalPanelSlots
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ТЕКУЩЕЕ ЗНАЧЕНИЕ ПОД НАЗВАНИЕМ ПУНКТА (2.11.14).
 *
 * Android и Apple советуют под названием настройки показывать, что выбрано, а не что
 * она делает. У переключателей и вариантов так и было; у пунктов, которые открывают
 * экран или окно, стояло пояснение: «Назначьте контакты на цифры 2–9» — и когда они
 * уже назначены. Теперь — «2 — Анна · 3 — Работа».
 *
 * null — значения нет (ничего не назначено, не указано): остаётся пояснение, оно
 * и говорит, зачем пункт. Без новых запросов: всё это модель экрана уже держит.
 */
@Composable
internal fun settingValue(entryId: String, vm: DialerViewModel, state: SettingsState): String? = when (entryId) {
    "own_number" -> {
        val number by vm.ownNumber.collectAsStateWithLifecycle()
        number.takeIf { it.isNotBlank() }?.let(PhoneFormatter::format)
    }

    "fake_call_number" -> {
        val number by vm.fakeCallCaller.collectAsStateWithLifecycle()
        number.takeIf { it.isNotBlank() }?.let { n -> nameOf(vm, n) }
    }

    // Со слотом (2.11.14): «SIM 2: Работа» — одно «Работа» не говорило, у какой карты имя
    "sim_labels" -> state.simLabels.toSortedMap().filterValues { it.isNotBlank() }
        .map { (slot, label) -> stringResource(R.string.settings_sim_label_value, slot + 1, label) }
        .joined()

    "sim_rules" -> {
        val rules by vm.simRules.collectAsStateWithLifecycle()
        if (rules.isEmpty()) null else stringResource(R.string.settings_sim_rules_value, rules.size)
    }

    "external_lookup" -> {
        val enabled by vm.enabledLookupProviders.collectAsStateWithLifecycle()
        if (enabled.isEmpty()) null else stringResource(R.string.settings_enabled_value, enabled.size)
    }

    "sms_folders" -> {
        val raw by vm.prefs.smsFolders.collectAsStateWithLifecycle(null)
        val hidden = SmsFolders.parse(raw).count { !it.second }
        if (hidden == 0) null else stringResource(R.string.settings_hidden_value, hidden)
    }

    // Что не выдано: перечитывается при возвращении из системного окна
    "permissions" -> {
        val context = LocalContext.current
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val missing = remember(lifecycle) { AppPermissions.missing(context).size }
        if (missing == 0) stringResource(R.string.settings_all_granted)
        else stringResource(R.string.settings_missing_value, missing)
    }

    // Размер журнала: после «Очистить» видно, что он пуст, — отдельного сообщения нет
    "log_clear" -> {
        val context = LocalContext.current
        val cleared by Logger.cleared.collectAsStateWithLifecycle()
        val size by produceState<Long?>(null, cleared) {
            value = withContext(Dispatchers.IO) { Logger.sizeBytes() }
        }
        when (val bytes = size) {
            null -> null
            0L -> stringResource(R.string.settings_log_empty)
            else -> stringResource(R.string.settings_log_size, android.text.format.Formatter.formatShortFileSize(context, bytes))
        }
    }

    "speed_dial" -> {
        val entries by vm.speedDial.collectAsStateWithLifecycle()
        entries.sortedBy { it.digit }
            .map { "${it.digit} — ${it.name?.takeIf(String::isNotBlank) ?: PhoneFormatter.format(it.number)}" }
            .joined()
    }

    "pinned" -> {
        // Запись — номер или «contact:ключ|номер» (PinnedContacts): имена даёт тот же список, что
        // на экране закреплённых. Было — запись как номер, и под названием стоял её ключ (2.11.14)
        val pins by vm.pinnedNumbers.collectAsStateWithLifecycle()
        val dialer by vm.state.collectAsStateWithLifecycle()
        remember(pins, dialer.contacts, dialer.callLog) { vm.pinnedEntries() }
            .map { it.displayName ?: it.formattedNumber }.distinct().joined()
    }

    "block_list" -> {
        val rules by vm.rules.collectAsStateWithLifecycle()
        if (rules.isEmpty()) null
        else stringResource(R.string.settings_rules_value, rules.count { it.isBlock }, rules.count { it.isAllow })
    }

    "panel_slots" -> LocalPanelSlots.current.map { stringResource(it.slotLabelRes()) }.joined()

    else -> null
}

/** Имя из книги, а без него — сам номер. */
@Composable
private fun nameOf(vm: DialerViewModel, number: String): String {
    val state by vm.state.collectAsStateWithLifecycle()
    val key = smsPinKey(number)
    return state.contacts.firstOrNull { c -> c.numbers.any { smsPinKey(it.value) == key } }
        ?.displayName ?: PhoneFormatter.format(number)
}

private fun List<String>.joined(): String? = takeIf { it.isNotEmpty() }?.joinToString(" · ")
