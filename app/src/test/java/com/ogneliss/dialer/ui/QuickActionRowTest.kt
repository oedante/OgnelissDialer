package com.ogneliss.dialer.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.QuickAction
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Круги кнопок карточки — на одной линии при подписях в одну и в две строки (снимок пользователя, 27.12.2026). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "ru-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // настоящая ширина букв — иначе подпись не перенесётся
class QuickActionRowTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `короткая подпись не опускает кнопку`() {
        rule.setContent {
            Row(Modifier.width(240.dp)) {
                QuickAction(OgnelissIcons.Message, R.string.settings_large_buttons) {}
                QuickAction(OgnelissIcons.Message, R.string.action_call, prominent = true) {}
                QuickAction(OgnelissIcons.Message, R.string.action_more) {}
            }
        }
        fun bounds(label: Int) = rule.onNodeWithText(rule.activity.getString(label)).getUnclippedBoundsInRoot()
        val long = bounds(R.string.settings_large_buttons)
        val short = bounds(R.string.action_more)
        assertTrue("подпись должна занять две строки", long.height > short.height)
        assertEquals(long.top.value, short.top.value, 0.6f)
        // Крупный «Позвонить» приподнят над соседями: низ кругов общий
        assertTrue(bounds(R.string.action_call).top < short.top)
    }
}
