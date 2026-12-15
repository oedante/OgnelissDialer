package com.ogneliss.dialer.call

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.theme.PhotoPalette
import com.ogneliss.dialer.ui.theme.ThemePresetMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * «СТЕКЛО И ЖИДКИЙ СВЕТ» — ЖИВОЙ ФОН ВЫЗОВА (2.10.5).
 *
 * Владелец, по снимку входящего: «давай полностью переделаем живой фон звонка.
 * Сейчас он смотрится очень просто и не гармонирует с интерфейсом приложения».
 * Просил: размытые стеклянные формы; цвета — из обоев (Material You); световые
 * пятна плавно перетекают; вокруг аватара расходятся мягкие кольца; во время
 * звонка кольца пульсируют вместе с вибрацией.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * СЛОИ (снизу вверх)
 * ══════════════════════════════════════════════════════════════════════════
 * • Страница — почти белая (тёмная тема — почти чёрная) с оттенком обоев.
 * • Жидкий свет — четыре больших мягких пятна трёх тонов обоев. Плывут по
 *   своим путям, вытягиваются и поворачиваются, проходят друг сквозь друга —
 *   так и «перетекают».
 * • Низ спокойнее — под кнопками фон ближе к странице (как в прежнем фоне).
 * • Стекло — четыре полупрозрачные формы у краёв экрана: матовая заливка
 *   с наклоном света, блик в углу и светлая кромка. Под ними пятна выглядят
 *   рассеянными — как свет за матовым стеклом. Середину, где имя и номер,
 *   стекло не закрывает. С 2.10.7 формы плывут заметно (разбор у pane),
 *   свет — в 1,6 раза быстрее (GLASS_DRIFT).
 * • Ореол за аватаром — в цвете обоев; на каждом такте разгорается.
 * • Волны света — мягкие кольца тоном пятен (GlassArt.lightWave): рождаются
 *   у края аватара на каждом такте и расходятся к краю экрана, вытягиваясь,
 *   уплывая и тая. История: мягкие полосы правильным кругом — «слишком
 *   геометрически ровные»; тонкие линии (2.10.5, WaveLines) — «менее
 *   заметным… похож на пятна на фоне, чтобы картинка была органичной» (2.10.7).
 * • Стеклянный ободок вокруг круглого аватара и мягкая тень под ним —
 *   аватар «лежит» над фоном; ободок вздрагивает в такт.
 * • Зерно 1–2 % — против полос мягких градиентов на 8-битном экране.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ТАКТ — ВМЕСТЕ С ВИБРАЦИЕЙ
 * ══════════════════════════════════════════════════════════════════════════
 * Вибрацию звонка включает система (Telecom), и приложению она не сообщает,
 * когда мотор работает: такое знание — только у системных приложений. Поэтому
 * такт — по образцу Android: секунда вибрации, секунда паузы (Ringer,
 * SIMPLE_VIBRATION_PATTERN), отсчёт — с момента, когда вызов пришёл в
 * приложение (CallManager.addedAt): тогда же Telecom и начинает звонить.
 * У прошивок со своим рисунком вибрации такт может разойтись — кольца всё
 * равно идут ровным ритмом звонка. Псевдозвонок вибрирует сам и тем же
 * рисунком — у него такт совпадает точно.
 *
 *   входящий   — кольцо и вспышка ореола каждые 2 с (вибрация 1 с + пауза 1 с);
 *   исходящий  — тише, раз в 3 с: ждём ответа;
 *   разговор   — одна вспышка в миг ответа (с ней совпадает «Вибрация при
 *                ответе»), дальше тихое кольцо раз в 8 с; после 12 с — без колец;
 *   удержание  — без колец, цвета почти серые;
 *   завершён   — последняя вспышка (с ней совпадает «Вибрация при
 *                завершении») и фон гаснет.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЦВЕТА — ИЗ ОБОЕВ
 * ══════════════════════════════════════════════════════════════════════════
 * Android 12+ — палитры Material You, которые система строит по обоям
 * (system_accent1/3/2); Android 8.1–11 — главные цвета обоев (WallpaperColors);
 * не прочитались — акцент темы. Яркость тонов подгоняется так же, как у прежнего
 * фона (PhotoPalette.ambientTones): пастель в светлой теме, глубокие в тёмной,
 * имя и подписи на каждом тоне проходят AA. Разбор — [GlassColors].
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ПОЧЕМУ ЛЁГКИЙ
 * ══════════════════════════════════════════════════════════════════════════
 * Без размытия в кадре и без шейдеров своего кода: «размытость» — сами мягкие
 * градиенты, стекло — заливка и кромка. Градиенты и контуры создаются один раз
 * (при смене цвета или размера), в кадре только двигаются матрицей: около
 * двадцати пяти заливок, работа видеокарты. 30 кадров в секунду, в спокойном
 * разговоре — 10; только пока экран на виду. «Убрать анимацию» и экономия
 * энергии — фон неподвижен, без колец.
 */
