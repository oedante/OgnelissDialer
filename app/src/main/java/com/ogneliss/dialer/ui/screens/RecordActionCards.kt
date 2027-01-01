package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.ui.theme.listName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.ExternalApps
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.ContactMessengers
import com.ogneliss.dialer.data.NumberMessengers
import com.ogneliss.dialer.data.NumberNote
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.ActionCardsOverlay
import com.ogneliss.dialer.ui.components.CardAction
import com.ogneliss.dialer.ui.components.CardActionSection
import com.ogneliss.dialer.ui.components.DeleteContactDialog
import com.ogneliss.dialer.ui.components.ReminderDialog
import com.ogneliss.dialer.ui.components.ReminderTimeDialog
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.rememberActionHaptics
import com.ogneliss.dialer.ui.components.rememberNumberInfoLabels
import com.ogneliss.dialer.ui.components.swipe.RevealActionFactory
import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.ui.theme.NoteTeal
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.util.NumberDisplay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Откуда открыты карточки: от этого зависят быстрые действия. */
/**
 * Откуда открыты карточки: журнал, контакты или раздел SMS (2.0.2).
 * В SMS — набор как в журнале, но «Удалить» удаляет переписку.
 */
enum class CardsOrigin { LOG, CONTACTS, MESSAGES }

/**
 * ДЕЙСТВИЯ С ЗАПИСЬЮ ПО ДОЛГОМУ НАЖАТИЮ — КАРТОЧКАМИ (1.5.7).
 *
 * Было (1.2.1–1.5.6): шторка снизу — шапка, четыре круглые кнопки
 * и пятнадцать строк меню. Стало — как в Ogneliss Mail (просьба автора,
 * 22.10): запись поднимается карточкой над размытым списком, под ней —
 * быстрые действия, «Ещё» раскрывает остальные разделами. Оболочка —
 * ActionCardsOverlay; здесь — что именно показать для записи журнала
 * и для контакта.
 *
 * ── Все номера контакта ────────────────────────────────────────────────────
 * Отзыв valmikk (4PDA, 21.10): «в контекстное меню в журнале при долгом
 * тапе на контакт добавить карточку контакта (при наличии двух номеров)».
 * Позвонить на домашний из записи о звонке с мобильного можно, не открывая
 * карточку. С 2.10.4 номера — не в карточке «кто», а своей карточкой под ней
 * (NumbersActionsCard): один вид при любом числе номеров и карт. Нажатие
 * на карточку «кто» открывает полную карточку абонента.
 *
 * ── Быстрые действия ───────────────────────────────────────────────────────
 * Журнал и SMS: напомнить, блок. Контакты: избранное, напомнить — блок для
 * человека из книги нужен реже, он в разделе «Номер». «Позвонить» и «SMS»
 * с 2.10.4 — строки карточки номеров.
 *
 * ── Подтверждения ──────────────────────────────────────────────────────────
 * Удаление контакта открывает окно поверх карточек (CardAction.keepOpen):
 * закрыл окно — карточки на месте, можно выбрать другое. Удаление
 * из журнала — без вопроса, но с «Отменить» (deleteGroupsWithUndo).
 *
 * 2.1.0 (правило автора 07.11.2026 «не объяснять — выполнить»): окон
 * «Заблокирован маской» и «Закреплённых уже пять» больше нет. Номер под
 * маской разблокируется сразу (в белый список, с «Отменить»); при полном
 * списке «Закрепить» открывает экран «Закреплённые» — там видно, кого
 * открепить.
 */
