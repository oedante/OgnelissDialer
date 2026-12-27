package com.ogneliss.dialer.ui.components

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * ВЕРХНИЙ КРАЙ НИЖНЕЙ ПАНЕЛИ — ЛИНИЯ panelTopLine (1.7.0–13.12.2026) убрана:
 * нижние панели разделов, поиска, выбора и карточки — острова со своей рамкой
 * (PanelIsland.kt). Линия осталась только у колонки разделов справа — слева,
 * у края списка.
 */

/**
 * Край колонки разделов справа (2.9.3, SideSectionRail) — линия 1 dp слева
 * (как была над нижней панелью до острова): колонка — та же панель, повёрнутая
 * к краю экрана. Рисуется поверх содержимого; цвет — OgnelissSurfaces.divider.
 */
fun Modifier.panelStartLine(color: Color): Modifier = drawWithContent {
    drawContent()
    val stroke = PANEL_LINE.toPx()
    // Справа налево «начало» — правый край (2.11.14)
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - stroke / 2f else stroke / 2f
    drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
}

/** Толщина линии — как у OgnelissDivider. */
private val PANEL_LINE = 1.dp
