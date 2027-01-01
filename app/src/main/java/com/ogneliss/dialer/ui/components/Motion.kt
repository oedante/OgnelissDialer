package com.ogneliss.dialer.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import com.ogneliss.dialer.settings.AnimationSpeed
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.navigation.NavBackStackEntry

/**
 * ДВИЖЕНИЕ — ОДНО НА ВСЁ ПРИЛОЖЕНИЕ (2.12.4, владелец: «нужно разработать единый стиль анимаций,
 * взяв за основу рекомендации Google… перегружать систему не надо»).
 *
 * За основу взято движение Material 3 — пружины, спокойный («standard») набор. Им же двигаются
 * сами элементы Material: шторки, переключатели, кнопки. Числа — его токены, поэтому наше не
 * отличается от системного рядом.
 *
 * Было: длительности 200/250/300 мс и ещё десяток своих чисел по месту, а рядом пружины Material.
 * Пружину можно перехватить на ходу — передумал, и движение разворачивается с той же скорости;
 * у отрезка времени в этот момент рывок.
 *
 * ── Два вида ───────────────────────────────────────────────────────────────
 * move — то, что меняет место, размер, форму. Чуть-чуть пружинит (затухание 0,9).
 * fade — цвет и прозрачность. Не пружинит: цвет «за край» выглядел бы миганием.
 *
 * ── Три скорости ───────────────────────────────────────────────────────────
 * Fast — мелочь под пальцем: кнопка, значок, пометка. Обычная — часть экрана: строка, плашка,
 * карточка. Slow — весь экран.
 *
 * Своих spring и tween в коде нет — только отсюда (проверяет scripts/motion_check.py). Правила
 * применения — docs/UI_STYLE.md, раздел «Движение».
 *
 * ── «Убрать анимацию» в Android ────────────────────────────────────────────
 * Конечные движения система ускоряет до нуля сама. Бесконечные (ожидание, звонок) — спрашивают
 * [allowed]: при нуле они мигали бы.
 */
object Motion {

    /** «Скорость анимаций» из настроек (2.12.4); кладёт OgnelissApp. Растягивает время [MotionScale]. */
    @Volatile var speed: AnimationSpeed = AnimationSpeed.NORMAL

    fun <T> move(threshold: T? = null): FiniteAnimationSpec<T> = spring(MOVE_DAMPING, 700f, threshold)
    fun <T> moveFast(threshold: T? = null): FiniteAnimationSpec<T> = spring(MOVE_DAMPING, 1400f, threshold)
    fun <T> moveSlow(threshold: T? = null): FiniteAnimationSpec<T> = spring(MOVE_DAMPING, 300f, threshold)

    /** Вернуться на место после жеста — ровно: «за край» ручка на миг показала бы другое действие. */
    fun <T> settle(): FiniteAnimationSpec<T> = spring(FADE_DAMPING, 700f)

    fun <T> fade(): FiniteAnimationSpec<T> = spring(FADE_DAMPING, 1600f)
    fun <T> fadeFast(): FiniteAnimationSpec<T> = spring(FADE_DAMPING, 3800f)
    fun <T> fadeSlow(): FiniteAnimationSpec<T> = spring(FADE_DAMPING, 800f)

    /** Свет и фон экрана вызова и карточки: меняется так, чтобы перемену почувствовали, а не увидели. */
    fun <T> light(): FiniteAnimationSpec<T> = tween(LIGHT_MS)

    /** Ожидание: туда и обратно, пока не дождались. Только вместе с [allowed]. */
    fun <T> breathe(periodMs: Int = LIGHT_MS): InfiniteRepeatableSpec<T> =
        infiniteRepeatable(tween(periodMs), RepeatMode.Reverse)

