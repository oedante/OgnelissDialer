package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.ogneliss.dialer.ui.components.swipe.swipeA11yActions
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.CircleShape
import com.ogneliss.dialer.ui.theme.listName
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import com.ogneliss.dialer.ui.theme.NoteTeal
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import com.ogneliss.dialer.ui.theme.Dimens
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import androidx.compose.ui.graphics.compositeOver
import coil.compose.AsyncImage
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealRow
import com.ogneliss.dialer.ui.theme.LocalAppearance

/**
 * КАРТОЧКА ВЫЗОВА В ЖУРНАЛЕ.
 *
 * ── Почему карточка, а не строка списка ────────────────────────────────────
 * Раньше это была плоская строка `ListItem` на общем фоне. Записи
 * сливались в сплошную ленту, и при беглом взгляде было трудно понять,
 * где кончается одна и начинается другая — особенно когда у записи
 * две-три строки подписи.
 *
 * Карточка со своей поверхностью и скруглением очерчивает запись
 * физически. Это же даёт понятную цель для свайпа: видно, что именно
 * уезжает вбок.
 *
 * ── Уровень поверхности ────────────────────────────────────────────────────
 * surfaceContainerLow: чуть светлее фона в светлой теме и чуть светлее
 * чёрного в тёмной. Разница небольшая намеренно — карточки не должны
 * перетягивать внимание с содержимого на себя.
 *
 * ── Что показано и в каком порядке ─────────────────────────────────────────
 * Слева — о человеке: имя, под ним заметка, номер (по настройке) и подпись
 * определителя. Справа — о последнем вызове (LastCallInfo; просьба автора, 07.12.2026):
 * время, под ним стрелка, SIM и длительность, — и зелёная трубка (2.12.0).
 * Касание времени и трубки — звонок, остальной строки — карточка абонента.
 * Пропущенные выделены цветом ошибки: это единственное, что человек
 * ищет в журнале взглядом.
 */
