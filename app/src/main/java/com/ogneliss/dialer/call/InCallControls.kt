package com.ogneliss.dialer.call

/*
 * Плитки управления разговором (звук, динамик, клавиши, удержание…) и большие
 * кнопки «Ответить» / «Завершить» (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.IconButtonDefaults
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.font.FontWeight
import android.telecom.CallAudioState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ogneliss.dialer.ui.components.Dialpad
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R

/*
 * @OptIn нужен из-за FlowRow: раскладка с переносом до сих пор помечена
 * экспериментальной, и без согласия компилятор не собирает файл вовсе.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ControlsRow(
    audioState: CallAudioState?,
    /**
     * Уведомление о ручном переключении звука.
     *
     * Без него автоматика продолжала бы командовать динамиком после того,
     * как пользователь переключил его сам: он включает громкую связь,
     * подносит телефон к уху что-то сказать — и связь выключается
     * против его воли. Спорить с пользователем недопустимо.
     */
    onManualAudioChange: () -> Unit,
    onHold: () -> Unit,
    onDialpad: () -> Unit,
    onSwap: () -> Unit,
    onMerge: () -> Unit,
    hasSecondary: Boolean,
    isHolding: Boolean,
    /** Сеть позволяет удержание: разбор в CallManager.canHold. */
    canHold: Boolean = true,
    /** Две линии можно объединить: разбор в CallManager.canMerge. */
    canMerge: Boolean = true,
    /** Можно набрать ещё номер, не прерывая разговор. */
    canAddCall: Boolean = false,
    /** Обе линии соединены — «Переключить» (2.4.3, CallLines.swap). */
    canSwap: Boolean = true,
    onAddCall: () -> Unit = {}
) {
    val muted = audioState?.isMuted == true
    val speaker = audioState?.route == CallAudioState.ROUTE_SPEAKER
    val btAvailable = (audioState?.supportedRouteMask ?: 0) and CallAudioState.ROUTE_BLUETOOTH != 0
    val btActive = audioState?.route == CallAudioState.ROUTE_BLUETOOTH

    /*
     * СЕТКА КНОПОК, А НЕ ДВА РЯДА.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ЧТО БЫЛО НЕ ТАК
     * ══════════════════════════════════════════════════════════════════════
     * Кнопки стояли двумя жёсткими рядами по три. Но вторая строка
     * заполняется по обстоятельствам: Bluetooth есть не всегда,
     * переключение и объединение — только при втором вызове.
     *
     * В обычном разговоре во второй строке оставалась одна кнопка
     * «Удержать», прижатая к центру, и половина строки пустовала.
     *
     * ── Как теперь ─────────────────────────────────────────────────────────
     * FlowRow раскладывает кнопки сам: три в строке, перенос по мере
     * появления. Пустых мест не остаётся при любом наборе.
     *
     * maxItemsInEachRow = 3 — чтобы на широком экране они не вытянулись
     * в одну строку и не стали мелкими мишенями.
     *
     * ── Ряды поровну (1.5.7) ───────────────────────────────────────────────
     * По три в строке обычный разговор давал 3 + 1: «Удержать» одна во втором
     * ряду (снимок автора, 22.10). Раскладку теперь выбирает controlsPerRow:
     * четыре кнопки — одной строкой, семь-восемь — по четыре, пять и шесть —
     * по три (3 + 2, 3 + 3).
     */
    val buttonCount = 3 +
        (if (canHold && !hasSecondary) 1 else 0) +
        (if (canAddCall) 1 else 0) +
        (if (btAvailable) 1 else 0) +
        (if (hasSecondary) (if (canSwap) 1 else 0) + (if (canMerge) 1 else 0) else 0)
    val perRow = controlsPerRow(buttonCount)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(controlsGap(perRow), Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.l),
        maxItemsInEachRow = perRow,
        modifier = Modifier.fillMaxWidth()
    ) {
            ToggleTile(muted, OgnelissIcons.MicOff, stringResource(R.string.incall_mute)) {
                CallManager.setMuted(!muted)
            }
            ToggleTile(speaker, OgnelissIcons.VolumeUp, stringResource(R.string.incall_speaker)) {
                onManualAudioChange()
                /*
                 * 2.1.0: было ROUTE_EARPIECE — стало ROUTE_WIRED_OR_EARPIECE.
                 * С проводной гарнитурой выключение громкой связи просило
                 * «разговорный динамик», и звук уходил в трубку мимо
                 * подключённых наушников. «Проводная или трубка» — Telecom
                 * сам выберет гарнитуру, если она вставлена.
                 */
                CallManager.setAudioRoute(
                    if (speaker) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER
                )
            }
            ToggleTile(false, OgnelissIcons.Dialpad, stringResource(R.string.incall_keypad), onDialpad)

            // Только если сеть умеет: иначе кнопка молча не работала бы
            /*
             * Есть вторая линия на удержании — «Удержать» не показываем, её
             * дело делает «Переключить» (2.3.0, как в системном диалере).
             * Было: обе плитки; «Удержать» ставило на удержание обе линии,
             * и какая станет главной, было не угадать.
             */
            if (canHold && !hasSecondary) {
                ToggleTile(isHolding, OgnelissIcons.Pause, stringResource(R.string.incall_hold), onHold)
            }

            /*
             * «Добавить вызов» — набрать ещё номер, не кладя трубку.
             *
             * Раньше вторая линия появлялась только одним путём: кто-то
             * звонил сам. Позвонить третьему можно было, только выйдя
             * из экрана вызова в журнал, — и догадаться об этом нельзя.
             */
            if (canAddCall) {
                ToggleTile(false, OgnelissIcons.AddIcCall, stringResource(R.string.incall_add_call), onAddCall)
            }
            if (btAvailable) {
                ToggleTile(btActive, OgnelissIcons.Bluetooth, stringResource(R.string.incall_bluetooth)) {
                    onManualAudioChange()
                    CallManager.setAudioRoute(
                        // 2.1.0: так же, как у громкой связи, — гарнитура, если есть
                        if (btActive) CallAudioState.ROUTE_WIRED_OR_EARPIECE
                        else CallAudioState.ROUTE_BLUETOOTH
                    )
                }
            }
            if (hasSecondary) {
                // Пока второй номер набирается — без «Переключить» (2.4.3)
                if (canSwap) ToggleTile(false, OgnelissIcons.SwapCalls, stringResource(R.string.incall_swap), onSwap)
                if (canMerge) {
                    ToggleTile(false, OgnelissIcons.MergeType, stringResource(R.string.incall_merge), onMerge)
                }
        }
    }
}

