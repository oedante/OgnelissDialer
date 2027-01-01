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
import com.ogneliss.dialer.ui.components.ClockPickerDialog
import com.ogneliss.dialer.ui.components.DialogConfirmButton
import com.ogneliss.dialer.ui.components.DialogTextButton
import com.ogneliss.dialer.ui.components.OgnelissDialog
import com.ogneliss.dialer.ui.components.SegmentedChoice
import com.ogneliss.dialer.ui.components.SimIcon
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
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
    simCount: Int = 1,
    /** Правило с таким же шаблоном: у номера оно одно, новое встанет на его место (2.12.4). */
    existing: (pattern: String) -> NumberRule? = { null }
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
    val replaced = (parsed as? RulePattern.Result.Valid)?.pattern
        ?.takeIf { it != editing?.pattern }?.let(existing)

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
        /*
         * «Блокировать» / «Пропускать» (2.9.37, обзор окон Б17). Было «Всегда блокировать»:
         * с выбором «По времени» ниже заголовок спорил с самим правилом — «всегда, но с 9 до 18».
         */
        title = stringResource(
            if (kind == RuleKind.ALLOW) R.string.rule_add_allow
            else R.string.rule_add_block
        ),
        confirmButton = {
            // Главное действие — заливкой, как во всех окнах (2.9.37, Б18, DialogButtons.kt)
            DialogConfirmButton(
                stringResource(if (replaced != null) R.string.rule_replace else R.string.nav_save),
                enabled = isValid,
                onClick = {
                    (parsed as? RulePattern.Result.Valid)?.let {
                        // Начало, равное концу, — круглые сутки: такое правило хранится без времени
                        val window = time?.let { t -> RuleTime.of(t.fromMinute, t.toMinute) }
                        onAdd(it.pattern, comment.takeIf { c -> c.isNotBlank() }, sim, window)
                    }
                    onDismiss()
                }
            )
        },
        dismissButton = {
            DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss)
        },
        content = {
            // С выбором карты и времени окно выше — на низком экране прокручивает его OgnelissDialog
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

                /*
                 * Заменит прежнее правило (2.12.4). Было: «Блокировать, SIM 2» молча стирало
                 * «Пропускать, SIM 1» того же номера — и узнать об этом было неоткуда.
                 */
                replaced?.let { RuleReplaced(it) }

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
                 * карт, только первой или только второй; разбор в RuleSim). С одной
                 * картой выбора нет — правило действует на неё; но если у правила уже
                 * своя карта (вторую вынули), выбор виден, чтобы его можно было вернуть
                 * к «Обе SIM». 2.9.37 (Б16): сегментированной кнопкой, как «Когда действует».
                 */
                if (simCount > 1 || sim != RuleSim.BOTH) {
                    Spacer(Modifier.height(Space.m))
                    Text(
                        stringResource(R.string.rule_sim_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Space.xs))
                    RuleSimChoice(sim, onSelect = { sim = it })
                }

                /*
                 * КОГДА ДЕЙСТВУЕТ (2.9.22, просьба автора: «включение правил по времени
                 * суток, например с 7:00 по 18:00»; разбор в RuleTime). «Всегда» или
                 * «По времени»; у второго — два поля «С» и «До» (2.9.37, Б17: было
                 * «9:00 – 18:00» двумя чипами в ряд с выбором), касание поля открывает часы.
                 * Новое правило — «Всегда», как все правила до 2.9.22.
                 */
                Spacer(Modifier.height(Space.m))
                Text(
                    stringResource(R.string.rule_time_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Space.xs))
                RuleTimeChoice(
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
        val minute = if (from) window.fromMinute else window.toMinute
        ClockPickerDialog(
            initialHour = minute / 60,
            initialMinute = minute % 60,
            onPick = { h, m ->
                time = if (from) window.copy(fromMinute = h * 60 + m) else window.copy(toMinute = h * 60 + m)
                pickingFrom = null
            },
            onDismiss = { pickingFrom = null }
        )
    }
}

