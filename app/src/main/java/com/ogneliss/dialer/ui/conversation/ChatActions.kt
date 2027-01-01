package com.ogneliss.dialer.ui.conversation

import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.components.LabeledIconButton
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import com.ogneliss.dialer.ui.components.SimIcon
import com.ogneliss.dialer.ui.components.cappedAt
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.SimColors
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.LocalCallAvailability
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ДЕЙСТВИЯ ПЕРЕПИСКИ — РЯДОМ ПОД ПОЛЕМ, У БОЛЬШОГО ПАЛЬЦА (2.12.0).
 *
 * Автор, 27.12.2026: «Кнопка звонка должна быть внизу тоже, чтобы не тянуться наверх
 * постоянно»; «к номеру надо добавить маленькую галочку основного номера»; из трёх
 * вариантов выбран этот — «только сделаем островом, как на главном экране».
 *
 * Пять мест, как на нижней панели главного экрана: те же кнопки (LabeledIconButton), та же
 * высота, в центре — сплошная:
 *
 *   SIM          касание — следующая карта, удержание — выбор карты; одна карта — места нет
 *   номер        куда звоним и пишем: последние цифры, значок типа, галочка у основного;
 *                касание — все номера. В группе здесь «Кому»: портрет и имя участника
 *   Позвонить    зелёная или своего цвета карты; удержание — с какой карты
 *   Сведения     карточка человека; в группе — «Участники»
 *   Ещё          то, что было под «⋮» в шапке
 *
 * Ряд один и тот же в переписке, беседе и группе: место кнопки не меняется никогда.
 */
@Composable
internal fun ChatActions(
    sims: List<SimSlot>,
    /** Карта, с которой уйдут SMS и звонок; null — по умолчанию. */
    subId: Int?,
    onSelectSim: (Int) -> Unit,
    /** Подпись места «номер» — для общего размера подписей ряда. */
    targetLabel: String,
    target: @Composable (Modifier, List<String>) -> Unit,
    /** Номер можно набрать; буквенному отправителю в группе не позвонить. */
    canDial: Boolean,
    onCall: () -> Unit,
    onCallWithSim: (SimSlot) -> Unit,
    /** Свой цвет карты звонка (2.11.10); null — зелёная. */
    callFill: Color?,
    infoIcon: ImageVector,
    infoLabelRes: Int,
    onInfo: () -> Unit,
    /** null — действий нет, места «Ещё» тоже. */
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val manySims = sims.size > 1
    // Один размер подписей в ряду, по самой широкой (2.9.11, FitText.peers)
    val labels = listOfNotNull(
        if (manySims) stringResource(R.string.filter_group_sim) else null,
        targetLabel,
        stringResource(R.string.action_call),
        stringResource(infoLabelRes),
        if (onMore != null) stringResource(R.string.action_more) else null
    )
    Row(modifier.padding(horizontal = Space.xxs), verticalAlignment = Alignment.CenterVertically) {
        // Нет соседа — место шире вдвое: «Позвонить» всегда посередине
        if (manySims) SimPlace(sims, subId, onSelectSim, Modifier.weight(1f), labels)
        target(Modifier.weight(if (manySims) 1f else 2f), labels)
        CallPlace(sims, canDial, onCall, onCallWithSim, callFill, Modifier.weight(1f), labels)
        LabeledIconButton(
            icon = infoIcon, labelRes = infoLabelRes, onClick = onInfo, fitLabel = true, labelPeers = labels,
            modifier = Modifier.weight(if (onMore != null) 1f else 2f)
        )
        if (onMore != null) LabeledIconButton(
            icon = OgnelissIcons.MoreVert, labelRes = R.string.action_more, onClick = onMore, fitLabel = true,
            labelPeers = labels, modifier = Modifier.weight(1f)
        )
    }
}

/** Где ряд действий: под полем; телефон боком — в одной строке с полем, а с клавиатурой его нет. */
internal enum class ChatActionsPlace { BELOW, BESIDE, HIDDEN }

/**
 * Боком высоты ~360 dp на всё: второй ряд оставил бы ленте одну строку, а с клавиатурой —
 * ничего. [shown] — действиям есть с кем работать, [emojiOpen] — открыты смайлы.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun chatActionsPlace(shown: Boolean, emojiOpen: Boolean = false): ChatActionsPlace = when {
    !shown -> ChatActionsPlace.HIDDEN
    !LocalWindowLayout.current.isShort -> ChatActionsPlace.BELOW
    emojiOpen || WindowInsets.isImeVisible -> ChatActionsPlace.HIDDEN
    else -> ChatActionsPlace.BESIDE
}

/**
 * СВОЯ SIM (2.12.0; с 2.11.1 — квадратом слева от поля). Автор, 20.12.2026: «можно даже не
 * выбор, а по нажатию менять, а при удержании показывать окно выбора». Касание — следующая
 * карта с лёгким отзывом вибрацией, удержание — меню карт с именем и оператором. Карта одна
 * на звонок и SMS. «▯1» — значок и цифра цветом карты (SimColors), как пометка в журнале.
 */
