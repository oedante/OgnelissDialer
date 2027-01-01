package com.ogneliss.dialer.ui

import androidx.activity.compose.setContent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.RuleKind
import com.ogneliss.dialer.ui.screens.BlockListScreen
import com.ogneliss.dialer.ui.screens.MainDialerScreen
import com.ogneliss.dialer.ui.screens.SettingsHomeScreen
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * «НАЗАД» ЗАКРЫВАЕТ ТО, ЧТО ОТКРЫТО НА ЭКРАНЕ (2.9.26, техдолг, этап 6: порядок «Назад»).
 *
 * Обзор всех обработчиков «Назад» нашёл места, где системное «Назад» делало не то:
 *  - журнал: при открытом поиске с текстом первое «Назад» только стирало текст, поле оставалось;
 *  - SMS: у поиска не было обработчика — «Назад» сворачивало приложение с открытым поиском
 *    (здесь — закрывало активность: обработчика нет, «Назад» уходит системе);
 *  - настройки: у поиска не было обработчика — «Назад» уходило из настроек целиком;
 *  - «Правила номеров»: выбор нескольких правил не снимался «Назад».
 *
 * Здесь каждое такое состояние открывается настоящими нажатиями, «Назад» нажимается через
 * диспетчер активности (как системная кнопка или жест), и проверяется, что закрылось именно
 * открытое, а экран остался на месте.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class BackPressTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private fun settle(ms: Long = 600) {
        rule.mainClock.autoAdvance = false
        var t = 0L
        while (t < ms) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(10)
            t += 50
        }
    }

    /** До результата, а не на глаз: под полной нагрузкой 600 мс тестовых часов не хватало (2.12.4). */
    private fun settleUntil(ok: () -> Boolean) {
        var tries = 0
        do settle() while (!ok() && ++tries < 8)
    }

    private fun str(id: Int) = rule.activity.getString(id)
    private fun clickText(text: String) { rule.onAllNodesWithText(text, useUnmergedTree = true)[0].performClick(); settle() }

    /**
     * Пункт открытого меню — его же действием «нажатие»: меню выезжает панелью, и жест
     * у Robolectric может прийтись мимо, пока она в движении. Слово бывает и под меню
     * («Поиск» на панели) — меню рисуется последним.
     */
    private fun clickMenuItem(text: String) {
        val nodes = rule.onAllNodes(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        nodes[nodes.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }
    private fun searchFieldShown() = rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
    private fun textShown(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Системное «Назад» — кнопка или жест: через диспетчер активности. */
    private fun back() {
        rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private fun vm() = ViewModelProvider(rule.activity)[DialerViewModel::class.java]

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.activity.runOnUiThread { rule.activity.setContent { OgnelissDialerTheme { content() } } }
        settle()
    }

    @Test
    fun `журнал — поиск с текстом закрывается одним нажатием`() {
        val vm = vm()
        show {
            MainDialerScreen(
                vm = vm, prefilledNumber = null, onOpenContacts = {}, onOpenSettings = {}, onOpenFakeCallPicker = {},
                onOpenNotes = {}, onOpenReminders = {}, onOpenSubscriber = {}, onOpenBlockLists = {}
            )
        }
        clickText(str(R.string.bar_menu)); clickMenuItem(str(R.string.nav_search))
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("Анна")
        settle()
        assertTrue(searchFieldShown())

        back()

        assertFalse("Поле поиска осталось после «Назад»", searchFieldShown())
        assertEquals("", vm.state.value.query)
        assertFalse("Экран закрылся вместо поиска", rule.activity.isFinishing)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun `SMS — поиск закрывается, а не сворачивает приложение`() {
        // Поиск в SMS есть, когда приложение — SMS по умолчанию (роль и состояние, как в галерее)
        val roles = rule.activity.getSystemService(android.app.role.RoleManager::class.java)
        org.robolectric.Shadows.shadowOf(roles).addHeldRole(android.app.role.RoleManager.ROLE_SMS)
        val vm = vm()
        show {
            com.ogneliss.dialer.ui.conversation.MessagesScreen(
                vm = vm, onOpenConversation = {}, onOpenSection = {}, onOpenDialpad = {}, onOpenSettings = {}, onOpenNotes = {},
                onOpenReminders = {}, onOpenHelp = {}, onFakeCall = {}, onOpenCard = {}, onOpenBlockLists = {}
            )
        }
        val messages = ViewModelProvider(rule.activity)[com.ogneliss.dialer.ui.conversation.MessagesViewModel::class.java]
        val field = messages.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(messages) as kotlinx.coroutines.flow.MutableStateFlow<com.ogneliss.dialer.ui.conversation.MessagesViewModel.UiState>
        flow.value = flow.value.copy(loading = false, isDefaultSms = true, problem = null, autostartHint = false)
        settle()
        clickText(str(R.string.bar_menu)); clickMenuItem(str(R.string.nav_search))
        assertTrue(searchFieldShown())

        back()

        assertFalse("«Назад» ушло системе — приложение свернулось бы", rule.activity.isFinishing)
        assertFalse("Поле поиска осталось после «Назад»", searchFieldShown())
    }

    @Test
    fun `настройки — поиск закрывается, а не уходит из настроек`() {
        var left = false
        show { SettingsHomeScreen(onBack = { left = true }, onOpenCategory = {}, onOpenEntry = {}) }
        rule.onAllNodesWithContentDescription(str(R.string.settings_search))[0].performClick()
        settle()
        assertTrue(searchFieldShown())

        back()

        assertFalse("Поле поиска осталось после «Назад»", searchFieldShown())
        assertFalse(left)
        assertFalse("Экран закрылся вместо поиска", rule.activity.isFinishing)
    }

    @Test
    fun `правила номеров — «Назад» снимает выбор нескольких`() {
        val vm = vm()
        vm.addRule("+79005550001", RuleKind.BLOCK, null)
        vm.addRule("+79005550002", RuleKind.BLOCK, null)
        show { BlockListScreen(vm = vm, onBack = {}) }
        settle(1200)
        val title = str(R.string.rules_title)
        assertTrue(textShown(title))
        // Долгое нажатие на строку — её же действием (семантика combinedClickable): жест удержания
        // у Robolectric зависит от хода тестовых часов, а проверяем здесь «Назад», а не жест
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick) and hasText("+7 900 555-00-01"))[0]
            .performSemanticsAction(SemanticsActions.OnLongClick)
        settleUntil { !textShown(title) }
        assertFalse("Выбор не включился", textShown(title))

        back()
        settleUntil { textShown(title) }

        assertTrue("Выбор не снялся «Назад»", textShown(title))
        assertFalse("Экран закрылся вместо выбора", rule.activity.isFinishing)
        vm.removeRules(listOf("+79005550001", "+79005550002"))
        settle()
    }
}
