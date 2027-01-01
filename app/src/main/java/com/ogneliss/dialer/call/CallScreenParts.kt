package com.ogneliss.dialer.call

import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.drawBehind
import com.ogneliss.dialer.ui.theme.PanelColors
import androidx.compose.foundation.border
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxScope
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout

/*
 * Общий вид экранов вызова (1.3.4, 04.10.2026): фото звонящего на весь
 * экран, светлый текст поверх, светлые значки строки состояния.
 * Пользуются InCallActivity (настоящий вызов) и FakeCallActivity
 * (псевдозвонок) — псевдозвонок должен выглядеть как настоящий входящий,
 * иначе подделку видно с первого взгляда.
 */

/**
 * Фото звонящего под всем экраном (1.3.4). Затемнение сверху сильнее:
 * там имя, состояние и значки строки состояния; снизу — слегка, под край
 * панели. Фото — тот же PHOTO_URI, что у круглого портрета.
 */
@Composable
internal fun CallPhotoBackground(photoUri: String) {
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = photoUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = PICTURE_CROP,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.60f),
                        0.45f to Color.Black.copy(alpha = 0.15f),
                        1f to Color.Black.copy(alpha = 0.35f)
                    )
                )
        )
    }
}

/**
 * ФОТО ПО ШИРИНЕ ЭКРАНА (2.6.0, CallPhotoStyle.WIDTH — форум,
 * oleg_p: «на весь экран значительная часть изображения съедается»).
 *
 * Сверху, от края до края экрана и под строкой состояния, высотой [height].
 * Сверху — лёгкое затемнение под часы и значки (как у фото на весь экран),
 * снизу фото плавно уходит в цвет страницы: края нет, и имя под ним стоит
 * на ровном фоне, в цветах темы. Фон страницы рисует PlainCallBackground —
 * здесь только фото. Высоту считает экран вызова (photoTopHeight).
 *
 * ВСЕГДА ВО ВСЮ ШИРИНУ (2.10.3, форум, qwertuk: «первая картинка — когда
 * я набираю номер, а вторая — когда на той стороне берут трубку. Картинка
 * так должна уменьшаться при ответе?»; «и такая же маленькая картинка при
 * входящем»). Было: квадрат со стороной «ширина экрана, но не выше места
 * над кнопками». Пока идёт набор, кнопок мало, и квадрат вставал во всю
 * ширину; при ответе добавлялся второй ряд кнопок, у входящего — ползунок
 * ответа, и квадрат сжимался до двух третей ширины посередине — выбранное
 * «по ширине экрана» на деле не выполнялось. Стало: ширина всегда экранная,
 * а когда высоты не хватает на квадрат, фото обрезается сверху и снизу
 * поровну (ContentScale.Crop): у фото контакта лицо обычно в середине.
 *
 * ФОТО ЦЕЛИКОМ, НА РАЗМЫТОЙ ПОДЛОЖКЕ (2.11.9, автор по видео звонка: «если
 * фото выбрано по ширине экрана, то при установке звонка фото уходит за
 * экран»). Обрезка 2.10.3 съедала верх фото: при ответе высоты под фото
 * остаётся две трети ширины, и квадрат терял по шестой части сверху и
 * снизу, а сверху ещё и полосу под строкой состояния — на телефоне шириной
 * 392 dp не видно было около 90 dp фото, у человека — макушки и лба.
 * Стало: фото целиком, ниже строки состояния, по высоте (ContentScale.Fit);
 * полоса по-прежнему во всю ширину — по бокам и под строкой состояния то же
 * фото, растянутое и размытое, под лёгкой вуалью цвета страницы. Размытие —
 * крошечной копией (её растягивание размывает на любой версии Android),
 * с Android 12 — ещё и Modifier.blur.
 */
@Composable
internal fun BoxScope.CallPhotoTop(photoUri: String, height: Dp, statusBar: Dp) {
    if (height <= 0.dp) return
    val page = MaterialTheme.colorScheme.surface
    val context = LocalContext.current
    val backdrop = remember(photoUri) {
        ImageRequest.Builder(context).data(photoUri).size(PHOTO_TOP_BACKDROP_PX).build()
    }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(height)
    ) {
        AsyncImage(
            model = backdrop,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(PHOTO_TOP_BACKDROP_BLUR)
        )
        Box(Modifier.fillMaxSize().background(page.copy(alpha = PHOTO_TOP_BACKDROP_VEIL)))
        // Само фото — целиком, под строкой состояния ничего не прячется
        AsyncImage(
            model = photoUri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(top = statusBar)
        )
        // Затемнение под часы и значки — полоса строки состояния и чуть ниже
        Box(
            Modifier
                .fillMaxWidth()
                .height(statusBar + Space.l)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)))
        )
        // Снизу фото уходит в цвет страницы: края нет, имя стоит на ровном фоне
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.86f to Color.Transparent, 1f to page))
        )
    }
}

