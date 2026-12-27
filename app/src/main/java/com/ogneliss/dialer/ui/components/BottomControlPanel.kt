package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.shape.CircleShape
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons


import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.ogneliss.dialer.ui.theme.NoteTeal
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.PanelColors
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogFilter
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens


/**
 * НИЖНЯЯ ПАНЕЛЬ УПРАВЛЕНИЯ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ГЛАВНЫЙ ПРИНЦИП: ВСЁ УПРАВЛЕНИЕ ВНИЗУ
 * ══════════════════════════════════════════════════════════════════════════
 * Номер набирают одной рукой, чаще на ходу. Большой палец уверенно
 * достаёт нижнюю треть экрана; верхняя граница комфортной зоны
 * на современном телефоне — примерно 60 % высоты снизу.
 *
 * Всё, что выше, требует перехвата телефона второй рукой или
 * подтягивания пальца — и то и другое на ходу неудобно, а с телефоном
 * в чехле ещё и рискованно.
 *
 * Поэтому здесь собрано ВСЁ, что нажимают: клавиатура, вызов, контакты,
 * фильтры, поиск, меню. Верх экрана отдан карточкам вызовов — их
 * читают и по ним свайпают, но точных нажатий там почти нет.
 *
 * ── Два состояния панели ───────────────────────────────────────────────────
 * СВЁРНУТАЯ — только строка действий. Журнал занимает почти весь экран,
 *   это состояние по умолчанию: чаще открывают приложение посмотреть,
 *   кто звонил, а не набрать номер.
 *
 * РАЗВЁРНУТАЯ — набранный номер, клавиатура и кнопки вызова.
 *
 * Переключение анимировано по высоте: резкое появление клавиатуры
 * сбивает с толку, потому что содержимое списка скачком уезжает вверх.
 */
