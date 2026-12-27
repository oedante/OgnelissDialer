package com.ogneliss.dialer.ui.conversation

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ПАНЕЛЬ СМАЙЛОВ ПОД СТРОКОЙ ВВОДА (2.11.6).
 *
 * Открывается кнопкой со смайлом в поле, на месте клавиатуры и её высоты
 * (ComposeBar): лента не прыгает. Сверху — разделы значками (касание —
 * к разделу) и «Стереть»; ниже — сетка. Первым — «Недавние»: выбранные
 * смайлы запоминаются в настройках (Prefs.recentEmoji), последний — первым,
 * до 32 штук. Касание смайла вставляет его в место курсора, панель
 * остаётся открытой: смайлы обычно ставят по нескольку.
 *
 * Что рисует шрифт телефона — решает Paint.hasGlyph, один раз при открытии,
 * не в главном потоке. Набор — EmojiCatalog.
 */
@Composable
internal fun EmojiPanel(
    recent: List<String>,
    onPick: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sections by produceState<List<Pair<EmojiCatalog.Section, List<String>>>>(emptyList()) {
        value = withContext(Dispatchers.Default) {
            val paint = android.graphics.Paint()
            EmojiCatalog.Section.entries
                .map { section -> section to EmojiCatalog.of(section).filter { paint.hasGlyph(it) } }
                .filter { it.second.isNotEmpty() }
        }
    }
    // Разделы ленты по порядку: «Недавние» (если есть) и остальные; индекс заголовка — для перехода
    val groups: List<Pair<SectionTab, List<String>>> = remember(recent, sections) {
        val out = ArrayList<Pair<SectionTab, List<String>>>()
        if (recent.isNotEmpty()) out += SectionTab.Recent to recent
        sections.forEach { (section, list) -> out += SectionTab.Of(section) to list }
        out
    }
    val headerIndex: List<Int> = remember(groups) {
        var index = 0
        groups.map { (_, list) -> index.also { index += 1 + list.size } }
    }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val active by remember(headerIndex) {
        derivedStateOf { headerIndex.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            groups.forEachIndexed { i, (tab, _) ->
                PanelButton(
                    icon = tab.icon,
                    label = stringResource(tab.titleRes),
                    selected = i == active,
                    onClick = { scope.launch { grid.scrollToItem(headerIndex[i]) } },
                    modifier = Modifier.weight(1f)
                )
            }
            PanelButton(
                icon = OgnelissIcons.Backspace,
                label = stringResource(R.string.emoji_backspace),
                selected = null,
                onClick = onBackspace,
                modifier = Modifier.weight(1f)
            )
        }
        com.ogneliss.dialer.ui.components.OgnelissDivider()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(EMOJI_CELL),
            state = grid,
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = Space.xs)
        ) {
            groups.forEach { (tab, list) ->
                item(key = "h:${tab.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    Text(
                        stringResource(tab.titleRes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Space.s, top = Space.s, bottom = Space.xs)
                    )
                }
                items(list, key = { "${tab.key}:$it" }, contentType = { "emoji" }) { emoji ->
                    Box(
                        Modifier
                            .height(EMOJI_CELL)
                            .clickable(role = Role.Button) { onPick(emoji) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}

/** Кнопка ряда разделов: значок, у открытого раздела — цветом акцента. */
@Composable
private fun PanelButton(
    icon: ImageVector,
    label: String,
    /** Открыт ли раздел; null — кнопка действия («Стереть»), а не вкладка. */
    selected: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier
) {
    Box(
        modifier
            .height(PANEL_TABS)
            .then(
                if (selected != null) Modifier.selectable(selected, role = Role.Tab, onClick = onClick)
                else Modifier.clickable(role = Role.Button, onClick = onClick)
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (selected == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(FlowUi.iconSizeInline)
        )
    }
}

/** Раздел панели: «Недавние» или раздел набора. */
private sealed interface SectionTab {
    val key: String
    val titleRes: Int
    val icon: ImageVector

    data object Recent : SectionTab {
        override val key: String = "recent"
        override val titleRes: Int = R.string.emoji_recent
        override val icon: ImageVector get() = OgnelissIcons.History
    }

    data class Of(val section: EmojiCatalog.Section) : SectionTab {
        override val key: String get() = section.name
        override val titleRes: Int
            get() = when (section) {
                EmojiCatalog.Section.SMILEYS -> R.string.emoji_smileys
                EmojiCatalog.Section.NATURE -> R.string.emoji_nature
                EmojiCatalog.Section.FOOD -> R.string.emoji_food
                EmojiCatalog.Section.ACTIVITIES -> R.string.emoji_activities
                EmojiCatalog.Section.TRAVEL -> R.string.emoji_travel
                EmojiCatalog.Section.OBJECTS -> R.string.emoji_objects
                EmojiCatalog.Section.SYMBOLS -> R.string.emoji_symbols
            }
        override val icon: ImageVector
            get() = when (section) {
                EmojiCatalog.Section.SMILEYS -> OgnelissIcons.Mood
                EmojiCatalog.Section.NATURE -> OgnelissIcons.Pets
                EmojiCatalog.Section.FOOD -> OgnelissIcons.Restaurant
                EmojiCatalog.Section.ACTIVITIES -> OgnelissIcons.SportsSoccer
                EmojiCatalog.Section.TRAVEL -> OgnelissIcons.DirectionsCar
                EmojiCatalog.Section.OBJECTS -> OgnelissIcons.Lightbulb
                EmojiCatalog.Section.SYMBOLS -> OgnelissIcons.Favorite
            }
    }
}

/** Клетка смайла — квадрат касания 48 dp. */
private val EMOJI_CELL = 48.dp

/** Ряд разделов — высота касания 48 dp. */
private val PANEL_TABS = 48.dp

/** Высота панели, пока клавиатура ещё не открывалась и её высота неизвестна. */
internal val EMOJI_PANEL_DEFAULT = 280.dp
