package com.ogneliss.dialer.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * ОДИН ИЗ НЕСКОЛЬКИХ — СЕГМЕНТИРОВАННОЙ КНОПКОЙ (2.9.37, обзор окон Б16).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Короткий выбор внутри окна (карта правила, «Всегда / По времени») был
 * в трёх видах: чипами с галочкой (правило номера), строками с кружком
 * (правило карты по номеру) и чипами без галочки. Одно и то же действие —
 * три облика, и у чипов не видно, что выбрать можно только один.
 *
 * Стало: сегментированная кнопка Material 3 (SingleChoiceSegmentedButtonRow) —
 * части одной кнопки во всю ширину окна, выбранная залита. Видно сразу все
 * варианты и что выбор один. Новая зависимость не нужна — это material3.
 *
 * Шторка выбора (SingleChoiceSheet) остаётся для длинных списков
 * и настроек — здесь только два-три коротких варианта внутри окна.
 *
 * ── Подписи ────────────────────────────────────────────────────────────────
 * Части равной ширины. С крупным шрифтом подпись переносится на вторую
 * строку, а не обрезается многоточием: «По времени» должно читаться целиком.
 *
 * [icon] — свой значок варианта (карта — в её цвете, как в журнале); второй
 * аргумент — выбран ли вариант. Без [icon] у выбранной части — галочка Material.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    icon: (@Composable (option: T, selected: Boolean) -> Unit)? = null
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            SegmentedButton(
                selected = isSelected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = if (icon != null) {
                    { icon(option, isSelected) }
                } else {
                    { SegmentedButtonDefaults.Icon(isSelected) }
                },
                label = {
                    Text(
                        label(option),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            )
        }
    }
}
