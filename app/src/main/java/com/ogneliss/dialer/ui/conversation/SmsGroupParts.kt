package com.ogneliss.dialer.ui.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.ChoiceSheet
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.ui.components.SheetRow
import com.ogneliss.dialer.ui.theme.Dimens
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.ui.theme.AvatarPalette
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.components.SheetChoiceRow
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * ЗНАЧКИ ГРУПП SMS (2.10.4; автор: «выбор пользователем цвета и пиктограммы группы»).
 *
 * Порядок не менять: в настройке хранится номер значка (SmsGroup.icon). Новые — в конец.
 */
internal object SmsGroupIcons {
    val all: List<ImageVector>
        get() = listOf(
            OgnelissIcons.Groups, OgnelissIcons.FamilyRestroom, OgnelissIcons.Home, OgnelissIcons.Work,
            OgnelissIcons.Favorite, OgnelissIcons.School, OgnelissIcons.ShoppingCart, OgnelissIcons.SportsSoccer,
            OgnelissIcons.Flight, OgnelissIcons.DirectionsCar, OgnelissIcons.Pets, OgnelissIcons.Celebration,
            OgnelissIcons.Star, OgnelissIcons.Cake, OgnelissIcons.MusicNote, OgnelissIcons.Forum,
            // 2.10.5 (просьба пользователей «больше значков»): больница, вера, еда, спорт,
            // отдых, дом и дача, дети и старшие, работа и деньги, досуг, транспорт
            OgnelissIcons.LocalHospital, OgnelissIcons.MedicalServices, OgnelissIcons.Church,
            OgnelissIcons.Restaurant, OgnelissIcons.LocalCafe, OgnelissIcons.FitnessCenter,
            OgnelissIcons.DirectionsRun, OgnelissIcons.Pool, OgnelissIcons.Hiking, OgnelissIcons.BeachAccess,
            OgnelissIcons.Cottage, OgnelissIcons.Apartment, OgnelissIcons.Construction, OgnelissIcons.ChildCare,
            OgnelissIcons.Elderly, OgnelissIcons.VolunteerActivism, OgnelissIcons.Handshake, OgnelissIcons.Savings,
            OgnelissIcons.Computer, OgnelissIcons.SportsEsports, OgnelissIcons.MenuBook,
            OgnelissIcons.TheaterComedy, OgnelissIcons.LocalFlorist, OgnelissIcons.DirectionsBus
        )

    const val COUNT = 40

    fun of(index: Int): ImageVector = all[Math.floorMod(index, COUNT)]
}

/**
 * Портрет группы: круг её цвета и значок — как портрет с буквами (AvatarPalette):
 * светлая заливка тоном и значок тем же тоном темнее; в тёмной теме — наоборот.
 *
 * ВТОРОЙ КРУГ ПОД ЗНАЧКОМ (2.10.7; автор: «группы дополнительно выделить: под значком
 * сделать второй круг со смещением… чтобы обозначить, что там несколько контактов»).
 * За кругом группы — такой же круг, сдвинутый вверх и вправо на [STACK_SHIFT] диаметра,
 * тоном чуть ближе к значку: видна только его кромка-полумесяц. Между кругами — зазор
 * [STACK_GAP] насквозь (вырез контура, а не обводка цветом фона): одинаково на странице,
 * карточке и стекле.
 *
 * Оба круга — в размере портрета (2.12.1; автор: «у групп значок слишком близко к границе,
 * сделаем чуть меньше»). Был передний круг в размер портрета, а полумесяц — за его границами:
 * сверху почти касался края карточки, справа — названия. Теперь передний меньше на сдвиг,
 * левый и нижний край — по столбцу портретов.
 * [stacked] = false — образцы значков в редакторе группы.
 */
@Composable
internal fun GroupAvatar(color: Int, icon: Int, size: Dp? = null, stacked: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val outlined = OgnelissTheme.surfaces.outlined
    val (fill, ink) = remember(color, scheme.surface, outlined) {
        AvatarPalette.colorsOf(
            AvatarPalette.toneAt(color),
            dark = scheme.surface.luminance() < 0.5f,
            highContrast = outlined,
            surface = scheme.surface
        )
    }
    val d = size ?: LocalAppearance.current.avatarSize
    val front = if (stacked) d / (1f + STACK_SHIFT) else d
    Box(
        Modifier
            .size(d)
            .then(if (stacked) Modifier.stackBehind(front, lerp(fill, ink, STACK_TONE)) else Modifier),
        contentAlignment = AbsoluteAlignment.BottomLeft
    ) {
        Box(
            Modifier
                .size(front)
                .clip(CircleShape)
                .background(fill),
            contentAlignment = Alignment.Center
        ) {
            Icon(SmsGroupIcons.of(icon), contentDescription = null, tint = ink, modifier = Modifier.size(front * ICON_PART))
        }
    }
}

