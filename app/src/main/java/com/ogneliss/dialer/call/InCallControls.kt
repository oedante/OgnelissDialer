package com.ogneliss.dialer.call

/*
 * Плитки управления разговором (звук, динамик, клавиши, удержание…) и большие
 * кнопки «Ответить» / «Завершить» (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import com.ogneliss.dialer.ui.components.pressScale
import com.ogneliss.dialer.ui.components.Motion
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalDensity
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.ScaledSheetContent
import com.ogneliss.dialer.ui.theme.OgnelissShapeTokens
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.ui.text.font.FontWeight
import android.telecom.CallAudioState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.components.Dialpad
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R

@Composable
internal fun ControlsRow(
    audioState: CallAudio?,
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
    /** Вторая линия ждёт на удержании: вернуться к ней — «Переключить». */
    secondHeld: Boolean,
    isHolding: Boolean,
    /** Сеть позволяет удержание: разбор в CallManager.canHold. */
    canHold: Boolean = true,
    /** Ещё не соединились (2.12.4): «Удержать» видна, но погашена — ответят, и ряды не подпрыгнут. */
    connecting: Boolean = false,
    /** Две линии можно объединить: разбор в CallManager.canMerge. */
    canMerge: Boolean = false,
    /** Можно набрать ещё номер, не прерывая разговор. */
    canAddCall: Boolean = false,
    /** Обе линии соединены — «Переключить» (2.4.3, CallLines.swap). */
    canSwap: Boolean = false,
    onAddCall: () -> Unit = {}
) {
    val muted = audioState?.isMuted == true
    val speaker = audioState?.speakerOn == true
    val btAvailable = audioState?.supports(CallAudioState.ROUTE_BLUETOOTH) == true
    val wiredAvailable = audioState?.supports(CallAudioState.ROUTE_WIRED_HEADSET) == true
    /*
     * ЗВУК — ОДНОЙ КНОПКОЙ С МЕНЮ (2.9.30, этап 7, обзор окон Б4).
     * Было: «Динамик» и шестая плитка «Гарнитура» — две кнопки на один маршрут; выключение
     * «Динамика» при гарнитуре уводило звук в трубку, а не обратно в гарнитуру. Теперь, как в
     * Google Phone: пока маршрутов два (трубка и динамик) — прежний переключатель «Динамик»;
     * есть гарнитура или проводные наушники — одна кнопка с названием текущего маршрута,
     * касание открывает меню: телефон, наушники, динамик, гарнитуры по именам.
     */
    val routeMenu = btAvailable || wiredAvailable

    /*
     * СЕТКА КНОПОК (1.5.7 → 2.9.30, Б5).
     * 2.12.4: всегда по три, и первые три — микрофон, звук, клавиши: появилась «Удержать» —
     * они на месте. Было: четыре — одной строкой, и на третьей секунде разговора «Динамик»
     * уезжал из-под пальца.
     * во всех рядах, в неполном ряду — пустая ячейка (было: FlowRow с зазорами по ширине
     * подписей, второй ряд из двух вставал не под колонками первого). Нажимается вся ячейка —
     * круг и подпись (ToggleTile).
     */
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        add { m -> MicTile(muted, m) { CallManager.setMuted(!muted) } }
        if (routeMenu) {
            add { m -> AudioRouteTile(audioState, onManualAudioChange, m) }
        } else {
            add { m ->
                ToggleTile(speaker, OgnelissIcons.VolumeUp, stringResource(R.string.incall_speaker), m) {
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
            }
        }
        add { m -> ToggleTile(false, OgnelissIcons.Dialpad, stringResource(R.string.incall_keypad), m, toggle = false, onClick = onDialpad) }
        /*
         * Есть вторая линия на удержании — «Удержать» не показываем, её
         * дело делает «Переключить» (2.3.0, как в системном диалере).
         * Было: обе плитки; «Удержать» ставило на удержание обе линии,
         * и какая станет главной, было не угадать.
         */
        if ((canHold || connecting) && !secondHeld) {
            add { m -> HoldTile(isHolding, m, enabled = canHold, onClick = onHold) }
        }
        /*
         * «Добавить вызов» — набрать ещё номер, не кладя трубку.
         *
         * Раньше вторая линия появлялась только одним путём: кто-то
         * звонил сам. Позвонить третьему можно было, только выйдя
         * из экрана вызова в журнал, — и догадаться об этом нельзя.
         */
        // Линия одна — плитка есть всегда (2.12.4): на гудках и удержании погашена. Было: пропадала,
        // и «Удержать» переезжала из-под пальца в среднюю колонку
        if (canAddCall || !secondHeld && !canSwap && !canMerge) {
            add { m -> ToggleTile(false, OgnelissIcons.AddIcCall, stringResource(R.string.incall_add_call), m, toggle = false, enabled = canAddCall, onClick = onAddCall) }
        }
        /*
         * По возможности, а не по числу линий (2.12.4, ревью 05): у конференции с вызовами
         * внутри (CDMA) второй линии нет, а переключить и объединить она умеет сама. Было:
         * обе кнопки — только при второй линии. Пока номер набирается, CallLines их не даёт.
         */
        if (canSwap) add { m -> ToggleTile(false, OgnelissIcons.SwapCalls, stringResource(R.string.incall_swap), m, toggle = false, onClick = onSwap) }
        if (canMerge) add { m -> ToggleTile(false, OgnelissIcons.MergeType, stringResource(R.string.incall_merge), m, toggle = false, onClick = onMerge) }
    }
    ControlsGrid(tiles)
}

