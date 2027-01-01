package com.ogneliss.dialer.ui.components

import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.ogneliss.dialer.ui.theme.Space

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.LocalAppearance

/*
 * Круглая кнопка действия с подписью — общая для карточки абонента
 * и меню долгого нажатия в журнале (с 1.2.1).
 *
 * Раньше жила в SubscriberScreen, а меню записи показывало те же
 * действия — «Позвонить», «SMS», «Напомнить», «Блок» — простыми
 * строками текста. Одно действие выглядело по-разному в двух местах.
 */

@Composable
fun RowScope.QuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    labelRes: Int,
    /**
     * Цвет значка, когда действие уже применено.
     *
     * null — обычный вид. Красный у заблокированного номера: состояние
     * должно быть видно без чтения подписи.
     */
    tint: androidx.compose.ui.graphics.Color? = null,
    /**
     * Цвет подложки плитки.
     *
     * null — общий для ряда. Зелёный только у «Позвонить»: главное
     * действие карточки, и цвет — единственное, что теперь отличает
     * его от соседей по ряду.
     */
    container: androidx.compose.ui.graphics.Color? = null,
    /** Кромка круга в 1 dp — у матовых кругов карточки контакта (2.10.6, CardGlass). */
    rim: androidx.compose.ui.graphics.Color? = null,
    /**
     * Долгое нажатие (1.7.0): у «Позвонить» и «Написать» в карточке —
     * выбор SIM. null — только касание, как было. [onLongClickLabel] —
     * что скажет TalkBack о долгом нажатии.
     */
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    /**
     * Главное действие ряда (1.8.0) — «Позвонить» в карточке: круг 64 dp
     * вместо 48, значок крупнее, подпись темнее. Низ у всех кругов ряда
     * общий: подписи начинаются на одной линии, а крупный круг
     * приподнимается над соседями.
     */
    prominent: Boolean = false,
    /**
     * Действие сейчас невозможно (2.6.0): номер скрыт — звонить, писать,
     * заносить в книгу некуда. Кнопка остаётся на месте, но бледная и не
     * нажимается — как у системного диалера; ряд не перестраивается.
     */
    enabled: Boolean = true,
    /**
     * Подписи всех кнопок ряда (2.9.11, FitText.peers): при крупном шрифте все
     * ужимаются одинаково, по самой широкой («Поделиться» не мельче «Ещё»).
     */
    labelPeers: List<String> = emptyList(),
    onClick: () -> Unit
) {
    val label = stringResource(labelRes)
    val press = remember { MutableInteractionSource() }
    val circle = if (prominent) PROMINENT_CIRCLE else FlowUi.actionCircleSize
    /*
     * НИЗ КРУГА — ОБЩАЯ ЛИНИЯ РЯДА (27.12.2026, снимок пользователя: «кнопка
     * съехала»). Ряд стоял по нижнему краю кнопок: при крупном шрифте подписи
     * соседей занимали две строки, «Ещё» — одну, и её круг опускался на строку.
     */
    val circleBottom = with(androidx.compose.ui.platform.LocalDensity.current) { (Space.s + circle).roundToPx() }

    /*
     * ══════════════════════════════════════════════════════════════════════
     * КРУГЛАЯ КНОПКА, ПОДПИСЬ ПОД НЕЙ — ВМЕСТО ПЛИТКИ С ЗАЛИВКОЙ
     * ══════════════════════════════════════════════════════════════════════
     * Плитки — прямоугольники с заливкой и подписью внутри — пришли
     * из ранних версий Material. Пять таких прямоугольников в ряд
     * спорят за внимание между собой и с содержимым карточки: глазу
     * кажется, что все пять одинаково важны.
     *
     * Круг меньше по площади и читается как «кнопка», а не как «блок».
     * Подпись под ним не отнимает ширину у значка, поэтому помещается
     * целиком — «Отправить SMS» пришлось сокращать до «SMS» именно
     * потому, что подпись делила место с заливкой.
     *
     * ── Что осталось от прежнего вида ──────────────────────────────────────
     * Зелёный у вызова и красный у блокировки: цвет несёт смысл,
     * а не украшает. У остальных круг нейтральный — они равнозначны.
     *
     * ⚠️ Нажимается вся колонка, а не только круг: попасть в подпись
     * так же естественно, как в значок, и человек не должен угадывать
     * границу.
     */
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .alignBy { circleBottom }
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (!enabled) {
                    Modifier.alpha(DISABLED_ALPHA).semantics { disabled() }
                } else if (onLongClick != null) {
                    Modifier.combinedClickableCompat(
                        onClick = onClick,
                        onLongClick = onLongClick,
                        onLongClickLabel = onLongClickLabel,
                        source = press
                    )
                } else {
                    Modifier.clickable(interactionSource = press, onClick = onClick)
                }
            )
            .padding(vertical = Space.s, horizontal = Space.xxs)
    ) {
        Surface(
            shape = CircleShape,
            color = container ?: MaterialTheme.colorScheme.surfaceContainerHighest,
            border = rim?.let { androidx.compose.foundation.BorderStroke(1.dp, it) },
            modifier = Modifier.pressScale(press).size(circle)
        ) {
            Box(contentAlignment = Alignment.Center) {
                val labelsShown = LocalAppearance.current.buttonLabels
                Icon(
                    icon,
                    // С подписью описание не нужно: TalkBack прочёл бы
                    // его дважды. Без подписи — нужно, иначе кнопка немая
                    contentDescription = if (labelsShown) null else label,
                    // Нейтральный, а не синий (1.4.0): цвет остаётся у действий
                    // со смыслом — зелёный звонок, красная блокировка
                    tint = tint ?: MaterialTheme.colorScheme.onSurface,
                    modifier = if (prominent) Modifier.size(PROMINENT_ICON) else Modifier
                )
            }
        }

        if (LocalAppearance.current.buttonLabels) {
            Spacer(Modifier.height(6.dp))

            // Две строки: длинные подписи есть не только в русском.
            // FitText (1.3.2): слово длиннее кнопки уменьшается,
            // а не рвётся посреди («Поделитьс / я» лёжа)
            /*
             * ПОТОЛОК РАЗМЕРА ПОДПИСИ (2.7.0, как у нижней панели с 2.6.0).
             * Было: при шрифте 160 % подписи рвались посреди слова («Написа / ть»,
             * «Позвон / ить»), а короткая «Ещё» оставалась крупной — длинные
             * ужимались, она нет, и в ряду выходили разные размеры. Стало:
             * подпись растёт со шрифтом до LABEL_MAX, дальше все одинаковые;
             * слово, которое всё равно не помещается, переносится
             * по слогам (2.11.14; до того ужималось до 60 %).
             */
            val density = androidx.compose.ui.platform.LocalDensity.current
            val base = MaterialTheme.typography.labelSmall.let {
                if (prominent) it.copy(fontWeight = FontWeight.SemiBold) else it
            }
            val labelStyle = with(density) {
                if (base.fontSize.isSp && base.fontSize.toDp() > LABEL_MAX) {
                    base.copy(fontSize = LABEL_MAX.toSp(), lineHeight = (LABEL_MAX * 4 / 3).toSp())
                } else base
            }
            FitText(
                label,
                style = labelStyle,
                textAlign = TextAlign.Center,
                maxLines = 2,
                // 2.11.14: не мельче 11 sp — длинное слово переносится по слогам, а не ужимается до 7
                minScale = 0.9f,
                hyphenate = true,
                color = if (prominent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                peers = labelPeers
            )
        }
    }
}

/**
 * Предел размера подписи под круглой кнопкой (2.7.0): как LABEL_MAX нижней панели,
 * но 14 dp, а не 15: колонка кругов уже (пять на экран). До 2.11.14 — 12 dp: при шрифте
 * 200 % подпись оставалась такой же мелкой, как при обычном.
 */
private val LABEL_MAX = 14.dp

/** Круг главного действия ряда: заметно крупнее соседних 48 dp. */
private val PROMINENT_CIRCLE = 64.dp
private val PROMINENT_ICON = 30.dp

/** Прозрачность недоступной кнопки — как у выключенных элементов Material (38 %). */
private const val DISABLED_ALPHA = 0.38f
