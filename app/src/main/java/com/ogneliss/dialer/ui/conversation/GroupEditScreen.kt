package com.ogneliss.dialer.ui.conversation

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.itemsIndexed
import com.ogneliss.dialer.ui.components.SettingsActionRow
import com.ogneliss.dialer.ui.components.OgnelissCard
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.sms.MessageStore
import com.ogneliss.dialer.sms.SmsGroup
import com.ogneliss.dialer.sms.SmsGroups
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.components.OgnelissTextField
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.components.SentenceKeyboard
import com.ogneliss.dialer.ui.theme.AvatarPalette
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * РЕДАКТОР ГРУППЫ SMS (2.10.4).
 *
 * Автор: «вместо всех аватаров наложением — выбор пользователем цвета и пиктограммы группы
 * из выбранных». Здесь: название, цвет (12 тонов портретов, AvatarPalette), значок
 * (SmsGroupIcons) и участники — из недавних переписок и книги, поиском по имени или номеру.
 * Участник другой группы помечен «В группе «…»»: добавленный сюда, он уходит оттуда
 * (абонент — в одной группе, SmsGroups.save).
 *
 * «Сохранить» — когда есть название и хотя бы один участник. Новая группа после
 * сохранения открывается лентой; изменённая — возвращает туда, откуда пришли.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupEditScreen(
    vm: DialerViewModel,
    /** null — новая группа. */
    groupId: String?,
    /**
     * Новая группа из карточек журнала, контактов или SMS («В группу SMS» → «Новая группа»,
     * 2.10.5): этот номер уже среди участников. null — пустой список.
     */
    initialMember: String? = null,
    onBack: () -> Unit,
    /** Сохранено: id группы и новая ли она. */
    onSaved: (id: String, created: Boolean) -> Unit
) {
    val groups by vm.smsGroups.collectAsStateWithLifecycle()
    val existing = remember(groups, groupId) { groupId?.let { id -> groups.firstOrNull { it.id == id } } }
    val dialer by vm.state.collectAsStateWithLifecycle()
    val byNumber = remember(dialer.contacts) { contactIndex(dialer.contacts) }

    // Черновик правки переживает поворот; начальное — из группы, когда она прочитана
    var seeded by rememberSaveable { mutableStateOf(groupId == null) }
    var name by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableIntStateOf(0) }
    var icon by rememberSaveable { mutableIntStateOf(0) }
    var members by rememberSaveable {
        mutableStateOf(if (groupId == null) listOfNotNull(initialMember?.takeIf { it.isNotBlank() }?.let(::smsPinKey)) else listOf())
    }
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(existing) {
        val group = existing ?: return@LaunchedEffect
        if (seeded) return@LaunchedEffect
        seeded = true
        name = group.name
        color = group.color
        icon = group.icon
        members = group.members
    }

    // Недавние переписки — адреса от новых к старым (таблица нитей, без окна сообщений)
    val context = LocalContext.current.applicationContext
    val recentState = produceState(initialValue = emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            suspendRunCatching { MessageStore.threadSummaries(context).sortedByDescending { it.date }.map { it.address } }
                .getOrDefault(emptyList())
        }
    }
    val recent by recentState
    // Как адрес записан в переписке: «Bank», а не ключ «bank»
    val addressOf = remember(recent) { recent.associateBy { smsPinKey(it) } }
    val titleOf: (String) -> String = remember(byNumber, addressOf) {
        { key ->
            val address = addressOf[key] ?: key
            contactIn(byNumber, address)?.displayName ?: PhoneFormatter.format(address)
        }
    }
    // Кто уже в другой группе — пометкой у кандидата: добавят сюда — уйдёт оттуда
    val otherGroup = remember(groups, groupId) {
        SmsGroups.index(groups.filterNot { it.id == groupId })
    }
    val chosen = remember(members) { members.toSet() }
    /*
     * Кандидаты: без запроса — недавние переписки (в том числе буквенные отправители:
     * группа «Банки» — законный случай), с запросом — набранный номер, недавние переписки
     * по названию или цифрам и контакты по имени или номеру (NewMessage.suggestions).
     * Уже выбранные не повторяются.
     */
    val candidates = remember(query, recent, dialer.contacts, chosen) {
        val q = query.trim()
        val list = if (q.isEmpty()) {
            recent.map { it to null }
        } else {
            val typed = NewMessage.typedNumber(q)?.let { listOf(it to null) }.orEmpty()
            /*
             * Недавние переписки по запросу (2.11.13, переписка владельца с пользователем:
             * «службы доставки не находятся поиском при добавлении в группу»): буквенные
             * отправители — по названию («Bank», «OZON»), номера не из книги — по цифрам.
             * Было: с запросом искались только контакты, буквенного отправителя было не найти.
             */
            val digits = q.filter(Char::isDigit)
            val fromRecent = recent.filter { address ->
                if (address.any(Char::isLetter)) address.contains(q, ignoreCase = true)
                else digits.length >= 3 && address.filter(Char::isDigit).contains(digits)
            }.map { it to null }
            typed + fromRecent + NewMessage.suggestions(q, dialer.contacts).map { it.number to it.label.takeIf { l -> l.isNotBlank() } }
        }
        list.distinctBy { (address, _) -> smsPinKey(address) }
            .filter { (address, _) -> smsPinKey(address) !in chosen }
            .take(CANDIDATES)
    }

    // Пустой группы не бывает (SmsGroups): без участника и названия сохранять нечего
    val canSave = name.isNotBlank() && members.isNotEmpty()
    val save = {
        val now = System.currentTimeMillis()
        // Закрепление, скрытие и дата создания — как были: редактор их не меняет
        val group = SmsGroup(
            id = existing?.id ?: SmsGroups.newId(now, groups),
            name = name.trim(),
            members = members,
            color = color,
            icon = icon,
            pinned = existing?.pinned ?: false,
            hidden = existing?.hidden ?: false,
            created = existing?.created ?: now
        )
        vm.saveSmsGroup(group)
        onSaved(group.id, existing == null)
    }

    ScreenScaffold(
        title = stringResource(if (groupId == null) R.string.sms_group_new else R.string.sms_group_edit),
        onBack = onBack,
        pinnedTopBar = true,
        actions = {
            DialogTextButton(stringResource(R.string.action_save), onClick = save, enabled = canSave)
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            item(key = "head") {
                Spacer(Modifier.height(Space.m))
                OgnelissCard { Row(
                    Modifier.fillMaxWidth().padding(horizontal = FlowUi.screenPadding, vertical = Space.m),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GroupAvatar(color, icon, size = PREVIEW_AVATAR)
                    Spacer(Modifier.width(Space.l))
                    OgnelissTextField(
                        value = name,
                        onValueChange = { name = it.take(SmsGroups.NAME_MAX) },
                        label = stringResource(R.string.sms_group_name),
                        keyboardOptions = SentenceKeyboard,
                        modifier = Modifier.weight(1f)
                    )
                } }
            }
            // Сначала люди, потом вид (2.11.14): без участника группу не сохранить, а они
            // стояли под двумя десятками кружков — «Сохранить» серая, и почему — не видно
            // Участники — в порядке добавления; крестик — убрать из группы (сообщения не трогаются)
            item(key = "members_header") { SectionBand(stringResource(R.string.sms_group_members)) }
            itemsIndexed(members, key = { _, it -> "m:$it" }) { index, key ->
                val address = addressOf[key] ?: key
                val contact = contactIn(byNumber, address)
                GroupedRow(GroupPosition.of(index, members.size)) { MemberRow(
                    title = titleOf(key),
                    subtitle = if (contact != null) PhoneFormatter.format(address) else null,
                    photoUri = contact?.photoUri,
                    initials = contact?.displayName,
                    trailing = {
                        IconButton(onClick = { members = members - key }) {
                            Icon(OgnelissIcons.Close, contentDescription = stringResource(R.string.a11y_remove_item, titleOf(key)))
                        }
                    }
                ) }
            }
            item(key = "search") {
                OgnelissTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = stringResource(R.string.sms_group_add_hint),
                    leadingIcon = { Icon(OgnelissIcons.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = FlowUi.screenPadding, vertical = Space.s)
                )
            }
            itemsIndexed(candidates, key = { _, (address, _) -> "c:" + smsPinKey(address) }) { index, (address, label) ->
                val key = smsPinKey(address)
                val contact = contactIn(byNumber, address)
                val elsewhere = otherGroup[key]?.name
                GroupedRow(GroupPosition.of(index, candidates.size)) { MemberRow(
                    title = contact?.displayName ?: PhoneFormatter.format(address),
                    subtitle = listOfNotNull(
                        if (contact != null) PhoneFormatter.format(address) else null,
                        label,
                        elsewhere?.let { stringResource(R.string.sms_group_member_elsewhere, it) }
                    ).joinToString(" · ").ifEmpty { null },
                    photoUri = contact?.photoUri,
                    initials = contact?.displayName,
                    modifier = Modifier.clickable {
                        members = members + key
                        query = ""
                    },
                    trailing = { Icon(OgnelissIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                ) }
            }
            /*
             * Цвет — двенадцать тонов портретов (AvatarPalette): группа в списке выглядит
             * как портрет человека, а не чужеродной плашкой. Выбранный — галочкой и кольцом.
             */
            item(key = "color_header") { SectionBand(stringResource(R.string.sms_group_color)) }
            item(key = "colors") {
                val scheme = MaterialTheme.colorScheme
                val dark = scheme.surface.luminance() < 0.5f
                val outlined = OgnelissTheme.surfaces.outlined
                OgnelissCard { FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = FlowUi.screenPadding, vertical = Space.s),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    repeat(AvatarPalette.count) { i ->
                        val fill = remember(i, dark, outlined, scheme.surface) {
                            AvatarPalette.colorsOf(AvatarPalette.toneAt(i), dark, outlined, scheme.surface).first
                        }
                        val on = i == color
                        val spoken = stringResource(R.string.a11y_group_color, i + 1)
                        Box(
                            Modifier
                                .size(SWATCH)
                                .clip(CircleShape)
                                .background(fill)
                                .border(if (on) 3.dp else 0.dp, if (on) scheme.primary else fill, CircleShape)
                                .semantics { selected = on; contentDescription = spoken }
                                .clickable(role = Role.RadioButton) { color = i },
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) Icon(OgnelissIcons.Check, contentDescription = null, tint = scheme.primary)
                        }
                    }
                } }
            }
            // Значок — из SmsGroupIcons (номер хранится в настройке, порядок не меняется)
            item(key = "icon_header") { SectionBand(stringResource(R.string.sms_group_icon)) }
            item(key = "icons") {
                OgnelissCard { FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = FlowUi.screenPadding, vertical = Space.s),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                    verticalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    repeat(SmsGroupIcons.COUNT) { i ->
                        val on = i == icon
                        val spoken = stringResource(R.string.a11y_group_icon, i + 1)
                        Box(
                            Modifier
                                .size(SWATCH)
                                .clip(CircleShape)
                                .semantics { selected = on; contentDescription = spoken }
                                .clickable(role = Role.RadioButton) { icon = i },
                            contentAlignment = Alignment.Center
                        ) {
                            // Выбранный — в цвете группы, прочие — значком на странице
                            if (on) GroupAvatar(color, i, size = SWATCH, stacked = false)
                            else Icon(SmsGroupIcons.of(i), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } }
            }
            // Удалить — красной строкой внизу, с «Отменить» в общем поле (ArchivePart)
            if (existing != null) item(key = "delete") {
                Spacer(Modifier.height(Space.l))
                OgnelissCard {
                    SettingsActionRow(
                        title = stringResource(R.string.sms_group_delete),
                        summary = null,
                        dangerous = true,
                        icon = OgnelissIcons.Delete,
                        onClick = {
                            vm.deleteSmsGroup(existing.id)
                            onBack()
                        }
                    )
                }
            }
            item(key = "bottom") { Spacer(Modifier.padding(bottom = Space.xl)) }
        }
    }
}

/** Строка участника или кандидата: портрет, имя, номер и пометки, действие справа. */
@Composable
private fun MemberRow(
    title: String,
    subtitle: String?,
    photoUri: String?,
    initials: String?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .padding(horizontal = FlowUi.screenPadding, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowAvatar(photoUri, size = MEMBER_AVATAR, name = initials)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing()
    }
}

/** Значок группы над названием — крупно: видно, что выбрано. */
private val PREVIEW_AVATAR = 64.dp
/** Круг цвета и значка — цель касания 48 dp. */
private val SWATCH = 48.dp
private val MEMBER_AVATAR = 40.dp
/** Кандидатов под полем: дальше уточняют поиском. */
private const val CANDIDATES = 30
