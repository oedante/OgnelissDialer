package com.ogneliss.dialer.call

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.os.Build
import android.telecom.CallAudioState

/**
 * ГАРНИТУРЫ BLUETOOTH ДЛЯ КНОПКИ «КУДА ИДЁТ ЗВУК» (2.9.30, этап 7, обзор окон Б4).
 *
 * Список гарнитур и активная — в CallAudioState с Android 9 (API 28); ниже — пусто, и меню
 * показывает одну строку «Гарнитура» с маршрутом ROUTE_BLUETOOTH, как раньше.
 *
 * Имя устройства с Android 12 читается только при разрешении BLUETOOTH_CONNECT (оно объявлено,
 * но человек мог не выдать). Нет разрешения или система отказала — имени нет, строка подписана
 * «Гарнитура». Без сообщений: это не ошибка (тихий интерфейс).
 */
internal object CallAudioRoutes {

    fun bluetoothDevices(state: CallAudioState?): List<BluetoothDevice> =
        if (state != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            state.supportedBluetoothDevices.toList()
        } else emptyList()

    fun activeBluetooth(state: CallAudioState?): BluetoothDevice? =
        if (state != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) state.activeBluetoothDevice else null

    @SuppressLint("MissingPermission") // проверено ниже; отказ системы — runCatching
    fun name(context: Context, device: BluetoothDevice): String? {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!allowed) return null
        return runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
