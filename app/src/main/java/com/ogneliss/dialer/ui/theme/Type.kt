package com.ogneliss.dialer.ui.theme

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ogneliss.dialer.R
import com.ogneliss.dialer.settings.UiFont
import androidx.compose.ui.unit.sp

/**
 * ТИПОГРАФИКА MATERIAL 3.
 *
 * ── Почему все размеры в sp ────────────────────────────────────────────────
 * sp масштабируется системной настройкой размера шрифта, dp — нет.
 * Пользователь, увеличивший шрифт из-за слабого зрения, должен увидеть
 * увеличенный текст и здесь. Для диалера это не мелочь: им пользуются
 * в том числе пожилые.
 *
 * ── Пять ролей и как они соотносятся ───────────────────────────────────────
 * display  — набранный номер. Единственное место, где нужен крупный текст
 * headline — заголовки экранов, имя на экране вызова
 * title    — заголовки разделов и карточек
 * body     — основной текст, описания настроек
 * label    — подписи кнопок, чипы, метки
 *
 * ── Отступ между строками задан явно ───────────────────────────────────────
 * Без lineHeight текст с крупным системным шрифтом сжимается: строки
 * налезают друг на друга, и описания настроек становятся нечитаемыми.
 * Множитель около 1.4 — то, что рекомендует Material 3.
 *
 * ── Межбуквенный интервал у мелкого текста ─────────────────────────────────
 * У label и body положительный letterSpacing: мелкий текст без него
 * выглядит плотной серой массой. У крупного — отрицательный, иначе
 * заголовок кажется разреженным.
 */
private val BaseTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 57.sp, lineHeight = 64.sp,
        fontWeight = FontWeight.Normal, letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontSize = 45.sp, lineHeight = 52.sp, fontWeight = FontWeight.Normal
    ),
    /*
     * Набранный номер: тонкое начертание крупного размера выглядит
     * опрятнее жирного и привычно для номеронабирателей.
     *
     * 30 sp, а не 34. При 34 номер с кодом страны — «+7 961 777-88-99»,
     * шестнадцать знаков — занимал почти всю ширину строки, и строка
     * получалась выше соседних кнопок: 42 sp высоты строки против 48 dp
     * значков по бокам, плюс поля. Клавиатура от этого вырастала,
     * и журнала над ней оставалось меньше.
     *
     * 30 sp по-прежнему крупнее всего остального на экране — номер
     * читается с расстояния вытянутой руки, — но строка перестаёт
     * доминировать над клавишами, ради которых её и открывают.
     *
     * Используется только в строке набора: проверено поиском по коду.
     */
    displaySmall = TextStyle(
        fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light
    ),

    headlineLarge = TextStyle(
        fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.Normal
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Normal
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Normal
    ),

    titleLarge = TextStyle(
        fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp
    ),

    /*
     * РАЗМЕРЫ — КАК В OGNELISS MAIL (2.2.1, дизайн-система Д1).
     * Было: основной текст и подписи на 1 sp крупнее Material (17/15/13)
     * при масштабе 90 % по умолчанию — на экране тот же текст, что в почте.
     * Масштаб теперь считается как в почте (UiScale.kt), поэтому и размеры
     * те же, что у неё — умолчания Material 3 (16/14/12): одинаковые числа
     * × одинаковый масштаб. Кому мелко — «Оформление → Размер шрифта».
     */
    bodyLarge = TextStyle(
        fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp
    ),

    labelLarge = TextStyle(
        fontSize = 14.sp, lineHeight = 20.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp, lineHeight = 16.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp
    )
)

/*
 * НОМЕРА СПРАВА НАЛЕВО — СЛЕВА НАПРАВО (2.9.29, этап 7, обзор окон А2).
 *
 * В раскладке справа налево (арабский, иврит) строка без букв — номер «+7 900 111-00-01»,
 * время «12:48» — бралась в направлении экрана, и группы цифр шли задом наперёд:
 * «111-00-01 900 7+». Номер показывается в 76 местах, поэтому правка — здесь, одна на все:
 * у всех стилей направление ContentOrLtr. Есть буквы — направление по ним, как и было;
 * букв нет — слева направо. При письме слева направо ничего не меняется.
 */