/** Подложка фото «по ширине» (2.11.9): сторона крошечной копии, px — растянутая, она размыта. */
private const val PHOTO_TOP_BACKDROP_PX = 48

/** Размытие подложки с Android 12 (ниже Modifier.blur ничего не делает). */
private val PHOTO_TOP_BACKDROP_BLUR = 24.dp

/** Вуаль цвета страницы над подложкой: само фото — ярче её. */
private const val PHOTO_TOP_BACKDROP_VEIL = 0.35f

/**
 * Сколько фото «по ширине» уходит под имя (2.6.0): нижняя полоса, где фото
 * уже почти растворилось в фоне. Имя начинается на ней — без пустой
 * полосы между фото и именем.
 */
internal val PHOTO_TOP_OVERLAP = 24.dp

/** Меньше этого фото по ширине не показывается — место отдаётся имени (2.6.0). */
internal val PHOTO_TOP_MIN = 120.dp

/**
 * Высота фото «по ширине» (2.6.0; до 2.10.3 — сторона квадрата): ширина
 * экрана [screenWidth] — фото квадратное и видно целиком, — но не больше
 * места над кнопками. [topArea] — высота верхней части экрана под строкой
 * состояния (над кнопками), [statusBar] — высота строки состояния (фото
 * уходит под неё), [identity] — высота имени и подписей, [gap] — отступ
 * под ними. Меньше [min] — фото не показывается: имя важнее. Ширина фото —
 * всегда экранная (CallPhotoTop).
 */
internal fun photoTopHeight(
    screenWidth: Dp,
    topArea: Dp,
    statusBar: Dp,
    identity: Dp,
    gap: Dp,
    min: Dp
): Dp {
    if (topArea <= 0.dp) return 0.dp
    val byHeight = topArea + statusBar + PHOTO_TOP_OVERLAP - identity - gap
    val side = minOf(screenWidth, byHeight)
    return if (side < min) 0.dp else side
}

/**
 * Светлые цвета для блока «кто звонит» поверх фото (1.3.4).
 * Подмена цветов темы, а не правка CallerIdentity и CallStatusLine:
 * они берут onSurface, onSurfaceVariant и outline — здесь те же роли
 * становятся светлыми, а фоны плашек (surfaceContainer*) — затемнением.
 * Шрифты и формы — прежние.
 */
@Composable
internal fun OnPhotoColors(
    enabled: Boolean,
    /**
     * Цвет текста (2.7.6): над фото на весь экран — белый, над своим снимком —
     * белый или почти чёрный по яркости снимка (customCallTextColor).
     */
    text: Color = Color.White,
    /** Кнопки разговора прямо на фото (2.10.3): разбор ниже, у [onPhotoControls]. */
    controls: Boolean = false,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        content()
        return
    }
    val scheme = MaterialTheme.colorScheme
    // Под тёмным текстом плашки светлые, под белым — затемнение, как было
    val darkText = text.luminance() < 0.5f
    val veil = if (darkText) Color.White else Color.Black
    val onPhoto = scheme.copy(
        onSurface = text,
        onSurfaceVariant = text.copy(alpha = 0.85f),
        outline = text.copy(alpha = 0.75f),
        primary = text,
        /*
         * Плашки («Соединение…») — затемнение, а не светлый контейнер
         * темы (05.10.2026, скриншот автора): белый текст на светлой
         * плашке поверх фото был почти не виден.
         */
        surfaceContainerHighest = veil.copy(alpha = if (darkText) 0.55f else 0.40f),
        surfaceContainerHigh = veil.copy(alpha = if (darkText) 0.50f else 0.35f),
        surfaceContainer = veil.copy(alpha = if (darkText) 0.45f else 0.30f)
    )
    MaterialTheme(
        colorScheme = if (controls) onPhotoControls(onPhoto, text, darkText) else onPhoto,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography
    ) {
        CompositionLocalProvider(
            LocalContentColor provides text,
            LocalCallTextOnImage provides text,
            content = content
        )
    }
}

