package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.ContactBook
import com.ogneliss.dialer.data.ContactFilter

/**
 * ШТОРКА ФИЛЬТРОВ КОНТАКТОВ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ПОЧЕМУ ШТОРКА, А НЕ ФИШКИ НА ПАНЕЛИ
 * ══════════════════════════════════════════════════════════════════════════
 * Пять фишек не помещались в строку и переносились на две. Две строки
 * экрана заняты постоянно ради выбора, который делают несколько раз
 * в неделю — и почти всегда возвращаются к «Все».
 *
 * Место дороже: на нём помещаются два контакта, а их листают каждый день.
 *
 * ── Почему список, а не фишки внутри шторки ────────────────────────────────
 * Фильтр контактов всегда один: нельзя выбрать «избранные» и «более
 * года» разом. Список с отметкой показывает это устройство честно,
 * а фишки намекали бы на возможность выбрать несколько.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactFilterSheet(
    current: ContactFilter,
    onSelect: (ContactFilter) -> Unit,
    onDismiss: () -> Unit,
    /**
     * Адресные книги со счётом (2.9.36, ContactBooks). Меньше двух — части «Адресные
     * книги» нет: выбирать не из чего, и шторка остаётся прежней.
     */
    books: List<ContactBook> = emptyList(),
    hiddenBooks: Set<String> = emptySet(),
    /** Книга [key] показана (true) или скрыта (false). */
    onBookShown: (key: String, shown: Boolean) -> Unit = { _, _ -> }
) {
    /*
     * АДРЕСНЫЕ КНИГИ (2.9.36; форум, eXense: «все контакты из всех книг в одной куче»).
     * Под отбором — книги флажками, с числом контактов, как в Fossify: книг можно
     * оставить несколько, в отличие от отбора. Отбор, как и раньше, выбирается касанием
     * и закрывает шторку; флажки — нет: книги снимают по нескольку. Последнюю видимую
     * книгу снять нельзя — иначе пустой список без объяснения.
     */
    if (books.size >= 2) {
        val visibleCount = books.count { it.key !in hiddenBooks }
        ChoiceSheet(title = stringResource(R.string.filter_title), onDismiss = onDismiss) {
            // Книг бывает много (почта, мессенджеры, SIM) — листается, заголовок на месте
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                ListSheetGroup {
                    CONTACT_FILTER_OPTIONS.forEachIndexed { index, (value, labelRes) ->
                        SheetChoiceRow(
                            selected = current == value,
                            label = stringResource(labelRes),
                            onClick = { onSelect(value); onDismiss() }
                        )
                        if (index < CONTACT_FILTER_OPTIONS.lastIndex) SheetDivider()
                    }
                }
                ListSheetGroup(title = stringResource(R.string.contacts_books)) {
                    books.forEachIndexed { index, book ->
                        val shown = book.key !in hiddenBooks
                        SheetCheckRow(
                            label = book.label,
                            checked = shown,
                            count = book.count,
                            enabled = !shown || visibleCount > 1,
                            onToggle = { onBookShown(book.key, it) }
                        )
                        if (index < books.lastIndex) SheetDivider()
                    }
                }
            }
        }
        return
    }
    /*
     * ПАНЕЛЬ РАСКРЫВАЕТСЯ СРАЗУ ПОЛНОСТЬЮ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ЭТО ВАЖНО
     * ══════════════════════════════════════════════════════════════════════
     * По умолчанию ModalBottomSheet открывается наполовину, и нижние
     * пункты приходится дотягивать жестом. Пять строк не помещаются
     * в половину экрана: «Более полугода» и «Более года» оказались бы
     * за краем.
     *
     * Получилось бы ровно то, от чего уходили: скрытые пункты,
     * о которых не догадаться.
     *
     * skipPartiallyExpanded открывает панель целиком с первого раза.
     */
    /*
     * Разметка общая с заметками и напоминаниями: SingleChoiceSheet.
     * Здесь остаётся только список вариантов — то, чем этот фильтр
     * отличается от остальных.
     */
    SingleChoiceSheet(
        options = CONTACT_FILTER_OPTIONS,
        current = current,
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}

/**
 * Отборы контактов и их подписи — шторка «Фильтры» и название открытого отбора в шапке раздела.
 * Одним списком (2.9.36): до того в ContactsScreen был свой список «папок» меню
 * с теми же подписями — два списка одного и того же.
 */
internal val CONTACT_FILTER_OPTIONS: List<Pair<ContactFilter, Int>> = listOf(
    ContactFilter.ALL to R.string.contacts_all,
    ContactFilter.FAVOURITES to R.string.contacts_favourites,
    ContactFilter.FREQUENT to R.string.contacts_filter_frequent,
    ContactFilter.STALE_HALF_YEAR to R.string.contacts_filter_half_year,
    ContactFilter.STALE_YEAR to R.string.contacts_filter_year,
    ContactFilter.WITH_NOTE to R.string.filter_with_note,
    ContactFilter.WITH_REMINDER to R.string.filter_with_reminder
)
