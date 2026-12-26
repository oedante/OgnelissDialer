package com.ogneliss.dialer.ui.screens

import androidx.compose.ui.unit.Dp
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import com.ogneliss.dialer.ui.components.CountBadge
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.listName

import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.settings.ThemeMode
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ogneliss.dialer.ui.theme.CallGreen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.data.CallLogDateGroup
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.*
import com.ogneliss.dialer.ui.components.CallLogRowState
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.data.RemindersRepository
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle

/*
 * Журнал — меню «Ещё», строка журнала, закреплённые без звонков, подпись плиток псевдозвонка.
 *
 * Вынесено из MainDialerScreen.kt (1.3.4, 04.10.2026, фаза 4 — деление экранов
 * длиннее 2000 строк): вспомогательные части экрана. Видимость private →
 * internal — ими пользуется основной файл. Код не менялся.
 */

/**
 * МЕНЮ — ПАНЕЛЬЮ СПРАВА, КАК В OGNELISS MAIL (2.2.1).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО И ПОЧЕМУ
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 11.11.2026: «за референс UI возьмём Ogneliss Mail… чтобы эти два
 * приложения были полностью похожи по UI и организации элементов и данных».
 * В почте правая кнопка нижней панели — «Меню»: панель выезжает справа,
 * сверху — «Папки» списком, ниже — «Избранное» плитками. Здесь было то же,
 * но с 2.9.36 «Папок» в меню нет (автор, 06.12.2026: «уберём раздел „Папки“ —
 * они полностью дублируют фильтры»): отбор списка — кнопкой «Фильтры» у поиска
 * во всех разделах, «Архив» — строкой «Инструментов» ([onArchive]).
 *
 * Было (2.1.0–2.2.0): шторка снизу с тремя группами плиток. Группа «Список»
 * (поиск, фильтры, выбор, архив, очистка журнала) переехала в шапку раздела
 * (SectionTopBar), как в почте: действия над списком — у списка, а меню —
 * про то, куда перейти.
 */