@Composable
fun BottomControlPanel(
    expanded: Boolean,
    /** Ход жеста «Назад» (2.9.38, Б3): клавиши уменьшаются к краю, пока палец ведёт. */
    dialpadBackProgress: () -> Float = { 0f },
    query: String,
    /** Заметка о набранном номере: показывается строкой над клавишами. */
    noteHint: String? = null,
    sims: List<SimSlot>,
    filter: CallLogFilter,
    voiceAvailable: Boolean,
    pauseLabel: String,
    waitLabel: String,
    onToggleExpanded: () -> Unit,
    onDigit: (Char) -> Unit,
    onLongDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: (slotIndex: Int) -> Unit,
    onAddContact: (String) -> Unit,
    /** Вставка номера из буфера обмена в поле набора. */
    onPaste: (String) -> Unit,
    /**
     * Переключатель «журнал | контакты» (1.6.0, разбор в ListSwitchButton):
     * касание — в контакты, долгое нажатие — список разделов.
     */
    onSwitchList: () -> Unit,
    onOpenSection: (MainSection) -> Unit = {},
    onFilters: () -> Unit,
    onVoice: () -> Unit,
    /**
     * Включение режима множественного выбора.
     *
     * null — кнопки нет: в контактах выбирать нечего, там своя панель.
     */
    onStartSelection: (() -> Unit)? = null,
    /** Режим выбора включён: кнопка тогда показывает выход. */
    selectionActive: Boolean = false,
    /**
     * Поиск буквами (1.6.0) — на месте прежней кнопки «Напоминания»:
     * напоминания на сегодня теперь видны полосой над журналом, а все —
     * в меню и в списке разделов. null — кнопки нет.
     */
    onSearch: (() -> Unit)? = null,
    /**
     * Идёт поиск: вместо строки кнопок — поле ввода (PanelSearchRow),
     * в нём — [query]. Клавиатура набора при этом закрыта.
     */
    searching: Boolean = false,
    searchHint: String = "",
    onSearchChange: (String) -> Unit = {},
    onCloseSearch: () -> Unit = {},
    onMenu: () -> Unit,
    /**
     * Перелистывание на контакты свайпом влево.
     *
     * null — жест выключен настройкой.
     */
    onSwipeToContacts: (() -> Unit)? = null,
    /**
     * «Контакты» кнопкой справа от кнопок вызова (2.7.7, форум, oleg_p:
     * «быстрый переход из журнала с открытой клавиатурой в контакты… внизу
     * справа на клавиатуре есть свободное место»). Было: закрыть клавиатуру,
     * потом перейти. Пара кнопке «скрыть клавиатуру» слева. null — пусто.
     */
    onOpenContacts: (() -> Unit)? = null,
    /**
     * Панель стоит сбоку, а не внизу: широкое окно с открытой
     * клавиатурой. Разбор — в MainDialerScreen, у раскладки журнала.
     *
     * Сбоку у панели все углы скруглены (она стоит рядом со списком,
     * а не выезжает снизу) и нет полоски-ручки: тянуть панель вниз там
     * некуда, а закрыть её можно кнопкой рядом с кнопками вызова.
     * Полоска сбоку отняла бы 20 dp высоты — а её там и так впритык.
     */
    side: Boolean = false,
    /**
     * Вертикальная полоса справа — телефон лёжа (1.2.2). Разбор —
     * у ActionRail ниже.
     */
    rail: Boolean = false,
    /** Высота клавиш, если её диктует место: разбор в Dialpad. */
    dialKeyHeight: androidx.compose.ui.unit.Dp? = null,
    modifier: Modifier = Modifier,
    menuContent: @Composable () -> Unit
) {
    if (rail) {
        Surface(
            color = PanelColors.panel(),
            shape = MaterialTheme.shapes.extraLarge,
            modifier = modifier.panelVerticalSwipeNavigation(
                enabled = onSwipeToContacts != null,
                onSwipeUp = onSwipeToContacts
            )
        ) {
            ActionRail(
                expanded = expanded,
                filter = filter,
                onToggleExpanded = onToggleExpanded,
                onSwitchList = onSwitchList,
                onOpenSection = onOpenSection,
                onStartSelection = onStartSelection,
                selectionActive = selectionActive,
                onMenu = onMenu,
                menuContent = menuContent
            )
        }
        return
    }
    val handleHint = stringResource(R.string.gesture_handle_hint)

    /*
     * РАЗДЕЛЫ СПРАВА (2.9.3, проба; SideSectionRail): ряд кнопок журнала — в колонке,
     * и, пока клавиатура набора и поиск закрыты, панели внизу нет вовсе: списку —
     * вся высота. ActionRow составляется всегда (передаёт колонке «Набор»/«Скрыть»
     * и «Меню», держит окно меню), но ничего не рисует.
     */
    // 2.11.14: и с клавиатурой сбоку — иначе «Меню» и кнопка действия на колонке не работали
    val sideRail = LocalSideRail.current
    if (sideRail != null) {
        ActionRow(
            section = MainSection.JOURNAL,
            expanded = expanded,
            filterActive = filter.isActive,
            menuBadge = filter.activeCount.toString().takeIf { filter.isActive },
            onToggleExpanded = onToggleExpanded,
            onOpenSection = onOpenSection,
            onStartSelection = onStartSelection,
            selectionActive = selectionActive,
            onMenu = onMenu,
            menuContent = menuContent
        )
        if (!side && !expanded && !searching) return
    }

    /*
     * Жест перелистывания на самой панели.
     *
     * Свайп по списку уже занят вызовом и сообщением; добавить
     * туда ещё и переход значило бы заставить приложение угадывать
     * намерение по длине жеста — а цена ошибки высока: вместо
     * перехода уходит звонок.
     *
     * Панель не прокручивается, кнопки на ней срабатывают
     * по нажатию, и горизонтальное движение по ней не означает
     * больше ничего.
     */
    val panelModifier = modifier.panelSwipeNavigation(
        enabled = onSwipeToContacts != null,
        onSwipeLeft = onSwipeToContacts
    )
    val panelBody: @Composable () -> Unit = {
        Column(
            Modifier
                .navigationBarsPadding()
                // Сбоку панель во всю высоту, и клавиши делят её между собой
                .then(if (side) Modifier.fillMaxHeight() else Modifier)
        ) {

            /*
             * ПОЛОСКА-НАМЁК НА ЖЕСТЫ.
             *
             * ══════════════════════════════════════════════════════════════
             * ЗАЧЕМ ОНА
             * ══════════════════════════════════════════════════════════════
             * Свайпы по панели ничем себя не выдают: панель выглядит
             * как ряд кнопок, и тянуть её никто не пробует. Подсказка
             * при первом запуске это решает лишь отчасти — её видят
             * один раз и забывают.
             *
             * Короткая полоска сверху — устоявшийся знак «это можно
             * тянуть». Так помечают шторки и модальные окна во всей
             * системе, и жест человек угадывает без объяснений.
             *
             * ── Почему не текстовая подсказка ──────────────────────────
             * Надпись на панели занимала бы место и читалась бы каждый
             * раз заново, а нужна она однажды. Полоска не отвлекает,
             * но остаётся на виду.
             *
             * Описание для TalkBack при этом текстовое: незрячему
             * человеку полоска ничего не говорит, и жест нужно назвать
             * словами.
             */
            if (!side) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        /*
                         * ЖЕСТ КЛАВИАТУРЫ ЖИВЁТ НА ПОЛОСКЕ.
                         *
                         * ══════════════════════════════════════════════════════
                         * ПОЧЕМУ НЕ НА ПОЛОСЕ С НОМЕРОМ
                         * ══════════════════════════════════════════════════════
                         * Там он не работал: полоса занята кнопками — удаление,
                         * очистка, добавление в контакты. Дочерние элементы
                         * получают касание первыми и потребляют его,
                         * до жеста дело не доходит.
                         *
                         * На полоске нет ничего. Это и есть её назначение:
                         * во всей системе такой знак означает «здесь можно
                         * тянуть», и человек тянет именно за неё.
                         *
                         * Область касания шире самой полоски — на всю ширину
                         * панели и с отступами: попасть в четыре пикселя
                         * высоты пальцем невозможно.
                         */
                        // Пока идёт поиск, полоска клавиатуру набора не открывает:
                        // поле поиска и клавиши спорили бы за одно место (1.6.0)
                        .verticalSwipeGesture(
                            onSwipeUp = if (!expanded && !searching) onToggleExpanded else null,
                            onSwipeDown = if (expanded) onToggleExpanded else null
                        )
                        /*
                         * Полоска теперь ещё и нажимается.
                         *
                         * Пока ряд кнопок был виден всегда, клавиатуру
                         * закрывали кнопкой в нём. Ряд прячется вместе
                         * с открытой клавиатурой, и жест остался бы
                         * единственным способом — а жесту неоткуда
                         * научиться тому, кто его не знает.
                         *
                         * Касание полоски делает то же самое и не требует
                         * ничего знать: на неё смотрят, потому что она
                         * единственное, что отделяет клавиатуру от списка.
                         */
                        .clickable(enabled = !searching, onClick = onToggleExpanded)
                        .semantics {
                            contentDescription = handleHint
                        }
                        // Отступ — после касания (2.11.14): стоял до него, и зоной были
                        // только сами 4 dp полоски, а не область вокруг неё
                        .padding(vertical = Space.s),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        shape = CircleShape,
                        modifier = Modifier.size(width = 32.dp, height = 4.dp)
                    ) {}
                }
            } else {
                Spacer(Modifier.height(Space.s))
            }

            AnimatedVisibility(
                visible = expanded,
                // Сбоку — всё место под строкой номера: ряды клавиш делят
                // его поровну (Dialpad с fillHeight)
                modifier = (if (side) Modifier.weight(1f) else Modifier).predictiveBackScale(
                    dialpadBackProgress,
                    // Снизу — к нижнему краю, сбоку — к правому
                    if (side) TransformOrigin(1f, 0.5f) else TransformOrigin(0.5f, 1f)
                ),
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                /*
                 * СКРЫТИЕ СВАЙПОМ ВНИЗ ПО ПОЛОСЕ НОМЕРА.
                 *
                 * ══════════════════════════════════════════════════════════
                 * ПОЧЕМУ ИМЕННО ЗДЕСЬ, А НЕ ПО КЛАВИШАМ
                 * ══════════════════════════════════════════════════════════
                 * Начать движение вниз с клавиш заманчиво — до верхнего
                 * ряда «1 2 3» ближе всего. Но там жест мешает набору:
                 *
                 * • Палец при быстром наборе не опускается строго
                 *   вертикально — он скользит от клавиши к клавише.
                 *   Часть таких движений система засчитала бы как
                 *   перетаскивание, и клавиатура закрывалась бы
                 *   посреди набора номера.
                 *
                 * • Долгое нажатие на клавише занято: «0» даёт плюс,
                 *   остальные — быстрый набор. Жест поверх этого
                 *   заставил бы различать удержание и удержание
                 *   со сдвигом.
                 *
                 * Полоса с набранным номером свободна: по ней не нажимают
                 * ничего, кроме кнопок удаления справа, а те срабатывают
                 * по касанию.
                 *
                 * Направление совпадает с тем, как убирают системную
                 * клавиатуру и шторку уведомлений — жест уже знаком.
                 */
                Column(if (side) Modifier.fillMaxHeight() else Modifier) {
                    // Жест только на полосе номера, не на всём столбце:
                    // иначе он захватил бы и клавиши, где мешает набору
                    Box(
                        Modifier.verticalSwipeGesture(onSwipeDown = onToggleExpanded)
                    ) {
                        NumberDisplay(
                            query = query,
                            pauseLabel = pauseLabel,
                            waitLabel = waitLabel,
                            onBackspace = onBackspace,
                            onClear = onClear,
                            onAddContact = onAddContact,
                            onPaste = onPaste
                        )
                    }

                    /*
                     * ЗАМЕТКА О НАБИРАЕМОМ НОМЕРЕ.
                     *
                     * ══════════════════════════════════════════════════════
                     * ЗАЧЕМ
                     * ══════════════════════════════════════════════════════
                     * Заметки — то, чего нет у других диалеров, но увидеть
                     * их можно было только в карточке. То есть человек,
                     * набирающий номер вручную, свою же запись
                     * не встречал: «этот номер не отвечает после 18:00»
                     * лежала там, куда он в этот момент не смотрит.
                     *
                     * Подсказка появляется ровно тогда, когда набранное
                     * совпало с номером, у которого есть заметка.
                     * Она ничего не требует и ни на что не нажимается:
                     * это напоминание, а не действие.
                     *
                     * ── Почему одна строка ─────────────────────────────────
                     * Полоса стоит между номером и клавишами. Две строки
                     * сдвинули бы клавиатуру вниз, и цифры оказались бы
                     * не там, где палец их ждёт, — цена выше пользы.
                     */
                    /*
                     * Подсказка появляется раскрытием, а не рывком.
                     *
                     * Она возникает по мере набора: без анимации строка
                     * возникала бы посреди набора и сдвигала клавиатуру
                     * скачком — палец в этот момент уже летит к следующей
                     * цифре. Раскрытие сверху вниз занимает те же
                     * миллисекунды, но движение видно, и промах
                     * не воспринимается как случайность.
                     */
                    AnimatedVisibility(
                        visible = !noteHint.isNullOrBlank(),
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        val hint = noteHint.orEmpty()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FlowUi.screenPadding, vertical = Space.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                OgnelissIcons.StickyNote2,
                                contentDescription = null,
                                modifier = Modifier.size(FlowUi.iconSizeInline),
                                tint = NoteTeal
                            )
                            Spacer(Modifier.width(Space.s))
                            Text(
                                hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }


                    Dialpad(
                        onDigit = onDigit,
                        onLongDigit = onLongDigit,
                        keyHeight = dialKeyHeight,
                        fillHeight = side,
                        modifier = if (side) Modifier.weight(1f) else Modifier
                    )


                    Spacer(Modifier.height(Space.s))


                    /*
                     * ══════════════════════════════════════════════════════
                     * КНОПКА «СКРЫТЬ КЛАВИАТУРУ» — ТАМ, ГДЕ БЫЛА КНОПКА
                     * ЕЁ ОТКРЫТИЯ
                     * ══════════════════════════════════════════════════════
                     * Клавиатуру открывают большой синей кнопкой внизу по
                     * центру. Открыл — кнопка исчезла вместе с рядом
                     * действий, и закрыть можно было свайпом или касанием
                     * полоски сверху. Оба способа надо знать; забыл —
                     * и клавиатура закрывает полэкрана без видимого
                     * выхода.
                     *
                     * Теперь слева от кнопок вызова — небольшая кнопка
                     * со значком «скрыть клавиатуру». Место выбрано
                     * нарочно: нижний край, куда палец уже привык тянуться
                     * за клавиатурой. Открыл внизу — закрыл тоже внизу.
                     *
                     * Значок сменяет значок клавиатуры плавно (Crossfade):
                     * так видно, что это та же кнопка в другом состоянии,
                     * а не новая.
                     *
                     * Небольшая, а не во всю высоту: главное в этом ряду —
                     * вызов, и кнопка скрытия не должна с ним спорить.
                     */
                    /*
                     * 2.7.5: кнопки вызова — круги с подписью карты под ними.
                     * Кнопка «скрыть» — по центру круга (Top + отступ), справа —
                     * пустое место той же ширины: круги стоят по центру экрана,
                     * как на выбранном автором снимке, и не наезжают на кнопку.
                     */
                    /*
                     * 2.8.9: кнопки вызова — прямоугольные со скруглением из настроек
                     * и подписью внутри (CallButtons). «Скрыть клавиатуру»
                     * и «Контакты» — той же формы и высоты: ряд читается одним
                     * блоком, а не кругами вокруг прямоугольников.
                     */
                    val sideShape = MaterialTheme.shapes.medium
                    val sideModifier = Modifier
                        .width(Dimens.MIN_TOUCH_TARGET)
                        .height(callButtonHeight())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        modifier = Modifier.padding(horizontal = FlowUi.contentPadding)
                    ) {
                        FilledTonalIconButton(
                            onClick = onToggleExpanded,
                            shape = sideShape,
                            // Тот же фон, что у клавиш: кнопка стоит в одном
                            // блоке с ними и должна читаться как их соседка
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = PanelColors.key()
                            ),
                            modifier = sideModifier
                        ) {
                            androidx.compose.animation.Crossfade(
                                targetState = expanded,
                                label = "dialpadToggleIcon"
                            ) { open ->
                                Icon(
                                    if (open) OgnelissIcons.KeyboardHide else OgnelissIcons.Dialpad,
                                    contentDescription = stringResource(R.string.a11y_hide_dialpad)
                                )
                            }
                        }

                        // Кнопки вызова: при двух SIM их две, и выбор карты
                        // не требует лишнего шага
                        Box(Modifier.weight(1f)) {
                            CallButtons(
                                sims = sims,
                                enabled = query.isNotEmpty(),
                                onCall = onCall
                            )
                        }
                        // Рядом колонка разделов — «Контакты» уже на ней (2.11.14)
                        if (onOpenContacts != null && !(side && sideRail != null)) {
                            FilledTonalIconButton(
                                onClick = onOpenContacts,
                                shape = sideShape,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = PanelColors.key()
                                ),
                                modifier = sideModifier
                            ) {
                                Icon(OgnelissIcons.Contacts, contentDescription = stringResource(R.string.nav_contacts))
                            }
                        } else Spacer(Modifier.width(Dimens.MIN_TOUCH_TARGET))
                    }


                    Spacer(Modifier.height(Space.m))
                }
            }


            /*
             * СТРОКА ДЕЙСТВИЙ ПРЯЧЕТСЯ ВМЕСТЕ С ОТКРЫТОЙ КЛАВИАТУРОЙ.
             *
             * ══════════════════════════════════════════════════════════════
             * ЗАЧЕМ
             * ══════════════════════════════════════════════════════════════
             * Клавиатура и так занимает нижнюю половину экрана. Ряд
             * кнопок под ней — ещё 68 dp, то есть полторы строки журнала
             * из тех немногих, что остались видны. А нужен он в этот
             * момент меньше всего: человек набирает номер, а не ищет
             * контакты или фильтры.
             *
             * ── Чем закрыть клавиатуру, если кнопки нет ────────────────────
             * Тремя способами, и все они уже были: полоска сверху
             * (свайп вниз или касание), свайп вниз по строке номера,
             * системная кнопка «назад».
             *
             * ── Что НЕ прячется ───────────────────────────────────────────
             * Перелистывание свайпом по панели. Жест висит на самой
             * панели, а не на строке кнопок, поэтому переход к контактам
             * работает и с открытой клавиатурой — как и просили.
             */
            if (searching && !side) {
                // Поиск (1.6.0): поле на месте строки кнопок, той же высоты
                PanelSearchRow(
                    value = query,
                    onValueChange = onSearchChange,
                    hint = searchHint,
                    onClose = onCloseSearch
                )
            } else if (sideRail == null) AnimatedVisibility(
                visible = !expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
            ActionRow(
                section = MainSection.JOURNAL,
                expanded = expanded,
                filterActive = filter.isActive,
                menuBadge = filter.activeCount.toString().takeIf { filter.isActive },
                onToggleExpanded = onToggleExpanded,
                onOpenSection = onOpenSection,
                onStartSelection = onStartSelection,
                selectionActive = selectionActive,
                onMenu = onMenu,
                menuContent = menuContent
            )
            }
        }
    }
    /*
     * ВНИЗУ — ОСТРОВ НАД ЛЕНТОЙ (13.12.2026, PanelIsland.kt): поля по бокам,
     * скруглённые углы, полупрозрачная подложка, лента видна сбоку и сквозь
     * него. Было: плоская полоса от края до края с линией сверху (1.7.0).
     *
     * СБОКУ (широкое окно с клавиатурой) — прежняя панель рядом со списком:
     * все углы скруглены, подложка плотная.
     */
    if (!side) {
        PanelIsland(panelModifier) { panelBody() }
        return
    }
    Surface(
        // Цвет панели общий для всех экранов: разбор в PanelColors
        color = PanelColors.panel(),
        modifier = panelModifier,
        shape = MaterialTheme.shapes.extraLarge,
        /*
         * Без тонального подъёма (было 3 dp).
         *
         * Сама панель от него не менялась: Material подкрашивает только
         * поверхности цвета surface, а у панели свой цвет. Но подъём
         * наследуется вложенными Surface — и кнопка «Скрыть клавиатуру»
         * (FilledTonalIconButton — это Surface) цвета «клавиши» попадала
         * под подкраску: в светлой теме цвет клавиши — белый, ровно
         * такой же, как surface. Material принимал её за surface и
         * подмешивал синеву — кнопка выходила #EAF1FB вместо белого
         * и почти сливалась с панелью, хотя в коде ей задан белый.
         * Найдено по пикселям снимка: клавиши #FFFFFF, кнопка #EAF1FB.
         */
        tonalElevation = 0.dp,
        // Тень (1.5.6, как у навигации Ogneliss Mail) с 1.7.0 — 0: «воздушный» вид
        shadowElevation = PANEL_SHADOW
    ) {
        panelBody()
    }
}


