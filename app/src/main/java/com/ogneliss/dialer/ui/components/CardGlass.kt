package com.ogneliss.dialer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.call.GlassColors
import com.ogneliss.dialer.call.rememberWallpaperColors
import com.ogneliss.dialer.ui.theme.OgnelissTheme
import com.ogneliss.dialer.ui.theme.PhotoPalette

/*
 * ══════════════════════════════════════════════════════════════════════════
 * СТЕКЛЯННАЯ КАРТОЧКА КОНТАКТА (2.10.6)
 * ══════════════════════════════════════════════════════════════════════════
 * Владелец, по снимку карточки: «Давай попробуем изменить дизайн карточки
 * контакта/звонка в соответствии с последними изменениями дизайна
 * приложения». Последние изменения — живой фон вызова «Стекло и жидкий
 * свет» (2.10.5) и нижние панели островом. Макет docs/card_glass_2.10.6.png
 * владелец одобрил: «Мне нравится. Делай как на макете».
 *
 * СЛОИ (снизу вверх)
 * • Фон ([cardGlassBackdrop]) — страница карточки, у шапки — три мягких
 *   пятна света: без фото — цвета обоев, как у фона вызова; с фото — цвета
 *   снимка, под обложкой. Ниже шапки свет плавно уходит в цвет страницы:
 *   история и сведения — на ровном фоне. Без фото — два стеклянных круга
 *   у краёв (матовая заливка и светлая кромка, как на фоне вызова).
 *   Без анимации; при прокрутке уезжает медленнее списка (параллакс).
 * • Карточки разделов — матовое стекло ([CardGlass]): полупрозрачная
 *   заливка цвета карточки и кромка в 1 dp, светлая со стороны света
 *   (слева сверху) — OgnelissCard и GroupedRow. Тени нет — как и у обычных
 *   карточек (OgnelissPanel: «Тени нет намеренно»).
 * • Шапка без фото — аватар в стеклянном ободке, за ним ореол тона обоев;
 *   с фото — лист страницы над снимком матовый (SubscriberHeader).
 * • Круги быстрых действий — матовые, с кромкой.
 *
 * ГДЕ НЕТ
 * • Высококонтрастная тема: границы важнее вида — карточки как были.
 * • Чёрный фон (AMOLED, «Полночь», чёрный с цветами системы): страница
 *   должна остаться чёрной, свет на ней — уже не чёрный фон.
 *
 * ЧИТАЕМОСТЬ
 * Тоны света подгоняются как у фона вызова (GlassColors.lights,
 * PhotoPalette.fitToText): основной текст, подписи и синие заголовки
 * разделов на каждом тоне проходят AA. Карточка поверх — ещё светлее
 * (в тёмной теме — темнее), контраст текста в ней только растёт.
 *
 * ПОЧЕМУ ЛЁГКИЙ
 * Без размытия: «стекло» — полупрозрачная заливка и кромка. Градиенты фона
 * строятся при смене размера или цвета (drawWithCache), при прокрутке фон
 * только сдвигается — перерисовка без пересчёта.
 */

/**
 * Цвета стекла карточки: заливка, кромка, круги действий, ореол аватара.
 * null в [LocalCardGlass] — обычный вид (вне карточки, высокий контраст,
 * чёрный фон).
 */