    /** Ровный круг: волна от кнопки, бегущие точки. Только вместе с [allowed]. */
    fun <T> cycle(periodMs: Int): InfiniteRepeatableSpec<T> =
        infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart)

    /** Анимация не выключена ни в Android, ни в наших настройках. */
    val allowed: Boolean get() = speed != AnimationSpeed.OFF && ValueAnimator.areAnimatorsEnabled()

    private const val MOVE_DAMPING = 0.9f
    private const val FADE_DAMPING = 1f
    private const val LIGHT_MS = 750

    // ── Появление части экрана ─────────────────────────────────────────────

    /** Пометка, подсказка, кнопка поверх списка. */
    val appear: EnterTransition = fadeIn(fade())
    /** Уходит быстрее, чем приходит: ждать исчезновения незачем. */
    val disappear: ExitTransition = fadeOut(fadeFast())

    /** Раскрывается вниз (или от [from]), соседи раздвигаются. */
    fun unfold(from: Alignment.Vertical = Alignment.Top): EnterTransition =
        expandVertically(move(IntSize.VisibilityThreshold), expandFrom = from) + appear

    fun fold(to: Alignment.Vertical = Alignment.Top): ExitTransition =
        shrinkVertically(move(IntSize.VisibilityThreshold), shrinkTowards = to) + disappear

    fun unfoldAcross(from: Alignment.Horizontal = Alignment.Start): EnterTransition =
        expandHorizontally(move(IntSize.VisibilityThreshold), expandFrom = from) + appear

    fun foldAcross(to: Alignment.Horizontal = Alignment.Start): ExitTransition =
        shrinkHorizontally(move(IntSize.VisibilityThreshold), shrinkTowards = to) + disappear

    // ── Экраны ─────────────────────────────────────────────────────────────

    /*
     * Вглубь — новый экран приходит справа, назад — слева: направление говорит, куда попал.
     * Путь короткий, десятая часть ширины (было — четверть): дальше работу делает прозрачность,
     * и на большом экране ничего не летит через весь стол. Прежний экран гаснет быстрее, чем
     * проявляется новый, — два текста не читаются друг сквозь друга.
     *
     * Жест «назад» (Android 14+) ведёт этот же переход пальцем, в обратную сторону.
     */
    private const val SCREEN_SHIFT = 10

    /*
     * ПЕРЕХОД МЕЖДУ РАЗДЕЛАМИ — ВСЕГДА РАСТВОРЕНИЕМ (2.10.5, владелец: «где-то
     * сдвиг, где-то появление. Лучше оставить только появление»).
     *
     * Было: растворение выбиралось по маршрутам концов перехода (isSectionList).
     * Мимо него шли два случая: вход в журнал — у «dialer» своего входа нет, брался
     * сдвиг по умолчанию; и раздел, вернувшийся к открытой в нём переписке или
     * карточке (restoreState), — у вложенного экрана свой сдвиг. Стало:
     * SectionNavigator.open отмечает экран, с которого уходят, и любой переход
     * от него — растворением, какой бы маршрут ни пришёл на смену.
     *
     * Метка — id записи стека. Снимать её незачем: к этой записи можно вернуться
     * только следующим переходом раздела, а он ставит свою метку.
     */
    private var sectionSwitchFrom: String? = null

    /** Уход в другой раздел (SectionNavigator.open): переход от записи [fromEntryId] — растворением. */
    fun markSectionSwitch(fromEntryId: String?) {
        sectionSwitchFrom = fromEntryId
    }

    /** Уход с записи [entryId] — переход между разделами (проверка — SectionNavigatorTest). */
    internal fun isSectionSwitchFrom(entryId: String?): Boolean =
        entryId != null && entryId == sectionSwitchFrom

    private fun AnimatedContentTransitionScope<*>.isSectionSwitch(): Boolean =
        isSectionSwitchFrom((initialState as? NavBackStackEntry)?.id)

    private fun arrive(side: Int): EnterTransition =
        slideInHorizontally(move(IntOffset.VisibilityThreshold)) { width -> side * width / SCREEN_SHIFT } + appear

    private fun leave(side: Int): ExitTransition =
        slideOutHorizontally(move(IntOffset.VisibilityThreshold)) { width -> side * width / SCREEN_SHIFT } + disappear

    /** Переход вглубь. */
    val enterForward: AnimatedContentTransitionScope<*>.() -> EnterTransition =
        { if (isSectionSwitch()) appear else arrive(1) }
    val exitForward: AnimatedContentTransitionScope<*>.() -> ExitTransition =
        { if (isSectionSwitch()) disappear else leave(-1) }

    /** Возврат: движение зеркальное. */
    val enterBackward: AnimatedContentTransitionScope<*>.() -> EnterTransition =
        { if (isSectionSwitch()) appear else arrive(-1) }
    val exitBackward: AnimatedContentTransitionScope<*>.() -> ExitTransition =
        { if (isSectionSwitch()) disappear else leave(1) }

    /**
     * Переключение соседних списков — журнал ↔ контакты (1.6.0, обзор
     * интерфейса, П1). Без сдвига: один растворяется, другой проявляется.
     * Сдвиг говорил бы «зашли внутрь», а это соседи — как вкладки.
     */
    val enterSibling: AnimatedContentTransitionScope<*>.() -> EnterTransition = { appear }
    val exitSibling: AnimatedContentTransitionScope<*>.() -> ExitTransition = { disappear }
}
