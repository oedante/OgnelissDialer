package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.OperatorMatch
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.theme.Blue80
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.Green80
import com.ogneliss.dialer.ui.theme.MessageBlue
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ВЫБОР SIM — КАРТОЧКАМИ, ПО ДЕЙСТВИЮ (1.8.0).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ОТКУДА
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 25.10: «не на всех кнопках звонка и сообщений можно выбрать
 * сим-карту»; «окно выбора сим-карты не учитывает действие, которое будет
 * совершаться. Оно всегда одно»; «панели выбора SIM лучше сделать не
 * выезжающими снизу, а как при долгом нажатии на карточку в журнале или
 * контакт. Пользователям такое нравится».
 *
 * Было (до 1.7.0): окно посередине (SimChooserDialog) с зелёной трубкой
 * в каждой строке — и для звонка, и для SMS; открывалось только свайпом
 * и из карточки абонента.
 *
 * ── Что на экране ─────────────────────────────────────────────────────────
 * Та же стопка, что у действий по долгому нажатию (CardsOverlay): список
 * размыт, карточки встают у места нажатия.
 *   1. Кому и что: портрет, имя, номер; строка действия — «С какой SIM
 *      звонить?» с зелёной трубкой или «С какой SIM написать?» с синим
 *      конвертом. Цвет и значок отвечают на вопрос «что сейчас будет».
 *   2. Карты: номер слота, подпись карты, свой номер; справа — значок
 *      действия или метка «тот же оператор». Ниже — пояснения: выбор
 *      запомнится за номером (звонок, настройка «Запоминать SIM»); для
 *      SMS карта — подсказка приложению сообщений; метка — по плану
 *      нумерации.
 *
 * Касание мимо карточек и «Назад» закрывают, как у действий.
 */
