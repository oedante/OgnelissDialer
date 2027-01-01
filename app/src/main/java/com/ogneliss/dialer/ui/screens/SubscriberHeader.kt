package com.ogneliss.dialer.ui.screens

/*
 * ШАПКА И БЫСТРЫЕ ДЕЙСТВИЯ КАРТОЧКИ АБОНЕНТА (2.9.20, техдолг, этап 5: вынесены
 * из SubscriberScreen, где были лямбдами header и quickActions; лямбды остались и зовут
 * эти функции). Изменяемое состояние приходит объектом State — тела перенесены без правок.
 */

import com.ogneliss.dialer.ui.theme.PanelColors
import android.os.Build
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ogneliss.dialer.ui.components.GLASS_BEZEL_WIDTH
import com.ogneliss.dialer.ui.components.LocalCardGlass
import com.ogneliss.dialer.ui.components.glassBezel
import com.ogneliss.dialer.settings.SwipeAction
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.rememberPhotoPixels
import com.ogneliss.dialer.ui.theme.PhotoPalette
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.text.style.TextOverflow
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.ogneliss.dialer.ui.components.QuickAction
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.ContactMessengers
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.ui.DialerViewModel
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Быстрые действия карточки: написать, напомнить, позвонить, в контакты или поделиться, «Ещё». (2.9.20: был лямбдой quickActions в SubscriberScreen.) */
@Composable
internal fun RowScope.CardQuickActions(
    vm: DialerViewModel,
    group: CallLogGroup,
    hiddenNumber: Boolean,
    knownContactId: Long?,
    messengerLinksState: State<List<ContactMessengers.Link>>,
    byNumberMessengersState: State<List<SwipeAction>>,
    writeSheetOpenState: MutableState<Boolean>,
    callPickerOpenState: MutableState<Boolean>,
    callNumberOptions: List<com.ogneliss.dialer.ui.components.NumberOption>,
    /** Номер понятен: выбран, из журнала или основной (2.12.4) — звоним без вопроса. */
    targetClear: Boolean,
    shareCard: () -> Unit,
    moreOpenState: MutableState<Boolean>,
    multiSim: Boolean,
    title: String
) {
    var writeSheetOpen by writeSheetOpenState
    var callPickerOpen by callPickerOpenState
    var moreOpen by moreOpenState
    val messengerLinks by messengerLinksState
    val byNumberMessengers by byNumberMessengersState
    // Круги — цвета клавиши нижней панели (1.4.0): в светлой теме
    // белые на серой панели, как клавиатура и кнопки разговора.
    // Стеклянная карточка (2.10.6) — матовые, с кромкой (CardGlass)
    val glass = LocalCardGlass.current
    val actionKey = glass?.key ?: PanelColors.key()
    val actionRim = glass?.keyRim
    // 2.9.11: подписи всего ряда — один размер при крупном шрифте (FitText.peers)
    val quickLabels = listOf(
        R.string.action_write, R.string.action_remind_short, R.string.action_call,
        if (knownContactId == null) R.string.action_add_contact else R.string.action_share,
        R.string.action_more
    ).map { stringResource(it) }
    /*
     * «НАПИСАТЬ» ВМЕСТО «SMS» (1.2.5).
     * Нет мессенджеров у контакта — сразу SMS, как было:
     * для таких контактов ничего не изменилось. Есть —
     * шторка выбора: SMS и только те мессенджеры,
     * в которых человек есть (ContactMessengers).
     */
    QuickAction(
        OgnelissIcons.Message,
        R.string.action_write,
        container = actionKey, rim = actionRim, labelPeers = quickLabels,
        enabled = !hiddenNumber,
        onLongClick = if (multiSim && targetClear) { { vm.chooseSim(group.number, DialerViewModel.SimAction.SMS, title) } } else null,
        onLongClickLabel = stringResource(R.string.a11y_choose_sim_sms)
    ) {
        // Выбор — если есть что-то кроме SMS: мессенджер из книги или,
        // с настройкой «для любого номера», установленный (1.3.5)
        if (!targetClear) callPickerOpen = true
        else if (messengerLinks.isEmpty() && byNumberMessengers.isEmpty()) vm.openSms(group.number)
        else writeSheetOpen = true
    }
    /*
     * Короткая подпись «Напомнить».
     *
     * «Напомнить перезвонить» не помещалось
     * в плитку и разъезжалось на две строки,
     * из-за чего эта плитка была выше трёх
     * соседних. Смысл не теряется: плитки стоят
     * в карточке конкретного человека,
     * и «напомнить» может значить только одно.
     *
     * Полная фраза осталась там, где места
     * хватает: в меню длинного нажатия,
     * в настройках свайпов и в названии канала
     * уведомлений.
     */
    QuickAction(OgnelissIcons.Alarm, R.string.action_remind_short, container = actionKey, rim = actionRim, labelPeers = quickLabels, enabled = !hiddenNumber) {
        vm.requestReminder(group)
    }
    /*
     * «ПОЗВОНИТЬ» — ПО ЦЕНТРУ И КРУПНЕЕ (1.8.0).
     *
     * Было (1.2.5–1.7.0): первой слева, того же размера, что
     * соседи. Автор выбрал «вызов по центру в карточке»:
     * наблюдения Hoober — центр экрана нажимают быстрее
     * и точнее, а нижний левый угол правой руке — дальний.
     * Теперь главное действие там же, где клавиатура на
     * панели журнала: по центру снизу, кругом 64 dp —
     * большой палец попадает любой рукой.
     *
     * ── Что сохранено ──────────────────────────────────────
     * Зелёный круг и белая трубка — код телефонии, как
     * у свайпа вызова и кнопки ответа. Плитка нажимается
     * целиком, долгое нажатие — выбор SIM.
     */
    QuickAction(
        OgnelissIcons.Call,
        R.string.action_call,
        container = com.ogneliss.dialer.util.LocalCallAvailability.current.callTint(com.ogneliss.dialer.ui.theme.CallGreen),
        tint = Color.White,
        onLongClick = if (multiSim && targetClear) { { vm.chooseSim(group.number, DialerViewModel.SimAction.CALL, title) } } else null,
        onLongClickLabel = stringResource(R.string.a11y_choose_sim),
        prominent = true,
        labelPeers = quickLabels,
        enabled = !hiddenNumber
    ) {
        /*
         * 2.1.0: номеров несколько — выбор номера (как в журнале,
         * NumberPickerSheet: звонок и SMS на каждый). Было: звонок
         * всегда на первый номер, второй был доступен только строкой
         * в «Номерах» (автор: «всё должно относиться ко всем номерам
         * карточки»).
         */
        // 2.12.4: номер выбран — на него и звоним, он написан над кнопками
        if (callNumberOptions.size > 1 && !targetClear) callPickerOpen = true
        else vm.call(group.number)
    }

    /*
     * ПОДЕЛИТЬСЯ КОНТАКТОМ.
     *
     * ── Чем отличается от QR ───────────────────────
     * QR работает при личной встрече: собеседник
     * рядом и наводит камеру. Отправка — когда
     * его нет рядом: письмо, мессенджер, заметки.
     *
     * Оба нужны, и подменять одно другим нельзя:
     * показать код в переписке невозможно,
     * а при встрече отправлять сообщение долго.
     *
     * ── Что отправляется ───────────────────────────
     * Та же визитка vCard, что в коде. Получатель
     * сохранит контакт одним нажатием, а не будет
     * переписывать цифры из текста.
     */
    /*
     * Номер не из книги — «В контакты» на месте «Поделиться»
     * (1.7.0, автор: «нет опции добавить в контакты»). Создать
     * контакт незнакомому номеру нужно чаще, чем переслать его;
     * «Поделиться» — в «Ещё». У контакта — как было.
     */
    if (knownContactId == null) {
        QuickAction(OgnelissIcons.PersonAdd, R.string.action_add_contact, container = actionKey, rim = actionRim, labelPeers = quickLabels, enabled = !hiddenNumber) {
            vm.createContact(group.number, null, group.numbers)
        }
    } else {
        QuickAction(OgnelissIcons.Share, R.string.action_share, container = actionKey, rim = actionRim, labelPeers = quickLabels) {
            shareCard()
        }
    }
    /*
     * БЛОКИРОВКА — ПЕРЕКЛЮЧАТЕЛЬ, А НЕ КНОПКА.
     *
     * ══════════════════════════════════════════════
     * ЧТО БЫЛО НЕ ТАК
     * ══════════════════════════════════════════════
     * Кнопка блокировала, но выглядела одинаково
     * до и после нажатия. Человек не понимал,
     * сработало ли, и нажимал ещё раз — а второе
     * нажатие снова добавляло то же правило.
     *
     * И обратного хода не было: снять блокировку
     * из карточки было нельзя, только из настроек.
     *
     * ── Как теперь ─────────────────────────────────
     * Заблокированный номер: значок перечёркнутого
     * круга красный, подпись «Разблокировать».
     * Нажатие снимает блокировку.
     *
     * Подпись сокращена до «Блок»: полная
     * не помещалась под иконкой.
     */
    /*
     * «Ещё» — на месте «Блока» (1.3.5, 05.10.2026, предложение автора).
     * «Блок» нужен редко, а стоял в правом нижнем углу — прямо над
     * системной «Назад», куда палец попадает случайно. Случайное «Ещё»
     * лишь откроет шторку. «Блок» — в ней, последним, красным.
     * Кнопка ⋮ в верхней панели убрана: меню одно, внизу.
     */
    QuickAction(OgnelissIcons.MoreVert, R.string.action_more, container = actionKey, rim = actionRim, labelPeers = quickLabels) { moreOpen = true }
}

