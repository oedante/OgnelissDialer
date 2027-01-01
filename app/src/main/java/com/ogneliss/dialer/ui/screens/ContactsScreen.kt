package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.rememberSectionEntry
import com.ogneliss.dialer.ui.components.rememberSectionListState
import com.ogneliss.dialer.ui.theme.PageTintsNavBar
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.components.ListCards
import com.ogneliss.dialer.ui.components.rememberListSearch
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.components.SectionTopBar
import com.ogneliss.dialer.ui.components.scrollEdgeFade
import com.ogneliss.dialer.settings.ContactSort
import com.ogneliss.dialer.data.ContactNames
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.components.FloatingDatePill
import com.ogneliss.dialer.ui.components.LetterFastScroll
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import com.ogneliss.dialer.settings.SwipeAction
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.*
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.*
import androidx.compose.runtime.produceState
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.ui.components.ScrollToTopPill
import com.ogneliss.dialer.ui.components.rememberTouchAnchor
import com.ogneliss.dialer.ui.components.trackTouch
import com.ogneliss.dialer.ui.components.ContactFilterSheet
import com.ogneliss.dialer.ui.components.CallLogSkeleton
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.components.swipe.rememberSwipeRevealController
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.data.ContactFilter
import com.ogneliss.dialer.ui.components.ContactsBottomBar
import com.ogneliss.dialer.ui.components.ListPanel
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import com.ogneliss.dialer.ui.components.withoutBottom
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.components.EmptyReason
import com.ogneliss.dialer.ui.components.EmptyState
import com.ogneliss.dialer.ui.components.rememberPermissionRequest
import com.ogneliss.dialer.data.RulePattern
import kotlinx.coroutines.launch




