package com.ogneliss.dialer.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import com.ogneliss.dialer.ui.components.listCard
import com.ogneliss.dialer.util.TextFold
import androidx.compose.foundation.lazy.itemsIndexed
import com.ogneliss.dialer.ui.components.GroupPosition
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.ContentUris
import android.provider.ContactsContract
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.combinedClickableCompat
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.settings.SwipeAction
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.data.ContactFilter
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.MutableState
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.settings.SwipeTuning
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealController
import com.ogneliss.dialer.ui.components.TouchAnchor
import com.ogneliss.dialer.settings.ContactSort
import com.ogneliss.dialer.data.ContactNames
import com.ogneliss.dialer.settings.ContactNameFormat
import com.ogneliss.dialer.data.NumberNote

/*
 * РАЗДЕЛЫ СПИСКА КОНТАКТОВ (2.9.25, техдолг, этап 5д: из ContactsScreen.kt).
 *
 * «Избранные» и разделы по буквам — функции LazyListScope, тела перенесены без правок:
 * в начале каждой — имена, под которыми значения были в экране (val x = env.x).
 * Строка контакта — ContactRow.kt; экран, панель, меню и карточки — ContactsScreen.kt.
 */

/**
 * ВСЁ, ЧТО НУЖНО РАЗДЕЛАМ СПИСКА КОНТАКТОВ (2.9.25, техдолг, этап 5д).
 *
 * Оба раздела — «Избранные» и буквы — рисуют одну и ту же строку контакта (ContactRow)
 * с одними и теми же свайпами, подсказками, пометками и действиями. Состояние экрана
 * передаётся одним держателем, а не двумя десятками параметров; выбранный по удержанию
 * контакт и точка касания — объектами MutableState: раздел их меняет, экран показывает
 * карточки (как в карточке абонента, 2.9.20). Держатель собирается в содержимом списка
 * (LazyColumn) — там же, где эти значения читались до переноса.
 */
internal class ContactListEnv(
    val vm: DialerViewModel,
    val pickForPinning: Boolean,
    val onOpenContact: (Long) -> Unit,
    val state: UiState,
    val pickContact: (Contact) -> Unit,
    val selectedContact: MutableState<Contact?>,
    val selectedAnchorY: MutableState<Float?>,
    val touchAnchor: TouchAnchor,
    val settings: SettingsState,
    val search: String,
    val contactFilter: ContactFilter,
    val listScrolling: Boolean,
    val swipeController: SwipeRevealController,
    val favourites: List<Contact>,
    val swipeTuning: SwipeTuning,
    val reminderNumbers: Set<String>,
    val blockedNumbers: Set<String>,
    val startHint: RevealAction?,
    val endHint: RevealAction?,
    val swipeActionsFor: (Contact) -> List<RevealAction>,
    val swipeEndActionsFor: (Contact) -> List<RevealAction>,
    val rightMulti: Boolean,
    val leftMulti: Boolean,
    val grouped: Map<Char, List<Contact>>
)

