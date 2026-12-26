package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.theme.RowIcon
import com.ogneliss.dialer.ui.components.ActionIconButton
import com.ogneliss.dialer.ui.theme.listName
import androidx.compose.foundation.lazy.itemsIndexed
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.data.RemindersRepository
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.EmptyReason
import com.ogneliss.dialer.ui.components.CallLogSkeleton
import com.ogneliss.dialer.ui.components.EmptyState
import com.ogneliss.dialer.ui.components.ReminderTimeDialog
import com.ogneliss.dialer.ui.components.ReminderDialog
import com.ogneliss.dialer.ui.components.PanelCenter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import com.ogneliss.dialer.ui.components.withoutBottom
import com.ogneliss.dialer.ui.components.ListPanel
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.components.SectionTopBar
import androidx.activity.compose.BackHandler
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.util.PhoneFormatter
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/**
 * ЭКРАН НАПОМИНАНИЙ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ПОЧЕМУ ПОРЯДОК ЗДЕСЬ ДРУГОЙ, ЧЕМ В ЗАМЕТКАХ
 * ══════════════════════════════════════════════════════════════════════════
 * Заметки живут месяцами и ищутся по человеку — там алфавит. Напоминание
 * существует ради момента: важно не «кому», а «когда» и «что раньше».
 * Поэтому список идёт по времени срабатывания, а заголовки групп — дни.
 *
 * Ближайшие два дня названы словами: «Сегодня» и «Завтра». Дальше дата —
 * «через 4 дня» человек всё равно переводит в число, чтобы сверить
 * с планами.
 *
 * ── Чего здесь нет ─────────────────────────────────────────────────────────
 * Просроченных. Сработавшее напоминание удаляет свою запись, а те,
 * что сработали при выключенном телефоне, убираются при восстановлении.
 * Список показывает только предстоящее — иначе он копил бы историю,
 * которой никто не пользуется.
 */