@Composable
internal fun OverflowMenu(
    expanded: Boolean,
    /** Собственный номер или пусто, если не указан. */
    ownNumber: String = "",
    /** Свой контакт; null — пункта нет (меню контактов, 1.6.0). */
    onOwnNumber: (() -> Unit)? = {},
    /** Фото своего контакта из книги (2.0.0); null — значок. */
    ownPhotoUri: String? = null,
    onDismiss: () -> Unit,
    settings: com.ogneliss.dialer.ui.SettingsState,
    onThemeToggle: () -> Unit,
    onSettings: () -> Unit,
    /** Псевдозвонок: выбор, когда «позвонить». */
    onFakeCall: () -> Unit,
    /** Экран заметок; null — строки нет (2.9.3: меню самих заметок). */
    onNotes: (() -> Unit)?,
    /** Экран напоминаний; null — строки нет (меню самих напоминаний). */
    onReminders: (() -> Unit)?,
    /**
     * Разделы «SMS» и «Контакты» строками «Инструментов» (2.9.2; с 2.9.3 показ —
     * по настройке, MenuTool). null — строки нет (меню самого этого раздела).
     */
    onMessages: (() -> Unit)? = null,
    onContacts: (() -> Unit)? = null,
    /**
     * «Вопросы и ответы» (1.6.0) — после «Настроек»: с вопросом идут
     * в меню, и ответ должен быть там же, а не на сайте.
     */
    onHelp: (() -> Unit)? = null,
    /**
     * «Значок на главный экран» (2.1.0): значок раздела со счётчиком —
     * widget/SectionWidgets. null — пункта нет (журнал; лаунчер не умеет).
     */
    onPinToHome: (() -> Unit)? = null,
    /**
     * «Архив» раздела (журнал, SMS) — последней строкой «Инструментов» (2.9.36). Был
     * папкой «Архив» в «Папках» (2.4.0, автор: «оставим только в панели»); «Папок» больше
     * нет, а вход в архив в панели остаётся. null — строки нет.
     */
    onArchive: (() -> Unit)? = null,
    /**
     * «Поиск» — внизу меню, у большого пальца (2.11.14; до того — вверху; 2.4.0, автор: «перенесём
     * в боковую панель поиск»). Было: значок в шапке раздела. null — нет.
     */
    onSearch: (() -> Unit)? = null,
    /**
     * «Фильтры» — кнопкой у поиска (2.5.0, тогда только в журнале). С 2.9.36 — во всех
     * разделах со списком: отборы контактов, папки SMS и срок напоминаний, бывшие
     * «Папками» меню, открываются шторкой выбора отсюда. null — кнопки нет.
     */
    onFilters: (() -> Unit)? = null,
    /** Сколько условий фильтра включено — число на кнопке; 0 — без числа (выбран «Все»). */
    filtersCount: Int = 0,
    /**
     * «Импорт из файла» (2.11.11, меню «Контактов»): контакты из файла .vcf — строкой
     * «Действий». Закрывает меню сам обработчик. null — строки нет.
     */
    onImportContacts: (() -> Unit)? = null
) {
    /*
     * Разделы справа (2.9.8, автор: «на панель перенесём из „Ещё“ инструменты»):
     * «Мой контакт» и псевдозвонок этого раздела — колонке, даже пока меню закрыто;
     * разделы-инструменты колонка открывает сама. В самом меню «Инструментов» тогда нет.
     */
    val sideRail = com.ogneliss.dialer.ui.components.LocalSideRail.current
    if (sideRail != null) {
        val toolsOwner = androidx.compose.runtime.remember { Any() }
        val railTools = com.ogneliss.dialer.ui.components.SideRailTools(onOwnContact = onOwnNumber, onFakeCall = onFakeCall)
        androidx.compose.runtime.SideEffect { sideRail.publishTools(toolsOwner, railTools) }
        androidx.compose.runtime.DisposableEffect(sideRail, toolsOwner) {
            onDispose { sideRail.withdrawTools(toolsOwner) }
        }
    }
    if (!expanded) return

    val fakeCallLabel = stringResource(R.string.fake_call_title)
    val notesLabel = stringResource(R.string.nav_notes)
    val remindersLabel = stringResource(R.string.nav_reminders)
    val themeLabel = stringResource(
        if (settings.theme == ThemeMode.DARK) R.string.menu_theme_light else R.string.menu_theme_dark
    )
    val settingsLabel = stringResource(R.string.nav_settings)
    val helpLabel = stringResource(R.string.faq_title)
    val importLabel = stringResource(R.string.menu_import_contacts)
    val archive = onArchive?.let { MenuFolder(OgnelissIcons.Archive, stringResource(R.string.archive_title), onClick = it) }

    // Доля, на которую меню сложилось к строке поиска (0 — раскрыто)
    val fold = remember { androidx.compose.animation.core.Animatable(0f) }
    val menuScope = rememberCoroutineScope()
    // 2.10.4: шторкой снизу при любом расположении панели (разбор у MenuSheet)
    MenuSheet(onDismiss = onDismiss, fold = fold) {
        /*
         * МЕНЮ — КАК ОСТАЛЬНОЕ ПРИЛОЖЕНИЕ (2.5.0). Автор, по снимкам меню журнала,
         * SMS и контактов: «почему в разделе Папки находятся фильтры?», «поиск
         * надо перенести вниз», «почему настройки панели только в SMS?», «вид
         * отличается от остального приложения».
         *
         * Сверху вниз (с 2.9.36 — без «Папок», разбор у OverflowMenu):
         * • «Инструменты» — строками (были белые плитки, каких
         *   в приложении больше нигде нет);
         * • внизу, у большого пальца и кнопки «Меню», — приложение: настройки,
         *   справка, тема, значок на главный экран — значками с подписью, как
         *   нижняя панель; и самым низом поиск, а в журнале рядом с ним —
         *   «Фильтры» с числом условий.
         * Подписи частей — обычным регистром, как подписи разделов в настройках
         * (было прописными — выглядело жирнее остального приложения, MenuBand).
         * Верх листается, если не помещается (низкий экран, лёжа); низ — на месте.
         */
        /*
         * «ИНСТРУМЕНТЫ» — В ПОРЯДКЕ И С ПОКАЗОМ ИЗ НАСТРОЙКИ (2.9.3, MenuTool).
         * Автор: «давай сделаем их настраиваемыми, как сейчас раздел папок; по
         * умолчанию всё включено». Было (2.9.2): разделы, стоящие на нижней
         * панели, меню прятало само — без спроса и без способа вернуть.
         * Строка без обработчика (SMS в меню самого раздела SMS) не показывается.
         */
        val tools = buildList {
            // Колонка справа: в меню — только то, чего на колонке нет (2.11.14). Было: ничего, и раздел,
            // выключенный в «Колонке справа», на планшете и лёжа было не открыть вовсе
            val onRail = if (sideRail == null) emptySet() else RailItem.visible(settings.railItems).mapTo(HashSet()) { it.name }
            MenuTool.visible(settings.menuTools).filter { it.name !in onRail }.forEach { tool ->
                when (tool) {
                    // «Мой контакт» — шапкой панели (2.9.31, «Меню» В4), не строкой
                    MenuTool.OWN_CONTACT -> Unit
                    MenuTool.FAKE_CALL -> add(MenuFolder(tool.icon, fakeCallLabel, onClick = onFakeCall))
                    MenuTool.MESSAGES -> if (onMessages != null) {
                        add(MenuFolder(tool.icon, stringResource(tool.labelRes), onClick = onMessages))
                    }
                    MenuTool.CONTACTS -> if (onContacts != null) {
                        add(MenuFolder(tool.icon, stringResource(tool.labelRes), onClick = onContacts))
                    }
                    MenuTool.NOTES -> if (onNotes != null) {
                        add(MenuFolder(tool.icon, notesLabel, onClick = onNotes))
                    }
                    MenuTool.REMINDERS -> if (onReminders != null) {
                        add(MenuFolder(tool.icon, remindersLabel, onClick = onReminders))
                    }
                }
            }
            // «Архив» — последним: не инструмент из настройки порядка, а вход раздела (2.9.36)
            if (sideRail == null) archive?.let(::add)
        }
        // Значок «настроить» у «Инструментов» (корень даёт переход)
        val openTools = LocalOpenMenuTools.current
        val revealSetting = LocalRevealSetting.current
        // Разделы справа (2.9.6): пункты «⋮» шапки — частью «Действия», меню — сверху
        val listActions = sideRail?.listActions.orEmpty()
        // Постоянные — первыми, необязательный («на главный экран») — последним,
        // чтобы его отсутствие (журнал) не сдвигало остальные
        val app = buildList {
            add(MenuFolder(OgnelissIcons.Settings, settingsLabel, onClick = onSettings))
            if (onHelp != null) add(MenuFolder(OgnelissIcons.Help, helpLabel, onClick = onHelp))
            add(
                MenuFolder(
                    if (settings.theme == ThemeMode.DARK) OgnelissIcons.LightMode else OgnelissIcons.DarkMode,
                    themeLabel,
                    onClick = onThemeToggle
                )
            )
            if (onPinToHome != null) add(MenuFolder(OgnelissIcons.AddToHomeScreen, stringResource(R.string.menu_pin_home), onClick = onPinToHome))
            /*
             * «Значки «SMS» и «Контакты»» (2.10.3; форум, ismailoff1984 просил отдельные
             * ярлыки, а они давно есть — в «Расширенных», их не нашли). В меню этих двух
             * разделов, пока значки не включены: ведёт к настройке и подсвечивает её.
             */
            if (onPinToHome != null && revealSetting != null && !settings[SwitchSetting.SECTION_ICONS]) {
                add(
                    MenuFolder(OgnelissIcons.PhoneAndroid, stringResource(R.string.menu_section_icons)) {
                        onDismiss()
                        revealSetting(SECTION_ICONS_ENTRY)
                    }
                )
            }
        }
        /*
         * ПАНЕЛЬ ПО ВЫСОТЕ СОДЕРЖИМОГО (2.9.2, автор выбрал второй из двух снимков:
         * «вариант справа отлично получился»; до того — «очень много пустого
         * пространства»). Панель прижата к низу, к кнопке «Меню»: верх — папки
         * и инструменты (листаются, если не помещаются), низ — «Приложение»
         * плитками и поиск, на месте, у большого пальца.
         */
        /*
         * «МЕНЮ» В4 (2.9.31; автор, 30.11.2026: «не нравится её вид», из четырёх эскизов выбрал
         * «облегчённую справа»). Место прежнее — справа, но:
         * • один фон, без белых карточек на сером (MenuFolderRows/MenuActionRows);
         * • выбранная папка — «пилюлей»;
         * • сверху — «Мой контакт» шапкой с портретом («Добавить свой номер», если номера нет;
         *   было «Номер не указан» первой строкой «Инструментов» — читалось как ошибка) и поиск;
         * • «Приложение» — такими же строками, как всё остальное (были плитки);
         * • панель во всю высоту (было: по высоте содержимого, прижата к низу).
         * Порядок и показ «Инструментов» — прежние (MenuTool); скрытый «Мой контакт» скрывает
         * и шапку.
         */
        // В режиме колонки справа «Мой контакт» — на самой колонке (2.9.8), в меню не повторяем
        val showOwn = onOwnNumber != null &&
            (sideRail == null || RailItem.OWN_CONTACT !in RailItem.visible(settings.railItems)) &&
            MenuTool.OWN_CONTACT in MenuTool.visible(settings.menuTools)
        /*
         * НЕ ПОМЕЩАЕТСЯ — ТЕСНЕЕ (2.9.36, автор: «правая панель не помещается»). Если содержимое
         * листается, меню один раз переходит в тесный вид (LocalMenuCompact: подписи 32 dp,
         * строки 44 dp, шапка и поиск с меньшими полями). Обратно не возвращается, пока открыто:
         * иначе, поместившись, оно снова стало бы просторным и не поместилось бы — дрожало бы.
         */
        val menuScroll = rememberScrollState()
        var compact by remember { mutableStateOf(false) }
        LaunchedEffect(menuScroll.maxValue) { if (menuScroll.maxValue > 0) compact = true }
        androidx.compose.runtime.CompositionLocalProvider(
            com.ogneliss.dialer.ui.components.LocalMenuCompact provides compact
        ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).foldAway(fold)) {
            if (showOwn) {  // showOwn уже включает onOwnNumber != null
                OwnContactHeader(ownNumber, ownPhotoUri) { onDismiss(); onOwnNumber() }
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(menuScroll)) {
                /*
                 * «Действия» (2.9.6): в режиме колонки справа «⋮» шапки объединён
                 * с «Меню» (автор: «кнопку меню перенести наверх и объединить с
                 * „Ещё“») — его пункты здесь, первыми. Пункт закрывает меню.
                 * «Инструментов» в меню тогда нет (они на колонке) — «Архив» здесь же.
                 */
                val actions = listActions.map { item ->
                    MenuFolder(item.icon, item.label, destructive = item.destructive) {
                        onDismiss()
                        item.onClick()
                    }
                } + listOfNotNull(
                    // 2.10.4: «Архив» уже есть в «⋮» SMS — второй строкой не повторяем (снимок автора)
                    archive.takeIf { sideRail != null && listActions.none { it.icon == OgnelissIcons.Archive } },
                    onImportContacts?.let { MenuFolder(OgnelissIcons.FileDownload, importLabel, onClick = it) }
                )
                if (actions.isNotEmpty()) {
                    MenuActionRows(stringResource(R.string.menu_section_actions), actions)
                }
                // Разделы справа (2.9.8): инструменты — на колонке, здесь — только скрытые с неё
                if (sideRail == null || tools.isNotEmpty()) {
                    MenuActionRows(
                        stringResource(R.string.menu_section_tools), tools,
                        onEdit = openTools?.let { open -> { onDismiss(); open() } },
                        editLabel = stringResource(R.string.menu_tools_edit)
                    )
                }
                /*
                 * «Приложение» — строками, как всё меню (2.9.31, В4). 2.9.2–2.9.30 — плитками
                 * (автор: «панелями как раньше»), 2.7.4–2.9.1 — строками.
                 */
                MenuActionRows(stringResource(R.string.menu_section_app), app)
                Spacer(Modifier.height(Space.s))
            }
            }
            /*
             * ПОИСК — ВНИЗУ, ГДЕ ОН И ПОЯВИТСЯ (2.11.14; автор, 26.12.2026: «его лучше перенести
             * вниз в панели, к тому месту, где он появляется. Можно добавить анимацию, что поиск
             * остаётся, а остальное уезжает»). Было (2.9.31–2.11.13): под «Моим контактом» —
             * касание вверху меню, а поле открывалось у нижнего края. Теперь остальное меню
             * складывается вниз ([foldAway]), поиск стоит на месте, и его сменяет поле панели.
             */
            if (onSearch != null || onFilters != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Space.xs, end = Space.s, top = Space.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onSearch != null) SearchPill(
                        stringResource(R.string.nav_search),
                        onSearch = {
                            if (!fold.isRunning) menuScope.launch {
                                // Анимации выключены в телефоне — складывается сразу
                                fold.animateTo(1f, androidx.compose.animation.core.tween(MENU_FOLD_MS))
                                onSearch()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    else Spacer(Modifier.weight(1f))
                    if (onFilters != null) Box(Modifier.graphicsLayer { alpha = 1f - fold.value }) {
                        FiltersButton(filtersCount, onFilters)
                    }
                }
            }
        }
        }
    }
}

