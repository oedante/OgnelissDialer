package com.ogneliss.dialer.ui.components

import com.ogneliss.dialer.ui.theme.reportsBottomPanel
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space

/**
 * НИЖНЯЯ ПАНЕЛЬ — ОСТРОВОМ НАД ЛЕНТОЙ (автор, 13.12.2026).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО БЫЛО
 * ══════════════════════════════════════════════════════════════════════════
 * С 1.7.0 панель журнала, контактов, SMS, заметок и напоминаний — плоская
 * полоса от края до края с линией сверху (PanelEdge.kt), а лента кончалась
 * у её верхнего края. Автор: «взять идею панели не от края до края,
 * а островом, и полупрозрачную панель поиска»; «за панелью не нужно
 * закрывать элементы: она должна быть над лентой, и по краям видно, что
 * за ней».
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК ТЕПЕРЬ
 * ══════════════════════════════════════════════════════════════════════════
 * • Панель — скруглённый остров: поля по бокам, как у карточек
 *   (FlowUi.groupInset), зазор снизу, углы — форма шторок и панелей темы
 *   (extraLarge, по настройке «Скругление углов»). Край — линия 1 dp цвета
 *   разделителя, без тени: тень под полупрозрачной подложкой просвечивала бы
 *   и делала её грязной.
 * • Лента идёт ПОД остров: экран отдаёт списку высоту панели не полем, а
 *   внутренним отступом снизу (withoutBottom + contentPadding) — последнюю строку можно
 *   поднять над островом, а при прокрутке строки видны сбоку и сквозь него.
 * • Подложка полупрозрачная. На Android 12+ под ней размытая лента —
 *   «матовое стекло» ([PanelBackdrop]); раньше размытия у системы нет, и
 *   подложка плотнее, чтобы буквы под ней не спорили с кнопками.
 * • Поле на острове — тоже полупрозрачное, но заметное: оттенок ([islandFieldColor]).
 * • Высококонтрастная тема — плотная подложка: там граница важнее вида.
 *
 * Полоса под системной навигацией (NavBarStrip.kt) с островом — цвета
 * страницы: остров до неё не доходит, и [PanelReachesNavBar] он не зовёт.
 */
@Composable
internal fun PanelIsland(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val outlined = OgnelissTheme.surfaces.outlined
    val shape = MaterialTheme.shapes.extraLarge
    // Размытие — только там, где экран дал ленту (LocalPanelBackdrop) и система умеет
    val backdrop = if (outlined) null else LocalPanelBackdrop.current
    val base = PanelColors.panel()
    val tint = when {
        outlined -> base
        backdrop != null -> base.copy(alpha = GLASS_ALPHA)
        else -> base.copy(alpha = HAZE_ALPHA)
    }
    // Поля и отступ под клавиатуру — снаружи острова: он поднимается целиком,
    // а не растёт вниз под клавиатуру
    Box(
        Modifier
            // Сообщение «Отменить» встаёт над островом, а не на него (2.11.14)
            .reportsBottomPanel()
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            // Навигация скрыта, а углы экрана круглые — чуть выше, чтобы не зайти за дугу (2.12.4)
            .clearOfDisplayCorners(side = ISLAND_INSET, bottom = ISLAND_GAP, rounding = shape.bottomStart, cellInset = Space.s)
            .padding(start = ISLAND_INSET, end = ISLAND_INSET, top = ISLAND_GAP, bottom = ISLAND_GAP)
    ) {
        // Цвет текста и значков — как у Surface цвета панели (onSurface)
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier
                    .fillMaxWidth()
                    // Как у Surface: остров — одна группа для TalkBack, и касание
                    // пустого места на нём не уходит строке ленты под ним
                    .semantics { isTraversalGroup = true }
                    .pointerInput(Unit) {}
                    .clip(shape)
                    .then(if (backdrop != null) frostedBackdrop(backdrop) else Modifier)
                    .background(tint)
                    .border(ISLAND_BORDER, OgnelissTheme.surfaces.divider, shape),
                content = content
            )
        }
    }
}

/**
 * Цвет поля на острове: поиск, «Кому», «Сообщение» — оттенок поверх стекла острова.
 *
 * 27.12.2026, автор: «поле ввода почти не отличается от панели». Было: клавиша
 * (PanelColors.key) с прозрачностью 0,7 — в светлой теме белое на почти белом стекле,
 * 1,04 : 1. Стало: немного цвета текста поверх острова. Поле темнее его в светлой теме
 * и светлее в тёмной — при любой цветовой теме, цветах обоев и ленте под стеклом.
 * Подсказка в таком поле — onSurfaceVariant: outline на нём бледнее 4,5 : 1.
 * Высокий контраст — плотная клавиша, как была.
 */
@Composable
@ReadOnlyComposable
internal fun islandFieldColor(): Color {
    // Свои цвета панели («Малахит», 2.12.4) — поле того же тона, что кнопки
    if (OgnelissTheme.surfaces.outlined || OgnelissTheme.surfaces.key != Color.Unspecified) return PanelColors.key()
    val scheme = MaterialTheme.colorScheme
    return scheme.onSurface.copy(alpha = if (scheme.surface.luminance() > 0.5f) FIELD_TINT_LIGHT else FIELD_TINT_DARK)
}