/**
 * Сколько кнопок разговора ставить в строку (1.5.7).
 *
 * Четыре — одной строкой, а не 3 + 1 с одинокой кнопкой во втором ряду;
 * семь-восемь — по четыре; остальное — по три, как раньше.
 */
internal fun controlsPerRow(count: Int): Int = if (count == 4 || count >= 7) 4 else 3

/**
 * Зазор между кнопками в строке.
 *
 * Плитка — 60 dp (FlowUi.quickActionSize + 16 dp). Четыре плитки с зазором
 * 16 dp — 288 dp, а на телефоне шириной 360 dp под кнопки остаётся 312 dp:
 * ряд помещается даже с подписью шире плитки («Lautsprecher», «Haut-parleur»).
 * С зазором 20 dp, как у трёх, немецкий и французский ряды на таком телефоне
 * уже не влезали. Не поместится и так (крупный шрифт) — FlowRow перенесёт
 * кнопку сам, как раньше: хуже не станет.
 */
internal fun controlsGap(perRow: Int): Dp = if (perRow == 4) Space.l else 20.dp

@Composable
internal fun ToggleTile(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    /*
     * КНОПКИ УПРАВЛЕНИЯ КРУПНЕЕ.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Стандартный размер FilledIconToggleButton — 40 dp, а подпись
     * была 11 sp. Во время разговора телефон часто держат у уха
     * и нажимают вслепую, глядя одним глазом: промах означает
     * включённый динамик посреди личного разговора.
     *
     * 64 dp и подпись 13 sp дают запас, который заметно снижает число
     * промахов. Места хватает: экран вызова почти пуст.
     */
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconToggleButton(
            checked = active,
            onCheckedChange = { onClick() },
            /*
             * Цвета кнопки (1.4.0). По умолчанию Material красит значок
             * выключенной кнопки синим — на панели было шесть синих значков,
             * и включённый динамик не выделялся среди выключенных. Теперь
             * выключенная — клавиша панели с нейтральным значком, включённая —
             * залита синим: цвет означает «включено», а не «кнопка».
             */
            colors = IconButtonDefaults.filledIconToggleButtonColors(
                containerColor = PanelColors.key(),
                contentColor = MaterialTheme.colorScheme.onSurface,
                checkedContainerColor = MaterialTheme.colorScheme.primary,
                checkedContentColor = MaterialTheme.colorScheme.onPrimary
            ),
            // Размер из правил: тот же, что у быстрых действий
            // в карточке абонента — они и по смыслу одно и то же.
            // Над живым фоном — тень и ободок (1.6.0): белая кнопка
            // на светлом фоне иначе не видна
            modifier = Modifier
                .ambientEdge(LocalControlsOnAmbient.current, CircleShape, MaterialTheme.colorScheme.outlineVariant)
                .size(FlowUi.quickActionSize + 16.dp)
        ) {
            Icon(icon, label, Modifier.size(28.dp))
        }
        // Подпись — если не выключена в настройках оформления.
        // Описание для TalkBack у значка есть и без неё
        if (com.ogneliss.dialer.ui.theme.LocalAppearance.current.buttonLabels) {
            Spacer(Modifier.height(Space.s))
            // labelMedium: подпись под значком — тот же стиль,
            // что у подписей в нижней панели журнала
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}


/**
 * КНОПКА ОТВЕТА И ОТКЛОНЕНИЯ.
 *
 * ── Почему такая крупная ───────────────────────────────────────────────────
 * По ней попадают в худших условиях, какие бывают: телефон звонит,
 * человек достаёт его из кармана на ходу, часто одной рукой и не глядя
 * толком. Промах здесь означает либо сброшенный нужный звонок, либо
 * принятый нежелательный — и то и другое исправить нельзя.
 *
 * 72 dp против прежних 56 и ширина от 150 dp: это заметно больше
 * рекомендованного минимума в 48 dp, и здесь запас оправдан. Места
 * на экране вызова достаточно — там кроме портрета и двух кнопок
 * ничего нет.
 *
 * Текст крупнее по той же причине: подпись читают боковым зрением,
 * не вглядываясь.
 */
@Composable
internal fun BigButton(
    text: String,
    color: Color,
    /**
     * Значок рядом с подписью.
     *
     * ── Зачем он ───────────────────────────────────────────────────────────
     * Подпись читают, значок узнают. На звонящем телефоне вторая
     * операция быстрее, и трубка вниз/трубка вверх различаются
     * боковым зрением, когда слово ещё не прочитано.
     *
     * ── Почему подпись всё-таки осталась ───────────────────────────────────
     * В макете у кнопки только значок. Но значок трубки означает
     * «звонить» столько же, сколько «завершить», — эти две трубки
     * различает наклон, а он мелкий. Ошибка стоит сорванного
     * разговора, поэтому слово оставлено.
     */
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    /**
     * Кнопка делит ряд поровну с соседкой — «Отклонить» и «Ответить».
     *
     * ══════════════════════════════════════════════════════════════════
     * ЗАЧЕМ
     * ══════════════════════════════════════════════════════════════════
     * Отзыв в Google Play (Samsung Galaxy A04s, английский): «поправьте
     * немного подписи на кнопках ответа». У каждой кнопки была
     * наименьшая ширина 152 dp и зазор 40 dp: вместе 344 dp — а экран
     * A04s шириной 360 dp, из которых ещё уходят поля. Кнопки не
     * помещались, вторая сжималась, и подпись ломалась посреди слова
     * или обрезалась.
     *
     * Теперь в ряду из двух кнопки делят ширину поровну, поля внутри
     * кнопки меньше, а подпись при нехватке места переносится на вторую
     * строку целым словом, а не обрезается.
     */
    shareRow: Boolean = false,
    /** Цвет подписи и значка (1.8.0): белый на цветной кнопке, тёмный — на серой «Закрыть». */
    contentColor: Color = Color.White,
    onClick: () -> Unit
) {
    Button(
        shape = OgnelissShapeTokens.callButton,
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = color),
        contentPadding = PaddingValues(horizontal = Space.l),
        /*
         * Высота из правил FlowUI.
         *
         * Кнопка ответа — то же по смыслу, что «Позвонить» в карточке:
         * главное действие экрана. Разные числа здесь означали бы,
         * что одно и то же действие выглядит по-разному в зависимости
         * от того, откуда пришёл вызов.
         *
         * Плюс запас: по кнопке ответа попадают в худших условиях —
         * телефон достают из кармана на ходу.
         */
        modifier = modifier
            .height(FlowUi.primaryActionHeight + 16.dp)
            // Одна кнопка («Завершить») — не уже 152 dp, чтобы в неё легко
            // попасть; две в ряду — сколько даст ряд
            .then(if (shareRow) Modifier else Modifier.widthIn(min = FlowUi.callActionMinWidth))
    ) {
        Icon(icon, contentDescription = null, tint = contentColor)
        Spacer(Modifier.width(Space.s))
        /*
         * FitText (1.8.0): длинное слово уменьшается, а не рвётся посреди.
         * У автодозвона подписи длиннее прежних — «Дозваниваться» на узком
         * телефоне в половину ряда не помещалось и ломалось на «Дозванивать /
         * ся». Короткие подписи («Ответить», «Завершить») не меняются:
         * пока слово влезает, размер прежний.
         */
        FitText(
            text,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = FlowUi.callNumberSize,
                fontWeight = FontWeight.Medium
            ),
            color = contentColor,
            // Две строки и по центру: при крупном шрифте системы подпись
            // переносится целым словом, а не обрезается
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}