/** «Фильтры» у поиска (журнал): число включённых условий; включены — цветом акцента. */
@Composable
private fun FiltersButton(count: Int, onClick: () -> Unit) {
    val label = stringResource(R.string.filter_title)
    // Число — рядом с кнопкой, а не внутри (2.11.14): IconButton обрезает содержимое по кругу,
    // и при шрифте от 160 % от отметки оставался красный клин без цифры
    Box {
        IconButton(onClick = onClick) {
            Icon(
                OgnelissIcons.FilterList,
                contentDescription = label,
                tint = if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (count > 0) CountBadge(Modifier.align(Alignment.TopEnd)) { Text(count.toString()) }
    }
}

/**
 * «МОЙ КОНТАКТ» В МЕНЮ ЛЮБОГО РАЗДЕЛА (2.4.0).
 *
 * Было: плитка только в меню журнала — в SMS и контактах её не было,
 * и плитки стояли в разных разделах на разных местах (автор: «всегда
 * разное расположение элементов»). Теперь одно и то же везде: номер
 * не указан — окно своего номера, указан — своя карточка (OWN_CARD_KEY).
 */
internal class OwnContactEntry(val number: String, val photoUri: String?, val open: () -> Unit)

@Composable
internal fun rememberOwnContactEntry(
    vm: DialerViewModel,
    contacts: List<com.ogneliss.dialer.data.Contact>,
    onOpenOwnCard: () -> Unit
): OwnContactEntry {
    val ownNumber by vm.ownNumber.collectAsStateWithLifecycle()
    var askNumber by remember { mutableStateOf(false) }
    if (askNumber) {
        OwnNumberDialog(
            current = ownNumber,
            onDetect = { vm.detectOwnNumber() },
            onSave = { vm.setOwnNumber(it) },
            onDismiss = { askNumber = false }
        )
    }
    val photo = remember(ownNumber, contacts) { ownPhotoUriOf(ownNumber, contacts) }
    return OwnContactEntry(ownNumber, photo) { if (ownNumber.isBlank()) askNumber = true else onOpenOwnCard() }
}

/*
 * ФОТО СВОЕГО КОНТАКТА В МЕНЮ (2.0.1).
 *
 * Свой номер часто записан в нескольких контактах: полный (два номера,
 * почта, фото) и короткие дубли — с SIM-карты, из мессенджера, «Мой
 * номер». В 2.0.0 брался первый попавшийся, и «Мой контакт» открывал
 * дубль с одним номером. Теперь фото берётся у самого полного из них
 * (больше номеров и почты, с фото — выше). Карточка — по ключу
 * OWN_CARD_KEY (2.1.0).
 */
internal fun ownPhotoUriOf(ownNumber: String, contacts: List<com.ogneliss.dialer.data.Contact>): String? {
    if (ownNumber.isBlank()) return null
    val e164 = PhoneFormatter.toE164(ownNumber)
    val tail = com.ogneliss.dialer.data.CallLogGrouper.tailKey(e164)
    return contacts
        .filter { c ->
            c.numbers.any { it.e164 == e164 || (tail != null && com.ogneliss.dialer.data.CallLogGrouper.tailKey(it.e164) == tail) }
        }
        .sortedWith(
            compareByDescending<com.ogneliss.dialer.data.Contact> { !it.photoUri.isNullOrBlank() }
                .thenByDescending { it.numbers.size + it.emails.size }
        )
        .firstOrNull()
        ?.photoUri
}

/**
 * «Мой контакт» шапкой «Меню» (2.9.31, В4): портрет (или значок) и две строки — «Мой контакт»
 * и свой номер, а если номера нет — «Добавить свой номер». Было (2.5.0–2.9.30): строка
 * «Номер не указан» первой в «Инструментах» — читалась как ошибка (обзор окон, мелочи).
 */
@Composable
private fun OwnContactHeader(ownNumber: String, photoUri: String?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Тесное меню (2.9.36) — поля по вертикали вдвое меньше
    val compact = com.ogneliss.dialer.ui.components.LocalMenuCompact.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s, vertical = if (compact) Space.xxs else Space.xs)
            .clip(MaterialTheme.shapes.large)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = Space.m, vertical = if (compact) Space.xs else Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val photo = photoUri?.takeIf { it.isNotBlank() }
        if (photo != null) {
            com.ogneliss.dialer.ui.components.RowAvatar(photo, size = OWN_AVATAR)
        } else {
            Box(
                Modifier.size(OWN_AVATAR).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(OgnelissIcons.Person, contentDescription = null, tint = scheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.menu_my_contact), style = MaterialTheme.typography.titleMedium)
            Text(
                if (ownNumber.isBlank()) stringResource(R.string.menu_add_own_number)
                else com.ogneliss.dialer.util.PhoneFormatter.format(ownNumber),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

private val OWN_AVATAR = 44.dp

/**
 * Поиск в «Меню»: значок и подпись, касание открывает поле поиска панели, над клавиатурой.
 * Стоит последней строкой (2.11.14) и формой — как то поле (OgnelissShapeTokens.dialKey).
 * В контактах с 2.6.0 — ещё и своё поле в нижней панели (PanelSearchButton).
 */
@Composable
internal fun SearchPill(label: String, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        // 2.9.31 («Меню» В4): тоном темнее фона панели — карточек под ней больше нет
        // (2.7.5–2.9.30: белая пилюля на серо-голубой странице)
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = OgnelissShapeTokens.dialKey,
        modifier = modifier
            .fillMaxWidth()
            // Тесное меню (2.9.36) — поля по вертикали меньше; высота строки та же (48 dp)
            .padding(
                horizontal = Space.m,
                vertical = if (com.ogneliss.dialer.ui.components.LocalMenuCompact.current) Space.xs else Space.s
            )
            .clip(OgnelissShapeTokens.dialKey)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onSearch)
    ) {
        Row(
            Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET).padding(horizontal = Space.l),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(OgnelissIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Space.l))
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * «МЕНЮ» — ШТОРКОЙ СНИЗУ (2.10.4; автор, 12.12.2026: «панель меню не очень удобна
 * в использовании. Может сделаем её шторкой снизу?»).
 *
 * Было (2.2.1–2.10.3): панель у правого края, как выдвижное меню почты, — во всю высоту
 * или, в режиме колонки справа, сверху от кнопки в шапке. До верхних строк было далеко
 * пальцем, а в режиме колонки панель ещё и закрывала саму колонку.
 *
 * Стало: шторка снизу во всю ширину (на планшете — не шире 640 dp, по центру), как
 * «Фильтры» и выбор в настройках: открывается сразу целиком, закрывается касанием
 * по затемнению, «Назад» или движением вниз. Содержимое прежнее — «Мой контакт»,
 * «Действия», «Инструменты», «Приложение», внизу — поиск с «Фильтрами» (2.11.14); длинное
 * листается, поиск и шапка остаются на месте.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuSheet(
    onDismiss: () -> Unit,
    /** Меню складывается к поиску: вместе с содержимым гаснут затемнение и полоска. */
    fold: androidx.compose.animation.core.Animatable<Float, *>,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Фон прежней панели (2.9.31, «Меню» В4): один, без карточек
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        scrimColor = BottomSheetDefaults.ScrimColor.let { it.copy(alpha = it.alpha * (1f - fold.value)) },
        dragHandle = { Box(Modifier.foldAway(fold)) { BottomSheetDefaults.DragHandle() } }
    ) {
        ScaledSheetContent {
            androidx.compose.runtime.CompositionLocalProvider(
                com.ogneliss.dialer.ui.theme.LocalPageTone provides com.ogneliss.dialer.ui.theme.PageTone.TINTED
            ) {
                // Снизу — как у поля поиска на острове панели: поиск меню стоит там же
                Column(Modifier.padding(bottom = Space.l), content = content)
            }
        }
    }
}

/**
 * Сложиться по высоте на долю [fold] (0 — как есть, 1 — ничего): низ уходит за край, верх
 * держится. В шторке, прижатой к низу, это выглядит как «уехало вниз». Доля читается при
 * размещении и отрисовке — содержимое на кадрах движения не составляется заново.
 */
private fun Modifier.foldAway(fold: androidx.compose.animation.core.Animatable<Float, *>): Modifier = this
    .graphicsLayer {
        alpha = 1f - fold.value
        clip = fold.value > 0f
    }
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height * (1f - fold.value)).roundToInt()) { placeable.place(0, 0) }
    }

