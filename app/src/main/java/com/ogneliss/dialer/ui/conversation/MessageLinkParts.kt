package com.ogneliss.dialer.ui.conversation

import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.ui.theme.Dimens
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.sms.SmsClipboard
import com.ogneliss.dialer.sms.VCard
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.SheetTitle
import com.ogneliss.dialer.ui.components.sheetContainerColor
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.PhoneFormatter

/*
 * НОМЕРА И ВИЗИТКИ ИЗ SMS (2.11.2).
 *
 * Письмо пользователя: «присланные телефонные номера подсвечены, но неактивны: чтобы по ним
 * позвонить — надо их набирать вручную. Карточки контактов, присланные в виде SMS, тоже
 * не сохраняются».
 *
 * ── Номер ──────────────────────────────────────────────────────────────────
 * Было (2.5.0): касание номера отправляло ACTION_DIAL своему же приложению. Номер вставал
 * в набор под открытой перепиской — на экране не менялось ничего. Теперь касание номера —
 * шторка: «Позвонить», «Написать», для номера не из книги — «Создать контакт» и «Добавить
 * номер к контакту», «Копировать номер». Звонок — вторым касанием, как и задумывалось:
 * номер в SMS мог прислать кто угодно.
 *
 * ── Визитка ────────────────────────────────────────────────────────────────
 * Визитка (VCards) — карточкой в пузыре: портрет с буквами, имя, организация, номера
 * (касание — та же шторка номера) и «Сохранить» — свой редактор контактов с заполненными
 * полями (VCardHandoff).
 *
 * Обработчик — CompositionLocal: пузыри есть в переписке, беседе и группе, а звонок, переход
 * и редактор — у корня (RootScreen, MessageLinkRoot). Нет обработчика (галерея экранов) —
 * номер, как раньше, уходит в набор, «Сохранить» не показывается.
 */

/** Что делать с найденным в сообщении: шторка номера и сохранение визитки. */
@Stable
internal class MessageLinkHandler(
    val openPhone: (String) -> Unit,
    val saveContact: (VCard) -> Unit
)

internal val LocalMessageLinkHandler = staticCompositionLocalOf<MessageLinkHandler?> { null }

/**
 * Шторка номера из SMS. [contactName] — имя из книги: тогда «Создать контакт» и «Добавить
 * к контакту» не нужны, а в заголовке — имя, номер — под ним.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneLinkSheet(
    number: String,
    contactName: String?,
    onCall: () -> Unit,
    onWrite: () -> Unit,
    onCreateContact: () -> Unit,
    onAttachToContact: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val formatted = PhoneFormatter.format(number)
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = sheetContainerColor()) {
        ScaledSheetContent {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FlowUi.sheetBottomPadding)) {
                SheetTitle(contactName ?: formatted)
                if (contactName != null) {
                    Text(
                        formatted,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = FlowUi.sheetPadding, vertical = Space.xxs)
                    )
                }
                val row: @Composable (String, ImageVector, () -> Unit) -> Unit = { label, icon, action ->
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = { Icon(icon, contentDescription = null) },
                        colors = itemColors,
                        modifier = Modifier.clickable { onDismiss(); action() }
                    )
                }
                SheetGroup {
                row(stringResource(R.string.action_call), OgnelissIcons.Call, onCall)
                row(stringResource(R.string.action_write), OgnelissIcons.Message, onWrite)
                if (contactName == null) {
                    row(stringResource(R.string.action_create_contact), OgnelissIcons.PersonAdd, onCreateContact)
                    row(stringResource(R.string.subscriber_add_to_existing), OgnelissIcons.Contacts, onAttachToContact)
                }
                row(stringResource(R.string.action_copy_number), OgnelissIcons.ContentCopy) {
                    SmsClipboard.copy(context, number, SmsClipboard.Kind.NUMBER)
                }
                }
            }
        }
    }
}

/**
 * Визитка в пузыре: портрет с буквами, имя, организация и должность, номера и почта,
 * «Сохранить». [enabled] = false — режим выбора: касания отмечают сообщение.
 */
@Composable
internal fun ContactCardInBubble(
    card: VCard,
    linkColor: Color,
    enabled: Boolean,
    textStyle: androidx.compose.ui.text.TextStyle
) {
    val handler = LocalMessageLinkHandler.current
    // Под `if (active)` handler уже не null: Kotlin 2 выводит это из active (умное приведение)
    val active = enabled && handler != null
    Column(Modifier.widthIn(min = CARD_MIN_WIDTH).padding(vertical = Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowAvatar(photoUri = null, size = CARD_AVATAR, name = card.displayName)
            Spacer(Modifier.width(Space.s))
            Column(Modifier.weight(1f, fill = false)) {
                Text(
                    card.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val work = listOf(card.company, card.title).filter { it.isNotBlank() }.joinToString(" · ")
                if (work.isNotEmpty()) Text(
                    work,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        card.phones.forEach { phone ->
            Text(
                PhoneFormatter.format(phone.value),
                style = textStyle,
                color = if (active) linkColor else androidx.compose.ui.graphics.Color.Unspecified,
                textDecoration = if (active) TextDecoration.Underline else null,
                modifier = Modifier
                    .then(
                        // Строка номера — 48 dp, как у прочих целей касания (2.11.14): два номера
                        // визитки стояли вплотную, и вместо одного звонили по другому
                        if (active) Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = stringResource(R.string.action_call)) { handler.openPhone(phone.value) }
                            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
                            .wrapContentHeight(Alignment.CenterVertically)
                        else Modifier.padding(top = Space.xs)
                    )
            )
        }
        card.emails.forEach { email ->
            Text(email.value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Space.xxs))
        }
        if (active) {
            TextButton(
                onClick = { handler.saveContact(card) },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp),
                modifier = Modifier.padding(top = Space.xxs)
            ) {
                Icon(OgnelissIcons.PersonAdd, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline))
                Spacer(Modifier.width(Space.xs))
                Text(stringResource(R.string.sms_contact_save))
            }
        }
    }
}

/** Портрет визитки — меньше строки списка: пузырь узкий. */
private val CARD_AVATAR = 40.dp

/** Визитка не уже: имя и кнопка не переносятся по слогам в коротком пузыре. */
private val CARD_MIN_WIDTH = 200.dp
