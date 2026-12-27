package com.ogneliss.dialer.ui.components

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.draw.alpha
import com.ogneliss.dialer.ui.theme.RowIcon
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.Dimens

/**
 * ЭЛЕМЕНТЫ ЭКРАНОВ НАСТРОЕК.
 *
 * Все виджеты здесь построены с оглядкой на доступность:
 *
 * • Минимальная высота строки — 48 dp (Dimens.MIN_TOUCH_TARGET).
 *   Требование Material Design и WCAG. Меньшая цель промахивается
 *   при тряске, в перчатках и при треморе.
 *
 * • Нажатие обрабатывается на ВСЕЙ строке, а не только на переключателе.
 *   Попасть пальцем в Switch шириной 32 dp гораздо труднее, чем в строку.
 *
 * • У составных элементов задана `mergeDescendants` — TalkBack прочитает
 *   строку целиком одной фразой («Крупные кнопки, включено»), а не будет
 *   перебирать заголовок, описание и переключатель по отдельности.
 *
 * • Состояние переключателя объявлено через `stateDescription`, иначе
 *   незрячий пользователь услышит «переключатель», но не узнает, включён ли он.
 */

/** Карточка категории на главном экране настроек. */
@Composable
fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    summary: String,
    /** Открыт справа (планшет, 2.11.14): без отметки было не видно, чей это раздел. */
    selected: Boolean = false,
    onClick: () -> Unit
) {

    OgnelissListRow(
        headline = title,
        supporting = summary,
        leading = {
            // contentDescription = null: иконка декоративна, смысл несёт заголовок.
            // Озвучивать её отдельно значило бы дублировать текст для TalkBack.
            // Тон значка строки — общий (RowIcon, 2.7.0): было primary (синий), в «Меню» и шторках — серый
            Icon(icon, contentDescription = null, tint = RowIcon.tint())
        },
        trailing = {
            Icon(OgnelissIcons.KeyboardArrowRight, contentDescription = null)
        },
        onClick = onClick,
        /*
         * Строка для чтения с экрана — одним элементом. Своей подписи нет (2.11.14):
         * «Открыть раздел …» заменяло описание раздела, и TalkBack его не читал.
         */
        modifier = Modifier
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (selected) this.selected = true
            }
    )
}

/**
 * Строка-переключатель.
 *
 * @param dangerous настройка с неочевидными последствиями — подсвечивается
 *        и требует подтверждения при ВКЛЮЧЕНИИ (выключить можно свободно:
 *        возврат к безопасному состоянию подтверждать незачем).
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    summary: String?,
    checked: Boolean,
    dangerous: Boolean = false,
    /** Значение отличается от исходного — точка после заголовка (1.5.8). */
    changed: Boolean = false,
    /** Значок слева, цветом акцента — как в настройках Ogneliss Mail (2.2.2). */
    icon: ImageVector? = null,
    /** Действует ли сейчас: главный пункт выключен — строка погашена (2.11.14). */
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    val stateText = stringResource(
        if (checked) R.string.a11y_setting_on else R.string.a11y_setting_off
    )
    /*
     * ВКЛЮЧЁННАЯ ОПАСНАЯ — КРАСНОЙ СТРОКОЙ (2.8.6, автор об «Отключить
     * уведомления SMS»: «с предупреждением на красном фоне или с красным
     * треугольником»). Треугольник у опасных был и раньше; теперь, пока
     * настройка включена, вся строка — на errorContainer, текст и значок —
     * его цветом. Видно и через месяц, кто и почему не получает уведомлений
     * (или звонков от незнакомых — «Блокировать не из контактов» так же).
     */
    val alert = dangerous && checked
    val alertText = MaterialTheme.colorScheme.onErrorContainer

    OgnelissRowLayout(
        headline = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                // weight(fill = false): заголовок в две строки не вытесняет точку «изменено» (2.8.6)
                val titleModifier = Modifier.weight(1f, fill = false)
                if (alert) Text(title, titleModifier, color = alertText) else Text(title, titleModifier)
                // Треугольник — после названия (2.11.14): перед ним он сдвигал его с общей линии
                if (dangerous) {
                    Spacer(Modifier.width(Space.s))
                    Icon(
                        OgnelissIcons.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(FlowUi.iconSizeInline)
                    )
                }
                if (changed) ChangedDot()
            }
        },
        supporting = summary?.let { { if (alert) Text(it, color = alertText) else Text(it) } },
        leading = icon?.let { { SettingLeadingIcon(it, if (alert) MaterialTheme.colorScheme.error else null) } },
        trailing = {
            // null: нажатие ловит вся строка, отдельная цель не нужна
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        },
        /*
         * Заголовок — не текст, а строка со значком предупреждения
         * у опасных настроек; раскладка — общая (OgnelissRowLayout,
         * плотность как в почте, 1.8.4).
         */
        modifier = Modifier
            .then(if (alert) Modifier.background(MaterialTheme.colorScheme.errorContainer) else Modifier)
            .dimmedIf(!enabled)
            .toggleableRow(checked, stateText, enabled) { onChange(!checked) }
    )
}

