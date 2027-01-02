package com.ogneliss.dialer.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ogneliss.dialer.ui.theme.RowIcon
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import com.ogneliss.dialer.ui.components.ActionIconButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.os.ConfigurationCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.SheetDivider
import com.ogneliss.dialer.ui.components.SheetRow
import com.ogneliss.dialer.ui.components.SheetSwitchRow
import com.ogneliss.dialer.ui.components.SheetGroup
import com.ogneliss.dialer.R
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.ui.components.swipe.RevealActionFactory
import com.ogneliss.dialer.data.ContactMessengers
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.util.PhoneFormatter
import java.text.DateFormat
import java.util.Date

/*
 * Карточка абонента — строки истории, разделы, меню «Ещё», строка сведений, шторка «Написать».
 *
 * Вынесено из SubscriberScreen.kt (1.3.4, 04.10.2026, фаза 4 — деление экранов
 * длиннее 2000 строк): вспомогательные части экрана. Видимость private →
 * internal — ими пользуется основной файл. Код не менялся.
 */

/**
 * Скругление углов панели истории.
 *
 * Совпадает с shapes.large темы — тем же, каким скруглены панели
 * «Номера» и «Заметка»: разные радиусы у соседних блоков видны сразу.
 */

/** Одна запись в ленте вызовов абонента. */
@Composable
internal fun CallHistoryRow(
    entry: CallLogEntry,
    /**
     * Показывать ли номер в строке.
     *
     * У абонента с одним номером он дублировал бы заголовок карточки —
     * лишний шум. У абонента с несколькими это главное, чего не хватает:
     * «звонил на рабочий или на личный» — вопрос, ради которого
     * в историю и заходят.
     */
    showNumber: Boolean = false,
    /** Только время: день уже в заголовке группы («Сегодня», «Вчера») — 1.3.4. */
    timeOnly: Boolean = false,
    /**
     * Слот SIM, через которую шёл вызов (2.1.3, просьба пользователя:
     * «в истории звонков и SMS указывать номер сим-карты»); null — карта
     * одна или неизвестна, пометки нет.
     */
    simSlot: Int? = null
) {
    // Формат даты зависит от локали, поэтому пересоздаётся при её смене.
    // Статический форматтер показывал бы даты на прежнем языке
    // после переключения языка приложения
    val configuration = LocalConfiguration.current
    val locale = ConfigurationCompat.getLocales(configuration)[0] ?: java.util.Locale.getDefault()

    val typeRes = when (entry.type) {
        CallType.INCOMING -> R.string.call_incoming
        CallType.OUTGOING -> R.string.call_outgoing
        CallType.MISSED -> R.string.call_missed
        CallType.REJECTED -> R.string.call_rejected
        CallType.BLOCKED -> R.string.call_blocked
        CallType.VOICEMAIL -> R.string.call_voicemail
    }
    val icon = when (entry.type) {
        CallType.OUTGOING -> OgnelissIcons.CallMade
        CallType.MISSED -> OgnelissIcons.CallMissed
        // «Отклонён» — трубкой «положить», а не ⊘: ⊘ — только у заблокированных, иначе
        // человек решит, что номер в чёрном списке (2.9.29, этап 7, обзор окон А9)
        CallType.REJECTED -> OgnelissIcons.CallEnd
        CallType.BLOCKED -> OgnelissIcons.Block
        else -> OgnelissIcons.CallReceived
    }
    // 2.7.0: пропущенный — красный, остальное по настройке «Цветные стрелки вызовов»
    val tint = com.ogneliss.dialer.ui.theme.callArrowTint(entry.type, MaterialTheme.colorScheme.outline)

    ListItem(
        colors = ListItemDefaults.colors(
            // Прозрачная: цвет даёт панель вокруг списка, а своя подложка
            // легла бы вторым слоем поверх и была бы видна на тёмной теме
            containerColor = androidx.compose.ui.graphics.Color.Transparent
        ),
        /*
         * Компактная строка (1.3.4, 05.10.2026, задача автора: «история —
         * как журнал»). Было: три строки — «Исходящий / Вчера, 14:35 /
         * номер», тип словом дублировал значок, дата — заголовок группы.
         * Стало: тип — значком (TalkBack читает его словом), пропущенный —
         * красным; строка — время (в группах «Сегодня», «Вчера» — только
         * время) и длительность справа; номер — второй строкой, только
         * если у абонента номеров несколько.
         */
        leadingContent = { Icon(icon, contentDescription = stringResource(typeRes), tint = tint) },
        headlineContent = {
            Text(
                if (timeOnly) {
                    java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, locale)
                        .format(java.util.Date(entry.date))
                } else {
                    relativeDateLabel(entry.date, locale)
                },
                color = if (entry.type == CallType.MISSED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        },
        supportingContent = if (showNumber) {
            {
                // Номер второй строкой: у абонента с несколькими номерами
                // это главное, чего не хватает в истории
                Text(
                    PhoneFormatter.format(entry.number),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else {
            null
        },
        trailingContent = {
            // Пометка SIM — перед длительностью, как в строке журнала (2.1.3)
            Row(verticalAlignment = Alignment.CenterVertically) {
                simSlot?.let { com.ogneliss.dialer.ui.components.SimBadge(it) }
                if (entry.durationSec > 0) {
                    if (simSlot != null) Spacer(Modifier.width(Space.s))
                    Text(
                        String.format(
                            java.util.Locale.getDefault(), "%d:%02d",
                            entry.durationSec / 60, entry.durationSec % 60
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    )
}

/**
 * ЗАПИСЬ ИСТОРИИ КАРТОЧКИ (2.1.0): звонок или SMS.
 *
 * Автор, 07.11.2026: «добавить к звонкам ещё и SMS — всё это должно
 * относиться ко всем номерам телефонов карточки». История стала общей
 * лентой общения с человеком: звонки и сообщения по всем его номерам.
 */
internal sealed interface HistoryItem {
    val key: String
    val date: Long
    val number: String

    data class Call(val entry: CallLogEntry) : HistoryItem {
        override val key get() = "call:${entry.id}"
        override val date get() = entry.date
        override val number get() = entry.number
    }

    data class Sms(val message: com.ogneliss.dialer.sms.Message) : HistoryItem {
        override val key get() = "sms:${message.key}"
        override val date get() = message.date
        override val number get() = message.address
    }
}

/** Фильтр истории карточки: всё, только звонки, только SMS (2.1.0). */
internal enum class HistoryFilter { ALL, CALLS, SMS }

/**
 * Строка SMS в истории карточки — рядом со строками звонков и того же
 * вида: значок слева (входящее — синий конверт, своё — серая стрелка),
 * текст одной строкой, время справа. Касание — переписка.
 */
@Composable
internal fun SmsHistoryRow(
    message: com.ogneliss.dialer.sms.Message,
    showNumber: Boolean,
    timeOnly: Boolean,
    /** Слот SIM сообщения (2.1.3); null — карта одна или неизвестна. */
    simSlot: Int? = null,
    onOpen: () -> Unit
) {
    val configuration = LocalConfiguration.current
    val locale = ConfigurationCompat.getLocales(configuration)[0] ?: java.util.Locale.getDefault()
    // Визитка — «Контакт: имя» (2.11.2, VCards), а не строки BEGIN:VCARD…
    val cardName = remember(message.key, message.body) { com.ogneliss.dialer.sms.VCards.previewName(message) }
    val body = when {
        cardName == null -> message.body.replace('\n', ' ').trim().ifEmpty {
            stringResource(if (message.attachments.isNotEmpty()) R.string.sms_picture else R.string.sms_mms)
        }
        cardName.isEmpty() -> stringResource(R.string.sms_contact)
        else -> stringResource(R.string.sms_contact_card, cardName)
    }
    val text = if (message.outgoing) stringResource(R.string.sms_you, body) else body
    val time = if (timeOnly) {
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, locale).format(java.util.Date(message.date))
    } else relativeDateLabel(message.date, locale)
    ListItem(
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(onClickLabel = stringResource(R.string.sms_open_conversation), onClick = onOpen),
        leadingContent = {
            Icon(
                if (message.outgoing) OgnelissIcons.CallMade else OgnelissIcons.Message,
                contentDescription = stringResource(if (message.outgoing) R.string.history_sms_out else R.string.history_sms_in),
                tint = if (message.outgoing) MaterialTheme.colorScheme.outline else com.ogneliss.dialer.ui.theme.MessageBlue
            )
        },
        headlineContent = {
            Text(text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        },
        supportingContent = if (showNumber) {
            {
                Text(
                    PhoneFormatter.format(message.address),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        } else null,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                simSlot?.let {
                    com.ogneliss.dialer.ui.components.SimBadge(it)
                    Spacer(Modifier.width(Space.s))
                }
                Text(time, style = MaterialTheme.typography.bodySmall)
            }
        }
    )
}

/**
 * Высота строки в разделах карточки.
 *
 * Задаётся здесь, а не в каждом месте: строку номера растягивают кнопки
 * действий, а заметку — только текст, и без общей константы они
 * расходились по высоте на глаз.
 */
internal val NUMBER_ROW_HEIGHT = 56.dp

/** Галочка основного номера (2.11.7): меньше строки номера, чтобы не спорить с цифрами. */
private val PRIMARY_MARK = 18.dp

/**
 * «Через 2 ч 15 мин» — сколько осталось до напоминания.
 *
 * Минуты показываются только когда их меньше суток: «через 3 дня
 * 4 часа» человек не считает, ему достаточно «через 3 дня».
 */
@Composable
internal fun remainingLabel(remainingMillis: Long): String {
    val minutes = (remainingMillis / 60_000L).coerceAtLeast(0)
    val hours = minutes / 60
    val days = hours / 24

    return when {
        days >= 1 -> pluralStringResource(R.plurals.reminder_in_days, days.toInt(), days.toInt())
        hours >= 1 -> pluralStringResource(
            R.plurals.reminder_in_hours, hours.toInt(), hours.toInt()
        )
        else -> pluralStringResource(
            R.plurals.reminder_in_minutes, minutes.toInt(), minutes.toInt()
        )
    }
}

/**
 * ДАТА ЗВОНКА СЛОВАМИ ДЛЯ БЛИЖАЙШИХ ДНЕЙ.
 *
 * ── Зачем ──────────────────────────────────────────────────────────────────
 * «5 сент. 2026 г. 18:02» человек читает и сравнивает с сегодняшним
 * числом в уме. «Сегодня, 18:02» не требует ничего сравнивать —
 * а именно вчерашние и сегодняшние звонки в истории смотрят чаще всего.
 *
 * Дальше двух дней слова бесполезны: «12 дней назад» хуже даты, потому
 * что по дате видно и день недели, и месяц. Поэтому словами показываются
 * только сегодня и вчера, остальное — обычной датой.
 *
 * ── Почему не DateUtils ────────────────────────────────────────────────────
 * Системный DateUtils.getRelativeTimeSpanString для старых дат отдаёт
 * «N дней назад» и не даёт это отключить. Здесь нужен ровно один порог,
 * и он задан явно.
 */
@Composable
internal fun relativeDateLabel(date: Long, locale: java.util.Locale): String {
    val timeFormat = remember(locale) { DateFormat.getTimeInstance(DateFormat.SHORT, locale) }
    val dateTimeFormat = remember(locale) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
    }
    // «17 сентября» без года: шаблон берётся у системы, порядок слов
    // в языках разный
    val sameYearFormat = remember(locale) {
        java.text.SimpleDateFormat(
            android.text.format.DateFormat.getBestDateTimePattern(locale, "d MMMM"),
            locale
        )
    }

    val days = daysAgo(date)
    val time = timeFormat.format(Date(date))
    return when (days) {
        0 -> stringResource(R.string.date_group_today) + ", " + time
        1 -> stringResource(R.string.date_group_yesterday) + ", " + time
        /*
         * Старше вчерашнего — дата целиком. Но год показывается,
         * только если он не текущий: «17 сент. 2026 г., 23:08»
         * в сентябре 2026-го — четыре лишних знака в каждой строке,
         * а у абонента таких строк десятки.
         */
        else -> {
            val sameYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) ==
                java.util.Calendar.getInstance().apply { timeInMillis = date }
                    .get(java.util.Calendar.YEAR)

            if (sameYear) {
                sameYearFormat.format(Date(date)) + ", " + time
            } else {
                dateTimeFormat.format(Date(date))
            }
        }
    }
}

/**
 * Сколько КАЛЕНДАРНЫХ дней назад был момент.
 *
 * Считается по датам, а не по разнице в миллисекундах: звонок в 23:50
 * и звонок в 00:10 разделяют двадцать минут, но это «вчера» и «сегодня»,
 * и человек их так и различает.
 */
internal fun daysAgo(date: Long): Int {
    fun startOfDay(millis: Long) = java.util.Calendar.getInstance().apply {
        timeInMillis = millis
        set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    val diff = startOfDay(System.currentTimeMillis()) - startOfDay(date)
    return (diff / (24L * 60 * 60 * 1000)).toInt()
}


/**
 * Заголовок раздела, содержимое которого идёт отдельными элементами списка
 * («История вызовов»).
 *
 * 1.8.4 — подписью раздела, как «Номера» и «Сведения» (и «Письма»
 * в карточке человека Ogneliss Mail). Было (1.5.3–1.8.4): тёмный текст
 * titleMedium, а под ним синие подписи дат — дата выглядела главнее
 * раздела, в котором стоит, и заголовок карточки выбивался из соседних
 * (снимок автора, 03.11). Даты теперь — ступенью ниже: HistoryDateCaption.
 */
@Composable
internal fun SectionPanelHeader(text: String) {
    SectionBand(text)
}

/**
 * ДАТА В ИСТОРИИ ВЫЗОВОВ (1.8.4) — подпись ступенью ниже раздела:
 * labelLarge цветом второстепенного текста, по тексту карточки. Синие
 * подписи — у разделов, серые — у групп внутри раздела.
 */
@Composable
internal fun HistoryDateCaption(text: String) {
    Text(
        text,
        Modifier
            .fillMaxWidth()
            .padding(
                start = FlowUi.groupInset + Space.l,
                end = Space.l,
                top = Space.s,
                bottom = Space.xs
            )
            .semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1
    )
}

@Composable
internal fun SectionHeader(text: String) {
    // Полоса раздела во всю ширину (сплошной список, 1.5.3)
    SectionBand(text)
}

@Composable
internal fun StatCell(value: Int, labelRes: Int, highlight: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value.toString(),
            // headlineSmall вместо числа: то же начертание, но из шкалы,
            // и при системном крупном шрифте оно масштабируется вместе
            // со всем остальным. ui-roles: содержимое (число, не заголовок окна)
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            color = if (highlight && value > 0) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface
        )
        Text(stringResource(labelRes), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * БЫСТРОЕ ДЕЙСТВИЕ В ШАПКЕ КАРТОЧКИ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ПОЧЕМУ ПЛИТКА, А НЕ КРУГЛАЯ КНОПКА
 * ══════════════════════════════════════════════════════════════════════════
 * Были круглые кнопки с подписью снизу. Нажимаемым при этом был только
 * кружок 56 dp, а подпись под ним — нет: человек целился в слово
 * «Напомнить перезвонить» и промахивался мимо кнопки.
 *
 * Плитка нажимается целиком, вместе с подписью. Четыре плитки делят
 * ширину поровну через weight, поэтому подписи разной длины больше
 * не растаскивают ряд: «SMS» и «Напомнить перезвонить» занимают
 * одинаковые ячейки.
 *
 * Скруглённый прямоугольник — та же форма, что у карточек номеров
 * и заметки ниже. Круг был единственной круглой формой на экране.
 */
/**
 * КНОПКА ДЕЙСТВИЯ У НОМЕРА.
 *
 * ── Почему без подписи ─────────────────────────────────────────────────────
 * Значок в строке с номером: подпись под ним не поместилась бы, а сам
 * значок узнаваем — конверт, тот же, что в остальном приложении.
 * До 1.5.8 их было три (вызов, SMS, копировать); теперь вызов — касание
 * самой строки, копировать — в карточках долгого нажатия (NumberRow).
 *
 * Для TalkBack подпись есть: contentDescription читается вслух,
 * и незрячий человек получает то же, что зрячий видит.
 */
@Composable
internal fun NumberAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    labelRes: Int,
    /**
     * Цвет значка.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ НЕ ВСЕ СИНИЕ
     * ══════════════════════════════════════════════════════════════════════
     * Все три значка у номера были синими (primary). А звонок во всём
     * остальном приложении зелёный: в журнале, в контактах, круглая кнопка
     * в этой же карточке. Одно действие — два цвета на одном экране.
     *
     * Теперь: звонок — зелёный, как везде; SMS и копирование — нейтральные.
     * Три синих значка в ряд спорили между собой, а главное действие
     * у номера одно — позвонить.
     */
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(Dimens.MIN_TOUCH_TARGET)
    ) {
        Icon(
            icon,
            contentDescription = stringResource(labelRes),
            tint = tint
        )
    }
}

/**
 * СТРОКА НОМЕРА В КАРТОЧКЕ (1.5.8, обзор интерфейса, У1).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО БЫЛО НЕ ТАК
 * ══════════════════════════════════════════════════════════════════════════
 * У каждого номера справа стояли три значка: вызов, SMS, копировать.
 * При двух номерах — шесть значков, а «Позвонить» и «Написать» есть ещё
 * и в нижней панели. Сама строка на касание не отвечала: по номеру
 * естественно нажать, чтобы позвонить, — и ничего не происходило.
 *
 * ── Как теперь ─────────────────────────────────────────────────────────────
 * • касание строки — вызов на этот номер, как в системных «Контактах»;
 *   зелёная трубка слева показывает, что строка звонит, — так же стоят
 *   значки у почты и дат в «Сведениях»;
 * • справа — только SMS: написать на конкретный номер нужно часто;
 * • долгое нажатие — карточки действий (NumberActionCards): копировать,
 *   поделиться, отметить спам, заблокировать.
 *
 * Для TalkBack у строки две подписи действий: «Позвонить» и «Действия
 * с номером» — долгое нажатие объявляется, а не угадывается.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NumberRow(
    number: String,
    label: String?,
    /** Основной номер контакта (2.11.7, разбор у PrimaryNumber) — словом во второй строке. */
    primary: Boolean = false,
    /**
     * Номеров несколько (2.12.4): касание строки выбирает номер, а звонит трубка слева — своей
     * кнопкой. null — номер один, и вся строка звонит, как раньше.
     */
    selected: Boolean? = null,
    onSelect: () -> Unit = {},
    onCall: () -> Unit,
    onSms: () -> Unit,
    onLongPress: () -> Unit,
    /** Долгое нажатие на SMS — выбор SIM (1.7.0); null — одна карта. */
    onSmsLongPress: (() -> Unit)? = null
) {
    val formatted = remember(number) { PhoneFormatter.format(number) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NUMBER_ROW_HEIGHT)
            // Куда уйдёт звонок — подложкой всей строки (2.12.4, «Малахит»), галочка остаётся
            .clip(MaterialTheme.shapes.medium)
            .then(if (selected == true) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .then(if (selected == null) Modifier else Modifier.semantics { this.selected = selected; role = Role.RadioButton })
            .combinedClickable(
                onClickLabel = stringResource(if (selected == null) R.string.action_call else R.string.card_number_select),
                onLongClickLabel = stringResource(R.string.a11y_number_actions),
                onLongClick = onLongPress,
                onClick = if (selected == null) onCall else onSelect
            )
            .padding(vertical = Space.xxs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val callTint = com.ogneliss.dialer.util.LocalCallAvailability.current.callIconTint()
        if (selected == null) Icon(OgnelissIcons.Call, contentDescription = null, tint = callTint)
        else ActionIconButton(
            icon = OgnelissIcons.Call,
            contentDescription = stringResource(R.string.card_number_call).format(listOfNotNull(label, formatted).joinToString(", ")),
            tint = callTint,
            onClick = onCall
        )
        // Отступ и вторая строка — как у строк настроек (2.4.0)
        Spacer(Modifier.width(if (selected == null) Space.l else Space.xs))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f, fill = false))
                /*
                 * Галочка — у выбранного сейчас номера, сразу за ним: справа кнопки действий, и она
                 * читалась бы как ещё одна. Основной — словом (2.12.4): галочек было две, и «основной»
                 * выглядел выбранным, когда звонок шёл на другой. TalkBack слышит выбор у самой строки.
                 */
                if (selected == true) {
                    Spacer(Modifier.width(Space.xs))
                    Icon(
                        OgnelissIcons.CheckCircle, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(PRIMARY_MARK)
                    )
                }
            }
            val main = if (primary) stringResource(R.string.number_primary_short) else null
            listOfNotNull(label, main).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Конверт с долгим нажатием — выбор SIM для SMS (1.7.0; общая кнопка — 1.8.0)
        ActionIconButton(
            icon = OgnelissIcons.Message,
            // Номеров несколько — у каждого конверта свой номер в описании (2.12.4)
            contentDescription = if (selected == null) stringResource(R.string.action_sms) else stringResource(R.string.card_sms_to, formatted),
            // 2.1.0: писать нельзя (нет SIM, режим полёта) — бледнее
            tint = com.ogneliss.dialer.util.LocalCallAvailability.current.smsTint(MaterialTheme.colorScheme.onSurfaceVariant),
            onClick = onSms,
            onLongClick = onSmsLongPress,
            onLongClickLabel = stringResource(R.string.a11y_choose_sim_sms)
        )
    }
}

/**
 * МЕНЮ «ЕЩЁ» В ШАПКЕ КАРТОЧКИ.
 *
 * ── Что сюда попало ────────────────────────────────────────────────────────
 * Действия, которыми пользуются раз в месяц: QR-код, выгрузка истории,
 * мелодия звонка, беззвучный режим, ярлык, правка контакта.
 *
 * Каждое из них занимало строку списка на КАЖДОМ открытии карточки
 * ради случая, который может не наступить вовсе.
 *
 * ── Почему отдельным компонентом ───────────────────────────────────────────
 * Шапка и без него длинная: заголовок, звезда, шесть пунктов меню.
 * Читать её целиком в одном месте тяжело, а меню — самостоятельный
 * кусок, который к остальной шапке отношения не имеет.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriberMoreMenu(
    knownContactId: Long?,
    onStats: () -> Unit,
    onQr: () -> Unit,
    onExport: () -> Unit,
    onRingtone: () -> Unit,
    /** Состояние «на голосовую почту»; null — ещё читается. */
    silent: Boolean?,
    onSilent: (Long, Boolean) -> Unit,
    onShortcut: () -> Unit,
    /** Ярлык «Прямое SMS» на главный экран (2.5.0, форум: «ярлыков прямого вызова и SMS»). */
    onSmsShortcut: () -> Unit = {},
    onEdit: (Long) -> Unit,
    /** Номер не из книги (1.7.0): «Добавить номер к контакту»; null — пункта нет. */
    onAddToExisting: (() -> Unit)? = null,
    /** «Поделиться» текстом — в меню, когда в ряду на его месте «В контакты» (1.7.0). */
    onShare: (() -> Unit)? = null,
    /** Удаление контакта — с подтверждением в карточке (1.3.4). */
    onDelete: () -> Unit,
    /** Показать блок отметки у контакта; null — блок и так виден (1.3.4). */
    onMarkSpam: (() -> Unit)? = null,
    /**
     * «В группу SMS» (2.11.14, переписка владельца с пользователем: «добавления в группу
     * нет в „Ещё“ — только долгим нажатием и в самой группе»). null — пункта нет: приложение
     * не SMS по умолчанию (групп нет и в разделе SMS) или номер скрыт.
     */
    onAddToSmsGroup: (() -> Unit)? = null,
    /*
     * Открывается кнопкой «Ещё» в нижнем ряду карточки (1.3.5): своей
     * кнопки ⋮ в верхней панели у меню больше нет.
     */
    open: Boolean,
    onDismiss: () -> Unit,
    /** Пункт «Блок» / «Разблок.» — перенесён сюда из нижнего ряда (1.3.5). */
    blockLabelRes: Int,
    blockActive: Boolean,
    onBlock: () -> Unit
) {

    /*
     * Меню карточки — шторка снизу с группами, как «Ещё» в журнале
     * и меню записи (1.2.2). Было стандартное выпадающее меню с углами
     * 4 dp и тенью — последнее такое в приложении.
     */
    if (open) {
        val summaryLabel = stringResource(R.string.subscriber_summary)
        val qrLabel = stringResource(R.string.subscriber_qr)
        val exportLabel = stringResource(R.string.subscriber_export)
        val ringtoneLabel = stringResource(R.string.contact_ringtone)
        val silentLabel = stringResource(R.string.contact_silent)
        val shortcutLabel = stringResource(R.string.shortcut_direct_call)
        val smsShortcutLabel = stringResource(R.string.shortcut_direct_sms)
        val editLabel = stringResource(R.string.action_edit_contact)
        ModalBottomSheet(
            // Страница настроек, группы — белыми карточками (1.6.1, SheetGroup)
            containerColor = com.ogneliss.dialer.ui.components.sheetContainerColor(),
            onDismissRequest = onDismiss,
            // Отступы сверху и снизу — свои у шторки: с одним низом (до 2.11.14) длинная шторка
            // заезжала под строку состояния и вырез
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            ScaledSheetContent {
                // До 14 строк: на невысоком экране и с крупным шрифтом «Удалить» уходило за край
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FlowUi.sheetBottomPadding)) {
                    // Номер не из книги — дополнить им контакт (1.7.0); создать
                    // новый — кнопкой «В контакты» в ряду карточки
                    onAddToExisting?.let { add ->
                        SheetGroup {
                            SheetRow(
                                OgnelissIcons.Contacts,
                                stringResource(R.string.subscriber_add_to_existing),
                                onClick = { onDismiss(); add() }
                            )
                        }
                    }
                    // Про номер: сводка, поделиться, выгрузить
                    SheetGroup {
                        onShare?.let { share ->
                            SheetRow(OgnelissIcons.Share, stringResource(R.string.action_share), onClick = { onDismiss(); share() })
                            SheetDivider()
                        }
                        onAddToSmsGroup?.let { addToGroup ->
                            SheetRow(
                                OgnelissIcons.Groups,
                                stringResource(R.string.sms_group_add_to),
                                onClick = { onDismiss(); addToGroup() }
                            )
                            SheetDivider()
                        }
                        SheetRow(OgnelissIcons.BarChart, summaryLabel, onClick = { onDismiss(); onStats() })
                        SheetDivider()
                        SheetRow(OgnelissIcons.QrCode2, qrLabel, onClick = { onDismiss(); onQr() })
                        SheetDivider()
                        SheetRow(OgnelissIcons.Share, exportLabel, onClick = { onDismiss(); onExport() })
                    }
                    // Про контакт в книге — только если он там есть
                    if (knownContactId != null) {
                        SheetGroup {
                            SheetRow(OgnelissIcons.MusicNote, ringtoneLabel, onClick = { onDismiss(); onRingtone() })
                            SheetDivider()
                            /*
                             * Переключатель с состоянием (1.3.4, 04.10.2026).
                             * Было: строка без состояния, и нажатие всегда
                             * ВКЛЮЧАЛО отправку на голосовую почту — выключить
                             * из приложения было нельзя. Стало: видно, включено
                             * ли; нажатие переключает в обе стороны; шторка
                             * не закрывается — результат виден сразу.
                             */
                            SheetSwitchRow(
                                OgnelissIcons.NotificationsOff,
                                silentLabel,
                                checked = silent == true,
                                enabled = silent != null,
                                onToggle = { onSilent(knownContactId, it) }
                            )
                            SheetDivider()
                            // На главный экран — вызов и SMS (2.5.0): было только «Ярлык на рабочий стол» со звонком
                            SheetRow(
                                OgnelissIcons.AddToHomeScreen,
                                shortcutLabel,
                                onClick = { onDismiss(); onShortcut() }
                            )
                            SheetDivider()
                            SheetRow(
                                OgnelissIcons.AddToHomeScreen,
                                smsShortcutLabel,
                                onClick = { onDismiss(); onSmsShortcut() }
                            )
                            SheetDivider()
                            SheetRow(OgnelissIcons.Edit, editLabel, onClick = { onDismiss(); onEdit(knownContactId) })
                            if (onMarkSpam != null) {
                                SheetDivider()
                                SheetRow(
                                    OgnelissIcons.Report,
                                    stringResource(R.string.action_mark_spam),
                                    onClick = { onDismiss(); onMarkSpam() }
                                )
                            }
                            SheetDivider()
                            // Необратимое — красным, последним в группе (1.3.4)
                            SheetRow(
                                OgnelissIcons.Delete,
                                stringResource(R.string.action_delete_contact),
                                color = MaterialTheme.colorScheme.danger,
                                onClick = { onDismiss(); onDelete() }
                            )
                        }
                    }
                    // Блокировка — последней, отдельной группой (1.3.5): перенесена
                    // из нижнего ряда, где стояла над системной «Назад». Красным,
                    // пока номер не заблокирован; «Разблокировать» — основным цветом
                    SheetGroup {
                        SheetRow(
                            OgnelissIcons.Block,
                            stringResource(blockLabelRes),
                            color = if (blockActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.danger,
                            onClick = { onDismiss(); onBlock() }
                        )
                    }
                }
            }
        }
    }
}


/**
 * Строка раздела «Сведения».
 *
 * @param label подпись типа («День рождения»). У почты её нет: адрес
 *   говорит сам за себя, а «Электронная почта: почта» — это шум.
 * @param onClick null, если нажимать не на что. Дата никуда не ведёт:
 *   открывать календарь на чужой день рождения человек не просил.
 */
@Composable
internal fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String?,
    onClick: (() -> Unit)?,
    // Кнопки справа, как у номеров (1.3.2)
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NUMBER_ROW_HEIGHT)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        /*
         * Строка сведений — как строка настроек (2.4.0, единый вид): значок,
         * отступ 16, вторая строка — bodyMedium. Было: серый значок, отступ 12
         * и мелкая вторая строка — карточка выглядела собранной по другим
         * правилам, чем настройки рядом.
         *
         * Тон значка — общий (RowIcon, 2.7.0, обзор вида 15.11.2026): в 2.4.0
         * он стал цветом акцента вслед за настройками, а настройки теперь
         * серые, как «Меню» и шторки; значок лишь обозначает строку.
         */
        Icon(
            icon,
            contentDescription = null,
            tint = RowIcon.tint()
        )
        Spacer(Modifier.width(Space.l))
        Column(Modifier.weight(1f)) {
            Text(value, style = MaterialTheme.typography.bodyLarge)
            label?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing()
    }
}

