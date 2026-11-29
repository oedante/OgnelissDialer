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
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.ui.components.PickerDialog
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext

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
    onAdd: (pattern: String, comment: String?, sim: RuleSim, time: RuleTime?) -> Unit,
    onDismiss: () -> Unit,
    /** Правило, которое правим (2.9.22: касание правила в списке); null — новое. */
    editing: NumberRule? = null,
    /** Карт в телефоне: выбор SIM — только когда их две (или у правила уже своя карта). */
    simCount: Int = 1
) {
    var input by remember { mutableStateOf(editing?.pattern.orEmpty()) }
    var comment by remember { mutableStateOf(editing?.comment.orEmpty()) }
    var sim by remember { mutableStateOf(editing?.sim ?: RuleSim.BOTH) }
    // 2.9.22: время действия; null — всегда (RuleTime)
    var time by remember { mutableStateOf(editing?.time) }
    // Какой конец промежутка выбирается в часах: true — начало, false — конец; null — часы закрыты
    var pickingFrom by remember { mutableStateOf<Boolean?>(null) }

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
                        // Начало, равное концу, — круглые сутки: такое правило хранится без времени
                        val window = time?.let { t -> RuleTime.of(t.fromMinute, t.toMinute) }
                        onAdd(it.pattern, comment.takeIf { c -> c.isNotBlank() }, sim, window)
                    }
                    onDismiss()
                }
            ) { Text(stringResource(R.string.nav_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.nav_cancel)) }
        },
        content = {
            // 2.9.22: с выбором карты и времени окно выше — на низком экране прокручивается
            Column(Modifier.verticalScroll(rememberScrollState())) {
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

                /*
                 * КОГДА ДЕЙСТВУЕТ (2.9.22, просьба автора: «включение правил по времени
                 * суток, например с 7:00 по 18:00»; разбор в RuleTime). «Всегда» или
                 * «По времени»; у второго — промежуток «9:00 – 18:00», касание начала
                 * или конца открывает часы.
                 * Новое правило — «Всегда», как все правила до 2.9.22.
                 */
                Spacer(Modifier.height(Space.m))
                Text(
                    stringResource(R.string.rule_time_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Space.xs))
                RuleTimeChips(
                    time = time,
                    onAlways = { time = null },
                    onWindow = { time = time ?: RuleTime.DEFAULT },
                    onPickFrom = { pickingFrom = true },
                    onPickTo = { pickingFrom = false }
                )
            }
        }
    )

    val window = time
    val from = pickingFrom
    if (window != null && from != null) {
        RuleTimePicker(
            initialMinute = if (from) window.fromMinute else window.toMinute,
            onPick = { minute ->
                time = if (from) window.copy(fromMinute = minute) else window.copy(toMinute = minute)
                pickingFrom = null
            },
            onDismiss = { pickingFrom = null }
        )
    }
}

/**
 * «Всегда · По времени» и, у второго, промежуток «9:00 – 18:00» — время правила (2.9.22).
 * Касание начала или конца открывает часы ([onPickFrom], [onPickTo]). Одним рядом с переносом,
 * как выбор SIM: на узком окне или с крупным шрифтом промежуток уходит на строку ниже целиком.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun RuleTimeChips(
    time: RuleTime?,
    onAlways: () -> Unit,
    onWindow: () -> Unit,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        ChoiceChip(stringResource(R.string.rule_time_always), selected = time == null, onClick = onAlways)
        ChoiceChip(stringResource(R.string.rule_time_window), selected = time != null, onClick = onWindow)
        if (time != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                TimeChip(ruleMinuteLabel(time.fromMinute), onPickFrom)
                Text("–")
                TimeChip(ruleMinuteLabel(time.toMinute), onPickTo)
            }
        }
    }
}

/** Чип выбора одного из двух — с галочкой у выбранного, как «Обе SIM». */
@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(OgnelissIcons.Check, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline)) }
        } else null
    )
}

/** Начало или конец промежутка: значок часов, касание открывает выбор времени. */
@Composable
private fun TimeChip(label: String, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Icon(OgnelissIcons.Schedule, contentDescription = null, modifier = Modifier.size(FlowUi.iconSizeInline))
        }
    )
}

/**
 * Минута суток — в формате часов телефона, 12 или 24 часа (2.9.22): «9:00», «18:00»
 * или «9:00 AM». Тот же формат — в подписи правила в списке.
 */
@Composable
internal fun ruleMinuteLabel(minute: Int): String {
    // «12 или 24 часа» — из настроек телефона при каждом показе: их могли переключить
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    return remember(is24Hour, minute) { formatRuleMinute(minute, is24Hour) }
}

/** Минута суток строкой — по шаблону часов языка телефона: «HH:mm», «H:mm» или «h:mm a». */
internal fun formatRuleMinute(
    minute: Int,
    is24Hour: Boolean,
    locale: java.util.Locale = java.util.Locale.getDefault()
): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "hm")
    val c = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
        set(java.util.Calendar.MINUTE, minute % 60)
    }
    return java.text.SimpleDateFormat(pattern, locale).format(c.time)
}

/**
 * Часы для начала или конца промежутка (2.9.22): окно приложения с часами Material,
 * как у напоминания (ReminderTimeDialog) — тема, акцент и масштаб приложения.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleTimePicker(initialMinute: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context)
    )
    PickerDialog(
        onDismissRequest = onDismiss,
        confirmLabel = stringResource(R.string.contact_edit_pick),
        onConfirm = { onPick(state.hour * 60 + state.minute) },
        dismissLabel = stringResource(R.string.nav_cancel)
    ) {
        TimePicker(state = state, modifier = Modifier.padding(start = Space.l, end = Space.l, top = Space.l))
    }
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