/**
 * Строка действий — общая для журнала и контактов (1.6.0).
 *
 * Центральная кнопка — клавиатура: она крупнее остальных и выделена
 * цветом, потому что это точка входа в основное действие приложения.
 * Расположена по центру, куда большой палец попадает без прицеливания
 * при любом хвате.
 *
 * ── Журнал и контакты — одна строка (1.6.0, вариант «Б») ──────────────────
 * Слева — переключатель «журнал | контакты» и фильтр, справа — поиск
 * и меню. У контактов те же кнопки на тех же местах: фильтр и поиск
 * действуют на открытый список, клавиатура в контактах открывает
 * набор в журнале — там он и живёт.
 */
@Composable
internal fun ActionRow(
    /** Какой раздел открыт — его кнопка подсвечена. */
    section: MainSection,
    expanded: Boolean,
    /** Работает фильтр списка — точка на «Ещё» (фильтры теперь там). */
    filterActive: Boolean,
    /** Метка на «Ещё»: число условий фильтра журнала; null — без числа. */
    menuBadge: String? = null,
    onToggleExpanded: () -> Unit,
    onOpenSection: (MainSection) -> Unit,
    /**
     * Включение режима множественного выбора; кнопка нужна только для
     * выхода из него — включают его из «Ещё» и долгим нажатием.
     */
    onStartSelection: (() -> Unit)? = null,
    /** Режим выбора включён: на месте «Контактов» — «Выйти». */
    selectionActive: Boolean = false,
    /** Главное действие раздела в центре (2.1.3); null — клавиатура набора. */
    center: PanelCenter? = null,
    onMenu: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    /*
     * НИЖНЯЯ ПАНЕЛЬ 2.0.0: ЖУРНАЛ · SMS · [КЛАВИАТУРА] · КОНТАКТЫ · ЕЩЁ.
     *
     * Решение автора: разделы — прямыми кнопками, как в приложениях
     * «Телефон» и «Сообщения»; поиск и фильтры — в «Ещё» (ими пользуются
     * реже, чем переходят между разделами). Признак включённого фильтра
     * остаётся на виду — меткой на «Ещё»: журнал наполовину пуст, и видно
     * почему, не открывая меню.
     *
     * Полоса разделов слева (планшет, LocalNavigationRailShown) уже
     * показывает разделы — тогда здесь только клавиатура и «Ещё».
     */
    /*
     * 2.9.2 — ВАРИАНТ «А» И КОНСТРУКТОР (автор 23.11.2026). Пять равных ячеек:
     * четыре места из конструктора (LocalPanelSlots, разбор в PanelSlots) и
     * центральная кнопка между ними. Значки — на одной линии, подписи — на
     * другой; выбранный раздел — цветом акцента, центр — сплошной кнопкой
     * (LabeledIconButton.filled). Было (2.0.0–2.9.1): разделы фиксированно
     * «Журнал · SMS · [центр] · Контакты · Меню», выбранный и центр — тоновой
     * подложкой, центр крупнее и по середине ряда, ниже значков.
     *
     * Полоса разделов слева (планшет, LocalNavigationRailShown) уже показывает
     * разделы — тогда здесь только центр и «Меню».
     */
    val railShown = com.ogneliss.dialer.ui.adaptive.LocalNavigationRailShown.current
    // У SMS, контактов и напоминаний отбор один — «1» (2.11.14); до того метка была только у журнала
    val badge = menuBadge ?: "1".takeIf { filterActive }
    /*
     * РАЗДЕЛЫ СПРАВА (2.9.3, проба; разбор в SideSectionRail): ряд не рисуется —
     * центральная кнопка и «Меню» уходят в колонку у правого края. Окно «Меню»
     * остаётся здесь: у каждого раздела свои папки и инструменты.
     */
    val sideRail = LocalSideRail.current
    if (sideRail != null && !railShown) {
        val owner = androidx.compose.runtime.remember { Any() }
        val sideActions = SideRailActions(
            centerIcon = when {
                center != null -> center.icon
                expanded -> OgnelissIcons.KeyboardArrowDown
                else -> OgnelissIcons.Dialpad
            },
            centerLabelRes = when {
                center != null -> center.labelRes
                expanded -> R.string.bar_center_hide
                else -> R.string.bar_center_dial
            },
            centerDescription = stringResource(
                when {
                    center != null -> center.descriptionRes
                    expanded -> R.string.dialpad_hide
                    else -> R.string.dialpad_show
                }
            ),
            onCenter = center?.onClick ?: onToggleExpanded,
            onMenu = onMenu,
            menuBadge = badge
        )
        androidx.compose.runtime.SideEffect { sideRail.publish(owner, sideActions) }
        androidx.compose.runtime.DisposableEffect(sideRail, owner) {
            onDispose { sideRail.withdraw(owner) }
        }
        Box { menuContent() }
        return
    }
    val slots = LocalPanelSlots.current
    val menuOnPanel = railShown || com.ogneliss.dialer.settings.PanelSlot.MENU in slots
    val exitShown = selectionActive && onStartSelection != null
    val centerLabelRes = when {
        center != null -> center.labelRes
        expanded -> R.string.bar_center_hide
        else -> R.string.bar_center_dial
    }
    /*
     * ОДИН РАЗМЕР ПОДПИСЕЙ В РЯДУ (2.9.11, обзор интерфейса, автор согласен). При
     * крупном шрифте подписи ужимались каждая сама: «Контакты» мельче «Журнала»
     * и «SMS». Теперь каждая знает подписи всего ряда (FitText.peers) и ужимается
     * по самой широкой — ячейки равные, размер выходит один.
     */
    val rowLabelRes: List<Int> = buildList {
        if (!railShown) (0..1).forEach { i -> slotLabelRes(slots.getOrNull(i), i, exitShown)?.let(::add) }
        add(centerLabelRes)
        if (railShown) add(R.string.bar_menu)
        else (2..3).forEach { i -> slotLabelRes(slots.getOrNull(i), i, exitShown)?.let(::add) }
    }
    val rowLabels = rowLabelRes.map { stringResource(it) }
    val menuCell: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier, contentAlignment = Alignment.Center) {
            Box {
                LabeledIconButton(OgnelissIcons.Menu, R.string.bar_menu, onMenu, fitLabel = true, labelPeers = rowLabels)
                // Отметка включённого фильтра — на значке фильтра в шапке раздела (2.2.1, SectionTopBar)
                if (badge != null) CountBadge(Modifier.align(Alignment.TopEnd)) { Text(badge) }
                menuContent()
            }
        }
    }
    val slotCell: @Composable (Int, Modifier) -> Unit = { index, modifier ->
        val slot = slots.getOrNull(index)
        when {
            // Режим выбора: выход там, где палец (крестик в шапке дальше) — на первом месте справа
            index == 2 && exitShown -> LabeledIconButton(
                icon = OgnelissIcons.Close,
                labelRes = R.string.bar_exit,
                onClick = onStartSelection,
                tint = MaterialTheme.colorScheme.primary,
                selected = true,
                fitLabel = true,
                labelPeers = rowLabels,
                modifier = modifier
            )
            slot == null -> Spacer(modifier)
            slot == com.ogneliss.dialer.settings.PanelSlot.MENU -> menuCell(modifier)
            else -> SectionButton(slot.toSection(), section, onOpenSection, modifier, rowLabels)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            // Высота та же, что у панели контактов (FlowUi.panelRowHeight)
            .height(FlowUi.panelRowHeight())
            .padding(horizontal = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        /*
         * РАВНЫЕ ДОЛИ (2.6.0, крайние настройки: шрифт 160 %, масштаб 110 %,
         * экран 360 dp): каждой кнопке — пятая часть ряда, длинная подпись
         * ужимается (FitText), а не отнимает место у соседа.
         */
        if (railShown) {
            Spacer(Modifier.weight(2f))
        } else {
            slotCell(0, Modifier.weight(1f))
            slotCell(1, Modifier.weight(1f))
        }

        LabeledIconButton(
            icon = when {
                center != null -> center.icon
                expanded -> OgnelissIcons.KeyboardArrowDown
                else -> OgnelissIcons.Dialpad
            },
            labelRes = centerLabelRes,
            onClick = center?.onClick ?: onToggleExpanded,
            filled = true,
            fitLabel = true,
            labelPeers = rowLabels,
            // TalkBack — действие, а не короткая подпись (было так и до 2.9.2)
            contentDescription = stringResource(
                when {
                    center != null -> center.descriptionRes
                    expanded -> R.string.dialpad_hide
                    else -> R.string.dialpad_show
                }
            ),
            modifier = Modifier
                .weight(1f)
                .verticalSwipeGesture(
                    onSwipeUp = if (!expanded) onToggleExpanded else null,
                    onSwipeDown = if (expanded) onToggleExpanded else null
                )
        )

        if (railShown) {
            Spacer(Modifier.weight(1f))
            menuCell(Modifier.weight(1f))
        } else {
            slotCell(2, Modifier.weight(1f))
            slotCell(3, Modifier.weight(1f))
        }
    }
    // «Меню» убрали с панели — окно меню всё равно нужно: его открывает «⋮» в шапке
    if (!menuOnPanel) Box { menuContent() }
}

/**
 * Места нижней панели (2.9.2, конструктор): задаются в корне (RootScreen) по
 * настройке и роли SMS. По умолчанию — порядок для приложения SMS по умолчанию.
 */
val LocalPanelSlots = androidx.compose.runtime.staticCompositionLocalOf {
    com.ogneliss.dialer.settings.PanelSlots.defaults(smsDefault = true)
}

/** Раздел места на панели; у «Меню» раздела нет. */
internal fun com.ogneliss.dialer.settings.PanelSlot.toSection(): MainSection = when (this) {
    com.ogneliss.dialer.settings.PanelSlot.JOURNAL -> MainSection.JOURNAL
    com.ogneliss.dialer.settings.PanelSlot.MESSAGES -> MainSection.MESSAGES
    com.ogneliss.dialer.settings.PanelSlot.CONTACTS -> MainSection.CONTACTS
    com.ogneliss.dialer.settings.PanelSlot.NOTES -> MainSection.NOTES
    com.ogneliss.dialer.settings.PanelSlot.REMINDERS -> MainSection.REMINDERS
    com.ogneliss.dialer.settings.PanelSlot.MENU -> error("PanelSlot.MENU") // у «Меню» нет раздела: ActionRow и конструктор разбирают его раньше
}

/**
 * ГЛАВНОЕ ДЕЙСТВИЕ РАЗДЕЛА — В ЦЕНТРЕ ПАНЕЛИ (2.1.3, дизайн-система Д6).
 *
 * Автор, 11.11.2026: «в окне SMS кнопку „Написать“ лучше менять на
 * клавиатуру, а не сбоку. А в контактах вместо клавиатуры — „Создать
 * контакт“». Как в Ogneliss Mail, где в центре панели — «Создать»:
 * журнал — клавиатура набора, SMS — «Написать», контакты — «Создать
 * контакт». Плавающей кнопки над списком больше нет — она закрывала
 * время последней строки. Клавиатура набора из SMS и контактов —
 * сдвигом вверх по центральной кнопке (как в журнале) или через «Журнал».
 */
internal class PanelCenter(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val descriptionRes: Int,
    /** Короткая подпись под кнопкой (2.9.2, вариант «А»): «Написать», «Создать». */
    val labelRes: Int = descriptionRes,
    val onClick: () -> Unit
)

/** Кнопка раздела на нижней панели: открытый раздел подсвечен. */
@Composable
private fun SectionButton(
    target: MainSection,
    current: MainSection,
    onOpenSection: (MainSection) -> Unit,
    modifier: Modifier = Modifier,
    /** Подписи всего ряда — один размер (2.9.11, FitText.peers). */
    rowLabels: List<String> = emptyList()
) {
    LabeledIconButton(
        icon = target.icon(selected = current == target),
        labelRes = target.labelRes,
        onClick = { onOpenSection(target) },
        selected = current == target,
        fitLabel = true,
        labelPeers = rowLabels,
        modifier = modifier
    )
}

/** Подпись места панели [index] (2.9.11, для общего размера ряда); пустое место — null. */
private fun slotLabelRes(slot: com.ogneliss.dialer.settings.PanelSlot?, index: Int, exitShown: Boolean): Int? = when {
    index == 2 && exitShown -> R.string.bar_exit
    slot == null -> null
    slot == com.ogneliss.dialer.settings.PanelSlot.MENU -> R.string.bar_menu
    else -> slot.toSection().labelRes
}


@Composable
private fun ActionRail(
    expanded: Boolean,
    filter: CallLogFilter,
    onToggleExpanded: () -> Unit,
    onSwitchList: () -> Unit,
    onOpenSection: (MainSection) -> Unit,
    onStartSelection: (() -> Unit)?,
    selectionActive: Boolean,
    onMenu: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    /*
     * ПОДПИСИ В БОКОВОЙ КОЛОНКЕ (1.3.4, 04.10.2026, замечание аудита
     * «боковая панель без подписей»).
     * Было: showLabel = false у всех кнопок — лёжа кнопки были немыми.
     * Стало: подписи по той же настройке «Подписи под кнопками», что
     * и в нижней панели, — если по высоте помещаются пять кнопок с подписями
     * (около 340 dp). Колонка фиксированной ширины 80 dp — как стандартная
     * боковая навигация Material; длинные слова ужимает FitText.
     */
    BoxWithConstraints(
        Modifier
            .fillMaxHeight()
            .navigationBarsPadding()
            .width(RAIL_WIDTH)
    ) {
    val labels = com.ogneliss.dialer.ui.theme.LocalAppearance.current.buttonLabels &&
        maxHeight >= RAIL_MIN_HEIGHT_WITH_LABELS
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Space.s, vertical = Space.m),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1.6.0: переключатель «журнал | контакты»; в узкой полосе
        // маленький кружок соседнего списка — на углу «таблетки»
        ListSwitchButton(
            current = MainSection.JOURNAL,
            onSwitch = onSwitchList,
            onOpenSection = onOpenSection,
            compact = true,
            showLabel = labels
        )
        // Как центральная кнопка нижней панели (1.5.6): голубая, с тенью
        FloatingActionButton(
            onClick = onToggleExpanded,
            shape = OgnelissShapeTokens.callButton,
            containerColor = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.navIndicator,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            elevation = FloatingActionButtonDefaults.elevation(
                defaultElevation = FAB_ELEVATION,
                pressedElevation = FAB_ELEVATION,
                focusedElevation = FAB_ELEVATION,
                hoveredElevation = FAB_ELEVATION
            ),
            modifier = Modifier.size(width = FAB_HEIGHT, height = FAB_HEIGHT)
        ) {
            Icon(
                // Клавиатура открывается слева от полосы — стрелка туда же
                if (expanded) OgnelissIcons.KeyboardArrowRight else OgnelissIcons.Dialpad,
                contentDescription = stringResource(
                    if (expanded) R.string.dialpad_hide else R.string.dialpad_show
                )
            )
        }
        if (selectionActive && onStartSelection != null) {
            LabeledIconButton(
                icon = OgnelissIcons.Close,
                labelRes = R.string.bar_exit,
                onClick = onStartSelection,
                tint = MaterialTheme.colorScheme.primary,
                showLabel = labels,
                fitLabel = true,
                selected = true
            )
        }
        // Поиск и фильтры — в «Ещё» (2.0.0); включённый фильтр — меткой здесь
        Box {
            LabeledIconButton(OgnelissIcons.Menu, R.string.bar_menu, onMenu, showLabel = labels, fitLabel = true)
            if (filter.isActive) {
                CountBadge(Modifier.align(Alignment.TopEnd)) { Text(filter.activeCount.toString()) }
            }
            menuContent()
        }
    }
    }
}

/** Ширина боковой колонки — как у стандартной боковой навигации Material. */
private val RAIL_WIDTH = 80.dp

/**
 * Высота, с которой подписи помещаются: четыре кнопки по 40 dp с подписью
 * и отступами (~64 dp) + кнопка клавиатуры 56 dp + поля 24 dp ≈ 336 dp.
 */
private val RAIL_MIN_HEIGHT_WITH_LABELS = 340.dp

/**
 * Центральная кнопка клавиатуры (1.5.6) — как в Ogneliss Mail: 64 × 56.
 * Высота — минимальная у FloatingActionButton (56 dp). Тень — 0 с 1.7.0
 * («воздушный» вид): кнопку выделяет цвет, а не подъём; было 3 dp.
 */
private val FAB_HEIGHT = 56.dp
private val FAB_ELEVATION = 0.dp

/** Тень панели сбоку: 6 dp с 1.5.6, 0 с 1.7.0; внизу с 13.12.2026 — остров с краем-линией (PanelIsland). */
private val PANEL_SHADOW = 0.dp