/*
 * КНОПКИ РАЗГОВОРА ПРЯМО НА ФОТО (2.10.3, форум: в режиме «На весь экран»
 * изображение должно полностью заменять фон).
 *
 * Было: под кнопками — панель цвета темы, и нижнюю половину фото она
 * закрывала. Стало: панели нет, фото — до самого низа, под кнопками его
 * мягко затемняет CallControlsScrim. На тёмном фото цвета темы не годятся:
 * подписи и значки светлой темы тёмные, а белые круглые клавиши с тёмным
 * значком после подмены onSurface на белый стали бы белыми с белым. Поэтому
 * кнопки — «стеклянные», как на экранах вызова с фото у других звонилок:
 * выключенная — полупрозрачный светлый круг с белым значком, включённая —
 * белый круг с тёмным значком; карточки (второй вызов, конференция,
 * дорожка ответа, поле заметки) — тоже полупрозрачные, текст белый.
 * surface прозрачная: по её яркости PanelColors выбирает клавиши тёмной
 * темы (surfaceContainerHighest), а они здесь — стекло.
 */
private fun onPhotoControls(base: androidx.compose.material3.ColorScheme, text: Color, darkText: Boolean) = base.copy(
    onPrimary = if (darkText) Color.White else Color.Black,
    outlineVariant = text.copy(alpha = 0.35f),
    surface = Color.Transparent,
    surfaceContainerLowest = text.copy(alpha = GLASS_ALPHA),
    surfaceContainerLow = text.copy(alpha = GLASS_ALPHA),
    surfaceContainer = text.copy(alpha = GLASS_ALPHA),
    surfaceContainerHigh = text.copy(alpha = GLASS_ALPHA),
    surfaceContainerHighest = text.copy(alpha = GLASS_ALPHA),
    secondaryContainer = text.copy(alpha = GLASS_ALPHA),
    onSecondaryContainer = text
)

/** Плотность «стекла» кнопок на фото: круг виден на затемнении, фото сквозь него — тоже. */
private const val GLASS_ALPHA = 0.22f

/**
 * Затемнение под кнопками над фото на весь экран (2.10.3, разбор у
 * [onPhotoControls]): от верхнего края места кнопок [top] — плавный вход
 * на [CONTROLS_SCRIM_FADE], ниже ровно, до самого низа экрана, под
 * навигацией тоже. Вместе с затемнением самого фото (CallPhotoBackground)
 * под подписями кнопок — около двух третей чёрного: белый текст с тенью
 * читается и на светлом снимке, а фото всё ещё видно.
 */
@Composable
internal fun BoxScope.CallControlsScrim(top: Dp) {
    val fade = with(androidx.compose.ui.platform.LocalDensity.current) { CONTROLS_SCRIM_FADE.toPx() }
    Box(
        Modifier
            .matchParentSize()
            .padding(top = top)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = CONTROLS_SCRIM_ALPHA)),
                    startY = 0f,
                    endY = fade
                )
            )
    )
}

private val CONTROLS_SCRIM_FADE = 64.dp
private const val CONTROLS_SCRIM_ALPHA = 0.55f

/**
 * ТЕКСТ ПОВЕРХ СНИМКА (2.7.6): цвет текста, когда под ним фото на весь экран
 * или свой снимок; null — обычный фон. По нему номер становится крупнее
 * и чётче, а под имя и номер ложится мягкая тень (форум, Saxena1: «сделайте
 * цифры номера чёткими и крупными, когда установлены собственные обои»).
 */
internal val LocalCallTextOnImage = staticCompositionLocalOf<Color?> { null }

/** Снимок во весь экран: сверху срезается меньше, чем снизу (CallBackgroundLayer.CROP_TOP_SHARE). */
private val PICTURE_CROP = androidx.compose.ui.BiasAlignment(0f, CallBackgroundLayer.CROP_TOP_SHARE * 2f - 1f)

/**
 * ИМЯ НА СВОЁМ СНИМКЕ ВМЕСТЕ С ПОРТРЕТОМ (2.12.4). Вверх имя не поднять — там портрет, и под ним
 * приходилась середина снимка: номер лежал на чужом лице, оператор не читался. Под имя и состояние
 * ложится полупрозрачная плашка; места она не занимает.
 */
