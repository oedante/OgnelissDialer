package com.ogneliss.dialer.ui.components

import com.ogneliss.dialer.ui.theme.PageTintsNavBar
import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.ogneliss.dialer.ui.theme.LocalPageTone
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.PageTone
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R

/**
 * КАРКАС ВТОРОСТЕПЕННОГО ЭКРАНА.
 *
 * ── Зачем общий каркас ─────────────────────────────────────────────────────
 * Раньше каждый экран строил свой `Scaffold` с `TopAppBar`. Отличия
 * накапливались незаметно: где-то отступы под системные панели учтены,
 * где-то нет; где-то заголовок крупный, где-то мелкий; где-то фон
 * `surface`, где-то `background`.
 *
 * По отдельности мелочи, вместе — ощущение, что экраны собирал разный
 * человек. Общий каркас убирает саму возможность такого расхождения.
 *
 * ── Что он делает ──────────────────────────────────────────────────────────
 * • Учитывает `safeDrawing`: содержимое не уезжает под строку состояния
 *   и кнопки навигации
 * • Панель сверху скрывается при прокрутке, освобождая экран содержимому
 * • Заголовок и кнопка «назад» одинаковы везде
 *
 * ── Про прокручиваемую панель ──────────────────────────────────────────────
 * `enterAlwaysScrollBehavior`: панель уезжает при прокрутке вниз
 * и возвращается при первом же движении вверх. Для длинных списков
 * это заметная прибавка полезной высоты, а «назад» остаётся в одном
 * движении, в отличие от панели, которая появляется только наверху списка.
 *
 * ── Когда панель нужно закрепить ───────────────────────────────────────────
 * Не везде это уместно. В настройках заголовок — единственное, что
 * говорит, в каком разделе человек находится: разделы похожи друг
 * на друга, и уехавшая панель оставляет список переключателей
 * без подписи. Такие экраны передают pinnedTopBar = true.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    /**
     * Показывать стрелку «назад». Нет — когда экран стоит правой панелью
     * рядом со списком (настройки на планшете): возврат там — выбор
     * другого раздела слева, а стрелка закрыла бы настройки целиком.
     */
    showBack: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    /**
     * Закрепить панель сверху.
     *
     * По умолчанию панель уезжает при прокрутке. true — остаётся
     * на месте, прокручивается только содержимое.
     */
    pinnedTopBar: Boolean = false,
    /**
     * Вид страницы (1.5.6, как в Ogneliss Mail): TINTED — серо-голубая с карточками,
     * с 2.11.14 обычный вид любого экрана; LIST — белая, только для переписки и
     * длинного текста (документы). Разбор — Surfaces.kt.
     */
    tone: PageTone = PageTone.TINTED,
    /**
     * Свой заголовок вместо строки [title] (2.1.3): портрет и имя в шапке
     * переписки. null — обычный текст.
     */
    titleContent: (@Composable () -> Unit)? = null,
    /**
     * Шапка режима выбора (2.7.0): пока идёт выбор строк, на месте заголовка —
     * счётчик и действия (SelectionTopBar). null — обычная шапка.
     */
    topBarOverride: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val scrollBehavior = if (pinnedTopBar) {
        TopAppBarDefaults.pinnedScrollBehavior()
    } else {
        TopAppBarDefaults.enterAlwaysScrollBehavior()
    }

    // Полоса под системной навигацией — цвета страницы (2.11.14)
    if (tone == PageTone.TINTED) PageTintsNavBar()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = OgnelissTheme.pageColor(tone),
        topBar = {
            if (topBarOverride != null) topBarOverride()
            else ScreenTopBar(
                title = title,
                onBack = onBack,
                showBack = showBack,
                actions = actions,
                titleContent = titleContent,
                scrollBehavior = scrollBehavior,
                tone = tone
            )
        },
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        // Не шире 720 dp по центру на широком окне: разбор в ReadableWidth
        content = { pad ->
            CompositionLocalProvider(LocalPageTone provides tone) {
                ReadableWidth { content(pad) }
            }
        }
    )
}

/**
 * ШАПКА ЭКРАНА — ОДНА НА ВСЁ ПРИЛОЖЕНИЕ (2.7.0, обзор вида 15.11.2026).
 *
 * Было: шесть экранов собирали шапку сами (настройки, карточка, списки
 * блокировки, архив вызовов, архив SMS, выбор контакта) — у одних заголовок
 * с отступом от стрелки, у других вплотную; у «Настроек» шапка в цвет
 * страницы, у вложенных разделов белая; у архива вызовов — свой цвет
 * страницы. Автор: «ощущение, что приложение сделано из разных кусков».
 *
 * Теперь стрелка, отступ заголовка и цвета — здесь; экран со своим
 * каркасом (карточка с обложкой, список с нижней панелью) берёт эту шапку,
 * а не TopAppBar. Проверка: scripts/ui_roles_check.py, правило 7.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBack: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    /** Свой заголовок вместо строки [title]: поле поиска, портрет с именем. */
    titleContent: (@Composable () -> Unit)? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    tone: PageTone = PageTone.LIST,
    /** Свои цвета — только шапке поверх обложки карточки (прозрачная, белые значки). */
    colors: TopAppBarColors? = null,
    /** Отступы от системных панелей; в шторке (панель «Сведения», 2.11.0) — без них. */
    windowInsets: androidx.compose.foundation.layout.WindowInsets = TopAppBarDefaults.windowInsets
) {
    TopAppBar(
        modifier = modifier,
        windowInsets = windowInsets,
        // Отступ заголовка — как в почте (FlowUi.topBarTitleInset, 1.8.4)
        title = {
            val inset = when {
                !showBack -> 0.dp
                titleContent != null -> FlowUi.topBarPortraitInset
                else -> FlowUi.topBarTitleInset
            }
            Box(Modifier.padding(start = inset)) {
                if (titleContent != null) titleContent()
                // 2.7.0: заголовок сначала ужимается (до 75 %), потом многоточие.
                // Было: сразу «Новый …» рядом с «Сохранить» при шрифте 160 %.
                else FitText(title, style = LocalTextStyle.current, maxLines = 1, minScale = 0.75f)
            }
        },
        navigationIcon = {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(
                        OgnelissIcons.ArrowBack,
                        contentDescription = stringResource(R.string.nav_back)
                    )
                }
            }
        },
        actions = actions,
        scrollBehavior = scrollBehavior,
        colors = colors ?: TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            // Белый список: панель окрашивается при прокрутке — видно,
            // что под ней есть содержимое. Серо-голубые настройки:
            // панель остаётся белой, как в Mail, — она и так отличается
            // от страницы
            scrolledContainerColor = if (tone == PageTone.TINTED) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        )
    )
}