private const val MENU_FOLD_MS = 240

/*
 * ПЛИТКИ МЕНЮ (2.2.1–2.4.1, `tile_grid.dart` почты) убраны в 2.5.0: белые
 * плитки были только здесь и выглядели чужими в приложении (автор: «вид
 * отличается от остального приложения»). Инструменты — строками, как папки
 * (MenuActionRows); приложение — тоже строками (2.7.4, было — значками
 * с подписью внизу).
 */

/** Название «папки» журнала (2.2.2) — для шапки раздела (с 2.9.36 «Папок» в меню нет). */
internal fun journalFolderLabel(folder: com.ogneliss.dialer.data.JournalFolder): Int = when (folder) {
    com.ogneliss.dialer.data.JournalFolder.ALL -> R.string.journal_folder_all
    com.ogneliss.dialer.data.JournalFolder.MISSED -> R.string.journal_folder_missed
    com.ogneliss.dialer.data.JournalFolder.AWAITING -> R.string.filter_awaiting
    com.ogneliss.dialer.data.JournalFolder.INCOMING -> R.string.journal_folder_incoming
    com.ogneliss.dialer.data.JournalFolder.OUTGOING -> R.string.journal_folder_outgoing
    com.ogneliss.dialer.data.JournalFolder.UNKNOWN -> R.string.filter_unknown
}





