package com.ogneliss.dialer.ui

import androidx.compose.runtime.mutableIntStateOf

/**
 * СВЕРНУЛИ И ВЕРНУЛИСЬ — СПИСКИ РАЗДЕЛОВ С НАЧАЛА (2.12.4, владелец: «если промотать журнал, контакты
 * или смс, свернуть приложение и вернуться, то позиция сохраняется. После сворачивания нужно
 * возвращаться обратно»).
 *
 * Здесь только счёт сворачиваний; список сверяется с ним сам (rememberSectionListState).
 *
 * Не сворачивание — место в списке остаётся:
 * • поворот экрана;
 * • экран вызова поверх — приложение никто не покидал;
 * • погасший экран: телефон заблокировался посреди чтения;
 * • чужой экран, открытый отсюда же: написали в WhatsApp из середины контактов и вернулись к ним.
 * Что пришло за это время, покажет «↑ N новых» (ScrollToTopPill).
 */
internal object AppReturns {

    /*
     * Не с нуля, а со времени запуска процесса: свёрнутое приложение система может выгрузить,
     * и счёт с нуля совпал бы с сохранённым — список открылся бы на прежнем месте.
     */
    private val left = mutableIntStateOf((System.currentTimeMillis() / 1000 % 100_000_000).toInt())

    /** Растёт с каждым сворачиванием; чтение в композиции — с подпиской. */
    val count: Int get() = left.intValue

    private var openedFromHere = false

    /** Приложение само открывает другой экран (MainActivity.startActivityForResult). */
    fun opening() { openedFromHere = true }

    /** Главное окно снова впереди. */
    fun resumed() { openedFromHere = false }

    /** Главное окно ушло с экрана. */
    fun stopped(rotating: Boolean, screenOn: Boolean, callScreen: Boolean) {
        if (!rotating && screenOn && !callScreen && !openedFromHere) left.intValue++
    }
}
