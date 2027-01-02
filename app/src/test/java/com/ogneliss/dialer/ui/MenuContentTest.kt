package com.ogneliss.dialer.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.ui.screens.OverflowMenu
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * В МЕНЮ — ОСНОВНОЕ (2.12.4; владелец: «импорт из файла лишний… оставить основные действия, а остальное
 * убрать в настройки», «вопросы и ответы и на главный экран тоже можно убрать»).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class MenuContentTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private fun count(text: String) =
        rule.onAllNodes(hasText(text) and hasAnyAncestor(isDialog()), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `настройки и тема есть, разового и справки нет`() {
        rule.mainClock.autoAdvance = false
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                OgnelissDialerTheme {
                    OverflowMenu(
                        expanded = true, onDismiss = {}, settings = SettingsState(), onThemeToggle = {}, onSettings = {},
                        onFakeCall = {}, onNotes = {}, onReminders = {}, onMessages = {}, onSearch = {}, onFilters = {}
                    )
                }
            }
        }
        repeat(20) { rule.mainClock.advanceTimeBy(50); ShadowLooper.idleMainLooper() }
        listOf("Псевдозвонок", "Настройки", "Тёмная тема", "Поиск").forEach { assertEquals(it, 1, count(it)) }
        listOf("Действия", "Импорт из файла", "Вопросы и ответы", "На главный экран", "Значки «SMS» и «Контакты»")
            .forEach { assertEquals(it, 0, count(it)) }
    }
}