/** Шапка карточки: обложка с фото или аватар, имя, должность, оператор и регион, быстрые действия (лёжа и в две колонки). (2.9.20: был лямбдой header в SubscriberScreen.) */
@Composable
internal fun CardHeader(
    knownContactId: Long?,
    photoUri: String?,
    title: String,
    headerInfoLine: String?,
    organizationLine: String?,
    cardListState: LazyListState,
    photoViewerState: MutableState<String?>,
    coverHeightPxState: MutableIntState,
    nameBottomInRootState: MutableFloatState,
    twoColumns: Boolean,
    flatPhoto: Boolean,
    quickActions: @Composable RowScope.() -> Unit,
    /** «Офис · +7 … · SIM 2» над кнопками (2.12.4, CallTargetLine); null — выбирать нечего. */
    targetText: String?,
    onTarget: () -> Unit,
    coverSheetOnly: Boolean,
    /** Модификатор шапки — экран меряет её высоту для света фона (2.10.6). */
    modifier: Modifier = Modifier
) {
    var photoViewer by photoViewerState
    var coverHeightPx by coverHeightPxState
    var nameBottomInRoot by nameBottomInRootState
    // Стеклянная карточка (2.10.6): ободок аватара и матовый лист над фото — CardGlass.kt
    val glass = LocalCardGlass.current
    /*
     * Шапка карточки на цветном контейнере.
     *
     * Раньше это был белый блок, ничем не отличавшийся
     * от списка ниже, и разделения «кто» и «что с ним делать»
     * не читалось.
     */
    /*
     * ШАПКА КАРТОЧКИ АБОНЕНТА.
     *
     * ── Что было не так ───────────────────────────────────
     * Фото бралось из group.photoUri — кэша журнала вызовов.
     * Система заполняет его в момент звонка и часто оставляет
     * пустым, поэтому фотография не показывалась даже у тех,
     * у кого она есть в книге.
     *
     * Отступы по 24 dp сверху и снизу плюс пустое место
     * под кнопками растягивали шапку почти на весь экран:
     * статистику приходилось искать прокруткой.
     */
    // Шапка — на фоне экрана, без своей панели: обложка во всю
    // ширину сверху, под ней имя и кнопки
    Column(modifier.fillMaxWidth()) {
            /*
             * ══════════════════════════════════════════════════════
             * ФОТО — ОБЛОЖКОЙ ВО ВСЮ ШИРИНУ, ОТ САМОГО ВЕРХА
             * ══════════════════════════════════════════════════════
             * Раньше фото было скруглённым прямоугольником внутри
             * серой скруглённой панели — «рамка в рамке», — с именем
             * поверх и тем же именем в заголовке экрана. Смотрелось
             * вставленным извне: единственный прямоугольник среди
             * круглых аватаров и кнопок.
             *
             * Теперь (вариант B, выбран по наброскам): фото без рамки
             * и скруглений, во всю ширину, уходит под строку
             * заголовка до верха экрана и снизу растворяется в фоне.
             * Имя — под фото, тёмным по светлому, как у контакта
             * без фото. Сверху — лёгкое затемнение: без него белые
             * значки «назад» и меню терялись бы на светлом фото.
             *
             * Без фото — ничего вместо него: сразу имя и кнопки.
             */
            photoUri?.takeIf { it.isNotBlank() }?.let { uri ->
                /*
                 * ШАПКА С ФОТО — В КЛЮЧЕ ЭКРАНА ВЫЗОВА (1.3.4, 05.10.2026,
                 * скриншот автора: имя мелкое и теряется на фото).
                 * Было: фото внизу переходило в цвет фона страницы,
                 * имя titleLarge цветом onSurface лежало на этом
                 * переходе — под тёмным текстом ещё было видно фото.
                 * Стало: внизу фото — затемнение, имя белым,
                 * headlineMedium, с лёгкой тенью; нижние углы фото
                 * скруглены на 28 dp, как у панелей, — страница
                 * начинается с чистого края.
                 */
                /*
                 * ══════════════════════════════════════════════════
                 * СТРАНИЦА НАЕЗЖАЕТ НА ФОТО ЛИСТОМ (1.8.4)
                 * ══════════════════════════════════════════════════
                 * Автор, 03.11, снимок карточки: «не нравится, как фото
                 * переходит в панель. Как-то дёшево и топорно».
                 *
                 * Было (1.5.7–1.8.4): под именем фото затемнялось
                 * чёрным (60 %), а нижние 64 dp вместе с затемнением
                 * линейно таяли в светлую страницу. Чёрное поверх
                 * снимка, растворённое в светлом, — это серая дымка
                 * поперёк экрана: детали снимка проступают сквозь
                 * муть, а у линейного перехода видны начало и конец.
                 * Ещё 28 dp пустоты под ней — и до «Номеров» выходило
                 * около 45 dp ничьего места.
                 *
                 * Стало (набросок «Б», docs/contact_cover_1.8.4.png):
                 * • фото чистое до самого низа, без растворения;
                 * • страница заходит на него листом — полосой цвета
                 *   страницы со скруглёнными на 28 dp верхними углами,
                 *   как шторки и нижние панели приложения. Граница —
                 *   край страницы, а не край снимка: та же форма, что
                 *   у всех листов, поэтому не выбивается (замечание
                 *   22.10 было про обрезанный по форме снимок);
                 * • под именем — затемнение тоном самого снимка
                 *   (PhotoPalette.scrimTone: его цвет, яркость 15 %),
                 *   а не чёрным, и по плавной кривой, без видимых
                 *   начала и конца;
                 * • при прокрутке фото уезжает вдвое медленнее листа —
                 *   лист наезжает на снимок (параллакс);
                 * • нажатие на фото — снимок на весь экран
                 *   (PhotoViewerDialog, как в Ogneliss Mail).
                 */
                val coverPixels = rememberPhotoPixels(uri)
                val coverToneTarget = coverPixels?.let {
                    Color(PhotoPalette.scrimTone(it.argb, it.width, COVER_TONE_FROM, COVER_TONE_TO))
                } ?: COVER_TONE_NEUTRAL
                val coverTone by animateColorAsState(
                    coverToneTarget,
                    tween(Motion.NORMAL_MS),
                    label = "coverTone"
                )
                val pageColor = com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor()
                BoxWithConstraints(
                    Modifier
                        /*
                         * Следующий раздел начинается на 20 dp (лист
                         * минус COVER_SHEET_EDGE) выше низа обложки — уже на листе: иначе между
                         * краем листа и «Номерами» было бы 28 dp листа
                         * и ещё 16 dp поля подписи. Обложка рисуется
                         * целиком, а место занимает на эти 20 dp меньше.
                         */
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            // Лист выше или ниже по скруглению (1.9.0) —
                            // раздел всё равно на 24 dp ниже его края
                            val pull = (com.ogneliss.dialer.ui.theme.sheetRadius(COVER_SHEET) - COVER_SHEET_EDGE)
                                .roundToPx().coerceIn(0, placeable.height)
                            layout(placeable.width, placeable.height - pull) {
                                placeable.place(0, 0)
                            }
                        }
                        .fillMaxWidth()
                        /*
                         * Лёжа в две колонки обложка — 3 : 1, а не 1,5 : 1.
                         * Колонка шириной 360 dp давала обложку в 240 dp
                         * высотой — на экране лёжа (около 330 dp под
                         * строкой заголовка) имя и кнопки под ней уходили
                         * за нижний край. 3 : 1 — это 120 dp: обложка,
                         * имя и кнопки помещаются целиком.
                         */
                        .aspectRatio(
                            when {
                                flatPhoto -> 3.2f
                                twoColumns -> 3f
                                else -> 1.5f
                            }
                        )
                        .onGloballyPositioned { coverHeightPx = it.size.height }
                        .clipToBounds()
                ) {
                    // Лист — не выше трети обложки (плоская лёжа — 120 dp);
                    // скругление — из настроек, как у шторок (1.9.0)
                    val sheet = minOf(com.ogneliss.dialer.ui.theme.sheetRadius(COVER_SHEET), maxHeight / 3)
                    // Доля высоты, где начинается лист: там затемнение
                    // под именем уже набрало силу
                    val sheetTop = if (maxHeight > 0.dp) {
                        ((maxHeight - sheet) / maxHeight).coerceIn(0.5f, 1f)
                    } else {
                        1f
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // Параллакс: пока обложка — первая строка
                                // списка, фото сдвигается вниз на половину
                                // прокрутки. В две колонки обложка
                                // в своей колонке — там не двигается
                                translationY = if (!twoColumns && cardListState.firstVisibleItemIndex == 0) {
                                    cardListState.firstVisibleItemScrollOffset * COVER_PARALLAX
                                } else {
                                    0f
                                }
                            }
                            .clickable(
                                onClickLabel = stringResource(R.string.a11y_open_photo)
                            ) { photoViewer = uri }
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = stringResource(
                                R.string.a11y_contact_photo, title
                            ),
                            contentScale = ContentScale.Crop,
                            // Ближе к верху снимка (1.7.0): разбор у COVER_FOCUS
                            alignment = COVER_FOCUS,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Сверху — под значками «назад» и меню
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.35f)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent)
                                    )
                                )
                        )
                        // Под именем — тон снимка по плавной кривой
                        // (smootherstep): без видимых начала и конца
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(coverScrim(coverTone, COVER_SCRIM_FROM, sheetTop))
                        )
                    }
                    /*
                     * ИМЯ — НА ОБЛОЖКЕ, НАД ЛИСТОМ (1.2.5; 1.8.4 —
                     * на 14 dp выше края листа).
                     */
                    val coverShadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 2f),
                        blurRadius = 8f
                    )
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(
                                start = FlowUi.screenPadding * 2,
                                end = FlowUi.screenPadding * 2,
                                bottom = sheet + COVER_NAME_GAP
                            )
                    ) {
                        Text(
                            title,
                            style = MaterialTheme.typography.headlineMedium.copy(shadow = coverShadow),
                            // Medium, не SemiBold (1.7.0, «воздушный» вид): на фото
                            // тень и так держит имя, полужирное читалось плакатом
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                nameBottomInRoot = coords.positionInRoot().y + coords.size.height
                            }
                        )
                        // Организация — под именем, тем же белым с тенью (2.6.0)
                        organizationLine?.let { line ->
                            Text(
                                line,
                                style = MaterialTheme.typography.bodyLarge.copy(shadow = coverShadow),
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Лист страницы со скруглёнными верхними углами
                    val sheetShape = RoundedCornerShape(topStart = sheet, topEnd = sheet)
                    // Высота обложки — здесь: во вложенном Box maxHeight недоступен (область DSL)
                    val coverHeight = maxHeight
                    if (glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        /*
                         * МАТОВЫЙ ЛИСТ (2.10.6, макет docs/card_glass_2.10.6.png).
                         * Под краем листа — тот же снимок, размытый, с тем же
                         * затемнением и сдвигом, что у обложки; тон страницы
                         * поверх — сверху на 55 %, книзу плотнее: подпись
                         * «Номера» лежит на листе и должна читаться на любом
                         * снимке. Сверху — светлая кромка, как у стеклянных
                         * карточек. Android 8–11 размывать не умеет —
                         * там лист прежний, непрозрачный.
                         */
                        // Один снимок с модификаторами, без вложенных Box: каждая обёртка
                        // с содержимым — лишняя непропускаемая группа (проверка стабильности)
                        val sheetVeil = Brush.verticalGradient(
                            0f to pageColor.copy(alpha = SHEET_GLASS_TOP),
                            SHEET_GLASS_SOLID_FROM to pageColor.copy(alpha = SHEET_GLASS_MIDDLE),
                            1f to pageColor
                        )
                        // Кромка рисуется скруглённым прямоугольником вдвое выше листа: видна его
                        // верхняя половина — край и скругления; к середине (низу листа) тает
                        val sheetRim = Brush.verticalGradient(
                            0f to glass.rimLit,
                            0.5f to glass.rimLit.copy(alpha = 0f)
                        )
                        val sheetScrim = coverScrim(coverTone, COVER_SCRIM_FROM, sheetTop)
                        AsyncImage(
                            model = uri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = COVER_FOCUS,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(sheet)
                                .clip(sheetShape)
                                // Поверх размытого снимка — тон страницы и кромка, чёткие
                                .drawWithContent {
                                    drawContent()
                                    drawRect(sheetVeil)
                                    val stroke = SHEET_RIM.toPx()
                                    val r = sheet.toPx()
                                    drawRoundRect(
                                        brush = sheetRim,
                                        topLeft = Offset(stroke / 2f, stroke / 2f),
                                        size = Size(size.width - stroke, size.height * 2f),
                                        cornerRadius = CornerRadius((r - stroke / 2f).coerceAtLeast(0f)),
                                        style = Stroke(stroke)
                                    )
                                }
                                // Снимок — во всю обложку, низом к низу листа, со сдвигом обложки
                                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                                .height(coverHeight)
                                .graphicsLayer {
                                    translationY = if (!twoColumns && cardListState.firstVisibleItemIndex == 0) {
                                        cardListState.firstVisibleItemScrollOffset * COVER_PARALLAX
                                    } else {
                                        0f
                                    }
                                }
                                .blur(SHEET_BLUR, BlurredEdgeTreatment.Unbounded)
                                // Затемнение обложки — внутри размытого слоя, как на снимке выше
                                .drawWithContent {
                                    drawContent()
                                    drawRect(sheetScrim)
                                }
                        )
                    } else {
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(sheet)
                                .background(pageColor, sheetShape)
                        )
                    }
                }
            }
        Column(
            /*
             * ПОРТРЕТ ПО ЦЕНТРУ.
             *
             * Колонка не задавала выравнивания, поэтому фото
             * прижималось к левому краю, а справа от него
             * оставалась пустая половина карточки: на экране
             * это читалось как незагрузившийся блок.
             *
             * Кнопку «Позвонить» и ряд быстрых действий это
             * не трогает — они растянуты на всю ширину
             * и выравнивание игнорируют.
             */
            horizontalAlignment = Alignment.CenterHorizontally,
            // Поля как в списках: 12 dp. Было 16 — на глаз
            // немного, но рядом с журналом карточка выглядела
            // разреженной
            // С обложкой во всю ширину (1.8.4) под ней пусто —
            // отступ даёт лист обложки, своих полей не нужно
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = FlowUi.screenPadding * 2,
                vertical = if (coverSheetOnly) 0.dp else FlowUi.screenPadding
            )
        ) {
            /*
             * ПОРТРЕТ ВЕРНУЛСЯ В КАРТОЧКУ.
             *
             * ══════════════════════════════════════════════════
             * ПОЧЕМУ ПРЯМОУГОЛЬНЫЙ
             * ══════════════════════════════════════════════════
             * В шапке фотография обрезалась по высоте: шапка
             * задаёт размер сама и не даёт указать пропорции.
             * Лицо оказывалось срезанным сверху и снизу.
             *
             * Здесь мы задаём соотношение сами. Прямоугольник
             * со скруглением, а не круг: портреты снимают
             * вертикально, и круг вырезает из них середину,
             * теряя и волосы, и подбородок.
             *
             * ── Размер согласован с журналом ───────────────────
             * Ширина 96 dp — в четыре раза больше значка
             * в списке. Карточка должна показывать человека
             * крупнее, но не занимать пол-экрана.
             */
            /*
             * ПОРТРЕТ ВО ВСЮ ШИРИНУ.
             *
             * ══════════════════════════════════════════════════
             * ПОЧЕМУ НЕ 96 dp И НЕ ВЕРТИКАЛЬНЫЙ
             * ══════════════════════════════════════════════════
             * Прежние 96 dp с пропорцией 4:5 давали марку
             * посреди пустой карточки: справа и слева от неё
             * оставалось по трети экрана, и шапка читалась
             * как незаполненная.
             *
             * Теперь снимок занимает всю ширину карточки
             * с пропорцией 3:2 — как в макете. Горизонтальный
             * кадр важнее вертикального: снимок обрезается
             * по центру, и при вертикальном кадре в узкой
             * полосе оставались бы только глаза.
             *
             * ── Почему 1.9, а не 1.5 ───────────────────────────
             * При 3:2 портрет на экране шириной 360 dp занимает
             * 240 dp — вместе с именем, кнопкой и плитками
             * действий это весь первый экран, и номера
             * приходится искать прокруткой.
             *
             * 1.9 оставляет полосу около 190 dp: лицо
             * по-прежнему узнаётся, но под ним помещается
             * то, ради чего карточку открыли.
             */
            /*
             * ══════════════════════════════════════════════════
             * НЕТ ФОТОГРАФИИ — НЕТ И МЕСТА ПОД НЕЁ
             * ══════════════════════════════════════════════════
             * Раньше при отсутствии фото рисовалась серая
             * панель во всю ширину с силуэтом человека
             * посередине — около 190 dp первого экрана,
             * которые не сообщали ничего, кроме «фотографии
             * нет». Это и так видно.
             *
             * Фотографии нет у большинства номеров:
             * у неизвестных её неоткуда взять, а в книге
             * её ставят немногим. То есть пустая панель
             * была правилом, а не исключением, и отодвигала
             * вниз номера, заметку и историю — то, ради чего
             * карточку открывают.
             *
             * Имя при этом остаётся: оно идёт следующей
             * строкой и держит верх карточки.
             *
             * ⚠️ На экране вызова это уже сделано в 1.0.10
             * по той же причине — здесь просто довели
             * до конца.
             */
            /*
             * takeIf { isNotBlank() } — не перестраховка.
             *
             * И провайдер контактов, и наша группа журнала
             * отдают для «фотографии нет» не null, а пустую
             * строку. Проверка на null пропускала её дальше,
             * и панель рисовалась пустой — ровно то, что
             * мы убирали.
             */
            /*
             * ══════════════════════════════════════════════════
             * ИМЯ ЛЕЖИТ НА ФОТОГРАФИИ, А НЕ ПОД НЕЙ
             * ══════════════════════════════════════════════════
             * Так устроены карточки в почте, мессенджерах
             * и галерее: подпись на снимке, а не отдельной
             * строкой. Выигрыш — высота строки имени плюс два
             * отступа, около сорока точек первого экрана.
             * На карточке это заметно: выше поднимаются
             * номера и заметка.
             *
             * ── Почему нужна затемняющая подложка ──────────────
             * Белый текст на произвольной фотографии читается
             * через раз: на снимке у окна или на светлом фоне
             * он исчезает. Градиент от прозрачного к тёмному
             * снизу даёт постоянный контраст, не закрывая
             * лицо — а лица на портретах обычно вверху.
             *
             * ⚠️ Градиент идёт снизу вверх и до половины
             * высоты: если затемнить весь снимок, портрет
             * превращается в фон, и смысла показывать его
             * не остаётся.
             */


            /*
             * Отступ по ВЫСОТЕ.
             *
             * Здесь стоял Spacer(Modifier.width(Space.l)) —
             * остаток от той версии, где портрет и кнопки
             * стояли в строке. В колонке ширина ничего
             * не делает, и кнопка «Позвонить» прижималась
             * вплотную к фотографии.
             *
             * ══════════════════════════════════════════════════
             * ОДИН ОТСТУП, А НЕ ЧЕТЫРЕ
             * ══════════════════════════════════════════════════
             * Между фотографией и кнопками стояли четыре
             * Spacer по 12 dp подряд — наследство прежних
             * раскладок: один был после фото, один «по высоте»,
             * один после имени, один перед рядом действий.
             * Пока под фото было имя, лишнее пряталось за ним;
             * когда имя переехало на снимок, осталась пустота
             * в 48 dp — её и было видно на экране.
             *
             * Теперь отступ один — здесь. Имя без фотографии
             * идёт следующей строкой со своим отступом снизу.
             *
             * 1.2.5: с фото имя на обложке, кнопкам хватает поля
             * колонки и 4 dp; без фото — только поле колонки
             * под строкой заголовка. Было 16 dp сверх поля —
             * зазор над именем выглядел пустым местом.
             */
            Spacer(Modifier.height(if (photoUri.isNullOrBlank() || coverSheetOnly) 0.dp else 4.dp))

            /*
             * ══════════════════════════════════════════════════
             * ПОДПИСЬ — ОДНА, И ТОЛЬКО ТАМ, ГДЕ ЕЁ НЕТ НА ФОТО
             * ══════════════════════════════════════════════════
             * Когда фотография есть, имя лежит на ней —
             * повторять его строкой ниже незачем.
             *
             * Номер под именем убран совсем. Рассуждение
             * простое: если имя есть, значит номер в книге,
             * а значит он и так перечислен разделом «Номера»
             * сразу ниже — со своим типом и своими кнопками.
             * Дублировать его в шапке — тратить строку
             * на то, что видно через сантиметр.
             *
             * А если имени нет, номер сам стал подписью
             * карточки: показывать его дважды подряд тем
             * более не нужно.
             */
            // Имя — здесь, если фото нет. С фото имя на самой
            // обложке, внизу (разбор у обложки). В заголовке экрана
            // оно появляется, только когда шапка уехала вверх
            if (photoUri.isNullOrBlank()) {
                /*
                 * БЕЗ ФОТО — КРУГ С БУКВАМИ РЯДОМ С ИМЕНЕМ (1.7.0).
                 *
                 * Автор, 24.10, снимок карточки без фото: «выглядит
                 * очень пустой и с лишними разрывами». Было: одно
                 * имя строкой и 16 dp пустоты под ним до «Номеров».
                 * Стало: круг 64 dp — буквы у контакта, силуэт
                 * у незнакомого номера, как в журнале, — имя рядом,
                 * под ним оператор и регион; отступ до разделов —
                 * обычный 8 dp, остальное даёт полоса раздела.
                 */
                /*
                 * Б24 (2.9.35, обзор UI; автор 30.11.2026: «крупные инициалы — да, фото оставить»):
                 * без фото — круг 112 dp по центру, имя и строки под ним по центру, как в Google
                 * Контактах. Было: круг 64 dp слева, имя справа — шапка мельче «лица» карточки
                 * с фото. Обложка с фото не меняется.
                 */
                // Стеклянная карточка (2.10.6): аватар в матовом кольце, за ним ореол —
                // модификатором самого круга, без обёртки (обёртка — лишняя группа Compose)
                com.ogneliss.dialer.ui.components.RowAvatar(
                    photoUri = null,
                    size = PLAIN_HEADER_AVATAR,
                    name = title.takeIf { knownContactId != null },
                    modifier = if (glass != null) {
                        Modifier.glassBezel(glass).padding(GLASS_BEZEL_WIDTH)
                    } else {
                        Modifier
                    }
                )
                Spacer(Modifier.height(Space.m))
                Text(
                    title,
                    /*
                     * titleLarge, а не headlineSmall: заголовки
                     * экранов в приложении — titleLarge, имя
                     * крупнее читалось бы отдельным приложением.
                     * Стеклянная карточка (2.10.6) — по одобренному
                     * владельцем макету: 28 sp, обычное начертание —
                     * под ободком и светом имя — «лицо» карточки, как
                     * имя на обложке с фото (headlineMedium).
                     */
                    style = if (glass != null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = if (glass != null) FontWeight.Normal else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    // Где имя на экране: когда его нижний край уходит
                    // под строку заголовка, имя появляется в ней
                    modifier = Modifier.fillMaxWidth().onGloballyPositioned { coords ->
                        nameBottomInRoot = coords.positionInRoot().y + coords.size.height
                    }
                )
                /*
                 * ОПЕРАТОР И РЕГИОН (1.7.0, автор: «карточка звонка
                 * не из книги пустая»). Та же строка, что под номером
                 * в журнале, по той же настройке «Оператор и регион».
                 */
                organizationLine?.let { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = Space.xxs)
                    )
                }
                headerInfoLine?.let { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = Space.xxs)
                    )
                }

                Spacer(Modifier.height(Space.s))
            }

            /*
             * Прежний комментарий про отсутствие имени.
             *
             * Оба переехали в сворачивающуюся шапку: там они
             * видны сразу и уезжают при прокрутке. Дублировать
             * их значило бы занимать место дважды и оставить
             * ниже пустоту, из-за которой статистику
             * приходилось искать прокруткой.
             *
             * Осталось главное действие и ряд быстрых —
             * то, ради чего карточку открывают.
             */
            /*
             * ГЛАВНОЕ ДЕЙСТВИЕ ОТДЕЛЕНО ОТ ОСТАЛЬНЫХ.
             *
             * ══════════════════════════════════════════════════
             * ПОЧЕМУ ЗВОНОК ВЫНЕСЕН
             * ══════════════════════════════════════════════════
             * Раньше четыре кнопки стояли в ряд равными:
             * звонок, SMS, напоминание, блокировка. Но звонок
             * — то, ради чего карточку открывают в девяти
             * случаях из десяти, а блокировка — раз в месяц.
             *
             * Равный вид означал равный поиск глазами: каждый
             * раз приходилось выбирать из четырёх, хотя выбор
             * почти всегда очевиден.
             *
             * Крупная кнопка во всю ширину не требует выбора:
             * в неё попадают не глядя.
             *
             * ── Почему зелёная ─────────────────────────────────
             * Зелёный — код телефонии, тот же, что у свайпа
             * вызова и у кнопки ответа. Одно действие должно
             * выглядеть одинаково везде.
             */

            /*
             * Ряд быстрых действий — второстепенные.
             *
             * SpaceEvenly вместо фиксированного промежутка:
             * подписи разной длины иначе съезжают, и «Заблокировать
             * номер» вылезало за край, переносясь на две строки
             * с обрывом.
             */
            // Стоя ряд — в нижней панели (quickActions); здесь — только когда
            // шапка отдельной колонкой слева: там он и так под рукой (1.3.4)
            if (twoColumns) {
                if (targetText != null) CallTargetLine(targetText, onTarget)
                Row(
                    Modifier.fillMaxWidth(),
                    // По высоте кнопки равняет QuickAction — по низу кругов
                    horizontalArrangement = Arrangement.spacedBy(Space.s)
                ) { quickActions() }
            }
        }
    }
}

