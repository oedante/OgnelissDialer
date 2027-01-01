package com.ogneliss.dialer

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper

/**
 * ПРИЛОЖЕНИЕ ДЛЯ ТЕСТОВ: WORKMANAGER БЕЗ ФОНОВЫХ ПОТОКОВ (2.12.4).
 *
 * Было: OgnelissApp.onCreate ставит задачи настоящему WorkManager, и тот в своём потоке
 * подписывается на заряд батареи. Если тест успевал кончиться раньше, подписка падала уже
 * без среды Robolectric (NullPointerException в registerReceiver), а kotlinx-coroutines-test
 * отдавал это исключение ближайшему следующему тесту: «uncaught exceptions before the test
 * started». Падал случайный тест, примерно в каждом втором полном прогоне.
 *
 * Стало: WorkManager из work-testing — условия задач он не отслеживает, работает в потоке
 * вызова и свой у каждого теста. Robolectric берёт этот класс сам: «Test» + имя приложения.
 */
class TestOgnelissApp : OgnelissApp() {
    override fun onCreate() {
        // Фабрика — при создании задачи: Hilt внедрит её только в super.onCreate()
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context, workerClassName: String, workerParameters: WorkerParameters
            ): ListenableWorker? = workerFactory.createWorker(appContext, workerClassName, workerParameters)
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            this, Configuration.Builder().setWorkerFactory(factory).build()
        )
        super.onCreate()
        // Время ведёт тест: свой перерисовщик брал бы кадры мимо его часов, и бегущие точки вызова
        // крутились бы без конца. Кому нужна скорость — включает сам (MotionSpeedTest)
        com.ogneliss.dialer.ui.components.MotionScale.installed = false
    }
}