@Immutable
class CardGlass(
    /** Заливка карточки раздела — цвет карточки, полупрозрачный. */
    val fill: Color,
    /** Кромка: со стороны света, в середине, с обратной стороны. */
    val rimLit: Color,
    val rimShade: Color,
    val rimBack: Color,
    /** Кромка строк истории — ровная: строка — часть общей карточки дня. */
    val rimFlat: Color,
    /** Круги быстрых действий и их кромка. */
    val key: Color,
    val keyRim: Color,
    /** Ореол за аватаром — тон первого цвета света. */
    val glow: Color,
    val dark: Boolean
) {
    /** Цвет для MaterialTheme внутри карточки: тон заливки, но прозрачный — строки не кладут второй слой. */
    val clearFill: Color get() = fill.copy(alpha = 0f)

    /** Кромка карточки: светлее слева сверху, почти не видна в середине. */
    fun rim(): Brush = Brush.linearGradient(
        0f to rimLit,
        GLASS_RIM_MIDDLE to rimShade,
        1f to rimBack
    )

    companion object {
        fun of(card: Color, dark: Boolean, glow: Color): CardGlass = if (dark) {
            CardGlass(
                fill = card.copy(alpha = FILL_DARK),
                rimLit = white(0.28f), rimShade = white(0.05f), rimBack = white(0.12f),
                rimFlat = white(0.08f),
                key = white(0.10f), keyRim = white(0.10f),
                glow = glow.copy(alpha = GLOW_DARK),
                dark = true
            )
        } else {
            CardGlass(
                fill = card.copy(alpha = FILL_LIGHT),
                rimLit = white(0.95f), rimShade = white(0.35f), rimBack = white(0.60f),
                rimFlat = white(0.70f),
                key = card.copy(alpha = KEY_LIGHT), keyRim = white(0.90f),
                glow = glow.copy(alpha = GLOW_LIGHT),
                dark = false
            )
        }

        private fun white(alpha: Float) = Color.White.copy(alpha = alpha)
    }
}

/** Стекло темы со своими панелями («Малахит», 2.12.4): карточки и кнопки — её цветом, без дымки. */
internal fun CardGlass.Companion.solid(card: Color, key: Color, dark: Boolean): CardGlass = CardGlass(
    fill = card, rimLit = Color.Transparent, rimShade = Color.Transparent, rimBack = Color.Transparent,
    rimFlat = Color.Transparent, key = key, keyRim = Color.Transparent, glow = Color.Transparent, dark = dark
)

/** Стекло карточки контакта; задаёт SubscriberScreen вокруг шапки, списка и острова. */
val LocalCardGlass = staticCompositionLocalOf<CardGlass?> { null }

/**
 * Тоны света фона карточки: три пятна и ореол аватара. Пока снимок
 * читается — цвета страницы (свет не виден), потом плавно проявляются.
 * Тоны пятен — State: читаются при отрисовке фона, и проявление цвета
 * не пересобирает экран на каждом кадре. Ореол — без анимации: он
 * в стекле карточек (LocalCardGlass), смена — пересборка всего списка.
 */
@Stable
class CardLights internal constructor(
    private val toneA: State<Color>,
    private val toneB: State<Color>,
    private val toneC: State<Color>,
    val glow: Color
) {
    val a: Color get() = toneA.value
    val b: Color get() = toneB.value
    val c: Color get() = toneC.value
}

/** Цели тонов света: три пятна и ореол. */
@Immutable
private data class LightTargets(val a: Color, val b: Color, val c: Color, val glow: Color)

/** Стекло доступно на этой теме: не высокий контраст и не чёрный фон. */
@Composable
fun cardGlassAllowed(): Boolean {
    val surfaces = OgnelissTheme.surfaces
    return !surfaces.outlined && surfaces.tintedPage.luminance() > BLACK_PAGE_LUMINANCE
}

/**
 * Свет карточки: с фото [photoUri] — цвета снимка, без фото — цвета обоев
 * (Material You; Android 8.1–11 — главные цвета обоев; не прочитались —
 * акцент темы и соседние тона). [page] — цвет страницы: им свет «не виден».
 */