@Composable
internal fun GlassAmbientBackground(
    mood: AmbientMood,
    modifier: Modifier = Modifier,
    focus: () -> AmbientFocus? = { null },
    /** Начало звонка (uptimeMillis) — от него такт вибрации; null — с появления экрана. */
    beatOrigin: Long? = null
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val textMain = scheme.onSurface.toArgb()
    val textMuted = scheme.onSurfaceVariant.toArgb()
    val accent = scheme.primary.toArgb()
    val wallpaper = rememberWallpaperColors()

    val tones = remember(wallpaper, accent, dark, textMain, textMuted, mood) {
        GlassColors.of(wallpaper, accent, dark, intArrayOf(textMain, textMuted), mood)
    }
    // State, а не значения: читаются в кадре — смена цвета не пересобирает экран
    val page = animateColorAsState(Color(tones.page), tween(Motion.SLOW_MS), label = "glassPage")
    val lightA = animateColorAsState(Color(tones.lights[0]), tween(Motion.SLOW_MS), label = "glassA")
    val lightB = animateColorAsState(Color(tones.lights[1]), tween(Motion.SLOW_MS), label = "glassB")
    val lightC = animateColorAsState(Color(tones.lights[2]), tween(Motion.SLOW_MS), label = "glassC")
    val glow = animateColorAsState(Color(tones.glow), tween(Motion.SLOW_MS), label = "glassGlow")
    // Завершён — свет и стекло гаснут
    val presence = animateFloatAsState(
        if (mood == AmbientMood.ENDED) 0f else 1f,
        tween(Motion.NORMAL_MS),
        label = "glassPresence"
    )
    // Ореол: на удержании — едва
    val glowStrength = animateFloatAsState(
        when (mood) {
            AmbientMood.HOLDING -> 0.35f
            AmbientMood.ENDED -> 0f
            else -> 1f
        },
        tween(Motion.NORMAL_MS),
        label = "glassGlowStrength"
    )

    val density = LocalDensity.current
    val art = remember(dark, density.density) { GlassArt(dark, density.density) }

    // Время движения в секундах — копится по кадрам: при смене скорости пятна не прыгают
    val motion = remember { mutableFloatStateOf(0f) }
    val speed by rememberUpdatedState(
        when (mood) {
            AmbientMood.INCOMING -> 1.25f
            AmbientMood.ACTIVE -> 0.7f
            AmbientMood.HOLDING -> 0.4f
            else -> 1f
        }
    )
    val moodSince = remember(mood) { SystemClock.uptimeMillis() }
    // Цикл кадров не перезапускается со сменой состояния — время смены читает отсюда
    val since by rememberUpdatedState(moodSince)
    // Такт входящего — от начала звонка (вибрация уже идёт), остальное — от смены состояния
    val origin = if (mood == AmbientMood.INCOMING) beatOrigin?.takeIf { it <= moodSince } ?: moodSince else moodSince
    val beat = remember(mood) { GlassBeat.of(mood) }

    val context = LocalContext.current
    val animationsOff = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val powerSave = rememberPowerSaveMode()
    val running = !animationsOff && !powerSave && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val calm by rememberUpdatedState(mood == AmbientMood.ACTIVE)

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = -1L
        var pending = 0L
        while (true) {
            val quiet = calm && SystemClock.uptimeMillis() - since > GLASS_CALM_AFTER_MS
            val frameMs = if (quiet) GLASS_FRAME_MS_CALM else GLASS_FRAME_MS
            var drew = false
            withFrameMillis { now ->
                if (last >= 0) pending += (now - last).coerceAtMost(GLASS_MAX_STEP_MS)
                last = now
                if (pending >= frameMs) {
                    motion.floatValue += pending / 1000f * speed * (if (quiet) GLASS_CALM_SPEED else 1f)
                    pending = 0L
                    drew = true
                }
            }
            // Спокойный разговор: до следующего кадра спим, а не просыпаемся каждый кадр экрана
            if (quiet && drew) kotlinx.coroutines.delay(GLASS_FRAME_MS_CALM - GLASS_FRAME_MS)
        }
    }

    Spacer(
        modifier
            .fillMaxSize()
            .drawBehind {
                val t = motion.floatValue
                val w = size.width
                val h = size.height
                val target = focus()
                val center = target?.center ?: Offset(w / 2f, h * GLASS_CENTER_Y)
                val portrait = target?.takeIf { it.edge }
                val fade = presence.value

                // Такт: кольца живут, только пока фон движется
                val elapsed = (SystemClock.uptimeMillis() - origin) / 1000f
                val quiet = mood == AmbientMood.ACTIVE && elapsed * 1000f > GLASS_CALM_AFTER_MS
                val pulses = if (running && !quiet) beat else null
                val env = pulses?.envelope(elapsed) ?: 0f

                // Свет и стекло плывут быстрее волн (2.10.7, разбор у GLASS_DRIFT)
                val d = t * GLASS_DRIFT

                drawIntoCanvas { composeCanvas ->
                    val canvas = composeCanvas.nativeCanvas
                    val pageArgb = page.value.toArgb()
                    canvas.drawColor(pageArgb)
                    art.ensureSize(w, h)

                    if (fade > 0f) {
                        // ── Жидкий свет: C снизу, B справа сверху, D сквозь середину, A у аватара ──
                        art.light(
                            canvas, art.lightC, lightC.value.toArgb(), fade,
                            w * (0.18f + 0.16f * sin(d / 5.7f + 1f)), h * (0.74f + 0.06f * sin(d / 4.4f)),
                            w * 1.0f, 0.12f * sin(d / 4.9f), 18f * sin(d / 10.3f)
                        )
                        art.light(
                            canvas, art.lightB, lightB.value.toArgb(), fade,
                            w * (0.80f + 0.14f * sin(d / 4.1f)), h * (0.24f + 0.07f * sin(d / 5.3f + 2f)),
                            w * 0.95f, 0.10f * sin(d / 3.9f + 1f), 24f * sin(d / 12.1f)
                        )
                        art.light(
                            canvas, art.lightD, lightA.value.toArgb(), fade * GLASS_LIGHT_D_ALPHA,
                            w * (0.66f + 0.24f * sin(d / 7.9f + 3f)), h * (0.56f + 0.12f * sin(d / 6.1f + 0.5f)),
                            w * 0.70f, 0.16f * sin(d / 3.3f), 30f * sin(d / 8.7f)
                        )
                        art.light(
                            canvas, art.lightA, lightA.value.toArgb(), fade,
                            center.x + w * 0.07f * sin(d / 6.3f), center.y + h * 0.03f * sin(d / 5.1f + 1f),
                            w * 0.85f, 0.10f * sin(d / 3.7f), 20f * sin(d / 9f)
                        )
                        art.calm(canvas, pageArgb, w, h, fade)
                    }

                    // ── Ореол за аватаром: разгорается на такте ──
                    val glowPower = glowStrength.value * fade
                    if (glowPower > 0f) {
                        val base = portrait?.let { max(w * GLASS_HALO_RADIUS, it.radius * GLASS_HALO_OVER_PORTRAIT) }
                            ?: (w * GLASS_HALO_RADIUS)
                        art.halo(
                            canvas, glow.value.toArgb(), center.x, center.y,
                            base * (1f + GLASS_HALO_SWELL * env),
                            glowPower * (GLASS_HALO_REST + (1f - GLASS_HALO_REST) * env)
                        )
                    }

                    /*
                     * ── Стекло у краёв экрана: плывёт; кромка чуть ярче на такте ──
                     * 2.10.7 (автор: «фон подложки сделать живым, чтобы пятна тоже двигались»):
                     * было — сдвиг на 1–2 % экрана за минуту с лишним, на глаз формы стояли.
                     * Стало — 4–7 % ширины и 2–3,5 % высоты, круг за 20–30 с движения; «галька»
                     * ещё и покачивается на ±7°. Середину с именем, номером и строкой состояния
                     * стекло по-прежнему не закрывает (правый круг левее 0,73 ширины не заходит).
                     */
                    if (fade > 0f) {
                        val rim = 1f + GLASS_RIM_PULSE * env
                        art.pane(canvas, 0, w * (1.00f + 0.05f * sin(d / 4.3f)), h * (0.12f + 0.03f * sin(d / 5.1f + 1f)), 0f, fade, rim)
                        art.pane(canvas, 1, w * (0.04f + 0.07f * sin(d / 4.7f + 1f)), h * (0.84f + 0.02f * sin(d / 3.9f)), -14f + 7f * sin(d / 6.1f), fade, rim)
                        art.pane(canvas, 2, w * (0.97f + 0.04f * sin(d / 3.7f + 2f)), h * (0.60f + 0.035f * sin(d / 4.9f)), 0f, fade, rim)
                        art.pane(canvas, 3, w * (0.07f + 0.035f * sin(d / 3.3f + 3f)), h * (0.31f + 0.03f * sin(d / 4.1f + 1f)), 0f, fade, rim)
                    }

                    // ── Волны света — как пятна фона: рождаются у края аватара на каждом такте ──
                    if (pulses != null && fade > 0f) {
                        val start = portrait?.let { it.radius * GLASS_RING_BIRTH } ?: (w * GLASS_RING_START)
                        val appear = if (portrait != null) GLASS_RING_APPEAR_PORTRAIT else GLASS_RING_APPEAR
                        pulses.rings(elapsed) { index, age, power ->
                            val p = (age / pulses.lifeS).coerceIn(0f, 1f)
                            val alpha = GLASS_WAVE_ALPHA * fade * power * smoothstep(0f, appear, p) * (1f - p).pow(GLASS_RING_FADE)
                            if (alpha >= GLASS_MIN_ALPHA) {
                                // Вода, а не циркуль: быстро у аватара, медленнее к краю
                                val eased = 1f - (1f - p).pow(GLASS_RING_EASE)
                                // Тон — по очереди три тона пятен, начиная с B: пятно под аватаром —
                                // тона A, и волна его тона с ним сливалась бы. Форма — своя у каждой
                                val seed = index * WaveShape.SEED_STEP
                                val slot = Math.floorMod(index, 3)
                                val tone = when (slot) {
                                    0 -> art.waveB
                                    1 -> art.waveC
                                    else -> art.waveA
                                }
                                val argb = when (slot) {
                                    0 -> lightB.value
                                    1 -> lightC.value
                                    else -> lightA.value
                                }.toArgb()
                                // Отойдя от аватара, волна теряет круг и чуть уплывает — как пятно
                                val loose = kotlin.math.sqrt(p)
                                art.lightWave(
                                    canvas, tone, argb, alpha,
                                    center.x + w * GLASS_WAVE_DRIFT_X * loose * sin(seed * 2.1f + d / 6f),
                                    center.y + h * GLASS_WAVE_DRIFT_Y * loose * sin(seed * 1.3f + d / 5f + 1f),
                                    start + w * GLASS_RING_TRAVEL * eased,
                                    (GLASS_WAVE_ROUND + GLASS_WAVE_STRETCH * loose) * (0.75f + 0.25f * sin(seed + d / 3f)),
                                    seed * 57.3f + 14f * sin(d / 5f + seed)
                                )
                            }
                        }
                    }

                    // ── Стеклянный ободок и тень круглого аватара ──
                    if (portrait != null && portrait.round && fade > 0f) {
                        art.bezel(canvas, center, portrait.radius, fade, env)
                    }

                    art.grain(canvas, w, h)
                }
            }
    )
}

