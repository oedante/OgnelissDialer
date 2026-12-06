package com.ogneliss.dialer.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.MainSection

/**
 * ПЕРЕХОДЫ РАЗДЕЛА-СПИСКА (2.9.2).
 *
 * «Заметки» и «Напоминания» стали разделами нижней панели (конструктор,
 * PanelSlots; автор: «контакты, смс, меню, заметки, напоминания можно
 * добавить или убрать из нижней панели»). Было (до 2.9.1): отдельные экраны
 * со стрелкой «назад» и одним полем поиска внизу. Теперь у них та же панель
 * и то же «Меню», что у журнала, SMS и контактов, — а значит, и те же
 * переходы. Набор один на оба раздела, чтобы они не разошлись.
 */
internal class SectionLinks(
    val onOpenSection: (MainSection) -> Unit = {},
    /** Клавиатура набора — в журнале (DialerViewModel.requestDialpad). */
    val onOpenDialpad: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenHelp: () -> Unit = {},
    val onFakeCall: () -> Unit = {},
    /** «Мой контакт» — своя карточка (OWN_CARD_KEY). */
    val onOpenOwnCard: () -> Unit = {}
)

/**
 * «Меню» раздела заметок или напоминаний — та же боковая панель, что
 * в журнале, SMS и контактах (OverflowMenu): «Мой контакт», псевдозвонок,
 * разделы (что показывать — «Инструменты меню», MenuTool), «Приложение» и поиск.
 */
@Composable
internal fun SectionMenu(
    vm: DialerViewModel,
    expanded: Boolean,
    onDismiss: () -> Unit,
    links: SectionLinks,
    /** Раздел, чьё это меню: его строки в «Инструментах» нет (2.9.3). */
    current: MainSection,
    onSearch: (() -> Unit)?,
    /**
     * «Фильтры» у поиска (отбор напоминаний по сроку, 2.9.36; был «Папками» над
     * инструментами). null — кнопки нет (заметки).
     */
    onFilters: (() -> Unit)? = null,
    /** 1 — открыт отбор (метка на кнопке), 0 — «Все». */
    filtersCount: Int = 0
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val ownContact = rememberOwnContactEntry(vm, state.contacts, links.onOpenOwnCard)
    OverflowMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        settings = settings,
        ownNumber = ownContact.number,
        ownPhotoUri = ownContact.photoUri,
        onOwnNumber = { onDismiss(); ownContact.open() },
        onThemeToggle = {
            vm.setChoice(
                "theme",
                if (settings.theme == ThemeMode.DARK) ThemeMode.LIGHT.name else ThemeMode.DARK.name
            )
            onDismiss()
        },
        onSettings = { onDismiss(); links.onOpenSettings() },
        onFakeCall = { onDismiss(); links.onFakeCall() },
        onNotes = if (current == MainSection.NOTES) null else {
            { onDismiss(); links.onOpenSection(MainSection.NOTES) }
        },
        onReminders = if (current == MainSection.REMINDERS) null else {
            { onDismiss(); links.onOpenSection(MainSection.REMINDERS) }
        },
        onMessages = { onDismiss(); links.onOpenSection(MainSection.MESSAGES) },
        onContacts = { onDismiss(); links.onOpenSection(MainSection.CONTACTS) },
        onHelp = { onDismiss(); links.onOpenHelp() },
        onSearch = onSearch?.let { search -> { onDismiss(); search() } },
        onFilters = onFilters?.let { open -> { onDismiss(); open() } },
        filtersCount = filtersCount
    )
}
