package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.DialogConfirmButton
import com.ogneliss.dialer.ui.components.DialogTextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.settings.SimRule
import com.ogneliss.dialer.settings.SimRules
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.ui.components.OgnelissListRow
import com.ogneliss.dialer.ui.components.OgnelissTextField
import com.ogneliss.dialer.ui.components.SegmentedChoice
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.foundation.layout.size
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.SimColors
import com.ogneliss.dialer.ui.theme.Space

/**
 * «SIM ПО ШАБЛОНУ НОМЕРА» — ПРАВИЛА ИСХОДЯЩИХ (2.9.11 как «Карта по номеру»; с 2.9.23 —
 * раздел экрана «Правила номеров» и новое название, автор: «Карта по номеру — не понятно
 * что это. Может шаблон?»).
 *
 * Автор, 26.11.2026: «пользователи просят возможность звонков с разных сим-карт
 * по маске номера»; следом — «не только маску номера, но и регион из нашей базы…
 * „Краснодар*“… или „Билайн“, „МТС“».
 *
 * ── Одно место для правил (2.9.23) ─────────────────────────────────────────
 * Автор, 29.11.2026: «Можно блокировку объединить с настройкой правил исходящего
 * вызова. Сделать одно место для настройки правил входящих и исходящих». Был свой
 * экран (SimRulesScreen); теперь правила исходящих — раздел экрана правил
 * (BlockListScreen) под белым и чёрным списками. Здесь — строки раздела и окно
 * правила; пункт «SIM по шаблону номера» в настройках SIM открывает тот же экран
 * сразу на этом разделе.
 *
 * ── Вид ────────────────────────────────────────────────────────────────────
 * Строка — правило как его написал человек («+7 495», «Краснодар*», «МТС») и карта:
 * «SIM 1 · Билайн», значок в цвете карты, тот же, что у пометки карты в журнале.
 * Касание — правка, корзина — удалить без вопроса: правило — одна строка, набрать
 * заново быстрее, чем подтверждать (и «Отменить» для такой мелочи — лишний шум,
 * правило автора 07.11.2026). «+» у заголовка раздела; пустой раздел — строка
 * «Добавить», как у списков; больше SimRules.MAX_RULES — «+» нет.
 *
 * ── Чего на экране нет ─────────────────────────────────────────────────────
 * Пояснений (правило автора 07.11.2026): что значит «*» — подсказка под полем,
 * что главнее и оговорка про перенос номера к другому оператору — «Вопросы
 * и ответы» (faq_a_sim). Порядок правил не меняется: при равной точности главнее
 * то, что добавлено раньше (SimRules.match).
 *
 * Разбор правил — SimRules, где действуют — SimRouter.
 */