/**
 * Цвета стеклянного фона: страница, три тона света, ореол (волны — тонами света).
 * @Immutable: массив тонов собирает GlassColors.of и больше не меняет.
 */
@Immutable
internal class GlassTones(val page: Int, val lights: IntArray, val glow: Int)

/**
 * ЦВЕТА ИЗ ОБОЕВ (2.10.5). Без Android: проверяет GlassColorsTest.
 *
 * Тоны света — насыщеннее, чем у прежнего фона: у того пастель была с запасом
 * (яркость 84–90 %), и на почти белой странице стекло выходило бледным (макет
 * 2.10.5). Здесь начало — 72–78 % и насыщенность до 85 %, а светлее тон
 * становится, только если иначе подписи не проходят AA (PhotoPalette.fitToText;
 * с тёмными подписями темы обычно не нужно). В тёмной — глубокие, 25–30 %.
 * Разговор не зеленеет (как и с фото): цвета обоев остаются, только тише
 * (PhotoPalette.moodTones); удержание — почти серое. Страница — почти белая
 * (почти чёрная) с оттенком первого цвета обоев.
 */
internal object GlassColors {

    /** Образцы: цвета обоев по порядку; нет — акцент темы и два соседних тона. */
    fun swatches(wallpaper: List<Int>, accent: Int): List<PhotoPalette.Swatch> =
        if (wallpaper.isEmpty()) PhotoPalette.themeSwatches(accent)
        else wallpaper.take(3).mapIndexed { i, c ->
            val hsl = ThemePresetMath.toHsl(c)
            PhotoPalette.Swatch(hsl.h, hsl.s, hsl.l, 1.0 - 0.2 * i)
        }

