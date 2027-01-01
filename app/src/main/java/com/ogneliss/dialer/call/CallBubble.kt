package com.ogneliss.dialer.call

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.ogneliss.dialer.R
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.AppPermissions
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * КНОПКА ВЫЗОВА ПОВЕРХ ПРИЛОЖЕНИЙ (2.9.36; форум, oleg_p, п. 5: «плавающая кнопка
 * звонка поверх всех приложений при активном вызове»; автор: «полезное, для всех»).
 *
 * ── Что это ────────────────────────────────────────────────────────────────
 * Ушли из экрана вызова в другое приложение (посмотреть адрес, записать номер) —
 * поверх него круглая зелёная кнопка с трубкой и таймером разговора. Касание —
 * снова экран вызова; кнопку можно перетащить, отпущенная прилипает к ближнему
 * краю и запоминает место до конца работы приложения. Пропадает, когда экран
 * вызова снова открыт, когда открыто само приложение (там есть полоса «Вернуться
 * к вызову») и когда вызовов больше нет.
 *
 * ── Когда не показывается ──────────────────────────────────────────────────
 * • Пока только звонят (входящий без разговора): для этого есть экран, плашка
 *   и уведомление с «Ответить».
 * • Без разрешения «Поверх других приложений» — молча: разрешение выдаёт человек
 *   в системных настройках, включая настройку (SettingsCategoryScreen). Без него
 *   остаётся уведомление разговора, как раньше.
 * • Настройка «Кнопка вызова поверх приложений» выключена ([enabled] — копия,
 *   которую держит OgnelissInCallService).
 *
 * ── Почему обычные View, а не Compose ──────────────────────────────────────
 * Окно добавляется из службы через WindowManager: у него нет Activity, а Compose
 * вне Activity требует своих владельцев жизненного цикла и состояния. Кнопка —
 * круг, значок и таймер; View проще и надёжнее. Цвета — ресурсы (call_bubble_*),
 * не Color(…) в коде.
 *
 * Всё — в главном потоке: события телефонии (CallManager.revision) и жизненный
 * цикл окон приходят туда.
 *
 * Окно кнопки и её View живут в объекте, пока идёт вызов, и собраны на контексте
 * ПРИЛОЖЕНИЯ (update берёт applicationContext): экран вызова или главное окно
 * через них не удерживаются — отсюда @SuppressLint("StaticFieldLeak").
 */
@SuppressLint("StaticFieldLeak")
internal object CallBubble {

    private const val TAG = "CallBubble"

    /** Копия настройки (SwitchSetting.CALL_BUBBLE); пишет OgnelissInCallService. */
    @Volatile
    var enabled = true

    /** Имена экранов для [screen]. */
    const val SCREEN_CALL = "call"
    const val SCREEN_MAIN = "main"

    /** Экраны приложения, видимые сейчас: экран вызова, главное окно. */
    private val shownScreens = HashSet<String>()

    /** Экран вызова сейчас на виду (AppReturns, 2.12.4). */
    val callScreenShown: Boolean get() = SCREEN_CALL in shownScreens

    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var chrono: Chronometer? = null
    /** Начало разговора, под которое настроен таймер; 0 — таймер скрыт. */
    private var timerFrom = 0L

    /** Где кнопку оставили (x — край, y — высота); null — место по умолчанию. */
    private var savedX: Int? = null
    private var savedY: Int? = null

    private val showLater = Runnable { pendingContext?.let { update(it, now = true) } }
    private var pendingContext: Context? = null

    /** Экран приложения [name] стал виден ([shown]) или ушёл. */
    fun screen(context: Context, name: String, shown: Boolean) {
        if (shown) shownScreens += name else shownScreens -= name
        update(context)
    }

    /**
     * Показать, спрятать или обновить кнопку по текущим вызовам. Показ — с паузой
     * [SHOW_DELAY_MS]: поворот экрана вызова — это onStop и тут же onStart, без
     * паузы кнопка мигала бы. Прятать — сразу.
     */
    fun update(context: Context, now: Boolean = false) {
        val app = context.applicationContext
        val call = ongoingCall()
        val wanted = enabled && call != null && shownScreens.isEmpty() && AppPermissions.canDrawOverlays(app)
        if (!wanted) {
            main.removeCallbacks(showLater)
            pendingContext = null
            hide(app)
            return
        }
        if (view == null && !now) {
            pendingContext = app
            main.removeCallbacks(showLater)
            main.postDelayed(showLater, SHOW_DELAY_MS)
            return
        }
        if (view == null) show(app)
        bindTimer(call)
    }

    /** Убрать кнопку (служба вызовов закрывается). */
    fun hide(context: Context) {
        val v = view ?: return
        view = null
        chrono?.stop()
        chrono = null
        timerFrom = 0L
        runCatching { windowManager(context.applicationContext).removeView(v) }
            .onFailure { Logger.w(TAG, "Кнопка вызова не убралась", it) }
    }

    /** Вызов, по которому идёт разговор или набор; только звонящие — null. */
    private fun ongoingCall(): Call? {
        val calls = CallManager.calls.value
        if (calls.none { CallDetailsCompat.state(it) in ONGOING }) return null
        return CallManager.primary?.takeIf { CallDetailsCompat.state(it) in ONGOING }
            ?: calls.firstOrNull { CallDetailsCompat.state(it) in ONGOING }
    }

