package com.ogneliss.dialer.call

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.ui.components.findActivity

/**
 * ЧТО НЕ ПОКАЗЫВАТЬ НА ЗАПЕРТОМ ТЕЛЕФОНЕ (2.12.4).
 *
 * Экран вызова открывается поверх блокировки, и вместе с ним чужому глазу открывались
 * личная заметка о человеке (подписью, а у незнакомого — заголовком), поле её правки
 * и цифры добавочного после «;», где бывает код конференции. До разблокировки их нет.
 * Имя, номер, отметка «спам», ответ, отбой и кнопки разговора — как были.
 *
 * Заперт — значит нужен PIN, рисунок, пароль или отпечаток. Блокировка простым сдвигом
 * не защищает ничего, и заметку там не прячем.
 */
internal object CallPrivacy {

    private const val TAG = "CallPrivacy"

    fun locked(context: Context): Boolean = manager(context)?.let {
        it.isDeviceLocked || (it.isKeyguardLocked && it.isKeyguardSecure)
    } == true

    /** Есть ли на телефоне защита: экран погас — считаем запертым, не дожидаясь системы. */
    fun secure(context: Context): Boolean = manager(context)?.isKeyguardSecure == true

    /** Попросить отпереть телефон; [then] — только когда отперли. */
    fun unlockThen(context: Context, then: () -> Unit) {
        val activity = context.findActivity() ?: return
        manager(context)?.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = then()
            override fun onDismissError() = Logger.w(TAG, "Разблокировка не запрошена")
        })
    }

    private fun manager(context: Context) = context.getSystemService(KeyguardManager::class.java)
}

/** Заперт ли телефон сейчас: меняется с разблокировкой, гашением экрана и возвратом на экран вызова. */
@Composable
internal fun rememberCallLocked(): Boolean {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(CallPrivacy.locked(context)) }
    // Ключ — Unit: экран вызова живёт в одном окне, context за его жизнь не меняется
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                // Экран погас — прячем сразу: при включении первый кадр уже без заметки
                locked = if (intent.action == Intent.ACTION_SCREEN_OFF) CallPrivacy.secure(context)
                else CallPrivacy.locked(context)
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LifecycleResumeEffect(Unit) {
        locked = CallPrivacy.locked(context)
        onPauseOrDispose { }
    }
    return locked
}
