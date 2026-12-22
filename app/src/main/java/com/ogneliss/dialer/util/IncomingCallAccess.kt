package com.ogneliss.dialer.util

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.ogneliss.dialer.R
import com.ogneliss.dialer.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ЭКРАН ВХОДЯЩЕГО НА ПРОШИВКАХ ПРОИЗВОДИТЕЛЕЙ (1.8.1).
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * Чистый Android разрешает диалеру по умолчанию открыть экран вызова
 * из фона: InCallService, к которому подключилась система, — исключение
 * из запрета на запуск окон в фоне. Но поверх этого у производителей свои
 * запреты, и по умолчанию они выключены для всех сторонних приложений:
 *
 * • Xiaomi, Redmi, POCO (MIUI, HyperOS) — «Другие разрешения»:
 *   «Экран блокировки» (показ поверх блокировки) и «Всплывающие окна,
 *   когда приложение работает в фоне». Состояние читается — это коды
 *   AppOps прошивки 10020 и 10021, ими же проверяет экран звонка Telegram.
 * • vivo, iQOO (Funtouch OS, OriginOS) — «Всплывающие окна в фоне»
 *   и «Показ на экране блокировки» в разрешениях приложения.
 *   Состояние наружу не отдаётся.
 * • OPPO, realme, OnePlus (ColorOS, realme UI, OxygenOS 12+) — «Плавающие
 *   окна» / «Поверх других приложений»: без него окно из фона не всегда
 *   поднимается. Читается стандартно (Settings.canDrawOverlays).
 * • Android 14+ у всех — «Полноэкранные уведомления»
 *   (USE_FULL_SCREEN_INTENT). Google Play оставляет его приложениям для
 *   звонков и будильников, но пользователь может отозвать; без него
 *   входящий на заблокированном экране — только плашка на 60 секунд
 *   (source.android.com/docs/core/permissions/fsi-limits). Читается:
 *   NotificationManager.canUseFullScreenIntent.
 *
 * Huawei, Honor, Tecno, Infinix — запуск из фона в их «Запуске
 * приложений» / «Автозапуске» (AutoStart), отдельного разрешения нет.
 * Samsung, Motorola, Lenovo, Pixel — без своих запретов.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЧТО ДЕЛАЕМ
 * ══════════════════════════════════════════════════════════════════════════
 * [open] ведёт на нужный экран прошивки, а нет его — в свойства
 * приложения. [state] говорит, что известно: выдано, не выдано или
 * проверить нельзя — тогда шаг остаётся подсказкой, а не галочкой
 * (как автозапуск: галочка, которая ничего не проверяет, обманывает).
 *
 * Экран вызова не показался (IncomingScreen, 1,5 с) — [reportBlocked]:
 * в приложении появляется полоса «Телефон не дал показать экран вызова»
 * с кнопкой сюда же. Так подсказку видит тот, у кого действительно
 * не работает, а не каждый.
 */
object IncomingCallAccess {

    private const val TAG = "IncomingAccess"

    /** Что известно о разрешениях для экрана входящего. */
    enum class State {
        /** Всё, что можно проверить, выдано, и проверять больше нечего. */
        GRANTED,

        /** Проверяемое разрешение не выдано. */
        MISSING,

        /** Прошивка не отдаёт состояние — только подсказка. */
        UNKNOWN,

        /** На этом телефоне своих запретов нет — пункт не нужен. */
        NOT_NEEDED
    }

    private enum class Shell { MIUI, VIVO, COLOR_OS, OTHER }

    private val shell: Shell by lazy {
        val maker = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
        when {
            listOf("xiaomi", "redmi", "poco").any { it in maker } -> Shell.MIUI
            listOf("vivo", "iqoo").any { it in maker } -> Shell.VIVO
            listOf("oppo", "realme", "oneplus").any { it in maker } -> Shell.COLOR_OS
            else -> Shell.OTHER
        }
    }

    /**
     * Оболочка со своими запретами на окна из фона и всплытие (MIUI/HyperOS,
     * vivo, ColorOS). 2.1.0: плашку входящего там не показывали вовсе.
     * 2.2.2: там она выключена по умолчанию (Prefs.incomingBanner), но
     * включённая человеком — показывается: настройка больше не «включена,
     * но не работает» (форум, realme XT).
     */
    val restrictiveShell: Boolean get() = shell != Shell.OTHER

    /**
     * Android Go: «Поверх других приложений» там не выдаётся вовсе (2.1.0).
     * Было: шаг и строка ColorOS просили его и на Go — человек попадал
     * на экран, где переключателя нет.
     */
    private fun lowRam(context: Context): Boolean =
        context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true

    // Коды AppOps MIUI/HyperOS — не из SDK, из прошивки
    private const val MIUI_OP_SHOW_WHEN_LOCKED = 10020
    private const val MIUI_OP_BACKGROUND_START_ACTIVITY = 10021

