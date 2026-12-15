package com.ogneliss.dialer.ui.components

import com.ogneliss.dialer.ui.theme.Space

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.LocalPageTone
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.PageTone
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.ogneliss.dialer.ui.theme.Dimens
import com.ogneliss.dialer.ui.theme.FlowUi

/**
 * ГРУППА ДЕЙСТВИЙ В ШТОРКЕ — КАК ГРУППА НАСТРОЕК (1.6.1).
 *
 * Автор, 23.10 (снимки меню «Ещё» и «Фильтры»): «панель „Ещё“ и „Фильтры“
 * изменил в соответствии с UI всего приложения». Было (1.5.3–1.6.0):
 * белая шторка, подписи групп заглавными и тонкие линии между группами —
 * единственное место приложения, где группы не были карточками. Настройки,
 * карточка контакта, «Вопросы и ответы» устроены иначе: серо-голубая
 * страница, скруглённая полоса с подписью, под ней белая карточка
 * со строками.
 *
 * Стало так же: шторка — цвета страницы настроек ([sheetContainerColor]),
 * группа — SettingsGroup с видом TINTED: полоса [title] и карточка;
 * без подписи — только карточка. Строки внутри разделены линией от начала
 * текста ([SheetDivider]).
 *
 * Это шторки действий («Ещё», меню карточки). Фильтры устроены как журнал —
 * [ListSheetGroup] (автор, 23.10: «фильтры сделаем как в журнале»).
 *
 * [first] оставлен ради совместимости вызовов: отступ над первой группой
 * теперь даёт сама полоса.
 *
 * История: 1.2.1–1.5.0 — скруглённые панели; 1.5.1–1.5.2 — белые группы
 * с рамкой на серой шторке (макет A); 1.5.3–1.6.0 — сплошной список.
 */
@Composable
fun SheetGroup(
    title: String? = null,
    @Suppress("UNUSED_PARAMETER") first: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalPageTone provides PageTone.TINTED) {
        // Шторка из карточки контакта — своё окно на своём фоне: карточки в ней не стеклянные
        // (2.10.6). Отдельным провайдером: два значения в одном — массив, неустойчивый аргумент
        CompositionLocalProvider(LocalCardGlass provides null) {
            SettingsGroup(title = title, content = content)
        }
    }
}

/** Фон шторки с группами — страница настроек (1.6.1): на ней видны белые карточки. */
@Composable
fun sheetContainerColor(): Color = OgnelissTheme.pageColor(PageTone.TINTED)

/**
 * ГРУППА ШТОРКИ ФИЛЬТРОВ — КАК РАЗДЕЛ ЖУРНАЛА (1.6.1).
 *
 * Автор, 23.10, по снимку «Фильтров» журнала: «Давай фильтры сделаем как
 * в журнале». Фильтры отбирают список — журнал, контакты, напоминания, —
 * поэтому и выглядят как список: белая страница ([listSheetContainerColor]),
 * группа — та же скруглённая полоса с подписью, что «СЕГОДНЯ» и «ВЧЕРА»
 * над записями («ТИП ВЫЗОВА», «ПЕРИОД»), содержимое — под ней прямо
 * на странице, без карточки; строки — во всю ширину, линии между ними
 * от начала текста ([SheetDivider]).
 *
 * Шторки действий («Ещё», меню карточки) — [SheetGroup], как настройки.
 */
@Composable
fun ListSheetGroup(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalPageTone provides PageTone.LIST) {
        Column(Modifier.fillMaxWidth()) {
            title?.let { SectionBand(it) }
            content()
        }
    }
}

/** Фон шторки фильтров — страница журнала (1.6.1). */
@Composable
fun listSheetContainerColor(): Color = OgnelissTheme.pageColor(PageTone.LIST)

/**
 * Разделитель между строками группы шторки — от начала текста, после
 * значка (16 + 24 + 16 dp), как в настройках. С 1.5.3 по 1.6.0 строки
 * не делились (сплошной список), вызов ничего не рисовал.
 */
@Composable
fun SheetDivider() = RowDivider(Modifier.padding(start = SHEET_TEXT_START))

private val SHEET_TEXT_START = 56.dp

/**
 * Строка действия в шторке.
 *
 * color — цвет значка и подписи: null — обычный, красный — для
 * необратимых действий, зелёный — для «снять блокировку».
 * supporting — вторая строка (например, заданный свой номер).
 */