@Composable
internal fun Modifier.callTextPlate(shown: Boolean): Modifier {
    val text = LocalCallTextOnImage.current
    if (!shown || text == null) return this
    val veil = (if (text.luminance() < 0.5f) Color.White else Color.Black).copy(alpha = PLATE_ALPHA)
    return drawBehind {
        val x = Space.l.toPx()
        val y = Space.s.toPx()
        drawRoundRect(
            veil, topLeft = androidx.compose.ui.geometry.Offset(-x, -y),
            size = androidx.compose.ui.geometry.Size(size.width + 2 * x, size.height + 2 * y),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(Space.xl.toPx())
        )
    }
}

private const val PLATE_ALPHA = 0.5f

/** Кнопки-надписи над своим снимком (2.12.4) — цветом его подписей: синий на снимке терялся. */
internal val LocalCallControlsText = staticCompositionLocalOf<Color?> { null }

@Composable
internal fun callTextButtonColors(): androidx.compose.material3.ButtonColors =
    LocalCallControlsText.current?.let { androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = it) }
        ?: androidx.compose.material3.ButtonDefaults.textButtonColors()

/** Тень под текстом поверх снимка: тёмная под белым, светлая под тёмным; без снимка — нет. */
@Composable
internal fun callTextShadow(): androidx.compose.ui.graphics.Shadow? = LocalCallTextOnImage.current?.let { text ->
    androidx.compose.ui.graphics.Shadow(
        color = (if (text.luminance() < 0.5f) Color.White else Color.Black).copy(alpha = 0.45f),
        offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
        blurRadius = 6f
    )
}

/**
 * Номер под именем — один для настоящего и пробного вызова. Над снимком
 * (2.7.6) — 18 sp, средней насыщенности, цветом текста и с тенью; было —
 * 16 sp бледно-серым (outline), на ярком снимке его не было видно.
 */
