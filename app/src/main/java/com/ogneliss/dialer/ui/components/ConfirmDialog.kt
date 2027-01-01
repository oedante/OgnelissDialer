package com.ogneliss.dialer.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R

/** Окно «заголовок, текст, действие и „Отмена“» (2.12.4). [onConfirm] null — действия нет, только [onDismiss]. */
@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: (() -> Unit)?,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    OgnelissDialog(
        onDismissRequest = onDismiss,
        title = title,
        content = { Text(text) },
        confirmButton = { DialogConfirmButton(confirm, onClick = onConfirm ?: onDismiss, destructive = destructive) },
        dismissButton = { if (onConfirm != null) DialogTextButton(stringResource(R.string.nav_cancel), onClick = onDismiss) }
    )
}
