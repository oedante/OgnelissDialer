package com.ogneliss.dialer.ui.theme

import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.settings.UiScale
import kotlin.math.floor

/**
 * МАСШТАБ ИНТЕРФЕЙСА И РАЗМЕР ШРИФТА — КАК В OGNELISS MAIL (2.2.1).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 11.11.2026: «масштаб давай тоже оттуда возьмём и изменение
 * масштаба. Хочется, чтобы эти два приложения были полностью похожи».
 * Токены размеров у приложений общие (docs/OGNELISS_DESIGN_SYSTEM.md),
 * а масштаб считался по-разному — и на одном телефоне Dialer был на 10 %
 * мельче почты. Теперь расчёт тот же, что в почте (`ui_zoom.dart`,
 * `main.dart`): одинаковые токены × одинаковый масштаб = одинаковый вид.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК
 * ══════════════════════════════════════════════════════════════════════════
 * Внутри темы подменяется плотность (LocalDensity): все размеры в dp
 * и текст умножаются на масштаб z — без правки сотен мест, где они заданы.
 *
 * • «Авто» (по умолчанию): вёрстка рассчитана на телефон шириной 412 dp
 *   при обычном шрифте; z = наименьшая сторона / (412 × t), где t —
 *   множитель шрифта наполовину; с 2.11.15 при крупном шрифте (от 130 %)
 *   масштаб не вмешивается вовсе (UiScaleMath.autoFactor). z от 0,97 —
 *   без изменений (разница незаметна); не меньше 0,85; шаг 1 %.
 *   Планшеты и раскладушки (от 600 dp) не трогаются — у них свои раскладки.
 * • Вручную («Оформление → Масштаб интерфейса»): 85, 90, 95, 100, 110 %.
 * • Текст масштабируется вместе со всем (в почте — FittedBox всего экрана).
 *
 * ── Размер шрифта ──────────────────────────────────────────────────────────
 * «Оформление → Размер шрифта»: множитель 0,8…1,6 ПОВЕРХ размера шрифта
 * Android (не вместо: человек с крупным системным шрифтом не должен получить
 * мелкий текст). Итог (система × настройка) — не больше 2,0: столько даёт сам
 * Android 14+, и Google просит держать такой шрифт без потери текста и кнопок
 * (2.11.14, docs/PLATFORM_GUIDELINES.md, 1.4). Было 1,6 — человек с самым крупным
 * шрифтом в системе получал у нас текст мельче, чем в остальных приложениях.
 * Сама настройка — по-прежнему до 1,6: дальше растёт только вместе с системой.
 *
 * ── Было (1.5.6–2.2.0) ─────────────────────────────────────────────────────
 * Опорная ширина 460 dp, не меньше 0,88, по умолчанию 90 %, текст при
 * уменьшении — мягче (корень масштаба), «Авто» не уменьшало при увеличенном
 * «Размере экрана» Android. Размеры текста были на 1 sp крупнее почты
 * (Type.kt) — вместе с 90 % это давало тот же текст, но всё остальное мельче.
 *
 * ── Что не затрагивается ──────────────────────────────────────────────────
 * Уведомления, ярлыки, виджеты, плитка быстрых настроек и заставка — их
 * рисует система. Отступы системных панелей — в пикселях, пересчитываются.
 */
val LocalUiScaleFactor = staticCompositionLocalOf { 1f }

/*
 * МАСШТАБ — И В ОТДЕЛЬНЫХ ОКНАХ (2.4.0).
 *
 * Автор, 12.11.2026: «масштаб не всегда действует… в разных окнах, панелях,
 * выпадающих списках разные размеры шрифтов». Причина: шторка
 * (ModalBottomSheet), диалог (Dialog), выпадающее меню и Popup открываются
 * отдельным окном Android, и корень этого окна заново задаёт LocalDensity —
 * системную. Масштаб интерфейса и «Размер шрифта» темы туда не доходили:
 * на экране 85–95 %, в шторке рядом — 100 %, и текст «прыгал» между окнами.
 *
 * Тема кладёт свою плотность сюда, а содержимое каждого окна оборачивается
 * в [ScaledWindow] (или [ScaledSheetContent] для шторок и меню — там нужен
 * ColumnScope). Проверка: scripts/ui_roles_check.py ищет окна без обёртки.
 */
val LocalScaledDensity = staticCompositionLocalOf<Density?> { null }

/**
 * Удержание 250 мс и размер касания темы — для отдельных окон (2.11.14): корень окна
 * задаёт LocalViewConfiguration заново, как и плотность. null — вне темы.
 */
internal val LocalScaledViewConfiguration = staticCompositionLocalOf<ViewConfiguration?> { null }

/**
 * Содержимое отдельного окна (Dialog, Popup) — в масштабе приложения.
 *
 * [fitWidth] — для окон постоянной ширины (календарь и часы Material —
 * 360 dp): при масштабе больше 100 % на узком экране они не поместились
 * бы и обрезались по краям. Тогда окно уменьшается целиком, ровно
 * до ширины экрана, — текст и размеры в той же пропорции.
 */
@Composable
fun ScaledWindow(fitWidth: Dp = Dp.Unspecified, content: @Composable () -> Unit) {
    val scaled = LocalScaledDensity.current
    if (scaled == null) {
        content()
        return
    }
    // Внутри окна LocalDensity — системная: от неё и считается доля экрана
    val base = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val density = remember(scaled, base, fitWidth, screenWidthDp) {
        UiScaleMath.fitted(scaled, base.density, fitWidth, screenWidthDp)
    }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalViewConfiguration provides (LocalScaledViewConfiguration.current ?: LocalViewConfiguration.current),
        content = content
    )
}