/** «Встанет на место правила: Пропускать · SIM 1 · 9:00 – 18:00» (2.12.4). */
@Composable
internal fun RuleReplaced(rule: NumberRule) {
    val kind = stringResource(if (rule.isAllow) R.string.rule_add_allow else R.string.rule_add_block)
    val sim = stringResource(
        when (rule.sim) {
            RuleSim.BOTH -> R.string.rule_sim_both
            RuleSim.SIM1 -> R.string.rule_sim_1
            RuleSim.SIM2 -> R.string.rule_sim_2
        }
    )
    val time = rule.time?.let { ruleMinuteLabel(it.fromMinute) + " – " + ruleMinuteLabel(it.toMinute) }
        ?: stringResource(R.string.rule_time_always)
    Text(
        stringResource(R.string.rule_replaces).format("$kind · $sim · $time"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = Space.xs)
    )
}

/**
 * «Всегда | По времени» и, у второго, поля «С» и «До» — время правила (2.9.22; вид — 2.9.37,
 * обзор окон Б16–Б17). Касание поля открывает часы ([onPickFrom], [onPickTo]).
 */
@Composable
internal fun RuleTimeChoice(
    time: RuleTime?,
    onAlways: () -> Unit,
    onWindow: () -> Unit,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit
) {
    SegmentedChoice(
        options = listOf(false, true),
        selected = time != null,
        onSelect = { byTime -> if (byTime) onWindow() else onAlways() },
        label = { byTime ->
            stringResource(if (byTime) R.string.rule_time_window else R.string.rule_time_always)
        }
    )
    if (time != null) {
        Spacer(Modifier.height(Space.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TimeField(
                label = stringResource(R.string.rule_time_from),
                value = ruleMinuteLabel(time.fromMinute),
                onClick = onPickFrom,
                modifier = Modifier.weight(1f)
            )
            TimeField(
                label = stringResource(R.string.rule_time_to),
                value = ruleMinuteLabel(time.toMinute),
                onClick = onPickTo,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Поле времени «С 9:00» (2.9.37, Б17): видом как поле ввода (OgnelissTextField — заливка,
 * пилюля, подпись сверху), но не печатает — касание открывает часы. Своё, а не TextField
 * только для чтения: такое поле забирает касание себе и ставит курсор вместо часов.
 */
@Composable
internal fun TimeField(label: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = com.ogneliss.dialer.ui.theme.OgnelissShapeTokens.dialKey,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier
            .heightIn(min = TIME_FIELD_HEIGHT)
            .semantics(mergeDescendants = true) { role = Role.Button }
    ) {
        Row(
            Modifier.padding(horizontal = Space.l, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            }
            Icon(
                OgnelissIcons.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(FlowUi.iconSizeInline)
            )
        }
    }
}

/** Высота поля времени — как у однострочного поля ввода Material. */
private val TIME_FIELD_HEIGHT = 56.dp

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
 * «Обе SIM | SIM 1 | SIM 2» — карта правила (2.9.22; сегментированной кнопкой — 2.9.37, Б16).
 * У карты — значок её цвета, как в журнале; у «Обе SIM» — галочка, когда выбрана.
 */
@Composable
internal fun RuleSimChoice(selected: RuleSim, onSelect: (RuleSim) -> Unit) {
    SegmentedChoice(
        options = RuleSim.entries,
        selected = selected,
        onSelect = onSelect,
        label = { option ->
            stringResource(
                when (option) {
                    RuleSim.BOTH -> R.string.rule_sim_both
                    RuleSim.SIM1 -> R.string.rule_sim_1
                    RuleSim.SIM2 -> R.string.rule_sim_2
                }
            )
        },
        icon = { option, isSelected ->
            when (option) {
                RuleSim.BOTH -> SegmentedButtonDefaults.Icon(isSelected)
                RuleSim.SIM1 -> SimIcon(0, Modifier.size(FlowUi.iconSizeInline))
                RuleSim.SIM2 -> SimIcon(1, Modifier.size(FlowUi.iconSizeInline))
            }
        }
    )
}
