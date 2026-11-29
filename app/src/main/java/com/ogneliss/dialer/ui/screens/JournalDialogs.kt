package com.ogneliss.dialer.ui.screens

/*
 * ШТОРКИ И ДИАЛОГИ ЖУРНАЛА (2.9.21, техдолг, этап 5: вынесены из MainDialerScreen):
 * очистка журнала, свой номер, заметка и напоминание к записи, псевдозвонок, фильтры,
 * выбор номера, карточки записи, быстрый набор, предупреждение перед вызовом. Изменяемое
 * состояние приходит объектом State — тела перенесены без правок.
 */

import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.FakeCall
import com.ogneliss.dialer.ui.theme.Dimens
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.ui.components.ReminderTimeDialog
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.OwnNumberDialog
import com.ogneliss.dialer.ui.components.*
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.util.PreDialWarning
import kotlinx.coroutines.delay
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.ogneliss.dialer.ui.UiState

/** Подтверждение «Очистить журнал». (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun ClearLogConfirm(
    vm: DialerViewModel,
    confirmClearLogState: MutableState<Boolean>
) {
    var confirmClearLog by confirmClearLogState
    if (confirmClearLog) {
        OgnelissDialog(
            onDismissRequest = { confirmClearLog = false },
            title = stringResource(R.string.log_clear_confirm_title),
            content = { Text(stringResource(R.string.log_clear_confirm_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearLog = false
                    vm.clearLog()
                }) {
                    Text(
                        stringResource(R.string.log_clear_confirm_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearLog = false }) {
                    Text(stringResource(R.string.nav_cancel))
                }
            }
        )
    }
}

/** Свой номер (из «Меню»). (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun OwnNumberDialog(
    vm: DialerViewModel,
    ownNumber: String,
    showOwnNumberState: MutableState<Boolean>
) {
    var showOwnNumber by showOwnNumberState
    if (showOwnNumber) {
        OwnNumberDialog(
            current = ownNumber,
            onDetect = { vm.detectOwnNumber() },
            onSave = { vm.setOwnNumber(it) },
            onDismiss = { showOwnNumber = false }
        )
    }
}

/** Заметка к записи журнала (свайп «Заметка»). (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalNoteEditor(
    vm: DialerViewModel,
    state: UiState,
    noteEditorFor: CallLogGroup?
) {
    noteEditorFor?.let { group ->
        val existing = state.notes[group.e164]
        NoteEditorDialog(
            displayName = group.displayName ?: PhoneFormatter.format(group.number),
            initialNote = existing?.note.orEmpty(),
            initialTags = existing?.tags?.toSet().orEmpty(),
            onSave = { text, tags ->
                vm.saveNote(group.e164, text, tags.toList())
                vm.closeNoteEditor()
            },
            onDismiss = { vm.closeNoteEditor() }
        )
    }
}

/** Выбор времени напоминания для записи. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalReminderPicker(
    vm: DialerViewModel,
    pendingReminderState: MutableState<Pair<CallLogGroup, Long>?>,
    reminderFor: CallLogGroup?
) {
    var pendingReminder by pendingReminderState
    reminderFor?.let { group ->
        ReminderDialog(
            displayName = group.displayName ?: group.number,
            /*
             * Выбор варианта не ставит напоминание, а открывает окно
             * с этим временем: промах по строке виден до сохранения,
             * а не после.
             */
            onPick = { at ->
                vm.dismissReminderRequest()
                pendingReminder = group to at
            },
            onDismiss = { vm.dismissReminderRequest() }
        )
    }
}