/**
 * Второй круг за кругом группы — полумесяцем в правом верхнем углу (разбор у GroupAvatar);
 * передний, диаметром [front], — в левом нижнем.
 */
private fun Modifier.stackBehind(front: Dp, color: Color): Modifier = drawWithCache {
    val radius = front.toPx() / 2f
    val mid = Offset(radius, size.height - radius)
    val back = Path().apply { addOval(Rect(Offset(size.width - radius, radius), radius)) }
    val cut = Path().apply { addOval(Rect(mid, radius + STACK_GAP.toPx())) }
    val crescent = Path().apply { op(back, cut, PathOperation.Difference) }
    onDrawBehind { drawPath(crescent, color) }
}

/** Значок занимает половину круга — как силуэт у портрета без фото. */
private const val ICON_PART = 0.5f

/** Сдвиг второго круга — доля диаметра переднего (у портрета 48 dp — около 6 dp вверх и вправо). */
private const val STACK_SHIFT = 0.14f

/** Тон второго круга: от заливки к цвету значка — виден и на белом, и на тёмном. */
private const val STACK_TONE = 0.25f

/** Зазор между кругами — насквозь. */
private val STACK_GAP = 2.dp

/** Лента SMS для «↑ N новых» (2.12.4): время самой свежей строки и непрочитанные строки позже [time]. */
@Immutable
internal class SmsFeed(private val threads: List<MessagesViewModel.Thread>, private val groups: List<GroupSummary>) {
    val newest: Long = maxOf(threads.maxOfOrNull { it.last.date } ?: 0L, groups.maxOfOrNull { it.date } ?: 0L)

    fun unreadSince(time: Long): Int =
        threads.count { it.unread > 0 && it.last.date > time } + groups.count { it.unread > 0 && it.date > time }
}

/** Группа в общем списке: последнее сообщение участников и непрочитанные. */
@Immutable
internal data class GroupSummary(
    val group: SmsGroup,
    /** Последнее сообщение любого участника; null — переписок ещё нет. */
    val last: Message?,
    val unread: Int
) {
    val key: String get() = "group:${group.id}"

    /** Место в списке: последнее сообщение, а пока их нет — время создания. */
    val date: Long get() = maxOf(last?.date ?: 0L, group.created)

    /**
     * Строкой переписки — та же строка списка (ThreadRow): последнее сообщение и непрочитанные.
     * Пока сообщений нет — пустое «сообщение» с датой создания (вместо текста — участники).
     */
    fun asThread(): MessagesViewModel.Thread = MessagesViewModel.Thread(
        threadId = -1L,
        address = "",
        last = last ?: Message(
            id = -1L, isMms = false, threadId = -1L, address = "", body = "", date = group.created,
            outgoing = false, status = Message.Status.RECEIVED, read = true, subId = null
        ),
        unread = unread
    )
}

/** Строка общего списка SMS: переписка или группа (2.10.4) — по дням вперемешку. */
internal sealed interface SmsListEntry {
    val key: String
    val date: Long

    @Immutable
    data class Chat(val thread: MessagesViewModel.Thread) : SmsListEntry {
        override val key: String get() = thread.key
        override val date: Long get() = thread.last.date
    }

    @Immutable
    data class Group(val summary: GroupSummary) : SmsListEntry {
        override val key: String get() = summary.key
        override val date: Long get() = summary.date
    }
}

/**
 * Действия с группой — по долгому нажатию на её строку: закрепить, скрыть, изменить,
 * удалить. Удаление — с «Отменить» (переписки участников просто возвращаются в список).
 */
@Composable
internal fun GroupActionsSheet(
    group: SmsGroup,
    onPin: () -> Unit,
    onHide: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val close: (() -> Unit) -> () -> Unit = { action -> { onDismiss(); action() } }
    ChoiceSheet(title = group.name, onDismiss = onDismiss, scrollable = true) {
        SheetGroup {
            SheetRow(
                icon = OgnelissIcons.PushPin,
                label = stringResource(if (group.pinned) R.string.action_unpin else R.string.action_pin),
                onClick = close(onPin)
            )
            SheetDivider()
            SheetRow(
                icon = if (group.hidden) OgnelissIcons.Visibility else OgnelissIcons.VisibilityOff,
                label = stringResource(if (group.hidden) R.string.sms_group_show else R.string.sms_group_hide),
                onClick = close(onHide)
            )
            SheetDivider()
            SheetRow(icon = OgnelissIcons.Edit, label = stringResource(R.string.action_edit), onClick = close(onEdit))
            SheetDivider()
            SheetRow(
                icon = OgnelissIcons.Delete,
                label = stringResource(R.string.sms_group_delete),
                color = MaterialTheme.colorScheme.error,
                onClick = close(onDelete)
            )
        }
    }
}