/**
 * ЭКРАН КОНТАКТОВ.
 *
 * ── Что добавилось по сравнению с первой версией ───────────────────────────
 * Было: плоский список без поиска и без пустых состояний. На книге
 * в тысячу контактов это означало бесконечную прокрутку.
 *
 * Стало:
 * • поиск по имени;
 * • буквенные разделители — по ним видно, где ты находишься при прокрутке;
 * • пустые состояния с объяснением причины;
 * • избранные отдельной вкладкой;
 * • переход в карточку долгим нажатием.
 *
 * ── Почему разделители, а не алфавитный указатель сбоку ────────────────────
 * Указатель-полоска с буквами требует точного попадания пальцем
 * в зону шириной 20 dp — при прокрутке большим пальцем на ходу это
 * почти невозможно. Разделители же работают пассивно: они просто
 * показывают, где ты, и не требуют прицеливания.
 *
 * Для быстрого перехода есть поиск, который надёжнее любого указателя.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    vm: DialerViewModel,
    onBack: () -> Unit,
    /** Псевдозвонок круглой кнопкой. */
    onFakeCall: () -> Unit = {},
    /** Следующий экран карусели: заметки. */
    onOpenNotes: () -> Unit = {},
    /**
     * Режим выбора номера для закрепления.
     *
     * Экран тот же, что обычный список: заводить второй ради выбора
     * означало бы поддерживать два поиска, две группировки и два набора
     * свайпов — и они разошлись бы при первой же правке.
     *
     * Отличий три: заголовок объясняет задачу, нажатие возвращает
     * выбранное вместо открытия карточки, а свайпы выключены —
     * в режиме выбора они только мешают.
     */
    pickForPinning: Boolean = false,
    onPicked: (String) -> Unit = {},
    /**
     * Выбор самого контакта, а не его номера (1.7.0): «Добавить номер
     * к контакту» — выбранный открывается в редакторе с новым номером.
     * null — выбор номера, как для закрепления.
     */
    onPickedContact: ((Long) -> Unit)? = null,
    /** Заголовок режима выбора. */
    pickTitleRes: Int = R.string.pinned_pick_title,
    onOpenContact: (Long) -> Unit = {},
    /** Чёрный список — из карточек долгого нажатия (блокировка по маске). */
    onOpenBlockLists: () -> Unit = {},
    /**
     * Переход между разделами (1.6.0, вариант «Б»): журнал — касанием
     * переключателя на панели, остальные — из списка разделов и меню.
     */
    onOpenSection: (MainSection) -> Unit = {},
    /** Клавиатура набора — в журнале (разбор у DialerViewModel.requestDialpad). */
    onOpenDialpad: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenReminders: () -> Unit = {},
    /** «Вопросы и ответы» из меню (1.6.0). */
    onOpenHelp: () -> Unit = {},
    /** «Закреплённые» — при полном списке закреплённых (2.1.0, RecordActionCards). */
    onOpenPinned: () -> Unit = {},
    /** «В группу SMS» в карточках → «Новая группа» с этим номером (2.10.5). */
    onNewSmsGroup: ((String) -> Unit)? = null,
    /** Своя карточка — «Мой контакт» в меню (2.4.0, как в журнале). */
    onOpenOwnCard: () -> Unit = {},
    /** «Импорт из файла» в меню (2.11.11): выбранный файл .vcf; null — пункта нет. */
    onImportContacts: ((android.net.Uri) -> Unit)? = null
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // «Мой контакт» в меню — как в журнале и SMS (2.4.0)
    val ownContact = rememberOwnContactEntry(vm, state.contacts, onOpenOwnCard)

    /*
     * «Разрешить» в пустых контактах (2.1.0, ошибка): было — кнопка
     * только сбрасывала поиск, доступа не запрашивал никто. Стало —
     * системный запрос READ_CONTACTS; окна уже нет — системные настройки
     * приложения (rememberPermissionRequest).
     */
    val requestContacts = rememberPermissionRequest(android.Manifest.permission.READ_CONTACTS) {
        vm.onPermissionsChanged()
    }

    // Режим выбора: контакт целиком (1.7.0) или его первый номер
    val pickContact: (Contact) -> Unit = { contact ->
        if (onPickedContact != null) {
            onPickedContact(contact.id)
        } else {
            contact.numbers.firstOrNull()?.let { onPicked(it.e164) }
        }
    }

    /*
     * ДОЛГОЕ НАЖАТИЕ — КАРТОЧКИ ДЕЙСТВИЙ (1.5.7), как в журнале.
     * Было: долгое нажатие повторяло обычное — открывало карточку.
     */
    val selectedContactState = remember { mutableStateOf<Contact?>(null) }
    var selectedContact by selectedContactState
    val selectedAnchorYState = remember { mutableStateOf<Float?>(null) }
    var selectedAnchorY by selectedAnchorYState
    val touchAnchor = rememberTouchAnchor()

    /*
     * ЗАПРОС КОНТАКТОВ ПРИ ОТКРЫТИИ ЭКРАНА.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Список мог остаться пустым после запуска: провайдер контактов
     * занят синхронизацией с аккаунтом первые секунды, и чтение
     * возвращает пустоту.
     *
     * Раньше это лечилось поворотом экрана — он вызывал повторное чтение
     * случайно. Здесь запрос делается осознанно и только при пустом
     * списке: если контакты уже загружены, лишнего чтения не будет.
     */
    LaunchedEffect(Unit) {
        if (state.contacts.isEmpty()) vm.reloadContacts()
    }
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val rightExtra by vm.swipeRightExtra.collectAsStateWithLifecycle()
    val leftExtra by vm.swipeLeftExtra.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Открыт и запрос — вместе (ListSearch, 2.11.14): порознь пустая строка поиска застревала
    val listSearch = rememberListSearch()
    val search = listSearch.query

    /*
     * ПОИСК — ПО КНОПКЕ НА ПАНЕЛИ (1.6.0, вариант «Б»).
     *
     * Поле «Имя» было на панели всегда и занимало её целиком. Теперь
     * у контактов та же строка кнопок, что у журнала, а поле появляется
     * по кнопке «Поиск» на её месте (PanelSearchRow). Закрытие — стрелкой
     * или «Назад» — очищает запрос. В режиме выбора (закрепить,
     * псевдозвонок) панель прежняя, с полем на виду.
     */
    val searching = listSearch.open
    val closeSearch: () -> Unit = listSearch::close
    var menuOpen by remember { mutableStateOf(false) }
    // Импорт .vcf (2.11.11): окно выбора файла — системное, доступ только к выбранному
    val pickVcf = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportContacts?.invoke(uri) }

    /*
     * Фильтр списка вместо отдельного экрана аудита.
     *
     * Прежний переключатель «предлагать раз в месяц» не давал добраться
     * до результата по своей воле: человек включал настройку и ждал
     * неизвестно чего. Фильтр доступен в любой момент и находится там,
     * где контакты и разбирают.
     */
    /*
     * 2.11.10: отбор хранится (Prefs.contactFilter; форум: «эпизодически слетает
     * фильтр» — жил только пока экран в памяти, карточка и другой раздел его
     * сбрасывали). Выбор контакта для закрепления — свой, временный: там нужен
     * весь список.
     */
    var pickFilter by remember { mutableStateOf(ContactFilter.ALL) }
    val contactFilter = if (pickForPinning) pickFilter else settings.contactFilter
    val setContactFilter: (ContactFilter) -> Unit = { picked ->
        if (pickForPinning) pickFilter = picked else vm.setContactFilter(picked)
    }
    var contactFiltersOpen by remember { mutableStateOf(false) }

    /*
     * АДРЕСНЫЕ КНИГИ (2.9.36, разбор у ContactBooks): скрытые книги хранятся в настройках
     * и, в отличие от отбора, переживают выход из раздела — WhatsApp или SIM прячут один
     * раз. Список, избранные и поиск раздела — только из видимых книг. Журнал, набор
     * и карточки по-прежнему знают всю книгу: имя звонящего из скрытой книги не пропадает.
     */
    val hiddenBooks by vm.prefs.hiddenContactBooks.collectAsStateWithLifecycle(emptySet())
    val books = remember(state.contacts) { vm.contactBooks(state.contacts) }
    val booksHidden = com.ogneliss.dialer.data.ContactBooks.hiddenAmong(books, hiddenBooks)
    val shownContacts = remember(state.contacts, hiddenBooks) {
        com.ogneliss.dialer.data.ContactBooks.visible(state.contacts, hiddenBooks)
    }

    if (contactFiltersOpen) {
        ContactFilterSheet(
            current = contactFilter,
            onSelect = setContactFilter,
            onDismiss = { contactFiltersOpen = false },
            books = books,
            hiddenBooks = hiddenBooks,
            onBookShown = { key, shown -> vm.setContactBookShown(key, shown) }
        )
    }
    /*
     * ПОЛОЖЕНИЕ СПИСКА ПЕРЕЖИВАЕТ УХОД В КАРТОЧКУ.
     *
     * То же, что в журнале: rememberLazyListState помнит положение,
     * пока экран в композиции, а переход в карточку её разрушает.
     * Человек прокрутил до буквы «С», открыл контакт, вернулся —
     * и снова листает с «А».
     */
    // Пришли из другого раздела — с начала, из карточки — где были (SectionScroll.kt)
    val sectionEntry = rememberSectionEntry()
    val startIndex = remember(sectionEntry) { vm.startContactsVisit(sectionEntry) }
    val listState = rememberSectionListState(sectionEntry, startIndex, vm.contactsScrollOffset)

    DisposableEffect(Unit) {
        onDispose {
            vm.rememberContactsScroll(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                sectionEntry
            )
        }
    }

    /*
     * «Назад» сначала возвращает к началу списка.
     *
     * Прокрутил до «Я», нажал «назад» — вернулся к «А», нажал ещё раз —
     * ушёл с экрана. Обработчик включён только в прокрутанном
     * состоянии, иначе он перехватывал бы обычный выход.
     */
    val canScrollUp by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    BackHandler(enabled = canScrollUp) {
        scope.launch { listState.animateScrollToItem(0) }
    }
    // Поиск закрывается раньше, чем список едет наверх (объявлен позже —
    // спрашивается первым, 1.6.0)
    BackHandler(enabled = searching, onBack = closeSearch)

    // Свайп выключен, пока список прокручивается: палец при листании
    // идёт по дуге, и горизонтальной составляющей хватает, чтобы
    // Compose счёл движение свайпом
    val listScrolling by remember {
        derivedStateOf { listState.isScrollInProgress }
    }

    /*
     * ВОЗВРАТ К НАЧАЛУ ПРИ ИЗМЕНЕНИИ ВЫБОРКИ.
     *
     * Список контактов длинный, и прокрутка от прежней выборки
     * указывает в никуда: при поиске первые совпадения оказываются выше
     * видимой области, а при смене фильтра — вообще на записи,
     * которой в новом списке нет.
     *
     * Тот же приём, что в журнале: одинаковое поведение двух списков
     * не требует привыкания.
     */
    LaunchedEffect(search, contactFilter) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.animateScrollToItem(0)
        }
    }

    // Свайпы в контактах работают так же, как в журнале: один общий
    // координатор не даёт открыть две панели одновременно
    val swipeController = rememberSwipeRevealController()

    // Избранных единицы, фильтрация по флагу дешёвая — фон здесь избыточен
    /*
     * ИМЕНА И ПОРЯДОК (1.6.2): «Как показывать имя» и «Сортировка
     * контактов» — разбор в data/ContactNames.kt. Список показывает копии
     * с именем в выбранной форме; открывается карточка по id, как раньше.
     */
    val nameFormat = settings.contactNameFormat
    val contactSort = settings.contactSort
    /*
     * 2.10.3 (форум, qwertuk): блок «Избранные» вверху можно выключить — тогда он пуст
     * и не рисуется (ContactsList). Звёздочки и отбор «Избранные» в фильтрах — как были.
     */
    val showFavourites = settings[SwitchSetting.CONTACTS_FAVOURITES]
    val favourites: List<Contact> = remember(shownContacts, nameFormat, contactSort, showFavourites) {
        if (!showFavourites) emptyList()
        else shownContacts.filter { it.starred }
            .let { starred -> if (contactSort == ContactSort.FAMILY) ContactNames.sortedByFamily(starred) else starred }
            .map { ContactNames.present(it, nameFormat) }
    }

    /**
     * Действия свайпа для контакта.
     *
     * Те же, что настроены для журнала: пользователь настраивает жест
     * один раз, и он работает одинаково везде. Разное поведение
     * на разных экранах пришлось бы запоминать отдельно.
     */
    /*
     * Лямбда пересоздаётся только при смене настроек.
     *
     * Раньше она объявлялась в теле composable без remember: на каждой
     * перерисовке возникал новый объект, а Compose сравнивает параметры
     * по равенству — то есть все строки списка считались изменившимися
     * и перерисовывались заново.
     *
     * Сам вызов внутри строки обёрнут в remember по ключу контакта:
     * без этого создание списка объектов и чтение строк из ресурсов
     * повторялось бы на каждый кадр прокрутки для каждой видимой строки.
     * Ровно эта ошибка давала рывки в журнале.
     */
    // Подсказки прямого действия: зависят только от настроек жестов
    // Чувствительность свайпа — общая с журналом: расхождение порогов
    // между экранами читается как «свайп сломан»
    val swipeTuning by vm.swipeTuning.collectAsStateWithLifecycle()

    /*
     * НАБОР ЗАБЛОКИРОВАННЫХ НОМЕРОВ.
     *
     * Считается один раз на список, а не для каждой строки: правил
     * бывает несколько десятков, контактов — тысячи, и проверка
     * «номер против всех правил» в каждой строке означала бы
     * десятки тысяч сравнений на прокрутку.
     *
     * Маски (8800*) раскрываются по номерам самих контактов: обратный
     * порядок — перебирать все номера под каждую маску — стоил бы
     * столько же, но требовал бы держать оба списка целиком.
     */
    val rules by vm.rules.collectAsStateWithLifecycle()

    /*
     * Номера с напоминанием.
     *
     * Нужны дважды: для фильтра «с напоминанием» и для значка в строке.
     * Считаем один раз множеством — проверка вхождения в каждой строке
     * должна быть мгновенной.
     */
    val reminders by vm.activeReminders.collectAsStateWithLifecycle()
    val reminderNumbers = remember(reminders) {
        reminders.mapTo(HashSet()) { it.subscriber }
    }
    val blockedNumbers = remember(rules, state.contacts) {
        val blocking = rules.filter { it.isBlock }
        if (blocking.isEmpty()) return@remember emptySet<String>()

        val exact = blocking.filterNot { it.isMask }.mapTo(HashSet()) { it.pattern }
        val masks = blocking.filter { it.isMask }.map { it.pattern }

        buildSet {
            state.contacts.forEach { contact ->
                contact.numbers.forEach { number ->
                    val e164 = number.e164
                    if (e164 in exact || masks.any { RulePattern.matches(it, e164) }) {
                        add(e164)
                    }
                }
            }
        }
    }

    /*
     * ДИАЛОГ ВЫБОРА SIM ПОКАЗЫВАЕТСЯ И ЗДЕСЬ.
     *
     * ── Почему свайп «не работал» ──────────────────────────────────────────
     * performSwipe при двух картах выставлял запрос выбора, но диалог
     * жил только на главном экране. Запрос уходил в пустоту: жест
     * распознан, действие не выполнено, и внешне это выглядело как
     * неработающий свайп.
     *
     * То же правило, что с напоминанием: диалог живёт на том экране,
     * где может понадобиться.
     */
    val simRequest by vm.simRequest.collectAsStateWithLifecycle()

    /*
     * Закрытие диалога возвращает строки на место.
     *
     * Отмена выбора SIM не выполняет действие, но свайп уже сделан
     * и строка сдвинута. Анимация возврата к этому моменту могла быть
     * прервана появлением диалога — именно так карточка и застывала.
     *
     * Команда «закрыть всё» действует независимо от того, что случилось
     * с анимацией.
     */
    LaunchedEffect(simRequest) {
        if (simRequest == null) swipeController.closeAll()
    }

    // Возврат в приложение: строка могла остаться сдвинутой, если
    // действие открыло другое приложение и прервало анимацию
    val closeSwipesToken by vm.closeSwipes.collectAsStateWithLifecycle()
    LaunchedEffect(closeSwipesToken) {
        if (closeSwipesToken > 0) swipeController.closeAll()
    }
    // Карточки выбора SIM показывает корневой экран — SimChoiceOverlay, 1.8.0;
    // здесь — только возврат сдвинутой строки, когда выбор закрыт

    val startHint = remember(settings.swipeRight) {
        vm.directActionAppearance(settings.swipeRight)
    }
    val endHint = remember(settings.swipeLeft) {
        vm.directActionAppearance(settings.swipeLeft)
    }

    val swipeActionsFor: (Contact) -> List<RevealAction> =
        remember(settings.swipeRight, rightExtra, "$search ${state.sims.hashCode()}") {
            { contact ->
                vm.revealActionsFor(
                    settings.swipeRight, rightExtra, contactAsGroup(contact, search), state.sims
                )
            }
        }
    val swipeEndActionsFor: (Contact) -> List<RevealAction> =
        remember(settings.swipeLeft, leftExtra, "$search ${state.sims.hashCode()}") {
            { contact ->
                vm.revealActionsFor(
                    settings.swipeLeft, leftExtra, contactAsGroup(contact, search), state.sims
                )
            }
        }
    /*
     * Два-три действия на сторону — панель кнопок, как в журнале (1.2.5);
     * одно — мгновенно, как было.
     */
    val rightMulti = settings.swipeRight != SwipeAction.NONE && rightExtra.isNotEmpty()
    val leftMulti = settings.swipeLeft != SwipeAction.NONE && leftExtra.isNotEmpty()

    // Статистика вызовов нужна фильтрам «часто» и «давно не звонили»
    val callStats = remember(state.callLog) {
        val last = mutableMapOf<String, Long>()
        val count = mutableMapOf<String, Int>()
        state.callLog.forEach { group ->
            last[group.e164] = maxOf(last[group.e164] ?: 0, group.lastDate)
            count[group.e164] = (count[group.e164] ?: 0) + group.count
        }
        last to count
    }

    /*
     * ФИЛЬТРАЦИЯ И ГРУППИРОВКА — В ФОНОВОМ ПОТОКЕ.
     *
     * ── Почему недостаточно remember ───────────────────────────────────────
     * remember не переносит вычисление в другой поток: он лишь запоминает
     * результат между перерисовками. Само вычисление по-прежнему идёт
     * в главном потоке, и на тысяче контактов фильтрация, поиск
     * и разбивка по буквам занимают десятки миллисекунд.
     *
     * Заметно это в двух местах: при открытии экрана и при каждом нажатии
     * в поле поиска — то есть ровно там, где ждут мгновенной реакции.
     *
     * ── Почему всё в одном produceState ────────────────────────────────────
     * Три этапа идут подряд и зависят друг от друга. Разбить их
     * на три produceState значило бы три переключения потока вместо
     * одного и три промежуточных состояния списка на экране.
     *
     * Прежний результат показывается, пока считается новый: список
     * не мигает пустотой при вводе каждой буквы.
     */
    val grouped by produceState(
        initialValue = sortedMapOf<Char, List<Contact>>(),
        shownContacts, contactFilter, callStats, search, state.notes, reminderNumbers,
        nameFormat, contactSort
    ) {
        value = withContext(Dispatchers.Default) {
            // 2.9.25: разбор — groupContacts (ContactsList.kt), обычная функция.
            // 2.9.36: из видимых адресных книг (shownContacts)
            groupContacts(
                shownContacts, contactSort, nameFormat, contactFilter, callStats, search, state.notes, reminderNumbers
            )
        }
    }

    /*
     * ВОССТАНОВЛЕНИЕ, КОГДА СПИСОК УЖЕ ПОСТРОЕН.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ НЕ ПО state.contacts
     * ══════════════════════════════════════════════════════════════════════
     * Раньше эффект ждал появления контактов. Но список на экране —
     * это grouped: контакты, отфильтрованные, отсортированные
     * и разложенные по буквам в фоновом потоке. Между «контакты пришли»
     * и «список построен» проходит кадр-другой, и в этот момент
     * прокручивать всё ещё нечего — положение обрезалось до нуля,
     * как и раньше.
     *
     * Ждём именно то, что показывается.
     *
     * ── Один раз за заход ──────────────────────────────────────────────────
     * Признак в remember: при возврате композиция создаётся заново,
     * и восстановление срабатывает снова. Пока человек на экране,
     * список не дёргается: иначе смена фильтра возвращала бы его
     * к сохранённой позиции.
     */
    var scrollRestored by remember { mutableStateOf(false) }
    LaunchedEffect(grouped.isEmpty()) {
        if (!scrollRestored && grouped.isNotEmpty()) {
            scrollRestored = true
            if (vm.contactsScrollIndex > 0 || vm.contactsScrollOffset > 0) {
                runCatching {
                    listState.scrollToItem(
                        vm.contactsScrollIndex,
                        vm.contactsScrollOffset
                    )
                }
            }
        }
    }


    // Лента под островом нижней панели — для размытия под ним (PanelIsland.kt)
    val panelBackdrop = rememberPanelBackdrop(OgnelissTheme.pageColor(PageTone.TINTED))
    // Полоса под системной навигацией — цвета страницы, как у настроек
    PageTintsNavBar()
    Scaffold(
        // 2.11.14: под плашками — страница как в настройках
        containerColor = OgnelissTheme.pageColor(PageTone.TINTED),
        // Под карточками долгого нажатия экран размывается (1.5.7)
        // Размытие под карточками — в корне (RootScreen.kt, LocalCardsBlur, 1.8.0)
        modifier = Modifier,
        // Отступы под системные панели: в edge-to-edge содержимое
        // иначе уезжает под строку состояния и кнопки навигации
        contentWindowInsets = WindowInsets.safeDrawing,
        floatingActionButton = {
            // Та же кнопка, что в журнале: человек не должен помнить,
            // на каком экране псевдозвонок есть, а на каком нет
            /*
             * КРУГЛАЯ КНОПКА ПСЕВДОЗВОНКА.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ МАЛЕНЬКАЯ И БЕЗ ПОДПИСИ
             * ══════════════════════════════════════════════════════════════
             * Обычная FAB — крупный цветной круг, который первым бросается
             * в глаза. Здесь это вредно дважды: главное действие
             * приложения — звонок, а не псевдозвонок; и человек рядом
             * не должен понимать, что за кнопку нажали.
             *
             * Малый размер и приглушённый цвет: кнопка на месте, но
             * не спорит за внимание и не объявляет о себе.
             *
             * Описание для чтения с экрана есть — незрячему человеку
             * маскировка не нужна, ему нужна кнопка.
             */
            // Кнопку можно выключить: она видна всем, кто смотрит
            // на экран, а нужна не каждому
            // При поиске висела бы над клавиатурой — прячем (1.6.0)
            if (settings[SwitchSetting.FAKE_CALL_BUTTON] && !searching && !fakeCallOnRail(settings.railItems)) SmallFloatingActionButton(
                onClick = onFakeCall,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Icon(
                    OgnelissIcons.MobileVibrate,
                    contentDescription = stringResource(R.string.fake_call_title)
                )
            }
        },
        /*
         * ВЕРХНЕЙ СТРОКИ БОЛЬШЕ НЕТ (1.6.0, вариант «Б»).
         *
         * Стрелка «назад», заголовок «Контакты» и «Добавить» говорили «вы
         * зашли внутрь журнала», хотя это соседний список. Переход — тем же
         * переключателем на панели, «Создать контакт» — в меню. Сверху,
         * как у журнала, — сразу список.
         *
         * Строка осталась только в режиме выбора (закрепить, псевдозвонок):
         * туда приходят из настроек за одним действием, и стрелка «назад»
         * и заголовок с задачей там на месте.
         */
        topBar = {
            // Шапка раздела — как в Ogneliss Mail (2.2.1, SectionTopBar): поиск и фильтр — у списка
            if (!pickForPinning) SectionTopBar(
                // Открыт отбор («Избранные», «С заметкой»…) — его название, раздел — строкой ниже
                title = stringResource(
                    com.ogneliss.dialer.ui.components.CONTACT_FILTER_OPTIONS
                        .firstOrNull { it.first == contactFilter && contactFilter != ContactFilter.ALL }?.second
                        ?: R.string.nav_contacts
                ),
                subtitle = if (contactFilter != ContactFilter.ALL) stringResource(R.string.nav_contacts) else null,
                // Поиск и отборы — в меню (2.4.0; отборы с 2.9.36 — кнопкой «Фильтры»).
                // 2.9.2: «Меню» и в «⋮» — его можно убрать с панели (PanelSlots)
                onOpenMenu = { menuOpen = true }
            )
            if (pickForPinning) com.ogneliss.dialer.ui.components.ScreenTopBar(
                // Заголовок остаётся заголовком: поле поиска — в нижней панели,
                // где до него дотягивается большой палец. 2.7.0: общая шапка
                title = stringResource(pickTitleRes),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { vm.createContact("") }) {
                        Icon(
                            OgnelissIcons.PersonAdd,
                            contentDescription = stringResource(R.string.action_create_contact)
                        )
                    }
                }
            )
        }
        ,
        /*
         * ПОИСК И ФИЛЬТРЫ ВНИЗУ.
         *
         * Раньше поиск открывался кнопкой в верхней панели: чтобы
         * его активировать, приходилось тянуться через весь экран
         * второй рукой. Список контактов пролистывают большим пальцем,
         * и точка входа в поиск должна быть там же.
         */
        bottomBar = {
            WithPanelBackdrop(panelBackdrop) {
                if (pickForPinning) {
                    // Режим выбора — прежняя панель: поле «Имя» на виду
                    ContactsBottomBar(
                        // Фильтры в шторке: фишки занимали две строки экрана
                        onFilters = { contactFiltersOpen = true },
                        onSwipeToCalls = null,
                        onSwipeToNotes = null,
                        query = search,
                        onQueryChange = { listSearch.query = it },
                        filter = contactFilter,
                        onFilterChange = setContactFilter
                    )
                } else {
                    // Та же панель, что у журнала (1.6.0): разбор в ListPanel
                    // 2.1.0: вправо — соседний раздел «SMS» (карусель журнал → SMS → контакты)
                    val toJournal: () -> Unit = { onOpenSection(MainSection.MESSAGES) }
                    ListPanel(
                        section = MainSection.CONTACTS,
                        // «Создать контакт» — в центре панели (2.1.3, PanelCenter)
                        center = com.ogneliss.dialer.ui.components.PanelCenter(
                            OgnelissIcons.PersonAdd, R.string.action_create_contact, R.string.bar_center_create
                        ) { vm.createContact("") },
                        onOpenSection = onOpenSection,
                        filterActive = contactFilter != ContactFilter.ALL || booksHidden > 0,
                        onDialpad = onOpenDialpad,
                        searching = searching,
                        searchQuery = search,
                        searchHint = stringResource(R.string.contacts_search_hint),
                        onSearchChange = { listSearch.query = it },
                        onCloseSearch = closeSearch,
                        // 2.6.0: поиск всегда на виду, над кнопками (форум; разбор у PanelSearchButton)
                        onOpenSearch = listSearch::start,
                        searchButtonLabel = stringResource(R.string.speed_dial_search),
                        onMenu = { menuOpen = true },
                        // Перелистывание по панели (настройка): вправо — SMS (2.1.0),
                        // влево — заметки, как раньше
                        onSwipeRight = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) toJournal else null,
                        onSwipeLeft = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) onOpenNotes else null,
                        menuContent = {
                            val pinContext = androidx.compose.ui.platform.LocalContext.current
                            val pinToHome: (() -> Unit)? = if (com.ogneliss.dialer.widget.SectionWidgets.pinSupported(pinContext)) {
                                { menuOpen = false; com.ogneliss.dialer.widget.SectionWidgets.requestPin(pinContext, com.ogneliss.dialer.ui.components.MainSection.CONTACTS) }
                            } else null
                            OverflowMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                settings = settings,
                                // «Мой контакт» — как в журнале и SMS (2.4.0): плитки одни во всех разделах
                                ownNumber = ownContact.number,
                                ownPhotoUri = ownContact.photoUri,
                                onOwnNumber = { menuOpen = false; ownContact.open() },
                                onThemeToggle = {
                                    vm.setChoice(
                                        "theme",
                                        if (settings.theme == ThemeMode.DARK) ThemeMode.LIGHT.name
                                        else ThemeMode.DARK.name
                                    )
                                    menuOpen = false
                                },
                                onSettings = { menuOpen = false; onOpenSettings() },
                                onFakeCall = { menuOpen = false; onFakeCall() },
                                onNotes = { menuOpen = false; onOpenNotes() },
                                onReminders = { menuOpen = false; onOpenReminders() },
                                // 2.9.2: «SMS» строкой меню, если её убрали с панели
                                onMessages = { menuOpen = false; onOpenSection(MainSection.MESSAGES) },
                                onHelp = { menuOpen = false; onOpenHelp() },
                                /*
                                 * Отборы — кнопкой «Фильтры» у поиска (2.9.36). Были «Папками» меню
                                 * (2.2.2–2.9.35) — те же варианты, что в шторке ContactFilterSheet; автор,
                                 * 06.12.2026: «уберём раздел „Папки“ — они полностью дублируют фильтры».
                                 */
                                onFilters = { menuOpen = false; contactFiltersOpen = true },
                                // Отбор и скрытые книги — по условию, как число условий у журнала
                                filtersCount = (if (contactFilter != ContactFilter.ALL) 1 else 0) + booksHidden,
                                onSearch = { menuOpen = false; listSearch.start() },
                                // 2.1.0: значок «Контакты» на главный экран (SectionWidgets)
                                onPinToHome = pinToHome,
                                onImportContacts = onImportContacts?.let {
                                    {
                                        menuOpen = false
                                        runCatching { pickVcf.launch(com.ogneliss.dialer.ui.navigation.VCARD_PICK_TYPES) }
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    ) { pad ->
        // Снизу — без поля: лента уходит под остров панели и берёт его высоту
        // внутренним отступом (PanelIsland.kt, 13.12.2026)
        val clearance = pad.calculateBottomPadding()
        Column(Modifier.padding(pad.withoutBottom())) {
            /*
             * ВКЛАДОК БОЛЬШЕ НЕТ.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ УБРАНЫ
             * ══════════════════════════════════════════════════════════════
             * Вкладка «Избранные» дублировала то, что и так есть:
             * избранные показываются отдельной группой в начале общего
             * списка. Человек видел одно и то же двумя способами
             * и вынужден был выбирать между ними без причины.
             *
             * Хуже того, фильтрация внутри вкладки работала неверно —
             * она накладывалась на выбор из шторки и давала пустой
             * список там, где записи есть.
             *
             * Отбор по избранным остался в шторке фильтров: там он
             * один и работает предсказуемо.
             */
            /*
             * ЗАГЛУШКА, ПОКА КОНТАКТЫ ЧИТАЮТСЯ.
             *
             * ── Что было не так ────────────────────────────────────────────
             * Экран не отличал «ещё грузится» от «контактов нет»
             * и показывал пустоту в обоих случаях. При запуске это
             * выглядело так, будто книга опустела, а через мгновение
             * контакты появлялись.
             *
             * Пустота читается как результат, а не как ожидание: человек
             * успевает сделать вывод раньше, чем придут данные.
             *
             * Разбивка по буквам считается в фоне, поэтому пустой grouped
             * бывает и после загрузки контактов — проверяем оба признака.
             *
             * Рисуется НАПРЯМУЮ, без item: этот блок находится в Column,
             * а не в LazyColumn — рядом с EmptyState, который тоже
             * вызывается напрямую. item существует только внутри списка.
             */
            /*
             * Заглушка не показывается при поиске и фильтре.
             *
             * grouped — это результат отбора: при поиске без совпадений
             * он пуст, а контакты давно загружены. Заглушка выглядела бы
             * так, будто приложение ещё ищет, хотя ответ уже есть —
             * совпадений нет.
             *
             * Та же ошибка была в журнале вызовов, см. MainDialerScreen.
             */
            if (grouped.isEmpty() && search.isBlank() && contactFilter == ContactFilter.ALL &&
                (state.loading || shownContacts.isNotEmpty())
            ) {
                CallLogSkeleton()
            }

            // grouped, а не filtered: последний объявлен внутри
            // produceState и снаружи не виден
            // 2.11.14: и при пустом поиске или отборе. Было: условие «книга пуста» —
            // с контактами в книге «ничего не найдено» не показывалось, экран был пустым
            if (grouped.isEmpty() && !state.loading &&
                (shownContacts.isEmpty() || search.isNotBlank() || contactFilter != ContactFilter.ALL)
            ) {
                EmptyState(
                    reason = when {
                        search.isNotBlank() -> EmptyReason.NoSearchResults(search)
                        state.contacts.isNotEmpty() && contactFilter == ContactFilter.FAVOURITES ->
                            EmptyReason.NoFavourites
                        state.contacts.isNotEmpty() -> EmptyReason.NoSearchResults("")
                        /*
                         * Отсутствие разрешения проверяется ПОСЛЕ поиска
                         * и избранных, но ПЕРЕД «контактов нет».
                         *
                         * Причина в том, что без разрешения список пуст
                         * всегда, и подпись «контактов нет» была бы
                         * неправдой: они есть, их просто не дают прочитать.
                         * Этот случай был единственным, который экран
                         * не различал, — в журнале он разбирался, а здесь нет.
                         */
                        !state.hasContactsPermission ->
                            EmptyReason.NoContactsPermission
                        else -> EmptyReason.NoContacts
                    },
                    // Кнопка есть только у «нет доступа» (разбор у requestContacts)
                    onAction = requestContacts,
                    // По центру над островом, а не под ним
                    modifier = Modifier.padding(bottom = clearance)
                )
                return@Column
            }

            /*
             * Оговорка при фильтрах давности («нет звонков — не значит нет
             * общения») снята в 2.1.0: правило автора 07.11.2026, пояснений
             * не показываем. Название фильтра говорит, что отобрано.
             */

            Box(Modifier.fillMaxSize().trackTouch(touchAnchor).panelBackdropSource(panelBackdrop)) {
            // Тень у края прокрутки (2.1.2, Д7 — как в Mail); снизу её нет — там остров
            ListCards {
            LazyColumn(state = listState, modifier = Modifier.scrollEdgeFade(listState, bottomEdge = false)) {

                /*
                 * ПОИСК (2.5.0 — пилюлей вверху списка, форум: «нужно поле поиска
                 * в разделе контактов»). 2.6.0: пилюля уезжала вместе со списком —
                 * форум попросил поле «постоянным и внизу экрана». Теперь оно
                 * в нижней панели над кнопками (ListPanel, PanelSearchButton).
                 */

                val env = ContactListEnv(
                    vm = vm, pickForPinning = pickForPinning, onOpenContact = onOpenContact, state = state,
                    pickContact = pickContact, selectedContact = selectedContactState, selectedAnchorY = selectedAnchorYState,
                    touchAnchor = touchAnchor, settings = settings, search = search, contactFilter = contactFilter,
                    listScrolling = listScrolling, swipeController = swipeController, favourites = favourites,
                    swipeTuning = swipeTuning, reminderNumbers = reminderNumbers, blockedNumbers = blockedNumbers,
                    startHint = startHint, endHint = endHint, swipeActionsFor = swipeActionsFor,
                    swipeEndActionsFor = swipeEndActionsFor, rightMulti = rightMulti, leftMulti = leftMulti, grouped = grouped
                )
                // 2.9.25: разделы — ContactsList.kt (избранные, затем буквы)
                favouriteContacts(env)

                letterSections(env)
                // Под кнопкой псевдозвонка — запас, чтобы последняя строка
                // выходила из-под неё (1.5.7, снимок автора); с 13.12.2026 — и из-под острова
                item {
                    Spacer(Modifier.height(clearance + if (settings[SwitchSetting.FAKE_CALL_BUTTON]) FAB_CLEARANCE else Space.xxl))
                }
            }
            }
            /*
             * БУКВА И БЕГУНОК ПРИ ПРОКРУТКЕ (2.9.35, Б10, обзор контактов П2-4).
             *
             * Сверху по центру — буква раздела у верхнего края, тот же приём,
             * что плавающая дата журнала (FloatingDatePill). Справа — бегунок
             * с пузырём буквы (LetterFastScroll): тянуть его быстрее, чем
             * листать сотни строк. Оба — только пока листают.
             */
            val letterOf = remember(grouped) { letterForKey(grouped) }
            FloatingDatePill(
                listState = listState,
                labelForKey = letterOf,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = Space.s)
            )
            LetterFastScroll(
                listState = listState,
                labelForKey = letterOf,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    // Ниже — остров и кнопка псевдозвонка: бегунок до них не доходит
                    .padding(
                        top = Space.s,
                        bottom = clearance + if (settings[SwitchSetting.FAKE_CALL_BUTTON]) FAB_CLEARANCE else Space.s
                    )
            )
            // «Наверх» — при прокрутке вверх далеко от начала (1.5.7);
            // 2.9.35: под плавающей буквой, как в журнале под датой
            ScrollToTopPill(
                listState,
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = (Space.xxl + Space.m) * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f))
            )
            }
        }
    }

    selectedContact?.let { contact ->
        RecordActionCards(
            group = remember(contact) { contactAsGroup(contact) },
            vm = vm,
            anchorY = selectedAnchorY,
            origin = CardsOrigin.CONTACTS,
            onOpenCard = { onOpenContact(contact.id) },
            onOpenBlockLists = onOpenBlockLists,
            onOpenPinned = onOpenPinned,
            onNewSmsGroup = onNewSmsGroup,
            onDismiss = { selectedContact = null }
        )
    }
}