@Composable
private fun SimPlace(
    sims: List<SimSlot>,
    subId: Int?,
    onSelectSim: (Int) -> Unit,
    modifier: Modifier,
    labels: List<String>
) {
    var open by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val ordered = remember(sims) { sims.sortedBy { it.slotIndex } }
    val currentIndex = ordered.indexOfFirst { it.subscriptionId == subId }
    val current = ordered.getOrNull(currentIndex)
    Box(modifier) {
        LabeledIconButton(
            icon = OgnelissIcons.SimCard,
            labelRes = R.string.filter_group_sim,
            contentDescription = current?.let(::simOrdinalName) ?: stringResource(R.string.sms_sim_default),
            onClickLabel = stringResource(R.string.sms_switch_sim),
            onClick = {
                // Нет выбранной (-1) — первая; последняя — снова первая
                val next = ordered[(currentIndex + 1) % ordered.size]
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectSim(next.subscriptionId)
            },
            onLongClick = { open = true },
            onLongClickLabel = stringResource(R.string.a11y_choose_sim),
            fitLabel = true,
            labelPeers = labels,
            modifier = Modifier.fillMaxWidth(),
            pill = {
                Crossfade(targetState = current?.slotIndex, animationSpec = com.ogneliss.dialer.ui.components.Motion.fade(), label = "sim") { slot ->
                    if (slot == null) Icon(OgnelissIcons.SimCard, contentDescription = null)
                    else Row(verticalAlignment = Alignment.CenterVertically) {
                        SimIcon(slot, Modifier.size(PLACE_ICON))
                        Text((slot + 1).toString(), style = MaterialTheme.typography.labelLarge.cappedAt(DIGIT_MAX), color = SimColors.of(slot))
                    }
                }
            }
        )
        SimMenu(ordered, open, onDismiss = { open = false }, onPick = { onSelectSim(it.subscriptionId) }, checkedSub = subId)
    }
}

/** «Позвонить» — посередине, сплошная; звонить нельзя — серая (CallAvailability). */
@Composable
private fun CallPlace(
    sims: List<SimSlot>,
    canDial: Boolean,
    onCall: () -> Unit,
    onCallWithSim: (SimSlot) -> Unit,
    fill: Color?,
    modifier: Modifier,
    labels: List<String>
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        LabeledIconButton(
            icon = OgnelissIcons.Call,
            labelRes = R.string.action_call,
            onClick = onCall,
            enabled = canDial,
            filled = true,
            fill = LocalCallAvailability.current.callTint(fill ?: CallGreen),
            onFill = Color.White,
            onLongClick = if (canDial && sims.size > 1) ({ open = true }) else null,
            onLongClickLabel = stringResource(R.string.a11y_choose_sim),
            fitLabel = true,
            labelPeers = labels,
            modifier = Modifier.fillMaxWidth()
        )
        SimMenu(sims, open, onDismiss = { open = false }, onPick = onCallWithSim)
    }
}

/** Последние цифры номера — подпись места: номер целиком там не поместится, а эти отличают один от другого. */
internal fun numberTail(number: String): String = number.filter { it.isDigit() }.takeLast(TAIL_DIGITS)

/**
 * На какой номер звоним и пишем (2.11.0 — чипами над полем, 2.12.0 — местом в ряду).
 * Касание — все номера человека; место есть и при одном номере: ряд не сдвигается, а галочка
 * и тип видны.
 */
@Composable
internal fun NumberPlace(
    numbers: List<ConversationViewModel.PersonNumber>,
    target: String,
    onSelect: (String) -> Unit,
    modifier: Modifier,
    labels: List<String>
) {
    var open by remember { mutableStateOf(false) }
    val key = remember(target) { smsPinKey(target) }
    val current = numbers.firstOrNull { it.key == key } ?: ConversationViewModel.PersonNumber(target, null, key)
    val primary = stringResource(R.string.number_primary)
    val tail = numberTail(current.value)
    Box(modifier) {
        LabeledIconButton(
            icon = numberTypeIcon(current.type),
            labelRes = R.string.a11y_choose_number,
            labelText = tail,
            contentDescription = listOfNotNull(
                current.label, PhoneFormatter.format(current.value), primary.takeIf { current.primary }
            ).joinToString(", "),
            onClickLabel = stringResource(R.string.a11y_choose_number),
            onClick = { open = true },
            fitLabel = true,
            labelPeers = labels,
            modifier = Modifier.fillMaxWidth(),
            pill = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Подписи выключены или телефон боком — цифры вместо значка: без них номер не узнать
                    if (labelsShown()) Icon(numberTypeIcon(current.type), contentDescription = null, modifier = Modifier.size(PLACE_ICON))
                    else FitText(tail, style = MaterialTheme.typography.labelLarge, color = LocalContentColor.current, minScale = 0.6f)
                    if (current.primary) PrimaryMark(Modifier.padding(start = Space.xxs))
                }
            }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            ScaledSheetContent {
                numbers.ifEmpty { listOf(current) }.forEach { number ->
                    val second = listOfNotNull(number.label, primary.takeIf { number.primary }).joinToString(" · ")
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(PhoneFormatter.format(number.value), style = MaterialTheme.typography.bodyLarge)
                                if (second.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        second,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (number.primary) PrimaryMark(Modifier.padding(start = Space.xs))
                                }
                            }
                        },
                        onClick = { open = false; onSelect(number.value) },
                        modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                        leadingIcon = { Icon(numberTypeIcon(number.type), contentDescription = null) },
                        trailingIcon = if (number.key == key) ({ Icon(OgnelissIcons.Check, contentDescription = null) }) else null
                    )
                }
            }
        }
    }
}

