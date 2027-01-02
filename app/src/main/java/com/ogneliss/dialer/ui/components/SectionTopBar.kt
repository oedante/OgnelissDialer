package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * ШАПКА РАЗДЕЛА — КАК ШАПКА ЛЕНТЫ В OGNELISS MAIL (2.2.1).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 11.11.2026: «за референс UI возьмём Ogneliss Mail… хочется, чтобы
 * эти два приложения были полностью похожи по UI и организации элементов
 * и данных». В почте над лентой — шапка: слева название открытой папки
 * и строка под ним, справа — поиск, фильтр и «⋮» с действиями над списком;
 * меню с папками — отдельно, нижней кнопкой «Меню».
 *
 * В диалере шапки не было с 1.6.0 («заголовок отвечал на вопрос, который
 * возникает редко»): поиск, фильтры и действия над списком лежали плитками
 * в «Ещё» вперемешку с настройками и заметками. Теперь раскладка та же,
 * что в почте:
 * • шапка — что открыто (раздел, папка SMS) и действия над ЭТИМ списком;
 * • «Меню» внизу — куда перейти (папки, инструменты, настройки).
 *
 * ── Что не как в почте ─────────────────────────────────────────────────────
 * Поле поиска открывается внизу, над клавиатурой: в журнале поиск —
 * продолжение набора номера. 2.4.0 (автор): значков поиска и фильтра
 * в шапке больше нет — поиск пилюлей вверху «Меню», фильтры — папками
 * и строкой «Фильтры» там же. В шапке — название и «⋮».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SectionTopBar(
    title: String,
    /** Строка под названием: что отобрано (фильтр, папка); null — одной строкой. */
    subtitle: String? = null,
    /** Действия над списком — в «⋮»; пусто — кнопки нет. */
    menu: List<TopBarMenuItem> = emptyList(),
    /**
     * «Меню» первым пунктом «⋮» (2.9.2, автор: «Меню пусть будет и в панели
     * и в Ещё сверху»): «Меню» можно убрать с нижней панели конструктором
     * (PanelSlots), и боковая панель тогда открывается отсюда. null — пункта нет.
     */
    onOpenMenu: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    val menuLabel = stringResource(R.string.bar_menu)
    /*
     * РАЗДЕЛЫ СПРАВА (2.9.6, автор: «кнопку меню перенести наверх и объединить
     * с „Ещё“»): вместо «⋮» — одна кнопка «Меню» (три полоски); пункты «⋮»
     * уходят в само меню частью «Действия» (SideRailState.listActions).
     */
    val sideRail = LocalSideRail.current
    if (sideRail != null && onOpenMenu != null) {
        val owner = remember { Any() }
        androidx.compose.runtime.SideEffect { sideRail.publishList(owner, menu) }
        androidx.compose.runtime.DisposableEffect(sideRail, owner) { onDispose { sideRail.withdrawList(owner) } }
    }
    // Режим колонки: «⋮» и «Меню» в шапке нет — меню на колонке, пункты «⋮» в нём (2.9.8)
    val sideMenuOpen = if (sideRail != null) onOpenMenu else null
    val items = when {
        sideMenuOpen != null -> emptyList()
        // «Меню» уже на нижней панели, а других пунктов нет — «⋮» с одним «Меню» лишний (2.11.14)
        onOpenMenu == null || (menu.isEmpty() && com.ogneliss.dialer.settings.PanelSlot.MENU in LocalPanelSlots.current) -> menu
        else -> listOf(TopBarMenuItem(OgnelissIcons.Menu, menuLabel, onClick = onOpenMenu)) + menu
    }
    /*
     * Телефон лёжа и клавиатура ввода (поиск): без шапки (2.11.14). Над клавиатурой остаётся
     * около 160 dp — шапка и поле поиска занимали их целиком, результатам места не было.
     */
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    if (com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.isShort && WindowInsets.isImeVisible) {
        Spacer(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)))
        return
    }
    TopAppBar(
        title = {
            Column {
                /*
                 * Заголовок экрана — как на всех экранах (2.4.0, единый вид):
                 * одной строкой — titleLarge, как «Настройки»; с подписью ниже —
                 * titleMedium (две строки в той же высоте шапки), как
                 * в шапке ленты почты. Было: всегда titleMedium — «Журнал»
                 * выглядел мельче соседних «Настройки» и «Архив».
                 *
                 * 2.12.4, «Малахит»: название корневого раздела — крупно (28 sp), видно, где ты,
                 * не читая. С подписью и при шрифте крупнее 130 % — прежние: шапка не растёт.
                 */
                Text(
                    title,
                    style = when {
                        subtitle != null -> MaterialTheme.typography.titleMedium
                        androidx.compose.ui.platform.LocalDensity.current.fontScale > ROOT_TITLE_FONT -> MaterialTheme.typography.titleLarge
                        else -> MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        actions = {
            // 2.9.8: в режиме колонки «Меню» — на самой колонке (SideSectionRail), в шапке его нет
            if (items.isNotEmpty()) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(OgnelissIcons.MoreVert, contentDescription = stringResource(R.string.topbar_list_actions))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        ScaledSheetContent {
                            items.forEach { item ->
                                val color = if (item.destructive) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurface
                                // Пункт меню — как строка меню «Папки» и меню почты: bodyLarge, значок
                                // onSurfaceVariant, необратимое — цветом ошибки (2.4.0)
                                DropdownMenuItem(
                                    text = { Text(item.label, color = color, style = MaterialTheme.typography.bodyLarge) },
                                    leadingIcon = {
                                        Icon(
                                            item.icon, contentDescription = null,
                                            tint = if (item.destructive) color else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = { menuOpen = false; item.onClick() },
                                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight)
                                )
                            }
                        }
                    }
                }
            }
        },
        // Высота шапки почты — 56 dp (у Material 3 по умолчанию 64)
        expandedHeight = BAR_HEIGHT,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

/** Пункт «⋮» шапки: действие над списком раздела. */
internal class TopBarMenuItem(
    val icon: ImageVector,
    val label: String,
    /** Необратимое (очистить журнал) — цветом ошибки. */
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/** До какого шрифта название раздела крупное: дальше 28 sp в шапку 56 dp не помещается. */
private const val ROOT_TITLE_FONT = 1.3f

/** Высота шапки — как AppBar почты. */
private val BAR_HEIGHT = 56.dp
