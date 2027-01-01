package com.ogneliss.dialer.ui.screens

import kotlin.math.roundToInt
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.OgnelissListRow
import com.ogneliss.dialer.ui.components.OgnelissPanel
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.R
import com.ogneliss.dialer.settings.SwipeTuning
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.ScreenScaffold
import com.ogneliss.dialer.ui.components.swipe.SwipeRevealRow
import com.ogneliss.dialer.ui.components.swipe.rememberSwipeRevealController

/**
 * НАСТРОЙКА ЧУВСТВИТЕЛЬНОСТИ СВАЙПА.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ГЛАВНОЕ ЗДЕСЬ — ПРОБНАЯ СТРОКА
 * ══════════════════════════════════════════════════════════════════════════
 * Подобрать пороги по цифрам невозможно: «140 dp» ничего не говорит
 * о том, как жест ощущается пальцем. Без возможности попробовать прямо
 * на месте настройка превращается в угадывание, а результат проверяется
 * только выходом на главный экран и обратно — по три раза на каждое
 * значение.
 *
 * Поэтому вверху стоит настоящая строка со свайпом, работающая
 * с текущими значениями ползунков. Подвинул — сразу попробовал.
 *
 * ── Почему параметров четыре, а не один «уровень чувствительности» ─────────
 * Одна шкала «слабее — сильнее» выглядела бы проще, но за ней стоят
 * три независимые величины, и людям мешают разные из них. Кому-то
 * жест срабатывает случайно при прокрутке — ему нужна скорость;
 * кому-то приходится тянуть слишком далеко — ему нужно расстояние.
 * Свести это в один ползунок значит лишить половину пользователей
 * возможности починить именно свою проблему.
 * ══════════════════════════════════════════════════════════════════════════
 */