    fun state(context: Context): State {
        if (!fullScreenAllowed(context)) return State.MISSING
        return when (shell) {
            Shell.MIUI -> when (miuiAllowed(context)) {
                true -> State.GRANTED
                false -> State.MISSING
                null -> State.UNKNOWN
            }
            Shell.COLOR_OS -> when {
                lowRam(context) -> State.NOT_NEEDED
                AppPermissions.canDrawOverlays(context) -> State.GRANTED
                else -> State.MISSING
            }
            Shell.VIVO -> State.UNKNOWN
            Shell.OTHER -> State.NOT_NEEDED
        }
    }

    /** Полноэкранные уведомления (Android 14+); раньше — всегда можно. */
    fun fullScreenAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return context.getSystemService(NotificationManager::class.java)
            ?.canUseFullScreenIntent() ?: true
    }

    /**
     * MIUI/HyperOS: оба разрешения прошивки. null — проверить не вышло
     * (метод скрыт или прошивка другая): не выдумываем ответ.
     */
    private fun miuiAllowed(context: Context): Boolean? = runCatching {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching null
        val check = AppOpsManager::class.java.getMethod(
            "checkOpNoThrow",
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java
        )
        listOf(MIUI_OP_SHOW_WHEN_LOCKED, MIUI_OP_BACKGROUND_START_ACTIVITY).all { op ->
            check.invoke(ops, op, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        }
    }.getOrNull()

    /**
     * Экран вызова почти наверняка не покажется (2.1.0): MIUI/HyperOS,
     * и запрет подтверждён. Тогда уведомление с кнопками — сразу, а не через
     * 1,5 с ожидания окна (IncomingScreen).
     */
    fun likelyBlocked(context: Context): Boolean =
        shell == Shell.MIUI && state(context) == State.MISSING

    /**
     * ЧТО ВКЛЮЧИТЬ — ДЛЯ ПОЛОСЫ «ТЕЛЕФОН НЕ ДАЛ ПОКАЗАТЬ ЭКРАН ВЫЗОВА» (2.11.12).
     *
     * Форум, пользователь с 4PDA, Honor 20: полоса появляется после каждого входящего,
     * кнопка «Разрешить» вела в свойства приложения, а там «Предоставлены все
     * разрешения» — человек не понимал, что ещё разрешать. Запрет же — у прошивки:
     * на Huawei и Honor в «Запуске приложений». Теперь полоса говорит, что разрешения
     * приложения ни при чём и какой переключатель нужен, а кнопка ведёт на тот экран.
     * Порядок — как у [open]: что открывается первым, то и называем.
     */
    enum class Fix { FULL_SCREEN, MIUI, VIVO, OVERLAY, APP_LAUNCH, AUTOSTART, APP_SETTINGS }

    fun fix(context: Context): Fix = when {
        !fullScreenAllowed(context) -> Fix.FULL_SCREEN
        shell == Shell.MIUI -> Fix.MIUI
        shell == Shell.VIVO -> Fix.VIVO
        shell == Shell.COLOR_OS && !lowRam(context) && !AppPermissions.canDrawOverlays(context) -> Fix.OVERLAY
        AutoStart.huaweiFamily -> Fix.APP_LAUNCH
        AutoStart.isSupported() -> Fix.AUTOSTART
        else -> Fix.APP_SETTINGS
    }

    /**
     * Вторая строка полосы: что включить. Не полноэкранные уведомления (это разрешение
     * Android) — сначала «разрешения приложения тут ни при чём». Текст собирается здесь,
     * а не в Compose: подстановка имени приложения в stringResource — лишние
     * неустойчивые аргументы (проверка стабильности Compose).
     */
    fun fixText(context: Context): String {
        val app = context.getString(R.string.app_label)
        val fix = fix(context)
        val step = when (fix) {
            Fix.FULL_SCREEN -> context.getString(R.string.incoming_blocked_fix_full_screen)
            Fix.MIUI -> context.getString(R.string.incoming_blocked_fix_miui)
            Fix.VIVO -> context.getString(R.string.incoming_blocked_fix_vivo)
            Fix.OVERLAY -> context.getString(R.string.incoming_blocked_fix_overlay)
            Fix.APP_LAUNCH -> context.getString(R.string.incoming_blocked_fix_app_launch, app)
            Fix.AUTOSTART -> context.getString(R.string.incoming_blocked_fix_autostart, app)
            Fix.APP_SETTINGS -> context.getString(R.string.incoming_blocked_fix_app_settings, app)
        }
        return if (fix == Fix.FULL_SCREEN) step
        else context.getString(R.string.incoming_blocked_not_permissions) + " " + step
    }

    /** Шаг мастера «Экран входящего вызова»: что разрешить. */
    enum class Step { MIUI, OVERLAY }

    /*
     * ШАГ МАСТЕРА — ТОЛЬКО ГДЕ ЗАПРЕТ ИЗВЕСТЕН ЗАРАНЕЕ (2.1.0).
     *
     * Было: шаг показывался на всех прошивках со своими запретами и при
     * отозванных полноэкранных уведомлениях — подсказкой даже там, где
     * проверить ничего нельзя (vivo). Правило автора: человек видит только
     * критичное и только когда оно точно случилось или точно случится.
     * Стало: шаг до первого звонка — на MIUI/HyperOS, когда коды AppOps
     * прямо говорят «запрещено», и на ColorOS, когда «Поверх других
     * приложений» и правда не выдано (не на Android Go). vivo и отозванные
     * полноэкранные уведомления — только после звонка, у которого экран
     * вызова действительно не показался (полоса в приложении).
     */
    fun stepBeforeCalls(context: Context): Step? = when (shell) {
        Shell.MIUI -> if (miuiAllowed(context) == false) Step.MIUI else null
        Shell.COLOR_OS ->
            if (!lowRam(context) && !AppPermissions.canDrawOverlays(context)) Step.OVERLAY else null
        else -> null
    }

    private const val KEY_STEP_SHOWN = "step_shown"

    /** Шаг уже показывали — второй раз мастер ради него не открывается. */
    fun stepShownBefore(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_STEP_SHOWN, false)

    fun markStepShown(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STEP_SHOWN, true).apply()
    }

    /** Для журнала разбора: что известно на этом телефоне. */
    fun describe(context: Context): String =
        "полноэкранные ${if (fullScreenAllowed(context)) "да" else "НЕТ"}, " +
            "оболочка $shell: ${state(context)}"

    /**
     * Открыть экран, где это разрешают. Порядок — от того, что точно
     * не выдано, к общему: полноэкранные уведомления, разрешения прошивки,
     * свойства приложения.
     */
    fun open(context: Context) {
        val pkg = context.packageName
        val packageUri = Uri.fromParts("package", pkg, null)
        val candidates = buildList {
            if (!fullScreenAllowed(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri))
            }
            when (shell) {
                Shell.MIUI -> {
                    // «Другие разрешения» приложения: действие, а не имя
                    // экрана — его переименовывали между версиями
                    add(miuiEditor(Intent("miui.intent.action.APP_PERM_EDITOR"), pkg))
                    add(miuiEditor(component("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"), pkg))
                    add(miuiEditor(component("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity"), pkg))
                }
                Shell.VIVO -> {
                    add(component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity").putExtra("packagename", pkg))
                    add(component("com.iqoo.secure", "com.iqoo.secure.safeguard.SoftPermissionDetailActivity").putExtra("packagename", pkg))
                }
                Shell.COLOR_OS ->
                    if (!AppPermissions.canDrawOverlays(context)) {
                        add(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri))
                    }
                Shell.OTHER -> Unit
            }
            /*
             * Запуск в фоне (2.11.12): Huawei и Honor — «Запуск приложений», Transsion —
             * автозапуск «Phone Master», ColorOS с выданным «Поверх» — автозапуск.
             * Было: здесь сразу свойства приложения, где «все разрешения выданы» (Honor 20).
             */
            if (shell == Shell.OTHER || shell == Shell.COLOR_OS) addAll(AutoStart.shellScreens())
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }

        /*
         * БЕЗ ПРЕДПРОВЕРКИ resolveActivity (2.1.0).
         *
         * Было: каждый экран сначала искали через resolveActivity. С Android
         * 11 чужие пакеты (com.miui.securitycenter, com.vivo.permissionmanager…)
         * приложению не видны без <queries>, поиск отвечал «нет», и кнопка
         * открывала только свойства приложения. Стало: запускаем по очереди;
         * нет экрана — ActivityNotFoundException, не открыт наружу —
         * SecurityException, ловим и берём следующий. Запуск по имени
         * компонента видимости пакета не требует.
         */
        for (intent in candidates) {
            val opened = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (opened) {
                Logger.i(TAG, "Открыт экран: ${intent.action ?: intent.component?.className}")
                return
            }
        }
        Logger.w(TAG, "Экран разрешений не найден на ${Build.MANUFACTURER}")
    }

    private fun component(pkg: String, cls: String): Intent =
        Intent().setComponent(ComponentName(pkg, cls))

    private fun miuiEditor(intent: Intent, pkg: String): Intent =
        intent.putExtra("extra_pkgname", pkg).putExtra("extra_package_name", pkg)

    // ── «Телефон не дал показать экран вызова» ─────────────────────────────

    private const val PREFS = "incoming_access"
    private const val KEY_BLOCKED = "blocked"

    private val blocked = MutableStateFlow<Boolean?>(null)

    /** Показывать ли полосу «Телефон не дал показать экран вызова». */
    fun blockedNotice(context: Context): StateFlow<Boolean?> {
        if (blocked.value == null) {
            blocked.value = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_BLOCKED, false)
        }
        return blocked.asStateFlow()
    }

    /** Экран вызова не показался — запомнить до следующего открытия приложения. */
    fun reportBlocked(context: Context) = setBlocked(context, true)

    /** Человек открыл настройки или закрыл полосу. */
    fun dismissNotice(context: Context) = setBlocked(context, false)

    private fun setBlocked(context: Context, value: Boolean) {
        blocked.value = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BLOCKED, value).apply()
    }
}
