package com.ogneliss.dialer.ui.components

import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens

/**
 * КНОПКИ ОКОН — ОДНИ НА ВСЁ ПРИЛОЖЕНИЕ (2.9.37, обзор окон Б18).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО БЫЛО
 * ══════════════════════════════════════════════════════════════════════════
 * Одно и то же «Сохранить» выглядело по-разному: в окнах-карточках
 * (CardButtons — заметка, напоминание, пауза) — заливкой справа, в окнах
 * OgnelissDialog (правило номера, подписи SIM, свой номер) и в часах
 * с календарём (PickerDialog) — текстом, как «Отмена». Человек не видел,
 * какая из двух кнопок делает дело.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК ТЕПЕРЬ
 * ══════════════════════════════════════════════════════════════════════════
 * • Главное действие («Сохранить», «Выбрать», «Удалить») — заливкой,
 *   справа, у большого пальца: [DialogConfirmButton].
 * • «Отмена» и «Закрыть» — текстом: [DialogTextButton]. Окно, где есть
 *   только «Закрыть» (QR-код, IMEI, статистика), — тоже текстом: дела
 *   у такого окна нет, выделять нечего.
 * • Разрушительное действие («Удалить контакт», «Не сохранять») —
 *   заливкой цвета ошибки: до 2.9.37 его выделял только красный текст.
 *
 * Проверка: scripts/ui_roles_check.py, правило 10 — у confirmButton окна
 * нет голой TextButton.
 */
@Composable
fun DialogConfirmButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Разрушительное действие — заливка цвета ошибки. */
    destructive: Boolean = false
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = OgnelissShapeTokens.callButton,
        colors = if (destructive) {
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            )
        } else {
            ButtonDefaults.buttonColors()
        }
    ) { Text(label) }
}

/** «Отмена», «Закрыть» и другие кнопки окна без главного действия — текстом. */
@Composable
fun DialogTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(onClick = onClick, modifier = modifier, enabled = enabled) { Text(label) }
}
