package com.ogneliss.dialer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.ActionCard
import com.ogneliss.dialer.ui.components.CardButtons
import com.ogneliss.dialer.ui.components.CardHeader
import com.ogneliss.dialer.ui.components.CardsOverlay
import com.ogneliss.dialer.ui.components.LocalTouchAnchor
import com.ogneliss.dialer.ui.theme.NoteTeal
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.util.TagCatalog

/**
 * РЕДАКТОР ЗАМЕТКИ.
 *
 * Используется и на карточке абонента, и на экране после звонка,
 * чтобы поведение было одинаковым в обоих местах.
 *
 * Метки хранятся стабильными ключами ("spam", "bank"), а показываются
 * локализованно: смена языка не должна ломать уже проставленные метки.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorDialog(
    initialNote: String,
    initialTags: Set<String>,
    onSave: (note: String, tags: Set<String>) -> Unit,
    onDismiss: () -> Unit,
    /** С кем заметка — второй строкой шапки (1.8.0); null — без неё. */
    displayName: String? = null
) {
    var note by remember { mutableStateOf(initialNote) }
    var tags by remember { mutableStateOf(initialTags) }
    /** «Сохранить» или «Отмена» нажаты: закрытие мимо карточек уже ничего не решает. */
    var decided by remember { mutableStateOf(false) }

    /*
     * 1.8.0 — КАРТОЧКАМИ (автор: «привести окна напоминаний и заметок к одному
     * UI с остальным приложением»). Шапка — бирюзовый значок заметки, как
     * в журнале, и имя; поле — во всю ширину карточки; «Сохранить» —
     * заливкой справа внизу. Стопка поднимается над клавиатурой сама:
     * её высоту и место считает CardsOverlay по отступам окна.
     */
    CardsOverlay(
        anchorY = LocalTouchAnchor.current?.screenY,
        /*
         * КАСАНИЕ МИМО И «НАЗАД» СОХРАНЯЮТ НАБРАННОЕ (2.11.14). Было: закрывали без
         * сохранения — случайное касание фона стирало весь набранный текст. Отказаться —
         * «Отмена». Стёртая целиком заметка мимо окна не удаляется: только «Сохранить».
         */
        onDismiss = {
            if (!decided && note.isNotBlank() && (note != initialNote || tags != initialTags)) onSave(note, tags)
            else onDismiss()
        }
    ) { close ->
        ActionCard {
            CardHeader(
                icon = OgnelissIcons.StickyNote2,
                accent = NoteTeal,
                title = stringResource(R.string.subscriber_note_section),
                subtitle = displayName
            )
        }
        ActionCard {
            /*
             * ПОЛЕ ЗАМЕТКИ В ОБЩЕМ СТИЛЕ.
             *
             * Скругление и подсказка — те же, что у поиска в контактах:
             * это одно и то же по сути — поле ввода текста. Четыре строки:
             * заметка о человеке — обычно фраза, а не два слова, и в трёх
             * текст начинал прокручиваться внутри поля.
             */
            com.ogneliss.dialer.ui.components.OgnelissTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(R.string.postcall_note_hint),
                singleLine = false,
                // Заглавная в начале предложения (08.12.2026): разбор у SentenceKeyboard
                keyboardOptions = com.ogneliss.dialer.ui.components.SentenceKeyboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Space.l, end = Space.l, top = Space.l),
                minLines = 4
            )
            /*
             * МЕТКИ СО СТАРЫХ ВЕРСИЙ — ФИШКАМИ С КРЕСТИКОМ (2.11.14). Было: окно их
             * не показывало, а «Очистить» стирала вместе с текстом — метка пропадала
             * молча. Новых меток здесь нет с 1.1.1: «спам» и «мошенники» живут отдельно
             * от заметки (SpamMarkEntity).
             */
            if (tags.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(start = Space.l, end = Space.l, top = Space.s),
                    horizontalArrangement = Arrangement.spacedBy(Space.s)
                ) {
                    tags.forEach { key ->
                        val label = TagCatalog.labelResFor(key)?.let { stringResource(it) } ?: key
                        InputChip(
                            selected = false,
                            onClick = { tags = tags - key },
                            label = { Text(label) },
                            trailingIcon = {
                                Icon(
                                    OgnelissIcons.Close,
                                    contentDescription = stringResource(R.string.a11y_remove_item, label),
                                    modifier = Modifier.size(InputChipDefaults.IconSize)
                                )
                            }
                        )
                    }
                }
            }
            /*
             * «ОЧИСТИТЬ» — ТОЛЬКО ТЕКСТ, без подтверждения: кнопка не сохраняет,
             * а очищает поле; запись — только по «Сохранить».
             */
            CardButtons(
                confirmLabel = stringResource(R.string.nav_save),
                onConfirm = { decided = true; onSave(note, tags); close() },
                dismissLabel = stringResource(R.string.nav_cancel),
                onDismiss = { decided = true; close() },
                extra = if (note.isNotBlank()) {
                    {
                        TextButton(onClick = { note = "" }) {
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                } else null
            )
        }
    }
}