@Composable
internal fun RemindersScreen(
    vm: DialerViewModel,
    onOpenCard: (String) -> Unit,
    /** Следующий экран карусели: снова журнал, круг замыкается. */
    onSwipeNext: (() -> Unit)? = null,
    /** Предыдущий: заметки. */
    onSwipePrevious: (() -> Unit)? = null,
    /** Переходы раздела (2.9.2): панель и «Меню», как у журнала и контактов. */
    links: SectionLinks = SectionLinks()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val reminders by vm.activeReminders.collectAsStateWithLifecycle()

    /** Поиск по имени и номеру: текста, как у заметки, здесь нет. */
    var search by remember { mutableStateOf("") }
    /** Поле поиска открыто — на месте кнопок панели (ListPanel, как в контактах). */
    var searching by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val closeSearch: () -> Unit = { searching = false; search = "" }
    BackHandler(enabled = searching, onBack = closeSearch)

    /**
     * Отбор по сроку: всё, сегодня, эта неделя.
     *
     * Дни здесь и так заголовками, но при двух десятках напоминаний
     * до «сегодня» приходится прокручивать. Отбор оставляет на экране
     * только то, что горит.
     */
    var days by remember { mutableStateOf(0) }

    /** Напоминание, время которого правят. */
    var editing by remember { mutableStateOf<RemindersRepository.Reminder?>(null) }

    /*
     * «Создать» в центре панели (2.9.11): номер — полем «Кому» (NumberPick), потом
     * те же окна, что из журнала: варианты срока (ReminderDialog), затем точное
     * время (ReminderTimeDialog) — промах виден до сохранения.
     */
    val pick = rememberNumberPick()
    val pickMatches = rememberPickMatches(pick, state.contacts)
    BackHandler(enabled = pick.open) { pick.close() }
    /** Номер и имя нового напоминания — пока выбирают срок. */
    var newFor by remember { mutableStateOf<Pair<String, String?>?>(null) }
    /** Номер, имя и выбранный срок — окно точного времени. */
    var newAt by remember { mutableStateOf<Triple<String, String?, Long>?>(null) }
    val onPicked: (String) -> Unit = { number ->
        pick.close()
        newFor = number to contactOfNumber(number, state.contacts)?.displayName
    }

    newFor?.let { (number, name) ->
        ReminderDialog(
            displayName = name ?: PhoneFormatter.format(number),
            onPick = { at ->
                vm.remindAt(number, name, at)
                newFor = null
            },
            onCustom = { at ->
                newFor = null
                newAt = Triple(number, name, at)
            },
            onDismiss = { newFor = null }
        )
    }
    newAt?.let { (number, name, at) ->
        ReminderTimeDialog(
            displayName = name ?: PhoneFormatter.format(number),
            initialMillis = at,
            onSave = { chosen ->
                vm.scheduleReminderAt(number, name, chosen)
                newAt = null
            },
            onDismiss = { newAt = null }
        )
    }

    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }
    val dayFormat = remember { DateFormat.getDateInstance(DateFormat.FULL) }

    val today = stringResource(R.string.reminders_today)
    val tomorrow = stringResource(R.string.reminders_tomorrow)

    /*
     * Группировка по дням.
     *
     * Ключ — номер календарного дня, а не разница в миллисекундах:
     * напоминание в 23:50 сегодня и в 00:10 завтра разделяют двадцать
     * минут, но это разные дни, и человек их так и делит.
     */
    val grouped = remember(reminders, today, tomorrow, search, days) {
        reminders
            .filter { days == 0 || daysUntil(it.atMillis) < days }
            .filter { reminder ->
                search.isBlank() ||
                    reminder.displayName?.contains(search, ignoreCase = true) == true ||
                    reminder.e164.contains(search)
            }
            .sortedBy { it.atMillis }.groupBy { reminder ->
            when (daysUntil(reminder.atMillis)) {
                0 -> today
                1 -> tomorrow
                else -> dayFormat.format(Date(reminder.atMillis))
            }
        }
    }

    /*
     * ОТБОР ПО СРОКУ — КНОПКОЙ «ФИЛЬТРЫ» В «МЕНЮ» (2.9.36), как в журнале, контактах
     * и SMS. Было: 2.7.0–2.9.1 — значок фильтра в шапке и шторка выбора; 2.9.2–2.9.35 —
     * «Папками» меню (автор, 06.12.2026: «уберём раздел „Папки“ — они полностью дублируют
     * фильтры»). Шапка — как у всех разделов (название и «⋮»), открытый отбор — названием.
     */
    val dayFolders = listOf(
        0 to R.string.contacts_all,
        1 to R.string.reminders_filter_today,
        7 to R.string.reminders_filter_week
    )
    var daysOpen by remember { mutableStateOf(false) }
    if (daysOpen) {
        com.ogneliss.dialer.ui.components.SingleChoiceSheet(
            options = dayFolders,
            current = days,
            onSelect = { days = it },
            onDismiss = { daysOpen = false }
        )
    }

    editing?.let { reminder ->
        ReminderTimeDialog(
            displayName = reminder.displayName ?: PhoneFormatter.format(reminder.e164),
            initialMillis = reminder.atMillis,
            onSave = { chosen ->
                vm.scheduleReminderAt(reminder.e164, reminder.displayName, chosen)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }

    // Лента под островом нижней панели — для размытия под ним (PanelIsland.kt)
    val panelBackdrop = rememberPanelBackdrop()
    ScreenScaffold(
        title = stringResource(R.string.nav_reminders),
        onBack = {},
        /*
         * РАЗДЕЛ НИЖНЕЙ ПАНЕЛИ (2.9.2) — разбор у NotesScreen: шапка раздела
         * с «⋮» («Меню»), внизу — поиск над кнопками панели и «Меню».
         */
        topBarOverride = {
            val folderLabel = dayFolders.firstOrNull { it.first == days && days != 0 }?.second
            // Пока выбирают номер — без шапки, как «Кому» в SMS
            if (!pick.open) SectionTopBar(
                title = stringResource(folderLabel ?: R.string.nav_reminders),
                subtitle = if (folderLabel != null) stringResource(R.string.nav_reminders) else null,
                onOpenMenu = { menuOpen = true }
            )
        },
        bottomBar = {
            WithPanelBackdrop(panelBackdrop) {
                val hint = stringResource(R.string.reminders_search_hint)
                if (pick.open) NumberPickBar(pick, pickMatches, R.string.reminders_new, onPicked)
                else ListPanel(
                    section = MainSection.REMINDERS,
                    // 2.9.11: в центре — «Создать» (новое напоминание), а не клавиатура набора
                    center = PanelCenter(OgnelissIcons.Add, R.string.reminders_new, R.string.bar_center_create) {
                        closeSearch()
                        pick.start()
                    },
                    onOpenSection = links.onOpenSection,
                    filterActive = days != 0,
                    onDialpad = links.onOpenDialpad,
                    searching = searching,
                    searchQuery = search,
                    searchHint = hint,
                    onSearchChange = { search = it },
                    onCloseSearch = closeSearch,
                    onMenu = { menuOpen = true },
                    onSwipeLeft = onSwipeNext,
                    onSwipeRight = onSwipePrevious,
                    onOpenSearch = { searching = true },
                    searchButtonLabel = hint,
                    menuContent = {
                        SectionMenu(
                            vm, menuOpen, { menuOpen = false }, links, MainSection.REMINDERS,
                            onSearch = { searching = true },
                            onFilters = { daysOpen = true },
                            filtersCount = if (days != 0) 1 else 0
                        )
                    }
                )
            }
        }
    ) { padding ->
        if (pick.open) {
            NumberPickList(
                pick = pick,
                state = state,
                matches = pickMatches,
                typedTitleRes = R.string.reminders_new_for_number,
                typedIcon = OgnelissIcons.Alarm,
                onPick = onPicked,
                modifier = Modifier.padding(padding).fillMaxSize()
            )
            return@ScreenScaffold
        }
        // Пока идёт первая загрузка — заглушка, а не «напоминаний нет»:
        // разбор в NotesScreen, здесь то же самое
        if (grouped.isEmpty() && state.loading && search.isBlank()) {
            CallLogSkeleton(Modifier.padding(padding))
            return@ScreenScaffold
        }

        if (grouped.isEmpty()) {
            EmptyState(
                reason = if (search.isNotBlank()) {
                    EmptyReason.NoSearchResults(search)
                } else {
                    EmptyReason.NoReminders
                },
                // «Сбросить поиск» под пустым результатом нет с 2.1.0 (разбор в EmptyState)
                // Отступы каркаса: иначе значок уходит под строку заголовка
                modifier = Modifier.padding(padding)
            )
            return@ScreenScaffold
        }

        /*
         * В ландшафте ширина ограничена.
         *
         * Строка «имя — заметка — две кнопки» на 900 dp растягивается
         * так, что кнопки уезжают к дальнему краю, а между ними
         * и текстом остаётся полэкрана пустоты. 560 dp — примерно
         * ширина телефона в портрете, то есть привычная длина строки.
         */
        // Шире телефона — список не растягивается во всю ширину.
        // Раньше смотрели на ориентацию, и раскрытая раскладушка
        // в портрете получала строки на всю ширину: разбор в WindowLayout
        val landscape = LocalWindowLayout.current.isWide

        // Снизу — без поля: лента уходит под остров панели (PanelIsland.kt, 13.12.2026)
        // и поднимает последнюю строку над ним внутренним отступом
        LazyColumn(
            Modifier
                .padding(padding.withoutBottom())
                .panelBackdropSource(panelBackdrop)
                .then(if (landscape) Modifier.widthIn(max = 560.dp) else Modifier),
            contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + Space.l)
        ) {
            grouped.forEach { (day, items) ->
                item(key = "day-$day") {
                    // Полоса раздела (сплошной список, 1.5.3)
                    SectionBand(day)
                }

                itemsIndexed(items, key = { _, r -> r.e164 }) { index, reminder ->
                    GroupedRow(GroupPosition.of(index, items.size)) {
                        ReminderListRow(
                            title = reminder.displayName?.takeIf { it.isNotBlank() }
                                ?: PhoneFormatter.format(reminder.e164),
                            time = timeFormat.format(Date(reminder.atMillis)),
                            onOpen = { onOpenCard(reminder.e164) },
                            onCall = { vm.call(reminder.e164) },
                            onEdit = { editing = reminder },
                            onDelete = { vm.cancelReminder(reminder.e164) },
                            onCallLongPress = if (state.sims.size > 1) {
                                { vm.chooseSim(reminder.e164, DialerViewModel.SimAction.CALL, reminder.displayName) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderListRow(
    title: String,
    time: String,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    /** Долгое нажатие на трубку — выбор SIM (1.8.0); null — одна карта. */
    onCallLongPress: (() -> Unit)? = null
) {
    Surface(
        onClick = onOpen,
        // Строка во всю ширину (сплошной список, 1.5.3)
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(start = Space.l, end = Space.xs, top = Space.s, bottom = Space.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                OgnelissIcons.Alarm,
                contentDescription = null,
                // Значок лишь обозначает строку — общий тон (RowIcon, 2.7.0), а не primary
                tint = RowIcon.tint()
            )

            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = Space.m)
            ) {
                Text(title, style = MaterialTheme.typography.listName, maxLines = 1)
                // Время без даты: дата уже написана заголовком группы,
                // повторять её в каждой строке значит тратить ширину
                // на известное
                Text(
                    time,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ActionIconButton(
                icon = OgnelissIcons.Call,
                contentDescription = stringResource(R.string.action_call),
                tint = com.ogneliss.dialer.util.LocalCallAvailability.current.callTint(com.ogneliss.dialer.ui.theme.CallGreen),
                onClick = onCall,
                onLongClick = onCallLongPress,
                onLongClickLabel = stringResource(R.string.a11y_choose_sim)
            )

            /*
             * Правка и удаление прямо в списке.
             *
             * Напоминание чаще переносят, чем звонят по нему: «перезвоню
             * не в три, а в пять». Ради этого открывать карточку значит
             * просить три лишних нажатия на каждый перенос.
             *
             * Удаление без подтверждения: потеря напоминания
             * не необратима — его ставят заново в два касания,
             * а лишнее окно на каждое снятие раздражает сильнее,
             * чем случайное удаление раз в месяц.
             */
            IconButton(
                onClick = onEdit,
                modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET)
            ) {
                Icon(
                    OgnelissIcons.Edit,
                    contentDescription = stringResource(R.string.action_edit)
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET)
            ) {
                Icon(
                    OgnelissIcons.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Сколько календарных дней до момента. */
private fun daysUntil(atMillis: Long): Int {
    fun startOfDay(millis: Long) = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val diff = startOfDay(atMillis) - startOfDay(System.currentTimeMillis())
    return (diff / (24L * 60 * 60 * 1000)).toInt()
}