/**
 * ЗАГОЛОВОК ГРУППЫ В СПИСКЕ.
 *
 * ── Почему фон прозрачный ──────────────────────────────────────────────────
 * Заливка сливалась с карточками: они лежат на surfaceContainerLow,
 * и полоса того же семейства читалась как ещё одна карточка, только
 * пустая.
 *
 * Разделение строится на пустоте: отступ сверху отделяет от предыдущей
 * группы, малый снизу привязывает заголовок к его карточке.
 *
 * ── 1.5.3: полоса раздела (сплошной список) ────────────────────────────────
 * Ниже — история: в 1.4.0–1.5.2 заголовок был подписью без черты над
 * белой карточкой; с 1.5.3 карточек нет, раздел отмечает серая полоса.
 *
 * ── Без черты снизу (1.4.0) ────────────────────────────────────────────────
 * Раньше под заголовком шла линия: карточка почти не отличалась от фона,
 * и без линии было неясно, где начинается группа. Теперь край карточки
 * виден сам (белая на сером в светлой теме), и линия в 6 dp над ним
 * читалась как двойная граница. Заголовок — вровень с содержимым строк
 * (поле экрана + поле карточки, по левому краю аватаров), а не с краем
 * карточки: глаз идёт по одной вертикали от заголовка вниз.
 */
