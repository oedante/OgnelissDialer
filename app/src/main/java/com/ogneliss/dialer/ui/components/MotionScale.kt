package com.ogneliss.dialer.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer

/**
 * СКОРОСТЬ АНИМАЦИЙ — НА ВСЁ СРАЗУ (2.12.4, просьба владельца: «без анимаций, быстрый, стандартный,
 * медленный»).
 *
 * Compose сам умеет растягивать время каждой анимации — так в нём работает «Длительность анимации»
 * Android. Здесь к ней умножается наша настройка: вместе с нашими движениями быстрее или медленнее
 * идут и шторки, меню, переключатели Material, у которых своей скорости не задать. Ноль — конечное
 * состояние с первого кадра. Прокрутку и палец это не трогает: они идут за рукой.
 */
class MotionScale(context: Context) : MotionDurationScale {
    private val resolver = context.applicationContext.contentResolver

    override val scaleFactor: Float get() = Motion.speed.scale * system()

    /** Читается каждый кадр: в Android переключили — приложение узнаёт сразу. */
    private fun system(): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ValueAnimator.getDurationScale()
        else Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

    companion object {
        /**
         * Включает OgnelissApp. В тестах экранов выключено: там время ведёт сам тест, и свой
         * перерисовщик шёл бы мимо его часов.
         */
        @Volatile var installed = false
    }
}

/** setContent, в котором действует «Скорость анимаций». Окна и шторки внутри её наследуют. */
@OptIn(ExperimentalComposeUiApi::class)
fun ComponentActivity.setMotionContent(content: @Composable () -> Unit) {
    val recomposer = if (!MotionScale.installed) null
    else window.decorView.createLifecycleAwareWindowRecomposer(MotionScale(this), lifecycle)
    setContent(recomposer, content)
}
