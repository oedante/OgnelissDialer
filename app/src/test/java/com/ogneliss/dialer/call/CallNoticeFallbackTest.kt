package com.ogneliss.dialer.call

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.CallNoticeGuard.Kind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * ПРОШИВКА ОТВЕРГЛА УВЕДОМЛЕНИЕ СЛУЖБЫ ВЫЗОВА (2.12.3, CallNoticeGuard).
 * Журнал пользователя с DuoQin Qin F25: каждый исходящий ронял приложение.
 * Второго такого падения быть не должно — ни там, ни на другом телефоне.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CallNoticeFallbackTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val shade = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val rejection = RuntimeException("Bad notification for startForeground")
    private val maker = Build.MANUFACTURER
    private val firmware = Build.FINGERPRINT

    @Before
    fun setUp() {
        CallNoticeGuard.forgetInMemory()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        CallForegroundService.stop(app)
        CallNoticeGuard.forgetInMemory()
        ReflectionHelpers.setStaticField(Build::class.java, "MANUFACTURER", maker)
        ReflectionHelpers.setStaticField(Build::class.java, "FINGERPRINT", firmware)
    }

    private fun reject(kind: Kind) {
        CallNoticeGuard.posting(kind)
        CallNoticeGuard.onCrash(app, rejection)
        CallNoticeGuard.forgetInMemory() // как после перезапуска процесса
    }

    private fun titles(n: Notification) = n.actions.orEmpty().map { it.title.toString() }

    @Test
    fun `обычный телефон — передняя служба, как раньше`() {
        assertTrue(CallForegroundService.start(app, "Иван Петров", "+79001234567"))
        assertNotNull(shadowOf(app).nextStartedService)
        assertNull(shade.getNotification(PlainCallNotice.ID_CALL))
    }

    @Test
    fun `после отказа исходящий — обычным уведомлением, без службы`() {
        reject(Kind.ONGOING)
        assertTrue(CallForegroundService.start(app, "Иван Петров", "+79001234567"))
        assertNull("служба не поднимается", shadowOf(app).nextStartedService)
        val n = shade.getNotification(PlainCallNotice.ID_CALL)
        assertEquals("Иван Петров", n.extras.getString(Notification.EXTRA_TITLE))
        // CallStyle без передней службы система не принимает
        assertNull(n.extras.getString(Notification.EXTRA_TEMPLATE))
        assertEquals(
            listOf(R.string.incall_hangup, R.string.incall_speaker, R.string.incall_notif_mic).map(app::getString),
            titles(n)
        )
        CallForegroundService.stop(app)
        assertNull("вызов закончился — уведомления нет", shade.getNotification(PlainCallNotice.ID_CALL))
    }

    @Test
    fun `отказ одному виду не меняет другой`() {
        reject(Kind.ONGOING)
        assertFalse(CallNoticeGuard.plain(app, Kind.INCOMING))
        assertTrue(CallForegroundService.start(app, "Иван Петров", "+79001234567", incoming = true))
        assertNotNull(shadowOf(app).nextStartedService)
        // Ответили: служба снимается, разговор — обычным уведомлением
        CallForegroundService.start(app, "Иван Петров", "+79001234567", connectedAt = 1L)
        assertNotNull("команда остановки службе", shadowOf(app).nextStartedService?.action)
        assertNotNull(shade.getNotification(PlainCallNotice.ID_CALL))
    }

    @Test
    fun `входящий без службы — с кнопками и показом на весь экран`() {
        reject(Kind.INCOMING)
        CallForegroundService.start(app, "Иван Петров", "+79001234567", incoming = true, alert = true)
        val popup = shade.getNotification(PlainCallNotice.ID_POPUP)
        assertNotNull(popup.fullScreenIntent)
        assertEquals(listOf(R.string.incall_decline, R.string.incall_answer).map(app::getString), titles(popup))
        // Экран вызова показался — тихое вместо всплывающего, а не рядом с ним
        CallForegroundService.start(app, "Иван Петров", "+79001234567", incoming = true, alert = false)
        assertNull(shade.getNotification(PlainCallNotice.ID_POPUP))
        assertNull(shade.getNotification(PlainCallNotice.ID_CALL).fullScreenIntent)
    }

    /** «Ответить», которое оборвёт разговор (2.12.4), — экран с выбором, а не ответ из шторки. */
    @Test
    fun `ответ ценой разговора — кнопка открывает экран вызова`() {
        for (plain in listOf(false, true)) {
            fun answer(endsCurrent: Boolean): Pair<android.app.PendingIntent, String> {
                val n = CallNotifications.forCall(
                    app, CallNotice("Борис", "+79001234567", incoming = true, endsCurrent = endsCurrent), null, plain
                )
                val intent = n.extras.getParcelable("android.answerIntent", android.app.PendingIntent::class.java)
                    ?: n.actions.single { it.title.toString() == app.getString(R.string.incall_answer) }.actionIntent
                return intent to n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
            }
            val (usual, usualText) = answer(endsCurrent = false)
            assertTrue(shadowOf(usual).isBroadcast)
            assertFalse(app.getString(R.string.incall_waiting_no_hold) in usualText)
            val (asking, askingText) = answer(endsCurrent = true)
            assertTrue(shadowOf(asking).isActivity)
            assertEquals(InCallActivity::class.java.name, shadowOf(asking).savedIntent.component?.className)
            assertTrue(app.getString(R.string.incall_waiting_no_hold) in askingText)
        }
    }

    @Test
    fun `другое падение отказом не считается`() {
        CallNoticeGuard.posting(Kind.ONGOING)
        CallNoticeGuard.onCrash(app, IllegalStateException("не то"))
        CallNoticeGuard.onCrash(app, NullPointerException())
        CallNoticeGuard.forgetInMemory()
        assertFalse(CallNoticeGuard.plain(app, Kind.ONGOING))
    }

    @Test
    fun `новая прошивка — снова служба`() {
        reject(Kind.ONGOING)
        assertTrue(CallNoticeGuard.plain(app, Kind.ONGOING))
        CallNoticeGuard.forgetInMemory()
        ReflectionHelpers.setStaticField(Build::class.java, "FINGERPRINT", "new/firmware")
        assertFalse(CallNoticeGuard.plain(app, Kind.ONGOING))
    }

    @Test
    fun `на Qin с Android 14 первого падения тоже нет`() {
        assertEquals(setOf(Kind.ONGOING), CallNoticeGuard.known("DuoQin", 34))
        assertEquals(emptySet<Kind>(), CallNoticeGuard.known("DuoQin", 31))
        assertEquals(emptySet<Kind>(), CallNoticeGuard.known("Google", 34))
        assertEquals(emptySet<Kind>(), CallNoticeGuard.known(null, 34))
        ReflectionHelpers.setStaticField(Build::class.java, "MANUFACTURER", "DuoQin")
        CallForegroundService.start(app, "Иван Петров", "+79001234567")
        assertNull(shadowOf(app).nextStartedService)
        assertNotNull(shade.getNotification(PlainCallNotice.ID_CALL))
    }

    @Test
    fun `процесс закончился посреди вызова — при запуске уведомление убирается`() {
        reject(Kind.ONGOING)
        CallForegroundService.start(app, "Иван Петров", "+79001234567")
        PlainCallNotice.clearStale(app)
        assertNull(shade.getNotification(PlainCallNotice.ID_CALL))
    }
}