/**
 * Буква раздела списка: первая буква имени, заглавная.
 *
 * «Ё» — под «Е», как в системной книге контактов: отдельной буквы
 * для неё там нет. Имя с цифры или знака — в раздел «#».
 */
internal fun sectionLetter(name: String): Char {
    val first = name.firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: return '#'
    return if (first == 'Ё') 'Е' else first
}

@Composable
fun LetterHeader(letter: String) {
    /*
     * Заглавными — только однобуквенные подписи, то есть буквы алфавита
     * (2.7.0). Было: всё через uppercase — «ИЗБРАННЫЕ», «ЗАКРЕПЛЁННЫЕ»
     * кричали рядом с «Сегодня» (подписи дней, с 2.5.0 — обычным регистром).
     * Стало: «Избранные», «Закреплённые» как есть, буква «А» — заглавная.
     * TalkBack читает исходный текст.
     */
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val shown = if (letter.length == 1) letter.uppercase(locale) else letter
    SectionBand(shown, description = letter)
}

/**
 * Контакт в виде карточки журнала.
 *
 * Нужен фабрике кнопок свайпа: она работает с записями журнала,
 * а здесь у нас контакт без истории вызовов. Переписывать фабрику
 * ради этого не стоит — набор действий и их поведение одинаковы.
 */
internal fun contactAsGroup(contact: Contact, query: String = ""): CallLogGroup {
    val numbers = com.ogneliss.dialer.data.ContactSearch.numbersFor(contact, query)
    val primary = numbers.firstOrNull()
    return CallLogGroup(
        key = "contact:${contact.id}",
        lastCallId = -1,
        number = primary?.value.orEmpty(),
        e164 = primary?.e164.orEmpty(),
        displayName = contact.displayName,
        photoUri = contact.photoUri,
        contactId = contact.id,
        lastType = CallType.INCOMING,
        lastDate = 0, durationSec = 0, count = 0,
        incomingCount = 0, outgoingCount = 0, missedCount = 0, rejectedCount = 0,
        totalDurationSec = 0,
        numbers = numbers.map { it.value },
        subscriptionLabel = null, subscriptionId = null
    )
}
