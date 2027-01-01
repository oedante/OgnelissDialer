package com.ogneliss.dialer.call

/*
 * Панели экрана вызова: шторка «Отклонить с сообщением», заметка о звонящем,
 * тоновый набор (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import androidx.compose.ui.semantics.contentDescription
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.components.OgnelissTextField
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.util.TagCatalog
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.Dialpad
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.OgnelissDivider
import kotlinx.coroutines.delay

/**
 * ВЫБОР ШАБЛОНА БЫСТРОГО ОТВЕТА.
 *
 * ── Почему шторка, а не диалог ─────────────────────────────────────────────
 * Телефон звонит, и до кнопок по центру экрана не дотянуться одной рукой.
 * Шторка выезжает снизу — прямо под большой палец.
 *
 * ── Про отправку ───────────────────────────────────────────────────────────
 * Сообщение отправляет система через SMS-приложение по умолчанию.
 * Разрешение SEND_SMS приложению не требуется, и запрашивать его
 * в диалере значило бы вызвать те же подозрения, что и микрофон.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReplySheet(
    templates: List<String>,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.ogneliss.dialer.ui.components.sheetContainerColor()) {
        ScaledSheetContent {
            // Лёжа и с крупным шрифтом ответы не помещались: последний был не достать (2.11.14)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.xxl)) {
                com.ogneliss.dialer.ui.components.SheetTitle(stringResource(R.string.quick_reply_title))
                // Ответы — в скруглённой панели, как строки остальных шторок (1.2.2)
                com.ogneliss.dialer.ui.components.SheetGroup {
                    templates.forEachIndexed { index, template ->
                        com.ogneliss.dialer.ui.components.SheetRow(
                            OgnelissIcons.Message,
                            template,
                            onClick = { onSend(template) }
                        )
                        if (index < templates.lastIndex) com.ogneliss.dialer.ui.components.SheetDivider()
                    }
                }
            }
        }
    }
}

/**
 * ПОЛЕ ЗАМЕТКИ НА ЭКРАНЕ ВЫЗОВА.
 *
 * ── Почему без кнопки «Сохранить» ──────────────────────────────────────────
 * Во время разговора внимание занято, и требовать подтверждения —
 * верный способ потерять текст: человек допишет мысль, положит трубку,
 * и заметка исчезнет вместе с экраном.
 *
 * Текст сохраняется сам после паузы в наборе и ещё раз при завершении
 * вызова. Подпись под полем сообщает об этом прямо, чтобы не возникало
 * тревоги «а сохранилось ли».
 *
 * ── Про размер поля ────────────────────────────────────────────────────────
 * Три строки: достаточно для «привезут во вторник после четырёх, звонить
 * Марине», но не настолько много, чтобы поле вытеснило кнопку завершения
 * вызова за пределы экрана.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InCallNoteField(
    text: String,
    onTextChange: (String) -> Unit,
    /** Уже выбранные метки: они могли быть поставлены раньше. */
    selectedTags: Set<String> = emptySet(),
    onToggleTag: (String) -> Unit = {},
    requestFocus: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            // Небольшая пауза: панель ещё выезжает, и запрос фокуса
            // до конца анимации система игнорирует
            kotlinx.coroutines.delay(150)
            runCatching { focusRequester.requestFocus() }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.s)) {
        // Поле — общее (OgnelissTextField, 2.7.0, обзор вида 15.11.2026): было
        // OutlinedTextField с тёмной рамкой, пропущенный при переводе остальных полей
        OgnelissTextField(
            value = text,
            onValueChange = onTextChange,
            placeholder = stringResource(R.string.incall_note_hint),
            singleLine = false,
            /*
             * Поле выше: четыре строки вместо двух.
             *
             * Заметку во время разговора пишут не глядя — собеседник
             * говорит, а взгляд на экране лишь мельком. В двух строках
             * текст начинал прокручиваться внутри поля уже на первой
             * фразе, и написанное уходило из виду.
             *
             * Места на экране вызова достаточно: там кроме портрета
             * и кнопок ничего нет.
             */
            minLines = 4,
            maxLines = 6,
            // Заглавная в начале предложения (08.12.2026): разбор у SentenceKeyboard
            keyboardOptions = com.ogneliss.dialer.ui.components.SentenceKeyboard,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )

        /*
         * МЕТКИ ДОСТУПНЫ И ВО ВРЕМЯ РАЗГОВОРА.
         *
         * ── Зачем ──────────────────────────────────────────────────────────
         * Раньше их можно было поставить только после звонка или
         * из карточки абонента. А самый частый случай — как раз во время:
         * поднял трубку, услышал предложение кредита, отметил «спам»
         * и положил.
         *
         * Одно нажатие вместо «дождаться конца, найти запись, открыть
         * карточку, поставить метку».
         *
         * ── Почему с переносом по строкам ──────────────────────────────────
         * Ряд с прокруткой прятал бы часть меток за краем, а искать
         * их пальцем во время разговора неудобно вдвойне.
         */
        Spacer(Modifier.height(Space.s))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.xxs)
        ) {
            TagCatalog.suggested.forEach { tag ->
                FilterChip(
                    selected = tag.key in selectedTags,
                    onClick = { onToggleTag(tag.key) },
                    // С заглавной — как в карточке, журнале и после звонка
                    label = { Text(stringResource(tag.labelRes).replaceFirstChar { it.titlecase() }) }
                )
            }
        }
        // 2.1.0: без подписи «Сохраняется автоматически» — заметка и так
        // сохраняется сама; пояснения на экране вызова не нужны
    }
}

