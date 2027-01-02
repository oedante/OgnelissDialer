package com.ogneliss.dialer.call

/*
 * Плитки управления разговором (звук, динамик, клавиши, удержание…) и большие
 * кнопки «Ответить» / «Завершить» (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import com.ogneliss.dialer.ui.components.pressScale
import com.ogneliss.dialer.ui.components.Motion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalDensity
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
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
    /** Который из двух рядов рисуем (2.12.4). */
    tiles: CallTiles,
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
    /** true — просьба ушла в сеть. */
    onMerge: () -> Boolean,
    /** Есть вторая линия — на удержании или набирается. */
    hasSecond: Boolean,
    /** Вторая линия ждёт на удержании: вернуться к ней — «Переключить». */
    secondHeld: Boolean,
    isHolding: Boolean,
    /** Сеть позволяет удержание: разбор в CallManager.canHold. */
    canHold: Boolean = true,
    /** Две линии можно объединить: разбор в CallManager.canMerge. */
    canMerge: Boolean = false,
    /** Можно набрать ещё номер, не прерывая разговор. */
    canAddCall: Boolean = false,
    /** Обе линии соединены — «Переключить» (2.4.3, CallLines.swap). */
    canSwap: Boolean = false,
    onAddCall: () -> Unit = {},
    /** «Заметка»; null — писать не к чему: номера нет (у конференции). */
    onNote: (() -> Unit)? = null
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
     * ДВА РЯДА ПО ТРИ, ГЛАВНЫЙ — ВНИЗУ (2.12.4, проверка макета «Малахит»).
     *
     * Было: микрофон, звук и клавиши — верхним рядом, а под ними то, что меняется: «Удержать»,
     * «Переключить», строка заметки. Вторая линия сдвигала главный ряд на 14 dp, второй
     * входящий и конференция — на 48: палец попадал мимо.
     *
     * Стало: главный ряд стоит прямо над отбоем и вне прокрутки (MainTiles), а меняется только
     * то, что выше него. Нажимается вся ячейка — круг и подпись (ToggleTile).
     */
    if (tiles == CallTiles.MAIN) {
        TileRow {
            MicTile(muted, Modifier.weight(1f)) { CallManager.setMuted(!muted) }
            if (routeMenu) AudioRouteTile(audioState, onManualAudioChange, Modifier.weight(1f))
            else ToggleTile(speaker, OgnelissIcons.VolumeUp, stringResource(R.string.incall_speaker), Modifier.weight(1f)) {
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
            ToggleTile(false, OgnelissIcons.Dialpad, stringResource(R.string.incall_keypad), Modifier.weight(1f), toggle = false, onClick = onDialpad)
        }
        return
    }
    /*
     * У КАЖДОЙ КОМАНДЫ СВОЯ ЯЧЕЙКА: «Удержать» или «Переключить», «Добавить вызов» или
     * «Объединить», «Заметка». Было: команды шли подряд, и с появлением «Объединить»
     * «Переключить» уезжала из-под пальца. Сейчас нельзя — ячейка погашена, а не пуста.
     *
     * Есть вторая линия — «Удержать» нет, её дело делает «Переключить» (2.3.0, как в системном
     * диалере): «Удержать» ставила на удержание обе линии, и какая станет главной, было не угадать.
     * По возможности, а не только по числу линий (ревью 05): у конференции с вызовами внутри
     * (CDMA) второй линии нет, а переключить и объединить она умеет сама.
     */
    val twoLines = hasSecond || canSwap || canMerge
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.m)) {
        // Две линии, а сеть всё ещё даёт удержать или добавить — рядом выше: ячейки под ним свои
        val holdToo = twoLines && canHold && !secondHeld
        if (holdToo || twoLines && canAddCall) TileRow {
            if (holdToo) HoldTile(isHolding, Modifier.weight(1f), onClick = onHold)
            if (canAddCall) AddCallTile(true, Modifier.weight(1f), onAddCall)
        }
        if (twoLines) MergeRefusal()
        TileRow {
            if (twoLines) {
                ToggleTile(
                    false, OgnelissIcons.SwapCalls, stringResource(R.string.incall_swap), Modifier.weight(1f), toggle = false,
                    // Место — как у «Удержать»: линий стало две, а ряд на той же высоте
                    otherLabel = if (isTightCallScreen()) null else stringResource(R.string.incall_unhold), enabled = canSwap, onClick = onSwap
                )
                MergeTile(canMerge, Modifier.weight(1f), onMerge)
            } else {
                HoldTile(isHolding, Modifier.weight(1f), enabled = canHold, onClick = onHold)
                AddCallTile(canAddCall, Modifier.weight(1f), onAddCall)
            }
            if (onNote != null) NoteTile(Modifier.weight(1f), onClick = onNote) else Spacer(Modifier.weight(1f))
        }
    }
}

/** Какой ряд кнопок разговора: главный стоит над отбоем, дополнительный — выше него (2.12.4). */
internal enum class CallTiles { EXTRA, MAIN }

/** Ряд кнопок разговора; ячейки равной ширины — Modifier.weight(1f). Общий с псевдозвонком. */
@Composable
internal fun TileRow(tiles: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, content = tiles)

/**
 * Главный ряд — прямо над отбоем и вне прокрутки (2.12.4). [shown] — false, пока открыты клавиши
 * или заметка и пока звонят.
 */