/** Псевдозвонок: сейчас или по времени (из «Меню»). (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun FakeCallSheet(
    vm: DialerViewModel,
    fakeCallOpenState: MutableState<Boolean>,
    fakeCallAtState: MutableState<Long?>,
    onOpenFakeCallPicker: () -> Unit
) {
    var fakeCallOpen by fakeCallOpenState
    var fakeCallAt by fakeCallAtState
    // Контекст — свой, а не параметром: Context для Compose неустойчив (объект тот же)
    val context = androidx.compose.ui.platform.LocalContext.current
    if (fakeCallOpen) {
        val scheduledAt by vm.fakeCallAt.collectAsStateWithLifecycle()
        val caller by vm.fakeCallCaller.collectAsStateWithLifecycle()
        val timeFormat = remember {
            java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
        }

        OgnelissDialog(
            onDismissRequest = { fakeCallOpen = false },
            title = stringResource(R.string.fake_call_title),
            content = {
                // 2.1.0: без пояснения «экран как у входящего, но вызова нет» —
                // правило автора 07.11.2026, пояснений не показываем

                /*
                 * СОСТОЯНИЕ: НАЗНАЧЕН ЛИ И НА КОГДА.
                 *
                 * Будильник в системе о себе не рассказывает, поэтому
                 * время хранится у нас. Без этой строки «Отменить
                 * псевдозвонок» нажимали вслепую: назначено ли что-то
                 * вообще, по окну было не понять.
                 *
                 * Просроченное не показываем: время могло пройти,
                 * пока окно закрыто.
                 */
                if (scheduledAt > System.currentTimeMillis()) {
                    Text(
                        stringResource(
                            R.string.fake_call_scheduled_at,
                            timeFormat.format(java.util.Date(scheduledAt))
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                /*
                 * КТО «ЗВОНИТ» — ЗДЕСЬ, А НЕ ТОЛЬКО В НАСТРОЙКАХ.
                 *
                 * Это единственная настройка, которую хочется поменять
                 * ровно в момент использования: «пусть будет не жена,
                 * а рабочий номер». Гонять человека в настройки ради
                 * одного поля, когда окно уже открыто, — лишний путь.
                 *
                 * В настройках пункт тоже остался: там его ищут те,
                 * кто настраивает заранее.
                 */
                Surface(
                    onClick = {
                        fakeCallOpen = false
                        onOpenFakeCallPicker()
                    },
                    shape = MaterialTheme.shapes.large,
                    /*
                     * Поле выбора, а не действие (1.3.4, 04.10.2026, аудит:
                     * «Кто звонит» оформлен так же, как действия). Контурная
                     * рамка без заливки и стрелка справа — это настройка;
                     * залитые плитки ниже — действия.
                     */
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    // Отступ как у соседних строк окна: подпись в две
                    // строки прижималась к краю плитки, остальные пункты
                    // стоят с полем
                    Column(
                        // contentPadding — это Dp; cardPadding здесь
                        // не подходит, он PaddingValues и задаёт обе оси
                        Modifier.padding(
                            horizontal = FlowUi.contentPadding,
                            vertical = Space.m
                        ),
                        verticalArrangement = Arrangement.spacedBy(Space.xxs)
                    ) {
                        Text(
                            stringResource(R.string.settings_fake_call_number),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            caller.ifBlank { stringResource(R.string.fake_call_random) },
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        OgnelissIcons.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = Space.m)
                    )
                  }
                }

                listOf(
                    R.string.fake_call_now to 0L,
                    R.string.fake_call_in_1min to 60_000L,
                    R.string.fake_call_in_5min to 5 * 60_000L
                ).forEach { (labelRes, delay) ->
                    Surface(
                        onClick = {
                            fakeCallOpen = false
                            if (delay == 0L) {
                                FakeCall.ringNow(context)
                            } else {
                                val at = System.currentTimeMillis() + delay
                                FakeCall.schedule(context, at)
                                vm.rememberFakeCallAt(at)
                            }
                        },
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                    ) {
                        FakeCallTileText(stringResource(labelRes))
                    }
                }

                Surface(
                    onClick = {
                        fakeCallOpen = false
                        fakeCallAt = System.currentTimeMillis() + 15 * 60_000L
                    },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                ) {
                    FakeCallTileText(stringResource(R.string.fake_call_pick_time))
                }
            },
            confirmButton = {
                TextButton(onClick = { fakeCallOpen = false }) {
                    Text(stringResource(R.string.nav_close))
                }
            },
            dismissButton = {
                // Отмена назначенного: пока он не сработал, его надо
                // как-то снять, и другого места для этого нет
                TextButton(onClick = {
                    FakeCall.cancel(context)
                    vm.forgetFakeCall()
                    fakeCallOpen = false
                }) {
                    Text(stringResource(R.string.fake_call_cancel))
                }
            }
        )
    }
}

