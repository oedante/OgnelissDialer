package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.ActionIconButton
import com.ogneliss.dialer.ui.theme.listName
import androidx.compose.foundation.lazy.itemsIndexed
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.EmptyReason
import com.ogneliss.dialer.ui.components.CallLogSkeleton
import com.ogneliss.dialer.ui.components.EmptyState
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import com.ogneliss.dialer.ui.components.withoutBottom
import com.ogneliss.dialer.ui.components.ListPanel
import com.ogneliss.dialer.ui.components.PanelCenter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.components.SectionTopBar
import androidx.activity.compose.BackHandler
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.NoteTeal
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ЭКРАН ЗАМЕТОК.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ ОТДЕЛЬНЫЙ ЭКРАН, ЕСЛИ ЕСТЬ ФИЛЬТР
 * ══════════════════════════════════════════════════════════════════════════
 * Фильтр «с заметкой» в журнале отвечает на вопрос «кому я звонил
 * и оставил запись». А заметки нужны иначе: человек помнит, что где-то
 * записал, когда привезут мебель, но не помнит, чей это был номер
 * и когда был звонок. Искать через журнал — значит сначала вспомнить
 * то, ради чего заметка и писалась.
 *
 * Здесь заметки — сами по себе: список по алфавиту, как в контактах,
 * без привязки ко времени звонка.
 *
 * ── Почему по первой букве, а не по дате изменения ─────────────────────────
 * По дате удобно тому, кто ищет последнее. Но заметки живут месяцами
 * («не отвечает после 18:00»), и по дате нужная уходит вниз тем дальше,
 * чем дольше она верна. Алфавит устойчив: человек помнит, к кому
 * относится запись, чаще, чем когда её сделал.
 */
