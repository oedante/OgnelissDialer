package com.ogneliss.dialer.ui.screens

/*
 * ШТОРКИ И ДИАЛОГИ КАРТОЧКИ АБОНЕНТА (2.9.20, техдолг, этап 5: вынесены из
 * SubscriberScreen): сводка, QR, выгрузка, выбор номера, «Написать», напоминание, фото.
 * Изменяемое состояние приходит объектом State — тела перенесены без правок.
 */

import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.call.ExternalApps
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.components.QrCodeDialog
import com.ogneliss.dialer.ui.components.ReminderDialog
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.ContactMessengers
import com.ogneliss.dialer.ui.components.ReminderTimeDialog
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.util.PhoneFormatter
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.ogneliss.dialer.ui.UiState

/**
 * Сводка по вызовам (из «Ещё»). (2.9.20: вынесено из SubscriberScreen.)
 * Считается по [history] — всем вызовам со всех номеров карточки (2.11.14). Было: счётчики
 * строки журнала, из которой карточку открыли, — а из «Контактов» и у номера из книги
 * такой строки нет, и сводка показывала нули.
 */
@Composable
internal fun CardStatsSheet(
    history: List<CallLogEntry>,
    showStatsState: MutableState<Boolean>
) {
    var showStats by showStatsState
    if (showStats) {
        val totalMinutes = remember(history) { (history.sumOf { it.durationSec } / 60).toInt() }
        // Общий контейнер приложения вместо AlertDialog
        OgnelissDialog(
            onDismissRequest = { showStats = false },
            title = stringResource(R.string.subscriber_summary),
            content = {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatCell(history.count { it.type == CallType.INCOMING }, R.string.stat_incoming)
                        StatCell(history.count { it.type == CallType.OUTGOING }, R.string.stat_outgoing)
                        StatCell(history.count { it.type == CallType.MISSED }, R.string.stat_missed, highlight = true)
                    }

                    Spacer(Modifier.height(Space.m))

                    Text(
                        /*
                         * Минуты через plurals, как в статистике.
                         *
                         * «1 минута», «2 минуты», «5 минут» — русский
                         * требует трёх форм, и подставлять число
                         * в готовую строку нельзя.
                         */
                        stringResource(
                            R.string.subscriber_total_time,
                            pluralStringResource(
                                R.plurals.duration_minutes,
                                totalMinutes,
                                totalMinutes
                            )
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                DialogTextButton(stringResource(R.string.nav_close), onClick = { showStats = false })
            }
        )
    }
}

/** QR-код контакта (из «Ещё»). (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardQrSheet(
    state: UiState,
    ownContact: com.ogneliss.dialer.data.Contact?,
    group: CallLogGroup,
    showQrState: MutableState<Boolean>
) {
    var showQr by showQrState
    if (showQr) {
        /*
         * Контакт ищется здесь, а не берётся из cardContact:
         * тот объявлен ниже по файлу, когда уже известен контакт
         * карточки, а окно QR-кода живёт выше. Поиск по номеру
         * дешёвый и выполняется один раз при открытии окна.
         */
        val contact = ownContact ?: state.contacts.firstOrNull { it.id == group.contactId }
            ?: com.ogneliss.dialer.data.ContactMatch.bestFor(state.contacts, group.e164)
        QrCodeDialog(
            // Имя в группе у номера не из книги — пустая строка, а не null: заголовок окна пропадал
            name = group.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(group.number),
            // Все номера контакта, а не только номера строки журнала (08.12.2026, cardNumbersOf)
            numbers = cardNumbersOf(contact, group.numbers),
            emails = contact?.emails.orEmpty(),
            onDismiss = { showQr = false }
        )
    }
}

/** Выгрузка истории вызовов идёт. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardExportProgress(
    exporting: Boolean
) {
    if (exporting) {
        /*
         * Окно ожидания: закрыть его нельзя, пока выгрузка идёт,
         * поэтому onDismissRequest пустой, а кнопки нет вовсе.
         */
        OgnelissDialog(
            onDismissRequest = { },
            title = stringResource(R.string.subscriber_export),
            content = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Spacer(Modifier.width(Space.l))
                    Text(stringResource(R.string.subscriber_export_progress))
                }
            },
            confirmButton = { }
        )
    }
}

