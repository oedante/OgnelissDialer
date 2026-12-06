package com.ogneliss.dialer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * БЕГУНОК С БУКВОЙ У ПРАВОГО КРАЯ (2.9.35, Б10, обзор контактов П2-4).
 *
 * ── Зачем ──────────────────────────────────────────────────────────────────
 * В книге на 300–1000 человек до «Т» — десятки движений пальцем. Полоску
 * «А–Я» сбоку мы отвергли (ContactsScreen): в узкую полоску трудно попасть.
 * Google Контакты и «Телефон» делают иначе — крупным бегунком, который
 * тянут в любую сторону; при перетаскивании рядом пузырь с буквой.
 *
 * ── Когда виден ────────────────────────────────────────────────────────────
 * Только пока список листают пальцем (и пока он докатывается) и ещё
 * [HIDE_AFTER_MS] после остановки. Список стоит — бегунка нет: правый край
 * строки принадлежит трубке и свайпам. Возврат на прежнее место при
 * открытии экрана (scrollToItem) — не прокрутка пальцем, бегунок не
 * вспыхивает. Короткому списку (меньше [MIN_SCREENS] экранов) бегунок
 * не нужен.
 *
 * ── TalkBack ───────────────────────────────────────────────────────────────
 * Бегунок скрыт от него: подписи букв в списке — заголовки, по ним
 * TalkBack переходит сам. Бегунок — помощь пальцу, а не новое действие.
 *
 * @param labelForKey буква по ключу строки списка; null — у строки буквы нет
 *        (избранные, подвал) — пузырь показывает последнюю известную
 */
@Composable
fun LetterFastScroll(
    listState: LazyListState,
    labelForKey: (Any) -> String?,
    modifier: Modifier = Modifier
) {
    val labelFor by rememberUpdatedState(labelForKey)
    val scope = rememberCoroutineScope()
    val fingerOnList by listState.interactionSource.collectIsDraggedAsState()
    var dragging by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }

    // Длинный ли список: иначе бегунок только мешает
    val long by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo.size
            visible > 0 && info.totalItemsCount > visible * MIN_SCREENS
        }
    }

    // Показ — от пальца на списке или на самом бегунке
    LaunchedEffect(fingerOnList, dragging) {
        if (fingerOnList || dragging) shown = true
    }
    // Скрытие — через паузу после того, как всё остановилось
    val idle = !fingerOnList && !dragging && !listState.isScrollInProgress
    LaunchedEffect(shown, idle) {
        if (shown && idle) {
            delay(HIDE_AFTER_MS)
            shown = false
        }
    }

    // Буква строки у верхнего края — для пузыря
    val label by remember(listState) {
        derivedStateOf {
            listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.offset + it.size > 0 }
                ?.let { labelFor(it.key) }
        }
    }
    val lastLabel = remember { arrayOf("") }
    label?.let { lastLabel[0] = it }

    AnimatedVisibility(
        visible = shown && long,
        modifier = modifier.fillMaxHeight(),
        enter = fadeIn(tween(FADE_MS)),
        exit = fadeOut(tween(FADE_MS))
    ) {
        BoxWithConstraints(Modifier.fillMaxHeight().clearAndSetSemantics { }) {
            val density = LocalDensity.current
            val touchHeightPx = with(density) { TOUCH_HEIGHT.toPx() }
            val trackPx = (constraints.maxHeight - touchHeightPx).coerceAtLeast(1f)

            // Доля прокрутки: первая видимая строка из тех, что могут быть первыми
            val listFraction by remember(listState) {
                derivedStateOf {
                    val info = listState.layoutInfo
                    val maxFirst = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
                    (listState.firstVisibleItemIndex.toFloat() / maxFirst).coerceIn(0f, 1f)
                }
            }
            // Пока тянут — бегунок под пальцем, а не там, куда успел доехать список
            var dragFraction by remember { mutableFloatStateOf(0f) }
            val fraction = if (dragging) dragFraction else listFraction
            val thumbY = (fraction * trackPx).roundToInt()

            Row(
                Modifier.offset { IntOffset(0, thumbY) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dragging && lastLabel[0].isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(BUBBLE)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label ?: lastLabel[0], style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
                Box(
                    Modifier
                        .size(width = TOUCH_WIDTH, height = TOUCH_HEIGHT)
                        .pointerInput(listState, trackPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragFraction = listFraction
                                    dragging = true
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false }
                            ) { change, dy ->
                                change.consume()
                                dragFraction = (dragFraction + dy / trackPx).coerceIn(0f, 1f)
                                val info = listState.layoutInfo
                                val maxFirst = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
                                val target = (dragFraction * maxFirst).roundToInt()
                                scope.launch { listState.scrollToItem(target) }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(width = THUMB_WIDTH, height = THUMB_HEIGHT)
                            .clip(CircleShape)
                            .background(
                                if (dragging) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline
                            )
                    )
                }
            }
        }
    }
}

/** Сколько экранов должно быть в списке, чтобы бегунок появлялся. */
private const val MIN_SCREENS = 3

/** Сколько бегунок виден после остановки списка — как плавающая буква (1,2 с) с запасом. */
private const val HIDE_AFTER_MS = 1500L

private const val FADE_MS = 180

/** Место касания: крупнее видимой части — целиться не нужно. */
private val TOUCH_WIDTH = 40.dp
private val TOUCH_HEIGHT = 64.dp

/** Видимая часть бегунка — узкая пилюля у края. */
private val THUMB_WIDTH = 6.dp
private val THUMB_HEIGHT = 48.dp

/** Пузырь с буквой рядом с бегунком. */
private val BUBBLE = 56.dp
