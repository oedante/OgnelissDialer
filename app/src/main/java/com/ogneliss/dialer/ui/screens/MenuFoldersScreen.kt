package com.ogneliss.dialer.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.components.SettingsActionRow
import com.ogneliss.dialer.ui.components.OgnelissCard
import com.ogneliss.dialer.ui.theme.Space
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.FolderOrder
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * ПАПКИ ЖУРНАЛА И КОНТАКТОВ — ПОРЯДОК И ПОКАЗ (2.5.0).
 *
 * Автор: «почему настройки панели только в SMS?». Экран — как у папок SMS
 * (SmsFoldersScreen): значок и название, стрелки «выше» и «ниже»,
 * переключатель показа. Первую папку («Все») не скрыть. Изменения — сразу,
 * меню перестраивается само. Открывается значком справа от «ПАПКИ» в «Меню».
 */
@Composable
internal fun MenuFoldersScreen(
    title: String,
    /** Все папки раздела: ключ, название, значок — в порядке по умолчанию. */
    folders: List<Triple<String, Int, ImageVector>>,
    raw: String?,
    onSave: (String) -> Unit,
    onBack: () -> Unit,
    /**
     * Строка, которую нельзя скрыть («Все»: иначе часть списка пропала бы из
     * виду). У «Инструментов» меню (2.9.3) такой нет — MenuTool.NO_FIXED.
     */
    fixed: String = folders.first().first,
    /** Порядок и показ, пока человек ничего не менял (2.11.15); null — всё показано. */
    defaults: String? = null,
    /** Пояснение под строкой («Нет на нижней панели», 2.9.3); null — без него. */
    note: @Composable (String) -> String? = { null },
    /**
     * Как на колонке справа (2.11.14): первый пункт — внизу, у кнопки действия. Было: список
     * сверху вниз, и «выше» двигало кнопку на колонке ниже.
     */
    bottomUp: Boolean = false,
    /** Неподвижные места над списком и под ним: подпись и значок («Меню», «Набор»). */
    top: Pair<Int, ImageVector>? = null,
    bottom: Pair<Int, ImageVector>? = null
) {
    val keys = folders.map { it.first }
    val order = FolderOrder.parse(raw?.takeIf { it.isNotBlank() } ?: defaults, keys, fixed)
    ScreenScaffold(title = title, onBack = onBack, pinnedTopBar = true) { pad ->
        // Все строки — одной карточкой: закреплённые места сверху и снизу — её края
        val count = order.size + (if (top != null) 1 else 0) + (if (bottom != null) 1 else 0)
        val before = if (top != null) 1 else 0
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(vertical = Space.m)) {
            top?.let { item(key = "fixed_top") { GroupedRow(GroupPosition.of(0, count)) { FixedRow(it) } } }
            itemsIndexed(if (bottomUp) order.asReversed() else order, key = { _, f -> f.first }) { at, (key, visible) ->
                val i = if (bottomUp) order.lastIndex - at else at
                val up = if (bottomUp) 1 else -1
                val folder = folders.first { it.first == key }
                val name = stringResource(folder.second)
                GroupedRow(GroupPosition.of(at + before, count)) { ListItem(
                    leadingContent = { Icon(folder.third, contentDescription = null) },
                    headlineContent = { Text(name) },
                    supportingContent = note(key)?.let { text -> { Text(text) } },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onSave(FolderOrder.encode(FolderOrder.move(order, i, up), fixed)) }, enabled = at > 0) {
                                Icon(OgnelissIcons.ArrowUpward, contentDescription = stringResource(R.string.a11y_folder_up, name))
                            }
                            IconButton(onClick = { onSave(FolderOrder.encode(FolderOrder.move(order, i, -up), fixed)) }, enabled = at < order.lastIndex) {
                                Icon(OgnelissIcons.ArrowDownward, contentDescription = stringResource(R.string.a11y_folder_down, name))
                            }
                            Switch(
                                checked = visible,
                                enabled = key != fixed,
                                // Без имени TalkBack говорил «Переключатель, включено» — не понять, чей
                                modifier = Modifier.semantics { contentDescription = name },
                                onCheckedChange = { on ->
                                    onSave(FolderOrder.encode(order.toMutableList().apply { this[i] = key to on }, fixed))
                                }
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET)
                ) }
            }
            bottom?.let { item(key = "fixed_bottom") { GroupedRow(GroupPosition.of(count - 1, count)) { FixedRow(it) } } }
            // Порядок по умолчанию — пустая строка (FolderOrder.parse); только когда есть что возвращать
            if (!raw.isNullOrBlank()) item(key = "reset") {
                Spacer(Modifier.height(Space.m))
                OgnelissCard {
                    SettingsActionRow(
                        title = stringResource(R.string.panel_slots_reset),
                        summary = null,
                        icon = OgnelissIcons.RestartAlt,
                        onClick = { onSave("") }
                    )
                }
                Spacer(Modifier.height(Space.l))
            }
        }
    }
}

/** Место, которое не двигается и не скрывается: «Меню» сверху колонки, кнопка действия снизу. */
@Composable
private fun FixedRow(place: Pair<Int, ImageVector>) {
    ListItem(
        leadingContent = { Icon(place.second, contentDescription = null) },
        headlineContent = { Text(stringResource(place.first)) },
        supportingContent = { Text(stringResource(R.string.rail_items_fixed)) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET)
    )
}
