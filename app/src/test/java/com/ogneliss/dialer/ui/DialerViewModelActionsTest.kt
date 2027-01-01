package com.ogneliss.dialer.ui

import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.CallLogEntry
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.settings.SwipeTuning
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.sms.smsPinKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * ДЕЙСТВИЯ DialerViewModel — СТРАХОВКА ДО РАЗБИЕНИЯ (2.9.17, техдолг, этап 4).
 *
 * У ViewModel на 3700 строк не было ни одного теста своих методов: экраны
 * снимались с подставленным состоянием, а что делают архив, закрепление,
 * блокировка, напоминания — не проверялось. Перед разнесением VM по частям
 * этот тест записывает видимый результат каждого переносимого действия:
 * что легло в настройки и базы, какое сообщение с «Отменить» ушло и что
 * делает сама отмена. Написан и прогнан на коде ДО переноса; после — без правок.
 *
 * VM — настоящая, из Hilt; помощники — DialerViewModelTestBase (2.9.18).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DialerViewModelActionsTest : DialerViewModelTestBase() {

    // ── Архив и закрепление переписок, архив журнала ───────────────────────

    @Test
    fun `переписки — закрепление и архив с отменой`() {
        val address = "+79001112233"
        val key = smsPinKey(address)
        vm.toggleSmsPin(address)
        await("закреплена") { key in vm.smsPinned.value }
        vm.toggleSmsPin(address)
        await("откреплена") { key !in vm.smsPinned.value }

        vm.archiveSms(mapOf(address to 5_000L))
        await("в архиве") { key in vm.smsArchived.value }
        val msg = lastMessage()
        assertEquals(R.string.msg_archived_many, msg.textRes)
        assertEquals("1", msg.formatArg)
        msg.undo!!.invoke()
        await("отмена вернула") { key !in vm.smsArchived.value }

        vm.archiveSms(mapOf(address to 5_000L))
        await("снова в архиве") { key in vm.smsArchived.value }
        vm.unarchiveSms(listOf(address))
        await("из архива") { key !in vm.smsArchived.value }

        vm.toggleSmsPin(address)
        vm.archiveSms(mapOf(address to 5_000L))
        await("закреплена и в архиве") { key in vm.smsPinned.value && key in vm.smsArchived.value }
        vm.forgetSmsThreads(listOf(address))
        await("забыта") { key !in vm.smsPinned.value && key !in vm.smsArchived.value }

        vm.toggleSmsPin(address)
        await("закреплена") { key in vm.smsPinned.value }
        vm.unpinSms(address)
        await("снята") { key !in vm.smsPinned.value }
    }

    @Test
    fun `журнал — архив карточек с отменой`() {
        val g = group("+79005550001", 42)
        vm.archiveGroups(listOf(g))
        await("в архиве") { 42L in vm.callArchivedIds.value }
        assertEquals(R.string.msg_archived_many, lastMessage().textRes)
        lastMessage().undo!!.invoke()
        await("отмена") { 42L !in vm.callArchivedIds.value }

        vm.archiveGroups(listOf(g))
        await("снова") { 42L in vm.callArchivedIds.value }
        vm.unarchiveGroups(listOf(g))
        await("вернули") { 42L !in vm.callArchivedIds.value }
    }

    // ── Свайпы ─────────────────────────────────────────────────────────────

    @Test
    fun `свайпы — дополнительные действия, подпись, чувствительность`() {
        val context = rule.activity
        vm.setSwipeExtraFor("sms_swipe_left", listOf(SwipeAction.CALL))
        await("sms влево") { vm.swipeExtraOf("sms_swipe_left").value == listOf(SwipeAction.CALL) }
        vm.setSwipeExtra(isRight = true, actions = listOf(SwipeAction.SMS))
        await("вправо") { vm.swipeRightExtra.value == listOf(SwipeAction.SMS) }
        assertEquals(vm.swipeRightExtra, vm.swipeExtraOf("swipe_right"))
        assertTrue(vm.choiceLabel(context, "swipe_right").contains(", "))
        assertFalse(vm.choiceLabel(context, "swipe_left").contains(", "))

        vm.resetChoice("swipe_right")
        await("сброс снимает дополнительные") { vm.swipeRightExtra.value.isEmpty() }

        val tuning = SwipeTuning.DEFAULT.copy(triggerDistanceDp = 99)
        vm.setSwipeTuning(tuning)
        await("чувствительность") { vm.swipeTuning.value == tuning }
        vm.resetSwipeTuning()
        await("по умолчанию") { vm.swipeTuning.value == SwipeTuning.DEFAULT }
    }

    // ── Закреплённые ───────────────────────────────────────────────────────

    @Test
    fun `закреплённые — закрепить, проверить, открепить`() {
        val e164 = "+79007770001"
        assertTrue(vm.pinNumber(e164))
        await("закреплён") { vm.isPinned(e164) }
        assertTrue(vm.pinnedNumbers.value.isNotEmpty())
        assertTrue(vm.pinNumber("+79007770002"))
        await("два") { vm.pinnedNumbers.value.size == 2 }
        val first = vm.pinnedNumbers.value.first()
        vm.movePinned(first, up = false)
        await("переставлен") { vm.pinnedNumbers.value.last() == first }
        vm.unpinNumber(e164)
        await("откреплён") { !vm.isPinned(e164) }
        vm.unpinKey(vm.pinnedNumbers.value.single())
        await("пусто") { vm.pinnedNumbers.value.isEmpty() }
        assertFalse(vm.isContactPinned(12345L))
    }

    // ── Заметки, отметки, блокировка, правила ──────────────────────────────

    @Test
    fun `заметка и отметка спама с отменой`() {
        val e164 = "+79003330001"
        vm.saveNote(e164, "перезвонить", listOf("работа"))
        await("заметка") { vm.state.value.notes[e164]?.note == "перезвонить" }

        vm.setSpamMark(e164, SpamMarkType.SPAM)
        await("отметка") { vm.state.value.spamMarks[e164]?.type == SpamMarkType.SPAM }
        val msg = lastMessage()
        assertEquals(R.string.msg_marked_spam, msg.textRes)
        msg.undo!!.invoke()
        await("снята отменой") { vm.state.value.spamMarks[e164] == null }

        vm.openNoteEditor(group(e164, 7))
        assertEquals("g7", vm.noteEditorFor.value?.key)
        vm.closeNoteEditor()
        assertNull(vm.noteEditorFor.value)
    }

    @Test
    fun `блокировка, разрешение и правила`() {
        val rules = keep(vm.rules)
        val e164 = "+79004440001"
        vm.blockNumber(e164)
        await("заблокирован") { vm.rules.value.any { it.pattern == e164 && it.isBlock } }
        assertEquals(R.string.msg_blocked, lastMessage().textRes)
        lastMessage().undo!!.invoke()
        await("отмена") { vm.rules.value.none { it.pattern == e164 } }

        vm.allowNumber(e164)
        await("разрешён") { vm.rules.value.any { it.pattern == e164 && it.isAllow } }
        await("«Разблокирован · Отменить»") { messages.lastOrNull()?.textRes == R.string.msg_unblocked }

        vm.addRule("+7800*", RuleKind.BLOCK, "реклама")
        await("маска") { vm.rules.value.any { it.pattern == "+7800*" } }
        // 2.9.22: SIM у правила — при добавлении и при правке; смена шаблона заменяет правило
        vm.addRule("+7910*", RuleKind.BLOCK, null, com.ogneliss.dialer.data.RuleSim.SIM1)
        await("маска SIM 1") { vm.rules.value.any { it.pattern == "+7910*" && it.sim == com.ogneliss.dialer.data.RuleSim.SIM1 } }
        vm.editRule("+7910*", "+7911*", RuleKind.BLOCK, "рассылки", com.ogneliss.dialer.data.RuleSim.SIM2)
        await("правка") {
            vm.rules.value.none { it.pattern == "+7910*" } &&
                vm.rules.value.any { it.pattern == "+7911*" && it.sim == com.ogneliss.dialer.data.RuleSim.SIM2 && it.comment == "рассылки" }
        }
        // 2.9.22: время у правила — при правке; «Всегда» снова снимает время
        val day = com.ogneliss.dialer.data.RuleTime(7 * 60, 18 * 60)
        vm.editRule("+7911*", "+7911*", RuleKind.BLOCK, "рассылки", com.ogneliss.dialer.data.RuleSim.SIM2, day)
        await("время") { vm.rules.value.any { it.pattern == "+7911*" && it.time == day } }
        vm.editRule("+7911*", "+7911*", RuleKind.BLOCK, "рассылки", com.ogneliss.dialer.data.RuleSim.SIM2, null)
        await("всегда") { vm.rules.value.any { it.pattern == "+7911*" && it.time == null } }
        vm.removeRule("+7911*")
        await("маска SIM 2 снята") { vm.rules.value.none { it.pattern == "+7911*" } }
        vm.removeRule("+7800*")
        await("маска снята") { vm.rules.value.none { it.pattern == "+7800*" } }
        vm.removeRules(listOf(e164))
        await("всё снято") { vm.rules.value.isEmpty() }
        rules.cancel()
    }

    /** 2.12.4 (ревью 18): «Проверить номер» отвечает тем же, что решил бы настоящий вызов. */
    @Test
    fun `проверка номера называет итог и причину`() {
        val app = rule.activity.application
        val rules = keep(vm.rules)
        val number = "+79006660077"
        vm.addRule(number, com.ogneliss.dialer.data.RuleKind.BLOCK, null)
        await("правило есть") { vm.rules.value.isNotEmpty() }
        fun check(): String {
            messages.clear()
            vm.checkNumber("+7 900 666-00-77")
            return lastMessage().formatArg.orEmpty()
        }
        // Диалер не телефон по умолчанию — вызовы до правил не доходят
        assertEquals(app.getString(com.ogneliss.dialer.R.string.rule_check_pass), check())
        org.robolectric.Shadows.shadowOf(app.getSystemService(android.telecom.TelecomManager::class.java))
            .setDefaultDialerPackage(app.packageName)
        val blocked = app.getString(com.ogneliss.dialer.R.string.blocked_prefix)
        assertTrue(check().startsWith(blocked))
        vm.removeRules(listOf(vm.rules.value.single().pattern))
        await("правила нет") { vm.rules.value.isEmpty() }
        assertEquals(app.getString(com.ogneliss.dialer.R.string.rule_check_pass), check())
        rules.cancel()
    }

    /** У карт решение разное — названы обе; одинаковое — одной строкой. */
    @Test
    fun `итог проверки по двум SIM`() {
        val block = com.ogneliss.dialer.call.SpamPolicy.Decision(
            com.ogneliss.dialer.call.SpamPolicy.Action.BLOCK, com.ogneliss.dialer.call.SpamPolicy.Reason.APP_BLOCK_LIST
        )
        val text = com.ogneliss.dialer.ui.components.BlockedReasonText
        val ru = ru(rule.activity.application)
        assertEquals("SIM 1: Пройдёт. SIM 2: Заблокирован\u00A0— в вашем чёрном списке", text.checked(ru, listOf(pass, block)))
        assertEquals("Заблокирован\u00A0— в вашем чёрном списке", text.checked(ru, listOf(block, block)))
    }

    private val pass = com.ogneliss.dialer.call.SpamPolicy.Decision(
        com.ogneliss.dialer.call.SpamPolicy.Action.ALLOW, com.ogneliss.dialer.call.SpamPolicy.Reason.NO_RULE_MATCHED
    )

    private fun ru(context: android.content.Context): android.content.Context = context.createConfigurationContext(
        android.content.res.Configuration(context.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag("ru")) }
    )

    // ── Напоминания ────────────────────────────────────────────────────────

    @Test
    fun `напоминания — запрос, постановка, отмена`() {
        val reminders = keep(vm.activeReminders)
        val number = "+79006660001"
        val g = group(number, 9)
        vm.requestReminder(g)
        assertEquals("g9", vm.reminderRequest.value?.key)
        vm.dismissReminderRequest()
        assertNull(vm.reminderRequest.value)

        vm.requestReminder(g)
        vm.scheduleReminderAt(number, "Имя", System.currentTimeMillis() + 3_600_000)
        assertNull(vm.reminderRequest.value)
        await("поставлено") { vm.activeReminders.value.any { it.e164 == number } }
        vm.cancelReminder(number)
        await("отменено") { vm.activeReminders.value.none { it.e164 == number } }

        vm.remindLater(number, null, 30)
        await("через полчаса") { vm.activeReminders.value.any { it.e164 == number } }
        reminders.cancel()
    }

    // ── Быстрый набор, псевдозвонок ────────────────────────────────────────

    @Test
    fun `быстрый набор и псевдозвонок`() {
        val speed = keep(vm.speedDial)
        vm.assignSpeedDial(3, "+79008880001", "Мама")
        await("назначено") { vm.speedDial.value.any { it.digit == 3 } }
        assertEquals("+79008880001", call { vm.speedDialFor(3) }?.number)
        vm.clearSpeedDial(3)
        await("снято") { vm.speedDial.value.none { it.digit == 3 } }
        speed.cancel()

        val at = keep(vm.fakeCallAt)
        vm.rememberFakeCallAt(123_456L)
        await("время") { vm.fakeCallAt.value == 123_456L }
        vm.forgetFakeCall()
        await("забыто") { vm.fakeCallAt.value == 0L }
        at.cancel()

        val caller = keep(vm.fakeCallCaller)
        vm.setFakeCallNumber("+79008880002")
        await("звонящий") { vm.fakeCallCaller.value.isNotBlank() }
        caller.cancel()
    }

    // ── Настройки и прочее ─────────────────────────────────────────────────

    @Test
    fun `настройки, определители, выгрузки`() {
        val settings = keep(vm.settingsState)
        vm.setSwitch("haptic", false)
        await("переключатель") { !vm.settingsState.value[SwitchSetting.HAPTIC] }
        assertTrue(vm.choiceTitle(rule.activity, "theme").isNotBlank())
        assertEquals("SYSTEM", vm.choiceValue("theme"))
        vm.handleSettingsAction("log_clear")
        vm.handleSettingsAction("sim_labels")
        settings.cancel()

        val lookup = keep(vm.enabledLookupProviders)
        vm.setLookupProvider(7, true)
        await("определитель") { "7" in vm.enabledLookupProviders.value }
        vm.setLookupProvider(7, false)
        await("выключен") { "7" !in vm.enabledLookupProviders.value }
        lookup.cancel()

        assertTrue(vm.callLogCsvFileName().endsWith(".csv"))
        assertTrue(vm.exportFileName(group("+79001230000", 1)).isNotBlank())
        assertTrue(vm.suggestedBackupFileName().isNotBlank())
        assertEquals(0, vm.computeStats().totalCalls)
        assertNull(vm.checkBeforeDial("112"))
    }

    @Test
    fun `сообщения и запросы редактора контакта`() {
        var undone = false
        vm.notifyWithUndo(R.string.msg_deleted_from_log_many, "3", onTimeout = {}, undo = { undone = true })
        val msg = lastMessage()
        assertEquals(R.string.msg_deleted_from_log_many, msg.textRes)
        assertEquals("3", msg.formatArg)
        msg.undo!!.invoke()
        assertTrue(undone)

        val requests = mutableListOf<DialerViewModel.ContactEditRequest>()
        val job = scope.launch { vm.contactEditRequests.collect { requests += it } }
        vm.createContact("+79001110000", "Новый")
        vm.editContact(5)
        vm.addNumberToExistingContact("+79001110001")
        await("три запроса") { requests.size == 3 }
        assertEquals(DialerViewModel.ContactEditRequest.Create("+79001110000", "Новый"), requests[0])
        assertEquals(DialerViewModel.ContactEditRequest.Edit(5), requests[1])
        assertEquals(DialerViewModel.ContactEditRequest.Attach("+79001110001"), requests[2])
        job.cancel()
    }
}