@Composable
internal fun rememberCardLights(photoUri: String?, page: Color): CardLights {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val main = scheme.onSurface.toArgb()
    val muted = scheme.onSurfaceVariant.toArgb()
    // Заголовки разделов («Номера», «Сведения») — синим прямо на фоне
    val caption = scheme.primary.toArgb()
    val wallpaper = rememberWallpaperColors()
    val hasPhoto = !photoUri.isNullOrBlank()
    val photo = rememberPhotoSwatches(photoUri)
    val target = remember(wallpaper, photo, hasPhoto, caption, dark, main, muted, page) {
        val swatches = if (hasPhoto) photo else GlassColors.swatches(wallpaper, caption)
        if (swatches == null) {
            LightTargets(page, page, page, page)
        } else {
            val texts = intArrayOf(main, muted, caption)
            val tones = GlassColors.lights(swatches, dark, texts)
            LightTargets(
                Color(tones[0]), Color(tones[1]), Color(tones[2]),
                Color(PhotoPalette.haloTone(tones[0], dark, texts))
            )
        }
    }
    val a = animateColorAsState(target.a, Motion.light(), label = "cardLightA")
    val b = animateColorAsState(target.b, Motion.light(), label = "cardLightB")
    val c = animateColorAsState(target.c, Motion.light(), label = "cardLightC")
    return remember(a, b, c, target.glow) { CardLights(a, b, c, target.glow) }
}

/**
 * ФОН КАРТОЧКИ: страница, свет у шапки, стеклянные круги (без фото).
 * Модификатор каркаса экрана (его containerColor — прозрачный): рисуется
 * под шапкой, списком и островом.
 *
 * [headerBottom] — низ шапки (с фото — низ обложки) в px от верха фона
 * без прокрутки; [scroll] — насколько список прокручен, px. Оба читаются
 * при отрисовке: прокрутка не пересобирает экран. [belowCover] — свет
 * начинается под обложкой: выше — ровная страница, как край листа.
 * Экран держит модификатор в remember: иначе каждая перекомпоновка
 * строила бы градиенты заново.
 */
internal fun Modifier.cardGlassBackdrop(
    lights: CardLights,
    page: Color,
    /** «Малахит» (2.12.4): ровный тон от верха до конца шапки вместо света и стёкол. */
    hero: Color = Color.Unspecified,
    dark: Boolean,
    panes: Boolean,
    belowCover: Boolean,
    headerBottom: () -> Float,
    scroll: () -> Float
): Modifier = drawWithCache {
    val w = size.width
    // До первого замера шапки — примерная высота: свет не прыгает с верха экрана
    val header = headerBottom().takeIf { it > 0f } ?: (w * HEADER_GUESS)
    val peak = if (dark) LIGHT_PEAK_DARK else LIGHT_PEAK_LIGHT
    val spots = if (belowCover) {
        // С фото — под обложкой: у «Номеров» и краёв первых карточек
        listOf(
            Spot(lights.b, Offset(w * 0.92f, header + w * 0.10f), w * 0.70f),
            Spot(lights.c, Offset(w * 0.55f, header + w * 0.62f), w * 0.62f),
            Spot(lights.a, Offset(w * 0.12f, header + w * 0.30f), w * 0.72f)
        )
    } else {
        // Без фото — как на макете: справа сверху, слева у имени, через середину
        listOf(
            Spot(lights.b, Offset(w * 0.86f, header * 0.33f), w * 0.90f),
            Spot(lights.c, Offset(w * 0.10f, header * 0.85f), w * 0.78f),
            Spot(lights.a, Offset(w * 0.50f, header * 0.42f), w * 0.76f)
        )
    }.map { it.brush(peak) }
    val calmTop = if (belowCover) header + w * CALM_BELOW_COVER else header * CALM_FROM
    val calmEnd = calmTop + CALM_LENGTH.toPx()
    val calm = Brush.verticalGradient(
        *Array(CALM_STEPS + 1) { i ->
            val k = i / CALM_STEPS.toFloat()
            k to page.copy(alpha = smootherstep(k))
        },
        startY = calmTop,
        endY = calmEnd
    )
    // С фото: до низа обложки — ровная страница (там край листа), потом свет проявляется
    val edgeEnd = header + COVER_EDGE.toPx()
    val edge = Brush.verticalGradient(
        *Array(CALM_STEPS + 1) { i ->
            val k = i / CALM_STEPS.toFloat()
            k to page.copy(alpha = 1f - smootherstep(k))
        },
        startY = header,
        endY = edgeEnd
    )
    val glassPanes = if (panes) {
        listOf(
            Pane(Offset(w * 1.0f, header * 0.21f), w * 0.42f),
            Pane(Offset(w * 0.04f, header * 0.70f), w * 0.13f)
        )
    } else emptyList()
    val rimWidth = PANE_RIM.toPx()
    if (hero.isSpecified) {
        // Под обложкой с фото — просто страница: тон шапки там уступил место снимку
        if (belowCover) return@drawWithCache onDrawBehind { drawRect(page) }
        val end = header * HERO_END
        val tone = Brush.verticalGradient(0f to hero, 1f to page, startY = 0f, endY = end)
        return@drawWithCache onDrawBehind {
            drawRect(page)
            translate(top = -scroll()) { drawRect(tone, size = size.copy(height = end)) }
        }
    }

    onDrawBehind {
        drawRect(page)
        // Свет уезжает медленнее списка — карточки скользят над ним
        translate(top = -scroll() * PARALLAX) {
            spots.forEach { (spotBrush, spotCenter, spotReach) -> drawCircle(spotBrush, spotReach, spotCenter) }
            drawRect(calm, topLeft = Offset(0f, calmTop), size = size.copy(height = calmEnd - calmTop))
            drawRect(page, topLeft = Offset(0f, calmEnd), size = size.copy(height = (size.height + header).coerceAtLeast(1f)))
            if (belowCover) {
                drawRect(page, size = size.copy(height = header))
                drawRect(edge, topLeft = Offset(0f, header), size = size.copy(height = edgeEnd - header))
            }
            glassPanes.forEach { pane(it, dark, rimWidth) }
        }
    }
}