/**
 * Обложка карточки (1.8.4): лист страницы заходит на фото — высота
 * и скругление его верхних углов, как у шторок и нижних панелей.
 */
private val COVER_SHEET = 28.dp
/**
 * Следующий раздел начинается выше низа обложки — уже на листе, на этом
 * расстоянии ниже края листа (при среднем скруглении — на 20 dp выше низа
 * обложки; с полем подписи 16 dp «Номера» на 24 dp ниже края листа).
 */
private val COVER_SHEET_EDGE = 8.dp
/** Низ имени — над краем листа. */
private val COVER_NAME_GAP = 14.dp
/** Фото при прокрутке уезжает с этой долей скорости листа. */
private const val COVER_PARALLAX = 0.5f
/** Затемнение под именем: начинается на этой доле высоты, сила у листа. */
private const val COVER_SCRIM_FROM = 0.4f
private const val COVER_SCRIM_ALPHA = 0.6f
private const val COVER_SCRIM_STEPS = 8
/** Тон затемнения — по строкам снимка у имени (доли высоты снимка). */
private const val COVER_TONE_FROM = 0.4f
private const val COVER_TONE_TO = 0.75f
/**
 * Пока снимок читается (или не читается) — нейтральный тёмный, яркость 15 %.
 * ui-roles: своё — тон затемнения фото, а не цвет темы: под белым именем
 * на снимке он одинаков в любой теме и с любым акцентом.
 */