internal fun LazyListScope.outgoingSimRules(
    rules: List<SimRule>,
    sims: List<SimSlot>,
    onEdit: (index: Int) -> Unit,
    onDelete: (index: Int) -> Unit,
    onAdd: () -> Unit
) {
    if (rules.isEmpty()) item(key = "out_empty") { AddRuleRow(onAdd) }
    itemsIndexed(rules, key = { index, rule -> "out_$index|${rule.mask}" }) { index, rule ->
        GroupedRow(GroupPosition.of(index, rules.size), dividerStart = Space.l) {
            OgnelissListRow(
                headline = rule.mask,
                supporting = simTitle(rule.slot, sims),
                leading = {
                    Icon(OgnelissIcons.SimCard, contentDescription = null, tint = SimColors.of(rule.slot))
                },
                trailing = {
                    IconButton(onClick = { onDelete(index) }) {
                        Icon(
                            OgnelissIcons.Delete,
                            contentDescription = stringResource(R.string.a11y_rule_remove).format(rule.mask),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                onClick = { onEdit(index) }
            )
        }
    }
}

/** «SIM 1 · Билайн»: номер слота и имя карты, если она вставлена. */
@Composable
private fun simTitle(slot: Int, sims: List<SimSlot>): String {
    val name = sims.firstOrNull { it.slotIndex == slot }?.label?.takeIf { it.isNotBlank() }
    val base = "SIM ${slot + 1}"
    return if (name != null && !name.equals(base, ignoreCase = true)) "$base · $name" else base
}

/**
 * ОКНО ПРАВИЛА: строка правила и карта. «Сохранить» — когда строка годится
 * (SimRules.isValid): начало номера или название региона, оператора.
 *
 * ── Клавиатура ─────────────────────────────────────────────────────────────
 * Номер удобнее набирать цифровой клавиатурой, регион и оператора — буквенной.
 * Вид правила определяется по самой строке, а клавиатуру переключает кнопка в поле
 * «123 / АБВ» — как в поле «Кому» нового SMS (NewMessageBar). Правка правила
 * с названием открывается сразу с буквами.
 *
 * ── Карта ──────────────────────────────────────────────────────────────────
 * Обе карты — всегда, даже если вставлена одна: правило переживает время, когда
 * карта вынута. Выбор — сегментированной кнопкой (2.9.37, Б16; до того — строки
 * шторки с кружком); перед подписью — значок карты в её цвете, как в журнале.
 */
@Composable
internal fun SimRuleDialog(
    initial: SimRule?,
    sims: List<SimSlot>,
    onSave: (SimRule) -> Unit,
    onDismiss: () -> Unit
) {
    var mask by rememberSaveable { mutableStateOf(initial?.mask.orEmpty()) }
    var slot by rememberSaveable { mutableIntStateOf(initial?.slot ?: 0) }
    // Буквы — у правила с названием; новое начинается с цифр (чаще пишут код)
    var letters by rememberSaveable { mutableStateOf(initial?.let { SimRules.isName(it.mask) } ?: false) }
    val valid = remember(mask) { SimRules.isValid(mask) }

    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = stringResource(if (initial == null) R.string.sim_rule_new else R.string.sim_rule_edit),
        confirmButton = {
            DialogConfirmButton(stringResource(R.string.nav_save), enabled = valid, onClick = { onSave(SimRule(mask.trim(), slot)) })
        },
        dismissButton = {
            DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                OgnelissTextField(
                    value = mask,
                    onValueChange = { if (it.length <= SimRules.MAX_MASK_LENGTH) mask = it },
                    label = stringResource(R.string.sim_rule_mask),
                    placeholder = stringResource(R.string.sim_rule_mask_hint),
                    // «*» — любая цифра в номере, любые буквы в названии; подробнее — FAQ
                    supportingText = stringResource(R.string.sim_rule_mask_help),
                    trailingIcon = {
                        // Подписью, а не значком: «123» и «АБВ» понятны без догадок
                        val toLabel = stringResource(
                            if (letters) R.string.messages_new_digits else R.string.messages_new_letters
                        )
                        TextButton(
                            onClick = { letters = !letters },
                            modifier = Modifier.semantics { contentDescription = toLabel }
                        ) {
                            Text(
                                if (letters) DIGITS_LABEL else stringResource(R.string.messages_new_letters_short),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (letters) KeyboardType.Text else KeyboardType.Phone,
                        capitalization = if (letters) KeyboardCapitalization.Words else KeyboardCapitalization.None
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    stringResource(R.string.sim_rule_call_from),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // 2.9.37 (обзор окон Б16): сегментированной кнопкой, как карта и время
                // в окне правила номера; было — строками с кружком
                SegmentedChoice(
                    options = listOf(0, 1),
                    selected = slot,
                    onSelect = { slot = it },
                    label = { s -> simTitle(s, sims) },
                    icon = { s, _ ->
                        Icon(
                            OgnelissIcons.SimCard,
                            contentDescription = null,
                            tint = SimColors.of(s),
                            modifier = Modifier.size(FlowUi.iconSizeInline)
                        )
                    }
                )
            }
        }
    )
}

/** Подпись переключателя на цифровую клавиатуру — цифры, перевода не требует. */
private const val DIGITS_LABEL = "123"
