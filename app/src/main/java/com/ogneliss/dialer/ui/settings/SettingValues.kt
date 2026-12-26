package com.ogneliss.dialer.ui.settings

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

    "sim_labels" -> state.simLabels.toSortedMap().values.filter { it.isNotBlank() }.joined()

    "speed_dial" -> {
        val entries by vm.speedDial.collectAsStateWithLifecycle()
        entries.sortedBy { it.digit }
            .map { "${it.digit} — ${it.name?.takeIf(String::isNotBlank) ?: PhoneFormatter.format(it.number)}" }
            .joined()
    }

    "pinned" -> {
        val numbers by vm.pinnedNumbers.collectAsStateWithLifecycle()
        numbers.map { nameOf(vm, it) }.distinct().joined()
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