/** Раздел «Избранные» — сверху, пока не ищут и не отбирают. */
internal fun LazyListScope.favouriteContacts(env: ContactListEnv) {
    val favourites = env.favourites
    /*
     * ИЗБРАННЫЕ ОТДЕЛЬНОЙ ГРУППОЙ СВЕРХУ.
     *
     * Раньше их можно было увидеть только на второй вкладке,
     * а на первой они терялись среди сотен контактов
     * в алфавитном порядке. Пользователь отметил этих людей
     * сам — значит, к ним обращается чаще, и заставлять
     * его прокручивать список или переключать вкладку
     * бессмысленно.
     *
     * Показываются только на вкладке «Все»: на вкладке
     * «Избранные» дублировать их незачем.
     */
    // Избранные показываются группой в начале, пока
    // не ищут и не отбирают: при поиске они мешали бы,
    // а при отборе дублировали бы результат
    if (env.search.isBlank() && env.contactFilter == ContactFilter.ALL &&
        favourites.isNotEmpty()
    ) {
        item(key = "favourites_header") {
            LetterHeader(stringResource(R.string.contacts_favourites))
        }
        /*
         * ПОРТРЕТАМИ, А НЕ СТРОКАМИ (2.9.35, Б10, обзор контактов П2-5).
         *
         * Избранные были полноразмерными строками и тут же повторялись ниже
         * по алфавиту: на первом экране «Анна Смирнова» дважды, пять избранных —
         * пять строк по 68 dp. Google «Телефон» показывает их крупными
         * портретами: человека узнают по лицу, и повтор строки не нужен.
         *
         * Сеткой, а не лентой вбок: правило UI_STYLE §8 — «перенос, а не
         * прокрутка» (лента прячет тех, кто не поместился). Касание — карточка,
         * удержание — карточки действий, как у строки. Трубки и свайпов
         * у портрета нет: позвонить — касанием в карточке или из карточек
         * по удержанию (там же выбор SIM), а в алфавитном списке строка
         * этого человека с трубкой осталась.
         */
        item(key = "favourites_grid", contentType = "favourites_grid") {
            FavouritePortraits(
                favourites = favourites,
                pickMode = env.pickForPinning,
                onOpen = { contact ->
                    // В режиме выбора нажатие возвращает контакт, а не открывает карточку
                    if (env.pickForPinning) env.pickContact(contact) else env.onOpenContact(contact.id)
                },
                onLongPress = { contact ->
                    if (env.pickForPinning) {
                        env.pickContact(contact)
                    } else {
                        env.selectedAnchorY.value = env.touchAnchor.screenY
                        env.selectedContact.value = contact
                    }
                }
            )
        }
    }
}