/** Выбор номера для звонка, когда номеров несколько. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardCallPicker(
    vm: DialerViewModel,
    state: UiState,
    group: CallLogGroup,
    writeSheetOpenState: MutableState<Boolean>,
    callPickerOpenState: MutableState<Boolean>,
    callNumberOptions: List<com.ogneliss.dialer.ui.components.NumberOption>,
    pickedNumberState: MutableState<String?>
) {
    var writeSheetOpen by writeSheetOpenState
    var callPickerOpen by callPickerOpenState
    if (callPickerOpen) {
        com.ogneliss.dialer.ui.components.NumberPickerSheet(
            title = group.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(group.number),
            numbers = callNumberOptions,
            sims = state.sims,
            onCall = { number, slot -> callPickerOpen = false; vm.call(number, slot) },
            onSms = { number -> callPickerOpen = false; vm.openSms(number) },
            onMessenger = { callPickerOpen = false; writeSheetOpen = true },
            onChooseSmsSim = if (state.sims.size > 1) {
                { number -> callPickerOpen = false; vm.chooseSim(number, DialerViewModel.SimAction.SMS) }
            } else null,
            onPick = { number -> callPickerOpen = false; pickedNumberState.value = number },
            onDismiss = { callPickerOpen = false }
        )
    }
}

/** «Написать»: SMS и мессенджеры. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardWriteSheet(
    vm: DialerViewModel,
    state: UiState,
    ownContact: com.ogneliss.dialer.data.Contact?,
    group: CallLogGroup,
    knownContactId: Long?,
    messengerLinksState: State<List<ContactMessengers.Link>>,
    byNumberMessengersState: State<List<SwipeAction>>,
    writeSheetOpenState: MutableState<Boolean>
) {
    var writeSheetOpen by writeSheetOpenState
    // Контекст приложения — свой, а не параметром: Context для Compose неустойчив (объект тот же)
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val messengerLinks by messengerLinksState
    val byNumberMessengers by byNumberMessengersState
    if (writeSheetOpen) {
        WriteSheet(
            numbers = remember(state.contacts, knownContactId, group.number, ownContact) {
                (ownContact ?: state.contacts.firstOrNull { it.id == knownContactId })
                    ?.numbers?.map { it.value }?.distinct()
                    ?.ifEmpty { null } ?: listOf(group.number)
            },
            links = messengerLinks,
            onSms = { number -> writeSheetOpen = false; vm.openSms(number) },
            onSmsChooseSim = if (state.sims.size > 1) {
                // Имя — из книги по номеру (chooseSim): заголовок карточки объявлен ниже
                { number -> writeSheetOpen = false; vm.chooseSim(number, DialerViewModel.SimAction.SMS) }
            } else null,
            onMessenger = { link ->
                writeSheetOpen = false
                ContactMessengers.open(appContext, link)
            },
            onDismiss = { writeSheetOpen = false },
            byNumber = byNumberMessengers,
            byNumberTarget = group.number,
            onMessengerByNumber = { kind ->
                writeSheetOpen = false
                ExternalApps.messengerByNumber(appContext, kind, group.number)
            }
        )
    }
}

/** Выбор времени напоминания. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardReminderPicker(
    vm: DialerViewModel,
    reminderFor: CallLogGroup?,
    pendingReminderAtState: MutableState<Long?>
) {
    var pendingReminderAt by pendingReminderAtState
    reminderFor?.let { target ->
        ReminderDialog(
            // У номера не из книги имя в группе — пустая строка, а не null
            displayName = target.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(target.number),
            onPick = { at -> vm.remindAt(target.number, target.displayName, at) },
            onCustom = { at ->
                vm.dismissReminderRequest()
                pendingReminderAt = at
            },
            onDismiss = { vm.dismissReminderRequest() }
        )
    }
}

/** Подтверждение напоминания на выбранное время. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardReminderConfirm(
    vm: DialerViewModel,
    group: CallLogGroup,
    pendingReminderAtState: MutableState<Long?>
) {
    var pendingReminderAt by pendingReminderAtState
    pendingReminderAt?.let { at ->
        ReminderTimeDialog(
            displayName = group.displayName?.takeIf { it.isNotBlank() }
                ?: PhoneFormatter.format(group.number),
            initialMillis = at,
            onSave = { chosen ->
                vm.scheduleReminderAt(group.number, group.displayName, chosen)
                pendingReminderAt = null
            },
            onDismiss = { pendingReminderAt = null }
        )
    }
}

/** Фото контакта во весь экран. (2.9.20: вынесено из SubscriberScreen.) */
@Composable
internal fun CardPhotoViewer(
    title: String,
    photoViewerState: MutableState<String?>
) {
    var photoViewer by photoViewerState
    photoViewer?.let { uri ->
        com.ogneliss.dialer.ui.components.PhotoViewerDialog(
            uri = uri,
            title = title,
            onDismiss = { photoViewer = null }
        )
    }
}