@Composable
internal fun CallNumberText(text: String) {
    val onImage = LocalCallTextOnImage.current
    androidx.compose.material3.Text(
        text,
        style = androidx.compose.material3.LocalTextStyle.current.copy(
            fontSize = if (onImage != null) FlowUi.callNumberSizeOnImage else FlowUi.callNumberSize,
            fontWeight = if (onImage != null) androidx.compose.ui.text.font.FontWeight.Medium else null,
            shadow = callTextShadow()
        ),
        // onSurfaceVariant, а не outline (2.9.29, этап 7, обзор окон А15): контраст номера был
        // 2,8–3,7 : 1 при норме 4,5 — хуже всего на тёмном фоне «пламя». На фонах экрана вызова
        // onSurfaceVariant — тот же текст с прозрачностью 0,85 вместо 0,75
        color = onImage ?: MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

/**
 * Цвет текста над своим снимком (2.7.6): белый или почти чёрный — что
 * контрастнее снимку под именем с подложкой цвета страницы
 * (CallBackgroundLayer.darkTextOver). null — снимка нет. [nameOnTop] — имя
 * вверху (callNameOnTop): яркость берётся у верхней полосы.
 */
@Composable
internal fun customCallTextColor(bg: CustomCallBackground?, nameOnTop: Boolean): Color? {
    bg ?: return null
    val page = MaterialTheme.colorScheme.surface.luminance().toDouble()
    val bands = bg.seenBands()
    val dark = if (nameOnTop) CallBackgroundLayer.darkTextOver(bands.top, page, CallBackgroundLayer.TOP_BAND_SCRIM)
    else CallBackgroundLayer.darkTextOver(bands.middle, page)
    return if (dark) FlowUi.callTextDark else Color.White
}

/**
 * Цвет подписей под кнопками разговора над своим снимком (2.8.1): по яркости
 * низа снимка с подложкой (CONTROLS_BAND_*). Сами круглые кнопки — на своей
 * подложке и в подстройке не нуждаются. null — снимка нет.
 */
@Composable
internal fun customCallControlsColor(bg: CustomCallBackground?): Color? {
    bg ?: return null
    val page = MaterialTheme.colorScheme.surface.luminance().toDouble()
    return if (CallBackgroundLayer.darkTextOver(bg.seenBands().controls, page, CallBackgroundLayer.CONTROLS_BAND_SCRIM)) {
        FlowUi.callTextDark
    } else Color.White
}

/**
 * КНОПКИ ВЫЗОВА БЕЗ ПОДЛОЖКИ — НАД ЖИВЫМ ФОНОМ (1.6.0).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 22.10: «Можем на экране звонка не делать подложку под кнопки,
 * а чтобы там тоже была анимация?» Серая панель закрывала нижнюю треть
 * экрана, и волны с пятнами живого фона обрывались о её край.
 *
 * Теперь при живом фоне панель прозрачна: волны идут и под кнопками.
 *
 * С 1.6.2 — и на ровном фоне, когда живой фон выключен (отзыв в Google
 * Play: «уберите панель под кнопками даже на чёрном AMOLED-экране, как
 * вы это сделали с экраном живого звонка»): серая полоса на чёрном
 * выглядела заплаткой. Белые кнопки на светлом ровном фоне держатся
 * тем же ободком и тенью, что и над живым фоном. Панель осталась только
 * в высококонтрастной теме, где границы важнее вида. Под фото на весь
 * экран она была до 2.10.3 — теперь там кнопки прямо на фото, «стеклянные»,
 * без ободков (разбор у onPhotoControls).
 *
 * ── Чем кнопки держатся на фоне ────────────────────────────────────────────
 * Белая кнопка на почти белом фоне — 1,05 : 1, её не видно. Поэтому над
 * живым фоном у кнопок и карточек (клавиши тонового набора, второй вызов,
 * конференция, дорожка ответа) — лёгкая тень и тонкий ободок цвета
 * outlineVariant: край виден в светлой теме, а в тёмной кнопка и так
 * светлее фона. Решает [LocalControlsOnAmbient]; на панели — как было.
 */
internal val LocalControlsOnAmbient = staticCompositionLocalOf { false }

/** Край кнопки или карточки над живым фоном: разбор у [LocalControlsOnAmbient]. */
internal fun Modifier.ambientEdge(enabled: Boolean, shape: Shape, ring: Color): Modifier =
    if (!enabled) this
    else this
        .shadow(AMBIENT_EDGE_SHADOW, shape, clip = false)
        .border(AMBIENT_EDGE_RING, ring, shape)

private val AMBIENT_EDGE_SHADOW = 2.dp
private val AMBIENT_EDGE_RING = 1.dp

/**
 * Значки строки состояния — светлые, пока под ними фото (1.3.4): в светлой
 * теме они тёмные и на затемнённом фото терялись бы. При уходе фото —
 * как было.
 */
@Composable
internal fun LightStatusIconsOnPhoto(
    enabled: Boolean,
    /**
     * И кнопки навигации ◁ ○ □ (2.10.3): кнопки разговора прямо на фото
     * без панели — внизу тоже затемнённое фото, а в светлой теме значки
     * навигации тёмные.
     */
    navigation: Boolean = false
) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        if (enabled) controller?.isAppearanceLightStatusBars = false
        onDispose {
            // before получен через controller?. — раз он не null, Kotlin знает,
            // что и controller не null (предупреждение компилятора 05.10)
            if (before != null) controller.isAppearanceLightStatusBars = before
        }
    }
    DisposableEffect(navigation) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightNavigationBars
        if (navigation) controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (before != null) controller.isAppearanceLightNavigationBars = before
        }
    }
}

/**
 * РОВНЫЙ ФОН ЭКРАНА ВЫЗОВА БЕЗ ПАНЕЛИ (1.6.2).
 *
 * Живой фон выключен, фото не на весь экран, панели под кнопками нет:
 * цвет страницы тянется до краёв — под строкой состояния и навигацией
 * тоже. Иначе там проступал бы фон окна (#121316 в тёмной теме), а на
 * чёрном AMOLED это две разные полосы.
 */
@Composable
internal fun BoxScope.PlainCallBackground() {
    Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surface))
}

/**
 * СВОЙ СНИМОК ВМЕСТО ФОНА ВЫЗОВА (2.7.4, CallBackgrounds): во весь экран,
 * под строкой состояния и навигацией тоже, обрезкой по краям. Поверх —
 * вертикальный градиент цвета страницы темы (тот же, что у PlainCallBackground):
 * сверху 0,60 — под имя и состояние, в середине 0,30 — снимок виден, снизу
 * 0,70 — под кнопки без панели. На любом снимке текст темы остаётся читаемым,
 * потому что под ним всегда не меньше трети цвета страницы.
 */
