package com.ogneliss.dialer.call

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import com.ogneliss.dialer.log.Logger

/**
 * ЭКСТРЕННЫЙ НОМЕР, А TELECOM ВЫЗОВ НЕ ПРИНЯЛ (2.1.0; отдельно и для любого отказа — 2.12.4).
 *
 * Открываем набор самой системы с этим номером. Своё приложение среди вариантов не бывает:
 * по умолчанию набор открываем мы сами, и человек вернулся бы туда, где звонок только что
 * не ушёл. Варианты — по очереди, до первого, который открылся.
 */
internal object SystemEmergencyDialer {

    private const val TAG = "Call"

    /** Экстренный набор прошивки — тот, что открывается с экрана блокировки. */
    private const val ACTION_EMERGENCY_DIAL = "com.android.phone.EmergencyDialer.DIAL"

    /** @return открылся ли набор. */
    fun open(context: Context, number: String): Boolean {
        for (intent in intents(context, number)) {
            val opened = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { Logger.w(TAG, "Системный набор не открылся: ${intent.action}", it) }.isSuccess
            if (opened) {
                Logger.w(TAG, "Экстренный вызов — через системный набор")
                return true
            }
        }
        Logger.w(TAG, "Экстренный вызов: системного набора на телефоне нет")
        return false
    }

    private fun intents(context: Context, number: String): List<Intent> {
        val uri = Uri.fromParts("tel", number, null)
        return (systemDialers(context).map { Intent(Intent.ACTION_DIAL, uri).setPackage(it) } +
            Intent(ACTION_EMERGENCY_DIAL, uri))
    }

    /**
     * Звонилка прошивки. До Android 10 её имени система не сообщает — ищем среди системных
     * приложений, умеющих набор; заодно это запас, когда служба Telecom не отвечает.
     */
    private fun systemDialers(context: Context): List<String> {
        val named = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.getSystemService(TelecomManager::class.java)?.systemDialerPackage }.getOrNull()
        } else null
        val found = runCatching {
            context.packageManager.queryIntentActivities(Intent(Intent.ACTION_DIAL, Uri.parse("tel:")), 0)
                .mapNotNull { it.activityInfo?.applicationInfo }
                .filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
                .map { it.packageName }
        }.getOrDefault(emptyList())
        return (listOfNotNull(named) + found).distinct().filter { it != context.packageName }
    }
}
