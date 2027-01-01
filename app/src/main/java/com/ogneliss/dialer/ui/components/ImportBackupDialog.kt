package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.backup.ImportPlan

/**
 * Что добавит файл копии — до записи (2.12.4). Было: импорт шёл сразу и молчал об итоге, в том
 * числе когда файл был не тот. [plan] null — файл не копия приложения.
 */
@Composable
internal fun ImportBackupDialog(plan: ImportPlan?, onImport: () -> Unit, onDismiss: () -> Unit) {
    val ready = plan != null && !plan.isEmpty
    ConfirmDialog(
        title = stringResource(R.string.settings_backup_import),
        text = when {
            plan == null -> stringResource(R.string.import_not_backup)
            plan.isEmpty -> stringResource(R.string.import_nothing)
            else -> listOfNotNull(
                stringResource(R.string.import_added).format(plan.added),
                if (plan.replaced > 0) stringResource(R.string.import_replaced).format(plan.replaced) else null,
                if (plan.skipped > 0) stringResource(R.string.import_skipped).format(plan.skipped) else null
            ).joinToString("\n")
        },
        confirm = stringResource(if (ready) R.string.import_confirm else R.string.import_ok),
        onConfirm = if (ready) onImport else null,
        onDismiss = onDismiss
    )
}
