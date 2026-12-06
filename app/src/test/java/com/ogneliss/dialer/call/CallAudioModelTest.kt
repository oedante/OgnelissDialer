package com.ogneliss.dialer.call

import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import com.ogneliss.dialer.call.CallAudioModel.Endpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Звук разговора по конечным точкам Android 14 (2.10.0): разбор в CallAudioModel. */
class CallAudioModelTest {

    private val earpiece = Endpoint(CallAudioModel.TYPE_EARPIECE, "e", "Телефон")
    private val speaker = Endpoint(CallAudioModel.TYPE_SPEAKER, "s", "Динамик")
    private val wired = Endpoint(CallAudioModel.TYPE_WIRED_HEADSET, "w", "Наушники")
    private val car = Endpoint(CallAudioModel.TYPE_BLUETOOTH, "car", "Автомобиль")
    private val buds = Endpoint(CallAudioModel.TYPE_BLUETOOTH, "buds", " ")

    @Test
    fun `свои типы совпадают с системными`() {
        assertEquals(CallEndpoint.TYPE_EARPIECE, CallAudioModel.TYPE_EARPIECE)
        assertEquals(CallEndpoint.TYPE_BLUETOOTH, CallAudioModel.TYPE_BLUETOOTH)
        assertEquals(CallEndpoint.TYPE_WIRED_HEADSET, CallAudioModel.TYPE_WIRED_HEADSET)
        assertEquals(CallEndpoint.TYPE_SPEAKER, CallAudioModel.TYPE_SPEAKER)
        assertEquals(CallEndpoint.TYPE_STREAMING, CallAudioModel.TYPE_STREAMING)
        assertEquals(CallAudioState.ROUTE_STREAMING, CallAudioModel.ROUTE_STREAMING)
    }

    @Test
    fun `маршрут по типу конечной точки`() {
        assertEquals(CallAudioState.ROUTE_EARPIECE, CallAudioModel.routeOf(CallAudioModel.TYPE_EARPIECE))
        assertEquals(CallAudioState.ROUTE_BLUETOOTH, CallAudioModel.routeOf(CallAudioModel.TYPE_BLUETOOTH))
        assertEquals(CallAudioState.ROUTE_WIRED_HEADSET, CallAudioModel.routeOf(CallAudioModel.TYPE_WIRED_HEADSET))
        assertEquals(CallAudioState.ROUTE_SPEAKER, CallAudioModel.routeOf(CallAudioModel.TYPE_SPEAKER))
        assertEquals(CallAudioState.ROUTE_STREAMING, CallAudioModel.routeOf(CallAudioModel.TYPE_STREAMING))
        assertNull(CallAudioModel.routeOf(CallEndpoint.TYPE_UNKNOWN))
    }

    @Test
    fun `звук в гарнитуре - маршрут, маска и гарнитуры по именам`() {
        val audio = CallAudioModel.fromEndpoints(car, listOf(earpiece, speaker, car, buds), muted = true)!!
        assertEquals(CallAudioState.ROUTE_BLUETOOTH, audio.route)
        assertEquals(
            CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER or CallAudioState.ROUTE_BLUETOOTH,
            audio.supportedRouteMask
        )
        assertTrue(audio.isMuted)
        // Пустое имя — null: меню подпишет «Гарнитура»
        assertEquals(listOf(AudioOutput("car", "Автомобиль"), AudioOutput("buds", null)), audio.bluetooth)
        assertEquals("car", audio.activeBluetoothKey)
        assertTrue(audio.viaEndpoints)
    }

    @Test
    fun `звук не в гарнитуре - активной гарнитуры нет`() {
        val audio = CallAudioModel.fromEndpoints(speaker, listOf(earpiece, speaker, car), muted = false)!!
        assertTrue(audio.speakerOn)
        assertNull(audio.activeBluetoothKey)
        assertFalse(audio.isMuted)
    }

    @Test
    fun `текущая точка раньше нового списка - в маске она есть`() {
        val audio = CallAudioModel.fromEndpoints(wired, listOf(earpiece, speaker), muted = false)!!
        assertTrue(audio.supports(CallAudioState.ROUTE_WIRED_HEADSET))
        assertEquals(CallAudioState.ROUTE_WIRED_HEADSET, audio.route)
    }

    @Test
    fun `неизвестные точки в маску не попадают`() {
        val odd = Endpoint(CallEndpoint.TYPE_UNKNOWN, "x", "Что-то")
        val audio = CallAudioModel.fromEndpoints(earpiece, listOf(earpiece, speaker, odd), muted = false)!!
        assertEquals(CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER, audio.supportedRouteMask)
    }

    @Test
    fun `данных не хватает - модели нет и берётся старый источник`() {
        assertNull(CallAudioModel.fromEndpoints(null, listOf(earpiece, speaker), muted = false))
        assertNull(CallAudioModel.fromEndpoints(earpiece, emptyList(), muted = false))
        val odd = Endpoint(CallEndpoint.TYPE_UNKNOWN, "x", null)
        assertNull(CallAudioModel.fromEndpoints(odd, listOf(earpiece, odd), muted = false))
    }

    @Test
    fun `выключить громкую связь - в проводные наушники, если вставлены`() {
        val route = CallAudioState.ROUTE_WIRED_OR_EARPIECE
        assertEquals(wired, CallAudioModel.pick(route, listOf(earpiece, speaker, wired)))
        assertEquals(earpiece, CallAudioModel.pick(route, listOf(speaker, earpiece)))
    }

    @Test
    fun `точка по маршруту`() {
        val all = listOf(earpiece, speaker, wired, car, buds)
        assertEquals(speaker, CallAudioModel.pick(CallAudioState.ROUTE_SPEAKER, all))
        assertEquals(earpiece, CallAudioModel.pick(CallAudioState.ROUTE_EARPIECE, all))
        assertEquals(wired, CallAudioModel.pick(CallAudioState.ROUTE_WIRED_HEADSET, all))
        // Гарнитура без выбора по имени — первая в списке
        assertEquals(car, CallAudioModel.pick(CallAudioState.ROUTE_BLUETOOTH, all))
    }

    @Test
    fun `такой точки нет - просим по-старому`() {
        assertNull(CallAudioModel.pick(CallAudioState.ROUTE_BLUETOOTH, listOf(earpiece, speaker)))
        assertNull(CallAudioModel.pick(CallAudioState.ROUTE_WIRED_HEADSET, listOf(earpiece, speaker)))
        assertNull(CallAudioModel.pick(0, listOf(earpiece, speaker)))
    }
}
