package com.ogneliss.dialer.call

import android.telecom.CallAudioState
import androidx.compose.runtime.Immutable

/**
 * ЗВУК РАЗГОВОРА — СВОЯ МОДЕЛЬ (2.10.0, техдолг: переход на CallEndpoint).
 *
 * Было: экран вызова, датчики и журнал читали CallAudioState из устаревшего с Android 14
 * колбэка onCallAudioStateChanged. С Android 14 система сообщает о звуке иначе — конечными
 * точками (CallEndpoint): текущая, список доступных и отдельно «микрофон выключен». Две
 * эпохи сведены в одну модель (CallAudioRouter): экрану всё равно, откуда она собрана.
 *
 * Маршруты — значения CallAudioState.ROUTE_* (класс не устарел, устарели методы
 * InCallService вокруг него): на них уже написаны датчики, правила экрана и журнал.
 */
@Immutable
data class CallAudio(
    /** Куда идёт звук: одно из CallAudioState.ROUTE_*. */
    val route: Int,
    /** Какие маршруты сейчас есть: маска CallAudioState.ROUTE_*. */
    val supportedRouteMask: Int,
    val isMuted: Boolean,
    /**
     * Гарнитуры Bluetooth по отдельности (Android 9+). Пусто, а Bluetooth в маске есть, —
     * меню показывает одну строку «Гарнитура» (2.9.30, Б4).
     */
    val bluetooth: List<AudioOutput> = emptyList(),
    /** Ключ гарнитуры, в которую идёт звук; null — звук не в гарнитуре или не знаем в какой. */
    val activeBluetoothKey: String? = null,
    /** Собрано из конечных точек Android 14 — только для журнала (проверка на телефоне). */
    val viaEndpoints: Boolean = false
) {
    val speakerOn: Boolean get() = route == CallAudioState.ROUTE_SPEAKER

    fun supports(route: Int): Boolean = supportedRouteMask and route != 0
}

/**
 * Гарнитура Bluetooth в меню «куда идёт звук».
 *
 * @param key ключ для выбора: на Android 14+ — идентификатор конечной точки, ниже — адрес
 *   устройства. Только в памяти: в журнал не пишется.
 * @param name имя устройства; null — подписать «Гарнитура».
 */
@Immutable
data class AudioOutput(val key: String, val name: String?)

/**
 * Разбор конечных точек Android 14 без классов Android 14 — чтобы проверять тестами на JVM
 * (CallAudioModelTest). Перевод из CallEndpoint и обратно — в CallAudioRouter.
 */
internal object CallAudioModel {

    /** Конечная точка звука: тип CallEndpoint.TYPE_*, ключ, имя. */
    data class Endpoint(val type: Int, val key: String, val name: String?)

    // Типы CallEndpoint.TYPE_* (API 34). Свои копии: на Android 8–13 константы Android 14
    // подставил бы компилятор, но lint справедливо спрашивает о каждой (InlinedApi).
    // Совпадение с системными — тест.
    const val TYPE_EARPIECE = 1
    const val TYPE_BLUETOOTH = 2
    const val TYPE_WIRED_HEADSET = 3
    const val TYPE_SPEAKER = 4
    const val TYPE_STREAMING = 5

    /** CallAudioState.ROUTE_STREAMING — константа Android 14, своя копия по той же причине. */
    const val ROUTE_STREAMING = 16

    /** Маршрут по типу конечной точки; неизвестный тип — null. */
    fun routeOf(type: Int): Int? = when (type) {
        TYPE_EARPIECE -> CallAudioState.ROUTE_EARPIECE
        TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
        TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
        TYPE_SPEAKER -> CallAudioState.ROUTE_SPEAKER
        TYPE_STREAMING -> ROUTE_STREAMING
        else -> null
    }

    /**
     * Модель по конечным точкам. null — данных не хватает (текущая точка или список ещё
     * не пришли, тип текущей неизвестен): тогда модель собирается по-старому, из
     * CallAudioState — некоторые прошивки 14+ могут присылать только его.
     */
    fun fromEndpoints(current: Endpoint?, available: List<Endpoint>, muted: Boolean): CallAudio? {
        if (current == null || available.isEmpty()) return null
        val route = routeOf(current.type) ?: return null
        // Текущая может прийти раньше нового списка — в маске она есть всегда
        val all = if (available.any { it.key == current.key }) available else available + current
        val mask = all.mapNotNull { routeOf(it.type) }.fold(0) { m, r -> m or r }
        val bluetooth = all.filter { it.type == TYPE_BLUETOOTH }
            .map { AudioOutput(it.key, it.name?.takeIf { n -> n.isNotBlank() }) }
        return CallAudio(
            route = route,
            supportedRouteMask = mask,
            isMuted = muted,
            bluetooth = bluetooth,
            activeBluetoothKey = current.key.takeIf { current.type == TYPE_BLUETOOTH },
            viaEndpoints = true
        )
    }

    /**
     * Какую конечную точку просить для маршрута. «Проводная или трубка»
     * (ROUTE_WIRED_OR_EARPIECE — выключить громкую связь, 2.1.0) — проводные наушники,
     * если вставлены, иначе трубка. null — такой точки нет.
     */
    fun pick(route: Int, available: List<Endpoint>): Endpoint? {
        val types = when (route) {
            CallAudioState.ROUTE_WIRED_OR_EARPIECE -> listOf(TYPE_WIRED_HEADSET, TYPE_EARPIECE)
            CallAudioState.ROUTE_EARPIECE -> listOf(TYPE_EARPIECE)
            CallAudioState.ROUTE_BLUETOOTH -> listOf(TYPE_BLUETOOTH)
            CallAudioState.ROUTE_WIRED_HEADSET -> listOf(TYPE_WIRED_HEADSET)
            CallAudioState.ROUTE_SPEAKER -> listOf(TYPE_SPEAKER)
            ROUTE_STREAMING -> listOf(TYPE_STREAMING)
            else -> emptyList()
        }
        return types.firstNotNullOfOrNull { t -> available.firstOrNull { it.type == t } }
    }
}