@Composable
fun SimChoiceOverlay(
    request: DialerViewModel.SimRequest,
    /** Где было нажатие — в координатах экрана; null — стопка на пятой части высоты. */
    anchorY: Float?,
    onDismiss: () -> Unit
) {
    val isCall = request.action == DialerViewModel.SimAction.CALL
    // В тёмной теме — светлые оттенки тех же цветов: тёмно-зелёный значок
    // и надпись на тёмной карточке не читались бы (контраст ниже 3 : 1)
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val green = if (dark) Green80 else CallGreen
    val accent = if (isCall) green else if (dark) Blue80 else MessageBlue
    // Только выбор — без трубки: она обещала бы звонок (2.12.4)
    val actionIcon = if (request.pickOnly) OgnelissIcons.SimCard else if (isCall) OgnelissIcons.Call else OgnelissIcons.Message
    val formatted = remember(request.number) { PhoneFormatter.format(request.number) }
    // Метка — только у карт, чей оператор совпал с оператором номера
    val sameOperator = remember(request) {
        request.sims.filter { OperatorMatch.same(it.carrier, it.label, request.numberOperator) }
            .map { it.slotIndex }.toSet()
    }

    CardsOverlay(anchorY = anchorY, onDismiss = onDismiss) { close ->
        ActionCard {
            Row(
                Modifier.padding(start = Space.l, end = Space.l, top = Space.l),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RowAvatar(request.photoUri, size = AVATAR, name = request.contactName)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        request.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Номер вторым рядом — только если заголовок не он сам
                    if (request.displayName != formatted) {
                        Text(
                            formatted,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(
                Modifier.padding(Space.l),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionBadge(actionIcon, accent)
                Spacer(Modifier.width(Space.m))
                Column {
                    Text(
                        stringResource(if (isCall) R.string.sim_chooser_title else R.string.sim_chooser_title_sms),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (request.pickOnly) Text(
                        stringResource(R.string.card_sim_pick_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // Без этой строки непонятно, почему сегодня спрашивают, а вчера звонили сразу
                    if (request.missing) Text(
                        stringResource(R.string.sim_chooser_missing),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ActionCard {
            Column(Modifier.padding(vertical = Space.s)) {
                request.sims.forEach { sim ->
                    SimChoiceRow(
                        sim = sim,
                        same = sim.slotIndex in sameOperator,
                        actionIcon = actionIcon,
                        accent = accent,
                        green = green,
                        actionLabel = stringResource(if (request.pickOnly) R.string.card_target_pick_sim else if (isCall) R.string.action_call else R.string.action_sms)
                    ) {
                        // Действие — сразу, карточки гаснут после: звонок не ждёт анимации
                        request.onChosen(sim.slotIndex)
                        close()
                    }
                }
                /*
                 * Строк под картами («Выбор запомнится для номера», «Карта
                 * передаётся приложению SMS как подсказка», «Оператор —
                 * по плану нумерации») нет с 2.1.0: правило автора
                 * 07.11.2026, пояснений не показываем. Метка «тот же
                 * оператор» у карты осталась — это сведения, а не пояснение.
                 */
            }
        }
    }
}

/** Номер в карточке номеров (2.10.4): на что звонить и что о нём сказать. */
@Immutable
data class CardNumber(
    /** Номер как в книге или журнале — на него звонят и пишут. */
    val value: String,
    /** Тип номера из книги: «Мобильный», «Рабочий»; null — нет. */
    val label: String?,
    /** Оператор номера по плану нумерации — для метки «тот же оператор»; null — меток нет. */
    val operator: String?,
    /** Номер этой записи: при нескольких номерах — жирнее, видно, с какого был звонок. */
    val current: Boolean = false
)

/**
 * НОМЕРА И КАРТЫ — ОДНОЙ КАРТОЧКОЙ ПО ДОЛГОМУ НАЖАТИЮ (2.10.4).
 *
 * Автор, 12.12.2026 (снимки): «при удержании появляется разный вид панелей в зависимости
 * от количества номеров. Нужно привести к одному виду с сохранением функционала».
 *
 * Было (2.9.28–2.10.3) три вида:
 *   - один номер, две SIM — строки карт под карточкой «кто» (SimActionsCard);
 *   - несколько номеров, две SIM — номера списком в самой карточке «кто», под каждым
 *     четыре кнопки-«пилюли»: трубка 1, трубка 2, конверт 1, конверт 2 (NumberLine, SimPill);
 *   - одна SIM — «Позвонить» и «SMS» в ряду быстрых действий, а несколько номеров —
 *     с трубкой и конвертом в карточке «кто».
 *
 * Стало — одна карточка между «кто» и рядом действий, при любом числе номеров и карт.
 * Каждая строка устроена одинаково: слева что (карта или номер), справа синий конверт
 * (своя кнопка 48 dp) и зелёная трубка; касание строки — звонок.
 *   - Две карты и больше: на каждую карту — строка «SIM N · оператор» со своим номером
 *     и меткой «тот же оператор». Номеров несколько — над строками каждого номера его
 *     подпись: номер и тип.
 *   - Одна карта (или выбрана «Карта для звонков и SMS»): на каждый номер — строка
 *     с номером и типом. Долгое нажатие на строку или конверт — выбор SIM, если карт
 *     в телефоне больше одной (как было у «Позвонить» и «SMS» в ряду).
 *   - Номер один и он уже заголовок карточки «кто» (номер не из книги) — подписи номера
 *     нет: строка показывает карту, с которой уйдёт звонок.
 * «Позвонить» и «SMS» из ряда быстрых действий убраны везде — их заменяют строки.
 * Номер скрыт — карточки нет: звонить и писать некуда.
 */
@Composable
fun NumbersActionsCard(
    numbers: List<CardNumber>,
    /** Подписывать номера: false — номер один и он уже заголовок карточки «кто». */
    showNumbers: Boolean,
    /** Карты для исходящих (SimCallPlan.outgoing): две и больше — строка на каждую. */
    sims: List<SimSlot>,
    /** Можно ли писать (CallAvailability.canSms): нельзя — конверт серый и не нажимается. */
    canSms: Boolean,
    /** Звонок: [SimSlot] — со строки карты; null — как обычно (настройки, запомненная карта). */
    onCall: (number: String, sim: SimSlot?) -> Unit,
    onSms: (number: String, sim: SimSlot?) -> Unit,
    /** Долгое нажатие на строку номера — выбор SIM; null — карта в телефоне одна. */
    onChooseSim: ((number: String, action: DialerViewModel.SimAction) -> Unit)?,
    /** Касание подписи номера — выбрать его, не звоня (2.12.4); null — подпись не нажимается. */
    onPick: ((number: String) -> Unit)? = null
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val green = if (dark) Green80 else CallGreen
    val blue = if (dark) Blue80 else MessageBlue
    val several = numbers.size > 1
    ActionCard {
        Column(Modifier.padding(vertical = Space.s)) {
            numbers.forEachIndexed { index, number ->
                if (index > 0) OgnelissDivider(Modifier.padding(horizontal = Space.l, vertical = Space.xs))
                val formatted = remember(number.value) { PhoneFormatter.format(number.value) }
                val bold = several && number.current
                val choose = onChooseSim
                when {
                    sims.size > 1 || (onPick != null && sims.isNotEmpty()) -> {
                        if (showNumbers) NumberCaption(formatted, number.label, bold, onPick?.let { pick -> { pick(number.value) } })
                        sims.forEach { sim ->
                            SimActionRow(
                                sim = sim,
                                same = OperatorMatch.same(sim.carrier, sim.label, number.operator),
                                green = green,
                                blue = blue,
                                canSms = canSms,
                                onCall = { onCall(number.value, sim) },
                                onSms = { onSms(number.value, sim) }
                            )
                        }
                    }
                    // Одна карта, номер не из книги: строка показывает карту, с которой уйдёт звонок
                    !showNumbers && sims.isNotEmpty() -> SimActionRow(
                        sim = sims.first(),
                        same = OperatorMatch.same(sims.first().carrier, sims.first().label, number.operator),
                        green = green,
                        blue = blue,
                        canSms = canSms,
                        onCall = { onCall(number.value, null) },
                        onSms = { onSms(number.value, null) },
                        onCallLong = choose?.let { pick -> { pick(number.value, DialerViewModel.SimAction.CALL) } },
                        onSmsLong = choose?.let { pick -> { pick(number.value, DialerViewModel.SimAction.SMS) } }
                    )
                    else -> NumberSimRow(
                        slot = null,
                        title = formatted,
                        bold = bold,
                        subtitle = number.label,
                        same = false,
                        green = green,
                        blue = blue,
                        canSms = canSms,
                        smsDescription = stringResource(R.string.action_sms) + " " + formatted,
                        onCall = { onCall(number.value, null) },
                        onSms = { onSms(number.value, null) },
                        onCallLong = choose?.let { pick -> { pick(number.value, DialerViewModel.SimAction.CALL) } },
                        onSmsLong = choose?.let { pick -> { pick(number.value, DialerViewModel.SimAction.SMS) } }
                    )
                }
            }
        }
    }
}

/** Подпись номера над строками его карт: номер и тип; для TalkBack — заголовок. */
@Composable
private fun NumberCaption(formatted: String, label: String?, bold: Boolean, onPick: (() -> Unit)?) {
    val pickLabel = stringResource(R.string.card_number_select)
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (onPick == null) Modifier
                else Modifier.clickable(onClickLabel = pickLabel, role = Role.Button, onClick = onPick).heightIn(min = TOUCH)
            )
            .padding(start = Space.l, end = Space.l, top = Space.xs, bottom = Space.xxs)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            formatted,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
        label?.takeIf { it.isNotBlank() }?.let {
            Text(
                " · $it",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Строка карты: «SIM N · оператор», свой номер карты, метка «тот же оператор». */
@Composable
private fun SimActionRow(
    sim: SimSlot,
    same: Boolean,
    green: Color,
    blue: Color,
    canSms: Boolean,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onCallLong: (() -> Unit)? = null,
    onSmsLong: (() -> Unit)? = null
) {
    val slotName = "SIM ${sim.slotIndex + 1}"
    val second = sim.label.takeIf { it.isNotBlank() && it != slotName } ?: sim.carrier
    NumberSimRow(
        slot = sim.slotIndex,
        title = listOfNotNull(slotName, second).joinToString(" · "),
        bold = false,
        subtitle = sim.number?.takeIf { it.isNotBlank() }?.let { PhoneFormatter.format(it) },
        same = same,
        green = green,
        blue = blue,
        canSms = canSms,
        smsDescription = "SMS · $slotName",
        onCall = onCall,
        onSms = onSms,
        onCallLong = onCallLong,
        onSmsLong = onSmsLong
    )
}

/**
 * Строка с двумя действиями — одна на все случаи (2.10.4). Строка целиком — звонок
 * (для TalkBack — «Позвонить», текст строки читается одной фразой); конверт — отдельная
 * кнопка 48 dp со своей подписью. Долгое нажатие на строку и конверт — выбор SIM, если задано.
 */
@Composable
private fun NumberSimRow(
    /** Слот карты для плашки слева; null — плашки нет (строка номера). */
    slot: Int?,
    title: String,
    bold: Boolean,
    subtitle: String?,
    same: Boolean,
    green: Color,
    blue: Color,
    canSms: Boolean,
    smsDescription: String,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onCallLong: (() -> Unit)?,
    onSmsLong: (() -> Unit)?
) {
    val scheme = MaterialTheme.colorScheme
    val surfaces = OgnelissTheme.surfaces
    val callLabel = stringResource(R.string.action_call)
    val smsLabel = stringResource(R.string.action_sms)
    val chooseLabel = stringResource(R.string.a11y_choose_sim)
    val chooseSmsLabel = stringResource(R.string.a11y_choose_sim_sms)
    val rowClick = if (onCallLong != null) {
        Modifier.combinedClickableCompat(onCall, onCallLong, callLabel, chooseLabel)
    } else {
        Modifier.clickable(onClickLabel = callLabel, role = Role.Button, onClick = onCall)
    }
    val smsClick = when {
        !canSms -> Modifier.clickable(enabled = false, onClickLabel = smsLabel, role = Role.Button, onClick = onSms)
        onSmsLong != null -> Modifier.combinedClickableCompat(onSms, onSmsLong, smsLabel, chooseSmsLabel)
        else -> Modifier.clickable(onClickLabel = smsLabel, role = Role.Button, onClick = onSms)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s)
            .clip(MaterialTheme.shapes.large)
            .then(rowClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = ROW_MIN)
            .padding(start = Space.s, end = Space.xs, top = Space.s, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (slot != null) {
            SlotBadge(slot, surfaces.card)
            Spacer(Modifier.width(Space.m))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (bold) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (same) {
                Text(
                    stringResource(R.string.sim_choice_same_operator),
                    style = MaterialTheme.typography.labelMedium,
                    color = green
                )
            }
        }
        Spacer(Modifier.width(Space.xs))
        // Конверт — своя кнопка: касание по нему не звонит
        Box(
            Modifier
                .size(TOUCH)
                .clip(CircleShape)
                .then(smsClick)
                .semantics { contentDescription = smsDescription },
            contentAlignment = Alignment.Center
        ) {
            val tint = if (canSms) blue else scheme.outline
            Box(
                Modifier
                    .size(CIRCLE)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = BADGE_ALPHA).compositeOver(surfaces.card)),
                contentAlignment = Alignment.Center
            ) {
                Icon(OgnelissIcons.Message, contentDescription = null, tint = tint, modifier = Modifier.size(ICON_ROW))
            }
        }
        // Трубка — знак того, что делает касание строки; сама не нажимается отдельно
        Box(
            Modifier
                .padding(start = Space.xs)
                .size(CIRCLE)
                .clip(CircleShape)
                .background(com.ogneliss.dialer.util.LocalCallAvailability.current.callTint(CallGreen)),
            contentAlignment = Alignment.Center
        ) {
            Icon(OgnelissIcons.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(ICON_ROW))
        }
    }
}

/** Номер слота в плашке цвета карты (SimColors), как в выборе SIM и в журнале. */
@Composable
private fun SlotBadge(slotIndex: Int, card: Color) {
    Box(
        Modifier
            .size(SLOT)
            .clip(RoundedCornerShape(SLOT_RADIUS))
            .background(com.ogneliss.dialer.ui.theme.SimColors.container(slotIndex).compositeOver(card)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "${slotIndex + 1}",
            style = MaterialTheme.typography.titleSmall,
            color = com.ogneliss.dialer.ui.theme.SimColors.of(slotIndex)
        )
    }
}

/** Значок действия в светлом круге его цвета: зелёная трубка или синий конверт. */
@Composable
private fun ActionBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, accent: Color) {
    Box(
        Modifier
            .size(BADGE)
            .clip(CircleShape)
            .background(accent.copy(alpha = BADGE_ALPHA).compositeOver(OgnelissTheme.surfaces.card)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(ICON_SMALL))
    }
}

/**
 * Строка карты: нажимается целиком; подпись действия для TalkBack —
 * «Позвонить» или «SMS», остальное (слот, подпись, номер, метка) читается
 * одной фразой.
 */
@Composable
private fun SimChoiceRow(
    sim: SimSlot,
    same: Boolean,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    /** Зелёный по теме — для метки «тот же оператор». */
    green: Color,
    actionLabel: String,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val surfaces = OgnelissTheme.surfaces
    // Литерал, как в SimRepository: «SIM 1» так подписана карта и в настройках Android
    val slotName = "SIM ${sim.slotIndex + 1}"
    val second = sim.label.takeIf { it.isNotBlank() && it != slotName } ?: sim.carrier
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = ROW_MIN)
            .padding(horizontal = Space.s, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 2.1.0: цвет карты (SimColors), как плашка SIM в журнале
        SlotBadge(sim.slotIndex, surfaces.card)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(
                listOfNotNull(slotName, second).joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            sim.number?.takeIf { it.isNotBlank() }?.let { own ->
                Text(
                    PhoneFormatter.format(own),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(Space.s))
        if (same) {
            // Метка тем же зелёным, что звонок: «выгоднее» читается без слов
            Text(
                stringResource(R.string.sim_choice_same_operator),
                style = MaterialTheme.typography.labelMedium,
                color = green,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(green.copy(alpha = BADGE_ALPHA).compositeOver(surfaces.card))
                    .padding(horizontal = Space.m, vertical = Space.xs)
            )
        } else {
            Icon(actionIcon, contentDescription = null, tint = accent)
        }
    }
}

private val AVATAR = 52.dp
private val BADGE = 32.dp
private val ICON_SMALL = 18.dp
/** Строка карты — выше обычной: в неё целятся пальцем, промах стоит денег. */
private val ROW_MIN = 64.dp
private val SLOT = 36.dp
private val SLOT_RADIUS = 10.dp
/** Светлая заливка значка действия и метки — как круги в карточках действий. */
private const val BADGE_ALPHA = 0.14f
private const val SLOT_ALPHA = 0.6f
/** Цель касания конверта в строке карты — 48 dp. */
private val TOUCH = 48.dp
/** Круг значка в строке карты — как кнопки быстрых действий, но мельче: строка не ряд кнопок. */
private val CIRCLE = 40.dp
private val ICON_ROW = 20.dp
