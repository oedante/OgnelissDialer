package com.ogneliss.dialer.ui.contactimport

import androidx.compose.material3.Icon
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.ContactImportRepository
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.contactedit.AccountGroup
import com.ogneliss.dialer.ui.contactedit.ContactAccountSheet
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.AppPermissions

/**
 * ИМПОРТ КОНТАКТОВ ИЗ ФАЙЛА .vcf (2.11.11; разбор — ContactImportRepository и
 * ContactImportViewModel).
 *
 * Сверху вниз: «Где сохранить» (как у нового контакта), строка «Контактов в файле»
 * с «Отметить все» / «Снять все», список визиток с отметками. Уже есть в контактах —
 * подписью вместо номера и без отметки. «Импортировать (N)» — в верхней панели, как
 * «Сохранить» у редактора. Пока идёт запись — ход записи; «Назад» в это время
 * не прерывает её (иначе половина файла осталась бы незаписанной без объяснений).
 */
@Composable
fun ContactImportScreen(
    onClose: () -> Unit,
    /** Одна визитка — в редактор (маршрут импорта заменяется им). */
    onOpenEditor: (number: String, name: String) -> Unit,
    /** Записали — показать контакты. */
    onOpenContacts: () -> Unit,
    /** Контакты добавлены — список перечитать. */
    onImported: () -> Unit,
    vm: ContactImportViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Шторка выбора аккаунта — та же, что у редактора нового контакта
    var accountSheet by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // Запись в контакты спрашивается только к «Импортировать»: просмотр файла
    // без разрешений работает (дубликаты тогда не ищутся — нечем читать)
    val askWrite = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.writePermissionResult(granted)
    }
    // Разовые события модели: одна визитка — в редактор; нужен запрос разрешения
    LaunchedEffect(Unit) {
        vm.events.collect { event ->
            when (event) {
                is ContactImportViewModel.Event.OpenEditor -> onOpenEditor(event.number, event.name)
                ContactImportViewModel.Event.AskWritePermission ->
                    askWrite.launch(android.Manifest.permission.WRITE_CONTACTS)
            }
        }
    }
    // Список контактов приложения перечитывается сразу, а не при следующем входе
    LaunchedEffect(state.phase) {
        if (state.phase == ContactImportViewModel.Phase.DONE && state.added > 0) onImported()
    }
    // Вернулись из настроек приложения — разрешение могли выдать
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.recheckPermission()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // Во время записи «Назад» не закрывает экран: запись не прервать на середине
    BackHandler(enabled = state.phase == ContactImportViewModel.Phase.IMPORTING) { }

    ScreenScaffold(
        title = stringResource(R.string.contact_import_title),
        onBack = { if (state.phase != ContactImportViewModel.Phase.IMPORTING) onClose() },
        tone = PageTone.LIST,
        pinnedTopBar = true,
        actions = {
            // «Импортировать (N)» — как «Сохранить» у редактора; ничего не отмечено — неактивна
            if (state.phase == ContactImportViewModel.Phase.READY) {
                TextButton(onClick = vm::start, enabled = state.canImport) {
                    Text(stringResource(R.string.contact_import_start, state.selected.size))
                }
            }
        }
    ) { pad ->
        val modifier = Modifier.padding(pad).fillMaxSize()
        when (state.phase) {
            ContactImportViewModel.Phase.LOADING -> Centered(modifier) {
                CircularProgressIndicator()
                Spacer(Modifier.height(Space.l))
                StateText(stringResource(R.string.contact_import_reading))
            }
            // Файл не открылся (нет доступа, битый) — нужны действия человека: показываем
            ContactImportViewModel.Phase.UNREADABLE -> Centered(modifier) {
                StateIcon(OgnelissIcons.Warning)
                StateText(stringResource(R.string.contact_import_unreadable))
            }
            ContactImportViewModel.Phase.EMPTY -> Centered(modifier) {
                StateIcon(OgnelissIcons.Person)
                StateText(stringResource(R.string.contact_import_empty))
            }
            // Запрет «Больше не спрашивать» — разрешение выдаётся только в настройках
            ContactImportViewModel.Phase.NO_PERMISSION -> Centered(modifier) {
                StateText(stringResource(R.string.contact_import_permission_text))
                Spacer(Modifier.height(Space.l))
                Button(onClick = { AppPermissions.openAppSettings(context) }) {
                    Text(stringResource(R.string.contact_import_permission_button))
                }
            }
            ContactImportViewModel.Phase.IMPORTING -> Centered(modifier) {
                StateText(stringResource(R.string.contact_import_progress, state.done, state.total))
                Spacer(Modifier.height(Space.l))
                LinearProgressIndicator(
                    progress = { if (state.total == 0) 0f else state.done.toFloat() / state.total },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xxl)
                )
            }
            ContactImportViewModel.Phase.DONE -> Centered(modifier) {
                StateText(stringResource(R.string.contact_import_done, state.added))
                Spacer(Modifier.height(Space.l))
                Button(onClick = onOpenContacts) { Text(stringResource(R.string.contact_import_open_contacts)) }
            }
            ContactImportViewModel.Phase.READY -> LazyColumn(modifier) {
                // «Где сохранить»: последний выбранный аккаунт, по умолчанию телефон
                item(key = "account") {
                    AccountGroup(state.account, onClick = { accountSheet = true })
                }
                // Имя файла, число визиток, «Отметить все» / «Снять все»
                item(key = "header") {
                    val all = state.selected.size == state.entries.size
                    Row(
                        Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s, top = Space.m),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            state.fileName?.let {
                                Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                stringResource(R.string.contact_import_count, state.entries.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { vm.selectAll(!all) }) {
                            Text(stringResource(if (all) R.string.contact_import_select_none else R.string.contact_import_select_all))
                        }
                    }
                }
                // Ключ — номер визитки в файле: по нему же она и записывается
                items(state.entries, key = { it.index }) { entry ->
                    EntryRow(entry, checked = entry.index in state.selected, onToggle = { vm.toggle(entry.index) })
                }
                item(key = "bottom") { Spacer(Modifier.height(Space.xxl)) }
            }
        }
    }

    if (accountSheet) {
        ContactAccountSheet(
            accounts = state.accounts,
            selected = state.account,
            onPick = { vm.chooseAccount(it); accountSheet = false },
            onDismiss = { accountSheet = false }
        )
    }
}