/** Содержимое шторки и выпадающего меню (ColumnScope) — в масштабе приложения. */
@Composable
fun ColumnScope.ScaledSheetContent(content: @Composable ColumnScope.() -> Unit) {
    val scope = this
    ScaledWindow { scope.content() }
}

/**
 * Крупный шрифт — от 130 % («Крупный» в Android): кнопка полосы встаёт под текст,
 * состояние — под пояснение, слова строк переносятся по слогам. Один порог на всё
 * приложение (2.11.14); было — своя константа 1,3 в каждом месте.
 */
@Composable
fun isLargeFont(): Boolean = LocalDensity.current.fontScale >= UiScaleMath.LARGE_FONT

object UiScaleMath {
    /** С какого множителя шрифт считается крупным — [isLargeFont]. */
    const val LARGE_FONT = 1.3f

    /** До этого множителя шрифта «Авто» считает, как раньше ([autoFactor], 2.11.15). */
    const val FONT_KEEP = 1.15f

    /** Против ошибки округления: 0,95 × 100 = 94,99999. */
    private const val STEP_TOLERANCE = 0.001f

    /** Ширина, под которую сверстан интерфейс (dp, обычный шрифт) — как `UiZoom.referenceWidth` почты. */
    const val REFERENCE_WIDTH_DP = 412f

    /** Нижняя граница «Авто»: меньше — текст становится слишком мелким. */
    const val AUTO_MIN = 0.85f

    /** От этого значения «Авто» ничего не меняет: разница незаметна. */
    const val AUTO_KEEP = 0.97f

    /** С этой ширины — раскладушки и планшеты: свои раскладки, масштаб не нужен. */
    const val WIDE_WIDTH_DP = 600

    /** Пределы итогового множителя шрифта (система × настройка). До 2.11.14 — не больше 1,6. */
    const val TEXT_MIN = 0.8f
    const val TEXT_MAX = 2f

    /** Итоговый множитель шрифта: системный × «Размер шрифта», в пределах. */
    fun textScale(systemFontScale: Float, setting: Float): Float =
        (systemFontScale * setting).coerceIn(TEXT_MIN, TEXT_MAX)

    /**
     * Масштаб «Авто» — по наименьшей стороне экрана (не меняется при повороте)
     * и итоговому множителю шрифта [textScale].
     *
     * КРУПНЫЙ ШРИФТ — ПОЛНОГО РАЗМЕРА (2.11.15, решение владельца 27.12.2026). Было: «Авто»
     * уменьшало всё вместе с текстом — 200 % в системе у нас становились ~170 %, и в приложении
     * для звонков буквы были мельче, чем в остальных. Стало: от [LARGE_FONT] масштаб — 100 %,
     * всё ровно такое, как рисует система. До [FONT_KEEP] — как было; между ними — плавно.
     */
    fun autoFactor(smallestWidthDp: Int, textScale: Float = 1f): Float {
        if (smallestWidthDp <= 0 || smallestWidthDp >= WIDE_WIDTH_DP) return 1f
        val t = if (textScale <= 1f) textScale else 1f + (textScale.coerceIn(1f, TEXT_MAX) - 1f) / 2f
        val fitted = (smallestWidthDp / (REFERENCE_WIDTH_DP * t)).coerceIn(AUTO_MIN, 1f)
        val large = ((textScale - FONT_KEEP) / (LARGE_FONT - FONT_KEEP)).coerceIn(0f, 1f)
        val z = fitted + (1f - fitted) * large
        if (z >= AUTO_KEEP) return 1f
        // Шаг 1 %: масштаб не «дрожит» от мелких изменений размера окна
        return floor(z * 100f + STEP_TOLERANCE) / 100f
    }

    /** Итоговый масштаб по настройке: «Авто» или выбранный вручную. */
    fun factor(scale: UiScale, smallestWidthDp: Int, textScale: Float = 1f): Float =
        scale.fixed ?: autoFactor(smallestWidthDp, textScale)

    /**
     * Плотность для окна шириной [fitWidth] (dp приложения) на экране
     * [screenWidthDp] (системные dp): поместилось в масштабе — [scaled],
     * нет — уменьшенная до ширины экрана. Меньше системной не бывает:
     * окно, которое не помещается и без масштаба, — забота самого окна.
     */
    fun fitted(scaled: Density, baseDensity: Float, fitWidth: Dp, screenWidthDp: Int): Density {
        if (fitWidth == Dp.Unspecified || screenWidthDp <= 0 || baseDensity <= 0f) return scaled
        val layout = scaled.density / baseDensity
        if (fitWidth.value * layout <= screenWidthDp) return scaled
        val shrink = (screenWidthDp / (fitWidth.value * layout)).coerceAtLeast(1f / layout)
        return if (shrink >= 1f) scaled else Density(scaled.density * shrink, scaled.fontScale)
    }

    /**
     * Плотность с масштабом [layout] и «Размером шрифта» [fontSetting];
     * оба по единице и системный шрифт в пределах — исходная, без изменений.
     *
     * Обычная Density, а не своя (2.11.15). Была — своя, с переводом sp в dp через системную:
     * чтобы не потерять неровный рост крупного шрифта (Android 14+: мелкое растёт сильнее
     * заголовков). Но Text берёт из плотности только два числа, density и fontScale, и считает
     * сам — по той же таблице Android, она есть и в Density. Своя расходилась с ним: замеры
     * по ней (высота строки, ячейки клавиш) — одни, буквы на экране — другие.
     */
    fun scaledDensity(base: Density, layout: Float, fontSetting: Float = 1f): Density {
        val font = textScale(base.fontScale, fontSetting)
        return if (layout == 1f && font == base.fontScale) base else Density(base.density * layout, font)
    }
}