    fun of(wallpaper: List<Int>, accent: Int, dark: Boolean, texts: IntArray, mood: AmbientMood): GlassTones {
        val swatches = swatches(wallpaper, accent)
        val base = lights(swatches, dark, texts)
        val holding = mood == AmbientMood.HOLDING
        val lights = PhotoPalette.moodTones(
            base,
            active = mood == AmbientMood.ACTIVE,
            holding = holding,
            // Цвета обоев в разговоре не зеленеют — как цвета снимка
            fromPhoto = true,
            greenHue = 0.0,
            dark = dark,
            texts = texts
        )
        val first = swatches.first()
        val pageSat = min(first.sat, PAGE_MAX_SAT) * (if (holding) 0.15 else 1.0)
        val page = PhotoPalette.fitToText(
            ThemePresetMath.hsl(first.hue, pageSat, if (dark) PAGE_DARK else PAGE_LIGHT),
            texts, dark
        )
        return GlassTones(
            page = page,
            lights = lights,
            glow = PhotoPalette.haloTone(lights[0], dark, texts)
        )
    }

    /** Три тона света из образцов; меньше трёх — соседние тона первого (+32°, −28°). */
    fun lights(swatches: List<PhotoPalette.Swatch>, dark: Boolean, texts: IntArray): IntArray {
        val first = swatches.first()
        return IntArray(3) { i ->
            val s = swatches.getOrNull(i) ?: first.copy(hue = (first.hue + if (i == 1) 32.0 else -28.0).mod(360.0))
            val tone = if (dark) ThemePresetMath.hsl(s.hue, min(s.sat * DARK_SAT_GAIN, DARK_MAX_SAT), DARK_LIGHTS[i])
            else ThemePresetMath.hsl(s.hue, min(s.sat * LIGHT_SAT_GAIN, LIGHT_MAX_SAT), LIGHT_LIGHTS[i])
            PhotoPalette.fitToText(tone, texts, dark)
        }
    }

    private val LIGHT_LIGHTS = doubleArrayOf(0.72, 0.76, 0.78)
    private val DARK_LIGHTS = doubleArrayOf(0.30, 0.25, 0.27)
    private const val LIGHT_SAT_GAIN = 1.7
    private const val LIGHT_MAX_SAT = 0.85
    private const val DARK_SAT_GAIN = 1.3
    private const val DARK_MAX_SAT = 0.65
    private const val PAGE_MAX_SAT = 0.35
    private const val PAGE_LIGHT = 0.965
    private const val PAGE_DARK = 0.075
}

/**
 * ТАКТ КОЛЕЦ (2.10.5): кольцо и вспышка ореола раз в [periodS] секунд. Первое
 * кольцо — [firstPower], следующие — [restPower]; [periodS] = ∞ — одно кольцо.
 * Без Android: проверяет GlassColorsTest.
 */
