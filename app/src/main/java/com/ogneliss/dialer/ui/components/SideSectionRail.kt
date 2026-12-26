package com.ogneliss.dialer.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space

/**
 * РАЗДЕЛЫ СПРАВА — КОЛОНКА ВМЕСТО НИЖНЕЙ ПАНЕЛИ (2.9.3, ПРОБА).
 *
 * Автор, 23.11.2026, по своему макету: «рассмотреть экспериментальный вариант
 * расположения переключения окон сбоку… первый вариант мне нравится. И надо
 * посмотреть, как лучше сделать, чтобы основные кнопки не перекрывались»;
 * затем: «давай попробуем сделать. Возможно, придётся изменить весь интерфейс,
 * чтобы всё было логично».
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК УСТРОЕНО
 * ══════════════════════════════════════════════════════════════════════════
 * • Колонка — отдельная, рядом со списком, а не поверх него: справа в каждой
 *   строке журнала, SMS и контактов — кнопка звонка, и плавающие кнопки её
 *   закрывали бы. Список становится уже на ширину колонки, зато ничего
 *   не перекрыто.
 * • В колонке — «Меню» наверху, кнопка действия раздела («Набор», «Написать»,
 *   «Создать») в самом низу и между ними пункты «Колонки справа» (RailItem):
 *   первый — у кнопки действия, дальше вверх. Было (2.9.3): места нижней панели
 *   сверху вниз; 2.9.6 — кнопка действия внизу; 2.9.8 — «Меню» наверху
 *   и инструменты меню на колонке; 2.9.9 — свой порядок и показ, снизу вверх.
 * • Внизу экрана остаётся только нужное в этот момент: постоянное поле поиска
 *   (контакты, заметки, напоминания), клавиатура набора и поиск журнала, когда
 *   они открыты. Списку — вся высота.
 * • Только в разделах-списках (журнал, SMS, контакты, заметки, напоминания):
 *   в переписке, карточке и настройках колонки нет — там нужна ширина.
 *
 * ── Откуда колонка знает центральную кнопку и «Меню» ───────────────────────
 * Они у каждого раздела свои и живут в его ряду кнопок (ActionRow): «Написать»
 * в SMS, клавиатура в журнале, окно «Меню» со своими папками. В режиме колонки
 * ActionRow ряд не рисует, а передаёт сюда свои действия ([SideRailState]);
 * окно «Меню» остаётся в разделе. Так ни один раздел не пришлось переписывать.
 *
 * Только телефон в портрете и раскладушка (RootScreen): у планшета своя полоса
 * слева, у телефона лёжа — своя колонка кнопок журнала.
 */
@Stable
internal class SideRailState {
    /** Действия открытого раздела; null — раздел их не передал (открыта клавиатура). */
    var actions by mutableStateOf<SideRailActions?>(null)
        private set

    /**
     * Все, кто передал действия и ещё на экране; работают последнего появившегося.
     * До 2.11.14 помнили одного: пока раздел или клавиатура сбоку уходили с анимацией, уходящий
     * мог передать действия последним — и колонка оставалась без «Набора» и «Меню».
     */
    private val published = ArrayList<Pair<Any, SideRailActions>>()

    fun publish(owner: Any, actions: SideRailActions) {
        val at = published.indexOfFirst { it.first === owner }
        if (at >= 0) published[at] = owner to actions else published += owner to actions
        this.actions = published.last().second
    }

    fun withdraw(owner: Any) {
        published.removeAll { it.first === owner }
        actions = published.lastOrNull()?.second
    }

    /**
     * Действия над списком из «⋮» шапки (2.9.6, автор: «кнопку меню перенести наверх
     * и объединить с „Ещё“»): в режиме колонки шапка показывает одну кнопку «Меню»,
     * а её прежние пункты («Выбрать», «Очистить журнал», «Архив») — частью
     * «Действия» в самом меню (OverflowMenu).
     */
    var listActions by mutableStateOf<List<TopBarMenuItem>>(emptyList())
        private set
    private var listOwner: Any? = null

    fun publishList(owner: Any, items: List<TopBarMenuItem>) {
        listOwner = owner
        listActions = items
    }

    fun withdrawList(owner: Any) {
        if (listOwner === owner) {
            listOwner = null
            listActions = emptyList()
        }
    }

    /**
     * «Мой контакт» и псевдозвонок для колонки (2.9.8, автор: «на панель перенесём
     * из „Ещё“ инструменты»). У каждого раздела они свои (в журнале псевдозвонок
     * открывает выбор времени), поэтому их передаёт меню раздела (OverflowMenu),
     * как «⋮» шапки — [listActions]. Разделы-инструменты колонка открывает сама.
     */
    var tools by mutableStateOf<SideRailTools?>(null)
        private set
    private var toolsOwner: Any? = null

    fun publishTools(owner: Any, tools: SideRailTools) {
        toolsOwner = owner
        this.tools = tools
    }