/**
 * НАПОМИНАНИЯ НА СЕГОДНЯ — ПОЛОСОЙ НАД ЖУРНАЛОМ (1.6.0, вариант «Б»).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Кнопка «Напоминания» стояла на панели всегда, даже когда напоминаний
 * нет ни одного. Её место занял «Поиск», а то, ради чего на неё
 * нажимали, — «кому я обещал перезвонить сегодня», — теперь видно
 * без нажатия: полосой над журналом, только когда такие есть.
 *
 * Ближайшее — с именем и временем, остальные — числом. Касание
 * открывает экран напоминаний. Полоса — первый элемент списка
 * и уезжает вместе с ним.
 */
@Composable
internal fun TodayRemindersStrip(
    reminders: List<RemindersRepository.Reminder>,
    onOpen: () -> Unit
) {
    val first = reminders.firstOrNull() ?: return
    val context = LocalContext.current
    val time = remember(first.atMillis) {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(first.atMillis))
    }
    val who = first.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(first.e164)
    val title = stringResource(R.string.reminders_today)
    val text = stringResource(R.string.today_strip_text, who, time)
    val more = (reminders.size - 1).takeIf { it > 0 }?.let { n ->
        pluralStringResource(R.plurals.today_strip_more, n, n)
    }
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = OgnelissTheme.surfaces.navIndicator,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FlowUi.groupInset, vertical = Space.xs)
    ) {
        Row(
            Modifier
                .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                .padding(horizontal = Space.m, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(OgnelissIcons.Alarm, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Space.s))
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(title) }
                    append("  ")
                    append(text)
                    if (more != null) {
                        append(" · ")
                        append(more)
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(OgnelissIcons.KeyboardArrowRight, contentDescription = null)
        }
    }
}