/** Состояние экрана без списка — по центру, с полями по краям. */
@Composable
private fun Centered(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.padding(Space.xxl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            content()
        }
    }
}

/** Значок пустого состояния — тем же видом, что EmptyState списков (2.11.14). */
@Composable
private fun StateIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.size(STATE_ICON))
    Spacer(Modifier.height(Space.l))
}

private val STATE_ICON = 56.dp

/** Текст состояния: чтение, ошибка, итог. */
@Composable
private fun StateText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

/** Визитка: отметка, имя, первый номер (или почта, организация) или «Уже есть в контактах». */
@Composable
private fun EntryRow(entry: ContactImportRepository.Entry, checked: Boolean, onToggle: () -> Unit) {
    val card = entry.card
    val more = card.phones.size - 1
    val detail = when {
        entry.duplicate -> stringResource(R.string.contact_import_duplicate)
        card.phones.isNotEmpty() -> card.phones.first().value + if (more > 0) " +$more" else ""
        card.emails.isNotEmpty() -> card.emails.first().value
        else -> card.company
    }
    // Касание по всей строке — как по отметке: в отметку на телефоне не попасть
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FlowUi.rowHeight)
            .toggleable(checked, role = Role.Checkbox) { onToggle() }
            .padding(start = Space.s, end = Space.l),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(Space.m))
        Spacer(Modifier.width(Space.s))
        Column(Modifier.weight(1f).padding(vertical = Space.s)) {
            Text(card.displayName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