@Composable
fun SwipeTuningScreen(
    vm: DialerViewModel,
    onBack: () -> Unit
) {
    val saved by vm.swipeTuning.collectAsStateWithLifecycle()

    /*
     * Черновик правок.
     *
     * Ползунки двигают локальную копию, а записывается она, когда палец
     * отпустили: запись на каждое движение — десятки обращений к диску
     * за секунду. До 2.11.14 — через 0,4 с после движения, и «Назад» сразу
     * после ползунка теряло правку.
     */
    var draft by remember(saved) { mutableStateOf(saved) }

    val save = { if (draft != saved) vm.setSwipeTuning(draft) }

    ScreenScaffold(
        // Как настройки Ogneliss Mail: серо-голубая страница, группы — карточками (1.5.6)
        tone = com.ogneliss.dialer.ui.theme.PageTone.TINTED,
        title = stringResource(R.string.settings_swipe_tuning),
        onBack = onBack,
        // Экран настроек: заголовок закреплён
        pinnedTopBar = true,
        actions = {
            // Сброс доступен только когда есть что сбрасывать: активная
            // кнопка, которая ничего не делает, сбивает с толку
            if (!draft.isDefault) {
                IconButton(onClick = {
                    draft = SwipeTuning.DEFAULT
                    vm.resetSwipeTuning()
                }) {
                    Icon(
                        OgnelissIcons.Restore,
                        contentDescription = stringResource(R.string.swipe_tuning_reset)
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
        ) {
            PreviewRow(draft)

            Spacer(Modifier.height(Space.s))

            TuningSlider(
                title = stringResource(R.string.swipe_trigger_title),
                description = stringResource(R.string.swipe_trigger_text),
                value = draft.triggerDistanceDp,
                from = SwipeTuning.TRIGGER_RANGE.first, to = SwipeTuning.TRIGGER_RANGE.last,
                unit = null,
                ends = R.string.swipe_tuning_shorter to R.string.swipe_tuning_longer,
                onDone = save,
                onChange = { draft = draft.copy(triggerDistanceDp = it) }
            )

            TuningSlider(
                title = stringResource(R.string.swipe_positional_title),
                description = stringResource(R.string.swipe_positional_text),
                value = draft.positionalThresholdPercent,
                from = SwipeTuning.POSITIONAL_RANGE.first, to = SwipeTuning.POSITIONAL_RANGE.last,
                unit = "%",
                onDone = save,
                onChange = { draft = draft.copy(positionalThresholdPercent = it) }
            )

            TuningSlider(
                title = stringResource(R.string.swipe_velocity_title),
                description = stringResource(R.string.swipe_velocity_text),
                value = draft.velocityDpPerSecond,
                from = SwipeTuning.VELOCITY_RANGE.first, to = SwipeTuning.VELOCITY_RANGE.last,
                unit = null,
                ends = R.string.swipe_tuning_slower to R.string.swipe_tuning_faster,
                step = 25,
                onDone = save,
                onChange = { draft = draft.copy(velocityDpPerSecond = it) }
            )

            /*
             * Переключатель «Свайп только по горизонтали» убран (1.3.3,
             * 04.10.2026). Он управлял startDragImmediately, которого
             * в Compose 1.12 больше нет: жест всегда начинается после порога
             * касания — так и работало включённое положение (по умолчанию).
             * Выключенное повторить нельзя, и переключатель ничего бы
             * не менял. Значение в настройках оставлено — его читают
             * резервные копии прежних версий.
             */

            Spacer(Modifier.height(Space.xl))
        }
    }
}

/**
 * Пробная строка.
 *
 * Настоящий компонент свайпа с текущими значениями — не имитация.
 * Имитация вела бы себя иначе, и подобранные на ней значения
 * не совпали бы с поведением в журнале.
 */
@Composable
private fun PreviewRow(tuning: SwipeTuning) {
    val controller = rememberSwipeRevealController()
    var lastAction by remember { mutableStateOf<String?>(null) }

    val callLabel = stringResource(R.string.action_call)
    val smsLabel = stringResource(R.string.action_sms)

    Column(Modifier.padding(FlowUi.contentPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(OgnelissIcons.TouchApp, contentDescription = null)
            Spacer(Modifier.width(Space.s))
            Text(
                stringResource(R.string.swipe_tuning_try),
                style = MaterialTheme.typography.titleSmall
            )
        }

        Spacer(Modifier.height(Space.s))

        OgnelissPanel {
            SwipeRevealRow(
                key = "preview",
                controller = controller,
                tuning = tuning,
                startActions = emptyList(),
                endActions = emptyList(),
                onDirectStart = { lastAction = callLabel },
                onDirectEnd = { lastAction = smsLabel }
            ) {
                OgnelissListRow(
                    headline = stringResource(R.string.swipe_tuning_sample_name),
                    supporting = stringResource(R.string.swipe_tuning_sample_hint),
                    leading = { Icon(OgnelissIcons.Person, contentDescription = null) }
                )
            }
        }

        // Что сработало — иначе непонятно, засчитался жест или нет
        Spacer(Modifier.height(Space.s))
        Text(
            lastAction?.let { stringResource(R.string.swipe_tuning_fired, it) }
                ?: stringResource(R.string.swipe_tuning_nothing),
            style = MaterialTheme.typography.bodySmall,
            color = if (lastAction != null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TuningSlider(
    title: String,
    description: String,
    value: Int,
    from: Int,
    to: Int,
    /** Единица у числа; null — без единицы: «dp» человеку ни о чём не говорит (2.11.14), края названы словами ([ends]). */
    unit: String?,
    ends: Pair<Int, Int>? = null,
    step: Int = 5,
    /** Палец отпустили — пора записать. */
    onDone: () -> Unit,
    onChange: (Int) -> Unit
) {
    Column(Modifier.padding(horizontal = Space.xl, vertical = Space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            // Значение показано числом: по положению ползунка вернуться
            // к прежней настройке невозможно
            Text(
                if (unit == null) value.toString() else "$value $unit",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Slider(
            value = value.toFloat(),
            onValueChange = { onChange((it / step).roundToInt() * step) },
            onValueChangeFinished = onDone,
            valueRange = from.toFloat()..to.toFloat(),
            steps = ((to - from) / step) - 1,
            modifier = Modifier.semantics { contentDescription = title }
        )
        if (ends != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ends.toList().forEach {
                Text(stringResource(it), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            // «Короче … Длиннее» — подписи ползунка, а не начало пояснения (2.12.4)
            modifier = if (ends != null) Modifier.padding(top = Space.s) else Modifier
        )
    }
}

