package com.ogneliss.dialer.ui.conversation

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.Contact
import com.ogneliss.dialer.data.SimSlot
import com.ogneliss.dialer.sms.smsPinKey
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * РЯД ДЕЙСТВИЙ ПЕРЕПИСКИ (2.12.0, ChatActions): SIM — касанием следующая, удержанием выбор;
 * номер — из списка; «Позвонить» — на месте всегда. Номера и имена выдуманные.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-w411dp-h891dp")
class ChatActionsTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val sims = listOf(
        SimSlot(subscriptionId = 11, slotIndex = 0, label = "SIM 1", number = null, carrier = "Оператор А"),
        SimSlot(subscriptionId = 22, slotIndex = 1, label = "SIM 2", number = null, carrier = "Оператор Б")
    )
    private fun number(value: String, label: String, primary: Boolean = false) =
        ConversationViewModel.PersonNumber(value, label, smsPinKey(value), 2, primary)

    private val mobile = number("+79001110001", "Мобильный", primary = true)
    private val work = number("+79001110009", "Рабочий")

    private var subId by mutableStateOf<Int?>(11)
    private var target by mutableStateOf(mobile.value)
    private var called = 0
    private var calledWith: SimSlot? = null

    private fun show(slots: List<SimSlot> = sims, canDial: Boolean = true) = rule.setContent {
        ChatActions(
            sims = slots, subId = subId, onSelectSim = { subId = it },
            targetLabel = numberTail(target),
            target = { cell, labels -> NumberPlace(listOf(mobile, work), target, { target = it }, cell, labels) },
            canDial = canDial, onCall = { called++ }, onCallWithSim = { calledWith = it }, callFill = null,
            infoIcon = OgnelissIcons.Info, infoLabelRes = R.string.subscriber_details, onInfo = {}, onMore = {},
            modifier = Modifier
        )
    }

    @Test
    fun `касание SIM — следующая карта, после последней — первая`() {
        show()
        rule.onNodeWithContentDescription("SIM 1").performClick()
        assertEquals(22, subId)
        rule.onNodeWithContentDescription("SIM 2").performClick()
        assertEquals(11, subId)
    }

    @Test
    fun `карта не выбрана — касание берёт первую`() {
        subId = null
        show()
        rule.onNodeWithContentDescription("SIM по умолчанию").performClick()
        assertEquals(11, subId)
    }

    @Test
    fun `удержание «Позвонить» — звонок с выбранной карты`() {
        show()
        rule.onNodeWithContentDescription("Позвонить").performSemanticsAction(SemanticsActions.OnLongClick)
        rule.onNodeWithText("Оператор Б").performClick()
        assertEquals(22, calledWith?.subscriptionId)
        assertEquals(0, called)
    }

    @Test
    fun `номер — последние цифры и отметка основного, выбор — из списка`() {
        show()
        rule.onNodeWithContentDescription("Мобильный", substring = true).performClick()
        rule.onNodeWithText("Мобильный · Основной номер").assertIsDisplayed()
        rule.onNodeWithText("Рабочий").performClick()
        assertEquals(work.value, target)
        rule.onNodeWithContentDescription("Рабочий", substring = true).assertIsDisplayed()
    }

    @Test
    fun `одна карта — места SIM нет, буквенному отправителю не позвонить`() {
        show(slots = sims.take(1), canDial = false)
        rule.onNodeWithContentDescription("SIM 1").assertDoesNotExist()
        rule.onNodeWithContentDescription("Позвонить").assertIsNotEnabled()
    }

    @Test
    fun `«Отправить» говорит, сколько SMS уйдёт, только когда их больше одной`() {
        assertEquals(1, smsParts(""))
        assertEquals(1, smsParts("а".repeat(70)))
        assertEquals(2, smsParts("а".repeat(71)))
        var parts by mutableStateOf(1)
        rule.setContent { ComposeSendButton(enabled = true, onSend = {}, onSendLater = null, parts = parts) }
        rule.onNodeWithContentDescription("Отправить").assertIsDisplayed()
        parts = 2
        rule.onNodeWithContentDescription("Отправить, 2 SMS").assertIsDisplayed()
    }

    @Test
    fun `подпись «Кому» — имя без фамилии, не из книги — последние цифры, буквы — как есть`() {
        val contact = Contact(1, "k1", "Анна Смирнова", null, false, emptyList())
        assertEquals("Анна", recipientLabel(contact, "+79001110001"))
        assertEquals("0001", recipientLabel(null, "+79001110001"))
        assertEquals("BANK", recipientLabel(null, "BANK"))
    }
}