    /** Таймер — от начала разговора; набор, удержание без начала — без таймера. */
    private fun bindTimer(call: Call) {
        val c = chrono ?: return
        val connectedAt = call.details?.connectTimeMillis ?: 0L
        val from = if (CallDetailsCompat.state(call) == Call.STATE_DIALING ||
            CallDetailsCompat.state(call) == Call.STATE_CONNECTING) 0L else connectedAt
        if (from == timerFrom) return
        timerFrom = from
        if (from <= 0L) {
            c.stop()
            c.visibility = View.GONE
        } else {
            c.base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - from).coerceAtLeast(0L)
            c.visibility = View.VISIBLE
            c.start()
        }
    }

    private fun windowManager(context: Context) =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private fun show(context: Context) {
        val built = runCatching { build(context) }.getOrElse {
            Logger.w(TAG, "Кнопка вызова не собралась", it)
            return
        }
        val metrics = context.resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            // По умолчанию — у правого края, на трети высоты: не на строке состояния и не на клавиатуре
            x = savedX ?: (metrics.widthPixels - dp(context, BUBBLE_DP + EDGE_DP))
            y = savedY ?: (metrics.heightPixels / 3)
        }
        val added = runCatching { windowManager(context).addView(built, lp) }
        if (added.isFailure) {
            Logger.w(TAG, "Окно кнопки вызова не добавилось", added.exceptionOrNull())
            return
        }
        view = built
        params = lp
        Logger.d(TAG, "Кнопка вызова показана")
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun build(context: Context): View {
        val bubbleSize = dp(context, BUBBLE_DP)
        val circle = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(context, R.color.call_bubble_bg))
            }
            elevation = dp(context, ELEVATION_DP).toFloat()
            addView(
                ImageView(context).apply {
                    setImageResource(R.drawable.ic_call)
                    imageTintList = android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(context, R.color.call_bubble_on)
                    )
                },
                FrameLayout.LayoutParams(dp(context, ICON_DP), dp(context, ICON_DP), Gravity.CENTER)
            )
        }
        val timer = Chronometer(context).apply {
            setTextColor(ContextCompat.getColor(context, R.color.call_bubble_on))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, TIMER_SP)
            val padH = dp(context, TIMER_PAD_H_DP)
            val padV = dp(context, TIMER_PAD_V_DP)
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                cornerRadius = dp(context, TIMER_RADIUS_DP).toFloat()
                setColor(ContextCompat.getColor(context, R.color.call_bubble_timer_bg))
            }
            visibility = View.GONE
            // Таймер читает и сама кнопка: «Вернуться к вызову» — её подпись
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        chrono = timer
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // Поле вокруг — под тень круга; окно не обрезает её
            val pad = dp(context, ELEVATION_DP)
            setPadding(pad, pad, pad, pad)
            clipToPadding = false
            contentDescription = context.getString(R.string.incall_return)
            isClickable = true
            addView(circle, LinearLayout.LayoutParams(bubbleSize, bubbleSize))
            addView(
                timer,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, TIMER_GAP_DP) }
            )
        }
        root.setOnClickListener { openCallScreen(it.context) }
        root.setOnTouchListener(DragListener(context))
        return root
    }

    /**
     * ПЕРЕТАСКИВАНИЕ. Сдвиг меньше «порога касания» системы — это касание: открыть
     * экран вызова. Больше — тащим; отпустили — кнопка прилипает к ближнему краю
     * по ширине (не закрывает середину чужого экрана) и остаётся на той высоте,
     * где её оставили.
     */
    private class DragListener(context: Context) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val lp = params ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = lp.x; startY = lp.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) dragging = true
                    if (dragging) {
                        lp.x = startX + dx.roundToInt()
                        lp.y = (startY + dy.roundToInt()).coerceAtLeast(0)
                        relayout(v, lp)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        v.performClick()
                    } else {
                        val width = v.resources.displayMetrics.widthPixels
                        lp.x = if (lp.x + v.width / 2 < width / 2) 0 else width - v.width
                        relayout(v, lp)
                        savedX = lp.x
                        savedY = lp.y
                    }
                    dragging = false
                }
                MotionEvent.ACTION_CANCEL -> dragging = false
            }
            return true
        }

        private fun relayout(v: View, lp: WindowManager.LayoutParams) {
            runCatching { windowManager(v.context).updateViewLayout(v, lp) }
        }
    }

    private fun openCallScreen(context: Context) {
        runCatching {
            context.startActivity(
                Intent(context, InCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }.onFailure { Logger.w(TAG, "Экран вызова с кнопки не открылся", it) }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).roundToInt()

    /** Разговор, набор, удержание — есть к чему вернуться. Звонок без ответа — нет. */
    private val ONGOING = setOf(
        Call.STATE_ACTIVE, Call.STATE_HOLDING, Call.STATE_DIALING, Call.STATE_CONNECTING
    )

    /** Пауза перед показом: поворот экрана вызова не мигает кнопкой. */
    private const val SHOW_DELAY_MS = 400L

    /** Круг — размер FAB Material (56 dp); значок — чуть крупнее обычных 24 dp. */
    private const val BUBBLE_DP = 56
    private const val ICON_DP = 26
    private const val ELEVATION_DP = 6
    /** Отступ от края по умолчанию. */
    private const val EDGE_DP = 12
    private const val TIMER_SP = 12f
    private const val TIMER_GAP_DP = 4
    private const val TIMER_PAD_H_DP = 8
    private const val TIMER_PAD_V_DP = 2
    private const val TIMER_RADIUS_DP = 10
}