val OgnelissTypography = BaseTypography.copy(
    displayLarge = BaseTypography.displayLarge.copy(textDirection = TextDirection.ContentOrLtr),
    displayMedium = BaseTypography.displayMedium.copy(textDirection = TextDirection.ContentOrLtr),
    displaySmall = BaseTypography.displaySmall.copy(textDirection = TextDirection.ContentOrLtr),
    headlineLarge = BaseTypography.headlineLarge.copy(textDirection = TextDirection.ContentOrLtr),
    headlineMedium = BaseTypography.headlineMedium.copy(textDirection = TextDirection.ContentOrLtr),
    headlineSmall = BaseTypography.headlineSmall.copy(textDirection = TextDirection.ContentOrLtr),
    titleLarge = BaseTypography.titleLarge.copy(textDirection = TextDirection.ContentOrLtr),
    titleMedium = BaseTypography.titleMedium.copy(textDirection = TextDirection.ContentOrLtr),
    titleSmall = BaseTypography.titleSmall.copy(textDirection = TextDirection.ContentOrLtr),
    bodyLarge = BaseTypography.bodyLarge.copy(textDirection = TextDirection.ContentOrLtr),
    bodyMedium = BaseTypography.bodyMedium.copy(textDirection = TextDirection.ContentOrLtr),
    bodySmall = BaseTypography.bodySmall.copy(textDirection = TextDirection.ContentOrLtr),
    labelLarge = BaseTypography.labelLarge.copy(textDirection = TextDirection.ContentOrLtr),
    labelMedium = BaseTypography.labelMedium.copy(textDirection = TextDirection.ContentOrLtr),
    labelSmall = BaseTypography.labelSmall.copy(textDirection = TextDirection.ContentOrLtr)
)

/**
 * Письмо справа налево: строки — у правого края (2.11.14). Направление текста берётся по
 * содержимому (выше), и «начало» у латиницы, кириллицы и одних цифр — слева: подписи
 * разделов и имена прилипали к левому краю, хотя весь экран зеркальный.
 */
internal fun Typography.alignedRight(): Typography = copy(
    displayLarge = displayLarge.copy(textAlign = TextAlign.Right),
    displayMedium = displayMedium.copy(textAlign = TextAlign.Right),
    displaySmall = displaySmall.copy(textAlign = TextAlign.Right),
    headlineLarge = headlineLarge.copy(textAlign = TextAlign.Right),
    headlineMedium = headlineMedium.copy(textAlign = TextAlign.Right),
    headlineSmall = headlineSmall.copy(textAlign = TextAlign.Right),
    titleLarge = titleLarge.copy(textAlign = TextAlign.Right),
    titleMedium = titleMedium.copy(textAlign = TextAlign.Right),
    titleSmall = titleSmall.copy(textAlign = TextAlign.Right),
    bodyLarge = bodyLarge.copy(textAlign = TextAlign.Right),
    bodyMedium = bodyMedium.copy(textAlign = TextAlign.Right),
    bodySmall = bodySmall.copy(textAlign = TextAlign.Right),
    labelLarge = labelLarge.copy(textAlign = TextAlign.Right),
    labelMedium = labelMedium.copy(textAlign = TextAlign.Right),
    labelSmall = labelSmall.copy(textAlign = TextAlign.Right)
)

/**
 * ИМЯ В СТРОКЕ СПИСКА — КАК В OGNELISS MAIL (1.8.4).
 *
 * Автор: «Проверь ещё и масштаб. В Ogneliss Mail он мельче». Замер по
 * снимкам обоих приложений: заголовки, подписи разделов, строки настроек,
 * значки и нижняя панель — одного размера (±3 %); крупнее только имена
 * в журнале, контактах, заметках и напоминаниях — на 17 %. У почты имя
 * отправителя — titleSmall (14 sp, Medium) при её «Авто»-масштабе
 * (~96 % на этом телефоне), у диалера было titleMedium (17 sp) при 90 %.
 *
 * 15 sp при масштабе 90 % — те же 13,5 sp на экране, что 14 sp почты при 96 %.
 * Строки под именем (тип вызова, дата, оператор — bodySmall) с почтой
 * уже совпадали.
 *
 * 2.2.1: масштаб считается как в почте — и имя то же, что у неё:
 * 14 sp Medium (titleSmall), без пересчёта через свой масштаб.
 *
 * 2.10.3: × «Размер имён в списках» (Appearance.nameScale; форум, ismailoff1984 — имена
 * должны читаться с метра, в машине, а общий «Размер шрифта» увеличивает всё). Поэтому
 * свойство читает LocalAppearance — и берётся только при отрисовке.
 */