@Composable
fun RecordActionCards(
    group: CallLogGroup,
    vm: DialerViewModel,
    /** Место нажатия — TouchAnchor.screenY. */
    anchorY: Float?,
    origin: CardsOrigin,
    onOpenCard: () -> Unit,
    /*
     * Переход в чёрный список — туда вело окно блокировки по маске.
     * С 2.1.0 окна нет (разбор у block ниже); параметр остаётся, пока его
     * передают экраны разделов (SMS — MessagesScreen).
     */
    @Suppress("UNUSED_PARAMETER") onOpenBlockLists: () -> Unit,
    // Экран «Закреплённые» — при полном списке закреплённых (2.1.0)
    onOpenPinned: () -> Unit = {},
    /** Раздел SMS: «Удалить переписку» (подтверждение — на экране списка). */
    onDeleteThread: (() -> Unit)? = null,
    /**
     * Раздел SMS (2.1.0): закрепление переписки — своё, отдельно от журнала.
     * null — «Закрепить» закрепляет номер в журнале, как раньше.
     */
    smsPinned: Boolean = false,
    onToggleSmsPin: (() -> Unit)? = null,
    /** Раздел SMS (2.11.13): «Без уведомлений» для этой переписки (SmsSettings.isMuted). */
    smsMuted: Boolean = false,
    onToggleSmsMute: (() -> Unit)? = null,
    /**
     * «В группу SMS» → «Новая группа» (2.10.5): редактор с этим номером среди участников.
     * null — в шторке только имеющиеся группы.
     */
    onNewSmsGroup: ((address: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val state by vm.state.collectAsStateWithLifecycle()
    // Правила нужны, чтобы кнопка знала, блокировать ей или разблокировать
    val rules by vm.rules.collectAsStateWithLifecycle()
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    // Отклик на необратимое: блокировка, снятие, удаление
    val haptics = rememberActionHaptics()

    // id контакта, удаление которого подтверждается (1.3.4)
    var deleteContactId by remember { mutableStateOf<Long?>(null) }
    /*
     * Напоминание и заметка — окнами поверх карточек, а не через общие
     * запросы ViewModel: те показывает экран журнала, и из контактов окно
     * открылось бы только по возвращении в журнал (а на планшете, где
     * рядом открыта карточка абонента, — дважды).
     */
    var reminderOpen by remember { mutableStateOf(false) }
    var reminderAt by remember { mutableStateOf<Long?>(null) }
    var noteOpen by remember { mutableStateOf(false) }
    var groupSheetOpen by remember { mutableStateOf(false) }

    // Контакт записи: по id, иначе первый по алфавиту с этим номером —
    // тот же порядок, что у имени и фото в карточке абонента
    val contact = remember(state.contacts, group.contactId, group.e164) {
        state.contacts.firstOrNull { it.id == group.contactId }
            ?: state.contacts
                .filter { c -> c.numbers.any { it.e164 == group.e164 } }
                .minByOrNull { it.displayName.lowercase() }
    }
    val pinned = vm.isPinned(group.e164, group.contactId)
    val mark = state.spamMarks[group.e164]
    val exactRule = rules.firstOrNull { it.isBlock && it.pattern == group.e164 }
    // В белом списке — маска на номер не действует (белый список сильнее)
    val allowed = rules.any { it.isAllow && RulePattern.matches(it.pattern, group.e164) }
    val maskRule = if (allowed) null else rules.firstOrNull {
        it.isBlock && it.isMask && RulePattern.matches(it.pattern, group.e164)
    }

    // Мессенджеры: те, что есть у контакта в книге, и — при настройке
    // «Мессенджеры для любого номера» — установленные (как «Написать»
    // в карточке абонента). 2.11.8: из книги — по кнопке на каждый номер,
    // если мессенджер у контакта на нескольких (NumberMessengers.choices)
    val messengers by produceState(
        RecordMessengers(), contact?.id, group.number, settings[SwitchSetting.MESSENGERS_ANY_NUMBER]
    ) {
        value = withContext(Dispatchers.IO) {
            val links = contact?.id
                ?.let { id -> ContactMessengers.linksFor(appContext, id) }
                .orEmpty()
            val inBook = links.mapTo(HashSet()) { it.kind }
            val installed = if (settings[SwitchSetting.MESSENGERS_ANY_NUMBER]) {
                ExternalApps.installedMessengers(appContext).filter { it !in inBook }
            } else {
                emptyList()
            }
            RecordMessengers(NumberMessengers.choices(links, group.number), installed)
        }
    }

    // ── Окно подтверждения — поверх карточек ────────────────────────────────
    deleteContactId?.let { id ->
        DeleteContactDialog(
            pinned = vm.isContactPinned(id),
            onConfirm = {
                haptics()
                vm.deleteContact(id)
                deleteContactId = null
                onDismiss()
            },
            onDismiss = { deleteContactId = null }
        )
    }

    if (reminderOpen) {
        ReminderDialog(
            displayName = group.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(group.number),
            onPick = { at ->
                vm.remindAt(group.number, group.displayName, at)
                reminderOpen = false
                onDismiss()
            },
            onCustom = { at ->
                reminderOpen = false
                reminderAt = at
            },
            onDismiss = { reminderOpen = false }
        )
    }
    reminderAt?.let { at ->
        ReminderTimeDialog(
            displayName = group.displayName?.takeIf { it.isNotBlank() }
                ?: PhoneFormatter.format(group.number),
            initialMillis = at,
            onSave = { chosen ->
                vm.scheduleReminderAt(group.number, group.displayName, chosen)
                reminderAt = null
                onDismiss()
            },
            onDismiss = { reminderAt = null }
        )
    }
    if (noteOpen) {
        val existing = state.notes[group.e164]
        NoteEditorDialog(
            displayName = group.displayName ?: PhoneFormatter.format(group.number),
            initialNote = existing?.note.orEmpty(),
            initialTags = existing?.tags?.toSet().orEmpty(),
            onSave = { text, tags ->
                vm.saveNote(group.e164, text, tags.toList())
                noteOpen = false
                onDismiss()
            },
            onDismiss = { noteOpen = false }
        )
    }

    // Номера контакта — для «Все номера» в карточке номеров и для «В группу SMS»
    val bookNumbers = remember(contact) {
        contact?.numbers?.distinctBy { com.ogneliss.dialer.util.DialTarget.key(it.value) }.orEmpty()
    }
    if (groupSheetOpen) {
        val smsGroups by vm.smsGroups.collectAsStateWithLifecycle()
        com.ogneliss.dialer.ui.conversation.AddToGroupSheet(
            title = stringResource(R.string.sms_group_add_to),
            numbers = if (bookNumbers.size >= 2) {
                bookNumbers.map { it.value to it.label.takeIf { l -> l.isNotBlank() } }
            } else listOf(group.number to null),
            // Номер записи — в том виде, как он в книге: иначе выбор не отметится
            initial = bookNumbers.firstOrNull { it.e164 == group.e164 }?.value ?: group.number,
            smsGroups = smsGroups,
            // Выбрали группу или «Новую» — карточки гаснут; закрыли шторку — карточки на месте
            onAdd = { g, address ->
                vm.saveSmsGroup(g.copy(members = g.members + com.ogneliss.dialer.sms.smsPinKey(address)))
                onDismiss()
            },
            onCreate = onNewSmsGroup?.let { create -> { address -> onDismiss(); create(address) } },
            onDismiss = { groupSheetOpen = false }
        )
    }
    // Группы SMS живут в разделе SMS — пока приложение не SMS по умолчанию, их нет и там
    val isDefaultSms = remember { com.ogneliss.dialer.sms.SmsRole.isDefault(appContext) }

    // ── Действия ───────────────────────────────────────────────────────────
    val scheme = MaterialTheme.colorScheme
    val remind = CardAction(
        OgnelissIcons.Alarm, stringResource(R.string.action_remind_short),
        onClick = { reminderOpen = true },
        keepOpen = true
    )
    /*
     * Блок — с тремя состояниями, как в карточке: заблокирован точным
     * правилом — снять; попадает под маску — в белый список (маску отсюда
     * не снять: разблокировался бы весь диапазон); не заблокирован —
     * блокировать. 2.1.0: было — окно с объяснением маски и переходом
     * в список; стало — сразу, с «Отменить» (vm.allowNumber, vm.blockNumber).
     */
    val unblock = exactRule != null || maskRule != null
    val block = CardAction(
        OgnelissIcons.Block,
        stringResource(if (unblock) R.string.action_unblock else R.string.action_block),
        onClick = {
            haptics()
            when {
                exactRule != null -> vm.removeRule(group.e164)
                maskRule != null -> vm.allowNumber(group.e164)
                else -> vm.blockNumber(group.e164)
            }
        },
        tint = if (unblock) scheme.primary else scheme.danger
    )
    val favourite = contact?.let { c ->
        CardAction(
            if (c.starred) OgnelissIcons.Star else OgnelissIcons.StarBorder,
            stringResource(if (c.starred) R.string.cards_unfavourite else R.string.action_favourite),
            onClick = { vm.toggleStar(c) },
            tint = if (c.starred) scheme.primary else null
        )
    }

    /*
     * НОМЕР СКРЫТ (2.6.0, NumberPresentation): звонить, писать, отмечать,
     * заносить в книгу, копировать нечего. Остаются карточка, удаление
     * из журнала и блокировка — всех скрытых номеров сразу (настройка
     * «Блокировать скрытые номера»): заблокировать один скрытый нельзя.
     */
    val hiddenNumber = group.presentation.hidden
    val blockHidden = CardAction(
        OgnelissIcons.Block,
        stringResource(if (settings[SwitchSetting.BLOCK_HIDDEN]) R.string.card_unblock_hidden else R.string.card_block_hidden),
        onClick = { haptics(); vm.setSwitch("block_hidden", !settings[SwitchSetting.BLOCK_HIDDEN]) },
        tint = if (settings[SwitchSetting.BLOCK_HIDDEN]) scheme.primary else scheme.danger
    )

    /*
     * НОМЕРА И КАРТЫ — ОДНОЙ КАРТОЧКОЙ (2.10.4, автор: «разный вид панелей в зависимости
     * от количества номеров. Нужно привести к одному виду»). Под карточкой «кто» —
     * NumbersActionsCard при любом числе номеров и карт: строка звонит, конверт пишет.
     * «Позвонить» и «SMS» в ряду поэтому нет нигде. Разбор — у NumbersActionsCard.
     */
    val outgoingSims = remember(state.sims, settings.outgoingSim) {
        com.ogneliss.dialer.data.SimCallPlan.outgoing(state.sims, settings.outgoingSim.slot)
    }
    // Все номера контакта — как было в карточке «кто» (отзыв valmikk); один — номер записи
    val cardNumbers = remember(bookNumbers, group.number, group.e164, state.numberInfo) {
        if (bookNumbers.size >= 2) {
            bookNumbers.map { n ->
                com.ogneliss.dialer.ui.components.CardNumber(
                    value = n.value,
                    label = n.label.takeIf { it.isNotBlank() },
                    operator = state.numberInfo[n.e164]?.operatorHint,
                    current = n.e164 == group.e164
                )
            }
        } else {
            listOf(
                com.ogneliss.dialer.ui.components.CardNumber(
                    value = group.number,
                    label = bookNumbers.firstOrNull { it.e164 == group.e164 }?.label?.takeIf { it.isNotBlank() },
                    operator = state.numberInfo[group.e164]?.operatorHint,
                    current = true
                )
            )
        }
    }
    // Номер подписывается, если он не заголовок карточки «кто» (номер из книги или их несколько)
    val showNumbers = cardNumbers.size > 1 || (contact?.displayName ?: group.displayName) != null
    val quick = when {
        hiddenNumber -> listOf(blockHidden)
        origin == CardsOrigin.CONTACTS -> listOfNotNull(favourite, remind)
        else -> listOf(remind, block)
    }

    // ── Разделы «Ещё» ─────────────────────────────────────────────────────
    val write = buildList {
        MESSENGER_ORDER.forEach { kind ->
            val visual = RevealActionFactory.iconOf(kind)
            val label = stringResource(SettingsCommands.swipeActionLabelRes(kind))
            val ofKind = messengers.choices.filter { it.link.kind == kind }
            /*
             * ПО КНОПКЕ НА НОМЕР (2.11.8, 4PDA: «у человека несколько номеров, на каждом
             * WhatsApp — по какому откроется?»). Мессенджер на одном номере — одна кнопка,
             * как раньше; на нескольких — по кнопке с последними цифрами номера, номер
             * записи первым. Чат открывается строкой книги этого номера; не открылся —
             * обычным путём (handleSwipe: номер записи, иначе по номеру).
             */
            ofKind.forEach { choice ->
                add(
                    CardAction(
                        visual?.first ?: OgnelissIcons.Chat,
                        if (choice.showNumber) label + "\n" + NumberDisplay.shortLabel(choice.link.e164.orEmpty())
                        else label,
                        onClick = {
                            if (!ContactMessengers.open(appContext, choice.link)) vm.handleSwipe(kind, group)
                        },
                        tint = visual?.second
                    )
                )
            }
            // Нет в книге, но установлен (настройка «Мессенджеры для любого номера») — по номеру записи
            if (ofKind.isEmpty() && kind in messengers.byNumber) {
                add(
                    CardAction(
                        visual?.first ?: OgnelissIcons.Chat,
                        label,
                        onClick = { vm.handleSwipe(kind, group) },
                        tint = visual?.second
                    )
                )
            }
        }
        contact?.emails?.firstOrNull()?.let { address ->
            add(
                CardAction(
                    OgnelissIcons.Email, stringResource(R.string.cards_email),
                    onClick = { vm.openEmail(address) }
                )
            )
        }
    }

    val contactSection = buildList {
        add(
            CardAction(
                OgnelissIcons.Person, stringResource(R.string.cards_open),
                onClick = onOpenCard
            )
        )
        if (contact == null) {
            add(
                CardAction(
                    OgnelissIcons.PersonAdd, stringResource(R.string.action_add_contact),
                    onClick = { vm.createContact(group.number, group.displayName) }
                )
            )
            add(
                CardAction(
                    OgnelissIcons.Contacts, stringResource(R.string.cards_add_to_existing),
                    onClick = { vm.addNumberToExistingContact(group.number) }
                )
            )
        } else {
            add(
                CardAction(
                    OgnelissIcons.Edit, stringResource(R.string.action_edit),
                    onClick = { vm.editContact(contact.id) }
                )
            )
        }
        if (onToggleSmsPin != null) add(
            CardAction(
                OgnelissIcons.PushPin,
                stringResource(if (smsPinned) R.string.action_unpin else R.string.action_pin),
                onClick = onToggleSmsPin,
                tint = if (smsPinned) scheme.primary else null
            )
        ) else add(
            CardAction(
                OgnelissIcons.PushPin,
                stringResource(if (pinned) R.string.action_unpin else R.string.action_pin),
                onClick = {
                    when {
                        pinned -> vm.unpinNumber(group.e164, group.contactId)
                        vm.pinNumber(group.e164, group.contactId) -> Unit
                        // Список полон (2.1.0): было окно «Закреплённых уже N» —
                        // стало: экран «Закреплённые», там видно, кого открепить
                        else -> onOpenPinned()
                    }
                    onDismiss()
                },
                tint = if (pinned) scheme.primary else null,
                // Карточки закрывает само действие: при полном списке —
                // уже после перехода на экран «Закреплённые»
                keepOpen = true
            )
        )
        add(
            CardAction(
                OgnelissIcons.StickyNote2, stringResource(R.string.cards_note),
                onClick = { noteOpen = true },
                keepOpen = true
            )
        )
        if (onToggleSmsMute != null) add(
            CardAction(
                if (smsMuted) OgnelissIcons.Notifications else OgnelissIcons.NotificationsOff,
                stringResource(if (smsMuted) R.string.sms_unmute_thread else R.string.sms_mute_thread),
                onClick = { haptics(); onToggleSmsMute() },
                tint = if (smsMuted) scheme.primary else null
            )
        )
        /*
         * «В группу SMS» (2.10.5, просьба пользователей: добавлять в группу прямо
         * из журнала и контактов): шторка групп поверх карточек (AddToGroupSheet).
         * Пока приложение не SMS по умолчанию (групп нет и в разделе SMS) и без номера —
         * действия нет.
         */
        if (isDefaultSms && group.number.isNotBlank()) add(
            CardAction(
                OgnelissIcons.Groups, stringResource(R.string.sms_group_add_to),
                onClick = { groupSheetOpen = true },
                keepOpen = true
            )
        )
        if (origin != CardsOrigin.CONTACTS && favourite != null) add(favourite)
    }

    val numberSection = buildList {
        add(
            CardAction(
                OgnelissIcons.ContentCopy, stringResource(R.string.action_copy),
                // Отклик — вибрацией, без сообщения (2.1.0, разбор у copyNumber)
                onClick = { haptics(); vm.copyNumber(group.number) }
            )
        )
        add(
            CardAction(
                OgnelissIcons.Share, stringResource(R.string.action_share),
                onClick = { vm.handleSwipe(SwipeAction.SHARE_NUMBER, group) }
            )
        )
        // Отметка «спам»: ставит, если нет; снимает любую, если есть.
        // «Мошенники» — в карточке, где видны обе отметки
        add(
            CardAction(
                OgnelissIcons.Report,
                stringResource(if (mark == null) R.string.cards_spam else R.string.cards_not_spam),
                onClick = {
                    haptics()
                    vm.setSpamMark(group.e164, if (mark == null) SpamMarkType.SPAM else null)
                },
                tint = if (mark == null) scheme.danger else scheme.primary
            )
        )
        if (origin == CardsOrigin.CONTACTS) add(block)
    }

    val deleteSection = buildList {
        if (origin == CardsOrigin.MESSAGES && onDeleteThread != null) {
            add(
                CardAction(
                    OgnelissIcons.Delete, stringResource(R.string.messages_delete_thread_action),
                    onClick = { haptics(); onDeleteThread() },
                    tint = scheme.danger, danger = true
                )
            )
        }
        if (origin == CardsOrigin.LOG) {
            add(
                CardAction(
                    OgnelissIcons.Delete, stringResource(R.string.action_delete_from_log),
                    onClick = { haptics(); vm.deleteGroupsWithUndo(listOf(group)) },
                    tint = scheme.danger, danger = true
                )
            )
        }
        contact?.let { c ->
            add(
                CardAction(
                    OgnelissIcons.PersonOff, stringResource(R.string.action_delete_contact),
                    onClick = { deleteContactId = c.id },
                    tint = scheme.danger, danger = true, keepOpen = true
                )
            )
        }
    }

    val sections = if (hiddenNumber) listOfNotNull(
        CardActionSection(stringResource(R.string.cards_section_contact), contactSection.take(1)),
        deleteSection.takeIf { it.isNotEmpty() }
            ?.let { CardActionSection(stringResource(R.string.cards_section_delete), it) }
    ) else listOfNotNull(
        write.takeIf { it.isNotEmpty() }
            ?.let { CardActionSection(stringResource(R.string.cards_section_write), it) },
        CardActionSection(stringResource(R.string.cards_section_contact), contactSection),
        CardActionSection(stringResource(R.string.cards_section_number), numberSection),
        deleteSection.takeIf { it.isNotEmpty() }
            ?.let { CardActionSection(stringResource(R.string.cards_section_delete), it) }
    )

    val infoLabels = rememberNumberInfoLabels()
    ActionCardsOverlay(
        anchorY = anchorY,
        onDismiss = onDismiss,
        quick = quick,
        sections = sections,
        onPreviewClick = onOpenCard,
        previewDescription = stringResource(R.string.a11y_cards_open),
        simCard = if (hiddenNumber) null else { close ->
            com.ogneliss.dialer.ui.components.NumbersActionsCard(
                numbers = cardNumbers,
                showNumbers = showNumbers,
                sims = outgoingSims,
                canSms = com.ogneliss.dialer.util.LocalCallAvailability.current.canSms,
                onCall = { number, sim ->
                    if (sim != null) vm.call(number, sim.slotIndex) else vm.call(number)
                    close()
                },
                onSms = { number, sim ->
                    if (sim != null) vm.openSmsFromSim(number, sim) else vm.openSms(number)
                    close()
                },
                // Выбор SIM открывается своими карточками — эти гаснут (1.8.0)
                onChooseSim = if (state.sims.size > 1) {
                    { number, action ->
                        vm.chooseSim(number, action, group.displayName)
                        close()
                    }
                } else null
            )
        }
    ) {
        RecordPreview(
            group = group,
            contact = contact,
            note = state.notes[group.e164],
            infoLine = infoLabels.infoSummary(state.numberInfo[group.e164]),
            showCallInfo = origin == CardsOrigin.LOG && group.lastDate > 0
        )
    }
}

/**
 * КАРТОЧКА ЗАПИСИ: КТО ЭТО.
 *
 * Портрет, имя, последний звонок, оператор и регион, заметка. Номера с 2.10.4 — не здесь,
 * а карточкой ниже (NumbersActionsCard): у одного и нескольких номеров один вид.
 */
@Composable
private fun ColumnScope.RecordPreview(
    group: CallLogGroup,
    contact: Contact?,
    note: NumberNote?,
    infoLine: String?,
    showCallInfo: Boolean
) {
    val scheme = MaterialTheme.colorScheme
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
        ?: java.util.Locale.getDefault()
    val previewContext = androidx.compose.ui.platform.LocalContext.current
    // Номер скрыт (2.6.0) — подпись вместо пустоты
    val formatted = remember(group.number, group.presentation) {
        if (group.presentation.hidden) com.ogneliss.dialer.ui.components.hiddenNumberLabel(previewContext, group.presentation)
        else PhoneFormatter.format(group.number)
    }
    val title = contact?.displayName ?: group.displayName ?: formatted

    Row(verticalAlignment = Alignment.CenterVertically) {
        RowAvatar(contact?.photoUri ?: group.photoUri, size = PREVIEW_AVATAR, name = contact?.displayName)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                // Как имя в журнале и контактах (2.0.0: было titleMedium, 17 sp)
                style = MaterialTheme.typography.listName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Номер под именем — с 2.10.4 в карточке номеров (NumbersActionsCard)
            if (showCallInfo) {
                val missed = group.lastType == CallType.MISSED
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        previewTypeIcon(group.lastType),
                        contentDescription = null,
                        // 2.7.0: цвет по типу — callArrowTint (настройка «Цветные стрелки вызовов»)
                        tint = com.ogneliss.dialer.ui.theme.callArrowTint(group.lastType, scheme.onSurfaceVariant),
                        modifier = Modifier.size(PREVIEW_META_ICON)
                    )
                    Spacer(Modifier.width(Space.xs))
                    Text(
                        relativeDateLabel(group.lastDate, locale),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (missed) scheme.error else scheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            infoLine?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    note?.note?.takeIf { it.isNotBlank() }?.let { text ->
        Spacer(Modifier.height(Space.m))
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                OgnelissIcons.StickyNote2,
                contentDescription = null,
                tint = NoteTeal,
                modifier = Modifier.size(PREVIEW_META_ICON + Space.xxs)
            )
            Spacer(Modifier.width(Space.s))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun previewTypeIcon(type: CallType) = when (type) {
    CallType.OUTGOING -> OgnelissIcons.CallMade
    CallType.MISSED -> OgnelissIcons.CallMissed
    // «Отклонён» — трубкой «положить», а не ⊘: ⊘ — только у заблокированных, иначе
    // человек решит, что номер в чёрном списке (2.9.29, этап 7, обзор окон А9)
    CallType.REJECTED -> OgnelissIcons.CallEnd
    CallType.BLOCKED -> OgnelissIcons.Block
    else -> OgnelissIcons.CallReceived
}

/** Мессенджеры записи: кнопки из книги и установленные — по номеру (2.11.8). */
@androidx.compose.runtime.Immutable
private data class RecordMessengers(
    val choices: List<NumberMessengers.Choice> = emptyList(),
    val byNumber: List<SwipeAction> = emptyList()
)

/** Порядок мессенджеров — как в «Написать» карточки абонента. */
private val MESSENGER_ORDER = listOf(
    SwipeAction.TELEGRAM, SwipeAction.WHATSAPP, SwipeAction.VIBER
)
private val PREVIEW_AVATAR = 52.dp
private val PREVIEW_META_ICON = 16.dp
