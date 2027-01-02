package com.ogneliss.dialer.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * МОЖНО ЛИ СЕЙЧАС ЗВОНИТЬ И ПИСАТЬ SMS (2.1.0).
 *
 * Автор, 07.11.2026: «если позвонить нельзя, кнопки звонка и отправки SMS
 * должны быть серыми». Было: зелёная трубка и синяя SMS горели и без
 * SIM-карты, и в режиме полёта — нажатие заканчивалось системной ошибкой.
 *
 * Нельзя, когда:
 *  • устройство без голосовой связи (планшет с данными) — звонки;
 *  • нет разрешения на звонки — звонки;
 *  • режим полёта — звонки и SMS;
 *  • ни одной активной SIM — звонки и SMS. Карты считаем сами, по всем
 *    активным подпискам системы (SubscriptionManager), а не по списку
 *    диалера: в том только голосовые карты (SIM лишь для SMS и интернета
 *    гасила бы SMS зря), он приходит не сразу (при запуске кнопки мигали
 *    серым) и держит кэш прошлого запуска (вынутая карта оставляла зелёный).
 *    Без разрешения «Телефон» число карт неизвестно — тогда не гасим.
 *
 * ⚠️ Серый — только вид, касание остаётся: экстренный номер набирается
 * и без SIM, и в режиме полёта (система выключит его сама), а при
 * звонках по Wi-Fi режим полёта звонкам не мешает. Запрещать касание
 * значило бы однажды не дать вызвать скорую.
 */
@Immutable
data class CallAvailability(
    val canCall: Boolean = true,
    val canSms: Boolean = true,
    /**
     * Слот единственной активной SIM (2.11.13); две карты, нет карт или нет
     * разрешения — null. Нужен цвету звонка: при одной карте звонок уйдёт с неё.
     */
    val singleSimSlot: Int? = null
) {
    /**
     * Цвет звонка: зелёный, а когда звонить нельзя — серый.
     *
     * ОДНА КАРТА — ЕЁ ЦВЕТОМ (2.11.13, переписка владельца с пользователем: «на свайп
     * это тоже должно влиять… и по долгому нажатию, и в карточке»). С 2.11.10 своим
     * цветом были только кнопки с явной картой. При одной SIM звонок с любой
     * зелёной кнопки уходит с неё — зелёный (CallGreen) меняется на её цвет, если
     * он выбран (SimColors.fill). Две карты — зелёный, как было: карта не известна.
     */
    @Composable
    fun callTint(green: Color): Color = when {
        !canCall -> MaterialTheme.colorScheme.outline
        green == com.ogneliss.dialer.ui.theme.CallGreen ->
            singleSimSlot?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
                // Зелёный — свой у темы (2.12.4, «Малахит»)
                ?: com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.call
        else -> green
    }

    /**
     * Трубка значком, без заливки (2.12.4): тот же цвет, что у [callTint], но в тёмном
     * «Малахите» светлее — зелёный под белое слово на тёмной строке едва виден.
     */
    @Composable
    fun callIconTint(): Color = when {
        !canCall -> MaterialTheme.colorScheme.outline
        else -> singleSimSlot?.let { com.ogneliss.dialer.ui.theme.SimColors.fill(it) }
            ?: com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.callIcon
    }

    /** Цвет SMS: свой, а когда писать нельзя — серый. */
    @Composable
    fun smsTint(color: Color): Color = if (canSms) color else MaterialTheme.colorScheme.outline
}

val LocalCallAvailability = staticCompositionLocalOf { CallAvailability() }

/** Следит за режимом полёта и картами; пересчёт — при каждом изменении. */
@Composable
fun rememberCallAvailability(): CallAvailability {
    val context = LocalContext.current
    var airplane by remember { mutableStateOf(isAirplane(context)) }
    // null — неизвестно (нет разрешения или система не ответила): не гасим
    var simCount by remember { mutableStateOf(activeSimCount(context)) }
    var singleSlot by remember { mutableStateOf(singleSimSlot(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                airplane = isAirplane(c)
                simCount = activeSimCount(c)
                singleSlot = singleSimSlot(c)
            }
        }
        // Карту вставили, вынули, выключили в настройках — пересчитать
        val sm = context.getSystemService(SubscriptionManager::class.java)
        val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
            override fun onSubscriptionsChanged() {
                simCount = activeSimCount(context)
                singleSlot = singleSimSlot(context)
            }
        }
        runCatching {
            // С Android 11 — с исполнителем: вариант без него устарел
            // (предупреждение сборки 2.1.0). Главный поток — как и раньше:
            // слушатель меняет состояние экрана
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                sm?.addOnSubscriptionsChangedListener(ContextCompat.getMainExecutor(context), listener)
            } else {
                @Suppress("DEPRECATION")
                sm?.addOnSubscriptionsChangedListener(listener)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context, receiver, IntentFilter(Intent.ACTION_AIRPLANE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { sm?.removeOnSubscriptionsChangedListener(listener) }
        }
    }
    val voice = remember(context) { isVoiceDevice(context) }
    val callPermission = PermissionGuard.canCall(context)
    val noSim = simCount == 0
    return remember(airplane, voice, callPermission, noSim, singleSlot) {
        CallAvailability(
            canCall = voice && callPermission && !airplane && !noSim,
            canSms = !airplane && !noSim,
            singleSimSlot = singleSlot
        )
    }
}

/** Слот карты, если активна ровно одна (2.11.13, CallAvailability.singleSimSlot). */
@android.annotation.SuppressLint("MissingPermission")
private fun singleSimSlot(context: Context): Int? {
    if (!PermissionGuard.canReadPhoneState(context)) return null
    return runCatching {
        context.getSystemService(SubscriptionManager::class.java)
            ?.activeSubscriptionInfoList?.singleOrNull()?.simSlotIndex?.takeIf { it >= 0 }
    }.getOrNull()
}

@android.annotation.SuppressLint("MissingPermission")
private fun activeSimCount(context: Context): Int? {
    if (!PermissionGuard.canReadPhoneState(context)) return null
    return runCatching {
        context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoCount
    }.getOrNull()
}

/**
 * Умеет ли устройство голосовые звонки (не планшет с одними данными).
 * С Android 15 — isDeviceVoiceCapable: прежний isVoiceCapable устарел
 * (предупреждение сборки 2.1.0, 08.11.2026). Не ответила система — считаем,
 * что умеет: лучше зелёная кнопка лишний раз, чем серая на телефоне.
 */
private fun isVoiceDevice(context: Context): Boolean {
    val tm = context.getSystemService(TelephonyManager::class.java) ?: return true
    return runCatching {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            tm.isDeviceVoiceCapable
        } else {
            @Suppress("DEPRECATION")
            tm.isVoiceCapable
        }
    }.getOrDefault(true)
}

private fun isAirplane(context: Context): Boolean =
    runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    }.getOrDefault(false)
