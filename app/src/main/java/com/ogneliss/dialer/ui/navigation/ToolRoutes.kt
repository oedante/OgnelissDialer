package com.ogneliss.dialer.ui.navigation

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.ogneliss.dialer.ui.components.toSection
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import androidx.navigation.compose.composable
import com.ogneliss.dialer.ui.screens.BlockListScreen
import com.ogneliss.dialer.ui.screens.SpamProtectionScreen
import com.ogneliss.dialer.ui.screens.SpeedDialScreen
import com.ogneliss.dialer.ui.screens.BackupScreen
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
            customized = com.ogneliss.dialer.settings.PanelSlots.parse(settings.panelSlots) != null,
            onPlace = { index, item ->
                val next = com.ogneliss.dialer.settings.PanelSlots.place(panelSlots, index, item)
                slotsScope.launch { vm.prefs.setPanelSlots(next) }
            },
            onReset = { slotsScope.launch { vm.prefs.resetPanelSlots() } },
            onBack = { nav.popBackStack() },
            // 2.9.3: разделы справа (проба) и «Инструменты меню»
            side = settings.panelSide,
            onSideChange = { v -> slotsScope.launch { vm.prefs.setPanelSide(v) } },
            onOpenMenuTools = { nav.navigate("menu_tools") },
            // 2.9.9: порядок и показ колонки справа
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
        val nearAction = stringResource(R.string.rail_items_near_action)
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.rail_items_title),
            folders = com.ogneliss.dialer.ui.screens.RailItem.items(),
            raw = settings.railItems,
            onSave = { v -> railScope.launch { vm.prefs.setRailItems(v) } },
            onBack = { nav.popBackStack() },
            fixed = com.ogneliss.dialer.ui.screens.RailItem.FIXED,
            // Первый видимый — сразу над кнопкой действия: подсказка, откуда счёт
            note = { key ->
                nearAction.takeIf {
                    com.ogneliss.dialer.ui.screens.RailItem.visible(settings.railItems).firstOrNull()?.name == key
                }
            }
        )
    }

    /*
     * «Инструменты меню» (2.9.3, автор: «как сейчас раздел папок; по умолчанию
     * всё включено»): порядок и показ строк — тем же экраном, что папки.
     * Обязательной строки нет; раздел, которого нет на нижней панели,
     * помечен — выключив его здесь, человек убирает его совсем.
     */
    composable("menu_tools") {
        val toolsScope = rememberCoroutineScope()
        val offPanel = stringResource(R.string.menu_tool_off_panel)
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.menu_tools_title),
            folders = com.ogneliss.dialer.ui.screens.MenuTool.items(),
            raw = settings.menuTools,
            onSave = { v -> toolsScope.launch { vm.prefs.setMenuTools(v) } },
            onBack = { nav.popBackStack() },
            fixed = com.ogneliss.dialer.ui.screens.MenuTool.NO_FIXED,
            note = { key ->
                val section = com.ogneliss.dialer.ui.screens.MenuTool.valueOf(key).section
                val onPanel = section != null && panelSlots.any {
                    it != com.ogneliss.dialer.settings.PanelSlot.MENU && it.toSection() == section
                }
                if (section != null && !onPanel) offPanel else null
            }
        )
    }

    // Папки SMS (2.2.0): порядок и показ вкладок
    composable("sms_folders") {
        com.ogneliss.dialer.ui.conversation.SmsFoldersScreen(onBack = { nav.popBackStack() })
    }

    // Папки журнала и контактов (2.5.0): порядок и показ — как у SMS (MenuFoldersScreen)
    composable("journal_folders") {
        val raw by vm.prefs.journalFolders.collectAsStateWithLifecycle(null)
        val folderScope = rememberCoroutineScope()
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.journal_folders_title),
            folders = com.ogneliss.dialer.ui.screens.journalFolderItems(),
            raw = raw,
            onSave = { v -> folderScope.launch { vm.prefs.setJournalFolders(v) } },
            onBack = { nav.popBackStack() }
        )
    }
    composable("contact_folders") {
        val raw by vm.prefs.contactFolders.collectAsStateWithLifecycle(null)
        val folderScope = rememberCoroutineScope()
        com.ogneliss.dialer.ui.screens.MenuFoldersScreen(
            title = stringResource(R.string.contact_folders_title),
            folders = com.ogneliss.dialer.ui.screens.CONTACT_FOLDERS.map { (f, label, icon) -> Triple(f.name, label, icon) },
            raw = raw,
            onSave = { v -> folderScope.launch { vm.prefs.setContactFolders(v) } },
            onBack = { nav.popBackStack() }
        )
    }

    composable("swipe_tuning") {
        SwipeTuningScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    composable("backup") {
        BackupScreen(vm = vm, onBack = { nav.popBackStack() })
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
