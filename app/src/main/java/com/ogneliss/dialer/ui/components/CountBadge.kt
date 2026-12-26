package com.ogneliss.dialer.ui.components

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
        content = content
    )
}
