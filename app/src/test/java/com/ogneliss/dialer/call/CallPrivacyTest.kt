package com.ogneliss.dialer.call

import android.app.Application
import android.app.KeyguardManager
import com.ogneliss.dialer.data.NoteDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** ЗАМЕТКА НА ЗАПЕРТОМ ТЕЛЕФОНЕ (2.12.4, CallPrivacy): до разблокировки её нет. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CallPrivacyTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))

    private fun keyguard(shown: Boolean, secure: Boolean) {
        keyguard.setKeyguardLocked(shown)
        keyguard.setIsKeyguardSecure(secure)
    }

    @Test
    fun `заперт — только блокировка с защитой`() {
        keyguard(shown = true, secure = true)
        assertTrue(CallPrivacy.locked(app))
        keyguard(shown = false, secure = true)
        assertFalse("отперт", CallPrivacy.locked(app))
        keyguard(shown = true, secure = false)
        assertFalse("простой сдвиг ничего не защищает", CallPrivacy.locked(app))
        keyguard.setIsDeviceLocked(true)
        assertTrue(CallPrivacy.locked(app))
    }

    @Test
    fun `заголовок с заметкой на запертом телефоне и у другой линии не годится`() {
        val open = CallerTitle("+79001234567", withNote = true, display = NoteDisplay.Result("Сантехник Иван", null, true))
        assertTrue(open.fits("+79001234567", locked = false))
        assertFalse("заперли посреди разговора", open.fits("+79001234567", locked = true))
        assertFalse("другая линия", open.fits("+79007654321", locked = false))
        assertTrue(open.copy(withNote = false).fits("+79001234567", locked = true))
    }

    @Test
    fun `без заметки в заголовке имя или номер`() {
        assertEquals("Иван", NoteDisplay.forCallScreen("Иван", null, "+7 900 123-45-67").title)
        assertEquals("+7 900 123-45-67", NoteDisplay.forCallScreen(null, null, "+7 900 123-45-67").title)
    }
}
