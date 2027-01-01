package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.holdScale
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.ogneliss.dialer.ui.components.listCard
import com.ogneliss.dialer.ui.components.swipe.swipeA11yActions
import com.ogneliss.dialer.ui.components.ActionIconButton
import com.ogneliss.dialer.ui.theme.listName
import com.ogneliss.dialer.ui.components.RowAvatar
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import com.ogneliss.dialer.ui.theme.CallGreen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealController
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealRow
import com.ogneliss.dialer.ui.components.HighlightedName
import com.ogneliss.dialer.ui.theme.LocalAppearance
import com.ogneliss.dialer.util.PhoneFormatter

/*
 * СТРОКА КОНТАКТА (2.9.25, техдолг, этап 5д: из ContactsScreen.kt, без правок).
 * Общая для обоих разделов списка — «Избранные» и буквы (ContactsList.kt).
 */

/**
 * СТРОКА КОНТАКТА.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ОФОРМЛЕНИЕ ПОВТОРЯЕТ КАРТОЧКУ ЖУРНАЛА
 * ══════════════════════════════════════════════════════════════════════════
 * Раньше здесь был ListItem — компонент Material с собственными
 * отступами и раскладкой. Выглядел он иначе: другая высота, другое
 * положение аватара, другой отступ до текста.
 *
 * Человек переключается между вкладками десятки раз в день, и два
 * разных вида одного и того же — списка людей — заставляют каждый раз
 * заново находить глазами нужное.
 *
 * Теперь разметка та же, что в журнале: аватар слева, имя крупно,
 * номер под ним, всё в карточке с одинаковыми отступами.
 *
 * ── Чего здесь нет по сравнению с журналом ─────────────────────────────────
 * Времени звонка, значка типа вызова и счётчиков: у контакта их нет.
 * Звезда избранного стояла справа до 1.5.8 — теперь она в карточках
 * долгого нажатия.
 * ══════════════════════════════════════════════════════════════════════════
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ContactRow(
    contact: Contact,
    query: String,
    /**
     * Заблокирован ли контакт.
     *
     * Проверяется по всем его номерам: у человека с рабочим и личным
     * заблокированным может быть один. Показать «заблокирован» в этом
     * случае честнее, чем молчать: звонки с него не дойдут, и объяснение
     * должно быть там же, где имя.
     */
    blocked: Boolean,
    /** Назначено ли напоминание перезвонить кому-то из его номеров. */
    hasReminder: Boolean,
    swipeController: SwipeRevealController,
    swipeKey: String,
    startActions: List<RevealAction>,
    endActions: List<RevealAction> = emptyList(),
    swipeTuning: com.ogneliss.dialer.settings.SwipeTuning,
    listScrolling: Boolean,
    onSwipeCall: () -> Unit,
    onSwipeSms: () -> Unit,
    startHint: RevealAction?,
    endHint: RevealAction?,
    onCall: () -> Unit,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    /** Долгое нажатие на трубку — выбор SIM (1.8.0); null — одна карта. */
    onCallLongPress: (() -> Unit)? = null,
    /** Выбор контакта (закрепить, псевдозвонок): нажатия выбирают, а не открывают. */
    pickMode: Boolean = false,
    /*
     * ОДИН ШАБЛОН СПИСКА С ЖУРНАЛОМ (1.3.5, 05.10.2026, аудит: «разные
     * шаблоны списков — контакты / журнал»). Было: каждый контакт —
     * отдельная карточка с промежутками даже внутри одной буквы. Стало —
     * как группа журнала: контакты одной буквы в одной карточке,
     * скругление у первой и последней строки, разделитель от начала текста.
     * GroupPosition — тот же, что у CallLogCard.
     */
    groupPosition: GroupPosition = GroupPosition.SINGLE
) {
    val appearance = LocalAppearance.current
    /*
     * СПЛОШНОЙ СПИСОК (1.5.3, макет B): строка во всю ширину экрана, без
     * скруглений и зазоров; между строками — тонкая линия от начала текста.
     * Над первой строкой раздела линии нет — там полоса раздела.
     */
    val rowShape = androidx.compose.ui.graphics.RectangleShape
    val topGap = 0.dp
    val bottomGap = 0.dp

    Card(
        // Card прозрачна: цвет задаёт содержимое, иначе фон рисуется
        // дважды — то же решение, что в карточке журнала
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        shape = rowShape,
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
            // От начала текста, а не от края — как в журнале
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                RowDivider(Modifier.padding(start = Space.l + appearance.avatarSize + Space.m))
            }
        }
        SwipeRevealRow(
            key = swipeKey,
            controller = swipeController,
            startActions = startActions,
            endActions = endActions,
            // Выключенный в настройках свайп — без обработчика: иначе
            // строка тянется, хотя ничего не делает (разбор — у журнала,
            // MainDialerScreen, onDirectStart)
            // Есть панель (два-три действия) — мгновенного действия нет
            onDirectStart = onSwipeCall.takeIf { startHint != null && startActions.isEmpty() },
            onDirectEnd = onSwipeSms.takeIf { endHint != null && endActions.isEmpty() },
            // Пороги те же, что в журнале: расхождение читается
            // как «свайп сломан»
            tuning = swipeTuning,
        listScrolling = listScrolling,
            directStartAction = startHint,
            directEndAction = endHint
        ) {
            val hold = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .holdScale(hold)
                    .fillMaxWidth()
                    .background(
                        // Открыт справа от списка (2.12.0, планшет)
                        if (com.ogneliss.dialer.ui.isOpenedBeside("contact:" + contact.id)) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    // Подписи для TalkBack (1.5.8): звезды в строке больше нет —
                    // «В избранное» в карточках долгого нажатия, и о нём
                    // нужно сказать словами
                    .combinedClickable(
                        interactionSource = hold,
                        // В режиме выбора оба нажатия выбирают — подпись общая
                        onClickLabel = if (pickMode) null else stringResource(R.string.a11y_cards_open),
                        onLongClickLabel = if (pickMode) null else stringResource(R.string.a11y_record_actions),
                        onClick = onOpen,
                        onLongClick = onLongPress
                    )
                    .then(if (pickMode) Modifier else Modifier.swipeA11yActions())
                    // Тот же отступ, что в журнале: экраны должны
                    // выглядеть одинаково (1.7.0: 10 dp без линий, 6 — с ними)
                    .padding(
                        horizontal = Space.l,
                        // 1.9.0: по плотности списков (Оформление), обычная — как было
                        vertical = appearance.rowPadding(com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.outlined)
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Аватар — общий RowAvatar (1.3.5): буквы у контактов без фото,
                // силуэт под фотографией на случай сбоя загрузки — как в журнале
                RowAvatar(contact.photoUri, name = contact.displayName)

                Spacer(Modifier.width(Space.m))

                Column(Modifier.weight(1f)) {
                    HighlightedName(
                        name = contact.displayName,
                        query = query,
                        // Обычной толщины, как в журнале (1.7.0; полужирное — с 1.5.6);
                        // размер — как имя в списке писем почты (1.8.4)
                        style = MaterialTheme.typography.listName,
                        // 2.10.5: «Имена в две строки» — при крупном шрифте (4PDA)
                        maxLines = appearance.nameLines
                    )

                    /*
                     * НОМЕР И ПОМЕТКА О БЛОКИРОВКЕ — В ОДНОЙ СТРОКЕ.
                     *
                     * ══════════════════════════════════════════════════════
                     * ПОЧЕМУ НЕ ОТДЕЛЬНОЙ СТРОКОЙ
                     * ══════════════════════════════════════════════════════
                     * Сначала пометка стояла третьей строкой, как в журнале.
                     * Но в журнале третья строка есть у каждой записи
                     * (там регион или оператор), а в контактах её нет
                     * ни у кого — и заблокированный контакт становился
                     * выше соседей. В списке, где строки идут вплотную,
                     * такой разнобой заметнее самой пометки.
                     *
                     * Значок и красный цвет вместе, а не по отдельности:
                     * при высоком контрасте и у людей с нарушением
                     * цветовосприятия один цвет не читается.
                     */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Крупный шрифт (2.11.14): рядом с номером слово не помещалось («Заблок») —
                        // остаётся красный значок, слово произносит TalkBack
                        val blockedByIcon = com.ogneliss.dialer.ui.theme.isLargeFont()
                        /*
                         * НАШЛИ ПО ОРГАНИЗАЦИИ — ОНА ВМЕСТО НОМЕРА (2.6.0).
                         * Запрос «газпром» нашёл «Ивана Петрова»: без строки
                         * «Газпромбанк, менеджер» непонятно, почему он здесь.
                         * Совпадение выделено так же, как в имени.
                         */
                        val orgShown = query.isNotBlank() &&
                            !com.ogneliss.dialer.data.ContactSearch.nameMatchesText(contact.displayName, query.trim()) &&
                            com.ogneliss.dialer.data.ContactSearch.orgMatchesText(contact, query.trim()) &&
                            contact.organizationLine.isNotBlank()
                        if (orgShown) {
                            HighlightedName(
                                name = contact.organizationLine,
                                query = query.trim(),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else com.ogneliss.dialer.data.ContactSearch.numbersFor(contact, query).firstOrNull()?.let { number ->
                            Text(
                                PhoneFormatter.format(number.value),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        /*
                         * Значок напоминания — там же, где пометка
                         * блокировки: в строке с номером, а не отдельной
                         * строкой. Иначе контакт с напоминанием стал бы
                         * выше соседей.
                         */
                        if (hasReminder) {
                            Spacer(Modifier.width(Space.s))
                            Icon(
                                OgnelissIcons.Alarm,
                                contentDescription = stringResource(
                                    R.string.filter_with_reminder
                                ),
                                modifier = Modifier.size(FlowUi.iconSizeSmall),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (blocked) {
                            Spacer(Modifier.width(Space.s))
                            Icon(
                                OgnelissIcons.Block,
                                contentDescription = if (blockedByIcon) stringResource(R.string.contact_blocked) else null,
                                modifier = Modifier.size(FlowUi.iconSizeSmall),
                                tint = MaterialTheme.colorScheme.error
                            )
                            if (!blockedByIcon) {
                                Spacer(Modifier.width(Space.xs))
                                Text(
                                    stringResource(R.string.contact_blocked),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                /*
                 * КНОПКА ВЫЗОВА — КАК В ЖУРНАЛЕ.
                 *
                 * ── Зачем ──────────────────────────────────────────────────
                 * Из контактов звонят чаще, чем из журнала: туда и заходят
                 * ради этого. А нажатие на строку открывает карточку —
                 * то есть самое частое действие требовало двух шагов.
                 *
                 * Свайп остаётся, но он невидим, и о нём знают не все.
                 *
                 * ── Почему тот же зелёный ──────────────────────────────────
                 * Одно действие должно выглядеть одинаково везде: та же
                 * трубка того же цвета, что в журнале и на кнопке
                 * «Позвонить» в карточке.
                 */
                // 2.9.32 (обзор окон Б11): в режиме выбора контакта трубки нет — касание по строке
                // выбирает, а трубка звонила бы вместо выбора
                if (!pickMode) ActionIconButton(
                    icon = OgnelissIcons.Call,
                    contentDescription = stringResource(R.string.a11y_call_number, contact.displayName),
                    tint = com.ogneliss.dialer.util.LocalCallAvailability.current.callTint(com.ogneliss.dialer.ui.theme.CallGreen),
                    onClick = onCall,
                    onLongClick = onCallLongPress,
                    onLongClickLabel = stringResource(R.string.a11y_choose_sim)
                )

                /*
                 * ЗВЕЗДЫ В СТРОКЕ БОЛЬШЕ НЕТ (1.5.8, обзор интерфейса, У2).
                 *
                 * Была справа у каждого контакта: второй значок рядом
                 * с вызовом. Нажимают её редко, а место и внимание она
                 * занимала в каждой строке — и при длинном имени отнимала
                 * у него ширину. «В избранное» — в карточках долгого
                 * нажатия (быстрое действие) и в карточке контакта;
                 * раздел избранных сверху списка остался.
                 */
            }
        }
    }
}