    fun withdrawTools(owner: Any) {
        if (toolsOwner === owner) {
            toolsOwner = null
            tools = null
        }
    }
}

/** Инструменты раздела без своего раздела: null — в этом разделе строки нет. */
internal class SideRailTools(
    val onOwnContact: (() -> Unit)?,
    val onFakeCall: (() -> Unit)?
)

/** Центральная кнопка раздела и «Меню» — для колонки справа. */
internal class SideRailActions(
    val centerIcon: ImageVector,
    val centerLabelRes: Int,
    /** Для TalkBack — действие («Показать клавиатуру»), как у центра нижней панели. */
    val centerDescription: String,
    val onCenter: () -> Unit,
    val onMenu: () -> Unit,
    /** Метка на «Меню» — число условий фильтра журнала; null — без метки. */
    val menuBadge: String?
)

/**
 * Колонка справа включена (RootScreen): разделы-списки не рисуют ряд кнопок
 * внизу, а передают действия сюда. null — нижняя панель, как всегда.
 */
internal val LocalSideRail = staticCompositionLocalOf<SideRailState?> { null }

@Composable
internal fun SideSectionRail(
    state: SideRailState,
    /**
     * Пункты колонки по порядку (2.9.9, RailItem.visible): первый — у кнопки
     * действия, дальше — вверх.
     */
    items: List<com.ogneliss.dialer.ui.screens.RailItem>,
    /** Открытый раздел — отмечен, как на нижней панели. */
    current: MainSection?,
    onOpenSection: (MainSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val actions = state.actions
    val extras = state.tools
    val cell = railCellHeight()
    Surface(
        // Цвет нижней панели и её линия — слева: та же панель, повёрнутая к краю
        color = PanelColors.panel(),
        modifier = modifier
            .fillMaxHeight()
            .width(sideRailWidth())
            .panelStartLine(OgnelissTheme.surfaces.divider)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                .padding(vertical = Space.s),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            /*
             * 2.9.8 (автор: «на панель перенесём из „Ещё“ инструменты и саму кнопку
             * „Ещё“; в режиме панели справа не отмечается активная вкладка»).
             * Сверху — «Меню» (было в шапке, 2.9.6): папки, «Действия», приложение
             * и поиск. В самом низу — кнопка действия раздела.
             *
             * 2.9.9 (автор: «частое — ближе к нижнему правому углу, от кнопки
             * клавиатуры или создания: журнал, SMS, контакты и остальное»; «боковую
             * панель тоже настраивать — порядок, отображение»). Между ними — пункты
             * из настройки «Колонка справа» (RailItem): первый — сразу над кнопкой
             * действия, следующие — выше. Было (2.9.8): разделы из конструктора
             * нижней панели сверху вниз, под ними инструменты меню через черту.
             * Не помещается (низкий экран, крупный шрифт) — середина листается,
             * «Меню» и кнопка действия на месте.
             */
            Box {
                LabeledIconButton(
                    icon = OgnelissIcons.Menu,
                    labelRes = R.string.bar_menu,
                    onClick = { actions?.onMenu?.invoke() },
                    // Выбор нескольких, «Написать», архив: у раздела сейчас нет меню — кнопка
                    // погашена, а не молчит (2.11.14)
                    enabled = actions != null,
                    fitLabel = true,
                    twoLineLabel = true,
                    minLabelScale = RAIL_LABEL_SCALE,
                    modifier = Modifier.fillMaxWidth().heightIn(min = cell)
                )
                // Число условий фильтра журнала — на «Меню», как на нижней панели
                val badge = actions?.menuBadge
                if (badge != null) CountBadge(Modifier.align(Alignment.TopEnd).padding(end = Space.s)) { Text(badge) }
            }
            /*
             * ЛИСТАЕТСЯ ОТ НИЖНЕГО КРАЯ (2.11.14). Было: середина колонки открывалась сверху, и на
             * телефоне лёжа были видны псевдозвонок и «Мой контакт», а «Журнал», «SMS»
             * и «Контакты» — за краем, без признака, что колонка листается. Стало: начало —
             * у кнопки действия, где частое, а у края, за которым есть ещё, — тень.
             */
            val scroll = rememberScrollState()
            Box(Modifier.weight(1f).fillMaxWidth().scrollEdgeFade(scroll as ScrollableState, reverse = true)) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .selectableGroup()
                        .verticalScroll(scroll, reverseScrolling = true),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Снизу вверх: первый пункт — у кнопки действия
                    items.asReversed().forEach { item ->
                        val section = item.section
                        when {
                            section != null -> RailCell(section.icon(selected = section == current), item.railLabelRes, item.labelRes, selected = section == current, tab = true) {
                                if (section != current) onOpenSection(section)
                            }
                            item == com.ogneliss.dialer.ui.screens.RailItem.OWN_CONTACT ->
                                ToolCell(item, shown = extras == null || extras.onOwnContact != null, extras?.onOwnContact)
                            item == com.ogneliss.dialer.ui.screens.RailItem.FAKE_CALL ->
                                ToolCell(item, shown = extras == null || extras.onFakeCall != null, extras?.onFakeCall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.xs))
            // Кнопка действия — сплошная, как центр нижней панели; пока раздел её
            // не передал (открыта клавиатура набора) — пустое место той же высоты
            if (actions != null) {
                LabeledIconButton(
                    icon = actions.centerIcon,
                    labelRes = actions.centerLabelRes,
                    onClick = actions.onCenter,
                    filled = true,
                    fitLabel = true,
                    twoLineLabel = true,
                    minLabelScale = RAIL_LABEL_SCALE,
                    contentDescription = actions.centerDescription,
                    modifier = Modifier.fillMaxWidth().heightIn(min = cell)
                )
            } else {
                Spacer(Modifier.height(cell))
            }
        }
    }
}

/**
 * «Мой контакт» и псевдозвонок. Раздел их сейчас не передал (выбор нескольких, поиск) — место
 * остаётся, погашенным (2.11.14): было — пункты исчезали, и остальные прыгали под пальцем.
 */
@Composable
private fun ToolCell(item: com.ogneliss.dialer.ui.screens.RailItem, shown: Boolean, onClick: (() -> Unit)?) {
    if (shown) RailCell(item.icon, item.railLabelRes, item.labelRes, enabled = onClick != null) { onClick?.invoke() }
}

/**
 * Место колонки: значок и подпись. Открытый раздел (2.9.8, автор: «не отмечается
 * активная вкладка») — кроме цвета акцента, полоса акцента у внутреннего края,
 * со стороны списка: одного цвета на узкой колонке было не видно. Тоновой
 * подложки нет — как на нижней панели («вариант А», 2.9.2).
 */
@Composable
private fun RailCell(
    icon: ImageVector,
    labelRes: Int,
    /** Для TalkBack — подпись без мягкого переноса (RailItem.labelRes, 2.9.11). */
    descriptionRes: Int,
    selected: Boolean = false,
    /** Раздел, а не действие — для TalkBack. */
    tab: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    /*
     * 2.9.11 (обзор интерфейса, автор согласен): подпись — в две строки, длинное
     * слово — переносом по слогам («Мой / контакт», «Напоми- / нания»). Было: одна
     * строка, ужатая до 60 % — при обычном шрифте мельче остального текста.
     * Высота места — не меньше прежней, с двумя строками — больше.
     */
    Box(Modifier.fillMaxWidth().heightIn(min = railCellHeight())) {
        LabeledIconButton(
            icon = icon,
            labelRes = labelRes,
            onClick = onClick,
            selected = selected,
            fitLabel = true,
            twoLineLabel = true,
            minLabelScale = RAIL_LABEL_SCALE,
            tab = tab,
            enabled = enabled,
            contentDescription = stringResource(descriptionRes),
            modifier = Modifier.fillMaxWidth().heightIn(min = railCellHeight())
        )
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .width(SELECTED_MARK_WIDTH)
                    .height(SELECTED_MARK_HEIGHT)
                    .clip(RoundedCornerShape(topEnd = SELECTED_MARK_WIDTH, bottomEnd = SELECTED_MARK_WIDTH))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

/** Полоса открытого раздела (2.9.8): толщина и высота — как у отметки вкладки. */
private val SELECTED_MARK_WIDTH = 3.dp
private val SELECTED_MARK_HEIGHT = 32.dp

/**
 * Ширина колонки (2.9.6, автор: «панель всё ещё очень широкая»; было 72 dp):
 * значок 24 dp и подпись под ним. Длинная подпись («Напоминания») — с 2.9.11
 * в две строки, переносом по слогам; без правил переноса — ужимается (FitText).
 */
@Composable
@ReadOnlyComposable
internal fun sideRailWidth(): Dp =
    if (com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.isShort) RAIL_WIDTH_SHORT else RAIL_WIDTH

/**
 * 2.11.14: 60 dp — только у низкого окна (телефон лёжа): подписей там нет. На раскладушке
 * и планшете — 72 dp: на 60 «Контакты» ужимались мельче 11 sp, а узкой колонку просили для
 * телефона стоя — этого вида больше нет (2.11.0).
 */
private val RAIL_WIDTH_SHORT = 60.dp
private val RAIL_WIDTH = 72.dp

/** Подписи колонки ужимаются не мельче 11 sp — дальше перенос по слогам. */
private const val RAIL_LABEL_SCALE = 0.85f

/**
 * Высота места — не меньше этой (с 2.9.11 — «не меньше»: подпись в две строки
 * выше), чтобы колонка не прыгала без центра.
 */
private val CELL_HEIGHT = 68.dp

/** Низкое окно: подписей нет — место по значку, и на телефоне лёжа видно четыре раздела, а не два. */
private val CELL_HEIGHT_SHORT = 48.dp

@Composable
@ReadOnlyComposable
private fun railCellHeight(): Dp =
    if (com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.isShort) CELL_HEIGHT_SHORT else CELL_HEIGHT
