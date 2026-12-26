package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.util.TextFold
import androidx.compose.runtime.saveable.rememberSaveable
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
    var search by rememberSaveable { mutableStateOf("") }

    // Разворачиваем контакты в плоский список «номер + имя»
    val options = remember(state.contacts, search) {
        speedDialOptions(state.contacts, search)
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
                    // Ключ — место в списке: один номер у двух контактов с одним именем ронял список (2.11.14)
                    items(options) { (number, name, label) ->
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

/**
 * Строки выбора: по имени — без регистра и «ё», слова в любом порядке, по номеру — цифрами
 * (2.11.14; было — только подстрока имени). Обрезка — после поиска: контакт из конца книги
 * находился всегда, но без запроса список короче всей книги.
 */
internal fun speedDialOptions(
    contacts: List<com.ogneliss.dialer.data.Contact>,
    search: String
): List<Triple<String, String, String>> {
    val query = search.trim()
    val digits = query.filter { it.isDigit() }
    // «8 (900) 123» — номер; «Анна 2» — имя с цифрой
    val byNumber = digits.length >= 2 && query.none { it.isLetter() }
    return contacts.asSequence()
        .flatMap { contact -> contact.numbers.asSequence().map { Triple(it.value, contact.displayName, it.label) } }
        .filter { (number, name, _) ->
            query.isEmpty() || TextFold.containsWords(name, query) ||
                (byNumber && number.filter { it.isDigit() }.contains(digits.removePrefix("8").removePrefix("7").ifEmpty { digits }))
        }
        .distinct()
        .take(OPTIONS_SHOWN)
        .toList()
}

/** Строк в окне: больше не пролистывают, а ищут. */
private const val OPTIONS_SHOWN = 200