@Composable
internal fun BoxScope.CallCustomBackground(image: androidx.compose.ui.graphics.ImageBitmap) {
    val page = MaterialTheme.colorScheme.surface
    androidx.compose.foundation.Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = PICTURE_CROP,
        modifier = Modifier.matchParentSize()
    )
    Box(
        Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    0f to page.copy(alpha = 0.60f),
                    0.5f to page.copy(alpha = 0.30f),
                    1f to page.copy(alpha = 0.70f)
                )
            )
    )
}

/**
 * Свой снимок фона вызова — загруженный, по отметке (2.7.4). [mark] 0 — снимка
 * нет (или высокий контраст: там фон ровный ради различимости). Пока снимок
 * читается с диска (IO), возвращает null — экран рисует прежний фон, без
 * мигания пустотой; не прочитался — тоже null (причина в журнале).
 *
 * 2.9.7: снимок, раскодированный до первого кадра (CallScreenStart,
 * LocalStartBackground), берётся сразу — экран открывается уже со своим фоном,
 * а не с живым, который через мгновение сменялся снимком.
 */
@Composable
internal fun rememberCustomCallBackground(
    kind: CallBackgrounds.Kind,
    mark: Long
): CustomCallBackground? {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val ready = LocalStartBackground.current?.takeIf { it.kind == kind && it.mark == mark && mark > 0L }?.image
    val image by androidx.compose.runtime.produceState(ready, kind, mark) {
        value = ready ?: if (mark <= 0L) null else loadCustomCallBackground(context, kind)
    }
    return image
}

/** Снимок с диска и яркость его полос (2.7.4); общий для экрана и заготовки до первого кадра (2.9.7). */
internal suspend fun loadCustomCallBackground(
    context: android.content.Context,
    kind: CallBackgrounds.Kind
): CustomCallBackground? = CallBackgrounds.load(context, kind)?.let { bitmap ->
    CustomCallBackground(bitmap.asImageBitmap(), CallBackgrounds.luminanceSample(bitmap))
}

/** Свой снимок и яркость его полос — под именем и под кнопками (2.7.6). После создания не меняется. */
@androidx.compose.runtime.Immutable
internal class CustomCallBackground(
    val image: androidx.compose.ui.graphics.ImageBitmap,
    private val sample: IntArray
) {
    /** Яркость полос той части снимка, что видна на этом экране (2.12.4). */
    @Composable
    fun seenBands(): CallBackgrounds.Bands {
        val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
        return remember(this, window) {
            CallBackgrounds.bands(
                sample, CallBackgroundLayer.visible(image.width, image.height, window.width, window.height),
                landscape = window.width > window.height
            )
        }
    }
}

/**
 * Полоса цвета нижней панели под системной навигацией (1.3.5, 05.10.2026,
 * скриншот автора: в тёмной теме под кнопками ◁ ○ □ просвечивало фото —
 * панель кончалась над навигацией). Высота — системный отступ навигации:
 * лёжа, когда навигация сбоку, полоса нулевой высоты.
 */
@Composable
internal fun BoxScope.NavBarUnderPanel() {
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsBottomHeight(WindowInsets.navigationBars)
            .background(PanelColors.panel())
    )
}

/**
 * ПОРТРЕТ И ИМЯ — БЛИЖЕ К СЕРЕДИНЕ ЭКРАНА (1.7.0).
 *
 * Автор, 24.10, снимок разговора: «портрет при вызове опустим вниз ближе
 * к центру экрана, а то совсем пусто в середине получается». Блок стоял
 * под строкой состояния, а между ним и кнопками — полэкрана пустоты.
 * Теперь лишнее место делится 40 на 60: блок чуть выше середины — там,
 * где глаз ищет лицо. Мало места (раскрыта клавиатура тонов, маленький
 * экран) — смещения нет, и всё как раньше.
 */
internal const val CALL_IDENTITY_BIAS = 0.4f

/**
 * ИМЯ ВВЕРХУ, А НЕ ПОСЕРЕДИНЕ (27.12.2026, снимки пользователя: на своей
 * картинке без фото контакта имя, номер и «Входящий вызов» лежали на лице).
 * Сдвиг 1.7.0 — для портрета в круге или квадрате: без него середина пуста.
 * Когда портрета нет, а под именем картинка — своя ([customPicture]) или фото
 * контакта на весь экран ([photoFullScreen]), — середина и есть её главное,
 * а вверху подложка гуще. Под фото по ширине имя стоит само ([photoTop]);
 * на живом и ровном фоне — по-прежнему ближе к середине.
 */
