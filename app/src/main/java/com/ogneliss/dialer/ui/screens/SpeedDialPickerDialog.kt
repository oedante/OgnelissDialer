package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.theme.Space

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.OgnelissListRow
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ВЫБОР КОНТАКТА ДЛЯ БЫСТРОГО НАБОРА.
 *
 * Список контактов с поиском по имени. Если у контакта несколько номеров,
 * показывается каждый отдельной строкой: назначать нужно конкретный номер,
 * а не контакт — иначе при вызове пришлось бы спрашивать, какой из трёх,
 * что убивает саму идею быстрого набора.
 */
@Composable
fun SpeedDialPickerDialog(
    digit: Int,
    vm: DialerViewModel,
    onAssign: (number: String, name: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    // Разворачиваем контакты в плоский список «номер + имя»
    val options = remember(state.contacts, search) {
        state.contacts
            .filter { search.isBlank() || it.displayName.contains(search, ignoreCase = true) }
            .flatMap { contact ->
                contact.numbers.map { number ->
                    Triple(number.value, contact.displayName, number.label)
                }
            }
            .take(200)
    }

    /*
     * Общий контейнер приложения.
     *
     * «Отмена» переехала из dismissButton в confirmButton: у AlertDialog
     * тут стоял пустой confirmButton = {}, то есть окно рисовало место
     * под кнопку, которой нет. Выбор здесь делается нажатием на строку,
     * подтверждать нечего — единственная кнопка закрывает окно.
     */
    OgnelissDialog(
        onDismissRequest = onDismiss,
        scrollable = false,
        title = stringResource(R.string.speed_dial_assign, digit),
        confirmButton = {
            DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        },
        content = {
            Column {
                com.ogneliss.dialer.ui.components.OgnelissTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = stringResource(R.string.speed_dial_search),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(Space.s))

                if (options.isEmpty()) {
                    Text(
                        stringResource(R.string.speed_dial_no_contacts),
                        Modifier.padding(vertical = Space.l),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(options, key = { it.first + it.second }) { (number, name, label) ->
                        OgnelissListRow(
                            headline = name,
                            supporting = buildString {
                                append(PhoneFormatter.format(number))
                                if (label.isNotBlank()) append(" · ").append(label)
                            },
                            onClick = { onAssign(number, name) }
                        )
                    }
                }
            }
        }
    )
}
