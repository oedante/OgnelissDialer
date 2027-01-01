package com.ogneliss.dialer.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.ogneliss.dialer.ui.components.SectionBand
import com.ogneliss.dialer.ui.components.GroupPosition
import com.ogneliss.dialer.ui.components.GroupedRow
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.ui.components.OgnelissListRow
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.ui.DialerViewModel
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import com.ogneliss.dialer.ui.components.SelectionTopBar
import com.ogneliss.dialer.ui.components.dragSelect
import com.ogneliss.dialer.ui.components.rememberSelectionState
import com.ogneliss.dialer.ui.theme.Dimens

/**
 * ЭКРАН СПИСКОВ БЛОКИРОВКИ И РАЗРЕШЕНИЙ.
 *
 * Назначение: показать и отредактировать правила фильтрации, которые
 * до этого существовали только в базе.
 *
 * ── Почему белый и чёрный списки на одном экране ───────────────────────────
 * Они связаны логикой: белый список отменяет чёрный. Разнести их
 * по разным экранам значило бы скрыть эту связь. Пользователь, добавивший
 * «блокировать всех незнакомых», должен видеть рядом, кого он уже разрешил.
 *
 * Белый список идёт ПЕРВЫМ и подписан как приоритетный — именно этого
 * не понимают в отзывах на конкурентов («блокировка режет нужные звонки»).
 *
 * ── «Правила номеров»: входящие и исходящие в одном месте (2.9.23) ─────────
 * Автор, 29.11.2026: «Можно блокировку объединить с настройкой правил исходящего
 * вызова. Сделать одно место для настройки правил входящих и исходящих». Было два
 * экрана в разных разделах настроек: списки — в «Защите от спама», правила SIM для
 * исходящих (по началу номера, региону, оператору) — в «SIM-картах». Теперь один экран
 * «Правила номеров»: белый и чёрный списки (входящие звонки и SMS), под ними —
 * «Исходящие: SIM по шаблону» (SimRuleParts.kt), внизу — системный список. Оба пункта
 * настроек ведут сюда; «SIM по шаблону номера» — сразу к разделу исходящих
 * ([focusOutgoing]).
 *
 * Название: до 2.9.23 — «Карта по номеру». Автор: «Карта по номеру — не понятно что
 * это. Может шаблон?» — стало «SIM по шаблону номера»: шаблоном (+7910*) называются
 * и правила списков.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockListScreen(
    vm: DialerViewModel,
    onBack: () -> Unit,
    /** Открыть сразу на правилах исходящих — из «SIM по шаблону номера» в настройках SIM (2.9.23). */
    focusOutgoing: Boolean = false
) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    // Карты в телефоне: выбор SIM у правила — при двух (2.9.22, RuleSim); подписи карт
    // у правил исходящих — «SIM 1 · Билайн» (2.9.23)
    val sims = vm.state.collectAsStateWithLifecycle().value.sims
    val simCount = sims.size
    // Правила исходящих — «SIM по шаблону номера» (2.9.23: раздел этого экрана)
    val simRules by vm.simRules.collectAsStateWithLifecycle()
    // Правка правила исходящих: индекс, −1 — новое; null — окна нет
    var editingSim by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    // Правило, которое правим касанием (2.9.22); null — окно не открыто
    var editing by remember { mutableStateOf<com.ogneliss.dialer.data.NumberRule?>(null) }
    var adding by remember { mutableStateOf<RuleKind?>(null) }
    var checking by remember { mutableStateOf(false) }

    // Выбор нескольких правил: чистить список по одному никто не станет,
    // и он превращается в свалку из старых блокировок
    val selection = rememberSelectionState<String>()
    // 2.9.26: «Назад» сперва снимает выбор, как в архиве журнала (обзор порядка «Назад», этап 6);
    // раньше обработчика не было, и экран закрывался в режиме выбора
    androidx.activity.compose.BackHandler(enabled = selection.isActive) { selection.clear() }

    val allowed = rules.filter { it.kind == RuleKind.ALLOW.key }
    val blocked = rules.filter { it.kind == RuleKind.BLOCK.key }

    // Общий каркас (2.7.0): был свой Scaffold + TopAppBar; страница — как настройки
    // Ogneliss Mail: серо-голубая, группы — карточками (1.5.6)
    run {
        com.ogneliss.dialer.ui.components.ScreenScaffold(
            title = stringResource(R.string.rules_title),
            onBack = onBack,
            tone = com.ogneliss.dialer.ui.theme.PageTone.TINTED,
            pinnedTopBar = true,
            topBarOverride = if (selection.isActive) {
                {
                    SelectionTopBar(
                        count = selection.count,
                        onClose = { selection.clear() },
                        onSelectAll = { selection.selectAll(rules.map { it.pattern }) },
                        onDelete = {
                            vm.deleteRules(selection.selected)
                            selection.clear()
                        }
                    )
                }
            } else null
        ) { pad ->
            // Ширину по центру ограничивает сам каркас
            run {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            /*
             * Из настроек SIM («SIM по шаблону номера») — сразу к правилам исходящих (2.9.23).
             * Списки приходят не сразу: раздел опускается, когда пришли белый и чёрный,
             * а прокрутить к нему до конца можно, только когда пришли и правила под ним.
             * Поэтому прокрутка повторяется при каждом таком изменении, пока человек сам
             * не потянул список.
             */
            if (focusOutgoing) {
                val dragged by listState.interactionSource.collectIsDraggedAsState()
                // После поворота экрана список восстанавливает своё место: не в начале — значит,
                // прокрутка уже была или человек листал сам, и второй раз не прокручиваем
                var touched by remember {
                    mutableStateOf(listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
                }
                LaunchedEffect(dragged) { if (dragged) touched = true }
                val outgoingIndex = outgoingHeaderIndex(allowed.size, blocked.size)
                LaunchedEffect(outgoingIndex, simRules.size) { if (!touched) listState.scrollToItem(outgoingIndex) }
            }
            LazyColumn(
                // Выбор протягиванием по левому столбцу (2.1.3, DragSelect):
                // ключи строк — «allow_…» и «block_…», выбор — по самому правилу
                Modifier.padding(pad).fillMaxSize().dragSelect(selection, listState) { key ->
                    (key as? String)?.takeIf { it.startsWith("allow_") || it.startsWith("block_") }
                        ?.substringAfter('_')
                },
                state = listState
            ) {

                /*
                 * ── Белый список: первым ───────────────────────────────────
                 * Первым — потому что он сильнее чёрного: его непонимание
                 * порождает жалобы «блокировка режет нужные звонки».
                 *
                 * 2.1.0 (правило автора 07.11.2026, пояснений не показываем):
                 * без строки «Номера отсюда проходят всегда…» и без «Пока
                 * ничего не разрешено» / «Пока ничего не заблокировано»
                 * у пустого списка — пустой раздел виден и так, «+» рядом.
                 */
                item {
                    SectionHeaderWithAction(
                        title = stringResource(R.string.settings_allow_list),
                        onAdd = { adding = RuleKind.ALLOW }
                    )
                }

                /*
                 * ПУСТОЙ СПИСОК — ТОЖЕ КАРТОЧКОЙ (2.7.0, обзор вида): было — подпись
                 * раздела и под ней ничего, на серо-голубой странице это читалось
                 * как незагрузившийся блок. Теперь строка «Добавить» в карточке —
                 * как «Закрепить контакт» в закреплённых.
                 */
                if (allowed.isEmpty()) item(key = "allow_empty") { AddRuleRow { adding = RuleKind.ALLOW } }

                itemsIndexed(allowed, key = { _, rule -> "allow_${rule.pattern}" }) { i, rule ->
                    // Правила — строками во всю ширину, линии между ними (1.5.3)
                    GroupedRow(GroupPosition.of(i, allowed.size)) {
                    RuleRow(
                        pattern = rule.pattern,
                        comment = rule.comment,
                        isAllow = true,
                        sim = rule.sim,
                        time = rule.time,
                        selected = selection.isSelected(rule.pattern),
                        onLongClick = { selection.start(rule.pattern) },
                        // 2.9.22: касание — правка правила (шаблон, пометка, SIM, время)
                        onClick = { if (selection.isActive) selection.toggle(rule.pattern) else editing = rule },
                        onDelete = { vm.deleteRules(listOf(rule.pattern)) }
                    )
                    }
                }

                // ── Чёрный список ──────────────────────────────────────────────
                item {
                    SectionHeaderWithAction(
                        title = stringResource(R.string.settings_block_list),
                        onAdd = { adding = RuleKind.BLOCK }
                    )
                    // Счётчик со склонением: «1 номер», «2 номера», «5 номеров»
                    if (blocked.isNotEmpty()) {
                        Text(
                            pluralStringResource(
                                R.plurals.blocked_count, blocked.size, blocked.size
                            ),
                            Modifier.padding(horizontal = FlowUi.contentPadding),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (blocked.isEmpty()) item(key = "block_empty") { AddRuleRow { adding = RuleKind.BLOCK } }

                itemsIndexed(blocked, key = { _, rule -> "block_${rule.pattern}" }) { i, rule ->
                    GroupedRow(GroupPosition.of(i, blocked.size)) {
                    RuleRow(
                        pattern = rule.pattern,
                        comment = rule.comment,
                        isAllow = false,
                        sim = rule.sim,
                        time = rule.time,
                        selected = selection.isSelected(rule.pattern),
                        onLongClick = { selection.start(rule.pattern) },
                        onClick = { if (selection.isActive) selection.toggle(rule.pattern) else editing = rule },
                        onDelete = { vm.deleteRules(listOf(rule.pattern)) }
                    )
                    }
                }

                /*
                 * ── Исходящие: SIM по шаблону (2.9.23) ─────────────────────────
                 * Раздел, а не свой экран: правила входящих и исходящих — в одном
                 * месте (просьба автора). Строки и окно — SimRuleParts.kt. «+» нет,
                 * когда правил уже SimRules.MAX_RULES.
                 */
                item(key = "out_header") {
                    SectionHeaderWithAction(
                        title = stringResource(R.string.rules_outgoing),
                        onAdd = if (simRules.size < com.ogneliss.dialer.settings.SimRules.MAX_RULES) {
                            { editingSim = -1 }
                        } else null
                    )
                }
                outgoingSimRules(
                    rules = simRules,
                    sims = sims,
                    onEdit = { editingSim = it },
                    onDelete = { index -> vm.setSimRules(simRules.filterIndexed { i, _ -> i != index }) },
                    onAdd = { editingSim = -1 }
                )

                // ── Системный список ───────────────────────────────────────────
                item {
                    Spacer(Modifier.height(Space.l))
                    GroupedRow(GroupPosition.SINGLE) {
                        OgnelissListRow(
                            headline = stringResource(R.string.settings_blocked_system),
                            supporting = stringResource(R.string.settings_blocked_system_text),
                            leading = { Icon(OgnelissIcons.Block, null) },
                            onClick = { vm.openSystemBlockList() }
                        )
                        // 2.12.4 (ревью 18): списки, время, SIM и защита от спама вместе — что выйдет
                        com.ogneliss.dialer.ui.components.SettingsActionRow(
                            title = stringResource(R.string.rule_check_title),
                            summary = stringResource(R.string.rule_check_text),
                            icon = OgnelissIcons.Search,
                            onClick = { checking = true }
                        )
                    }
                    Spacer(Modifier.height(Space.xxl))
                }
            }
            }
        }
    }

    if (checking) com.ogneliss.dialer.ui.components.OwnNumberDialog(
        current = "",
        onDetect = null,
        onSave = { vm.checkNumber(it) },
        onDismiss = { checking = false },
        title = R.string.rule_check_title,
        action = R.string.rule_check_action
    )

    adding?.let { kind ->
        AddRuleDialog(
            kind = kind,
            onAdd = { pattern, comment, sim, time -> vm.addRule(pattern, kind, comment, sim, time) },
            onDismiss = { adding = null },
            simCount = simCount,
            existing = { pattern -> rules.firstOrNull { it.pattern == pattern } }
        )
    }
    editing?.let { rule ->
        val kind = if (rule.isAllow) RuleKind.ALLOW else RuleKind.BLOCK
        AddRuleDialog(
            kind = kind,
            onAdd = { pattern, comment, sim, time -> vm.editRule(rule.pattern, pattern, kind, comment, sim, time) },
            onDismiss = { editing = null },
            editing = rule,
            simCount = simCount,
            existing = { pattern -> rules.firstOrNull { it.pattern == pattern } }
        )
    }
    editingSim?.let { index ->
        val current = simRules.getOrNull(index)
        SimRuleDialog(
            initial = current,
            sims = sims,
            onSave = { rule ->
                vm.setSimRules(
                    if (current == null) simRules + rule
                    else simRules.mapIndexed { i, r -> if (i == index) rule else r }
                )
                editingSim = null
            },
            onDismiss = { editingSim = null }
        )
    }
}

/**
 * Номер строки «Исходящие: SIM по шаблону» в списке экрана (2.9.23) — для прокрутки
 * из настроек SIM. Перед ней: заголовок белого списка, его правила (или строка
 * «Добавить», если пусто), заголовок чёрного списка, его правила (или «Добавить»).
 * Порядок строк меняется — меняется и этот счёт (снимок rules_outgoing в галерее).
 */
internal fun outgoingHeaderIndex(allowCount: Int, blockCount: Int): Int =
    1 + maxOf(allowCount, 1) + 1 + maxOf(blockCount, 1)

@Composable
private fun SectionHeaderWithAction(title: String, onAdd: (() -> Unit)?) {
    // Полоса раздела с кнопкой «+» справа (сплошной список, 1.5.3); null — «+» нет
    // (2.9.23: у правил исходящих — когда их уже предельное число)
    SectionBand(
        title,
        action = onAdd?.let { add ->
            {
                IconButton(onClick = add) {
                    Icon(OgnelissIcons.Add, contentDescription = stringResource(R.string.rule_add))
                }
            }
        }
    )
}

/** Строка «Добавить» в пустом списке (2.7.0): карточка вместо пустоты под подписью. */
@Composable
internal fun AddRuleRow(onAdd: () -> Unit) {
    GroupedRow(GroupPosition.SINGLE) {
        OgnelissListRow(
            headline = stringResource(R.string.rule_add),
            leading = { Icon(OgnelissIcons.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            onClick = onAdd
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RuleRow(
    pattern: String,
    comment: String?,
    isAllow: Boolean,
    /** Для какой SIM правило (2.9.22): у правила одной карты — подпись под шаблоном. */
    sim: com.ogneliss.dialer.data.RuleSim = com.ogneliss.dialer.data.RuleSim.BOTH,
    /** Время действия (2.9.22): у правила не на все сутки — «9:00–18:00» под шаблоном. */
    time: com.ogneliss.dialer.data.RuleTime? = null,
    selected: Boolean = false,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit = {},
    onDelete: () -> Unit
) {
    ListItem(
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        leadingContent = {
            Icon(
                if (isAllow) OgnelissIcons.CheckCircle else OgnelissIcons.Block,
                contentDescription = null,
                /*
                 * Зелёный — правило пропускает звонок, красный —
                 * отрезает. Те же цвета, что у кнопок блокировки
                 * в карточке и в меню: человек читает смысл по цвету,
                 * не вчитываясь в подпись. Разбор — в Color.kt.
                 */
                tint = if (isAllow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.danger
            )
        },
        headlineContent = { Text(RulePattern.describe(pattern)) },
        /*
         * Под шаблоном — карта правила (2.9.22), если она одна: «Только SIM 1» со значком
         * карты её цвета, как в журнале; рядом — время, если правило не на все сутки;
         * ниже — пометка. У правила обеих карт и круглых суток — как было.
         */
        supportingContent = if (
            sim == com.ogneliss.dialer.data.RuleSim.BOTH && time == null && comment == null
        ) null else {
            { RuleSupporting(sim, time, comment) }
        },
        trailingContent = {
            IconButton(onClick = onDelete) {
                Icon(OgnelissIcons.Delete, contentDescription = stringResource(R.string.a11y_rule_remove).format(RulePattern.describe(pattern)))
            }
        },
        modifier = Modifier
            .heightIn(min = Dimens.MIN_TOUCH_TARGET)
            // Долгое нажатие включает выбор: здесь этот жест свободен,
            // в отличие от журнала, где он открывает карточку
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
    )
}


/**
 * Подпись правила (2.9.22): карта, если одна, — значком её цвета и «Только SIM N»;
 * время, если не на все сутки, — значком часов и «9:00–18:00»; ниже пометка.
 * Карта и время — в одну строку, не влезли — время переносится ниже.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RuleSupporting(
    sim: com.ogneliss.dialer.data.RuleSim,
    time: com.ogneliss.dialer.data.RuleTime?,
    comment: String?
) {
    Column {
        if (sim != com.ogneliss.dialer.data.RuleSim.BOTH || time != null) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                if (sim != com.ogneliss.dialer.data.RuleSim.BOTH) {
                    val slot = if (sim == com.ogneliss.dialer.data.RuleSim.SIM1) 0 else 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.ogneliss.dialer.ui.components.SimIcon(slot, Modifier.size(FlowUi.iconSizeInline))
                        Spacer(Modifier.width(Space.xs))
                        Text(
                            stringResource(
                                if (slot == 0) R.string.spam_sim_scope_sim1 else R.string.spam_sim_scope_sim2
                            )
                        )
                    }
                }
                if (time != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            OgnelissIcons.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(FlowUi.iconSizeInline)
                        )
                        Spacer(Modifier.width(Space.xs))
                        Text("${ruleMinuteLabel(time.fromMinute)}–${ruleMinuteLabel(time.toMinute)}")
                    }
                }
            }
        }
        comment?.let { Text(it) }
    }
}