internal class GlassBeat(
    val periodS: Float,
    val lifeS: Float,
    private val firstPower: Float,
    private val restPower: Float
) {
    private fun power(index: Int) = if (index == 0) firstPower else restPower

    /**
     * Вспышка последнего такта к моменту [elapsed]: быстрый подъём и спад
     * за время вибрации (около секунды), 0 — в паузе.
     */
    fun envelope(elapsed: Float): Float {
        if (elapsed < 0f) return 0f
        val index = if (periodS.isInfinite()) 0 else floor(elapsed / periodS).toInt()
        val age = elapsed - index * (if (periodS.isInfinite()) 0f else periodS)
        return power(index) * step(0f, ENV_RISE, age) * (1f - step(ENV_HOLD, ENV_END, age))
    }

    /** Живые волны к моменту [elapsed]: номер такта (своя форма), возраст (с) и сила каждой. */
    inline fun rings(elapsed: Float, draw: (index: Int, age: Float, power: Float) -> Unit) {
        if (elapsed < 0f) return
        if (periodS.isInfinite()) {
            if (elapsed < lifeS) draw(0, elapsed, ringPower(0))
            return
        }
        val newest = floor(elapsed / periodS).toInt()
        // Старшее — первым: младшее ложится поверх
        for (index in (newest - MAX_ALIVE + 1).coerceAtLeast(0)..newest) {
            val age = elapsed - index * periodS
            if (age in 0f..lifeS) draw(index, age, ringPower(index))
        }
    }

    @PublishedApi internal fun ringPower(index: Int) = power(index)

    companion object {
        /** Плавная ступенька 0 → 1 — своя: такт проверяется без Android (GlassColorsTest). */
        private fun step(from: Float, to: Float, x: Float): Float {
            val k = ((x - from) / (to - from)).coerceIn(0f, 1f)
            return k * k * (3f - 2f * k)
        }

        /** Ритм звонка Android: секунда вибрации, секунда паузы. */
        const val RING_PERIOD_S = 2f
        private const val ENV_RISE = 0.10f
        private const val ENV_HOLD = 0.45f
        private const val ENV_END = 1.10f
        /** Одновременно живых колец — не больше трёх. */
        @PublishedApi internal const val MAX_ALIVE = 3

        fun of(mood: AmbientMood): GlassBeat? = when (mood) {
            AmbientMood.INCOMING -> GlassBeat(RING_PERIOD_S, 3.2f, 1f, 1f)
            AmbientMood.CONNECTING -> GlassBeat(3f, 3.6f, 0.55f, 0.55f)
            // Миг ответа — вспышка в полную силу, дальше — едва
            AmbientMood.ACTIVE -> GlassBeat(8f, 3.6f, 1f, 0.3f)
            AmbientMood.ENDED -> GlassBeat(Float.POSITIVE_INFINITY, 1.6f, 0.8f, 0f)
            AmbientMood.HOLDING -> null
        }
    }
}

/**
 * Цвета обоев: Android 12+ — палитры Material You (готовы сразу), 8.1–11 —
 * WallpaperColors (читаются не в главном потоке; до того — пусто, то есть
 * акцент темы). Пусто — цвета не прочитались.
 */
@Composable
internal fun rememberWallpaperColors(): List<Int> {
    val context = LocalContext.current
    // Ресурсы системы — через colorResource: он следит за конфигурацией (смена обоев и темы)
    val system = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        listOf(
            colorResource(android.R.color.system_accent1_500),
            colorResource(android.R.color.system_accent3_500),
            colorResource(android.R.color.system_accent2_500)
        ).map { it.toArgb() }
    } else null
    val fromSystem = system != null
    // Не produceState: его начальный список и Context — неустойчивые аргументы (проверка стабильности)
    var read by remember { mutableStateOf(emptyList<Int>()) }
    LaunchedEffect(fromSystem) {
        if (fromSystem || Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return@LaunchedEffect
        read = withContext(Dispatchers.IO) {
            runCatching {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.let { c ->
                    listOfNotNull(c.primaryColor, c.secondaryColor, c.tertiaryColor).map { it.toArgb() }
                }
            }.getOrNull().orEmpty()
        }
    }
    return system ?: read
}

/**
 * Всё, что рисует стеклянный фон, — создаётся один раз на экран (контуры
 * стекла — при смене размера), в кадре только двигается матрицей.
 */
