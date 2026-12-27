package com.ogneliss.dialer.ui.components

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * ЧИСЛО НА КНОПКЕ — ЦВЕТОМ АКЦЕНТА (2.11.14).
 *
 * Было: `Badge` как есть, то есть цветом ошибки. Два включённых фильтра выглядели
 * красной двойкой — как непрочитанное или сбой. Красный остаётся ошибкам
 * и удалению; у счётчика SMS так же с 2.9.33 (Б13).
 */
@Composable
internal fun CountBadge(modifier: Modifier = Modifier, content: (@Composable RowScope.() -> Unit)? = null) {
    Badge(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        content = content?.let { inner ->
            {
                // 2.11.15: кнопка не растёт со шрифтом — при 200 % число закрывало значок под ним
                val row = this
                ProvideTextStyle(LocalTextStyle.current.cappedAt(COUNT_MAX)) { row.inner() }
            }
        }
    )
}

/** Предел размера числа на кнопке: при обычном шрифте — 11 dp. */
private val COUNT_MAX = 14.dp

/**
 * Стиль, который растёт со шрифтом не дальше [max] (2.11.15) — для цифр и букв внутри
 * рисунка постоянного размера: кружка, отметки на значке. Обычному тексту не нужен.
 */
@Composable
internal fun TextStyle.cappedAt(max: Dp): TextStyle = with(LocalDensity.current) {
    if (fontSize.isSp && fontSize.toDp() > max) copy(fontSize = max.toSp(), lineHeight = (max * 4 / 3).toSp()) else this@cappedAt
}
