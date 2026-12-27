package com.ogneliss.dialer.ui.components


import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.LocalPageTone
import androidx.compose.runtime.CompositionLocalProvider
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.FlowUi

/**
 * ШТОРКА ВЫБОРА ОДНОГО ИЗ НЕСКОЛЬКИХ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЕДИНОЕ ПРАВИЛО ДЛЯ ФИЛЬТРОВ
 * ══════════════════════════════════════════════════════════════════════════
 * В приложении два вида отбора, и вид должен читаться по устройству
 * экрана, а не по опыту:
 *
 *   • можно выбрать НЕСКОЛЬКО условий разом — фишки (FilterSheet
 *     в журнале). Фишка либо нажата, либо нет, и их видно все сразу;
 *
 *   • можно выбрать ТОЛЬКО ОДНО — эта шторка. Список с кружком
 *     показывает исключительность честно, а фишки намекали бы
 *     на возможность выбрать второе.
 *
 * До этого одиночный выбор был сделан тремя способами: шторкой
 * со списком в контактах и выпадающими меню в заметках и напоминаниях.
 * Меню при этом открывалось у кнопки фильтра и перекрывало сам список —
 * то, по чему человек и выбирает.
 *
 * ⚠️ Новый экран с одиночным отбором берёт этот компонент, а не пишет
 * своё меню. Иначе через месяц способов снова станет три.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SingleChoiceSheet(
    /** Пары «значение — строка подписи». Порядок задаёт экран. */
    options: List<Pair<T, Int>>,
    current: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    /** Заголовок шторки. По умолчанию — «Фильтры». */
    titleRes: Int = R.string.filter_title,
    /** Число справа у варианта (2.9.36: непрочитанные в папке SMS); 0 — без числа. */
    countOf: (T) -> Int = { 0 },
    /** Своё под вариантами (2.10.4: группы SMS в «Фильтрах»); null — только варианты. */
    extra: (@Composable ColumnScope.() -> Unit)? = null
) {
    /*
     * Шторка раскрывается сразу полностью.
     *
     * По умолчанию ModalBottomSheet открывается наполовину, и нижние
     * пункты приходится дотягивать — а их и так немного.
     */
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = sheetContainerColor()) {
        ScaledSheetContent {
            // Прокрутка — для длинного содержимого снизу (группы SMS): варианты сами короткие
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = FlowUi.sheetBottomPadding)) {
                SheetTitle(stringResource(titleRes))

                /*
                 * Варианты — карточкой, как разделы журнала (1.6.1, автор:
                 * «фильтры сделаем как в журнале»; карточкой — с 2.11.14).
                 */
                SheetGroup {
                    options.forEachIndexed { index, (value, labelRes) ->
                        SheetChoiceRow(
                            selected = current == value,
                            label = stringResource(labelRes),
                            count = countOf(value),
                            onClick = {
                                onSelect(value)
                                onDismiss()
                            }
                        )
                        if (index < options.lastIndex) SheetDivider()
                    }
                }
                extra?.invoke(this)
            }
        }
    }
}

/**
 * ШТОРКА ВЫБОРА С ЗАГОЛОВКОМ — РАМКА ДЛЯ СВОЕГО СОДЕРЖИМОГО (2.7.0).
 *
 * Обзор вида 15.11.2026, решение владельца: «шторка снизу не всегда удобна;
 * где используется выбор по долгому нажатию и всплывающая форма (журнал,
 * контакты, SMS) — оставить, остальное поменять на шторку». Выбор значения
 * настройки (язык, цветовая тема, плотность, шрифт…) был окном по центру
 * экрана с кружками — стал шторкой, как фильтр контактов и напоминания.
 *
 * В отличие от [SingleChoiceSheet] (варианты — пары «значение — строка»)
 * содержимое здесь своё: вариантов с пояснением, поиска, плиток цвета.
 * Рамка общая: раскрыта сразу полностью, цвет страницы журнала
 * ([sheetContainerColor]), заголовок — [SheetTitle], масштаб интерфейса
 * ([ScaledSheetContent], иначе упадёт scripts/ui_roles_check.py, правило 3).
 *
 * [content] выполняется в ColumnScope шторки: длинный список получает
 * `Modifier.weight(1f, fill = false)` и прокручивается внутри шторки,
 * а заголовок и поле поиска остаются на месте. Кнопки «Закрыть» нет:
 * шторка закрывается смахиванием вниз и касанием мимо.
 *
 * [scrollable] — содержимое без своей прокрутки (строки, группы строк): прокручивает
 * рамка (2.11.14). Было: на невысоком экране и с крупным шрифтом нижние строки
 * не достать. Со списком внутри (LazyColumn) — false, у него прокрутка своя.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceSheet(
    title: String,
    onDismiss: () -> Unit,
    scrollable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = sheetContainerColor()) {
        ScaledSheetContent {
            SheetTitle(title)
            // Строки длинного списка (язык, шрифты) — GroupedRow: ему нужен вид страницы
            CompositionLocalProvider(LocalPageTone provides PageTone.TINTED) {
                if (scrollable) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
                } else content()
            }
            // imePadding: с клавиатурой (поиск языка) список сжимается, а не уходит под неё
            Spacer(Modifier.imePadding().height(FlowUi.sheetBottomPadding))
        }
    }
}