private class GlassArt(private val dark: Boolean, private val dp: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val matrix = Matrix()

    /** Пятно света: колокол exp(−2,2 x²) до 1,3 радиуса. */
    private val bell = FloatArray(LIGHT_STOPS) { i ->
        val d = i / (LIGHT_STOPS - 1f) * LIGHT_REACH
        if (i == LIGHT_STOPS - 1) 0f else kotlin.math.exp(-2.2f * d * d)
    }
    private val bellStops = FloatArray(LIGHT_STOPS) { it / (LIGHT_STOPS - 1f) }
    private val peak = if (dark) LIGHT_ALPHA_DARK else LIGHT_ALPHA_LIGHT
    val lightA = ToneShader(FloatArray(LIGHT_STOPS) { bell[it] * peak }, bellStops)
    val lightB = ToneShader(FloatArray(LIGHT_STOPS) { bell[it] * peak }, bellStops)
    val lightC = ToneShader(FloatArray(LIGHT_STOPS) { bell[it] * peak }, bellStops)
    val lightD = ToneShader(FloatArray(LIGHT_STOPS) { bell[it] * peak }, bellStops)
    private val haloShader = ToneShader(bell.copyOf(), bellStops)

    fun light(
        canvas: Canvas, tone: ToneShader, argb: Int, alpha: Float,
        cx: Float, cy: Float, r: Float, stretch: Float, degrees: Float
    ) {
        val reach = r * LIGHT_REACH
        val shader = tone.get(argb)
        // Вытянутое и повёрнутое пятно — «жидкое»: форма всё время немного меняется
        matrix.setScale(reach * (1f + stretch), reach * (1f - stretch))
        matrix.postRotate(degrees)
        matrix.postTranslate(cx, cy)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.colorFilter = null
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        val cover = reach * (1f + abs(stretch))
        canvas.drawRect(cx - cover, cy - cover, cx + cover, cy + cover, paint)
    }

    fun halo(canvas: Canvas, argb: Int, cx: Float, cy: Float, r: Float, alpha: Float) {
        if (alpha < GLASS_MIN_ALPHA) return
        val reach = r * LIGHT_REACH
        val shader = haloShader.get(argb)
        matrix.setScale(reach, reach)
        matrix.postTranslate(cx, cy)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.colorFilter = null
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.drawCircle(cx, cy, reach, paint)
    }

    // ── Низ спокойнее: прозрачное → цвет страницы ─────────────────────────────
    private var calmShader: LinearGradient? = null
    private var calmKey = 0L
    private val calmPower = if (dark) CALM_DARK else CALM_LIGHT

    fun calm(canvas: Canvas, page: Int, w: Float, h: Float, strength: Float) {
        val top = h * CALM_FROM
        val key = (h.toLong() shl 32) or (page.toLong() and 0xFFFFFFFFL)
        val shader = calmShader?.takeIf { calmKey == key } ?: run {
            val rgb = page and 0xFFFFFF
            val steps = 6
            LinearGradient(
                0f, top, 0f, h,
                IntArray(steps + 1) { i ->
                    val k = i / steps.toFloat()
                    val s = k * k * k * (k * (k * 6f - 15f) + 10f)
                    ((s * calmPower * 255f).roundToInt().coerceIn(0, 255) shl 24) or rgb
                },
                FloatArray(steps + 1) { it / steps.toFloat() },
                Shader.TileMode.CLAMP
            ).also {
                calmShader = it
                calmKey = key
            }
        }
        paint.shader = shader
        paint.colorFilter = null
        paint.alpha = (strength.coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.drawRect(0f, top, w, h, paint)
    }

    // ── Стекло ────────────────────────────────────────────────────────────────
    /*
     * Четыре формы в своих координатах (центр — 0, 0): большой круг справа сверху,
     * «галька» слева внизу (за кнопками), круг у правого края и маленький слева.
     * Контуры и их заливки строятся при смене размера экрана; в кадре форма
     * только сдвигается и чуть поворачивается.
     */
    private var sizeW = 0f
    private var sizeH = 0f
    private val panes = Array(PANES) { Path() }
    private val paneBounds = Array(PANES) { RectF() }
    private val veils = arrayOfNulls<LinearGradient>(PANES)
    private val sheens = arrayOfNulls<RadialGradient>(PANES)
    private val rims = arrayOfNulls<LinearGradient>(PANES)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = RIM_DP * dp
    }

    fun ensureSize(w: Float, h: Float) {
        if (w == sizeW && h == sizeH) return
        sizeW = w
        sizeH = h
        for (i in 0 until PANES) {
            val path = panes[i]
            val b = paneBounds[i]
            path.reset()
            if (i == 1) {
                // «Галька»: вытянутая, с полукруглыми концами
                val half = w * 0.48f
                val tall = w * 0.23f
                b.set(-half, -tall, half, tall)
                path.addRoundRect(b, tall, tall, Path.Direction.CW)
            } else {
                val r = w * PANE_RADIUS[i]
                b.set(-r, -r, r, r)
                path.addCircle(0f, 0f, r, Path.Direction.CW)
            }
            veils[i] = LinearGradient(
                b.left, b.top, b.right, b.bottom,
                intArrayOf(white(if (dark) VEIL_TOP_DARK else VEIL_TOP_LIGHT), white(if (dark) VEIL_BOTTOM_DARK else VEIL_BOTTOM_LIGHT)),
                null, Shader.TileMode.CLAMP
            )
            // Блик — свет падает слева сверху
            val sheenR = max(b.width(), b.height()) * 0.55f
            sheens[i] = RadialGradient(
                b.left + b.width() * 0.28f, b.top + b.height() * 0.24f, sheenR,
                intArrayOf(white(if (dark) SHEEN_DARK else SHEEN_LIGHT), 0x00FFFFFF),
                null, Shader.TileMode.CLAMP
            )
            rims[i] = LinearGradient(
                b.left, b.top, b.right, b.bottom,
                intArrayOf(
                    white(if (dark) RIM_LIT_DARK else RIM_LIT_LIGHT),
                    white(if (dark) RIM_SHADE_DARK else RIM_SHADE_LIGHT),
                    white(if (dark) RIM_BACK_DARK else RIM_BACK_LIGHT)
                ),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
        }
    }

    fun pane(canvas: Canvas, i: Int, cx: Float, cy: Float, degrees: Float, alpha: Float, rim: Float) {
        val path = panes[i]
        val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.save()
        canvas.translate(cx, cy)
        if (degrees != 0f) canvas.rotate(degrees)
        paint.colorFilter = null
        // Матовая заливка: светлее там, откуда свет
        paint.shader = veils[i]
        paint.alpha = a
        canvas.drawPath(path, paint)
        // Блик в углу
        paint.shader = sheens[i]
        canvas.drawPath(path, paint)
        // Кромка: светлая со стороны света, почти невидимая в тени
        rimPaint.shader = rims[i]
        rimPaint.alpha = (a * rim).roundToInt().coerceIn(0, 255)
        canvas.drawPath(path, rimPaint)
        canvas.restore()
    }

    // ── Волны света (2.10.7, разбор у GLASS_WAVE_ALPHA) ───────────────────────
    /*
     * Профиль поперёк волны: до половины радиуса пусто, к 78 % — подъём, дальше — спад
     * к краю; подъём и спад — (1 − u²)², без изломов. Опорных точек — 20 на полосе:
     * градиент между ними линейный, реже — видны грани.
     */
    private val waveStops = FloatArray(WAVE_STOPS) { i ->
        if (i == 0) 0f else WAVE_INNER + (1f - WAVE_INNER) * (i - 1) / (WAVE_STOPS - 2f)
    }
    private val waveProfile = FloatArray(WAVE_STOPS) { i ->
        val x = waveStops[i]
        when {
            i == 0 || x <= WAVE_INNER || i == WAVE_STOPS - 1 -> 0f
            x <= WAVE_PEAK -> { val u = (WAVE_PEAK - x) / (WAVE_PEAK - WAVE_INNER); (1f - u * u) * (1f - u * u) }
            else -> { val u = (x - WAVE_PEAK) / (1f - WAVE_PEAK); (1f - u * u) * (1f - u * u) }
        } * peak
    }
    val waveA = ToneShader(waveProfile, waveStops)
    val waveB = ToneShader(waveProfile, waveStops)
    val waveC = ToneShader(waveProfile, waveStops)

    /** Волна света: ярче всего на радиусе [r]; вытянута на [stretch] и повёрнута на [degrees]. */
    fun lightWave(
        canvas: Canvas, tone: ToneShader, argb: Int, alpha: Float,
        cx: Float, cy: Float, r: Float, stretch: Float, degrees: Float
    ) {
        if (r <= 0f) return
        val reach = r / WAVE_PEAK
        val shader = tone.get(argb)
        matrix.setScale(reach * (1f + stretch), reach * (1f - stretch))
        matrix.postRotate(degrees)
        matrix.postTranslate(cx, cy)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.colorFilter = null
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
        val cover = reach * (1f + abs(stretch))
        canvas.drawRect(cx - cover, cy - cover, cx + cover, cy + cover, paint)
    }

    // ── Ободок и тень аватара ─────────────────────────────────────────────────
    private val shadow = RadialGradient(
        0f, 0f, 1f,
        intArrayOf(black(if (dark) SHADOW_DARK else SHADOW_LIGHT), black(if (dark) SHADOW_DARK else SHADOW_LIGHT), 0x00000000),
        floatArrayOf(0f, 0.80f, 1f),
        Shader.TileMode.CLAMP
    )
    private val glassBand = RadialGradient(
        0f, 0f, 1f,
        intArrayOf(0x00FFFFFF, white(if (dark) BEZEL_DARK else BEZEL_LIGHT), white((if (dark) BEZEL_DARK else BEZEL_LIGHT) * 0.6f), 0x00FFFFFF),
        floatArrayOf(0.88f, 0.90f, 0.985f, 1f),
        Shader.TileMode.CLAMP
    )
    private val bezelRim = LinearGradient(
        -1f, -1f, 1f, 1f,
        intArrayOf(white(if (dark) RIM_LIT_DARK else RIM_LIT_LIGHT), white(if (dark) RIM_SHADE_DARK else RIM_SHADE_LIGHT), white(if (dark) RIM_BACK_DARK else RIM_BACK_LIGHT)),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP
    )
    private val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = RIM_DP * dp
    }

    /** Аватар «лежит» над фоном: тень чуть ниже, вокруг — стеклянный ободок; на такте он вздрагивает. */
    fun bezel(canvas: Canvas, center: Offset, r: Float, alpha: Float, env: Float) {
        val a = alpha.coerceIn(0f, 1f)
        // Тень: ниже центра, шире аватара
        val shadowR = r * SHADOW_SCALE
        matrix.setScale(shadowR, shadowR)
        matrix.postTranslate(center.x, center.y + r * SHADOW_DROP)
        shadow.setLocalMatrix(matrix)
        paint.shader = shadow
        paint.colorFilter = null
        paint.alpha = (a * 255f).roundToInt()
        canvas.drawCircle(center.x, center.y + r * SHADOW_DROP, shadowR, paint)
        // Ободок: от края аватара наружу, на такте — шире и светлее
        val outer = r * (BEZEL_WIDTH + BEZEL_PULSE * env)
        matrix.setScale(outer, outer)
        matrix.postTranslate(center.x, center.y)
        glassBand.setLocalMatrix(matrix)
        paint.shader = glassBand
        paint.alpha = ((a * (1f + BEZEL_GLOW * env)).coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.drawCircle(center.x, center.y, outer, paint)
        // Кромка ободка
        val rimR = outer * 0.985f
        matrix.setScale(rimR, rimR)
        matrix.postTranslate(center.x, center.y)
        bezelRim.setLocalMatrix(matrix)
        bezelPaint.shader = bezelRim
        bezelPaint.alpha = ((a * (1f + GLASS_RIM_PULSE * env)).coerceIn(0f, 1f) * 255f).roundToInt()
        canvas.drawCircle(center.x, center.y, rimR, bezelPaint)
    }

    // ── Зерно ─────────────────────────────────────────────────────────────────
    private val grainPaint = Paint().apply {
        val amp = if (dark) GRAIN_DARK else GRAIN_LIGHT
        val px = IntArray(GRAIN_PX * GRAIN_PX) { i ->
            val v = sin(i * 12.9898f + 78.233f) * 43758.547f
            val n = (v - floor(v)) * 2f - 1f
            val a = (abs(n) * amp * 255f).roundToInt().coerceIn(0, 255)
            (a shl 24) or (if (n > 0f) 0xFFFFFF else 0x000000)
        }
        val bitmap = Bitmap.createBitmap(px, GRAIN_PX, GRAIN_PX, Bitmap.Config.ARGB_8888)
        shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    fun grain(canvas: Canvas, w: Float, h: Float) {
        canvas.drawRect(0f, 0f, w, h, grainPaint)
    }

    private fun white(a: Float) = ((a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24) or 0xFFFFFF
    private fun black(a: Float) = (a.coerceIn(0f, 1f) * 255f).roundToInt() shl 24

    private companion object {
        const val LIGHT_STOPS = 10
        const val WAVE_STOPS = 22
        const val WAVE_INNER = 0.50f
        const val WAVE_PEAK = 0.78f
        const val LIGHT_REACH = 1.3f
        const val LIGHT_ALPHA_LIGHT = 0.90f
        const val LIGHT_ALPHA_DARK = 0.85f
        const val CALM_FROM = 0.62f
        const val CALM_LIGHT = 0.55f
        const val CALM_DARK = 0.50f
        const val PANES = 4
        /** Радиусы круглых форм стекла — доли ширины экрана (у «гальки», [1], своя форма). */
        val PANE_RADIUS = floatArrayOf(0.42f, 0f, 0.20f, 0.11f)
        /** Кромка стекла, ободка — в dp. */
        const val RIM_DP = 1.2f
        // Матовая заливка стекла: у края со стороны света — плотнее
        const val VEIL_TOP_LIGHT = 0.42f
        const val VEIL_BOTTOM_LIGHT = 0.14f
        const val VEIL_TOP_DARK = 0.12f
        const val VEIL_BOTTOM_DARK = 0.03f
        const val SHEEN_LIGHT = 0.38f
        const val SHEEN_DARK = 0.10f
        // Кромка: со стороны света, в середине, с обратной стороны
        const val RIM_LIT_LIGHT = 0.90f
        const val RIM_SHADE_LIGHT = 0.12f
        const val RIM_BACK_LIGHT = 0.50f
        const val RIM_LIT_DARK = 0.42f
        const val RIM_SHADE_DARK = 0.04f
        const val RIM_BACK_DARK = 0.20f
        // Тень аватара: плотность, во сколько раз шире и насколько ниже (доли радиуса)
        const val SHADOW_LIGHT = 0.10f
        const val SHADOW_DARK = 0.28f
        const val SHADOW_SCALE = 1.22f
        const val SHADOW_DROP = 0.07f
        // Ободок: внешний край — доля радиуса аватара, плотность, рост и вспышка на такте
        const val BEZEL_WIDTH = 1.12f
        const val BEZEL_LIGHT = 0.55f
        const val BEZEL_DARK = 0.16f
        const val BEZEL_PULSE = 0.05f
        const val BEZEL_GLOW = 0.6f
        const val GRAIN_PX = 64
        const val GRAIN_LIGHT = 0.012f
        const val GRAIN_DARK = 0.02f
    }
}

/** Центр колец, пока экран не сообщил, где аватар или имя, — доля высоты. */
private const val GLASS_CENTER_Y = 0.30f
/**
 * Свет, стекло и волны плывут в 1,6 раза быстрее прежнего (2.10.7; автор: «фон подложки
 * сделать живым, чтобы пятна тоже двигались»). Было: пятно проходило свой путь за
 * 25–50 с, и за обычный входящий (10–20 с) на глаз почти не двигалось.
 */
private const val GLASS_DRIFT = 1.6f
/**
 * ВОЛНЫ СВЕТА ВМЕСТО ЛИНИЙ (2.10.7). Автор, по снимку входящего: «расходящийся круг
 * при звонке менее заметным», затем — «должен быть похож на пятна на фоне, чтобы
 * картинка была органичной». Было (2.10.5): тонкая линия тоном колец — читалась
 * обводкой поверх мягкого света. Стало: волна — то же мягкое пятно света, только
 * кольцом (GlassArt.lightWave): широкая полоса без краёв (колокол поперёк, от 50 %
 * до 100 % радиуса, ярче всего на 78 %), тоном пятен по очереди, вытянутая и
 * повёрнутая, как пятна; у аватара почти круг, отойдя — овал до ±15 % и чуть
 * уплывает в сторону. Растёт и тает в прежнем такте с вибрацией.
 *
 * Сила — 0,6 от пятна: волна — заметное «дыхание» света, а не обводка.
 */
private const val GLASS_WAVE_ALPHA = 0.6f
/** Вытянутость волны: у рождения — 3 %, к краю — ещё до 12 %; меняется со временем. */
private const val GLASS_WAVE_ROUND = 0.03f
private const val GLASS_WAVE_STRETCH = 0.12f
/** Насколько волна уплывает от центра к концу пути — доли ширины и высоты экрана. */
private const val GLASS_WAVE_DRIFT_X = 0.05f
private const val GLASS_WAVE_DRIFT_Y = 0.025f
/** Четвёртое пятно (второе цвета A) — тише остальных. */
private const val GLASS_LIGHT_D_ALPHA = 0.70f
/** Ореол: радиус — доля ширины экрана; вокруг аватара — не меньше 1,8 его радиуса. */
private const val GLASS_HALO_RADIUS = 0.34f
private const val GLASS_HALO_OVER_PORTRAIT = 1.8f
/**
 * Ореол в покое — доля полной силы (меньше половины: светлый ореол не выбеливает
 * цвет вокруг аватара); на такте — растёт на 10 %.
 */
private const val GLASS_HALO_REST = 0.45f
private const val GLASS_HALO_SWELL = 0.10f
/** Кромки стекла на такте ярче на 35 %. */
private const val GLASS_RIM_PULSE = 0.35f
/** Волна рождается чуть снаружи стеклянного ободка (1,12 радиуса аватара). */
private const val GLASS_RING_BIRTH = 1.15f
/** Без аватара — от имени: начальный радиус и путь — доли ширины экрана. */
private const val GLASS_RING_START = 0.14f
private const val GLASS_RING_TRAVEL = 0.95f
private const val GLASS_RING_APPEAR = 0.10f
private const val GLASS_RING_APPEAR_PORTRAIT = 0.03f
private const val GLASS_RING_FADE = 1.7f
/** Замедление кольца к краю: 1 − (1 − p)^1,6. */
private const val GLASS_RING_EASE = 1.6f
private const val GLASS_MIN_ALPHA = 0.004f
private const val GLASS_FRAME_MS = 33L
private const val GLASS_FRAME_MS_CALM = 100L
private const val GLASS_CALM_AFTER_MS = 12_000L
private const val GLASS_CALM_SPEED = 0.6f
private const val GLASS_MAX_STEP_MS = 150L