/** Тон шапки сходит к странице чуть ниже имени — у первого раздела. */
private const val HERO_END = 1.05f

/** Пятно света: колокол exp(−2,2 x²) до 1,3 радиуса — как у фона вызова. */
private class Spot(val tone: Color, val center: Offset, val radius: Float) {
    fun brush(peak: Float): Triple<Brush, Offset, Float> {
        val reach = radius * LIGHT_REACH
        val stops = Array(LIGHT_STOPS) { i ->
            val d = i / (LIGHT_STOPS - 1f) * LIGHT_REACH
            val bell = if (i == LIGHT_STOPS - 1) 0f else kotlin.math.exp(-2.2f * d * d)
            (i / (LIGHT_STOPS - 1f)) to tone.copy(alpha = tone.alpha * bell * peak)
        }
        return Triple(Brush.radialGradient(*stops, center = center, radius = reach), center, reach)
    }
}

private class Pane(val center: Offset, val radius: Float)

/** Стеклянный круг: матовая заливка (светлее со стороны света) и кромка. */
private fun DrawScope.pane(p: Pane, dark: Boolean, rimWidth: Float) {
    val from = Offset(p.center.x - p.radius, p.center.y - p.radius)
    val to = Offset(p.center.x + p.radius, p.center.y + p.radius)
    drawCircle(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (dark) 0.10f else 0.40f),
            1f to Color.White.copy(alpha = if (dark) 0.02f else 0.12f),
            start = from, end = to
        ),
        p.radius, p.center
    )
    drawCircle(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (dark) 0.40f else 0.90f),
            0.55f to Color.White.copy(alpha = if (dark) 0.04f else 0.12f),
            1f to Color.White.copy(alpha = if (dark) 0.18f else 0.50f),
            start = from, end = to
        ),
        p.radius, p.center, style = Stroke(rimWidth)
    )
}

