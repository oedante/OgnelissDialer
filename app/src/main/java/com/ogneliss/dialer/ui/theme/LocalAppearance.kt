package com.ogneliss.dialer.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.settings.ListDensity

/**
 * НАСТРОЙКИ ОФОРМЛЕНИЯ, ДОСТУПНЫЕ ЛЮБОМУ ЭКРАНУ.
 *
 * ── Зачем CompositionLocal, а не параметры ─────────────────────────────────
 * Размер кнопок и показ фото нужны на десятке экранов, включая глубоко
 * вложенные компоненты вроде строки журнала. Пробрасывать их параметрами
 * означало бы протащить пять аргументов через всю иерархию — и забыть
 * один из них в новом компоненте.
 *
 * Именно так и получилось до этого: переключатели «крупные кнопки»,
 * «показывать фото», «виброотклик» и «тоны клавиш» сохранялись
 * в настройках, но ни на что не влияли. Настройка без эффекта хуже
 * её отсутствия: пользователь считает, что приложение сломано.
 *
 * CompositionLocal решает это: значения задаются один раз в корне,
 * компоненты берут их сами.
 */
data class Appearance(
    /** Увеличенные клавиши и кнопки — для слабого зрения и неточных движений. */
    val largeButtons: Boolean = false,
    /** Показывать фотографии контактов в списках. */
    val showPhoto: Boolean = true,
    /** Виброотклик при нажатии клавиш. */
    val haptic: Boolean = true,
    /** Тональные сигналы клавиш, как на кнопочном телефоне. */
    val keyTones: Boolean = true,
    /**
     * ПОДПИСИ ПОД КНОПКАМИ.
     *
     * Подписи нужны, пока человек учит приложение: «что делает эта
     * кнопка». Опытному они уже не нужны — значки узнаются с первого
     * взгляда, а подписи занимают место. Просили в отзыве в Google Play
     * про экран вызова; сделано сразу для всего приложения: нижние
     * панели, круглые кнопки карточки, кнопки экрана вызова.
     *
     * Без подписи описание кнопки для чтения с экрана (TalkBack)
     * остаётся: подпись прячется только с экрана, не из доступности.
     *
     * Не касается кнопок, где текст — сама кнопка («Завершить»,
     * «Ответить»): без текста там осталась бы пустая таблетка.
     */
    val buttonLabels: Boolean = true,
    /**
     * ПЛОТНОСТЬ ЖУРНАЛА И КОНТАКТОВ (1.9.0, как «Плотность ленты» Ogneliss
     * Mail): поле строки сверху и снизу и аватар — как DensitySpec почты.
     * Компактная — 2 dp и 36 dp (строка не ниже 48 dp), обычная — 10 и 48
     * (прежний вид), просторная — 14 и 52.
     */
    val listDensity: ListDensity = ListDensity.NORMAL,
    /**
     * ЦВЕТНЫЕ СТРЕЛКИ ВЫЗОВОВ (2.7.0, форум, 21vasya: «зелёным исходящий,
     * синим входящий, красным неотвеченный»). 2.8.9: по умолчанию включено
     * (автор). Выбор цвета — callArrowTint (CallArrowColor.kt).
     */
    val coloredCallArrows: Boolean = true,
    /** Длительность разговора рядом с датой в журнале (2.9.8): разбор в Prefs.callLogDuration. */
    val callLogDuration: Boolean = false,
    /** Номер в строке журнала у контактов (2.9.36, форум, oleg_p): разбор в CallLogCard. */
    val callLogNumber: Boolean = false,
    /** Высота клавиатуры набора (2.9.36, форум, oleg_p): множитель — DialpadHeight. */
    val dialKeyScale: Float = 1f,
    /**
     * Размер имён в списках (2.10.3; форум, ismailoff1984): множитель Typography.listName
     * поверх общего размера шрифта. Разбор — ListNameScale.
     */
    val nameScale: Float = 1f,
    /** Размер фото в списках (2.10.3; форум, oleg_p): множитель [avatarSize]. */
    val photoScale: Float = 1f,
    /** Размер портретов избранных над контактами (27.12.2026) — FavouritePhotoScale. */
    val favouriteScale: Float = 1f,
    /**
     * Имена в две строки (2.10.5, 4PDA: крупный шрифт — «половина имени не видно»):
     * имя в журнале и контактах переносится на вторую строку. Выключено — одна
     * строка, как с 1.5.7. По умолчанию включено (после 2.10.5, как и настройка
     * list_name_two_lines). Число строк — [nameLines].
     */
    val twoLineNames: Boolean = true,
    /** Латиница под буквами языка на клавишах набора (2.11.13, SwitchSetting.DIALPAD_LATIN). */
    val dialpadLatin: Boolean = true
) {
    /** Сколько строк у имени в журнале и контактах — см. [twoLineNames]. */
    val nameLines: Int get() = if (twoLineNames) 2 else 1

    /**
     * Высота клавиши: «Крупные кнопки» и «Высота клавиатуры» (2.9.36). Не ниже 48 dp —
     * меньше палец не попадает; не выше 100 dp — четыре ряда и кнопка вызова
     * помещаются над журналом и на небольшом экране.
     */
    val dialKeyHeight: Dp
        get() {
            val base = if (largeButtons) Dimens.dialKeyHeightLarge else Dimens.dialKeyHeight
            return (base * dialKeyScale).coerceIn(DIAL_KEY_MIN, maxOf(base, DIAL_KEY_MAX))
        }

    val callButtonHeight: Dp
        get() = if (largeButtons) Dimens.callButtonHeightLarge else Dimens.callButtonHeight

    /**
     * Аватар в строке списка: крупные кнопки — крупный, иначе по плотности;
     * 2.10.3 — и по «Размеру фото в списках» ([photoScale]).
     */
    val avatarSize: Dp
        get() {
            val base = when {
                largeButtons -> Dimens.avatarSizeLarge
                listDensity == ListDensity.COMPACT -> 36.dp
                listDensity == ListDensity.COMFORTABLE -> 52.dp
                else -> Dimens.avatarSize
            }
            return base * photoScale
        }

    /**
     * Поле строки журнала и контактов сверху и снизу. [outlined] —
     * высококонтрастная тема: там строки делит линия, и поле на 4 dp
     * меньше (как было: 6 вместо 10), но не меньше 2.
     */
    fun rowPadding(outlined: Boolean): Dp {
        val base = when (listDensity) {
            ListDensity.COMPACT -> 2.dp
            ListDensity.NORMAL -> 10.dp
            ListDensity.COMFORTABLE -> 14.dp
        }
        return if (outlined) (base - 4.dp).coerceAtLeast(2.dp) else base
    }
}

/**
 * Значение по умолчанию совпадает с настройками по умолчанию,
 * поэтому превью и тесты работают без обёртки.
 */
val LocalAppearance = compositionLocalOf { Appearance() }

private val DIAL_KEY_MIN = 48.dp
private val DIAL_KEY_MAX = 100.dp
