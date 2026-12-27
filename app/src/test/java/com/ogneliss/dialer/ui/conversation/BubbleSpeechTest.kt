package com.ogneliss.dialer.ui.conversation

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescriptionExactly
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ogneliss.dialer.sms.Message
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Что TalkBack говорит о сообщении: кто написал, текст, отмечено ли. Имена выдуманные. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-w411dp-h891dp")
class BubbleSpeechTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(outgoing: Boolean, checked: Boolean? = null) = rule.setContent {
        Bubble(
            message = Message(
                id = 1, isMms = false, threadId = 1, address = "+79001110001", body = "Буду в семь", date = 1_000L,
                outgoing = outgoing, status = if (outgoing) Message.Status.SENT else Message.Status.RECEIVED,
                read = true, subId = null
            ),
            incomingColor = Color.LightGray, author = "Анна", showTime = true, lastOwn = false, starred = false,
            onLongPress = {}, onClick = checked?.let { { _ -> } }, checked = checked,
            onRetry = {}, onDownload = {}, onOpenImage = {}
        )
    }

    @Test
    fun `чужое — с именем, и текст остаётся`() {
        show(outgoing = false)
        rule.onNodeWithText("Буду в семь").assert(hasContentDescriptionExactly("Анна"))
    }

    @Test
    fun `своё — «Вы»`() {
        show(outgoing = true)
        rule.onNodeWithText("Буду в семь").assert(hasContentDescriptionExactly("Вы"))
    }

    @Test
    fun `при выборе — отмечено или нет`() {
        show(outgoing = false, checked = true)
        rule.onNodeWithText("Буду в семь").assertIsOn()
    }

    @Test
    fun `при выборе — не отмечено`() {
        show(outgoing = false, checked = false)
        rule.onNodeWithText("Буду в семь").assertIsOff()
    }
}