/**
 * Ширина левой колонки карточки — ширина обычного телефона: пять
 * круглых кнопок действий помещаются так же, как в портрете.
 * Та же, что у клавиатуры сбоку в журнале.
 */
internal val CARD_SIDE_COLUMN_WIDTH = 360.dp

/**
 * Предел ширины правой колонки. 640, а не прежние 560: рядом с колонкой
 * шапки правая и так уже, а на планшете строка номера с тремя кнопками
 * во всю оставшуюся ширину растянулась бы на тысячу точек.
 */
// 2.1.2: 720, как ReadableWidth и настройки Mail (было 640)
internal val CARD_CONTENT_MAX_WIDTH = 720.dp

/** Ключ карточки, который сам является номером: «+79101234567», «89101234567». */
internal val BARE_NUMBER = Regex("""^\+?\d{3,}$""")


/**
 * Шторка «Написать»: SMS на каждый номер контакта — одной группой,
 * мессенджеры — второй, со значками и цветами тех же, что у свайпов.
 * Если один номер есть во всех четырёх мессенджерах — четыре строки:
 * шторка открывается только по нажатию и карточку не загромождает.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WriteSheet(
    /** Первый — выбранный в карточке: «SMS на …», остальные — под «Другой номер» (2.12.4). */
    numbers: List<com.ogneliss.dialer.ui.components.CardNumber>,
    links: List<ContactMessengers.Link>,
    onSms: (String) -> Unit,
    onMessenger: (ContactMessengers.Link) -> Unit,
    onDismiss: () -> Unit,
    /*
     * Мессенджеры без записи в книге (1.3.5, настройка «Мессенджеры для
     * любого номера», отзыв в Google Play): установленные, которых нет
     * среди links; открываются по номеру карточки.
     */
    byNumber: List<SwipeAction> = emptyList(),
    byNumberTarget: String = "",
    onMessengerByNumber: (SwipeAction) -> Unit = {},
    /** Долгое нажатие на SMS — выбор SIM (1.8.0); null — одна карта. */
    onSmsChooseSim: ((String) -> Unit)? = null
) {
    ModalBottomSheet(
        // Страница настроек, группы — белыми карточками (1.6.1, SheetGroup)
        containerColor = com.ogneliss.dialer.ui.components.sheetContainerColor(),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        ScaledSheetContent {
            val smsLabel = stringResource(R.string.action_sms)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FlowUi.sheetBottomPadding)) {
                @Composable
                fun sms(number: com.ogneliss.dialer.ui.components.CardNumber) = SheetRow(
                    OgnelissIcons.Message,
                    if (numbers.size > 1) stringResource(R.string.card_sms_to, PhoneFormatter.format(number.value)) else smsLabel,
                    supporting = number.label.takeIf { numbers.size > 1 },
                    onClick = { onSms(number.value) },
                    onLongClick = onSmsChooseSim?.let { choose -> { choose(number.value) } },
                    onLongClickLabel = stringResource(R.string.a11y_choose_sim_sms)
                )
                SheetGroup { numbers.firstOrNull()?.let { sms(it) } }
                SheetGroup {
                    links.forEachIndexed { index, link ->
                        val visual = RevealActionFactory.iconOf(link.kind)
                        SheetRow(
                            visual?.first ?: OgnelissIcons.Message,
                            stringResource(com.ogneliss.dialer.settings.SettingsCommands.swipeActionLabelRes(link.kind)),
                            iconTint = visual?.second,
                            // Номер — чтобы различать, если номеров у контакта несколько
                            supporting = link.summary?.let {
                                if (it.startsWith("+")) PhoneFormatter.format(it) else it
                            }.takeIf { numbers.size > 1 || links.count { l -> l.kind == link.kind } > 1 },
                            onClick = { onMessenger(link) }
                        )
                        if (index < links.lastIndex || byNumber.isNotEmpty()) SheetDivider()
                    }
                    byNumber.forEachIndexed { index, kind ->
                        val visual = RevealActionFactory.iconOf(kind)
                        SheetRow(
                            visual?.first ?: OgnelissIcons.Message,
                            stringResource(com.ogneliss.dialer.settings.SettingsCommands.swipeActionLabelRes(kind)),
                            iconTint = visual?.second,
                            // Номер — если у контакта их несколько: по какому откроется чат
                            supporting = PhoneFormatter.format(byNumberTarget).takeIf { numbers.size > 1 },
                            onClick = { onMessengerByNumber(kind) }
                        )
                        if (index < byNumber.lastIndex) SheetDivider()
                    }
                }
                if (numbers.size > 1) {
                    Text(
                        stringResource(R.string.card_other_number),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = FlowUi.screenPadding, vertical = Space.xs)
                    )
                    SheetGroup {
                        for (index in 1..numbers.lastIndex) {
                            sms(numbers[index])
                            if (index < numbers.lastIndex) SheetDivider()
                        }
                    }
                }
            }
        }
    }
}