@Composable
internal fun NotesScreen(
    vm: DialerViewModel,
    onOpenCard: (String) -> Unit,
    /** Следующий экран карусели: напоминания. */
    onSwipeNext: (() -> Unit)? = null,
    /** Предыдущий: контакты. */
    onSwipePrevious: (() -> Unit)? = null,
    /** Переходы раздела (2.9.2): панель и «Меню», как у журнала и контактов. */
    links: SectionLinks = SectionLinks()
) {
    val state by vm.state.collectAsStateWithLifecycle()

    /** Поиск идёт по имени, номеру и тексту самой заметки. */
    var search by remember { mutableStateOf("") }
    /** Поле поиска открыто — на месте кнопок панели (ListPanel, как в контактах). */
    var searching by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val closeSearch: () -> Unit = { searching = false; search = "" }
    BackHandler(enabled = searching, onBack = closeSearch)


    /** Номер, заметку которого правят. */
    var editing by remember { mutableStateOf<String?>(null) }

    /** «Создать» в центре панели (2.9.11): сперва номер — полем «Кому» (NumberPick). */
    val pick = rememberNumberPick()
    val pickMatches = rememberPickMatches(pick, state.contacts)
    BackHandler(enabled = pick.open) { pick.close() }
    val onPicked: (String) -> Unit = { number ->
        pick.close()
        // Заметка у номера уже есть — откроется она: заметка к номеру одна
        editing = PhoneFormatter.toE164(number).ifBlank { number }
    }

    /*
     * Заметки с именами и группировкой.
     *
     * Имя ищется среди контактов по номеру: заметка привязана к номеру,
     * а не к контакту, и у номера без имени заголовком становится
     * сам номер — по нему и сортируется.
     */
    val grouped = remember(state.notes, state.contacts, search) {
        val nameByNumber = buildMap {
            state.contacts.forEach { contact ->
                contact.numbers.forEach { put(it.e164, contact.displayName) }
            }
        }

        state.notes
            .filterValues { it.note.isNotBlank() }
            .map { (e164, note) ->
                NoteRow(
                    e164 = e164,
                    title = nameByNumber[e164] ?: PhoneFormatter.format(e164),
                    note = note.note,
                    tags = note.tags
                )
            }
            /*
             * Поиск по трём полям сразу.
             *
             * По имени ищут, когда помнят, к кому запись. По тексту —
             * когда помнят только её содержание: «мебель», «вторник».
             * Второе и есть главная причина, по которой этот экран
             * существует, поэтому текст заметки в поиске обязателен.
             */
            .filter { row ->
                search.isBlank() ||
                    row.title.contains(search, ignoreCase = true) ||
                    row.note.contains(search, ignoreCase = true) ||
                    row.e164.contains(search)
            }
            /*
             * ПОРЯДОК ПО ТЕКСТУ ЗАМЕТКИ, А НЕ ПО ИМЕНИ.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ
             * ══════════════════════════════════════════════════════════════
             * Сначала список был устроен как контакты: буква — имя.
             * Но сюда приходят не за человеком, а за записью: «где-то
             * я записал, когда привезут мебель». Имени человек в этот
             * момент не помнит — он помнит слово из заметки.
             *
             * Поэтому и буква группы, и порядок берутся из текста
             * заметки: «Замер мебели» ищется на «З», а не на «8 (918)».
             * Имя при этом никуда не девается, оно второй строкой.
             *
             * Знак «#» — для заметок, начинающихся не с буквы: цифры,
             * кавычки, смайлы. Он в конце списка: такие записи редки,
             * и держать их первыми значит отодвигать всё остальное.
             */
            .sortedBy { it.note.lowercase() }
            /*
             * Группы помеченных спамом больше нет: с 1.1.1 отметка живёт
             * отдельно от заметки (разбор в SpamMarkEntity), и на этом
             * экране только то, что человек написал себе. Помеченные
             * номера ищутся фильтром «Спам» в журнале.
             */
            .groupBy { row ->
                row.note.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#'
            }
            .toSortedMap(compareBy({ it == '#' }, { it }))
    }


    editing?.let { e164 ->
        val note = state.notes[e164]
        NoteEditorDialog(
            // 2.9.11: имя контакта, если номер в книге (новая заметка — номер из выбора)
            displayName = contactOfNumber(e164, state.contacts)?.displayName ?: PhoneFormatter.format(e164),
            initialNote = note?.note.orEmpty(),
            initialTags = note?.tags.orEmpty().toSet(),
            onSave = { text, tags ->
                vm.saveNote(e164, text, tags.toList())
                editing = null
            },
            onDismiss = { editing = null }
        )
    }

    /*
     * РАЗДЕЛ НИЖНЕЙ ПАНЕЛИ (2.9.2). Было (1.x–2.9.1): отдельный экран со
     * стрелкой «назад» и одним полем поиска внизу (SearchBottomBar, удалён). Теперь
     * «Заметки» можно поставить на панель (конструктор, PanelSlots), и экран —
     * такой же раздел, как контакты: шапка раздела с «⋮» («Меню»), внизу —
     * постоянное поле поиска над кнопками панели и «Меню» с переходами.
     */
    // Лента под островом нижней панели — для размытия под ним (PanelIsland.kt)
    val panelBackdrop = rememberPanelBackdrop()
    ScreenScaffold(
        title = stringResource(R.string.nav_notes),
        onBack = {},
        topBarOverride = {
            // Пока выбирают номер — без шапки, как «Кому» в SMS: экран занят подсказками
            if (!pick.open) {
                SectionTopBar(title = stringResource(R.string.nav_notes), onOpenMenu = { menuOpen = true })
            }
        },
        bottomBar = {
            WithPanelBackdrop(panelBackdrop) {
                val hint = stringResource(R.string.notes_search_hint)
                if (pick.open) NumberPickBar(pick, pickMatches, R.string.notes_new, onPicked)
                else ListPanel(
                    section = MainSection.NOTES,
                    // 2.9.11: в центре — «Создать» (новая заметка), а не клавиатура набора
                    center = PanelCenter(OgnelissIcons.EditNote, R.string.notes_new, R.string.bar_center_create) {
                        closeSearch()
                        pick.start()
                    },
                    onOpenSection = links.onOpenSection,
                    filterActive = false,
                    onDialpad = links.onOpenDialpad,
                    searching = searching,
                    searchQuery = search,
                    searchHint = hint,
                    onSearchChange = { search = it },
                    onCloseSearch = closeSearch,
                    onMenu = { menuOpen = true },
                    // Влево — следующий раздел (напоминания), вправо — предыдущий, как в контактах
                    onSwipeLeft = onSwipeNext,
                    onSwipeRight = onSwipePrevious,
                    onOpenSearch = { searching = true },
                    searchButtonLabel = hint,
                    menuContent = {
                        SectionMenu(vm, menuOpen, { menuOpen = false }, links, MainSection.NOTES, onSearch = { searching = true })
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
                typedTitleRes = R.string.notes_new_for_number,
                typedIcon = OgnelissIcons.EditNote,
                onPick = onPicked,
                modifier = Modifier.padding(padding).fillMaxSize()
            )
            return@ScreenScaffold
        }
        /*
         * ══════════════════════════════════════════════════════════════════
         * ПОКА ГРУЗИТСЯ — ЗАГЛУШКА, А НЕ «ЗАМЕТОК НЕТ»
         * ══════════════════════════════════════════════════════════════════
         * Заметки приходят из базы потоком, и первые кадры список пуст
         * всегда. Показывать в этот момент «Заметок пока нет» —
         * говорить неправду: они, скорее всего, есть, просто ещё
         * не прочитаны.
         *
         * Та же ошибка была в журнале и контактах, и там она уже
         * исправлена тем же способом.
         *
         * ⚠️ state.loading здесь — про загрузку журнала и книги,
         * а не заметок: своего признака у них нет. Это приближение,
         * но оно работает, потому что обе загрузки идут одновременно
         * и заканчиваются за доли секунды.
         */
        if (grouped.isEmpty() && state.loading && search.isBlank()) {
            CallLogSkeleton(Modifier.padding(padding))
            return@ScreenScaffold
        }

        if (grouped.isEmpty()) {
            EmptyState(
                reason = if (search.isNotBlank()) {
                    EmptyReason.NoSearchResults(search)
                } else {
                    EmptyReason.NoNotes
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
            grouped.forEach { (letter, rows) ->
                item(key = "letter-$letter") {
                    // Полоса раздела (сплошной список, 1.5.3)
                    SectionBand(letter.toString())
                }

                itemsIndexed(rows, key = { _, r -> r.e164 }) { index, row ->
                    GroupedRow(GroupPosition.of(index, rows.size)) {
                        NoteListRow(
                            row = row,
                            onOpen = { onOpenCard(row.e164) },
                            onCall = { vm.call(row.e164) },
                            onEdit = { editing = row.e164 },
                            onCallLongPress = if (state.sims.size > 1) {
                                { vm.chooseSim(row.e164, DialerViewModel.SimAction.CALL, row.title) }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

/** Строка списка заметок. */
private data class NoteRow(
    val e164: String,
    val title: String,
    val note: String,
    val tags: List<String>
)

@Composable
private fun NoteListRow(
    row: NoteRow,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    onEdit: () -> Unit,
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
                OgnelissIcons.StickyNote2,
                contentDescription = null,
                tint = NoteTeal,
                modifier = Modifier.heightIn(min = FlowUi.iconSizeDefault)
            )

            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = Space.m)
            ) {
                /*
                 * Заметка — первой строкой, имя — второй.
                 *
                 * Раз список упорядочен по тексту заметки, глаз идёт
                 * по нему: имя над заметкой заставляло бы читать через
                 * строку, чтобы понять, в том ли месте искать.
                 */
                Text(
                    row.note,
                    // Размер — как имя в строке списка почты (1.8.4)
                    style = MaterialTheme.typography.listName,
                    // Две строки: заметка бывает длинной, но список
                    // должен оставаться списком
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    row.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (row.tags.isNotEmpty()) {
                    Text(
                        row.tags.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                ActionIconButton(
                    icon = OgnelissIcons.Call,
                    contentDescription = stringResource(R.string.action_call),
                    tint = com.ogneliss.dialer.util.LocalCallAvailability.current.callTint(com.ogneliss.dialer.ui.theme.CallGreen),
                    onClick = onCall,
                    onLongClick = onCallLongPress,
                    onLongClickLabel = stringResource(R.string.a11y_choose_sim)
                )
                /*
                 * Правка прямо из списка.
                 *
                 * Заметку правят чаще, чем звонят по ней: «привезут
                 * во вторник» становится «привезли». Заставлять ради
                 * этого открывать карточку значит просить лишних два
                 * нажатия на каждое уточнение.
                 */
                IconButton(onClick = onEdit, modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET)) {
                    Icon(
                        OgnelissIcons.Edit,
                        contentDescription = stringResource(R.string.action_edit)
                    )
                }
            }
        }
    }
}
