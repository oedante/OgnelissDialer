package com.ogneliss.dialer.ui.components

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * РАЗДЕЛЫ ГЛАВНОГО ЭКРАНА (1.6.0, обзор интерфейса, П1 — вариант «Б»).
 *
 * Журнал и контакты — соседи, а не родитель и ребёнок: у обоих одна
 * нижняя панель, и первая кнопка на ней переключает между ними
 * (ListSwitchButton). Заметки и напоминания — рядом: до них долгим
 * нажатием на ту же кнопку, из меню и с боковой полосы планшета.
 *
 * [route] — маршрут навигации в RootScreen; порядок — как на боковой
 * полосе планшета и в списке разделов.
 */
enum class MainSection(val route: String, @StringRes val labelRes: Int) {
    JOURNAL("dialer", R.string.nav_journal),
    /** Переписка SMS (2.0.0): список разговоров. */
    MESSAGES("messages", R.string.nav_messages),
    CONTACTS("contacts", R.string.nav_contacts),
    NOTES("notes", R.string.nav_notes),
    REMINDERS("reminders", R.string.nav_reminders);

    /** Значок раздела — тот же, что на боковой полосе планшета. */
    val icon: ImageVector
        get() = when (this) {
            JOURNAL -> OgnelissIcons.Schedule
            MESSAGES -> OgnelissIcons.Textsms
            CONTACTS -> OgnelissIcons.Person
            NOTES -> OgnelissIcons.StickyNote2
            REMINDERS -> OgnelissIcons.Alarm
        }

    /**
     * Значок открытого раздела — залитый (2.9.38, обзор Б23). Было: открытый
     * отличался только цветом и подложкой, а цвет различают не все (и не на
     * всяком экране). Залитый значок — правило навигации Material: «где я»
     * видно и без цвета.
     *
     * «Журнал» (2.10.5): был History — линия часов со стрелкой, залитого вида
     * у неё нет, и открытый журнал отличался только подложкой. Владелец: «при
     * нахождении в журнале значок журнала без заливки». Стали часы (schedule) —
     * тот же смысл «недавнее», что у «Недавних» в звонилках, и залитый вид есть.
     */
    val selectedIcon: ImageVector
        get() = when (this) {
            JOURNAL -> OgnelissIcons.ScheduleFilled
            MESSAGES -> OgnelissIcons.TextsmsFilled
            CONTACTS -> OgnelissIcons.PersonFilled
            NOTES -> OgnelissIcons.StickyNote2Filled
            REMINDERS -> OgnelissIcons.AlarmFilled
        }

    /** Значок для места на панели: открытый раздел — залитым. */
    fun icon(selected: Boolean): ImageVector = if (selected) selectedIcon else icon

    /**
     * Соседний список — куда переключает касание кнопки: из журнала
     * в контакты, отовсюду остального — в журнал.
     */
    val sibling: MainSection
        get() = if (this == JOURNAL) CONTACTS else JOURNAL
}
