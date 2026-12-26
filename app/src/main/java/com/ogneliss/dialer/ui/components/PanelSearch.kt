package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.Space

/**
 * ПОИСК В НИЖНЕЙ ПАНЕЛИ (1.6.0, обзор интерфейса, П1 — вариант «Б»).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Кнопка «Поиск» в панели журнала и контактов. Касание — и строка кнопок
 * становится полем ввода с клавиатурой: там же, где был палец, на той же
 * высоте. Список над ним — результаты.
 *
 * В контактах это прежнее поле «Имя», только не на виду постоянно:
 * раньше оно занимало панель целиком, и для фильтров и переходов
 * оставалась одна кнопка. В журнале — поиск буквами по имени и заметке
 * (разбор у ContactSearch.searchText); цифрами по-прежнему ищет
 * клавиатура набора.
 *
 * ── Как закрыть ────────────────────────────────────────────────────────────
 * Стрелкой слева или «Назад». Закрытие очищает запрос: как и у клавиатуры
 * набора, иначе список остался бы отобран, а причины этому на экране
 * не было бы видно.
 *
 * Высота строки — как у строки кнопок (FlowUi.panelRowHeight): панель
 * не прыгает, когда одна сменяет другую.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelSearchRow(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Поле открывается для ввода — сразу с фокусом и клавиатурой. Вернулись из карточки
    // к найденному (запрос уже есть) — без клавиатуры: она закрыла бы результаты (2.11.14)
    LaunchedEffect(Unit) {
        if (value.isNotEmpty()) return@LaunchedEffect
        focusRequester.requestFocus()
        keyboard?.show()
    }
    /*
     * Клавиатуру убрали, ничего не набрав, — поиск больше не нужен (2.11.14): пустая строка
     * оставалась на месте кнопок панели. Окно без фокуса — над экраном меню или шторка,
     * клавиатуру убрали они, а не человек.
     */
    val imeVisible = WindowInsets.isImeVisible
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    var imeSeen by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) imeSeen = true
        else if (imeSeen && windowFocused && value.isEmpty()) onClose()
    }

    Row(
        modifier
            .fillMaxWidth()
            .height(FlowUi.panelRowHeight())
            .padding(start = Space.xs, end = FlowUi.screenPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        IconButton(onClick = onClose) {
            Icon(OgnelissIcons.ArrowBack, contentDescription = stringResource(R.string.search_close))
        }
        OgnelissTextField(
            value = value,
            onValueChange = onValueChange,
            // Поле на острове — полупрозрачная клавиша (islandFieldColor, 13.12.2026:
            // «полупрозрачную панель поиска»); вид — общий (OgnelissTextField, 2.7.0)
            container = islandFieldColor(),
            placeholder = hint,
            leadingIcon = { Icon(OgnelissIcons.Search, contentDescription = null) },
            trailingIcon = {
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(OgnelissIcons.Clear, contentDescription = stringResource(R.string.empty_clear_search))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
        )
    }
}

/**
 * Поиск отдельной панелью внизу — где своей нижней панели у экрана нет:
 * журнал на телефоне лёжа (кнопки там полосой справа, и поле в неё
 * не помещается). Вид — как у нижней панели: остров над лентой (PanelIsland).
 */
@Composable
fun SearchPanel(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    PanelIsland(modifier) {
        Spacer(Modifier.height(Space.s))
        PanelSearchRow(value, onValueChange, hint, onClose)
        Spacer(Modifier.height(Space.s))
    }
}