@Composable
fun CallLogCard(
    /**
     * Готовое состояние строки.
     *
     * Все строки уже отформатированы: карточка ничего не считает.
     * Раньше здесь на каждом кадре прокрутки разбирался номер через
     * libphonenumber и собиралась подпись определителя — при десяти
     * карточках на экране это до шестисот разборов в секунду
     * при бюджете 16 мс на кадр.
     */
    row: CallLogRowState,
    /** Строка под заголовком дня — вместо «Сегодня, 12:48» только «12:48» (2.9.32, Б7). */
    timeOnly: Boolean = false,
    /**
     * Звонок по нажатию на время последнего вызова справа (07.12.2026; до этого —
     * на трубку). У строки без звонков (найденный контакт) — трубкой, как было.
     *
     * null — время не нажимается, касание идёт строке (карточка абонента).
     */
    onCall: ((CallLogRowState) -> Unit)? = null,
    /** Долгое нажатие на время (трубку) — выбор SIM (1.8.0); null — одна карта. */
    onCallLongPress: ((CallLogRowState) -> Unit)? = null,
    searchQuery: String,
    selected: Boolean,
    /**
     * Активен ли режим множественного выбора.
     *
     * Нужен отдельно от `selected`: в режиме выбора аватар заменяется
     * кружком у ВСЕХ строк, включая неотмеченные. Иначе непонятно,
     * какие строки вообще можно отмечать.
     */
    selectionActive: Boolean = false,
    swipeKey: String,
    swipeController: com.ogneliss.dialer.ui.components.swipe.SwipeRevealController,
    swipeTuning: com.ogneliss.dialer.settings.SwipeTuning,
    /** Список прокручивается — свайп на это время выключен. */
    listScrolling: Boolean = false,
    /** Вид прямого действия для подсказки при свайпе. */
    directStartAction: com.ogneliss.dialer.ui.components.swipe.RevealAction? = null,
    directEndAction: com.ogneliss.dialer.ui.components.swipe.RevealAction? = null,
    startActions: List<com.ogneliss.dialer.ui.components.swipe.RevealAction>,
    endActions: List<com.ogneliss.dialer.ui.components.swipe.RevealAction>,
    onDirectStart: (() -> Unit)?,
    onDirectEnd: (() -> Unit)?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /**
     * Долгое нажатие на портрет — режим выбора с этой строкой (2.1.0).
     * Было: портрет — часть строки, долгое нажатие везде открывало
     * карточки действий. Стало (просьба автора, 07.11.2026): портрет —
     * вход в выбор («удалить и архивировать»), тело строки — карточки,
     * как раньше. null — портрет не отдельная цель.
     */
    onAvatarLongClick: (() -> Unit)? = null,
    /**
     * Журнал-беседа (2.11.14, переписка владельца с пользователем: «по одному тапу
     * переписка, по двойному — карточка»): двойное касание строки — беседа сразу со
     * «Сведениями». null — двойного касания нет, и касание срабатывает без ожидания:
     * с двойным одиночное ждёт ~0,3 с, не второе ли это касание.
     */
    onDoubleClick: (() -> Unit)? = null,
    /** Касание портрета (2.11.14, журнал-беседа): сразу «Сведения»; null — как касание строки. */
    onAvatarClick: (() -> Unit)? = null,
    /**
     * Место строки в группе — для вида журнала «Группы по дням».
     * SINGLE — отдельная карточка, как было всегда. Разбор — в JournalStyle.
     */
    groupPosition: GroupPosition = GroupPosition.SINGLE
) {
    /*
     * ФОРМА И ОТСТУПЫ ПО МЕСТУ В ГРУППЕ.
     *
     * Строки одной группы лежат вплотную на общей подложке: скруглены
     * только верх первой и низ последней, зазоров между ними нет,
     * вместо зазора — тонкая линия. Снаружи группа выглядит одной
     * карточкой, как панели в карточке абонента и история вызовов в ней.
     */
    /*
     * СПЛОШНОЙ СПИСОК (1.5.3, макет B): строка во всю ширину экрана, без
     * скруглений и зазоров; между строками — тонкая линия от начала текста.
     * Над первой строкой раздела линии нет — там полоса раздела.
     */
    val shape = androidx.compose.ui.graphics.RectangleShape
    val topGap = 0.dp
    val bottomGap = 0.dp

    // Никаких вычислений: всё пришло готовым

    Card(
        /*
         * ОДИН СЛОЙ ФОНА НА КАРТОЧКУ.
         *
         * Card отвечает только за форму и отступы. Цвет задаёт содержимое:
         * оно знает про режим выбора, а Card — нет, и раньше они красили
         * одну площадь по очереди. На отладке наложения это давало
         * розовый (три слоя) по всему списку.
         */
        colors = CardDefaults.cardColors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .listCard(groupPosition)
            /*
             * Отступы из правил FlowUI, а не числами.
             *
             * Строка журнала и строка контакта должны выглядеть
             * одинаково: человек переключается между вкладками
             * десятки раз в день. Числа в двух местах при первой же
             * правке разойдутся — поправят одно, забудут другое.
             */
            .padding(
                top = topGap,
                bottom = bottomGap
            )
    ) {
        if (groupPosition == GroupPosition.MIDDLE || groupPosition == GroupPosition.LAST) {
            // От начала текста, а не от края: под аватаром линия
            // разрезала бы колонку лиц, по которой глаз бежит вниз
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                RowDivider(Modifier.padding(start = Space.l + LocalAppearance.current.avatarSize + Space.m))
            }
        }
        SwipeRevealRow(
            key = swipeKey,
            controller = swipeController,
            tuning = swipeTuning,
            listScrolling = listScrolling,
            directStartAction = directStartAction,
            directEndAction = directEndAction,
            startActions = startActions,
            endActions = endActions,
            onDirectStart = onDirectStart,
            onDirectEnd = onDirectEnd
        ) {
            val hold = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .holdScale(hold)
                    .fillMaxWidth()
                    // Фон задаётся здесь: содержимое SwipeRevealRow
                    // перекрывает цвет карточки, и отметка выбора
                    // была не видна
                    .background(
                        // Или открыта справа от списка (2.12.0, планшет)
                        if (selected || (!selectionActive && com.ogneliss.dialer.ui.isOpenedBeside(row.key)))
                            MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    // Подписи для TalkBack: долгое нажатие — карточки действий (1.5.8);
                    // в режиме выбора нажатие выбирает — подпись общая
                    .then(
                        if (onDoubleClick != null && !selectionActive) Modifier.combinedClickable(
                            interactionSource = hold,
                            // Журнал-беседа: касание открывает переписку, а не карточку
                            onClickLabel = stringResource(R.string.a11y_open_conversation),
                            onLongClickLabel = stringResource(R.string.a11y_record_actions),
                            onLongClick = onLongClick,
                            onDoubleClick = onDoubleClick,
                            onClick = onClick
                        ) else Modifier.combinedClickableCompat(
                            onClick, onLongClick,
                            onClickLabel = if (selectionActive) null else stringResource(R.string.a11y_cards_open),
                            onLongClickLabel = if (selectionActive) null else stringResource(R.string.a11y_record_actions),
                            source = hold
                        )
                    )
                    /*
                     * Полная фраза («Анна, входящий, вчера») — на самой нажимаемой строке
                     * (2.11.14). Было: на внешней карточке, которую TalkBack не выделяет, —
                     * тип и время вызова не читались. Портрет — не отдельная остановка,
                     * его действия и свайпы — в меню действий строки.
                     */
                    .semantics { contentDescription = row.accessibilityLabel }
                    .then(
                        if (selectionActive) Modifier else Modifier.swipeA11yActions(
                            buildList {
                                if (onAvatarClick != null) {
                                    add(CustomAccessibilityAction(stringResource(R.string.a11y_open_details)) { onAvatarClick(); true })
                                }
                                if (onAvatarLongClick != null) {
                                    add(CustomAccessibilityAction(stringResource(R.string.a11y_avatar_select)) { onAvatarLongClick(); true })
                                }
                            }
                        )
                    )
                    // Поле строки: 6 dp, пока строки делила линия; с 1.7.0
                    // («воздушный» вид) линии нет, и делит отступ — 10 dp.
                    // Высококонтрастная тема — с линией и прежними 6 dp
                    .padding(
                        horizontal = Space.l,
                        // 1.9.0: по плотности списков (Оформление), обычная — как было
                        vertical = LocalAppearance.current.rowPadding(OgnelissTheme.surfaces.outlined)
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // В режиме выбора кружок вместо аватара: он показывает
                // и что строку можно отметить, и отмечена ли она
                if (selectionActive) {
                    com.ogneliss.dialer.ui.components.SelectionMark(selected)
                } else Box(
                    // Портрет — своя цель касания (2.1.0): короткое — как строка, долгое — режим
                    // выбора. 2.11.14: и у найденных контактов в журнале-беседе — без выбора
                    // касание портрета открывало переписку, а не «Сведения»
                    if (onAvatarLongClick != null || onAvatarClick != null) Modifier
                        .clip(CircleShape)
                        .combinedClickableCompat(onAvatarClick ?: onClick, onAvatarLongClick ?: onLongClick)
                        .clearAndSetSemantics {}
                    else Modifier
                ) {
                    /*
                     * ЗНАЧОК ЗАМЕТКИ ВМЕСТО СИЛУЭТА.
                     *
                     * ══════════════════════════════════════════════════════
                     * ЗАЧЕМ
                     * ══════════════════════════════════════════════════════
                     * Когда номера нет в книге, но есть заметка, имя
                     * в строке берётся из неё: вместо цифр человек видит
                     * «сантехник» или «мошенник».
                     *
                     * С обычным силуэтом это выглядело как контакт без
                     * фотографии — и легко принять запись за настоящий
                     * контакт, которого на деле нет.
                     *
                     * Значок «i» отвечает на вопрос сразу: подпись —
                     * ваша пометка, а не имя из телефонной книги.
                     */
                    /*
                     * Своя картинка неизвестных номеров (2.8.5, форум: «если у контакта,
                     * которого нет в книге, есть заметка, картинка не отображается»).
                     * Задана и показывается в списках — она, а значок заметки «i» —
                     * маленьким в углу: что имя — ваша пометка, видно и так.
                     */
                    if (row.titleFromNote) {
                        NoteRowAvatar(row.photoUri)
                    } else {
                        // Имя — только у контактов: незнакомый номер с именем
                        // из определителя остаётся значком (1.3.5)
                        Avatar(
                            row.photoUri,
                            // Буквы — из имени контакта, а не из заметки в заголовке
                            name = if (row.isContact && !row.titleFromNote) row.title else null
                        )
                    }
                }

                Spacer(Modifier.width(Space.m))

                /*
                 * ТЕКСТ — ПО СЕРЕДИНЕ СТРОКИ, СТРОКИ — ОДНОЙ ВЫСОТЫ (27.12.2026, владелец:
                 * «придётся центрировать ближе к середине»).
                 *
                 * Было (2.10.9): столбцу отведена высота трёх строк, содержимое прижато
                 * к верху — имя у всех на одном месте. Но номер в строке по умолчанию
                 * выключен, и под именем обычно одна строка: у большинства записей снизу
                 * оставалась пустая третья строка, а имя стояло выше времени и портрета
                 * (письмо пользователя: «чтобы тоже было симметрично»).
                 *
                 * Стало: высота та же — строки журнала не «прыгают», — а текст по середине,
                 * вровень с портретом, временем и трубкой; так же в SMS, контактах и архиве.
                 * Длиннее трёх строк (заметка или имя в две строки) — столбец растёт.
                 */
                val textBlock = callLogTextBlockHeight(MaterialTheme.typography.listName)
                /*
                 * КРУПНЫЙ ШРИФТ — ВРЕМЯ СТРОКОЙ ПОД ИМЕНЕМ (2.12.0). От 150 % время и трубка
                 * справа забирали половину строки, и от имени оставалось «Сантехник, пос…».
                 * Сведения о вызове встают последней строкой, справа — только трубка.
                 */
                val callBelow = row.count > 0 &&
                    androidx.compose.ui.platform.LocalDensity.current.fontScale >= CALL_BELOW_FONT
                Column(
                    Modifier.weight(1f).heightIn(min = textBlock),
                    verticalArrangement = Arrangement.Center
                ) {
                    /*
                     * Имя и значок напоминания в одной строке.
                     *
                     * weight(fill = false) у имени: оно занимает столько,
                     * сколько нужно, но не выталкивает значок за край —
                     * длинное имя обрежется, значок останется виден.
                     */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                    HighlightedName(
                        name = row.title,
                        query = searchQuery,
                        // Имя — Medium, 1.7.0: полужирное (1.5.6, как в списке писем
                        // Mail) делало журнал тяжёлым; размер — как у почты (1.8.4).
                        // 2.10.9: всегда так, как в контактах и SMS — «Пропущенные
                        // жирным» убрана (разбор в SwitchSetting)
                        // Пропущенный — красным имя, а не время (2.12.4, «Малахит»): кого пропустили,
                        // важнее, чем когда; рядом — стрелка и слово, не один цвет
                        style = MaterialTheme.typography.listName.let {
                            if (row.lastType == CallType.MISSED) it.copy(color = MaterialTheme.colorScheme.error) else it
                        },
                        modifier = Modifier.weight(1f, fill = false),
                        // 2.10.5: «Имена в две строки» — при крупном шрифте (4PDA)
                        maxLines = LocalAppearance.current.nameLines
                    )

                    /*
                     * ЗНАЧОК НАПОМИНАНИЯ РЯДОМ С ИМЕНЕМ.
                     *
                     * Не отдельной строкой: строк в записи и так три,
                     * а напоминание — состояние, а не сведение. Значок
                     * рядом с именем отвечает на вопрос «я собирался
                     * перезвонить этому?» одним взглядом по списку.
                     *
                     * Без подписи: в списке место дорого, а один будильник
                     * ни с чем не спутать. Для чтения с экрана подпись
                     * есть в contentDescription.
                     */
                    if (row.hasReminder) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            OgnelissIcons.Alarm,
                            contentDescription = stringResource(R.string.filter_with_reminder),
                            modifier = Modifier.size(FlowUi.iconSizeSmall),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    }

                    /*
                     * Заметка — сразу под именем, до двух строк.
                     *
                     * Курсив отличает её от имени: это пометка человека,
                     * а не название из телефонной книги, и смешивать их
                     * в одинаковом начертании было бы обманчиво.
                     *
                     * Две строки, а не одна (07.12.2026, просьба автора): тип
                     * вызова, SIM и время ушли вправо, на место трубки
                     * (LastCallInfo), и место под именем теперь у заметки.
                     * Длину по-прежнему ограничивает NoteDisplay (48 знаков).
                     */
                    row.noteLine?.let { noteText ->
                        Text(
                            noteText,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    /*
                     * КОНТАКТ БЕЗ ЗВОНКОВ — НОМЕР ВМЕСТО СТРЕЛКИ.
                     *
                     * При наборе номера в журнал подмешиваются контакты,
                     * с которыми звонков не было: их строки собираются
                     * из книги, а тип вызова им ставится «входящий» просто
                     * потому, что поле обязательное. На экране это давало
                     * стрелку входящего без даты — будто звонок был,
                     * но неизвестно когда. Найдено по снимку экрана
                     * из тестирования (поиск «585»).
                     *
                     * У такой строки показываем номер: при поиске по цифрам
                     * это и есть то, ради чего строка попала в список, —
                     * видно, какой именно номер совпал. Блока последнего
                     * вызова справа у неё нет — там трубка, как раньше.
                     */
                    /*
                     * НОМЕР В СТРОКЕ (2.9.36; форум, oleg_p: «некоторые абоненты звонят
                     * с разных номеров, и мне важно сразу видеть, с каких именно; сейчас
                     * для этого приходится открывать контакт»). По настройке, по умолчанию
                     * выкл. Номер последнего вызова строки. С 07.12.2026 — слева, под
                     * именем и заметкой: он о человеке, а справа — о вызове. Там, где
                     * номер и есть заголовок (незнакомый без заметки) или его нет
                     * (скрытый), — не повторяем.
                     */
                    val numberInRow = LocalAppearance.current.callLogNumber
                    val showNumber = row.count == 0 || (
                        numberInRow &&
                            row.formattedNumber.isNotBlank() && row.formattedNumber != row.title &&
                            !row.group.presentation.hidden
                        )
                    /*
                     * ВТОРАЯ СТРОКА — СТРЕЛКА И ПОЯСНЕНИЕ (2.12.4, «Малахит»). Стрелка стояла справа,
                     * под временем, в одном ряду с SIM и длительностью, — три мелких знака подряд;
                     * а под именем у большинства строк было пусто. Теперь стрелка — слева, перед
                     * номером или «оператор · область»; сказать нечего — словом: «Входящий».
                     */
                    val info = row.infoLabel.takeIf { row.blockedLabel == null && row.warningTag == null }
                    if (row.count > 0) {
                        Spacer(Modifier.height(Space.xxs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LastCallKind(row)
                            Spacer(Modifier.width(Space.xs))
                            if (showNumber) HighlightedNumber(
                                row.formattedNumber,
                                query = searchQuery,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            ) else Text(
                                info ?: stringResource(typeLabelRes(row.lastType)),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (info != null && row.infoIsWarning) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (showNumber) {
                        Spacer(Modifier.height(Space.xxs))
                        // 2.9.35 (Б9): совпавшие цифры номера — жирным, как совпадение в имени
                        HighlightedNumber(
                            row.formattedNumber,
                            query = searchQuery,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    /*
                     * ПОМЕТКА О БЛОКИРОВКЕ ВМЕСТО ПОДПИСИ ОПРЕДЕЛИТЕЛЯ.
                     *
                     * ── Почему вместо, а не вместе ─────────────────────
                     * Две служебные строки подряд превращают карточку
                     * в справку. А выбор очевиден: «Заблокирован — вы
                     * отметили как спам» отвечает, почему звонка не было,
                     * тогда как «Московская обл.» на это не отвечает.
                     *
                     * ── Про цвет ───────────────────────────────────────
                     * Цвет ошибки: для человека это не «внимание, спам»,
                     * а «вы не получили звонок». Второе стоит заметить
                     * обязательно — оно могло быть ошибкой правила.
                     */
                    /*
                     * Пометка о блокировке появляется раскрытием.
                     *
                     * Она возникает не при построении списка, а в ответ
                     * на действие человека: заблокировал номер из меню
                     * длинного нажатия — строка тут же стала выше.
                     * Скачок высоты посреди списка читается как сбой
                     * прокрутки; раскрытие показывает, что это следствие
                     * нажатия.
                     */
                    AnimatedVisibility(
                        visible = row.blockedLabel != null,
                        enter = Motion.unfold(),
                        exit = Motion.fold()
                    ) {
                        val label = row.blockedLabel.orEmpty()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                OgnelissIcons.Block,
                                contentDescription = null,
                                modifier = Modifier.size(FlowUi.iconSizeSmall),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(Space.xs))
                            Text(
                                label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    /*
                     * Метка «спам» или «мошенники» — вместо подписи
                     * определителя, как и блокировка: две служебные
                     * строки подряд превращают карточку в таблицу.
                     *
                     * Значок другой, чем у блокировки: предупреждение,
                     * а не запрет. Номер с меткой звонит как обычно.
                     */
                    if (row.blockedLabel == null) row.warningTag?.let { tag ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                OgnelissIcons.Report,
                                contentDescription = null,
                                modifier = Modifier.size(FlowUi.iconSizeSmall),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(Space.xs))
                            Text(
                                tag,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1
                            )
                        }
                    }

                    // Подпись определителя — только когда нет ни блокировки,
                    // ни метки, и есть что сказать: пустая строка съедала бы
                    // высоту зря
                    // С 2.12.4 она — на строке стрелки; здесь — когда там номер или звонков нет
                    if (showNumber) info?.let { summary ->
                        Spacer(Modifier.height(Space.xxs))
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (row.infoIsWarning)
                                MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (callBelow) LastCallLine(row, timeOnly)
                }

                /*
                 * СЧЁТЧИКОВ В ЖУРНАЛЕ БОЛЬШЕ НЕТ.
                 *
                 * ══════════════════════════════════════════════════════════
                 * ПОЧЕМУ УБРАНЫ
                 * ══════════════════════════════════════════════════════════
                 * «47 вызовов, 20 вх · 27 исх» — сведения, которыми
                 * в списке не пользуются. Просматривая журнал, человек
                 * ищет ответ на другой вопрос: кто звонил последним
                 * и ответил ли я.
                 *
                 * Общая статистика за всё время нужна в одном месте —
                 * в карточке абонента, куда заходят именно за ней.
                 * Там она и осталась.
                 *
                 * ── Что это дало ───────────────────────────────────────────
                 * Строка стала короче и читается быстрее: тип вызова,
                 * имя, время. Заодно исчезла причина растущих чисел —
                 * их просто нет.
                 */

                /*
                 * СПРАВА — ПОСЛЕДНИЙ ВЫЗОВ, А НЕ ТРУБКА (07.12.2026, просьба автора).
                 *
                 * ══════════════════════════════════════════════════════════
                 * БЫЛО
                 * ══════════════════════════════════════════════════════════
                 * Справа — зелёная трубка (кнопка вызова для тех, кто не знает
                 * о свайпе), а тип вызова, SIM, время и длительность — мелкой
                 * строкой под именем. Трубка одна и та же в каждой строке
                 * и ничего не сообщала; под именем не оставалось места заметке.
                 *
                 * ══════════════════════════════════════════════════════════
                 * СТАЛО
                 * ══════════════════════════════════════════════════════════
                 * На месте трубки — сведения о последнем вызове (LastCallInfo).
                 * Звонок остался там же: касание времени звонит, долгое —
                 * выбор SIM, остальная строка открывает карточку. Свайп —
                 * как был.
                 *
                 * ── Когда время не звонит ─────────────────────────────────
                 * В режиме выбора касание означает «отметить», и звонок
                 * посреди выбора был бы неприятной неожиданностью; у скрытого
                 * номера (2.6.0) звонить некуда. В обоих случаях блок только
                 * показывает, а касание уходит строке.
                 *
                 * Строка без звонков (найденный контакт) показывать справа
                 * нечего — у неё трубка, как раньше.
                 *
                 * ── Трубка вернулась (2.12.0, решение владельца 27.12.2026) ──
                 * Что время звонит, по виду строки не понять: проверка глазами
                 * новичка — «чем перезвонить, не видно». Трубка — внутри той же
                 * области, что время: звонит всё, как и привыкли с 07.12.2026.
                 */
                val callable = !selectionActive && onCall != null && !row.group.presentation.hidden
                // callable == true уже значит onCall != null: Kotlin 2 переносит проверку
                // из такой переменной в условия ниже, повторная проверка была бы лишней
                // «Позвонить: имя» — одна на строку, для блока времени и для трубки: второй
                // вызов stringResource с аргументом добавлял неустойчивый аргумент (массив
                // vararg) в метриках Compose
                val callDescription = stringResource(R.string.a11y_call_number, row.title)
                if (row.count > 0 && !callBelow) {
                    Spacer(Modifier.width(Space.xs))
                    val callNow: (() -> Unit)? = if (callable) onCall.let { call -> { call(row) } } else null
                    val chooseSim: (() -> Unit)? = if (callable) onCallLongPress?.let { long -> { long(row) } } else null
                    LastCallInfo(
                        row = row,
                        timeOnly = timeOnly,
                        callDescription = callDescription,
                        onCall = callNow,
                        onCallLongPress = chooseSim,
                        // У скрытого номера и при выборе трубки нет, но место её — чтобы время не прыгало
                        handsetSlot = onCall != null
                    )
                } else if (callable) {
                    Spacer(Modifier.width(Space.xs))

                    // Долгое нажатие — выбор SIM (1.8.0), как у всех кнопок звонка
                    ActionIconButton(
                        icon = OgnelissIcons.Call,
                        contentDescription = callDescription,
                        tint = com.ogneliss.dialer.util.LocalCallAvailability.current.callIconTint(),
                        onClick = { onCall(row) },
                        onLongClick = onCallLongPress?.let { long -> { long(row) } },
                        onLongClickLabel = stringResource(R.string.a11y_choose_sim)
                    )
                }
            }
        }
    }
}

/**
 * ПОСЛЕДНИЙ ВЫЗОВ В СТРОКЕ ЖУРНАЛА — СПРАВА, РЯДОМ С ТРУБКОЙ (07.12.2026, 2.12.0).
 *
 * Две строки, прижатые вправо, и трубка у края — там же, где в контактах:
 *
 *       13:56  ☎       ← время; у закреплённых — с датой: «30 нояб., 18:26»
 *   SIM 1  0:17         ← SIM, длительность
 *
 * Время — первой строкой и крупнее остального: по нему ищут глазами
 * и по нему нажимают. Тип вызова с 2.12.4 — слева, под именем (LastCallKind). Длительность — по настройке (2.9.8), как была; «2 ч 15 мин
 * назад» (2.9.36, «Сколько прошло с вызова») — третьей строкой, тише
 * остального: она нужна тем, кто её включил, и не должна раздвигать блок
 * для остальных.
 *
 * ── Нажатие ────────────────────────────────────────────────────────────────
 * [onCall] — звонок тем же путём, что трубка и свайп (CallLogRow → performSwipe);
 * [onCallLongPress] — выбор SIM. Область — весь блок, от 48 dp в высоту
 * (Dimens.MIN_TOUCH_TARGET), рябь — по его скруглённому прямоугольнику,
 * чтобы было видно, что нажалось именно время, а не строка. TalkBack читает
 * блок кнопкой «Позвонить: имя». [onCall] null — блок не нажимается.
 */
@Composable
private fun LastCallInfo(
    row: CallLogRowState,
    timeOnly: Boolean,
    /** «Позвонить: имя» — подпись кнопки для TalkBack. */
    callDescription: String,
    onCall: (() -> Unit)?,
    onCallLongPress: (() -> Unit)?,
    /** Справа от времени — место трубки (2.12.0); сама трубка — когда есть [onCall]. */
    handsetSlot: Boolean
) {
    val chooseSimLabel = stringResource(R.string.a11y_choose_sim)
    val press = when {
        onCall == null -> Modifier
        onCallLongPress != null -> Modifier.combinedClickableCompat(
            onClick = onCall,
            onLongClick = onCallLongPress,
            onLongClickLabel = chooseSimLabel
        )
        else -> Modifier.clickable(onClick = onCall)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .clip(MaterialTheme.shapes.small)
            .then(press)
            .then(
                if (onCall == null) Modifier
                else Modifier.semantics {
                    role = Role.Button
                    contentDescription = callDescription
                }
            )
            // Трубка — на том же месте, что у строк контактов: 12 dp до края (кнопка 48, значок 24)
            .padding(start = Space.s, end = if (handsetSlot) HANDSET_END else Space.s, top = Space.xs, bottom = Space.xs)
    ) {
    Column(horizontalAlignment = Alignment.End) {
        LastCallTime(row, timeOnly)
        Spacer(Modifier.height(Space.xxs))
        Row(verticalAlignment = Alignment.CenterVertically) { LastCallMarks(row) }
        LastCallAge(row)
    }
    if (handsetSlot) {
        Spacer(Modifier.width(Space.m))
        if (onCall != null) Icon(
            OgnelissIcons.Call,
            // Подпись — у всей области
            contentDescription = null,
            tint = com.ogneliss.dialer.util.LocalCallAvailability.current.callIconTint(),
            modifier = Modifier.size(HANDSET)
        ) else Spacer(Modifier.width(HANDSET))
    }
    }
}

/**
 * Сведения о последнем вызове строкой под именем (2.12.0) — при крупном шрифте: то же,
 * что в [LastCallInfo], в том же порядке; не помещается (дата у закреплённых, длительность) —
 * переносится, а не обрезается.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LastCallLine(row: CallLogRowState, timeOnly: Boolean) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = Space.xxs)
    ) {
        LastCallTime(row, timeOnly)
        Row(verticalAlignment = Alignment.CenterVertically) { LastCallMarks(row) }
        LastCallAge(row)
    }
}

/** Когда был последний вызов: под заголовком дня — только время (2.9.32, Б7). */
@Composable
private fun LastCallTime(row: CallLogRowState, timeOnly: Boolean) {
    Text(
        if (timeOnly && row.timeLabel.isNotEmpty()) row.timeLabel else row.dateLabel,
        style = MaterialTheme.typography.bodyMedium,
        // О пропущенном говорят красное имя и стрелка под ним (2.12.4); было — красное время
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

/** Стрелка типа и сколько пропущенных подряд — начало второй строки (2.12.4). */
@Composable
private fun LastCallKind(row: CallLogRowState) {
    val scheme = MaterialTheme.colorScheme
    Icon(
        typeIcon(row.lastType),
        contentDescription = null,
        modifier = Modifier.size(FlowUi.iconSizeSmall),
        // 2.7.0: цвет по типу — callArrowTint (настройка «Цветные стрелки вызовов»)
        tint = com.ogneliss.dialer.ui.theme.callArrowTint(row.lastType, scheme.outline, missed = row.hasMissed)
    )
    // 2.9.32 (Б8): несколько пропущенных подряд — число рядом со стрелкой
    val streak = row.group.missedStreak
    if (streak >= 2) {
        Text(
            streak.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.error,
            modifier = Modifier.padding(start = Space.xxs)
        )
    }
}

/** SIM и длительность — под временем. */
@Composable
private fun LastCallMarks(row: CallLogRowState) {
    val scheme = MaterialTheme.colorScheme
    // Бейдж показывает НОМЕР СЛОТА, а не номер абонента:
    // раньше сюда попадал ноль независимо от карты,
    // и понять, с какой SIM шёл вызов, было нельзя
    row.simSlotIndex?.let { slot ->
        SimBadge(slot)
    }
    // 2.9.8: длительность последнего разговора — по настройке (CallDurationText)
    val duration = if (LocalAppearance.current.callLogDuration) {
        com.ogneliss.dialer.util.CallDurationText.short(row.group.durationSec)
    } else null
    duration?.let { text ->
        Spacer(Modifier.width(Space.xs))
        Text(text, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/** «2 ч 15 мин назад» (2.9.36) — по настройке «Сколько прошло с вызова» (CallAge). */
@Composable
private fun LastCallAge(row: CallLogRowState) {
    val now = LocalCallAgeNow.current ?: return
    val date = row.group.lastDate.takeIf { it > 0 } ?: return
    Text(
        callAgeLabel(now, date),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
        maxLines = 1
    )
}

/** С какого шрифта сведения о вызове уходят под имя (2.12.0): 150 % и крупнее. */
private const val CALL_BELOW_FONT = 1.5f

/** Трубка строки: значок и отступ до края — как у [ActionIconButton] (48 dp со значком 24). */
private val HANDSET = 24.dp
private val HANDSET_END = 12.dp

/** Портрет абонента для шапки меню долгого нажатия — тот же, что в строке журнала. */
@Composable
internal fun RowAvatar(
    photoUri: String?,
    size: androidx.compose.ui.unit.Dp? = null,
    /** Имя контакта — для букв без фото (1.3.5); null — значок человека. */
    name: String? = null,
    /** Модификатор круга — стеклянный ободок шапки карточки (2.10.6, glassBezel). */
    modifier: Modifier = Modifier,
    /** Фото в полном размере поверх миниатюры — крупным портретам избранных; null — только миниатюра. */
    fullPhotoUri: String? = null
) = Avatar(photoUri, sizeOverride = size, name = name, modifier = modifier, fullPhotoUri = fullPhotoUri)

@Composable
private fun Avatar(
    photoUri: String?,
    /** Свой размер (шапка меню записи, 1.3.5); null — из настроек. */
    sizeOverride: androidx.compose.ui.unit.Dp? = null,
    /*
     * БУКВЫ ВМЕСТО ЗНАЧКА У КОНТАКТОВ (1.3.5, 05.10.2026, задача автора:
     * «чтобы контакты отделять от незнакомых номеров»). Имя передаётся
     * только для контактов; буквы — Initials.of (две первые буквы слов).
     * Фон — primaryContainer: контакт заметен среди серых значков
     * незнакомых номеров.
     *
     * Пропущенный больше не красит аватар (1.4.0, «спокойнее»): розовые
     * круги во весь рост строки были самым громким на экране журнала —
     * громче имён. Пропущенный отмечен красной строкой даты со стрелкой:
     * сигнал тот же, площадь вчетверо меньше.
     */
    name: String? = null,
    modifier: Modifier = Modifier,
    fullPhotoUri: String? = null
) {
    val appearance = LocalAppearance.current
    val size = sizeOverride ?: appearance.avatarSize
    val initials = remember(name) { com.ogneliss.dialer.util.Initials.of(name) }
    val scheme = MaterialTheme.colorScheme
    val outlined = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.outlined
    // Светлее на 40 %: смесь с цветом под строкой (surface — цвет строки или карточки)
    val soft = { c: androidx.compose.ui.graphics.Color ->
        c.copy(alpha = AVATAR_FILL_ALPHA).compositeOver(scheme.surface)
    }
    // 2.1.2 (Д8): у контакта свой тон из палитры Mail — по имени (AvatarPalette)
    val toneColors = remember(name, scheme.surface, outlined) {
        name?.takeIf { initials != null }?.let {
            com.ogneliss.dialer.ui.theme.AvatarPalette.colors(
                it, dark = scheme.surface.luminance() < 0.5f, highContrast = outlined, surface = scheme.surface
            )
        }
    }

    // «Малахит» — пастельный перелив вместо тона почты (2.12.4, AvatarPalette.pastel)
    val pastelLook = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.pastelPortraits
    val pastel = remember(name, initials, pastelLook) {
        name?.takeIf { pastelLook && initials != null }?.let(com.ogneliss.dialer.ui.theme.AvatarPalette::pastel)
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            // Пропущенные подсвечиваются на аватаре: это самый крупный
            // элемент карточки, и метка на нём заметна периферийным зрением
            /*
             * 1.7.0, «воздушный» вид: заливка на 40 % светлее — смесь
             * контейнера с цветом строки (в светлой #EAEFF8 вместо #DCE4F3,
             * у незнакомых #F1F3F6 вместо #E8EBF0). Круги во весь рост
             * строки были самым крупным цветным пятном журнала.
             * Высококонтрастная тема — прежние насыщенные заливки.
             */
            color = when {
                pastel != null -> androidx.compose.ui.graphics.Color.Transparent
                toneColors != null -> toneColors.first
                initials != null -> if (outlined) scheme.primaryContainer else soft(scheme.primaryContainer)
                else -> if (outlined) scheme.surfaceContainerHighest else soft(scheme.surfaceContainerHighest)
            },
            /*
             * КОЛЬЦО (1.5.6, как у аватаров Ogneliss Mail) — с 1.7.0 только
             * в высококонтрастной теме: тонкая обводка вокруг каждого круга
             * добавляла журналу «решётки», а светлый край фото на белом
             * списке читается и без неё.
             */
            border = if (outlined) {
                androidx.compose.foundation.BorderStroke(
                    AVATAR_RING_WIDTH,
                    com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.avatarRing
                )
            } else null,
            modifier = Modifier.size(size)
        ) {
            /*
             * Пиктограмма рисуется ВСЕГДА, фотография поверх неё.
             *
             * ── Зачем ──────────────────────────────────────────────────
             * Раньше при наличии photoUri рисовался только AsyncImage,
             * и если картинка не загружалась — путь устарел, файл удалён,
             * права отозваны — оставался пустой серый круг. На экране
             * это выглядело так, будто часть контактов чем-то отличается,
             * хотя причина чисто техническая.
             *
             * Теперь под фотографией всегда лежит силуэт: не загрузилась —
             * виден он, загрузилась — перекрыт ею. Лишний слой здесь
             * оправдан: пустой круг читается как поломка.
             */
            Box(if (pastel != null) Modifier.background(pastel.brush) else Modifier, contentAlignment = Alignment.Center) {
                if (initials != null) {
                    // 36% диаметра — в крупном режиме и при крупном шрифте
                    // системы буквы растут вместе с кружком, а не вылезают
                    Text(
                        initials,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.36f).toSp() }
                        ),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        // На светлой заливке — буквы цветом акцента (5,6 : 1 в светлой)
                        color = pastel?.ink ?: toneColors?.second ?: if (outlined) scheme.onPrimaryContainer else scheme.primary,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        OgnelissIcons.Person,
                        contentDescription = null,
                        modifier = Modifier.size(size * 0.55f),
                        /*
                         * Силуэт незнакомого номера — светлый (1.6.1, автор:
                         * «цвет иконок, где нет картинки или букв, намного
                         * светлее, а то акцент сильный»). Был onSurfaceVariant —
                         * тёмно-серый значок оказывался самым тёмным пятном
                         * строки, темнее имени. Значок поясняет, а не требует
                         * внимания: номер и так написан рядом.
                         */
                        tint = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.avatarGlyph
                    )
                }

                /*
                 * Фото нет — своя картинка (2.8.0, AvatarPictures): буквы имени —
                 * сохранённый контакт без фото, силуэт — неизвестный номер.
                 */
                val pictures = LocalAvatarPictures.current
                val shown = photoUri?.takeIf { it.isNotBlank() } ?: pictures.forLists(known = initials != null)
                if (appearance.showPhoto && shown != null) {
                    AsyncImage(
                        model = shown,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(size)
                    )
                    // Не загрузилось (есть только миниатюра) — видна миниатюра под ним
                    if (fullPhotoUri != null && photoUri != null) AsyncImage(
                        model = fullPhotoUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(size)
                    )
                }
            }
        }
    }
}


private fun typeIcon(type: CallType) = when (type) {
    CallType.OUTGOING -> OgnelissIcons.CallMade
    CallType.MISSED -> OgnelissIcons.CallMissed
    // «Отклонён» — трубкой «положить», а не ⊘: ⊘ — только у заблокированных, иначе
    // человек решит, что номер в чёрном списке (2.9.29, этап 7, обзор окон А9)
    CallType.REJECTED -> OgnelissIcons.CallEnd
    CallType.BLOCKED -> OgnelissIcons.Block
    else -> OgnelissIcons.CallReceived
}

private fun typeLabelRes(type: CallType) = when (type) {
    CallType.OUTGOING -> R.string.call_outgoing
    CallType.MISSED -> R.string.call_missed
    CallType.REJECTED -> R.string.call_rejected
    CallType.BLOCKED -> R.string.call_blocked
    CallType.VOICEMAIL -> R.string.call_voicemail
    else -> R.string.call_incoming
}

/**
 * ЗНАЧОК ДЛЯ ЗАПИСИ, ПОДПИСАННОЙ ЗАМЕТКОЙ.
 *
 * ── Почему «i», а не карандаш ──────────────────────────────────────────────
 * Карандаш означает «можно править» и приглашает нажать. Здесь нажатие
 * открывает карточку, как у всех строк, — приглашение было бы обманом.
 *
 * «i» читается как «сведения»: подпись рядом — это то, что вы сами
 * записали об этом номере.
 *
 * ── Цвет ───────────────────────────────────────────────────────────────────
 * Приглушённый бирюзовый — значок поясняет, а не требует внимания.
 * Пропущенный его не перекрашивает (1.4.0): о пропуске говорит красная
 * строка даты, как у остальных записей.
 */
/**
 * Портрет строки, у которой заголовок — заметка (журнал; 2.11.8 — и список SMS).
 * Своя картинка неизвестных номеров задана и показывается в списках — она
 * с маленькой «i» в углу; иначе бирюзовая «i» во весь круг.
 */
@Composable
internal fun NoteRowAvatar(photoUri: String? = null) {
    val unknownPicture = LocalAvatarPictures.current.forLists(known = false)
    if (unknownPicture != null && LocalAppearance.current.showPhoto) {
        Box {
            Avatar(photoUri, name = null)
            NoteBadge(Modifier.align(Alignment.BottomEnd))
        }
    } else NoteAvatar()
}

/** Значок заметки в углу аватара (2.8.5): та же «i», что у NoteAvatar, — на трети диаметра. */
@Composable
private fun NoteBadge(modifier: Modifier = Modifier) {
    val size = LocalAppearance.current.avatarSize * NOTE_BADGE_SHARE
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(OgnelissIcons.Info, contentDescription = null, tint = NoteTeal, modifier = Modifier.size(size * 0.9f))
        }
    }
}

/** Значок заметки в углу — доля диаметра аватара. */
private const val NOTE_BADGE_SHARE = 0.38f

@Composable
private fun NoteAvatar() {
    /*
     * Размер из настроек внешнего вида — тот же, что у обычного значка.
     *
     * Человек может увеличить аватары в настройках; если взять
     * фиксированный размер, строки с заметкой окажутся ниже соседних,
     * и список пойдёт ступеньками.
     */
    val size = LocalAppearance.current.avatarSize

    Surface(
        shape = CircleShape,
        // Подложка бирюзовая всегда — разбор цвета выше
        color = NoteTeal.copy(alpha = 0.18f),
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                // Залитый, как остальные значки приложения. Контурные у нас
                // только там, где контур несёт смысл: булавка и звезда без
                // заливки — «не закреплён», трубка псевдозвонка — иначе
                // на 24 dp стрелка сливается с трубкой
                OgnelissIcons.Info,
                contentDescription = null,
                tint = NoteTeal
            )
        }
    }
}

/**
 * Место строки журнала в группе: разбор — у параметра groupPosition
 * в CallLogCard и в JournalStyle.
 */
enum class GroupPosition {
    SINGLE, FIRST, MIDDLE, LAST;

    companion object {
        fun of(index: Int, size: Int): GroupPosition = when {
            size <= 1 -> SINGLE
            index == 0 -> FIRST
            index == size - 1 -> LAST
            else -> MIDDLE
        }
    }
}

/**
 * Высота столбца текста строки журнала: строка имени и две строки под ним
 * с промежутком Space.xxs, как их ставит CallLogCard. Разбор — у столбца
 * в CallLogCard.
 */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
private fun callLogTextBlockHeight(nameStyle: androidx.compose.ui.text.TextStyle): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val small = MaterialTheme.typography.bodySmall
    return with(density) { lineHeightDp(nameStyle) + (lineHeightDp(small) + Space.xxs) * 2 }
}

/** Высота строки текста; не задана — полтора размера шрифта (как у Text по умолчанию). */
private fun androidx.compose.ui.unit.Density.lineHeightDp(style: androidx.compose.ui.text.TextStyle): androidx.compose.ui.unit.Dp =
    when {
        style.lineHeight.isSp -> style.lineHeight.toDp()
        style.fontSize.isSp -> (style.fontSize * 1.5f).toDp()
        else -> 20.dp
    }

/** Толщина кольца аватара (1.5.6): у Mail ≈ 2 dp при аватаре 57 dp, у нас 48 dp. */
/** Кольцо аватара: 1 dp (до 1.6.1 — 1,5 dp, автор: «уменьшить и сделать светлее»). */
private val AVATAR_RING_WIDTH = 1.dp

/** Доля цвета контейнера в заливке аватара (1.7.0): 60 % — на 40 % светлее. */
private const val AVATAR_FILL_ALPHA = 0.6f