// Размеры пунктов меню — общие для приложения, разбор в FlowUi
internal val MENU_ITEM_HEIGHT = FlowUi.menuItemHeight
internal val MENU_ITEM_PADDING = FlowUi.menuItemPadding


/**
 * СТРОКА ЖУРНАЛА.
 */
@Composable
internal fun CallLogRow(
    row: CallLogRowState,
    /** Под заголовком дня — только время (2.9.32, Б7). */
    timeOnly: Boolean = false,
    vm: DialerViewModel,
    state: com.ogneliss.dialer.ui.UiState,
    settings: com.ogneliss.dialer.ui.SettingsState,
    selection: SelectionState<String>,
    swipeController: com.ogneliss.dialer.ui.components.swipe.SwipeRevealController,
    swipeTuning: com.ogneliss.dialer.settings.SwipeTuning,
    startHint: com.ogneliss.dialer.ui.components.swipe.RevealAction?,
    endHint: com.ogneliss.dialer.ui.components.swipe.RevealAction?,
    rightExtra: List<SwipeAction>,
    leftExtra: List<SwipeAction>,
    scope: kotlinx.coroutines.CoroutineScope,
    listScrolling: Boolean,
    swipeKeyPrefix: String = "",
    onOpenSubscriber: (String) -> Unit,
    onLongPress: (CallLogGroup) -> Unit,
    onNeedNumberPicker: (CallLogGroup, List<NumberOption>) -> Unit,
    groupPosition: GroupPosition = GroupPosition.SINGLE,
    /**
     * Долгое нажатие на портрет включает выбор (2.1.0). Нет — у найденных
     * контактов: это не записи журнала, удалять и архивировать в них нечего.
     */
    avatarSelects: Boolean = true
) {
    val group = row.group
    val conversationJournal = settings[com.ogneliss.dialer.settings.SwitchSetting.CONVERSATION_JOURNAL]
    // Несколько действий на сторону — панель кнопок вместо мгновенного действия
    val rightMulti = settings.swipeRight != SwipeAction.NONE && rightExtra.isNotEmpty()
    val leftMulti = settings.swipeLeft != SwipeAction.NONE && leftExtra.isNotEmpty()


    CallLogCard(
        groupPosition = groupPosition,
        row = row,
        timeOnly = timeOnly,
        /*
         * Звонок из строки: касание времени последнего вызова справа
         * (07.12.2026; до этого — зелёная трубка на том же месте).
         *
         * Тот же путь, что у свайпа: через onNeedNumberPicker, если
         * у абонента несколько номеров. Иначе кнопка звонила бы
         * на последний использованный, а свайп спрашивал — и человек
         * получал разное от двух способов сделать одно.
         */
        onCall = {
            /*
             * Тот же путь, что у свайпа вызова.
             *
             * performSwipe сам решает, спросить ли номер и SIM: если
             * у абонента их несколько, появится тот же выбор, что при
             * свайпе. Звонить напрямую значило бы дать двум способам
             * сделать одно разное поведение.
             *
             * 2.9.11: свайп звонит с одной карты («Позвонить с SIM N») —
             * трубка тоже с неё (DialerViewModel.handsetAction).
             */
            vm.performSwipe(vm.handsetAction(), group) { swipeController.close() }
        },
        // Долгое нажатие на время (трубку) — выбор SIM для этого номера (1.8.0);
        // 2.11.7: номер — тот же, что у касания (основной, если включено)
        onCallLongPress = if (state.sims.size > 1) {
            { r -> vm.chooseSim(vm.journalCallNumber(group), DialerViewModel.SimAction.CALL, r.title) }
        } else null,
        searchQuery = state.query,
        selected = selection.isSelected(row.key),
        selectionActive = selection.isActive,
        swipeKey = swipeKeyPrefix + row.key,
        swipeController = swipeController,
        swipeTuning = swipeTuning,
        directStartAction = startHint,
        directEndAction = endHint,
        /*
         * ДВА-ТРИ ДЕЙСТВИЯ НА СВАЙП — ПАНЕЛЬ КНОПОК (1.2.5).
         * Строка сдвигается и ждёт нажатия, как в почтовых клиентах;
         * мгновенного действия в эту сторону нет (onDirect… ниже — null).
         * Одно действие — как было: срабатывает сразу.
         */
        startActions = if (rightMulti) {
            remember(row.key, settings.swipeRight, rightExtra, state.sims) {
                vm.revealActionsFor(settings.swipeRight, rightExtra, group, state.sims)
            }
        } else emptyList(),
        endActions = if (leftMulti) {
            remember(row.key, settings.swipeLeft, leftExtra, state.sims) {
                vm.revealActionsFor(settings.swipeLeft, leftExtra, group, state.sims)
            }
        } else emptyList(),
        /*
         * СВАЙП ВЫКЛЮЧЕН В НАСТРОЙКАХ — ОБРАБОТЧИКА НЕТ ВОВСЕ.
         *
         * Раньше обработчик передавался всегда, даже для «Нет действия».
         * Строка свайпа считает направление рабочим, если обработчик есть
         * (SwipeRevealRow.hasStartDirect), — и выключенный свайп всё равно
         * тянулся: строка уезжала, возвращалась, только ничего не делала.
         * А при обоих выключенных строка продолжала перехватывать
         * горизонтальные движения пальца.
         *
         * Теперь для «Нет действия» — null: направление не тянется,
         * а при обоих выключенных жест отключается целиком.
         */
        onDirectStart = remember(row.key, settings.swipeRight, rightMulti) {
            if (settings.swipeRight == SwipeAction.NONE || rightMulti) null
            else {
                {
                    vm.performSwipe(settings.swipeRight, group) {
                        swipeController.close()
                    }
                }
            }
        },
        onDirectEnd = remember(row.key, settings.swipeLeft, leftMulti) {
            if (settings.swipeLeft == SwipeAction.NONE || leftMulti) null
            else {
                {
                    vm.performSwipe(settings.swipeLeft, group) {
                        swipeController.close()
                    }
                }
            }
        },
        onClick = {
            /*
             * Нажатие — в журнал приложения. Жалоба «после звонка нажатие
             * на запись ничего не делает» пришла с логом, где нажатий
             * не было вовсе, и причину пришлось искать по коду. Теперь
             * видно, какая ветка сработала и с каким ключом.
             */
            when {
                selection.isActive -> {
                    Logger.i("Journal", "Нажатие: режим выбора")
                    selection.toggle(row.key)
                }
                swipeController.isOpen(row.key) -> {
                    Logger.i("Journal", "Нажатие: закрыта раскрытая строка")
                    swipeController.close()
                }
                else -> {
                    Logger.i("Journal", "Нажатие: карточка ${Logger.maskKey(row.key)}")
                    onOpenSubscriber(row.key)
                }
            }
        },
        onLongClick = {
            if (selection.isActive) selection.toggle(row.key)
            else onLongPress(group)
        },
        // Портрет — вход в выбор сразу с этой строкой (2.1.0); тело — карточки, как было
        onAvatarLongClick = if (avatarSelects) {
            {
                swipeController.close()
                selection.start(row.key)
            }
        } else null,
        /*
         * Журнал-беседа (2.11.14, переписка владельца с пользователем): касание — переписка,
         * двойное касание и касание портрета — сразу со «Сведениями» (карточка без истории).
         * В классическом журнале касание и так открывает карточку — двойного нет, касание
         * без ожидания.
         */
        onDoubleClick = if (conversationJournal) {
            { swipeController.close(); onOpenSubscriber(com.ogneliss.dialer.ui.detailsKey(row.key)) }
        } else null,
        onAvatarClick = if (conversationJournal) {
            {
                if (selection.isActive) selection.toggle(row.key)
                else { swipeController.close(); onOpenSubscriber(com.ogneliss.dialer.ui.detailsKey(row.key)) }
            }
        } else null
    )
}


