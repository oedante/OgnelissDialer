package com.ogneliss.dialer.ui.navigation

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import androidx.navigation.compose.composable
import com.ogneliss.dialer.ui.screens.BlockListScreen
import com.ogneliss.dialer.ui.screens.SpamProtectionScreen
import com.ogneliss.dialer.ui.screens.SpeedDialScreen
import com.ogneliss.dialer.ui.screens.StatsScreen
import com.ogneliss.dialer.ui.screens.SwipeTuningScreen
import com.ogneliss.dialer.ui.screens.PinnedContactsScreen
import com.ogneliss.dialer.ui.screens.ExternalLookupScreen
import androidx.navigation.NavGraphBuilder

/**
 * ЭКРАНЫ-ИНСТРУМЕНТЫ ИЗ НАСТРОЕК И МЕНЮ (2.9.16, техдолг, этап 3: из RootScreen):
 * списки блокировки и спам, правила SIM, закреплённые, конструктор панели,
 * колонка справа, инструменты меню, папки, свайпы, копия, статистика, быстрый набор.
 */
internal fun NavGraphBuilder.toolRoutes(r: RootRoutes): Unit = with(r) {
    val settings by settingsState

    composable("external_lookup") {
        ExternalLookupScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    // «SIM по шаблону номера» (2.9.23): тот же экран «Правила номеров», сразу на правилах исходящих
    composable("sim_rules") {
        BlockListScreen(vm = vm, onBack = { nav.popBackStack() }, focusOutgoing = true)
    }

    composable("spam_sim2") {
        com.ogneliss.dialer.ui.screens.SpamSim2Screen(vm = vm, onBack = { nav.popBackStack() })
    }

    composable("pinned") {
        PinnedContactsScreen(
            vm = vm,
            onBack = { nav.popBackStack() },
            // Выбор идёт через тот же экран контактов: заводить
            // второй список ради одной задачи означало бы
            // поддерживать два поиска и две группировки
            onAddFromContacts = { nav.navigate("contacts?pick=pin") }
        )
    }

    /*
     * Конструктор нижней панели (2.9.2): какие разделы на каких местах.
     * Сохраняется сразу — панель под настройками уже другая, когда
     * человек вернётся. Порядок по умолчанию зависит от роли SMS
     * (PanelSlots.defaults), поэтому экрану нужен тот же smsDefault.
     */
    composable("panel_slots") {
        val slotsScope = rememberCoroutineScope()
        com.ogneliss.dialer.ui.settings.PanelSlotsScreen(
            slots = panelSlots,
            savedOwn = vm.prefs.panelSlotsOwn.collectAsStateWithLifecycle(null).value,
            smsDefault = com.ogneliss.dialer.sms.SmsRole.isDefault(androidx.compose.ui.platform.LocalContext.current),
            onPlace = { index, item ->
                val next = com.ogneliss.dialer.settings.PanelSlots.place(panelSlots, index, item)
                slotsScope.launch { vm.prefs.setPanelSlots(next) }
            },
            onReset = { slotsScope.launch { vm.prefs.resetPanelSlots() } },
            onApply = { set -> slotsScope.launch { vm.prefs.setPanelSlots(set) } },
            onBack = { nav.popBackStack() },
            // 2.9.3: «Инструменты меню»
            onOpenMenuTools = { nav.navigate("menu_tools") },
            // 2.9.9: порядок и показ колонки справа (лёжа и на планшете)
            onOpenRailItems = { nav.navigate("rail_items") }
        )
    }

    /*
     * «Колонка справа» (2.9.9, автор: «боковую панель тоже желательно
     * настраивать — порядок, отображение»): тем же экраном, что папки
     * и «Инструменты меню». Первый пункт — у кнопки действия; «Журнал»
     * не скрыть, как на нижней панели. Разбор — RailItem.
     */
    composable("rail_items") {
        val railScope = rememberCoroutineScope()
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.rail_items_title),
            folders = com.ogneliss.dialer.ui.screens.RailItem.items(),
            raw = settings.railItems,
            onSave = { v -> railScope.launch { vm.prefs.setRailItems(v) } },
            onBack = { nav.popBackStack() },
            fixed = com.ogneliss.dialer.ui.screens.RailItem.FIXED,
            // Порядок — как на самой колонке: «Меню» сверху, первый пункт — над кнопкой действия (2.11.14)
            bottomUp = true,
            top = R.string.bar_menu to com.ogneliss.dialer.ui.theme.OgnelissIcons.Menu,
            bottom = R.string.bar_center_dial to com.ogneliss.dialer.ui.theme.OgnelissIcons.Dialpad
        )
    }

    /*
     * «Инструменты меню» (2.9.3, автор: «как сейчас раздел папок»; с 2.12.0 по умолчанию —
     * без разделов нижней панели): порядок и показ строк — тем же экраном, что папки.
     * Обязательной строки нет; раздел, которого нет на нижней панели,
     * помечен — выключив его здесь, человек убирает его совсем.
     */
    composable("menu_tools") {
        val toolsScope = rememberCoroutineScope()
        val offPanel = stringResource(R.string.menu_tool_off_panel)
        val onPanel = com.ogneliss.dialer.ui.screens.MenuTool.onPanel(panelSlots)
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.menu_tools_title),
            folders = com.ogneliss.dialer.ui.screens.MenuTool.items(),
            raw = settings.menuTools,
            onSave = { v -> toolsScope.launch { vm.prefs.setMenuTools(v) } },
            onBack = { nav.popBackStack() },
            fixed = com.ogneliss.dialer.ui.screens.MenuTool.NO_FIXED,
            defaults = com.ogneliss.dialer.ui.screens.MenuTool.defaults(onPanel),
            note = { key ->
                val section = com.ogneliss.dialer.ui.screens.MenuTool.valueOf(key).section
                if (section != null && section !in onPanel) offPanel else null
            }
        )
    }

    // Папки SMS (2.2.0): порядок и показ вкладок
    composable("sms_folders") {
        com.ogneliss.dialer.ui.conversation.SmsFoldersScreen(onBack = { nav.popBackStack() })
    }

    /*
     * Папки журнала и контактов (2.5.0–2.9.35): порядок и показ — экраны убраны вместе
     * с «Папками» меню (2.9.36: дублировали фильтры). Порядок папок SMS — в настройках SMS:
     * по нему идут варианты шторки «Фильтры» в SMS.
     */

    composable("swipe_tuning") {
        SwipeTuningScreen(vm = vm, onBack = { nav.popBackStack() })
    }


    composable("stats") {
        StatsScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    composable("speeddial") {
        SpeedDialScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    // «Правила номеров» (2.9.23): белый и чёрный списки, карта для исходящих — одно место
    composable("blocklists") {
        BlockListScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    // Сводка по слоям защиты от спама
    composable("spam") {
        SpamProtectionScreen(
            vm = vm,
            onBack = { nav.popBackStack() },
            onOpenLists = { nav.navigate("blocklists") }
        )
    }
}