/**
 * СТЕКЛЯННЫЙ ОБОДОК АВАТАРА (шапка без фото): за аватаром — ореол тона
 * света, мягкая тень чуть ниже, вокруг — матовое кольцо со светлой кромкой.
 * Как ободок аватара на экране вызова (GlassArt.bezel), только неподвижный.
 * Рисуется за содержимым и за своими границами: место занимает только кольцо.
 */
fun Modifier.glassBezel(glass: CardGlass): Modifier = drawBehind {
    val r = size.minDimension / 2f
    val c = center
    // Ореол
    val halo = r * BEZEL_HALO
    drawCircle(
        Brush.radialGradient(
            0f to glass.glow,
            0.45f to glass.glow.copy(alpha = glass.glow.alpha * 0.55f),
            0.75f to glass.glow.copy(alpha = glass.glow.alpha * 0.15f),
            1f to glass.glow.copy(alpha = 0f),
            center = c, radius = halo
        ),
        halo, c
    )
    // Тень — ниже центра и шире кольца
    val shadowR = r * BEZEL_SHADOW_SCALE
    val shadowC = Offset(c.x, c.y + r * BEZEL_SHADOW_DROP)
    val shade = Color.Black.copy(alpha = if (glass.dark) 0.28f else 0.10f)
    drawCircle(
        Brush.radialGradient(0f to shade, 0.8f to shade, 1f to Color.Transparent, center = shadowC, radius = shadowR),
        shadowR, shadowC
    )
    // Матовое кольцо и кромка
    drawCircle(Color.White.copy(alpha = if (glass.dark) 0.10f else 0.45f), r, c)
    val stroke = PANE_RIM.toPx()
    drawCircle(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (glass.dark) 0.32f else 0.95f),
            0.55f to Color.White.copy(alpha = if (glass.dark) 0.05f else 0.35f),
            1f to Color.White.copy(alpha = if (glass.dark) 0.15f else 0.60f),
            start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)
        ),
        r - stroke / 2f, c, style = Stroke(stroke)
    )
}

private fun smootherstep(k: Float): Float {
    val x = k.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

/** Ширина кольца вокруг аватара 112 dp — по 7 dp с каждой стороны (макет: 126 dp). */
val GLASS_BEZEL_WIDTH = 7.dp

// Заливка карточки: светлая — белая на 74 %, тёмная — цвет карточки на 80 %
private const val FILL_LIGHT = 0.74f
private const val FILL_DARK = 0.80f
private const val KEY_LIGHT = 0.78f
private const val GLOW_LIGHT = 0.85f
private const val GLOW_DARK = 0.55f
private const val GLASS_RIM_MIDDLE = 0.55f
/** Чёрный фон (AMOLED) — яркость страницы ниже этой: #121316 тёмной темы — 0,0065. */
private const val BLACK_PAGE_LUMINANCE = 0.004f
private const val LIGHT_STOPS = 10
private const val LIGHT_REACH = 1.3f
private const val LIGHT_PEAK_LIGHT = 0.90f
private const val LIGHT_PEAK_DARK = 0.85f
/** Высота шапки до замера — доля ширины экрана (макет: 330 dp при 360). */
private const val HEADER_GUESS = 0.92f
/** Свет уходит в страницу с 75 % высоты шапки, за 260 dp. */
private const val CALM_FROM = 0.75f
private val CALM_LENGTH = 260.dp
private const val CALM_STEPS = 6
/** С фото свет уходит в страницу ниже обложки на 0,45 ширины экрана. */
private const val CALM_BELOW_COVER = 0.45f
/** С фото: свет проявляется под краем листа за 56 dp. */
private val COVER_EDGE = 56.dp
/** Фон при прокрутке — на 0,6 скорости списка. */
private const val PARALLAX = 0.6f
private val PANE_RIM = 1.2.dp
/** Ореол — до 1,45 радиуса кольца; тень — шире на 22 % и ниже на 7 %. */
private const val BEZEL_HALO = 1.45f
private const val BEZEL_SHADOW_SCALE = 1.22f
private const val BEZEL_SHADOW_DROP = 0.07f
