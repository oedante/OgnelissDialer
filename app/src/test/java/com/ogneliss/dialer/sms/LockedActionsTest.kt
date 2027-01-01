package com.ogneliss.dialer.sms

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** «Ответ и удаление без разблокировки» в уведомлении SMS (2.12.4, ревью 11). */
@RunWith(RobolectricTestRunner::class)
class LockedActionsTest {

    private val app = ApplicationProvider.getApplicationContext<Context>()

    private fun actions(): List<NotificationCompat.Action> {
        shadowOf(app as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        MessageNotifications.showForAddress(
            app, "+79001112233", MessageNotifications.Incoming("Привет", 1_000, subId = null, key = null)
        )
        val shown: Notification = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.last()
        return (0 until NotificationCompat.getActionCount(shown)).map { NotificationCompat.getAction(shown, it)!! }
    }

    private fun title(id: Int) = app.getString(id)

    @Test
    @Config(sdk = [35])
    fun `включено — без разблокировки, выключено — ответ и удаление её просят`() {
        assertTrue(actions().none { it.isAuthenticationRequired })
        SmsSettings.put(app, SmsSettings.KEY_LOCKED_ACTIONS, false)
        assertEquals(
            setOf(title(com.ogneliss.dialer.R.string.sms_reply), title(com.ogneliss.dialer.R.string.sms_delete)),
            actions().filter { it.isAuthenticationRequired }.map { it.title.toString() }.toSet()
        )
    }

    @Test
    @Config(sdk = [30])
    fun `до Android 12 система разблокировку не просит — удалить нельзя, ответ открывает переписку`() {
        SmsSettings.put(app, SmsSettings.KEY_LOCKED_ACTIONS, false)
        val shown = actions()
        assertTrue(shown.none { it.title == title(com.ogneliss.dialer.R.string.sms_delete) })
        assertNull(shown.first { it.title == title(com.ogneliss.dialer.R.string.sms_reply) }.remoteInputs)
    }
}
