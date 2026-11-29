package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.theme.Space

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.RuleKind
import androidx.compose.foundation.layout.size
import com.ogneliss.dialer.data.NumberRule
import com.ogneliss.dialer.data.RuleSim
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.ui.components.OgnelissDialog

/**
 * ДОБАВЛЕНИЕ ПРАВИЛА БЛОКИРОВКИ ИЛИ РАЗРЕШЕНИЯ.
 *
 * ── Проверка идёт по мере ввода, а не по нажатию «Сохранить» ───────────────
 * Пользователь должен видеть последствия до того, как правило начнёт
 * действовать. Два опасных случая, которые ловятся сразу:
 *
 * • Слишком широкий шаблон («+7*») заблокирует вообще всё. Человек потом
 *   неделю не может понять, почему телефон молчит.
 * • Шаблон, который никогда не сработает: номера сравниваются в формате
 *   E.164, поэтому введённое «8 (900)…» не совпадёт ни с чем. Правило
 *   будет в списке, выглядеть рабочим и молча не работать.
 *
 * Поэтому под полем показывается, ЧТО именно попадёт под правило
 * в нормализованном виде.
 *
 * ── 2.1.0: без ошибок и подсказок ──────────────────────────────────────────
 * Правило автора 07.11.2026 «не объяснять — выполнить или пропустить».
 * Было: «Слишком широко…», «Недопустимые символы…» красным и «Звёздочка —
 * любое окончание…» под пустым полем. Стало: недопустимые символы
 * отбрасываются по мере ввода (RulePattern.sanitize), а у слишком
 * широкого шаблона просто неактивна «Сохранить». Под полем остался
 * только разбор введённого — что попадёт под правило.
 */
@Composable
fun AddRuleDialog(
    kind: RuleKind,
    onAdd: (pattern: String, comment: String?, sim: RuleSim) -> Unit,
    onDismiss: () -> Unit,
    /** Правило, которое правим (2.9.22: касание правила в списке); null — новое. */
    editing: NumberRule? = null,
    /** Карт в телефоне: выбор SIM — только когда их две (или у правила уже своя карта). */
    simCount: Int = 1
) {
    var input by remember { mutableStateOf(editing?.pattern.orEmpty()) }
    var comment by remember { mutableStateOf(editing?.comment.orEmpty()) }
    var sim by remember { mutableStateOf(editing?.sim ?: RuleSim.BOTH) }

    val parsed = remember(input) { RulePattern.parse(input) }
    val isValid = parsed is RulePattern.Result.Valid

    /*
     * Окно в общем стиле приложения: тот же контейнер, что у заметки,
     * выбора SIM и настроек. AlertDialog задавал свои 24 dp по краям
     * и выбивался из остального.
     *
     * Порядок аргументов изменился: у OgnelissDialog заголовок —
     * строка, а не composable, и содержимое передаётся в content.
     */
    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            if (kind == RuleKind.ALLOW) R.string.rule_add_allow
            else R.string.rule_add_block
        ),
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = {
                    (parsed as? RulePattern.Result.Valid)?.let {
                        onAdd(it.pattern, comment.takeIf { c -> c.isNotBlank() }, sim)
                    }
                    onDismiss()
                }
            ) { Text(stringResource(R.string.nav_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.nav_cancel)) }
        },
        content = {
            Column {
                com.ogneliss.dialer.ui.components.OgnelissTextField(
                    value = input,
                    onValueChange = { input = RulePattern.sanitize(it) },
                    label = stringResource(R.string.rule_number_or_mask),
                    placeholder = "+7 800 *",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(Space.xs))

                // Что попадёт под правило — только у годного шаблона (2.1.0)
                (parsed as? RulePattern.Result.Valid)?.let { p ->
                    Text(
                        stringResource(
                            if (p.isMask) R.string.rule_preview_mask
                            else R.string.rule_preview_number,
                            RulePattern.describe(p.pattern)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.height(Space.m))

                com.ogneliss.dialer.ui.components.OgnelissTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = stringResource(R.string.rule_comment),
                    placeholder = stringResource(R.string.rule_comment_hint),
                    modifier = Modifier.fillMaxWidth()
                )

                /*
                 * ДЛЯ КАКОЙ SIM (2.9.22, просьба автора: правило списка — для обеих
                 * карт, только первой или только второй; разбор в RuleSim). Чипами,
                 * как период в фильтрах журнала: выбор одного из трёх, видно сразу
                 * все. С одной картой выбора нет — правило действует на неё; но если
                 * у правила уже своя карта (вторую вынули), выбор виден, чтобы его
                 * можно было вернуть к «Обе SIM».
                 */
                if (simCount > 1 || sim != RuleSim.BOTH) {
                    Spacer(Modifier.height(Space.m))
                    Text(
                        stringResource(R.string.rule_sim_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Space.xs))
                    RuleSimChips(sim, onSelect = { sim = it })
                }
            }
        }
    )
}

/** «Обе SIM · SIM 1 · SIM 2» — выбор карты правила (2.9.22). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun RuleSimChips(selected: RuleSim, onSelect: (RuleSim) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Space.s)
    ) {
        RuleSim.entries.forEach { option ->
            val slot = when (option) {
                RuleSim.BOTH -> null
                RuleSim.SIM1 -> 0
                RuleSim.SIM2 -> 1
            }
            androidx.compose.material3.FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = {
                    Text(
                        stringResource(
                            when (option) {
                                RuleSim.BOTH -> R.string.rule_sim_both
                                RuleSim.SIM1 -> R.string.rule_sim_1
                                RuleSim.SIM2 -> R.string.rule_sim_2
                            }
                        )
                    )
                },
                // Карта — значком её цвета, как в журнале; у «Обе SIM» — галочка при выборе
                leadingIcon = when {
                    slot != null -> {
                        {
                            com.ogneliss.dialer.ui.components.SimIcon(
                                slot, Modifier.size(com.ogneliss.dialer.ui.theme.FlowUi.iconSizeInline)
                            )
                        }
                    }
                    selected == option -> {
                        {
                            androidx.compose.material3.Icon(
                                com.ogneliss.dialer.ui.theme.OgnelissIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(com.ogneliss.dialer.ui.theme.FlowUi.iconSizeInline)
                            )
                        }
                    }
                    else -> null
                }
            )
        }
    }
}
