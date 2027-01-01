package com.ogneliss.dialer.ui

import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogFilter
import com.ogneliss.dialer.data.CallLogRowMapper
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.NumberInfo
import com.ogneliss.dialer.data.NumberPresentation
import com.ogneliss.dialer.data.PhoneNumber
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.settings.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ЖУРНАЛ, ПОИСК, СВАЙПЫ, ВЫБОР SIM — СТРАХОВКА ДО ВТОРОЙ ПОЛОВИНЫ РАЗБИЕНИЯ
 * (2.9.18, техдолг, этап 4б).
 *
 * Как и DialerViewModelActionsTest (2.9.17): видимый итог каждого действия
 * журнала — что попало в состояние, строки, окна запросов, буфер обмена, какое
 * сообщение с «Отменить» ушло. Написан и прогнан на коде ДО переноса.
 * Разрешений на журнал у Robolectric нет — журнал подставляется в состояние.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DialerViewModelJournalTest : DialerViewModelTestBase() {

    /** Подписи строк без ресурсов: тексту здесь не до оформления. */
    private object FakeLabels : CallLogRowMapper.Labels {
        override fun infoSummary(info: NumberInfo?): String? = null
        override fun accessibility(title: String, type: CallType, date: String) = "$title $date"
        override fun today(time: String) = "сегодня $time"
        override fun yesterday(time: String) = "вчера $time"
        override val fingerprint: Int get() = 42
    }

    private val anna = Contact(
        id = 1, lookupKey = "k1", displayName = "Анна Петрова", photoUri = null, starred = false,
        numbers = listOf(PhoneNumber("+79001112233", "Мобильный", "+79001112233"))
    )

    private val twoSims = listOf(SimSlot(11, 0, "Работа", null), SimSlot(12, 1, "Дом", null))

    // ── Загрузка, прокрутка, свой номер, клавиатура ────────────────────────

    @Test
    fun `журнал — загрузка без разрешений, прокрутка, свой номер, клавиатура`() {
        await("первая загрузка") { !vm.state.value.loading }
        vm.loadMore()
        assertFalse(vm.loadingMore.value)
        vm.regroupOnly()

        vm.onReturnedToForeground()
        assertTrue(vm.scrollToTop.value)
        vm.onScrolledToTop()
        assertFalse(vm.scrollToTop.value)

        vm.rememberLogScroll(5, 12, 0)
        assertEquals(5, vm.logScrollIndex)
        assertEquals(12, vm.logScrollOffset)
        // Тот же заход (вернулись из карточки) — место прежнее, другой раздел — с начала
        vm.startLogVisit(0)
        assertEquals(5, vm.logScrollIndex)
        vm.startLogVisit(1)
        assertEquals(0, vm.logScrollIndex)
        assertEquals(0, vm.logScrollOffset)
        // Прежний экран дорастворился позже — чужое место не записано
        vm.rememberLogScroll(9, 9, 0)
        assertEquals(0, vm.logScrollIndex)
        vm.rememberContactsScroll(3, 4, 0)
        assertEquals(3, vm.contactsScrollIndex)
        assertEquals(4, vm.contactsScrollOffset)

        // В E.164 по региону устройства — тем же разбором, что в приложении
        val own = com.ogneliss.dialer.util.PhoneFormatter.toE164("8 900 123-45-67")
        vm.setOwnNumber("8 900 123-45-67")
        await("свой номер") { vm.ownNumber.value == own && own.isNotBlank() }

        vm.requestDialpad()
        assertTrue(vm.takeDialpadRequest())
        assertFalse(vm.takeDialpadRequest())

        val before = vm.closeSwipes.value
        vm.closeAllSwipes()
        assertEquals(before + 1, vm.closeSwipes.value)
        assertNull(vm.simSlotForAccount(null))
    }

    @Test
    fun `доступ к контактам отозван — прежняя книга с экрана уходит`() {
        await("первая загрузка") { !vm.state.value.loading }
        setState { it.copy(contacts = listOf(anna)) }
        vm.refresh(force = true)
        await("контактов нет") { vm.state.value.contacts.isEmpty() }
    }

    // ── Поиск и фильтры ────────────────────────────────────────────────────

    @Test
    fun `поиск — номер, очистка, сервисный код, голос, фильтр`() {
        await("первая загрузка") { !vm.state.value.loading }
        val g = group("+79001112233", 1).copy(contactId = 1, displayName = "Анна Петрова")
        val other = group("+79005550000", 2)
        setState { it.copy(contacts = listOf(anna), callLog = listOf(g, other)) }

        vm.onQueryChange("9001112")
        assertEquals("9001112", vm.state.value.query)
        await("найдено") { vm.state.value.filteredContacts.any { it.id == 1L } }
        assertTrue(vm.state.value.filteredLog.any { it.key == "g1" })
        assertTrue(vm.state.value.filteredLog.none { it.key == "g2" })

        vm.onQueryChange("")
        assertTrue(vm.state.value.filteredContacts.isEmpty() && vm.state.value.filteredLog.isEmpty())

        vm.onQueryChange("*#06#")
        assertEquals("", vm.state.value.query)
        assertNotNull(vm.imeiInfo.value)
        vm.dismissImei()
        assertNull(vm.imeiInfo.value)

        vm.handleVoiceResult(listOf("8 900 555 00 00"))
        assertTrue(vm.state.value.query.contains("9005550000"))
        vm.onQueryChange("")

        val filtered = keep(vm.filteredLog)
        await("без фильтра") { vm.filteredLog.value.size == 2 }
        vm.setFilter(CallLogFilter(unknownOnly = true))
        assertEquals(CallLogFilter(unknownOnly = true), vm.filter.value)
        await("только незнакомые") { vm.filteredLog.value.map { it.key } == listOf("g2") }
        vm.setFilter(CallLogFilter(types = setOf(CallType.MISSED)))
        await("пропущенных нет") { vm.filteredLog.value.isEmpty() }
        vm.setFilter(CallLogFilter())
        filtered.cancel()

        vm.callFromDialpad("", 0)
        assertEquals("", vm.state.value.query)
    }

    // ── Строки журнала ─────────────────────────────────────────────────────

    @Test
    fun `строки — сборка, повторное использование, пометка блокировки`() {
        await("первая загрузка") { !vm.state.value.loading }
        val g1 = group("+79001112233", 1)
        val g2 = group("+79005550000", 2)
        setState { it.copy(contacts = listOf(anna), callLog = listOf(g1, g2)) }
        val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT)

        vm.rebuildRows(listOf(g1, g2), FakeLabels, format)
        await("строки") { vm.rows.value.map { it.key } == listOf("g1", "g2") }
        val first = vm.rows.value

        // Та же обстановка и те же записи — строки берутся повторно, не собираются заново
        vm.rebuildRows(listOf(g1, g2), FakeLabels, format)
        settle()
        assertEquals(listOf("g1", "g2"), vm.rows.value.map { it.key })
        assertSame("неизменная строка берётся повторно", first[0], vm.rows.value[0])

        val rules = keep(vm.rules)
        vm.blockNumber("+79005550000")
        await("правило") { vm.rules.value.any { it.pattern == "+79005550000" } }
        vm.rebuildRows(listOf(g1, g2), FakeLabels, format)
        await("пометка блокировки") { vm.rows.value.getOrNull(1)?.let { it !== first[1] } == true }
        rules.cancel()
    }

    // ── Свайпы, звонок, варианты номеров ───────────────────────────────────

    @Test
    fun `свайпы — заметка, напоминание, удаление с отменой, блок, копирование`() {
        await("первая загрузка") { !vm.state.value.loading }
        val g = group("+79007770001", 5)

        vm.performSwipe(SwipeAction.ADD_NOTE, g)
        await("редактор заметки") { vm.noteEditorFor.value?.key == "g5" }
        vm.closeNoteEditor()
        vm.performSwipe(SwipeAction.REMIND_CALLBACK, g)
        await("выбор срока") { vm.reminderRequest.value?.key == "g5" }
        vm.dismissReminderRequest()

        vm.performSwipe(SwipeAction.DELETE_FROM_LOG, g)
        await("скрыта до «Отменить»") { "g5" in vm.pendingDeletion.value }
        assertEquals(R.string.msg_deleted_from_log, lastMessage().textRes)
        lastMessage().undo!!.invoke()
        await("отмена вернула") { "g5" !in vm.pendingDeletion.value }

        val rules = keep(vm.rules)
        vm.performSwipe(SwipeAction.BLOCK_NUMBER, g)
        await("заблокирован свайпом") { vm.rules.value.any { it.pattern == g.e164 && it.isBlock } }
        await("«Заблокирован · Отменить»") { messages.lastOrNull()?.textRes == R.string.msg_blocked }
        messages.last().undo!!.invoke()
        await("снят отменой") { vm.rules.value.none { it.pattern == g.e164 } }
        rules.cancel()

        vm.handleSwipe(SwipeAction.COPY_NUMBER, g)
        idle()
        val clip = rule.activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip
        assertEquals(g.number, clip?.getItemAt(0)?.text?.toString())

        // Вызов без номера: свайп ничего не делает, кроме «Удалить»
        val hidden = g.copy(key = "g6", presentation = NumberPresentation.RESTRICTED)
        vm.performSwipe(SwipeAction.ADD_NOTE, hidden)
        idle()
        assertNull(vm.noteEditorFor.value)
        vm.performSwipe(SwipeAction.NONE, g)
    }

    @Test
    fun `удаление — несколько карточек с отменой, повтор не дублирует`() {
        await("первая загрузка") { !vm.state.value.loading }
        val g1 = group("+79001230001", 21)
        val g2 = group("+79001230002", 22)
        vm.deleteGroupsWithUndo(listOf(g1, g2))
        await("обе скрыты") { vm.pendingDeletion.value.containsAll(listOf("g21", "g22")) }
        val msg = lastMessage()
        assertEquals(R.string.msg_deleted_from_log_many, msg.textRes)
        assertEquals("2", msg.formatArg)
        val count = messages.size
        vm.deleteGroupsWithUndo(listOf(g1))
        idle()
        assertEquals("повтор того же — без второго сообщения", count, messages.size)
        msg.undo!!.invoke()
        await("отмена") { vm.pendingDeletion.value.isEmpty() }
    }

    @Test
    fun `выбор SIM, трубка, варианты номеров, панель свайпа`() {
        await("первая загрузка") { !vm.state.value.loading }
        val g = group("+79008880001", 31, numbers = listOf("+79008880001", "+79008880002"))
        setState { it.copy(sims = twoSims) }

        vm.chooseSim(g.number, DialerViewModel.SimAction.CALL, "Пётр")
        await("окно выбора") { vm.simRequest.value != null }
        val request = vm.simRequest.value!!
        assertEquals("Пётр", request.displayName)
        assertEquals(2, request.sims.size)
        assertEquals(DialerViewModel.SimAction.CALL, request.action)
        assertTrue("«Запоминать SIM» по умолчанию вкл.", request.remembers)
        vm.dismissSimRequest()
        assertNull(vm.simRequest.value)

        var returned = false
        vm.performSwipe(SwipeAction.CALL, g) { returned = true }
        await("свайп «Позвонить» при двух картах — выбор") { vm.simRequest.value != null }
        assertTrue("строка вернулась до окна", returned)
        vm.dismissSimRequest()

        vm.chooseSim(g.number, DialerViewModel.SimAction.SMS)
        await("SMS — тоже выбор") { vm.simRequest.value?.action == DialerViewModel.SimAction.SMS }
        assertFalse(vm.simRequest.value!!.remembers)
        vm.dismissSimRequest()

        assertEquals(SwipeAction.CALL, vm.handsetAction())

        // Запись журнала — на её номер, даже если номеров несколько
        assertNull(vm.numberRequest.value)

        assertNull(vm.directActionAppearance(SwipeAction.NONE))
        assertNotNull(vm.directActionAppearance(SwipeAction.CALL))
        assertTrue(vm.revealActionsFor(SwipeAction.NONE, listOf(SwipeAction.SMS), g, twoSims).isEmpty())
        assertEquals(2, vm.revealActionsFor(SwipeAction.CALL, listOf(SwipeAction.SMS), g, twoSims).size)
        assertTrue(vm.revealActions(SwipeAction.CALL, g, twoSims).isNotEmpty())
    }

    /*
     * 2.12.4: контакт с двумя номерами без основного. Было: трубка, свайп и найденный контакт
     * молча звонили на первый, а окно выбора номера не открывалось ниоткуда.
     */
    @Test
    fun `контакт с несколькими номерами — сначала номер, потом карта`() {
        await("первая загрузка") { !vm.state.value.loading }
        fun person(primary: Boolean) = com.ogneliss.dialer.data.Contact(
            7, "k7", "Борис", null, false,
            listOf(
                com.ogneliss.dialer.data.PhoneNumber("+79008880001", "Мобильный", "+79008880001"),
                com.ogneliss.dialer.data.PhoneNumber("+74951234567", "Рабочий", "+74951234567", primary = primary)
            )
        )
        fun row(query: String = "") = com.ogneliss.dialer.ui.screens.contactAsGroup(person(false), query)
        setState { it.copy(sims = twoSims, contacts = listOf(person(false))) }

        for (action in listOf(SwipeAction.CALL, SwipeAction.SMS, SwipeAction.CALL_SIM2)) {
            var returned = false
            vm.performSwipe(action, row()) { returned = true }
            val asked = vm.numberRequest.value
            assertEquals("$action", listOf("Мобильный", "Рабочий"), asked?.numbers?.map { it.label })
            // «Позвонить с SIM 2» карту уже выбрало
            assertEquals("$action", if (action == SwipeAction.CALL_SIM2) listOf(1) else listOf(0, 1), asked?.sims?.map { it.slotIndex })
            assertEquals("$action", if (action == SwipeAction.CALL_SIM2) 1 else -1, asked?.slot)
            assertTrue("строка вернулась до окна", returned)
            vm.dismissNumberRequest()
        }

        // Набрали цифры рабочего — он и нужен: остаётся выбрать карту
        vm.performSwipe(SwipeAction.CALL, row("4951"))
        await("карта для найденного номера") { vm.simRequest.value != null }
        assertEquals("+74951234567", vm.simRequest.value!!.number)
        assertNull(vm.numberRequest.value)
        vm.dismissSimRequest()

        // Есть основной — вопроса о номере нет; удержание трубки всё равно даёт выбрать
        setState { it.copy(contacts = listOf(person(true))) }
        vm.performSwipe(SwipeAction.CALL, row())
        await("карта при основном номере") { vm.simRequest.value != null }
        assertNull(vm.numberRequest.value)
        vm.dismissSimRequest()
        vm.chooseCall(row(), "Борис")
        assertEquals(2, vm.numberRequest.value?.numbers?.size)
        vm.dismissNumberRequest()
    }

    /** 2.12.4: касание в карточке, заметках и напоминаниях спрашивает карту так же, как свайп. */
    @Test
    fun `карта не выбрана — вопрос и у простого касания`() {
        await("первая загрузка") { !vm.state.value.loading }
        setState { it.copy(sims = twoSims) }
        vm.call("+79008880001")
        await("выбор карты") { vm.simRequest.value != null }
        assertEquals(DialerViewModel.SimAction.CALL, vm.simRequest.value!!.action)
        assertFalse("карта на месте — окно не говорит, что её нет", vm.simRequest.value!!.missing)
        vm.dismissSimRequest()

        // «Только SIM 1» — выбирать не из чего
        val settings = keep(vm.settingsState)
        call { vm.prefs.setDefaultSim(0) }
        await("настройка дошла") { vm.outgoingSims().size == 1 }
        vm.chooseSim("+79008880001", DialerViewModel.SimAction.CALL)
        settle()
        assertNull(vm.simRequest.value)
        settings.cancel()
    }

    @Test
    fun `выбор с перестройкой журнала и его сброс`() {
        val settings = keep(vm.settingsState)
        vm.setChoice("sort_order", "ALPHABET")
        await("сортировка") { vm.choiceValue("sort_order") == "ALPHABET" }
        vm.resetChoice("sort_order")
        await("сброшена") { vm.choiceValue("sort_order") != "ALPHABET" }
        vm.setChoice("grouping", "NONE")
        await("группировка") { vm.choiceValue("grouping") == "NONE" }
        settings.cancel()
    }
}
