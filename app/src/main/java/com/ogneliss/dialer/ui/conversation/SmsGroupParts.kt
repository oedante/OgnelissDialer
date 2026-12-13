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
import com.ogneliss.dialer.ui.components.ListSheetGroup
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.sms.Message
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.ui.theme.AvatarPalette
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme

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
            OgnelissIcons.Star, OgnelissIcons.Cake, OgnelissIcons.MusicNote, OgnelissIcons.Forum
        )

    const val COUNT = 16

    fun of(index: Int): ImageVector = all[Math.floorMod(index, COUNT)]
}

/**
 * Портрет группы: круг её цвета и значок — как портрет с буквами (AvatarPalette):
 * светлая заливка тоном и значок тем же тоном темнее; в тёмной теме — наоборот.
 */
@Composable
internal fun GroupAvatar(color: Int, icon: Int, size: Dp? = null) {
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
    Box(
        Modifier.size(d).clip(CircleShape).background(fill),
        contentAlignment = Alignment.Center
    ) {
        Icon(SmsGroupIcons.of(icon), contentDescription = null, tint = ink, modifier = Modifier.size(d * ICON_PART))
    }
}

/** Значок занимает половину круга — как силуэт у портрета без фото. */
private const val ICON_PART = 0.5f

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
    ChoiceSheet(title = group.name, onDismiss = onDismiss) {
        ListSheetGroup {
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
    ListSheetGroup(title = stringResource(R.string.sms_groups_header)) {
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

/** Значок группы в шторке — по размеру радиокнопки рядом. */
private val SHEET_GROUP_AVATAR = 28.dp