/** Подпись группы давности. */
internal fun dateGroupLabel(group: CallLogDateGroup): Int = when (group) {
    CallLogDateGroup.TODAY -> R.string.date_group_today
    CallLogDateGroup.YESTERDAY -> R.string.date_group_yesterday
    CallLogDateGroup.THIS_WEEK -> R.string.date_group_this_week
    CallLogDateGroup.LAST_WEEK -> R.string.date_group_last_week
    CallLogDateGroup.EARLIER -> R.string.date_group_earlier
}


/**
 * Подпись дня для TalkBack (1.8.1): «29 ОКТЯБРЯ · ЧЕТВЕРГ» → «29 октября,
 * четверг». Прописные он может читать по буквам, а точку посередине —
 * вслух.
 */
internal fun spokenDayLabel(label: String, locale: java.util.Locale): String =
    label.replace(" · ", ", ").lowercase(locale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

internal const val LOAD_MORE_THRESHOLD = 5



/** Закреплённый номер, по которому ещё не было звонков. */
data class PinnedOnlyRow(
    /** Запись закреплённого в настройках — ключ строки списка. */
    val key: String,
    val e164: String,
    val title: String,
    val photoUri: String?,
    /** Ключ карточки: «contact:<id>» или «number:<e164>». */
    val openKey: String
)

/**
 * Строка закреплённого номера без истории.
 *
 * Отличается от журнальной ровно тем, чего у неё нет: типа вызова,
 * даты и длительности. Всё остальное — фотография, имя, звонок
 * по нажатию — то же самое, чтобы строка не выглядела чужой
 * в списке.
 */
@Composable
internal fun PinnedOnlyCard(
    row: PinnedOnlyRow,
    onCall: () -> Unit,
    onOpen: () -> Unit,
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
            // Фото — как у строк журнала (1.3.2): photoUri передавался,
            // но не рисовался, и закреплённый «терял портрет»
            RowAvatar(row.photoUri, name = row.title)
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.listName, maxLines = 1)
                Text(
                    PhoneFormatter.format(row.e164),
                    style = MaterialTheme.typography.bodySmall,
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
        }
    }
}

/**
 * Ширина клавиатуры сбоку. 360 dp — ширина обычного телефона:
 * клавиши того же размера, что человек привык видеть в портрете.
 */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
internal fun sideDialpadWidth(): Dp =
    // Не шире 45 % окна (2.11.14): на небольшом телефоне лёжа журналу рядом оставалось 170 dp
    minOf(SIDE_DIALPAD_MAX, com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.widthDp.dp * SIDE_DIALPAD_SHARE)

private val SIDE_DIALPAD_MAX = 360.dp
private const val SIDE_DIALPAD_SHARE = 0.45f

/**
 * Подпись плитки-действия в окне псевдозвонка (1.3.4, 04.10.2026).
 * Было: Text с cardPadding — текст прижимался к верху высокой плитки
 * (аудит, скриншот автора). Стало: по центру по вертикали, поле слева
 * как у поля «Кто звонит», высота не меньше 56 dp.
 */
@Composable
internal fun FakeCallTileText(label: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = FlowUi.contentPadding, vertical = Space.s),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Пункт настроек отдельных значков разделов (SettingsRegistry, SwitchSetting.SECTION_ICONS). */
private const val SECTION_ICONS_ENTRY = "section_icons"
