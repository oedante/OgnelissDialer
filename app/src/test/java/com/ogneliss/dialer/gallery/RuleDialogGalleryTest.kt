package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.RuleSim
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.screens.RuleSimChips
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import com.ogneliss.dialer.ui.theme.Space
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * ВЫБОР SIM В ОКНЕ ПРАВИЛА СПИСКА (2.9.22, RuleSim).
 *
 * Само окно правила (AddRuleDialog) под Robolectric не снимается: Compose с ним не
 * приходит в покой, и так было и до 2.9.22 (проверено на окне без выбора SIM). Новое
 * в окне — заголовок «Для какой SIM» и чипы; они снимаются здесь отдельно, в том же
 * виде: rule_sim_<выбор>.png в build/gallery.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class RuleDialogGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    private fun settle(ms: Long = 600) {
        rule.mainClock.autoAdvance = false
        var t = 0L
        while (t < ms) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(12)
            t += 50
        }
    }

    private fun shot(name: String, selected: RuleSim, mode: ThemeMode = ThemeMode.LIGHT) {
        rule.mainClock.autoAdvance = false
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme(themeMode = mode) {
                    Surface {
                        Column(Modifier.padding(Space.l)) {
                            Text(
                                stringResource(R.string.rule_sim_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(Space.xs))
                            RuleSimChips(selected, onSelect = {})
                        }
                    }
                }
            }
        }
        settle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(out, "rule_sim_$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        assertTrue(File(out, "rule_sim_$name.png").exists())
    }

    @Test fun `обе SIM`() = shot("both", RuleSim.BOTH)
    @Test fun `только SIM 1`() = shot("sim1", RuleSim.SIM1)
    @Test fun `только SIM 2 — тёмная тема`() = shot("sim2_dark", RuleSim.SIM2, ThemeMode.DARK)
}