/**
 * Ряды кнопок разговора из ячеек равной ширины (2.9.30, Б5): общий для настоящего вызова
 * и псевдозвонка. В неполном ряду — пустые ячейки, чтобы колонки совпадали.
 */
@Composable
internal fun ControlsGrid(tiles: List<@Composable (Modifier) -> Unit>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        tiles.chunked(TILES_PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                // Одна в ряду — под средней колонкой, а не у левого края
                if (row.size == 1) Spacer(Modifier.weight(1f))
                row.forEach { tile -> tile(Modifier.weight(1f)) }
                if (row.size < TILES_PER_ROW) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Кнопка «куда идёт звук» — при гарнитуре или проводных наушниках (2.9.30, Б4).
 * Значок и подпись — текущий маршрут; касание — меню маршрутов с отметкой текущего.
 */
@Composable
private fun AudioRouteTile(
    audioState: CallAudio?,
    onManualAudioChange: () -> Unit,
    modifier: Modifier
) {
    var open by remember { mutableStateOf(false) }
    val route = audioState?.route ?: CallAudioState.ROUTE_EARPIECE
    val headset = stringResource(R.string.incall_bluetooth)
    // Имена гарнитур — уже в модели (2.10.0): на Android 14+ из конечной точки, ниже — по разрешению
    val devices = audioState?.bluetooth.orEmpty()
    val activeKey = audioState?.activeBluetoothKey
    val (icon, label) = when (route) {
        CallAudioState.ROUTE_SPEAKER -> OgnelissIcons.VolumeUp to stringResource(R.string.incall_speaker)
        CallAudioState.ROUTE_BLUETOOTH ->
            OgnelissIcons.Bluetooth to (devices.firstOrNull { it.key == activeKey }?.name ?: headset)
        CallAudioState.ROUTE_WIRED_HEADSET -> OgnelissIcons.Headphones to stringResource(R.string.incall_route_wired)
        else -> OgnelissIcons.PhoneAndroid to stringResource(R.string.incall_route_phone)
    }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        /*
         * Во всю ячейку, как соседние кнопки (2.10.0). Было: по ширине круга — подпись шире
         * него («Автомобиль», имя гарнитуры) обрезалась с обеих сторон, а нажимался только круг
         * с подписью, а не вся ячейка (Б5).
         */
        ToggleTile(
            active = route == CallAudioState.ROUTE_SPEAKER,
            icon = icon,
            label = label,
            modifier = Modifier.fillMaxWidth(),
            toggle = false,
            clickLabel = stringResource(R.string.incall_route_choose)
        ) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
          // Пункты — как в остальных меню приложения (SectionTopBar): bodyLarge, значок
          // onSurfaceVariant, высота FlowUi.menuItemHeight, масштаб окна — ScaledSheetContent
          ScaledSheetContent {
            @Composable
            fun item(text: String, itemIcon: androidx.compose.ui.graphics.vector.ImageVector, current: Boolean, pick: () -> Unit) {
                DropdownMenuItem(
                    text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(itemIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingIcon = if (current) { { Icon(OgnelissIcons.Check, contentDescription = null) } } else null,
                    onClick = { open = false; onManualAudioChange(); pick() },
                    modifier = Modifier.heightIn(min = FlowUi.menuItemHeight)
                )
            }
            if (audioState?.supports(CallAudioState.ROUTE_EARPIECE) == true) {
                item(stringResource(R.string.incall_route_phone), OgnelissIcons.PhoneAndroid, route == CallAudioState.ROUTE_EARPIECE) {
                    CallManager.setAudioRoute(CallAudioState.ROUTE_EARPIECE)
                }
            }
            if (audioState?.supports(CallAudioState.ROUTE_WIRED_HEADSET) == true) {
                item(stringResource(R.string.incall_route_wired), OgnelissIcons.Headphones, route == CallAudioState.ROUTE_WIRED_HEADSET) {
                    CallManager.setAudioRoute(CallAudioState.ROUTE_WIRED_HEADSET)
                }
            }
            item(stringResource(R.string.incall_speaker), OgnelissIcons.VolumeUp, route == CallAudioState.ROUTE_SPEAKER) {
                CallManager.setAudioRoute(CallAudioState.ROUTE_SPEAKER)
            }
            // Гарнитуры — по именам (Android 9+); имени нет или список недоступен — одной строкой
            if (devices.isNotEmpty()) {
                devices.forEach { device ->
                    item(
                        device.name ?: headset, OgnelissIcons.Bluetooth,
                        route == CallAudioState.ROUTE_BLUETOOTH && device.key == activeKey
                    ) { CallManager.selectBluetooth(device.key) }
                }
            } else if (audioState?.supports(CallAudioState.ROUTE_BLUETOOTH) == true) {
                item(headset, OgnelissIcons.Bluetooth, route == CallAudioState.ROUTE_BLUETOOTH) {
                    CallManager.setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
                }
            }
          }
        }
    }
}

private const val TILES_PER_ROW = 3

/**
 * МИКРОФОН (2.12.4). Было «Без звука» с перечёркнутым значком и до, и после касания: читалось
 * как «отключить динамик». Стало: значок и подпись — то, что сейчас; касание — наоборот.
 *
 * Телефон узкий и шрифт очень крупный — подпись короткая и до, и после: вторая строка «Микрофон
 * выключен» выталкивала за край того, кто ждёт на удержании. Состояние видно по кругу и значку,
 * TalkBack называет его отдельно.
 */
@Composable
internal fun MicTile(muted: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tight = isTightCallScreen()
    val on = stringResource(R.string.incall_mic)
    val off = stringResource(R.string.incall_mic_off)
    ToggleTile(
        active = muted,
        icon = if (muted) OgnelissIcons.MicOff else OgnelissIcons.Mic,
        label = if (muted && !tight) off else on,
        otherLabel = if (tight) null else if (muted) on else off,
        modifier = if (muted && tight) modifier.semantics { stateDescription = off } else modifier,
        toggle = false,
        clickLabel = stringResource(if (muted) R.string.incall_mic_turn_on else R.string.incall_mic_turn_off),
        onClick = onClick
    )
}

/** «Удержать», а на удержании — «Вернуться к разговору» (2.12.4): что сделает касание. */
@Composable
internal fun HoldTile(holding: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = ToggleTile(
    active = holding, icon = if (holding) OgnelissIcons.Call else OgnelissIcons.Pause,
    label = stringResource(if (holding) R.string.incall_unhold else R.string.incall_hold),
    otherLabel = stringResource(if (holding) R.string.incall_hold else R.string.incall_unhold),
    modifier = modifier, toggle = false, enabled = enabled, onClick = onClick
)

@Composable
internal fun ToggleTile(
    active: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    /** Переключатель (вкл./выкл.) или обычная кнопка: TalkBack читает по-разному. */
    toggle: Boolean = true,
    /** Что сделает касание — для TalkBack у кнопки-меню («Выбрать, куда идёт звук»). */
    clickLabel: String? = null,
    /**
     * Подпись в другом состоянии (2.12.4, проверка на четырёх языках). Место — под более высокую
     * из двух: «Микрофон» становился «Микрофон выключен» в две строки, и весь ряд подпрыгивал.
     */
    otherLabel: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    /*
     * КНОПКИ УПРАВЛЕНИЯ КРУПНЕЕ.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Во время разговора телефон часто держат у уха и нажимают вслепую,
     * глядя одним глазом: промах означает включённый динамик посреди
     * личного разговора.
     *
     * 2.9.30 (этап 7, обзор окон Б5): нажимается вся ячейка — круг и подпись,
     * а не только круг; круг — 72 dp там, где по высоте есть место (телефон
     * от 760 dp), иначе прежние 60 dp. Цвета прежние (1.4.0): выключенная —
     * клавиша панели с нейтральным значком, включённая — залита синим:
     * цвет означает «включено», а не «кнопка».
     */
    val tall = com.ogneliss.dialer.ui.adaptive.LocalWindowLayout.current.heightDp >= TALL_WINDOW_DP
    val circle = if (tall) LARGE_TILE else FlowUi.quickActionSize + 16.dp
    val labels = com.ogneliss.dialer.ui.theme.LocalAppearance.current.buttonLabels
    val press = remember { MutableInteractionSource() }
    // Включили — круг наливается, а не подменяется (2.12.4, Motion)
    val container by animateColorAsState(if (active) MaterialTheme.colorScheme.primary else PanelColors.key(), Motion.fade(), label = "tile")
    val content by animateColorAsState(if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, Motion.fade(), label = "tileIcon")
    val clickable = if (toggle) {
        Modifier.toggleable(
            value = active,
            enabled = enabled,
            interactionSource = press,
            role = androidx.compose.ui.semantics.Role.Switch,
            onValueChange = { onClick() }
        )
    } else {
        Modifier.clickable(enabled = enabled, onClickLabel = clickLabel, role = androidx.compose.ui.semantics.Role.Button, interactionSource = press, onClick = onClick)
    }
    Column(
        modifier
            .clip(MaterialTheme.shapes.large)
            .then(clickable)
            // Подписи нет (выключена в оформлении) — название читается TalkBack из описания
            .then(if (labels) Modifier else Modifier.semantics { contentDescription = label })
            .then(if (enabled) Modifier else Modifier.alpha(DISABLED_TILE))
            .padding(vertical = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Над живым фоном — тень и ободок (1.6.0): белая кнопка на светлом фоне иначе не видна
        Box(
            Modifier
                .pressScale(press)
                .ambientEdge(LocalControlsOnAmbient.current, CircleShape, MaterialTheme.colorScheme.outlineVariant)
                .size(circle)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(if (tall) 32.dp else 28.dp))
        }
        if (labels) {
            Spacer(Modifier.height(Space.s))
            // labelMedium: подпись под значком — тот же стиль, что у подписей в нижней панели журнала
            // Длинное имя гарнитуры (2.10.0) — многоточием на второй строке, а не обрезкой
            // На фото на весь экран — с тенью, как имя и номер (2.10.3, callTextShadow)
            // FitText (2.11.14): при крупном шрифте «Удержать» рвалось посреди слова
            val style = MaterialTheme.typography.labelMedium.copy(shadow = callTextShadow())
            Box(contentAlignment = Alignment.TopCenter) {
                if (otherLabel != null) FitText(
                    otherLabel, style = style, textAlign = TextAlign.Center, maxLines = 2, hyphenate = true,
                    modifier = Modifier.alpha(0f).clearAndSetSemantics {}
                )
                FitText(label, style = style, textAlign = TextAlign.Center, maxLines = 2, hyphenate = true)
            }
        }
    }
}

/** Высокое окно — телефоны 19,5 : 9 и выше: кнопки разговора крупные (72 dp), нижний блок поднят. */
internal const val TALL_WINDOW_DP = 760
private val LARGE_TILE = 72.dp

/** Прозрачность погашенной плитки — 38 %, как у выключенных элементов Material. */
private const val DISABLED_TILE = 0.38f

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
    contentColor: Color = Color.Unspecified,
    /** false — команда уже дана, ждём сеть (2.12.4): видна, но не нажимается. */
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    // Погашенная кнопка серая: белая подпись на ней не читалась бы
    val ink = if (enabled) contentColor.takeOrElse { LocalCallInks.current.on(color) } else MaterialTheme.colorScheme.onSurfaceVariant
    val press = remember { MutableInteractionSource() }
    Button(
        enabled = enabled,
        interactionSource = press,
        shape = OgnelissShapeTokens.callScreenButton,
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
            .pressScale(press)
            // Не ниже (2.11.14): при шрифте 200 % подпись в две строки выше кнопки
            .heightIn(min = FlowUi.primaryActionHeight + 16.dp)
            // Одна кнопка («Завершить») — не уже 152 dp, чтобы в неё легко
            // попасть; две в ряду — сколько даст ряд
            .then(if (shareRow) Modifier else Modifier.widthIn(min = FlowUi.callActionMinWidth))
    ) {
        /*
         * УЗКО И ШРИФТ КРУПНЫЙ — ЗНАК НАД СЛОВОМ (2.12.4). Было: рядом со знаком слову
         * оставалось 64 dp, и «Отклонить» рвалось на «Отклон / ить».
         */
        val cramped = shareRow &&
            LocalWindowLayout.current.widthDp / LocalDensity.current.fontScale < ROOMY_ROW_DP
        if (cramped) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = ink)
            BigButtonLabel(text, ink)
        } else {
            Icon(icon, contentDescription = null, tint = ink)
            Spacer(Modifier.width(Space.s))
            BigButtonLabel(text, ink)
        }
    }
}

@Composable
private fun BigButtonLabel(text: String, ink: Color) {
    /*
     * FitText (1.8.0): длинное слово уменьшается, а не рвётся посреди.
     * У автодозвона подписи длиннее прежних — «Дозваниваться» на узком
     * телефоне в половину ряда не помещалось и ломалось на «Дозванивать /
     * ся». Короткие подписи («Ответить», «Завершить») не меняются:
     * пока слово влезает, размер прежний.
     */
    FitText(
        text,
        style = androidx.compose.ui.text.TextStyle(fontSize = FlowUi.callNumberSize, fontWeight = FontWeight.Medium),
        color = ink,
        // Две строки и по центру: при крупном шрифте системы подпись
        // переносится целым словом, а не обрезается
        maxLines = 2,
        textAlign = TextAlign.Center
    )
}

/** Ширина окна в единицах шрифта, с которой знак и слово встают рядом в половине ряда. */
private const val ROOMY_ROW_DP = 300