internal fun callNameOnTop(photoFullScreen: Boolean, customPicture: Boolean, portrait: Boolean, photoTop: Boolean): Boolean =
    photoFullScreen || (customPicture && !portrait && !photoTop)

/** Где по высоте стоит блок «портрет и имя»: 0 — вверху, под фото по ширине — сразу под ним. */
internal fun callIdentityBias(photoTop: Boolean, nameOnTop: Boolean): Float =
    if (photoTop || nameOnTop) 0f else CALL_IDENTITY_BIAS

/** Строка целиком или никак (2.12.4): верхние половинки букв под именем — хуже, чем без строки. */
internal fun Modifier.wholeOrNone(): Modifier = layout { measurable, constraints ->
    val line = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    if (line.height > constraints.maxHeight) layout(0, 0) {} else layout(line.width, line.height) { line.placeRelative(0, 0) }
}

/**
 * ПОРТРЕТ И ПОДПИСИ ПОД НИМ — РАЗМЕР ПОРТРЕТА ПО МЕСТУ (1.5.6).
 *
 * Сначала меряются подписи (имя, номер, состояние), потом портрету
 * отдаётся меньшее из: [widthFraction] ширины, оставшейся высоты
 * и [maxSize]. Меньше [minSize] — портрета нет: имя важнее лица, по нему
 * решают, брать ли трубку. Высота считается при каждой раскладке, поэтому
 * при раскрытии клавиатуры тонов портрет уменьшается вместе с местом,
 * кадр за кадром её анимации.
 *
 * [portrait] получает точный квадрат — свой размер внутри не важен.
 */
@Composable
internal fun AdaptivePortraitColumn(
    portrait: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    gap: Dp = Space.l,
    minSize: Dp = FlowUi.callPortraitMin,
    maxSize: Dp = FlowUi.callPortraitMax,
    widthFraction: Float = FlowUi.CALL_PORTRAIT_WIDTH_FRACTION,
    /**
     * Где стоит блок по высоте, когда места больше, чем нужно (1.7.0):
     * 0 — вверху (как было), 0,5 — посередине. Разбор — CALL_IDENTITY_BIAS.
     */
    verticalBias: Float = 0f,
    /** Подписям — ровно то место, что есть (2.12.4): не вошедшее прячется целиком (wholeOrNone). */
    tight: Boolean = false,
    text: @Composable () -> Unit
) {
    val portraitContent: @Composable () -> Unit = portrait ?: {}
    Layout(
        contents = listOf(portraitContent, text),
        modifier = modifier
    ) { (portraitMeasurables, textMeasurables), constraints ->
        val textPlaceables = textMeasurables.map {
            it.measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = if (tight) constraints.maxHeight else Constraints.Infinity))
        }
        val textHeight = textPlaceables.sumOf { it.height }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth
        else textPlaceables.maxOfOrNull { it.width } ?: 0
        val gapPx = gap.roundToPx()

        var size = 0
        if (portrait != null && portraitMeasurables.isNotEmpty()) {
            val byWidth = (width * widthFraction).toInt()
            val byHeight = if (constraints.hasBoundedHeight) {
                constraints.maxHeight - textHeight - gapPx
            } else {
                Int.MAX_VALUE
            }
            size = minOf(byWidth, byHeight, maxSize.roundToPx())
            if (size < minSize.roundToPx()) size = 0
        }
        val portraitPlaceables = if (size > 0) {
            portraitMeasurables.map { it.measure(Constraints.fixed(size, size)) }
        } else {
            emptyList()
        }

        val contentHeight = (if (size > 0) size + gapPx else 0) + textHeight
        val height = if (constraints.hasBoundedHeight) {
            // Со смещением блок занимает всё место и сам встаёт по высоте
            if (verticalBias > 0f) constraints.maxHeight
            else contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)
        } else {
            contentHeight.coerceAtLeast(constraints.minHeight)
        }
        layout(width, height) {
            var y = ((height - contentHeight) * verticalBias).toInt().coerceAtLeast(0)
            portraitPlaceables.forEach { it.placeRelative((width - it.width) / 2, y) }
            if (size > 0) y += size + gapPx
            textPlaceables.forEach {
                it.placeRelative((width - it.width) / 2, y)
                y += it.height
            }
        }
    }
}