@Composable
fun SheetRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    color: Color? = null,
    iconTint: Color? = null,
    supporting: String? = null,
    /**
     * Строка стоит в шторке сама по себе, вне SheetGroup (например,
     * красное «Очистить журнал» внизу). Тогда ей нужен тот же отступ
     * от края, что у панелей групп, — иначе её значок и подпись
     * прижимаются к краю шторки левее всех остальных строк.
     */
    standalone: Boolean = false,
    /** Долгое нажатие (1.8.0): у SMS в «Написать» — выбор SIM; null — только касание. */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    /** Фото вместо значка (свой контакт в меню, 2.0.0); null — значок. */
    photoUri: String? = null
) {
    val textColor = color ?: MaterialTheme.colorScheme.onSurface
    ListItem(
        leadingContent = {
            if (!photoUri.isNullOrBlank()) {
                RowAvatar(photoUri, size = SHEET_PHOTO)
            } else {
                Icon(icon, contentDescription = null, tint = iconTint ?: color ?: MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        /*
         * Размер текста — как строки журнала и контактов (2.0.0): было
         * bodyLarge (17 sp), и меню выглядело крупнее экрана под ним.
         */
        headlineContent = { Text(label, color = textColor, style = MaterialTheme.typography.bodyMedium) },
        supportingContent = supporting?.let {
            { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .then(
                if (standalone) {
                    Modifier
                        .padding(horizontal = FlowUi.screenPadding, vertical = Space.xs)
                        // Отклик нажатия — в пределах скругления, как у панелей
                        .clip(MaterialTheme.shapes.large)
                } else Modifier
            )
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickableCompat(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
    )
}

/**
 * Строка шторки с переключателем (1.3.4, 04.10.2026).
 *
 * Для действий-«состояний»: «Отправлять вызовы на голосовую почту» было
 * обычной строкой — не видно, включено ли, и выключить было нельзя.
 * Нажатие по всей строке переключает; переключатель лишь показывает
 * состояние (onCheckedChange = null), чтобы TalkBack читал строку
 * одним элементом с состоянием.
 */
@Composable
fun SheetSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit
) {
    ListItem(
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        headlineContent = { Text(label) },
        trailingContent = {
            androidx.compose.material3.Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = onToggle
            )
    )
}

/**
 * СТРОКА С ФЛАЖКОМ — несколько вариантов сразу (2.9.36, «Адресные книги» в фильтре
 * контактов). Форма — как у [SheetChoiceRow]: флажок на месте кружка, подпись, число
 * справа. Число — справочное (сколько контактов в книге), поэтому цветом подписи,
 * а не акцента. Нажатие по всей строке; TalkBack читает строку одним элементом
 * с состоянием (toggleable + Role.Checkbox).
 */
@Composable
fun SheetCheckRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    count: Int = 0,
    /** false — снять нельзя (последняя видимая книга): иначе список стал бы пустым. */
    enabled: Boolean = true
) {
    ListItem(
        leadingContent = { androidx.compose.material3.Checkbox(checked = checked, onCheckedChange = null, enabled = enabled) },
        headlineContent = {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        },
        trailingContent = if (count > 0) {
            {
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else null,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = androidx.compose.ui.semantics.Role.Checkbox,
                onValueChange = onToggle
            )
    )
}

/**
 * Строка выбора одного варианта из нескольких — для шторок фильтров.
 * Внутри SheetGroup, как строки действий: одна форма для всех шторок.
 *
 * 2.7.0 (обзор вида 15.11.2026): строка стала общей и для шторок выбора
 * настроек (язык, тема, плотность и т. д.), поэтому добавлены [supporting]
 * (пояснение под вариантом), [labelFont] (вариант «Шрифта» показан своим
 * шрифтом) и роль RadioButton вместо простого нажатия: TalkBack сообщает
 * «выбрано» / «не выбрано» на всей строке, как в прежнем диалоге
 * (`selectable` + Role.RadioButton).
 */
@Composable
fun SheetChoiceRow(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    supporting: String? = null,
    labelFont: androidx.compose.ui.text.font.FontFamily? = null,
    /** Образец перед подписью (кружок цвета темы, 2.7.0); null — только подпись. */
    swatch: (@Composable () -> Unit)? = null,
    /**
     * Число справа (2.9.36): непрочитанные в папке SMS — как было у папок в «Меню».
     * 0 — без числа: всего строк человеку не нужно, только то, что требует внимания.
     */
    count: Int = 0
) {
    ListItem(
        leadingContent = { androidx.compose.material3.RadioButton(selected = selected, onClick = null) },
        headlineContent = {
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (swatch != null) {
                    swatch()
                    androidx.compose.foundation.layout.Spacer(Modifier.width(Space.m))
                }
                Text(
                    label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = labelFont ?: MaterialTheme.typography.bodyLarge.fontFamily
                    )
                )
            }
        },
        supportingContent = supporting?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = labelFont ?: MaterialTheme.typography.bodyMedium.fontFamily
                    )
                )
            }
        },
        trailingContent = if (count > 0) {
            {
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else null,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .selectable(
                selected = selected,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = onClick
            )
    )
}

/** Фото в строке шторки — размером со значок с запасом. */
private val SHEET_PHOTO = 28.dp

/**
 * ЗАГОЛОВОК ОКНА — ОДИН НА ВСЕ ШТОРКИ (2.4.0, единый вид).
 *
 * Автор, 12.11.2026: «в разных окнах, панелях, выпадающих списках разные
 * размеры шрифтов… как будто приложение сшито из разных кусков». Заголовки
 * шторок были titleMedium, titleLarge и headlineSmall с тремя разными полями.
 * Теперь — titleMedium (как у OgnelissDialog и карточек действий), поля —
 * поля шторки; справа — необязательное действие («Сбросить»).
 */
@Composable
fun SheetTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    androidx.compose.foundation.layout.Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            .padding(horizontal = FlowUi.sheetPadding),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                // Заголовок окна — «заголовок» для TalkBack: переход по заголовкам находит его
                .semantics { heading() }
        )
        trailing?.invoke()
    }
}