/** Высота клавиш тонового набора по месту (1.8.1): разбор в CallScreenRules. */
internal fun fittedDtmfKeyHeight(windowHeightDp: Int, reservedDp: Int): Dp =
    CallScreenRules.dtmfKeyHeightDp(windowHeightDp, reservedDp).dp

@Composable
internal fun DtmfPanel(
    entered: String,
    /** Клавиша нажата и отпущена (2.12.4): тон идёт, пока её держат (DtmfTone). */
    onPress: (Char) -> Unit,
    onRelease: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClose: () -> Unit,
    /** Высота клавиш по месту на экране (1.8.1); null — обычная. */
    keyHeight: Dp? = null
) {
    Surface(
        // Клавиши лежат на той же панели, что и кнопки разговора (1.4.0):
        // своя подложка с тоном поверх панели давала третий оттенок серого
        color = PanelColors.key(),
        shape = MaterialTheme.shapes.extraLarge,
        // Над живым фоном — тень и ободок (1.6.0)
        modifier = Modifier
            .fillMaxWidth()
            .ambientEdge(
                LocalControlsOnAmbient.current,
                MaterialTheme.shapes.extraLarge,
                MaterialTheme.colorScheme.outlineVariant
            )
    ) {
        Column(Modifier.padding(vertical = Space.m)) {

            // Поле ввода отделено от клавиш чертой: без разделения
            // непонятно, где заканчивается результат и начинается набор
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    entered.ifEmpty { stringResource(R.string.incall_dtmf_hint) },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (entered.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    // Не помещается — видны последние нажатые, а не первые (2.11.14)
                    overflow = androidx.compose.ui.text.style.TextOverflow.StartEllipsis
                )

                if (entered.isNotEmpty()) {
                    IconButton(onClick = onBackspace) {
                        Icon(
                            OgnelissIcons.Backspace,
                            // Тон уже ушёл в линию: стираем только строку на экране (2.12.4)
                            contentDescription = stringResource(R.string.a11y_dtmf_erase)
                        )
                    }
                }

                IconButton(onClick = onClose) {
                    Icon(
                        OgnelissIcons.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.dialpad_hide)
                    )
                }
            }

            // Тот же разделитель, что везде: своя толщина здесь была
            // заметнее соседних линий на других экранах
            OgnelissDivider()
            Spacer(Modifier.height(Space.s))

            // Та же клавиатура, что на главном экране: одинаковые размеры
            // и одинаковый отклик — переучиваться не приходится
            // Цифра уходит по нажатию, а не по отпусканию (2.12.4): удержание — тот же, но долгий тон
            Dialpad(onDigit = {}, onLongDigit = {}, keyHeight = keyHeight, onKeyDown = onPress, onKeyUp = onRelease)
        }
    }
}
