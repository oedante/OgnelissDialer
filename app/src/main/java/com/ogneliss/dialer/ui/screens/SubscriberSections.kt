package com.ogneliss.dialer.ui.screens

/*
 * РАЗДЕЛЫ СПИСКА КАРТОЧКИ АБОНЕНТА (2.9.20, техдолг, этап 5: вынесены из SubscriberScreen,
 * где были кодом внутри LazyColumn): номера, заметка и метки, другие контакты с этим
 * номером, лента вызовов. Изменяемое состояние приходит объектом State — тела разделов
 * перенесены без правок, читают его там же, где и раньше.
 */

import com.ogneliss.dialer.ui.components.SegmentedChoice
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.ogneliss.dialer.ui.theme.RowIcon
import com.ogneliss.dialer.data.CallLogDateGroup
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.material3.FilledTonalButton
import com.ogneliss.dialer.ui.components.RowDivider
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.ui.components.OgnelissListRow
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.ui.components.OgnelissPanel
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.util.TagCatalog
import java.text.DateFormat
import java.util.Date
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.data.CallLogEntry

/** Несколько номеров у одного абонента: строки номеров, карточки номера по удержанию. (2.9.20: раздел списка SubscriberScreen.) */
internal fun LazyListScope.cardNumbersSection(
    vm: DialerViewModel,
    group: CallLogGroup,
    hiddenNumber: Boolean,
    cardContact: com.ogneliss.dialer.data.Contact?,
    /** Все номера контакта и номера строки журнала (cardNumbersOf, 08.12.2026). */
    numbers: List<String>,
    touchAnchor: com.ogneliss.dialer.ui.components.TouchAnchor,
    numberCardsState: MutableState<NumberCardsTarget?>,
    numberCardsAnchorState: MutableState<Float?>,
    multiSim: Boolean,
    title: String,
    call: CardCall,
    /** Номер, выбранный касанием строки (2.12.4, CardTarget.kt). */
    choices: CardChoices
) {
    var numberCards by numberCardsState
    var numberCardsAnchor by numberCardsAnchorState
    // ── Несколько номеров у одного абонента ────────────────────────
    /*
     * НОМЕРА ПОКАЗЫВАЮТСЯ ВСЕГДА.
     *
     * ══════════════════════════════════════════════════════════════
     * ПОЧЕМУ УСЛОВИЕ УБРАНО
     * ══════════════════════════════════════════════════════════════
     * Раздел показывался только при нескольких номерах —
     * считалось, что единственный и так виден в заголовке.
     *
     * Но заголовок показывает ИМЯ, если контакт известен. У
     * контакта с одним номером номер не показывался нигде:
     * ни сверху, ни в разделе. Чтобы его узнать, приходилось
     * идти в системные контакты.
     *
     * Заодно пропадали кнопки «написать» и «скопировать» —
     * они живут в этом же разделе.
     */
    /*
     * РАЗДЕЛ ОДНОЙ ПАНЕЛЬЮ.
     *
     * Заголовок и номера лежат в общей карточке, а не порознь
     * на фоне экрана: так видно, где раздел начинается
     * и где кончается. Раньше заголовок висел отдельно, номера
     * отдельно — и на длинном экране «Номера» читались как
     * подпись к первому же номеру, а не ко всем.
     */
    if (!hiddenNumber) item {
        OgnelissPanel(title = stringResource(R.string.subscriber_numbers)) {
    /*
     * НОМЕР — КАРТОЧКА С ТРЕМЯ ДЕЙСТВИЯМИ.
     *
     * ══════════════════════════════════════════════════════════
     * ЧТО БЫЛО НЕ ТАК
     * ══════════════════════════════════════════════════════════
     * Строка только звонила. Чтобы написать на второй номер
     * или скопировать его, приходилось возвращаться в журнал
     * и искать нужную запись — а она могла быть за неделю
     * до этого.
     *
     * У человека с рабочим и личным номером это самый частый
     * повод открыть карточку: выбрать, на какой именно
     * звонить. И там же должно быть всё остальное.
     *
     * ── Почему копирование ─────────────────────────────────────
     * Номер часто нужен не для звонка: продиктовать, вставить
     * в заявку, отправить коллеге. Без кнопки его переписывают
     * с экрана, и там ошибаются.
     *
     * ── 1.5.8: строка — кнопка вызова ──────────────────────────
     * Три значка у каждого номера и те же действия в нижней
     * панели — шесть значков на два номера. Теперь касание
     * строки звонит на этот номер (как в системных «Контактах»),
     * справа — только SMS, а копировать, поделиться, отметить
     * и заблокировать — долгим нажатием, карточками
     * (NumberActionCards). Разбор — у NumberRow.
     */
        /*
         * ЛИНИИ МЕЖДУ СТРОКАМИ.
         *
         * ══════════════════════════════════════════════════════════
         * ЗАЧЕМ
         * ══════════════════════════════════════════════════════════
         * Внутри панели строки шли подряд, отличаясь только
         * отступом. Когда у контакта три номера с одинаковыми
         * тремя кнопками справа, глазу не за что зацепиться:
         * получается решётка из одинаковых элементов, и строка
         * теряется при взгляде вскользь.
         *
         * Линия тонкая и только между строками — не над первой
         * и не под последней: там уже есть край панели, и вторая
         * граница рядом выглядит как ошибка вёрстки.
         */
        /*
         * ВСЕ НОМЕРА КОНТАКТА (08.12.2026): было group.numbers — только номера
         * вызовов строки журнала, при неполной группировке — один. Разбор у cardNumbersOf.
         */
        numbers.forEachIndexed { index, number ->
            if (index > 0) RowDivider()

            /*
             * ТИП НОМЕРА ПОД САМИМ НОМЕРОМ.
             *
             * ══════════════════════════════════════════════════
             * ЗАЧЕМ
             * ══════════════════════════════════════════════════
             * У контакта с тремя номерами все три выглядели
             * одинаково, и выбирать приходилось по памяти:
             * какой из них рабочий, а какой домашний.
             * Подпись есть в книге — мы её просто не показывали.
             *
             * Берётся из книги как есть: провайдер сам даёт
             * её на языке системы для стандартных типов
             * («Мобильный», «Рабочий») и отдаёт своё название,
             * если человек завёл собственное.
             *
             * Второй строкой и мелко: при выборе номера
             * читают цифры, а тип — уточнение.
             */
            val bookNumber = cardContact?.numbers
                ?.firstOrNull { sameCardNumber(it.value, number) }
            val label = bookNumber?.label?.takeIf { it.isNotBlank() }
            /*
             * ОСНОВНОЙ НОМЕР (2.11.7, разбор у PrimaryNumber): галочка у номера
             * и «Сделать основным» в карточках по удержанию. Только у номера
             * из книги и только когда номеров в книге больше одного: у
             * единственного выбирать не из чего. «Мой контакт» (id < 0) — без
             * отметки: его номера не в книге.
             */
            val canMarkPrimary = bookNumber != null && cardContact != null &&
                cardContact.id >= 0 && cardContact.numbers.size > 1
            val primary = bookNumber?.primary == true && canMarkPrimary

            /*
             * 2.12.4: номеров несколько — касание строки выбирает номер, звонит трубка слева.
             *
             * СТРОКА НОМЕРА — САМА КНОПКА ВЫЗОВА (1.5.8, обзор, У1).
             * Было: три значка справа (вызов, SMS, копировать),
             * сама строка на касание не отвечала. Разбор — NumberRow.
             */
            NumberRow(
                number = number,
                label = label,
                primary = primary,
                selected = if (numbers.size < 2) null else call.clear && sameCardNumber(number, group.number),
                onSelect = { choices.pick(number) },
                onCall = { vm.call(number, if (sameCardNumber(number, group.number)) call.slot else -1) },
                onSms = { vm.openSms(number) },
                onLongPress = {
                    numberCardsAnchor = touchAnchor.screenY
                    numberCards = NumberCardsTarget(
                        number, label,
                        primaryOf = cardContact?.id?.takeIf { canMarkPrimary },
                        primary = primary,
                        // 2.11.8: мессенджеры этого номера — из книги контакта
                        contactId = cardContact?.id?.takeIf { bookNumber != null && it >= 0 },
                        numbersCount = cardContact?.numbers?.size ?: 0
                    )
                },
                onSmsLongPress = if (multiSim) { { vm.chooseSim(number, DialerViewModel.SimAction.SMS, title) } } else null
            )
        }
        }
    }
}