val Typography.listName: TextStyle
    @Composable
    @ReadOnlyComposable
    get() {
        val scale = LocalAppearance.current.nameScale
        return titleMedium.copy(
            fontSize = LIST_NAME_SIZE * scale,
            lineHeight = LIST_NAME_LINE * scale,
            letterSpacing = 0.1.sp
        )
    }

private val LIST_NAME_SIZE = 14.sp
private val LIST_NAME_LINE = 20.sp

/**
 * ШРИФТ ИНТЕРФЕЙСА НА ВЫБОР (1.9.0, как «Шрифт интерфейса» Ogneliss Mail).
 *
 * • «Системный» — шрифт телефона, прежний вид (по умолчанию): у Samsung,
 *   Xiaomi и других — свой, у Pixel — Roboto.
 * • «Roboto» — из пакета приложения (res/font, Roboto 2.138, Apache 2.0 —
 *   та же лицензия, что у приложения; те же файлы, что в почте): одинаков
 *   на любом телефоне, как почта по умолчанию.
 * • «Noto Serif», «Roboto Condensed» — шрифты системы по их общим именам
 *   («serif», «sans-serif-condensed»): есть на всех телефонах, у оболочек
 *   производителей — их замена. Приложение их не распространяет.
 *
 * Размеры, начертания и интервалы — те же (OgnelissTypography), меняется
 * только семейство.
 */
fun uiFontFamily(font: UiFont, file: String? = null): FontFamily? = when (font) {
    UiFont.SYSTEM -> null
    UiFont.ROBOTO -> RobotoFamily
    UiFont.SERIF -> FontFamily.Serif
    UiFont.CONDENSED -> condensedFamily
    // 2.11.13: шрифт телефона (с соседними начертаниями) и свой файл — DeviceFonts.
    // Файла нет или не читается — системный шрифт, как «Системный»
    UiFont.PHONE, UiFont.FILE -> file?.let { path ->
        fileFamilies.getOrPut(path) { DeviceFonts.family(path, siblings = font == UiFont.PHONE) ?: NO_FAMILY }
    }?.takeIf { it !== NO_FAMILY }
}

/** Типографика со шрифтом [font]; «Системный» — прежняя, тот же объект. */
fun typographyFor(font: UiFont, file: String? = null): Typography {
    val family = uiFontFamily(font, file) ?: return OgnelissTypography
    val key = if (font == UiFont.PHONE || font == UiFont.FILE) "${font.name}:$file" else font.name
    return typographies.getOrPut(key) { OgnelissTypography.withFamily(family) }
}

/*
 * Семейства из файлов — по пути, один раз на запуск (сборка проверяет каждый файл).
 * Нечитаемый файл — NO_FAMILY: проверять его заново при каждой теме незачем.
 */
private val fileFamilies = java.util.concurrent.ConcurrentHashMap<String, FontFamily>()
private val NO_FAMILY: FontFamily = FontFamily.Default

private val RobotoFamily = FontFamily(
    Font(R.font.roboto_regular, FontWeight.Normal),
    Font(R.font.roboto_medium, FontWeight.Medium),
    Font(R.font.roboto_bold, FontWeight.Bold)
)

// Создаётся при первом выборе: системный шрифт по имени, начертания
// (обычное, Medium, полужирное) подбирает система
private val condensedFamily: FontFamily by lazy {
    FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
}

private val typographies = java.util.concurrent.ConcurrentHashMap<String, Typography>()

private fun Typography.withFamily(f: FontFamily) = copy(
    displayLarge = displayLarge.copy(fontFamily = f),
    displayMedium = displayMedium.copy(fontFamily = f),
    displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f),
    headlineMedium = headlineMedium.copy(fontFamily = f),
    headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f),
    titleMedium = titleMedium.copy(fontFamily = f),
    titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f),
    bodyMedium = bodyMedium.copy(fontFamily = f),
    bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f),
    labelMedium = labelMedium.copy(fontFamily = f),
    labelSmall = labelSmall.copy(fontFamily = f)
)
