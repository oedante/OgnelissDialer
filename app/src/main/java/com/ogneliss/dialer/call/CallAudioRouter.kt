package com.ogneliss.dialer.call

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.CallEndpointException
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import com.ogneliss.dialer.log.Logger

/**
 * КУДА ИДЁТ ЗВУК РАЗГОВОРА И КАК ЕГО ПЕРЕКЛЮЧИТЬ (2.10.0, техдолг: CallEndpoint на Android 14+).
 *
 * ── Два источника ──────────────────────────────────────────────────────
 * Android 8–13 знает только CallAudioState (onCallAudioStateChanged), переключает —
 * setAudioRoute и requestBluetoothAudio. Android 14 сообщает конечными точками
 * (onCallEndpointChanged, onAvailableCallEndpointsChanged, onMuteStateChanged) и
 * переключает requestCallEndpointChange. Старые методы на 14+ устарели, но система пока
 * вызывает и их.
 *
 * ── Что выбираем ───────────────────────────────────────────────────────
 * На 14+ модель — из конечных точек, как только пришли текущая и список; до того (и на
 * прошивках, которые их не присылают) — из CallAudioState. Переключение так же: есть
 * подходящая конечная точка — просим её, нет — по-старому. Отказ «такой точки нет»
 * (список успел смениться) — тоже по-старому; остальные отказы — в журнал без сообщений
 * (тихий интерфейс: повторное касание повторит).
 *
 * ── Что даёт новый путь ────────────────────────────────────────────────
 * Имя гарнитуры приходит в самой конечной точке — без разрешения BLUETOOTH_CONNECT,
 * которое с Android 12 нужно для BluetoothDevice.getName. На 8–13 имя читается, только
 * если разрешение выдано; нет — строка подписана «Гарнитура» (2.9.30, Б4).
 *
 * Объект живёт, пока живёт сервис (новая привязка — новый объект): конечные точки прошлого
 * вызова не переживут его, даже если система не пришлёт их заново.
 */
internal class CallAudioRouter(private val service: InCallService) {

    private var legacy: CallAudioState? = null

    private val endpoints: Endpoints? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Endpoints() else null

    fun onLegacyState(state: CallAudioState?) {
        legacy = state
        publish()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onEndpointChanged(endpoint: CallEndpoint) {
        endpoints?.current = endpoint
        publish()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onAvailableEndpointsChanged(available: List<CallEndpoint>) {
        endpoints?.available = available.toList()
        publish()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun onMuteStateChanged(muted: Boolean) {
        endpoints?.muted = muted
        publish()
    }

    /** Модель звука: из конечных точек (Android 14+), иначе из CallAudioState. */
    fun audio(): CallAudio? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Старая модель не собирается зря: она читает имена гарнитур у системы
            endpoints?.toAudio(fallbackMuted = legacy?.isMuted == true)?.let { return it }
        }
        return legacy?.let(::fromLegacy)
    }

    private fun publish() = CallManager.updateAudio(audio())

    /** Маршрут CallAudioState.ROUTE_* (в том числе ROUTE_WIRED_OR_EARPIECE). */
    fun selectRoute(route: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            endpoints?.request(route) == true
        ) return
        legacyRoute(route)
    }

    /** Гарнитура по ключу из CallAudio.bluetooth. */
    fun selectBluetooth(key: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            endpoints?.requestByKey(key) == true
        ) return
        val device = legacy?.let(::bluetoothDevices)?.firstOrNull { keyOf(it) == key }
        if (device != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            @Suppress("DEPRECATION") service.requestBluetoothAudio(device)
        } else legacyRoute(CallAudioState.ROUTE_BLUETOOTH)
    }

    /*
     * Устаревший с Android 14 путь — единственный на 8–13 и запасной на 14+, если
     * конечных точек нет. Подавление точечное: убрать вместе с подъёмом minSdk до 34.
     */
    @Suppress("DEPRECATION")
    private fun legacyRoute(route: Int) = service.setAudioRoute(route)

    // ── Android 8–13: CallAudioState ──────────────────────────────────────

    private fun fromLegacy(state: CallAudioState): CallAudio {
        val devices = bluetoothDevices(state)
        val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) state.activeBluetoothDevice else null
        return CallAudio(
            route = state.route,
            supportedRouteMask = state.supportedRouteMask,
            isMuted = state.isMuted,
            bluetooth = devices.map { AudioOutput(keyOf(it), nameOf(service, it)) },
            activeBluetoothKey = active?.let(::keyOf)
        )
    }

    /** Список гарнитур в CallAudioState — с Android 9; ниже пусто (меню — одной строкой). */
    private fun bluetoothDevices(state: CallAudioState): List<BluetoothDevice> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) state.supportedBluetoothDevices.toList() else emptyList()

    /** Адрес — ключ выбора, только в памяти (в журнал не пишется). */
    private fun keyOf(device: BluetoothDevice): String =
        runCatching { device.address }.getOrNull() ?: "bt:${System.identityHashCode(device)}"

    @SuppressLint("MissingPermission") // проверено ниже; отказ системы — runCatching
    private fun nameOf(context: Context, device: BluetoothDevice): String? {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
        if (!allowed) return null
        return runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    // ── Android 14+: CallEndpoint ─────────────────────────────────────────

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private inner class Endpoints {
        var current: CallEndpoint? = null
        var available: List<CallEndpoint> = emptyList()
        var muted: Boolean? = null

        fun toAudio(fallbackMuted: Boolean): CallAudio? = CallAudioModel.fromEndpoints(
            current?.let(::plain), available.map(::plain), muted ?: fallbackMuted
        )

        fun request(route: Int): Boolean {
            val chosen = CallAudioModel.pick(route, available.map(::plain)) ?: return false
            val endpoint = available.firstOrNull { endpointKey(it) == chosen.key } ?: return false
            change(endpoint) { legacyRoute(route) }
            return true
        }

        fun requestByKey(key: String): Boolean {
            val endpoint = available.firstOrNull { endpointKey(it) == key } ?: return false
            change(endpoint) { legacyRoute(CallAudioState.ROUTE_BLUETOOTH) }
            return true
        }

        private fun change(endpoint: CallEndpoint, fallback: () -> Unit) {
            service.requestCallEndpointChange(
                endpoint, service.mainExecutor,
                object : OutcomeReceiver<Void?, CallEndpointException> {
                    override fun onResult(result: Void?) = Unit

                    override fun onError(error: CallEndpointException) {
                        Logger.w(TAG, "Звук не переключился через CallEndpoint: код ${error.code}")
                        if (error.code == CallEndpointException.ERROR_ENDPOINT_DOES_NOT_EXIST) fallback()
                    }
                }
            )
        }

        private fun endpointKey(endpoint: CallEndpoint): String = endpoint.identifier.toString()

        private fun plain(endpoint: CallEndpoint) = CallAudioModel.Endpoint(
            type = endpoint.endpointType,
            key = endpointKey(endpoint),
            name = endpoint.endpointName.toString()
        )
    }

    private companion object {
        const val TAG = "Audio"
    }
}