/** Псевдозвонок на выбранное время — подтверждение. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun FakeCallTimeConfirm(
    vm: DialerViewModel,
    fakeCallAtState: MutableState<Long?>
) {
    var fakeCallAt by fakeCallAtState
    // Контекст — свой, а не параметром: Context для Compose неустойчив (объект тот же)
    val context = androidx.compose.ui.platform.LocalContext.current
    fakeCallAt?.let { at ->
        ReminderTimeDialog(
            // Окно то же, что у напоминания; шапка — псевдозвонок (1.8.0)
            displayName = "",
            title = stringResource(R.string.fake_call_title),
            icon = OgnelissIcons.PhoneCallback,
            initialMillis = at,
            onSave = { chosen ->
                FakeCall.schedule(context, chosen)
                vm.rememberFakeCallAt(chosen)
                fakeCallAt = null
            },
            onDismiss = { fakeCallAt = null }
        )
    }
}

/** Подтверждение напоминания на выбранное время. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalReminderConfirm(
    vm: DialerViewModel,
    pendingReminderState: MutableState<Pair<CallLogGroup, Long>?>
) {
    var pendingReminder by pendingReminderState
    pendingReminder?.let { (group, at) ->
        ReminderTimeDialog(
            displayName = group.displayName ?: group.number,
            initialMillis = at,
            onSave = { chosen ->
                vm.scheduleReminderAt(group.number, group.displayName, chosen)
                pendingReminder = null
            },
            onDismiss = { pendingReminder = null }
        )
    }
}

/** Фильтры журнала. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalFiltersSheet(
    vm: DialerViewModel,
    state: UiState,
    activeFilter: com.ogneliss.dialer.data.CallLogFilter,
    filtersOpenState: MutableState<Boolean>,
    list: List<CallLogGroup>
) {
    var filtersOpen by filtersOpenState
    if (filtersOpen) {
        FilterSheet(
            filter = activeFilter,
            /*
             * Счёт по отбору, а не по строкам.
             *
             * Строки пересобираются с задержкой в кадр, и счётчик
             * успевал показать ноль там, где записи есть.
             */
            matchCount = list.size,
            simCount = state.sims.size,
            onFilterChange = { vm.setFilter(it) },
            onDismiss = { filtersOpen = false }
        )
    }
}

/** Выбор номера у записи с несколькими номерами. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalNumberPicker(
    vm: DialerViewModel,
    state: UiState,
    pickerForState: MutableState<CallLogGroup?>,
    pickerOptions: List<NumberOption>
) {
    var pickerFor by pickerForState
    pickerFor?.let { group ->
        NumberPickerSheet(
            title = group.displayName ?: PhoneFormatter.format(group.number),
            numbers = pickerOptions,
            sims = state.sims,
            onCall = { number, slot -> vm.call(number, slot); pickerFor = null },
            onSms = { vm.openSms(it); pickerFor = null },
            onMessenger = { vm.handleSwipe(SwipeAction.WHATSAPP, group); pickerFor = null },
            onChooseSmsSim = { number ->
                vm.chooseSim(number, DialerViewModel.SimAction.SMS, group.displayName)
                pickerFor = null
            },
            onDismiss = { pickerFor = null }
        )
    }
}

/** Карточки действий записи (по удержанию). (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun JournalRecordCards(
    vm: DialerViewModel,
    selectedGroupState: MutableState<CallLogGroup?>,
    selectedAnchorY: Float?,
    onOpenSubscriber: (String) -> Unit,
    onOpenBlockLists: () -> Unit,
    onOpenPinned: () -> Unit
) {
    var selectedGroup by selectedGroupState
    selectedGroup?.let { group ->
        RecordActionCards(
            group = group,
            vm = vm,
            anchorY = selectedAnchorY,
            origin = CardsOrigin.LOG,
            onOpenCard = { onOpenSubscriber(group.key) },
            onOpenBlockLists = onOpenBlockLists,
            onOpenPinned = onOpenPinned,
            onDismiss = { selectedGroup = null }
        )
    }
}

/** Назначение быстрого набора на цифру. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun SpeedDialAssign(
    vm: DialerViewModel,
    assigningSpeedDialState: MutableState<Int?>
) {
    var assigningSpeedDial by assigningSpeedDialState
    assigningSpeedDial?.let { digit ->
        SpeedDialPickerDialog(
            digit = digit,
            vm = vm,
            onAssign = { number, name ->
                vm.assignSpeedDial(digit, number, name)
                assigningSpeedDial = null
            },
            onDismiss = { assigningSpeedDial = null }
        )
    }
}

/** Предупреждение перед вызовом. (2.9.21: вынесено из MainDialerScreen.) */
@Composable
internal fun PreDialWarningDialog(
    vm: DialerViewModel,
    pendingCallState: MutableState<Pair<String, Int>?>,
    pendingWarningState: MutableState<PreDialWarning.Warning?>
) {
    var pendingCall by pendingCallState
    var pendingWarning by pendingWarningState
    if (pendingWarning != null) {
        /*
         * Предупреждение перед звонком на платный номер. Значок остаётся:
         * цена ошибки здесь — деньги со счёта, и предупреждение должно
         * опознаваться раньше, чем прочитано. 2.1.0: только платные —
         * о международном больше не спрашиваем (PreDialWarning).
         */
        OgnelissDialog(
            onDismissRequest = { pendingWarning = null; pendingCall = null },
            title = stringResource(R.string.predial_title),
            content = {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        OgnelissIcons.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(Space.m))
                    Text(stringResource(R.string.predial_premium))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingCall?.let { (number, slot) -> vm.callFromDialpad(number, slot) }
                    pendingWarning = null
                    pendingCall = null
                }) { Text(stringResource(R.string.predial_call_anyway)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarning = null; pendingCall = null }) {
                    Text(stringResource(R.string.nav_cancel))
                }
            }
        )
    }
}
