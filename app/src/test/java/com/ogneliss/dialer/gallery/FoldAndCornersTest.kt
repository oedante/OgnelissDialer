package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.CallScreenRules
import com.ogneliss.dialer.call.DtmfPanel
import com.ogneliss.dialer.call.TabletopCallLayout
import com.ogneliss.dialer.call.fittedDtmfKeyHeight
import com.ogneliss.dialer.ui.adaptive.Hinge
import com.ogneliss.dialer.ui.components.BottomCorners
import com.ogneliss.dialer.ui.components.DisplayCorner
import com.ogneliss.dialer.ui.components.clearOfDisplayCorners
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Чего нет у обычного телефона в галерее: сгиб «ноутбуком» и скруглённые углы экрана (2.12.4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "ru-w673dp-h841dp-mdpi")
class FoldAndCornersTest {

    @get:Rule val rule = createComposeRule()

    @Test
    fun `«ноутбуком» — все клавиши над сгибом, кнопки под ним (ревью 09)`() {
        val hinge = Hinge(startDp = 415f, endDp = 425f, vertical = false)
        rule.setContent {
            OgnelissDialerTheme {
                Surface {
                    TabletopCallLayout(
                        hinge,
                        {
                            DtmfPanel(
                                entered = "12", onPress = {}, onRelease = {}, onBackspace = {}, onClose = {},
                                keyHeight = fittedDtmfKeyHeight(hinge.startDp.toInt(), CallScreenRules.DTMF_RESERVED_LANDSCAPE_DP)
                            )
                        },
                        { Text("Кнопки разговора") },
                        { Text("Завершить") }
                    )
                }
            }
        }
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        "1234567890*#".forEach { c ->
            val node = rule.onNode(hasContentDescription(context.getString(R.string.a11y_dial_key, c.toString())))
            node.assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assert(bounds.bottom <= hinge.startDp) { "клавиша $c на сгибе: ${bounds.bottom}" }
        }
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        File("build/gallery").apply { mkdirs() }.resolve("incall_tabletop_keypad.png").outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `углы экрана — панель выше ровно на нехватку, и хватает одного круглого угла (ревью 20)`() {
        val heights = mutableMapOf<String, Int>()
        val round = DisplayCorner(56f)
        rule.setContent {
            androidx.compose.foundation.layout.Column {
                mapOf(
                    "прямые" to BottomCorners.NONE,
                    "круглые" to BottomCorners(round, round),
                    "один" to BottomCorners(right = round)
                ).forEach { (name, corners) ->
                    Box(
                        Modifier.onSizeChanged { heights[name] = it.height }.clearOfDisplayCorners(
                            side = 14.dp, bottom = 8.dp, rounding = CornerSize(28.dp), cellInset = 8.dp, corners = { corners }
                        )
                    ) { Box(Modifier.fillMaxWidth().height(60.dp)) }
                }
            }
        }
        rule.waitForIdle()
        // Расчёт: ячейка в 22 от края, 8 снизу, дуга 56 — не хватает 3,5
        assertEquals(mapOf("прямые" to 60, "круглые" to 64, "один" to 64), heights)
    }
}