@Composable
internal fun MainTiles(shown: Boolean, controlsBlock: @Composable (CallTiles) -> Unit) =
    AnimatedVisibility(shown, enter = Motion.unfold(Alignment.Bottom), exit = Motion.fold(Alignment.Bottom)) {
        Column {
            controlsBlock(CallTiles.MAIN)
            Spacer(Modifier.height(if (isTightCallScreen()) Space.s else Space.xl))
        }
    }

/**
 * «Добавить вызов» — набрать ещё номер, не кладя трубку.
 *
 * Раньше вторая линия появлялась только одним путём: кто-то звонил сам. Позвонить третьему можно
 * было, только выйдя из экрана вызова в журнал, — и догадаться об этом нельзя.
 */
@Composable
internal fun AddCallTile(enabled: Boolean, modifier: Modifier, onClick: () -> Unit) = ToggleTile(
    false, OgnelissIcons.AddIcCall, stringResource(R.string.incall_add_call), modifier,
    toggle = false, enabled = enabled, onClick = onClick
)

/** «Заметка» — ячейкой в ряду (2.12.4). Было: строка «Записать заметку» под кнопками, то есть то, то нет. */
@Composable
internal fun NoteTile(modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = ToggleTile(
    false, OgnelissIcons.EditNote, stringResource(R.string.incall_note), modifier,
    toggle = false, clickLabel = stringResource(R.string.incall_note_add), enabled = enabled, onClick = onClick
)

/**
 * «Объединить» (2.12.4): нажали — «Объединяем…», пока сеть не ответит. Было: кнопка молчала, и её
 * нажимали ещё раз. Отказ сети — словами, MergeRefusal.
 */
@Composable
private fun MergeTile(enabled: Boolean, modifier: Modifier, onClick: () -> Boolean) {
    val refusals by CallManager.mergeRefusals.collectAsState()
    var waiting by remember(refusals) { mutableStateOf(false) }
    if (waiting) LaunchedEffect(Unit) {
        // Сеть промолчала — кнопка снова рабочая
        delay(MERGE_WAIT_MS)
        waiting = false
    }
    val idle = stringResource(R.string.incall_merge)
    val busy = stringResource(R.string.incall_merging)
    ToggleTile(
        false, OgnelissIcons.MergeType, if (waiting) busy else idle, modifier, toggle = false,
        otherLabel = if (waiting) idle else busy, enabled = enabled && !waiting
    ) { waiting = onClick() }
}

/** «Сеть не объединила вызовы» — строкой над кнопками и голосом TalkBack (2.12.4); сама уходит. */
@Composable
private fun MergeRefusal() {
    val refusals by CallManager.mergeRefusals.collectAsState()
    // Прошлые отказы — не про эти вызовы
    val before = remember { refusals }
    var shown by remember(refusals) { mutableStateOf(refusals != before) }
    if (shown) LaunchedEffect(refusals) {
        delay(MERGE_WAIT_MS)
        shown = false
    }
    AnimatedVisibility(shown, enter = Motion.unfold(Alignment.Bottom), exit = Motion.fold(Alignment.Bottom)) {
        Text(
            stringResource(R.string.incall_merge_refused),
            style = MaterialTheme.typography.bodyMedium.copy(shadow = callTextShadow()),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

private const val MERGE_WAIT_MS = 10_000L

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
            // Место — под самое длинное имя: сменили гарнитуру на динамик — ряд стоит (2.12.4)
            otherLabel = devices.mapNotNull { it.name }.maxByOrNull { it.length } ?: headset,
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
     * а не только круг. Цвета прежние (1.4.0): выключенная — клавиша
     * панели с нейтральным значком, включённая — залита цветом темы:
     * цвет означает «включено», а не «кнопка».
     *
     * 2.12.4 («Малахит»): круг везде 60 dp. Было 72 dp на высоком экране — со вторым входящим
     * они отнимали место у того, кто звонит. Нажимается по-прежнему ячейка около 110 × 100 dp.
     */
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
                .size(FlowUi.callTileSize)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(28.dp))
        }
        if (labels) {
            Spacer(Modifier.height(Space.s))
            // labelLarge, 14 sp (2.12.4; было labelMedium, 12): подпись читают на вытянутой руке
            // Длинное имя гарнитуры (2.10.0) — многоточием на второй строке, а не обрезкой
            // На фото на весь экран — с тенью, как имя и номер (2.10.3, callTextShadow)
            // FitText (2.11.14): при крупном шрифте «Удержать» рвалось посреди слова
            // Тесно — 12 sp: в 90 dp и при шрифте 200 % «Переключить» целиком встаёт только так
            val size = if (isTightCallScreen()) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
            val style = size.copy(shadow = callTextShadow())
            Box(contentAlignment = Alignment.TopCenter) {
                if (otherLabel != null && otherLabel != label) FitText(
                    otherLabel, style = style, textAlign = TextAlign.Center, maxLines = 2, hyphenate = true,
                    modifier = Modifier.alpha(0f).clearAndSetSemantics {}
                )
                FitText(label, style = style, textAlign = TextAlign.Center, maxLines = 2, hyphenate = true)
            }
        }
    }
}

/** Высокое окно — телефоны 19,5 : 9 и выше: нижний блок поднят. */
internal const val TALL_WINDOW_DP = 760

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
        style = androidx.compose.ui.text.TextStyle(fontSize = FlowUi.callButtonSize, fontWeight = FontWeight.Medium),
        color = ink,
        // Две строки и по центру: при крупном шрифте системы подпись
        // переносится целым словом, а не обрезается
        maxLines = 2,
        textAlign = TextAlign.Center
    )
}

/** Ширина окна в единицах шрифта, с которой знак и слово встают рядом в половине ряда. */
private const val ROOMY_ROW_DP = 300