/**
 * Группы в шторке «Фильтры» — все, со скрытыми: скрытую открывают отсюда.
 * Последней строкой — «Новая группа».
 */
@Composable
internal fun GroupsSheetSection(
    groups: List<GroupSummary>,
    onOpen: (SmsGroup) -> Unit,
    onCreate: () -> Unit
) {
    SheetGroup(title = stringResource(R.string.sms_groups_header)) {
        groups.forEach { s ->
            ListItem(
                leadingContent = { GroupAvatar(s.group.color, s.group.icon, size = SHEET_GROUP_AVATAR) },
                headlineContent = {
                    Text(s.group.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = if (s.group.hidden) {
                    { Text(stringResource(R.string.sms_group_hidden), style = MaterialTheme.typography.bodySmall) }
                } else null,
                trailingContent = if (s.unread > 0) {
                    {
                        Text(
                            s.unread.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else null,
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.heightIn(min = Dimens.MIN_TOUCH_TARGET).clickable { onOpen(s.group) }
            )
            SheetDivider()
        }
        SheetRow(icon = OgnelissIcons.Add, label = stringResource(R.string.sms_group_new), onClick = onCreate)
    }
}

/**
 * «В ГРУППУ SMS» ИЗ КАРТОЧЕК ДОЛГОГО НАЖАТИЯ (2.10.5).
 *
 * Просьба пользователя: «хочу добавить её в группу больницы прям из журнала — так удобнее»;
 * и из контактов. Карточки журнала, контактов и SMS открывают эту шторку:
 * • номер — тот, на котором нажали; у контакта с несколькими номерами — выбор сверху
 *   (участник группы — номер, как в редакторе: smsPinKey);
 * • касание группы — номер уходит в неё, из прежней — тоже (абонент в одной группе,
 *   SmsGroups.save); его нынешняя группа отмечена галочкой;
 * • «Новая группа» — редактор, где этот номер уже среди участников.
 */
@Composable
internal fun AddToGroupSheet(
    title: String,
    /** Номера на выбор: адрес и подпись из книги («Мобильный»); один — без выбора. */
    numbers: List<Pair<String, String?>>,
    initial: String,
    smsGroups: List<SmsGroup>,
    onAdd: (group: SmsGroup, address: String) -> Unit,
    /** null — без «Новой группы» (некуда перейти). */
    onCreate: ((address: String) -> Unit)?,
    onDismiss: () -> Unit
) {
    var chosen by rememberSaveable { mutableStateOf(initial) }
    val key = remember(chosen) { smsPinKey(chosen) }
    val current = remember(smsGroups, key) { smsGroups.firstOrNull { key in it.members } }
    ChoiceSheet(title = title, onDismiss = onDismiss, scrollable = true) {
        if (numbers.size > 1) {
            SheetGroup(title = stringResource(R.string.cards_section_number)) {
                numbers.forEachIndexed { i, (address, label) ->
                    if (i > 0) SheetDivider()
                    SheetChoiceRow(
                        selected = address == chosen,
                        label = PhoneFormatter.format(address),
                        supporting = label,
                        onClick = { chosen = address }
                    )
                }
            }
        }
        SheetGroup(title = stringResource(R.string.sms_groups_header)) {
            smsGroups.forEachIndexed { i, g ->
                val here = g.id == current?.id
                ListItem(
                    leadingContent = { GroupAvatar(g.color, g.icon, size = SHEET_GROUP_AVATAR) },
                    headlineContent = {
                        Text(g.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = if (g.hidden) {
                        { Text(stringResource(R.string.sms_group_hidden), style = MaterialTheme.typography.bodySmall) }
                    } else null,
                    trailingContent = if (here) {
                        { Icon(OgnelissIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                        .semantics { selected = here }
                        .clickable {
                            if (!here) onAdd(g, chosen)
                            onDismiss()
                        }
                )
                if (i < smsGroups.lastIndex || onCreate != null) SheetDivider()
            }
            if (onCreate != null) {
                SheetRow(
                    icon = OgnelissIcons.Add,
                    label = stringResource(R.string.sms_group_new),
                    onClick = { onDismiss(); onCreate(chosen) }
                )
            }
        }
    }
}

/** Значок группы в шторке — по размеру радиокнопки рядом. */
private val SHEET_GROUP_AVATAR = 28.dp
