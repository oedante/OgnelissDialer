package com.ogneliss.dialer.ui.screens

import androidx.compose.foundation.lazy.itemsIndexed
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.listCard
import com.ogneliss.dialer.ui.components.ListCards
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.ui.components.EmptyState
import com.ogneliss.dialer.ui.components.EmptyReason
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.ArchiveRules
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.SelectionTopBar
import com.ogneliss.dialer.ui.components.dragSelect
import com.ogneliss.dialer.ui.components.rememberSelectionState
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.listName
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * АРХИВ ЖУРНАЛА (2.1.0) — «Ещё» → «Архив».
 *
 * Просьба автора (07.11.2026): в режиме выбора журнала — «удалить
 * и архивировать». Было: убрать запись можно было только удалением
 * навсегда; стало — «В архив», а здесь архив можно разобрать: «Вернуть
 * из архива» или «Удалить» (то же удаление с «Отменить», что в журнале).
 *
 * Список нарочно простой: портрет, имя или номер, дата последнего вызова.
 * Касание отмечает строку — других действий у архива нет, и открывать
 * карточку отсюда незачем (она открывается из поиска журнала).
 *
 * Показываются архивные карточки из прочитанной части журнала (страницы
 * CallLogPager): очень старые появятся, когда журнал догрузится.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallArchiveScreen(vm: DialerViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val archivedIds by vm.callArchivedIds.collectAsStateWithLifecycle()
    val pendingDeletion by vm.pendingDeletion.collectAsStateWithLifecycle()
    // Удалённые с «Отменить» пропадают сразу, как в журнале
    val archived = remember(state.callLog, archivedIds, pendingDeletion) {
        state.callLog.filter { it.key !in pendingDeletion && ArchiveRules.isGroupArchived(it, archivedIds) }
    }
    val selection = rememberSelectionState<String>()
    fun selectedGroups(): List<CallLogGroup> = archived.filter { it.key in selection.selected }

    // «Назад» сперва снимает выбор, потом закрывает экран
    BackHandler(enabled = selection.isActive) { selection.clear() }

    /*
     * Свой Scaffold, а не ScreenScaffold: при выборе верхнюю строку
     * заменяет панель выбора (как в журнале), а ScreenScaffold строку
     * заголовка подменять не умеет. Отступ от часов — safeDrawing.
     */
    // Общий каркас (2.7.0): был свой Scaffold со своим цветом страницы и шапкой без отступа
    com.ogneliss.dialer.ui.components.ScreenScaffold(
        title = stringResource(R.string.archive_title),
        onBack = onBack,
        pinnedTopBar = true,
        topBarOverride = if (selection.isActive) {
            {
                SelectionTopBar(
                    count = selection.count,
                    onClose = { selection.clear() },
                    onSelectAll = { selection.selectAll(archived.map { it.key }) },
                    onUnarchive = {
                        vm.unarchiveGroups(selectedGroups())
                        selection.clear()
                    },
                    /*
                     * 2.1.0: без окна «Удалить N записей?» — то же удаление
                     * с «Отменить», что в журнале (правило автора 07.11.2026:
                     * где есть отмена, не спрашиваем). id остаются в архиве,
                     * и отмена возвращает запись сюда же.
                     */
                    onDelete = {
                        if (selection.count > 0) {
                            vm.deleteGroupsWithUndo(selectedGroups())
                            selection.clear()
                        }
                    }
                )
            }
        } else null
    ) { pad ->
        if (archived.isEmpty()) {
            // 2.7.0: общий пустой экран (была мелкая серая строка по центру, без значка)
            Box(Modifier.fillMaxSize().padding(pad)) {
                EmptyState(EmptyReason.NoArchive)
            }
        } else {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            ListCards {
            LazyColumn(
                // Выбор протягиванием по кружкам (2.1.3, DragSelect)
                Modifier.fillMaxSize().padding(pad)
                    .dragSelect(selection, listState) { it as? String },
                state = listState,
                contentPadding = PaddingValues(top = Space.s, bottom = Space.l)
            ) {
                // 2.1.0: без строки «Новый звонок вернёт запись в журнал» —
                // правило автора 07.11.2026, пояснений не показываем
                itemsIndexed(archived, key = { _, it -> it.key }, contentType = { _, _ -> "archived_call" }) { index, group ->
                    ArchivedCallRow(
                        position = GroupPosition.of(index, archived.size),
                        group = group,
                        selectionActive = selection.isActive,
                        selected = selection.isSelected(group.key),
                        onToggle = {
                            if (selection.isActive) selection.toggle(group.key) else selection.start(group.key)
                        }
                    )
                }
            }
            }
        }
    }
}

/** Строка архива: портрет (или кружок выбора), имя, номер и дата последнего вызова. */
@Composable
private fun ArchivedCallRow(
    position: GroupPosition,
    group: CallLogGroup,
    selectionActive: Boolean,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val title = group.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(group.number)
    val date = remember(group.lastDate) {
        DateUtils.formatDateTime(
            context, group.lastDate,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        )
    }
    // У контакта номер — во второй строке с датой; у номера без имени он уже в заголовке
    val subtitle = if (group.displayName.isNullOrBlank()) date else "${PhoneFormatter.format(group.number)} · $date"
    Column(Modifier.listCard(position)) {
        if (position == GroupPosition.MIDDLE || position == GroupPosition.LAST) {
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                RowDivider(Modifier.padding(start = Space.l + LocalAppearance.current.avatarSize + Space.m))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow
                )
                // Долгое нажатие — тоже выбор: в архиве оно не занято карточками
                .combinedClickable(onClick = onToggle, onLongClick = onToggle)
                .semantics { this.selected = selected }
                .padding(
                    horizontal = Space.l,
                    vertical = LocalAppearance.current.rowPadding(OgnelissTheme.surfaces.outlined)
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionActive) {
                com.ogneliss.dialer.ui.components.SelectionMark(selected)
            } else {
                RowAvatar(group.photoUri, name = group.displayName?.takeIf { group.contactId != null })
            }
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.listName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
