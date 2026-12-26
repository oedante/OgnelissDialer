package com.ogneliss.dialer.settings

import android.app.Application
import com.ogneliss.dialer.sms.SmsGroup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «СБРОСИТЬ НАСТРОЙКИ» ВОЗВРАЩАЕТ НАСТРОЙКИ, НО НЕ СТИРАЕТ ДАННЫЕ (2.11.14).
 *
 * До 2.11.14 сброс очищал всё хранилище: пропадали группы SMS, архив, закреплённые, правила
 * и названия SIM, согласие с условиями — хотя окно обещало, что данные сохранятся.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResetKeepsDataTest {

    private val app: Application = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)

    @After
    fun tearDown() = runBlocking { prefs.resetAll(keepData = false) }

    @Test
    fun `настройки — по умолчанию, данные — на месте`() = runBlocking {
        prefs.setFontScale(1.3f)
        prefs.set(SwitchSetting.HAPTIC, false)
        prefs.setSmsPinned(listOf("+79001112233"))
        prefs.updateSmsArchived { it + ("+79001112244" to 5L) }
        prefs.updateCallArchived { it + 7L }
        prefs.updateSmsGroups { it + SmsGroup(id = "g1", name = "Дача", members = listOf("+79001112233")) }
        prefs.setPinnedNumbers(listOf("+79001112233"))
        prefs.setSimRules(listOf(SimRule("+7495*", 1)))
        prefs.setSimLabel(0, "Работа")
        prefs.setOwnNumber("+79001112255")
        prefs.setConsentVersion(3)

        prefs.resetAll()

        assertEquals(FontScale.DEFAULT, prefs.fontScale.first(), 0f)
        assertTrue(prefs.flow(SwitchSetting.HAPTIC).first())
        assertEquals(listOf("+79001112233"), prefs.smsPinned.first())
        assertEquals(mapOf("+79001112244" to 5L), prefs.smsArchived.first())
        assertEquals(setOf(7L), prefs.callArchived.first())
        assertEquals(listOf("Дача"), prefs.smsGroups.first().map { it.name })
        assertEquals(listOf("+79001112233"), prefs.pinnedNumbers.first())
        assertEquals(listOf(SimRule("+7495*", 1)), prefs.simRules.first())
        assertEquals("Работа", prefs.simLabels.first()[0])
        assertEquals("+79001112255", prefs.ownNumber.first())
        assertEquals(3, prefs.consentVersion.first())
    }
}