/**
 * «Кому» в группе — на месте номера: портрет и имя участника, которому уйдёт SMS и звонок.
 * Полное имя — над текстом в самом поле («Кому: …», SmsComposeField.label).
 */
@Composable
internal fun RecipientPlace(
    contact: Contact?,
    /** Полное имя или номер — для TalkBack. */
    name: String,
    /** Короткая подпись: имя без фамилии или последние цифры ([recipientLabel]). */
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    labels: List<String>
) = LabeledIconButton(
    icon = OgnelissIcons.Person,
    labelRes = R.string.sms_group_pick,
    labelText = label,
    contentDescription = stringResource(R.string.sms_group_to, name),
    onClickLabel = stringResource(R.string.sms_group_pick),
    onClick = onClick,
    fitLabel = true,
    labelPeers = labels,
    modifier = modifier,
    pill = { RowAvatar(contact?.photoUri, size = PLACE_AVATAR, name = contact?.displayName) }
)

/** Имя без фамилии: место узкое, а в группе своих узнают по имени; не из книги — последние цифры. */
internal fun recipientLabel(contact: Contact?, address: String): String =
    contact?.displayName?.trim()?.substringBefore(' ')?.takeIf { it.isNotEmpty() }
        ?: numberTail(address).ifEmpty { address }

/** Подписи под кнопками видны — то же правило, что у LabeledIconButton.showLabel. */
@Composable
private fun labelsShown(): Boolean = !LocalWindowLayout.current.isShort && LocalAppearance.current.buttonLabels

/** Галочка основного номера (автор, 27.12.2026: «маленькую галочку основного номера»). */
@Composable
private fun PrimaryMark(modifier: Modifier = Modifier) = Icon(
    OgnelissIcons.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
    modifier = modifier.size(PRIMARY_MARK)
)

/** Меню карт — общее у места SIM и «Позвонить». [checkedSub] — с галочкой. */
@Composable
private fun SimMenu(
    sims: List<SimSlot>,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onPick: (SimSlot) -> Unit,
    checkedSub: Int? = null
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        ScaledSheetContent {
            sims.forEach { sim ->
                val second = simSecondLine(sim)
                DropdownMenuItem(
                    text = {
                        Column {
                            // Пункт меню — bodyLarge, как во всех меню (2.4.0)
                            Text(simOrdinalName(sim), style = MaterialTheme.typography.bodyLarge)
                            if (second != null) Text(
                                second,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = { onDismiss(); onPick(sim) },
                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight),
                    leadingIcon = { SimIcon(sim.slotIndex, Modifier.size(FlowUi.iconSizeInline)) },
                    trailingIcon = if (sim.subscriptionId == checkedSub) {
                        { Icon(OgnelissIcons.Check, contentDescription = null) }
                    } else null
                )
            }
        }
    }
}

/** «SIM 1» — порядковый номер слота, как в настройках Android. */
private fun simOrdinalName(sim: SimSlot): String = "SIM ${sim.slotIndex + 1}"

/** Вторая строка: имя карты, если оно не «SIM n», иначе оператор. */
private fun simSecondLine(sim: SimSlot): String? =
    sim.label.takeIf { it.isNotBlank() && it != simOrdinalName(sim) } ?: sim.carrier?.takeIf { it.isNotBlank() }

/** Значок типа номера (2.11.6): домашний, рабочий, остальные — телефон (трубка — у «Позвонить»). */
private fun numberTypeIcon(type: Int?): ImageVector = when (type) {
    Phone.TYPE_HOME, Phone.TYPE_FAX_HOME -> OgnelissIcons.Home
    Phone.TYPE_WORK, Phone.TYPE_COMPANY_MAIN, Phone.TYPE_FAX_WORK, Phone.TYPE_WORK_PAGER -> OgnelissIcons.Work
    else -> OgnelissIcons.Smartphone
}

private const val TAIL_DIGITS = 4

/** Значок места — как у соседей в ряду. */
private val PLACE_ICON = 24.dp

/** Цифра SIM у значка растёт со шрифтом до размера, при котором она ещё рядом с ним помещается. */
private val DIGIT_MAX = 18.dp

/** Портрет «Кому» — в высоту таблетки кнопки (40 dp) с полем. */
private val PLACE_AVATAR = 32.dp

/** Галочка основного: меньше цифр, чтобы не читалась как «выбран». */
private val PRIMARY_MARK = 14.dp