private val COVER_TONE_NEUTRAL = Color(0xFF26272A)

/**
 * Затемнение под именем на обложке (1.8.4): тон [tone] от [from] до [to]
 * долей высоты по кривой smootherstep (k³(6k² − 15k + 10)), дальше —
 * ровно. У линейного перехода глаз видит начало и конец полосы; у этой
 * кривой нет излома ни там, ни там. Прозрачный край — тот же тон с нулевой
 * прозрачностью, а не Color.Transparent: тот — прозрачный чёрный,
 * и по пути цвет проходил бы через серый.
 */
private fun coverScrim(tone: Color, from: Float, to: Float): Brush {
    val end = to.coerceAtLeast(from + 0.05f)
    fun strength(k: Float) = COVER_SCRIM_ALPHA * k * k * k * (k * (k * 6f - 15f) + 10f)
    val stops = Array(COVER_SCRIM_STEPS + 3) { i ->
        when (i) {
            0 -> 0f to tone.copy(alpha = 0f)
            COVER_SCRIM_STEPS + 2 -> 1f to tone.copy(alpha = strength(1f))
            else -> {
                val k = (i - 1) / COVER_SCRIM_STEPS.toFloat()
                (from + (end - from) * k) to tone.copy(alpha = strength(k))
            }
        }
    }
    return Brush.verticalGradient(*stops)
}

/**
 * ЧТО ОСТАЁТСЯ ОТ ФОТО НА ОБЛОЖКЕ (1.7.0).
 *
 * Автор, 24.10, снимки карточек: «у некоторых портреты получаются
 * обрезанными» — на обложке подбородок и плечи, а голова срезана.
 * Фото в книге почти всегда квадратное, обложка — полтора к одному:
 * при обрезке по центру уходила шестая часть сверху и снизу, а верх
 * снимка ещё и уходит под строку заголовка. Лицо на портрете — в верхней
 * трети, поэтому окно смещено к верху: сверху срезается около 5 %
 * высоты снимка, остальное — снизу.
 */
private val COVER_FOCUS = androidx.compose.ui.BiasAlignment(0f, -0.7f)

/** Б24: круг с буквами в шапке карточки без фото (2.9.35). */
private val PLAIN_HEADER_AVATAR = 112.dp

/** Матовый лист над фото (2.10.6): размытие снимка под ним и плотность тона страницы. */
private val SHEET_BLUR = 22.dp
private const val SHEET_GLASS_TOP = 0.55f
private const val SHEET_GLASS_SOLID_FROM = 0.5f
private const val SHEET_GLASS_MIDDLE = 0.94f
private val SHEET_RIM = 1.dp
