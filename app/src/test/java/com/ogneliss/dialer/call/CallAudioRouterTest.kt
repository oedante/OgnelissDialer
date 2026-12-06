package com.ogneliss.dialer.call

import android.os.ParcelUuid
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Выбор источника звука (2.10.0): на Android 14+ — конечные точки, пока их нет — старый
 * CallAudioState; на 8–13 — только он. Разбор в CallAudioRouter.
 */
@RunWith(RobolectricTestRunner::class)
class CallAudioRouterTest {

    class TestInCall : InCallService()

    private fun router() = CallAudioRouter(Robolectric.buildService(TestInCall::class.java).get())

    private val legacySpeaker = CallAudioState(
        true, CallAudioState.ROUTE_SPEAKER, CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER
    )

    private fun endpoint(type: Int, name: String) =
        CallEndpoint(name, type, ParcelUuid(UUID.nameUUIDFromBytes(name.toByteArray())))

    @Test
    @Config(sdk = [33])
    fun `Android 13 - звук из CallAudioState`() {
        val r = router()
        assertNull(r.audio())
        r.onLegacyState(legacySpeaker)
        val audio = r.audio()!!
        assertTrue(audio.speakerOn)
        assertTrue(audio.isMuted)
        assertFalse(audio.viaEndpoints)
    }

    @Test
    @Config(sdk = [34])
    fun `Android 14 - пока конечных точек нет, звук из CallAudioState`() {
        val r = router()
        r.onLegacyState(legacySpeaker)
        // Текущая пришла, списка ещё нет — данных не хватает
        r.onEndpointChanged(endpoint(CallEndpoint.TYPE_EARPIECE, "Телефон"))
        val audio = r.audio()!!
        assertTrue(audio.speakerOn)
        assertFalse(audio.viaEndpoints)
    }

    @Test
    @Config(sdk = [34])
    fun `Android 14 - звук из конечных точек, гарнитура по имени`() {
        val r = router()
        r.onLegacyState(legacySpeaker)
        val phone = endpoint(CallEndpoint.TYPE_EARPIECE, "Телефон")
        val car = endpoint(CallEndpoint.TYPE_BLUETOOTH, "Автомобиль")
        r.onAvailableEndpointsChanged(listOf(phone, endpoint(CallEndpoint.TYPE_SPEAKER, "Динамик"), car))
        r.onEndpointChanged(car)
        val audio = r.audio()!!
        assertTrue(audio.viaEndpoints)
        assertEquals(CallAudioState.ROUTE_BLUETOOTH, audio.route)
        assertEquals("Автомобиль", audio.bluetooth.single().name)
        assertEquals(car.identifier.toString(), audio.activeBluetoothKey)
        // Микрофон: отдельного сообщения ещё не было — как в CallAudioState
        assertTrue(audio.isMuted)
        r.onMuteStateChanged(false)
        assertFalse(r.audio()!!.isMuted)
    }

    @Test
    @Config(sdk = [34])
    fun `Android 14 - модель уходит в CallManager`() {
        val r = router()
        try {
            r.onAvailableEndpointsChanged(listOf(endpoint(CallEndpoint.TYPE_EARPIECE, "Телефон")))
            r.onEndpointChanged(endpoint(CallEndpoint.TYPE_EARPIECE, "Телефон"))
            val audio = CallManager.audioState.value!!
            assertEquals(CallAudioState.ROUTE_EARPIECE, audio.route)
            assertTrue(audio.viaEndpoints)
        } finally {
            CallManager.updateAudio(null)
        }
    }
}