/** Избранные сеткой портретов: столбцов столько, сколько помещается по [PORTRAIT_CELL]. */
@Composable
private fun FavouritePortraits(
    favourites: List<Contact>,
    pickMode: Boolean,
    onOpen: (Contact) -> Unit,
    onLongPress: (Contact) -> Unit
) {
    // Избранные — такой же блок, как буквы ниже (2.11.14, ListCards)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .listCard(GroupPosition.SINGLE)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = Space.xs, vertical = Space.s)
    ) {
        val portrait = PORTRAIT * LocalAppearance.current.favouriteScale
        // Крупный шрифт — ячейка шире: иначе фамилия обрезается до «Смирн…»
        val cell = maxOf(portrait + PORTRAIT_GAP, PORTRAIT_CELL * LocalDensity.current.fontScale)
        val columns = (maxWidth / cell).toInt().coerceIn(PORTRAIT_MIN_COLUMNS, PORTRAIT_MAX_COLUMNS)
        Column {
            favourites.chunked(columns).forEach { line ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    line.forEach { contact ->
                        FavouritePortrait(contact, portrait, pickMode, Modifier.weight(1f), onOpen, onLongPress)
                    }
                    // Неполный ряд — портреты на своих местах, а не растянуты
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FavouritePortrait(
    contact: Contact,
    portrait: Dp,
    pickMode: Boolean,
    modifier: Modifier,
    onOpen: (Contact) -> Unit,
    onLongPress: (Contact) -> Unit
) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .combinedClickableCompat(
                onClick = { onOpen(contact) },
                onLongClick = { onLongPress(contact) },
                onClickLabel = if (pickMode) null else stringResource(R.string.a11y_cards_open),
                onLongClickLabel = if (pickMode) null else stringResource(R.string.a11y_record_actions)
            )
            .padding(horizontal = Space.xxs, vertical = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RowAvatar(
            contact.photoUri, size = portrait, name = contact.displayName,
            // Миниатюра книги — около 96 точек: на портрете в 64 dp и крупнее она мутная
            fullPhotoUri = remember(contact.id, contact.photoUri) { contact.photoUri?.let { displayPhotoOf(contact.id) } }
        )
        Spacer(Modifier.height(Space.xs))
        // Две строки: имя и фамилия целиком — по одному имени двух Анн не различить
        Text(
            contact.displayName,
            // Имя растёт вместе с фото: под крупным портретом мелкая подпись терялась
            style = when {
                portrait >= PORTRAIT * 1.7f -> MaterialTheme.typography.bodyLarge
                portrait >= PORTRAIT * 1.25f -> MaterialTheme.typography.bodyMedium
                else -> MaterialTheme.typography.bodySmall
            },
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Фото контакта в полном размере; нет его — остаётся миниатюра под ним (Avatar). */
private fun displayPhotoOf(contactId: Long): String =
    ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId).buildUpon()
        .appendPath(ContactsContract.Contacts.Photo.DISPLAY_PHOTO).build().toString()

/**
 * Портрет избранного — крупнее аватара строки (48 dp); размер — «Размер фото избранных»
 * (FavouritePhotoScale). 27.12.2026 — 64 dp вместо 56: форум, «фото бы побольше».
 */
private val PORTRAIT = 64.dp

/** Поля портрета в ячейке: при обычном размере в ряду столько же, сколько было при 56 dp. */
private val PORTRAIT_GAP = 16.dp

/** Уже этого имя под портретом не читается; на телефоне — 4–5 в ряд, при крупном шрифте — 3–4. */
private val PORTRAIT_CELL = 80.dp
/** Самый крупный портрет — по два в ряд: по одному избранные заняли бы весь экран. */
private const val PORTRAIT_MIN_COLUMNS = 2
private const val PORTRAIT_MAX_COLUMNS = 8

/**
 * БУКВА СТРОКИ СПИСКА — ДЛЯ ПЛАВАЮЩЕЙ БУКВЫ И БЕГУНКА (2.9.35, Б10).
 *
 * Ключи строк — как в letterSections: подпись буквы «header_А», контакт — его id.
 * Избранные, выдача поиска и подвал буквы не имеют — null.
 */
internal fun letterForKey(grouped: Map<Char, List<Contact>>): (Any) -> String? {
    val byId = HashMap<Long, Char>()
    grouped.forEach { (letter, contacts) ->
        if (letter != SEARCH_SECTION) contacts.forEach { byId[it.id] = letter }
    }
    return { key ->
        when (key) {
            is Long -> byId[key]?.toString()
            is String -> key.removePrefix(LETTER_HEADER_KEY)
                .takeIf { key.startsWith(LETTER_HEADER_KEY) && it.length == 1 && it[0] != SEARCH_SECTION }
            else -> null
        }
    }
}

/** Начало ключа подписи буквы в списке. */
private const val LETTER_HEADER_KEY = "header_"

/** Разделы по буквам (перенос из ContactsScreen без правок). */
internal fun LazyListScope.letterSections(env: ContactListEnv) {
    val vm = env.vm
    val pickForPinning = env.pickForPinning
    val onOpenContact = env.onOpenContact
    val state = env.state
    val pickContact = env.pickContact
    var selectedContact by env.selectedContact
    var selectedAnchorY by env.selectedAnchorY
    val touchAnchor = env.touchAnchor
    val settings = env.settings
    val search = env.search
    val listScrolling = env.listScrolling
    val swipeController = env.swipeController
    val swipeTuning = env.swipeTuning
    val reminderNumbers = env.reminderNumbers
    val blockedNumbers = env.blockedNumbers
    val startHint = env.startHint
    val endHint = env.endHint
    val swipeActionsFor = env.swipeActionsFor
    val swipeEndActionsFor = env.swipeEndActionsFor
    val rightMulti = env.rightMulti
    val leftMulti = env.leftMulti
    val grouped = env.grouped
    grouped.forEach { (letter, contacts) ->
        // Разделители показывают, где ты при прокрутке,
        // и не требуют прицеливания, в отличие от алфавитной
        // полоски сбоку
        // Выдача поиска — без подписи (Б9): порядок там по совпадению, не по алфавиту
        if (letter != SEARCH_SECTION) item(key = LETTER_HEADER_KEY + letter) {
            LetterHeader(letter.toString())
        } else item(key = "search_top") {
            // Плашка находок не прилипает к шапке
            Spacer(Modifier.height(Space.m))
        }
        itemsIndexed(contacts, key = { _, it -> it.id }) { index, contact ->
            ContactRow(
                groupPosition = GroupPosition.of(index, contacts.size),
                contact = contact,
                query = search,
                blocked = contact.numbers.any { it.e164 in blockedNumbers },
                hasReminder = contact.numbers.any { it.e164 in reminderNumbers },
                swipeController = swipeController,
                swipeKey = "c_${contact.id}",
                /*
                 * Панели кнопок нет: одно действие, как
                 * в журнале. Раньше здесь оставалась старая
                 * система с несколькими вариантами —
                 * поведение свайпа отличалось между экранами,
                 * и это приходилось запоминать отдельно.
                 */
                startActions = if (rightMulti) swipeActionsFor(contact) else emptyList(),
                endActions = if (leftMulti) swipeEndActionsFor(contact) else emptyList(),
                swipeTuning = swipeTuning,
                listScrolling = listScrolling,
                /*
                 * Кнопка вызова идёт тем же путём, что свайп.
                 *
                 * Прямой вызов звонил на ПЕРВЫЙ номер, а свайп
                 * спрашивает, на какой, если их несколько.
                 * Два способа сделать одно давали разное:
                 * человек не мог предсказать, куда попадёт
                 * звонок.
                 *
                 * performSwipe сам решает, нужен ли выбор
                 * номера и SIM.
                 */
                onCall = {
                    // 2.9.11: карта — как у свайпа вызова (handsetAction)
                    vm.performSwipe(
                        vm.handsetAction(), contactAsGroup(contact)
                    ) { swipeController.close() }
                },
                /*
                 * Долгое нажатие на трубку — выбор SIM (1.8.0).
                 * Номеров несколько — тот же выбор номера, что
                 * у касания: в нём у каждого номера свои
                 * кнопки карт.
                 */
                onCallLongPress = if (state.sims.size > 1) {
                    {
                        val numbers = contact.numbers
                        if (numbers.size > 1) {
                            vm.performSwipe(SwipeAction.CALL, contactAsGroup(contact)) { swipeController.close() }
                        } else {
                            numbers.firstOrNull()?.let {
                                vm.chooseSim(it.value, DialerViewModel.SimAction.CALL, contact.displayName)
                            }
                        }
                    }
                } else null,
                /*
                 * Через performSwipe: он сам решает, нужен ли
                 * выбор SIM, и закрывает панель перед диалогом.
                 */
                onSwipeCall = {
                    vm.performSwipe(
                        settings.swipeRight, contactAsGroup(contact)
                    ) { swipeController.close() }
                },
                onSwipeSms = {
                    vm.performSwipe(
                        settings.swipeLeft, contactAsGroup(contact)
                    ) { swipeController.close() }
                },
                startHint = startHint,
                endHint = endHint,
                onOpen = {
                    // В режиме выбора нажатие возвращает номер,
                    // а не открывает карточку: человек пришёл
                    // сюда за одним действием
                    if (pickForPinning) {
                        pickContact(contact)
                    } else {
                        onOpenContact(contact.id)
                    }
                },
                // В режиме выбора долгое нажатие — тот же выбор
                onLongPress = {
                    if (pickForPinning) {
                        pickContact(contact)
                    } else {
                        selectedAnchorY = touchAnchor.screenY
                        selectedContact = contact
                    }
                },
                pickMode = pickForPinning
            )
        }
    }
}

/**
 * КОНТАКТЫ ПО БУКВАМ С ОТБОРОМ И ПОИСКОМ (2.9.25, техдолг, этап 5д: из ContactsScreen —
 * тело перенесено без правок из produceState экрана, где оно считалось в фоне).
 *
 * Порядок — по имени или по фамилии ([contactSort]), подпись — по формату имени
 * ([nameFormat]); отбор («Избранные», «Часто», «Давно»…) — ContactFilter.apply; поиск —
 * ContactSearch.matchesListQuery; буквы разделов — в порядке первого появления в списке,
 * «Ё» — под «Е» (sectionLetter). Обычная функция без Compose — её проверяет ContactGroupingTest.
 */
/** Ключ единственного раздела выдачи поиска — без подписи буквы (Б9, 2.9.35). */
internal const val SEARCH_SECTION = '\u0000'

internal fun groupContacts(
    contacts: List<Contact>,
    contactSort: ContactSort,
    nameFormat: ContactNameFormat,
    contactFilter: ContactFilter,
    callStats: Pair<Map<String, Long>, Map<String, Int>>,
    search: String,
    notes: Map<String, NumberNote>,
    reminderNumbers: Set<String>
): java.util.SortedMap<Char, List<Contact>> = run {
    /*
     * По фамилии (1.6.2) — пересортировка по правилам языка; буква
     * раздела — по тому же имени, по которому отсортировано: при
     * «Имя Фамилия» и сортировке по фамилии «Андрей Петров» — под «П».
     */
    val ordered = if (contactSort == ContactSort.FAMILY) {
        ContactNames.sortedByFamily(contacts)
    } else {
        contacts
    }
    val letters = ordered.associate { contact ->
        contact.id to sectionLetter(ContactNames.sortName(contact, contactSort))
    }
    val shown = ordered.map { ContactNames.present(it, nameFormat) }

    val source = ContactFilter.apply(
        contacts = shown,
        filter = contactFilter,
        lastCallByE164 = callStats.first,
        callCountByE164 = callStats.second,
        notedNumbers = notes.keys,
        remindedNumbers = reminderNumbers
    )

    // Без учёта регистра и с «ё» = «е», как в журнале (1.6.0, TextFold);
    // 2.6.0 — ещё организация, заметка и номер (ContactSearch.matchesListQuery)
    val query = search.trim()
    val filtered = if (query.isEmpty()) source
    else source.filter { com.ogneliss.dialer.data.ContactSearch.matchesListQuery(it, query, notes) }

    /*
     * ПОРЯДОК БУКВ — КАК В КНИГЕ (1.5.7).
     *
     * Было toSortedMap() — по коду символа. Латиница в Юникоде
     * раньше кириллицы, и на снимке автора раздел «V» стоял
     * перед «А», а «Ё» ушла бы в самое начало, до «А».
     *
     * Сами контакты приходят из книги уже по правилам языка
     * телефона (COLLATE LOCALIZED в ContactsRepository): по-русски —
     * сначала кириллица, потом латиница, цифры и знаки — в начале.
     * Буквы берут тот же порядок: по первому появлению в полном
     * списке, а не в отфильтрованном — фильтр «Частые» сортирует
     * по числу звонков, и порядок букв сбился бы.
     */
    /*
     * ПОИСК — ОДНИМ СПИСКОМ, СНАЧАЛА НАЧАЛО ИМЕНИ (Б9, 2.9.35, обзор UI). Было: выдача по буквам
     * книги — на «Ва» первой шла «Анна Смирнова» (совпала середина «Смирнова»), и подписи букв
     * в выдаче ничего не сообщали. Теперь один раздел без подписи: начало имени → начало слова →
     * внутри слова → организация, заметка, номер (TextFold.rank). Внутри ступени — порядок книги.
     */
    if (query.isNotEmpty()) {
        return@run sortedMapOf(SEARCH_SECTION to filtered.sortedBy { TextFold.rank(it.displayName, query) })
    }
    val letterOrder = HashMap<Char, Int>()
    shown.forEach { contact ->
        letterOrder.getOrPut(letters[contact.id] ?: '#') { letterOrder.size }
    }
    filtered.groupBy { contact -> letters[contact.id] ?: sectionLetter(contact.displayName) }
        .toSortedMap(
            compareBy<Char> { letterOrder[it] ?: Int.MAX_VALUE }.thenBy { it }
        )
}