/** Строка выбора: показывает текущее значение, открывает диалог. */
@Composable
fun SettingsChoiceRow(
    title: String,
    currentValue: String,
    /** Значение отличается от исходного — точка после заголовка (1.5.8). */
    changed: Boolean = false,
    icon: ImageVector? = null,
    /** Действует ли сейчас — разбор у [SettingsSwitchRow]. */
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    if (!changed) {
        OgnelissListRow(
            headline = title,
            supporting = currentValue,
            leading = icon?.let { { SettingLeadingIcon(it) } },
            onClick = if (enabled) onClick else null,
            modifier = Modifier.dimmedIf(!enabled).semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
            }
        )
        return
    }
    // С отметкой — заголовок строкой со значком, как у переключателя
    OgnelissRowLayout(
        headline = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title)
                ChangedDot()
            }
        },
        supporting = { Text(currentValue) },
        leading = icon?.let { { SettingLeadingIcon(it) } },
        modifier = Modifier
            .dimmedIf(!enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics(mergeDescendants = true) { role = Role.Button }
    )
}

/**
 * ОТМЕТКА «ИЗМЕНЕНО» (1.5.8, обзор интерфейса, У7).
 *
 * Точка цвета акцента после заголовка — у настройки, которая отличается
 * от исходного значения. Видно, что вернёт «Вернуть как было» внизу
 * раздела, и что в нём вообще трогали. Для TalkBack — слово «изменено»
 * в описании строки.
 */
@Composable
fun ChangedDot(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.a11y_setting_changed)
    Box(
        modifier
            .padding(start = Space.s)
            .size(CHANGED_DOT)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .semantics { contentDescription = label }
    )
}

private val CHANGED_DOT = 6.dp

/**
 * Строка-действие: экспорт, очистка, переход.
 *
 * [opensScreen] (2.9.38, обзор Б21): строка открывает экран внутри приложения
 * («Правила номеров», «Быстрый набор», «Разрешения») — справа «›», как
 * у карточек разделов. Было: переход выглядел так же, как действие на месте
 * («Сохранить журнал», «Удалить всё»), и человек не знал, что нажатие
 * уведёт его со страницы. Без «›» — действие на месте, окно или другое
 * приложение (браузер, системные настройки).
 *
 * [onClick] = null — строка только со сведениями («Версия» не из Google Play).
 */
@Composable
fun SettingsActionRow(
    title: String,
    summary: String?,
    dangerous: Boolean = false,
    icon: ImageVector? = null,
    opensScreen: Boolean = false,
    onClick: (() -> Unit)?
) {
    OgnelissListRow(
        headline = title,
        supporting = summary,
        // У разрушительного действия и значок красный — как заголовок
        leading = icon?.let { { SettingLeadingIcon(it, if (dangerous) MaterialTheme.colorScheme.danger else null) } },
        trailing = if (opensScreen) {
            { Icon(OgnelissIcons.KeyboardArrowRight, contentDescription = null) }
        } else {
            null
        },
        // Красный у разрушительных действий — тот же цвет, что
        // у блокировки: разбор в Color.kt
        headlineColor = if (dangerous) MaterialTheme.colorScheme.danger else null,
        onClick = onClick,
        modifier = if (onClick != null) {
            Modifier.semantics(mergeDescendants = true) { role = Role.Button }
        } else {
            Modifier.semantics(mergeDescendants = true) {}
        }
    )
}

@Composable
fun DangerousSettingDialog(
    title: String,
    explanation: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** Кнопка согласия: «Включить»; у «Отключить уведомления SMS» — «Отключить» (2.8.6). */
    confirmText: String = stringResource(R.string.confirm_enable),
    /** Необратимое (сброс настроек) — кнопка цветом ошибки (2.11.14). */
    destructive: Boolean = false
) {
    /*
     * Общий контейнер приложения.
     *
     * Значок предупреждения переехал из шапки в текст: у OgnelissDialog
     * отдельного места под значок нет, а терять его нельзя — это
     * подтверждение опасной настройки, и треугольник читается раньше
     * заголовка.
     */
    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = title,
        content = {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    OgnelissIcons.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.width(Space.m))
                Text(explanation)
            }
        },
        confirmButton = {
            DialogConfirmButton(confirmText, onClick = { onConfirm(); onDismiss() }, destructive = destructive)
        },
        dismissButton = {
            DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        }
    )
}

/** Погашенная строка: пункт сейчас не действует. Прозрачность — как у недоступного в Material. */
internal fun Modifier.dimmedIf(dim: Boolean): Modifier = if (dim) alpha(DIMMED_ALPHA) else this

private const val DIMMED_ALPHA = 0.38f

/**
 * Модификатор строки-переключателя.
 * Вынесен отдельно, потому что комбинация toggleable + семантика
 * повторяется и легко ошибиться, потеряв озвучивание состояния.
 */
private fun Modifier.toggleableRow(
    checked: Boolean,
    stateText: String,
    enabled: Boolean,
    onToggle: () -> Unit
): Modifier = this
    .clickable(enabled = enabled, onClick = onToggle)
    .semantics(mergeDescendants = true) {
        role = Role.Switch
        stateDescription = stateText
        toggleableState = if (checked)
            androidx.compose.ui.state.ToggleableState.On
        else androidx.compose.ui.state.ToggleableState.Off
    }

/**
 * Значок строки настроек — слева, как `SettingsItem` почты (2.2.2). Чисто
 * украшение: смысл несёт заголовок, TalkBack значок не читает.
 *
 * 2.7.0 (обзор вида 15.11.2026): было цветом акцента, стало общим тоном
 * значка строки (RowIcon.tint — onSurfaceVariant), как в «Меню» и шторках.
 * [tint] — только когда у значка есть смысл (красный у опасного и т. п.).
 */
@Composable
fun SettingLeadingIcon(icon: ImageVector, tint: androidx.compose.ui.graphics.Color? = null) {
    Icon(icon, contentDescription = null, tint = tint ?: RowIcon.tint())
}