/** Заметка и метки, напоминание, отметка «спам» / «мошенники». (2.9.20: раздел списка SubscriberScreen.) */
// FlowRow меток — как у SubscriberScreen, откуда раздел вынесен
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.cardNoteSection(
    vm: DialerViewModel,
    group: CallLogGroup,
    hiddenNumber: Boolean,
    cardContact: com.ogneliss.dialer.data.Contact?,
    pendingReminderAtState: MutableState<Long?>,
    reminder: com.ogneliss.dialer.data.RemindersRepository.Reminder?,
    reminderDateFormat: java.text.DateFormat,
    haptics: () -> Unit,
    note: com.ogneliss.dialer.data.NumberNote?,
    spamMark: com.ogneliss.dialer.data.SpamMarkType?,
    showMarkSection: Boolean,
    editingNoteState: MutableState<Boolean>,
    title: String
) {
    var pendingReminderAt by pendingReminderAtState
    var editingNote by editingNoteState
    // ── Заметка и метки ────────────────────────────────────────────
    // Заметка — к номеру; у скрытого номера её не к чему привязать (2.6.0)
    if (!hiddenNumber) item {
        /*
         * Пустая заметка — одна строка (1.3.4, 05.10.2026, задача автора).
         * Было: целая панель с заголовком «Заметка» ради серой
         * надписи «Добавить заметку». Стало: без заголовка — значок
         * заметки, надпись и карандаш в одну строку; заметка есть —
         * прежняя панель с заголовком, текстом и метками.
         */
        val noteEmpty = note?.note.isNullOrBlank() && note?.tags.isNullOrEmpty()
        OgnelissPanel(
            title = if (noteEmpty) null else stringResource(R.string.subscriber_note_section),
            /*
             * ══════════════════════════════════════════════════════
             * ПАНЕЛЬ ЗАМЕТКИ БОЛЬШЕ НЕ ЗАЛИТА ЦВЕТОМ
             * ══════════════════════════════════════════════════════
             * Бирюзовая подложка была единственным цветным пятном
             * на экране карточки. Заметка при этом не важнее
             * номеров, по которым звонят: цвет расставлял
             * внимание не по важности.
             *
             * Правило теперь общее: цвет отмечает, а не заливает.
             * Узнаваемость заметки держит значок — тот же
             * бирюзовый, что в журнале, — а подложка у панели
             * общая, как у остальных разделов.
             */
            color = null,
            icon = if (noteEmpty) null else {
                // Двойные скобки: внешние — блок else, внутренние — лямбда
                // (одинарные вызывали Icon сразу — ошибка сборки 05.10.2026)
                {
                    Icon(
                        OgnelissIcons.StickyNote2,
                        contentDescription = null,
                        // 2.7.0 (обзор вида 15.11.2026): был NoteTeal; значок лишь
                        // обозначает заметку — общий тон строк (RowIcon)
                        tint = RowIcon.tint(),
                        modifier = Modifier.size(FlowUi.iconSizeInline)
                    )
                }
            }
        ) {

        /*
         * ЗАМЕТКА ВЫДЕЛЕНА КАРТОЧКОЙ.
         *
         * ── Что было не так ────────────────────────────────────
         * Строка ничем не отличалась от соседних, и было
         * неясно, что с ней делать: то ли это подпись,
         * то ли поле, то ли просто текст.
         *
         * Рамка и подложка говорят «сюда можно нажать»
         * без лишних слов, а карандаш подтверждает,
         * что нажатие ведёт к правке.
         *
         * ── Метки переносятся по строкам ───────────────────────
         * Раньше стоял Row: при трёх и более метках часть
         * уходила за край экрана, и о них было не догадаться.
         */
        /*
         * Заметка — такая же карточка, как номера.
         *
         * Была OutlinedCard с рамкой, тогда как номера
         * и остальные разделы — Surface с подложкой. Рамка
         * выделяла заметку сильнее, чем она того заслуживает,
         * и выбивалась из списка.
         *
         * Отступы из FlowUi, как везде.
         */
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.action_edit)) { editingNote = true }
        ) {
            /*
             * ВЫСОТА КАК У СТРОКИ НОМЕРА.
             *
             * Заметка в одну строку была заметно ниже соседних
             * карточек с номерами: у тех высоту задают кнопки
             * действий, у заметки — только текст. Разнобой был
             * виден сразу, потому что панели идут одна под другой.
             *
             * Теперь минимум общий, из одной константы: изменится
             * строка номера — изменится и заметка.
             */
            Row(
                Modifier.heightIn(min = NUMBER_ROW_HEIGHT),
                verticalAlignment = Alignment.CenterVertically
            ) {
                    // «Добавить заметку» — как строка сведений: значок цветом акцента,
                    // полного размера, отступ 16 (2.4.0; был мелкий бирюзовый)
                    if (noteEmpty) {
                        Icon(
                            OgnelissIcons.StickyNote2,
                            contentDescription = null,
                            // Обозначение строки — общий тон (RowIcon, 2.7.0), был primary
                            tint = RowIcon.tint()
                        )
                        Spacer(Modifier.width(Space.l))
                    }
                    Text(
                        note?.note?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.subscriber_note_add),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (note?.note.isNullOrBlank()) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        OgnelissIcons.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (!note?.tags.isNullOrEmpty()) {
                    Spacer(Modifier.height(Space.m))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                        verticalArrangement = Arrangement.spacedBy(Space.xs)
                    ) {
                        note.tags.forEach { tagKey ->
                            val labelRes = TagCatalog.labelResFor(tagKey)
                            AssistChip(
                                onClick = { editingNote = true },
                                label = {
                                    Text(
                                        if (labelRes != null) stringResource(labelRes)
                                        else tagKey
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    /*
     * ══════════════════════════════════════════════════════════════
     * ОТМЕТКА — СВОИМ РАЗДЕЛОМ, ОТДЕЛЬНО ОТ ЗАМЕТКИ
     * ══════════════════════════════════════════════════════════════
     * До 1.1.1 «спам» и «мошенники» были фишками внутри заметки,
     * и поставить отметку можно было только через редактор
     * текста. Но отметка — не приписка к заметке, а решение
     * о звонках: при включённой блокировке номер перестаёт
     * звонить. Место ей — своей строкой, на виду.
     *
     * Одна фишка из двух: номер либо спам, либо мошенники.
     * Повторное нажатие на выбранную снимает отметку.
     *
     * Предупреждение под фишками появляется, только когда
     * отметка стоит: пустая строка «при включённой блокировке…»
     * у каждого номера превратилась бы в шум.
     */
    if (showMarkSection) item {
        // 2.7.0: подпись — как у остальных разделов карточки. Был красный
        // значок блокировки перед «Отметка» — единственная подпись со
        // значком в приложении; о чём раздел, говорят сами фишки
        // «Спам» и «Мошенники»
        OgnelissPanel(
            title = stringResource(R.string.spam_mark_section)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                listOf(
                    SpamMarkType.SPAM to R.string.tag_spam,
                    SpamMarkType.FRAUD to R.string.tag_fraud
                ).forEach { (type, labelRes) ->
                    val selected = spamMark == type
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics()
                            vm.setSpamMark(group.e164, if (selected) null else type)
                        },
                        // С заглавной: в журнале и на экране вызова та же
                        // отметка пишется «Спам», а здесь строчными
                        // выглядела как другая надпись
                        label = { Text(stringResource(labelRes).replaceFirstChar { it.titlecase() }) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    OgnelissIcons.Report,
                                    contentDescription = null,
                                    modifier = Modifier.size(FlowUi.iconSizeInline),
                                    tint = MaterialTheme.colorScheme.danger
                                )
                            }
                        } else null,
                        shape = MaterialTheme.shapes.small
                    )
                }
            }

            // 2.1.0: без пояснения «при блокировке спама номер перестанет
            // звонить» под отметкой — правило автора 07.11.2026
        }
    }

    /*
     * ── СВЕДЕНИЯ ИЗ КНИГИ: ПОЧТА И ДАТЫ ────────────────────────────
     *
     * Раздел появляется, только если есть что показать. Пустая
     * панель «Почта: —» не сообщает ничего и отодвигает вниз
     * историю, ради которой карточку чаще всего и открывают.
     *
     * Данные читаются из телефонной книги и здесь не правятся:
     * менять их нужно там, где они хранятся, иначе появится
     * второй источник правды. Для этого в шапке есть
     * «Изменить контакт».
     */
    cardContact?.let { contact ->
        val hasDetails = contact.emails.isNotEmpty() || contact.events.isNotEmpty()
        if (hasDetails) {
            item {
                OgnelissPanel(title = stringResource(R.string.subscriber_details)) {
                    contact.emails.forEachIndexed { index, email ->
                        if (index > 0) RowDivider()
                        /*
                         * Было (до 1.3.2): только нажатие на всю строку
                         * открывало почту; скопировать адрес было нельзя.
                         * Стало (1.3.2, 01.10.2026): справа те же кнопки,
                         * что у номеров, — «Написать» и «Скопировать».
                         * Нажатие на строку оставлено: к нему привыкли.
                         */
                        DetailRow(
                            icon = OgnelissIcons.Email,
                            value = email,
                            label = null,
                            onClick = { vm.openEmail(email) }
                        ) {
                            NumberAction(
                                OgnelissIcons.Send,
                                R.string.action_write_email
                            ) {
                                vm.openEmail(email)
                            }
                            NumberAction(
                                OgnelissIcons.ContentCopy,
                                R.string.action_copy_email
                            ) {
                                // Отклик — вибрацией, без сообщения (2.1.0, разбор у copyNumber)
                                haptics()
                                vm.copyEmail(email)
                            }
                        }
                    }

                    contact.events.forEachIndexed { index, event ->
                        // Линия и перед первой датой, если выше
                        // была почта: это разные виды сведений
                        if (index > 0 || contact.emails.isNotEmpty()) {
                            RowDivider()
                        }
                        DetailRow(
                            icon = OgnelissIcons.Cake,
                            value = event.date,
                            label = event.label,
                            onClick = null
                        )
                    }
                }
            }
        }
    }

    /*
     * ── НАПОМИНАНИЕ ────────────────────────────────────────────────
     *
     * Сразу после заметки: и то, и другое — то, что человек
     * добавил сам, в отличие от номеров и истории, которые
     * пришли из системы.
     *
     * Блок появляется, только когда напоминание есть. Пустая
     * панель «напоминаний нет» ничего не сообщала бы: поставить
     * напоминание можно кнопкой в шапке, и дублировать её здесь
     * незачем.
     */
    reminder?.let { active ->
        item {
            OgnelissPanel(title = stringResource(R.string.reminder_dialog_title)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = NUMBER_ROW_HEIGHT),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        OgnelissIcons.Alarm,
                        contentDescription = null,
                        // Обозначение строки «Напоминание» — общий тон (RowIcon, 2.7.0), был primary
                        tint = RowIcon.tint()
                    )
                    Spacer(Modifier.width(Space.m))
                    Column(Modifier.weight(1f)) {
                        Text(
                            reminderDateFormat.format(
                                java.util.Date(active.atMillis)
                            ),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        /*
                         * Сколько осталось — второй строкой.
                         *
                         * Дата отвечает «когда», остаток — «скоро
                         * ли». Второе человек считает в уме
                         * каждый раз, когда видит только дату.
                         */
                        Text(
                            remainingLabel(active.remainingMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    TextButton(onClick = { pendingReminderAt = active.atMillis }) {
                        Text(stringResource(R.string.action_edit))
                    }
                    TextButton(
                        onClick = {
                            haptics()
                            vm.cancelReminder(group.number)
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text(stringResource(R.string.action_delete))
                    }
                }
            }
        }
    }
}

/** Другие контакты с этим номером. (2.9.20: раздел списка SubscriberScreen.) */
internal fun LazyListScope.cardSameNumberSection(
    vm: DialerViewModel,
    knownContactId: Long?,
    sameNumberContacts: List<com.ogneliss.dialer.data.Contact>
) {
    // ── Другие контакты с этим номером ─────────────────────────────
    if (sameNumberContacts.size > 1) {
        item {
            /*
             * Список, а не предложение объединить.
             *
             * Объединение контактов — операция провайдера, и делать
             * её за человека нельзя: он мог завести две записи
             * намеренно, например рабочую и личную с разными
             * мелодиями.
             *
             * Показываем, что есть, и даём открыть каждую. Решение
             * остаётся за ним, а объединить он может в системном
             * приложении контактов — там для этого есть всё.
             */
            SectionHeader(stringResource(R.string.subscriber_same_number))

            sameNumberContacts.forEach { contact ->
                OgnelissListRow(
                    headline = contact.displayName,
                    // Пометка только у того, чьё имя стоит в шапке:
                    // у остальных строка чистая
                    supporting = stringResource(R.string.subscriber_shown_here)
                        .takeIf { contact.id == knownContactId },
                    leading = {
                        Icon(OgnelissIcons.Person, contentDescription = null)
                    },
                    onClick = { vm.editContact(contact.id) }
                )
            }
        }
    }
}

/** Лента вызовов и SMS: фильтр, дни, «Показать ещё». (2.9.20: раздел списка SubscriberScreen.) */
internal fun LazyListScope.cardHistorySection(
    vm: DialerViewModel,
    state: UiState,
    historyNumbers: List<String>,
    historyState: State<List<CallLogEntry>>,
    smsHistoryState: State<List<com.ogneliss.dialer.sms.Message>>,
    historyFilterState: MutableState<HistoryFilter>,
    /** Только звонки и SMS выбранного номера (2.12.4). */
    historyOneNumberState: MutableState<Boolean>,
    timeline: List<HistoryItem>,
    historyExpandedState: MutableState<Boolean>,
    callSlots: HashMap<String?, Int?>
) {
    var historyFilter by historyFilterState
    var historyExpanded by historyExpandedState
    val history by historyState
    val smsHistory by smsHistoryState
    // ── Лента вызовов ──────────────────────────────────────────────
    /*
     * ИСТОРИЯ — ЗАГОЛОВОК ПАНЕЛИ, НО НЕ ОДНА ПАНЕЛЬ.
     *
     * У номеров и заметки раздел целиком лежит в одной карточке:
     * их единицы. С историей так нельзя — в ней бывает и триста
     * записей, а всё содержимое одной панели пришлось бы держать
     * в одном элементе списка, без переиспользования строк.
     * На таком экране прокрутка начинает заикаться.
     *
     * Поэтому здесь заголовок панели, а строки идут отдельными
     * элементами того же цвета: визуально это тот же раздел,
     * но LazyColumn переиспользует строки как обычно.
     */
    /*
     * Подпись — только когда есть что показать (2.7.1, галерея).
     * Было: у контакта без звонков и SMS «История» стояла над пустым
     * местом. Флаг «загружено» не нужен: пока лента грузится, подписи
     * нет, и она появляется вместе с записями — как и сами записи.
     * Обратного мигания («История» и сразу пусто) так не бывает.
     * Открыли из журнала — group.entries уже есть, подпись сразу.
     */
    if (history.isNotEmpty() || smsHistory.isNotEmpty()) {
        item(key = "history_header") { SectionPanelHeader(stringResource(R.string.subscriber_history)) }
    }
    // Фильтр — только когда есть и звонки, и SMS: иначе выбирать не из чего
    val bothKinds = history.isNotEmpty() && smsHistory.isNotEmpty()
    val manyNumbers = historyNumbers.size > 1 && (history.isNotEmpty() || smsHistory.isNotEmpty())
    if (bothKinds || manyNumbers) {
        item(key = "history_filter") {
            if (bothKinds) HistorySegments(numbers = false, historyFilter.ordinal) { historyFilter = HistoryFilter.entries[it] }
            if (manyNumbers) HistorySegments(numbers = true, if (historyOneNumberState.value) 1 else 0) { historyOneNumberState.value = it == 1 }
        }
    }
    /*
     * ИСТОРИЯ ПОКАЗЫВАЕТСЯ ЧАСТИЧНО.
     *
     * ── Зачем ──────────────────────────────────────────────────────
     * У человека, с которым общаются часто, история занимает
     * десятки экранов. Всё, что под ней — выгрузка, заметка,
     * другие контакты, — оказывается недосягаемым: чтобы
     * добраться, нужно прокрутить весь список.
     *
     * Четырёх последних хватает, чтобы понять, когда общались
     * в последний раз. Остальное раскрывается по нажатию.
     */
    val visibleHistory = if (historyExpanded) timeline
    else timeline.take(FlowUi.COLLAPSED_HISTORY)

    /*
     * Группы по датам, как в журнале (1.3.4, 05.10.2026): заголовок
     * «Сегодня», «Вчера», «На этой неделе» — тот же LetterHeader,
     * деление — CallLogDateGroup.of, общий с журналом.
     */
    visibleHistory.groupBy { CallLogDateGroup.of(it.date) }.forEach { (bucket, entriesInBucket) ->
        item(key = "history_${bucket.ordinal}") {
            // Ступенью ниже раздела (1.8.4): разбор у HistoryDateCaption
            HistoryDateCaption(stringResource(dateGroupLabel(bucket)))
        }
        itemsIndexed(entriesInBucket, key = { _, item -> item.key }) { index, item ->
            /*
             * История — та же решётка из похожих строк: значок,
             * дата, длительность. Линии между ними нужны по той же
             * причине, что и у номеров.
             *
             * Первая строка без линии: над ней заголовок раздела.
             */
            /*
             * ══════════════════════════════════════════════════════════
             * ИСТОРИЯ ВЫГЛЯДИТ КАК ОСТАЛЬНЫЕ ПАНЕЛИ КАРТОЧКИ
             * ══════════════════════════════════════════════════════════
             * 1.5.3: снова во всю ширину — вся карточка теперь сплошной
             * список (макет B), и панели над историей тоже во всю ширину.
             * Ниже — история решения 1.3.x.
             *
             * Строки истории шли во всю ширину экрана, с подложкой
             * от края до края и без скруглений, — а «Номера»,
             * «Заметка» и «Сведения» над ними стоят панелями
             * с полями и скруглёнными углами. Из-за этого низ карточки
             * выглядел приклеенным к чужому экрану.
             *
             * Теперь список — одна панель: поля по бокам те же,
             * что у соседей, верхние углы скруглены у первой строки,
             * нижние — у последней. Кнопка «Показать ещё» идёт ниже
             * и панель не продолжает: это действие, а не запись.
             *
             * ⚠️ Углы считаются по позиции в списке, а не рисуются
             * панелью вокруг: история — это элементы LazyColumn,
             * и обернуть их одним контейнером значило бы собирать
             * все двести записей сразу.
             */

            // 1.5.6: карточка группы, как в настройках Mail — строки одного
            // дня под полосой даты; линия между ними, но не над первой
            // (GroupedRow сам решает по месту в группе)
            GroupedRow(
                GroupPosition.of(index, entriesInBucket.size),
                dividerStart = Space.l
            ) {
                val timeOnly = bucket == CallLogDateGroup.TODAY || bucket == CallLogDateGroup.YESTERDAY
                when (item) {
                    is HistoryItem.Call -> CallHistoryRow(
                        item.entry,
                        showNumber = historyNumbers.size > 1,
                        timeOnly = timeOnly,
                        // 2.1.3: через какую SIM (при двух и больше)
                        simSlot = callSlots.getOrPut(item.entry.phoneAccountId) {
                            vm.simSlotForAccount(item.entry.phoneAccountId)
                        }
                    )
                    is HistoryItem.Sms -> SmsHistoryRow(
                        item.message,
                        showNumber = historyNumbers.size > 1,
                        timeOnly = timeOnly,
                        simSlot = item.message.subId?.takeIf { state.sims.size > 1 }
                            ?.let { id -> state.sims.firstOrNull { it.subscriptionId == id }?.slotIndex },
                        onOpen = { vm.openSms(item.message.address) }
                    )
                }
            }
        }
    }

    /*
     * Кнопка разворачивания истории.
     *
     * Без неё записи старше четырёх недоступны вовсе: список
     * обрезан, а способа увидеть остальное нет.
     *
     * Число в подписи не случайно: видно, сколько ещё есть,
     * и стоит ли разворачивать — при трёх записях это одно
     * решение, при двухстах другое.
     */
    if (timeline.size > FlowUi.COLLAPSED_HISTORY) {
        item {
            /*
             * Кнопка, а не ссылка.
             *
             * TextButton читается как ссылка: текст без границ,
             * и непонятно, что по нему нажимают. FilledTonalButton
             * говорит это формой — не притягивая внимания
             * сильнее, чем заслуживает второстепенное действие.
             */
            FilledTonalButton(
                onClick = { historyExpanded = !historyExpanded },
                /*
                 * Отступы сверху и снизу.
                 *
                 * Был только боковой, и кнопка прилипала
                 * к последней строке истории сверху и к краю
                 * экрана снизу: выглядело так, будто список
                 * обрезали посередине.
                 *
                 * Снизу больше, чем сверху: под кнопкой конец
                 * прокрутки, и на телефонах с жестовой навигацией
                 * полоса жеста проходит вплотную к нижнему краю.
                 */
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = FlowUi.screenPadding,
                        end = FlowUi.screenPadding,
                        top = Space.m,
                        bottom = Space.xl
                    )
                    .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            ) {
                Text(
                    if (historyExpanded) {
                        stringResource(R.string.history_collapse)
                    } else {
                        stringResource(
                            R.string.history_expand,
                            timeline.size - FlowUi.COLLAPSED_HISTORY
                        )
                    }
                )
                // Стрелка вплотную к тексту читалась как часть
                // подписи: «Показать ещё 249˅»
                Spacer(Modifier.width(Space.s))
                Icon(
                    if (historyExpanded) OgnelissIcons.ExpandLess
                    else OgnelissIcons.ExpandMore,
                    contentDescription = null
                )
            }
        }
    }
}

/**
 * Отбор истории карточки: «Все · Звонки · SMS» (2.1.0), а с [numbers] — «Все номера · Выбранный»
 * (2.12.4). Один из нескольких — сегментами, как везде в приложении (Б16); фишки — для отбора
 * нескольких.
 */
@Composable
private fun HistorySegments(numbers: Boolean, current: Int, onSelect: (Int) -> Unit) {
    val labels = if (numbers) NUMBER_LABELS else KIND_LABELS
    Row(
        Modifier.fillMaxWidth().padding(horizontal = FlowUi.screenPadding, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.s)
    ) {
        SegmentedChoice(
            options = labels, selected = labels[current],
            onSelect = { onSelect(labels.indexOf(it)) }, label = { stringResource(it) }
        )
    }
}

/** По порядку [HistoryFilter]. */
private val KIND_LABELS = listOf(R.string.history_filter_all, R.string.history_filter_calls, R.string.nav_messages)
private val NUMBER_LABELS = listOf(R.string.history_numbers_all, R.string.history_number_selected)