/**
 * ЛЕНТА ПОД ОСТРОВОМ — ДЛЯ РАЗМЫТИЯ (Android 12+).
 *
 * Экран помечает свою ленту [panelBackdropSource]: она рисуется в слой
 * ([GraphicsLayer]), а остров рисует тот же слой у себя за спиной со сдвигом
 * и размытием. Ленту и остров ставят рядом, а не друг в друга (содержимое и
 * bottomBar каркаса): слой, который рисует сам себя, зациклил бы отрисовку.
 *
 * null — размытия нет (Android 11 и ниже: RenderEffect с 12-го).
 */
@Stable
class PanelBackdrop internal constructor(internal val layer: GraphicsLayer) {
    /** Где лента в окне: остров сдвигает слой на разницу положений. */
    internal var sourceOffset by mutableStateOf(Offset.Zero)

    /**
     * Кадр ленты. Лента перерисовалась (прокрутка, новые строки) — остров
     * перерисовывает размытие вслед: читает счётчик в своей отрисовке.
     */
    internal var frame by mutableIntStateOf(0)

    /** Цвет страницы под лентой: белый список или серо-голубая карточка. */
    internal var page by mutableStateOf(Color.Unspecified)
}

/** Лента экрана для острова; задаёт экран вокруг своей нижней панели. */
val LocalPanelBackdrop = staticCompositionLocalOf<PanelBackdrop?> { null }

/**
 * Слой ленты для острова; null — системе размытие недоступно.
 * [page] — цвет страницы экрана под лентой (каркас, containerColor).
 */
@Composable
fun rememberPanelBackdrop(page: Color = MaterialTheme.colorScheme.background): PanelBackdrop? {
    // Версия системы за время жизни экрана не меняется: ветка всегда одна
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { PanelBackdrop(layer) }
    // Тема сменилась — остров перерисует подложку новым цветом страницы
    SideEffect { backdrop.page = page }
    return backdrop
}

/**
 * Нижняя панель экрана с лентой [backdrop] за спиной. Только вокруг панели
 * (bottomBar каркаса), не вокруг всего экрана: остров внутри своей же ленты
 * рисовал бы сам себя.
 */
@Composable
fun WithPanelBackdrop(backdrop: PanelBackdrop?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPanelBackdrop provides backdrop, content = content)
}

/**
 * Пометить ленту экрана: рисуется как обычно и заодно — в слой [backdrop].
 * null — ничего не меняет.
 */
fun Modifier.panelBackdropSource(backdrop: PanelBackdrop?): Modifier =
    if (backdrop == null) this else this
        .onGloballyPositioned { backdrop.sourceOffset = it.positionInWindow() }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
            // Без чтения: лента не должна подписываться на собственный счётчик
            Snapshot.withoutReadObservation { backdrop.frame++ }
        }

/**
 * Подложка острова: страница, на ней — лента со сдвигом, всё размыто.
 *
 * Страница — снизу и плотно: лента прозрачна между строками, и без неё
 * сквозь размытую копию проступал бы чёткий текст ленты под островом.
 * Размывается отдельный слой: размытие самого острова смазало бы и кнопки.
 */
@Composable
private fun frostedBackdrop(backdrop: PanelBackdrop): Modifier {
    val blurLayer = rememberGraphicsLayer()
    val density = LocalDensity.current
    // Один эффект на экран: не создаётся заново на каждом кадре прокрутки
    val blur = remember(density) {
        val radius = with(density) { GLASS_BLUR.toPx() }
        BlurEffect(radius, radius, TileMode.Clamp)
    }
    val fallbackPage = MaterialTheme.colorScheme.background
    val islandOffset = remember { mutableStateOf(Offset.Zero) }
    return Modifier
        .onGloballyPositioned { islandOffset.value = it.positionInWindow() }
        .drawBehind {
            backdrop.frame // перерисовка вслед за лентой
            val shift = backdrop.sourceOffset - islandOffset.value
            blurLayer.renderEffect = blur
            blurLayer.clip = true
            val page = backdrop.page.takeOrElse { fallbackPage }
            blurLayer.record {
                drawRect(page)
                translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(blurLayer)
        }
}

/**
 * Поля каркаса без нижнего: его лента берёт внутренним отступом снизу
 * (contentPadding = высота панели из каркаса), чтобы уходить под остров.
 */
fun PaddingValues.withoutBottom(layoutDirection: LayoutDirection): PaddingValues = PaddingValues(
    start = calculateStartPadding(layoutDirection),
    top = calculateTopPadding(),
    end = calculateEndPadding(layoutDirection),
    bottom = 0.dp
)

/** То же в составной функции — направление письма берётся у экрана. */
@Composable
@ReadOnlyComposable
fun PaddingValues.withoutBottom(): PaddingValues = withoutBottom(LocalLayoutDirection.current)

/** Поле острова от края экрана — как у карточек (14 dp). */
private val ISLAND_INSET = FlowUi.groupInset

/** Зазор под островом и над ним: между ним и навигацией видна лента. */
private val ISLAND_GAP = Space.s

/** Край острова — как у карточки. */
private val ISLAND_BORDER = CARD_BORDER

/**
 * Плотность подложки над размытой лентой (Android 12+): лента угадывается,
 * но кнопки и подписи читаются так же, как на плотной панели.
 */
private const val GLASS_ALPHA = 0.72f

/** Без размытия (Android 11 и ниже) — плотнее: чёткий текст под кнопками мешал бы. */
private const val HAZE_ALPHA = 0.94f

/** Оттенок поля на острове ([islandFieldColor]): около 1,2 : 1 к острову в светлой теме, 1,4 : 1 в тёмной. */
private const val FIELD_TINT_LIGHT = 0.08f
private const val FIELD_TINT_DARK = 0.12f

/** Размытие ленты под островом. */
private val GLASS_BLUR = 24.dp
