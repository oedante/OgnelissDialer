package com.ogneliss.dialer.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * «МАЛАХИТ» — ОСНОВНОЕ ОФОРМЛЕНИЕ (2.12.4, концепция владельца).
 *
 * Было: нейтральные серые и синий акцент, те же, что в Ogneliss Mail, — по цвету диалер
 * не отличался от почты. Стало: мятная страница, белые группы, тёмно-зелёный акцент;
 * в тёмной теме — сине-зелёная ночь с мятным акцентом, а экран вызова всегда тёмный.
 *
 * В отличие от остальных тем (ThemePresetMath поворачивает серые «Классики» к своему тону)
 * здесь цвета заданы поимённо: оттенки страниц, групп и плашек подобраны друг к другу,
 * и одним поворотом их не получить. Контраст текста — не ниже 4,5 : 1 на каждой
 * поверхности, проверяет MalachiteTest. Зелёный акцент и зелёный звонка — разные цвета:
 * у звонка он чище и всегда рядом с трубкой.
 */
internal object Malachite {

    val light: ColorScheme = lightColorScheme(
        primary = Color(0xFF075750),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCFF0E4),
        onPrimaryContainer = Color(0xFF0A473F),
        inversePrimary = Color(0xFF9DE7CE),
        secondary = Color(0xFF435F62),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFCFF0E4),
        onSecondaryContainer = Color(0xFF0A473F),
        tertiary = Color(0xFF076143),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFD7F0DF),
        onTertiaryContainer = Color(0xFF0B3B2B),
        error = Color(0xFFA52739),
        onError = Color.White,
        errorContainer = Color(0xFFFFDFDF),
        onErrorContainer = Color(0xFF5C0F1C),
        background = Color(0xFFF3F7F6),
        onBackground = Color(0xFF102E31),
        surface = Color(0xFFF3F7F6),
        onSurface = Color(0xFF102E31),
        surfaceVariant = Color(0xFFE6EEEC),
        onSurfaceVariant = Color(0xFF435F62),
        surfaceContainerLowest = Color.White,
        // Строки списков: белые на мятной странице
        surfaceContainerLow = Color.White,
        surfaceContainer = Color(0xFFE6EEEC),
        surfaceContainerHigh = Color.White,
        surfaceContainerHighest = Color(0xFFDFE9E6),
        surfaceBright = Color.White,
        surfaceDim = Color(0xFFD5E1DD),
        surfaceTint = Color.Transparent,
        // Им пишут и вторичный текст — норма текста, а не линии
        outline = Color(0xFF4D696B),
        outlineVariant = Color(0xFFDCE7E3),
        scrim = Color.Black,
        inverseSurface = Color(0xFF143F41),
        inverseOnSurface = Color(0xFFEFF8F5)
    )

    val dark: ColorScheme = darkColorScheme(
        primary = Color(0xFF9DE7CE),
        onPrimary = Color(0xFF123535),
        primaryContainer = Color(0xFF24534F),
        onPrimaryContainer = Color(0xFFC3F6E5),
        inversePrimary = Color(0xFF075750),
        secondary = Color(0xFFB6CDCE),
        onSecondary = Color(0xFF16323A),
        secondaryContainer = Color(0xFF24534F),
        onSecondaryContainer = Color(0xFFC3F6E5),
        tertiary = Color(0xFF9BE9BD),
        onTertiary = Color(0xFF0E3325),
        tertiaryContainer = Color(0xFF13392E),
        onTertiaryContainer = Color(0xFFC3F6E5),
        error = Color(0xFFFFABB2),
        onError = Color(0xFF4F1019),
        errorContainer = Color(0xFF6E2430),
        onErrorContainer = Color(0xFFFFDADD),
        background = Color(0xFF111E29),
        onBackground = Color(0xFFF6FAF9),
        surface = Color(0xFF111E29),
        onSurface = Color(0xFFF6FAF9),
        surfaceVariant = Color(0xFF293E4B),
        onSurfaceVariant = Color(0xFFB6CDCE),
        surfaceContainerLowest = Color(0xFF0C161F),
        surfaceContainerLow = Color(0xFF1E303D),
        surfaceContainer = Color(0xFF1E303D),
        surfaceContainerHigh = Color(0xFF243845),
        surfaceContainerHighest = Color(0xFF2E4552),
        surfaceBright = Color(0xFF354E5C),
        surfaceDim = Color(0xFF0C161F),
        surfaceTint = Color.Transparent,
        outline = Color(0xFF9AB4B6),
        outlineVariant = Color(0xFF435660),
        scrim = Color.Black,
        inverseSurface = Color(0xFFDDEBE8),
        inverseOnSurface = Color(0xFF143F41)
    )

    /** Чёрный фон (AMOLED): страница погашена, группы темнее обычных — но отделяются от неё. */
    val black: ColorScheme = dark.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0E1920),
        surfaceContainer = Color(0xFF13212A),
        surfaceContainerHigh = Color(0xFF182A34),
        surfaceContainerHighest = Color(0xFF213642)
    )

    /** Экран вызова: те же тона на тёмной сцене (MalachiteAmbient), подписи светлее — под ними свет. */
    val call: ColorScheme = dark.copy(
        primary = Color(0xFFB3F2D6),
        background = Color(0xFF101E2C),
        surface = Color(0xFF101E2C),
        onSurfaceVariant = Color(0xFFD3E6E5),
        outline = Color(0xFFC8DCDB)
    )

    private val lightSims = SimMarks(
        text = listOf(Color(0xFF344F7B), Color(0xFF0A504A)),
        fill = listOf(Color(0xFFE8EEF9), Color(0xFFDDF2EA))
    )
    private val darkSims = SimMarks(
        text = listOf(Color(0xFFDBEAFF), Color(0xFFC7FFEB)),
        fill = listOf(Color(0xFF334A63), Color(0xFF205349))
    )

    val lightSurfaces = OgnelissSurfaces(
        tintedPage = light.background,
        listBand = Color(0xFFE6EEEC),
        tintBand = Color(0xFFDFE9E6),
        card = Color.White,
        cardBorder = Color.Transparent,
        avatarRing = Color(0xFFBFD0CB),
        avatarGlyph = Color(0xFF8AA5A3),
        divider = Color(0xFFDCE7E3),
        navIndicator = Color(0xFFCFF0E4),
        // Белая панель, кнопки на ней — тоном: у остальных тем наоборот
        panel = Color.White,
        key = Color(0xFFE6EEEC),
        centerButton = Color(0xFF143F41),
        onCenterButton = Color.White,
        hero = Color(0xFFD1EDE6),
        call = Color(0xFF086246),
        callIcon = Color(0xFF086246),
        simMarks = lightSims,
        pastelPortraits = true
    )

    val darkSurfaces = OgnelissSurfaces(
        tintedPage = dark.background,
        listBand = Color(0xFF1E303D),
        tintBand = Color(0xFF293E4B),
        card = Color(0xFF1E303D),
        cardBorder = Color.Transparent,
        avatarRing = Color(0xFF435660),
        avatarGlyph = Color(0xFF8FA9AC),
        divider = Color(0xFF435660),
        navIndicator = Color(0xFF24534F),
        centerButton = Color(0xFFB5EDDA),
        onCenterButton = Color(0xFF123535),
        hero = Color(0xFF24494B),
        // Под белым словом и трубкой: светлая мята концепции — только у значков
        call = Color(0xFF0E7A57),
        callIcon = Color(0xFFA5EFC5),
        simMarks = darkSims,
        pastelPortraits = true
    )

    val blackSurfaces = darkSurfaces.copy(
        tintedPage = Color.Black,
        listBand = Color(0xFF13212A),
        tintBand = Color(0xFF182A34),
        card = Color(0xFF0E1920),
        cardBorder = Color(0xFF21313B),
        divider = Color(0xFF2A3C47)
    )
}

/** Метки SIM по слоту: слово и плашка под ним. Слотов больше двух — палитра SimColors. */
@Immutable
class SimMarks(private val text: List<Color>, private val fill: List<Color>) {
    fun text(slotIndex: Int): Color? = text.getOrNull(slotIndex)
    fun fill(slotIndex: Int): Color? = fill.getOrNull(slotIndex)
}

/** Цвета экрана вызова «Малахита»: кнопки, плашка состояния и сцена под ними. */
internal object MalachiteCallTones {
    val answer = Color(0xFFA5EFC5)
    val onAnswer = Color(0xFF13392E)
    val decline = Color(0xFFB9293D)
    val live = Color(0xFF123D3E)
    val onLive = Color(0xFFB9FFDA)
    val idle = Color(0xFF123439)

    val pageTop = Color(0xFF16383E)
    val pageBottom = Color(0xFF101E2C)
    val glow = Color(0xFF28665F)
    val side = Color(0xFF1D4048)
    val line = Color(0xFF7FDDC4)
    val halo = Color(0xFFB3F2D6)
}
