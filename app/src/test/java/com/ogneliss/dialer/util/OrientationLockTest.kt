package com.ogneliss.dialer.util

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «НЕ ПОВОРАЧИВАТЬ ЭКРАН» (2.9.16, форум 4PDA).
 *
 * Включено — окно просит вертикаль; выключено — «как в системе», ровно как
 * до 2.9.16 (UNSPECIFIED). Копия переключателя читается синхронно.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrientationLockTest {

    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun `по умолчанию — как в системе`() {
        assertFalse(OrientationLock.isOn(app))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        OrientationLock.apply(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
    }

    @Test
    fun `включено — вертикально, выключено — снова как в системе`() {
        OrientationLock.put(app, true)
        assertTrue(OrientationLock.isOn(app))
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        OrientationLock.apply(activity)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activity.requestedOrientation)
        OrientationLock.apply(activity, on = false)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, activity.requestedOrientation)
        OrientationLock.put(app, false)
    }
}
