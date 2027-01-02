package com.ogneliss.dialer.call

import com.ogneliss.dialer.settings.SwitchSetting
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.AnswerMode
import com.ogneliss.dialer.settings.AvatarScope
import com.ogneliss.dialer.settings.CallPhotoSize
import com.ogneliss.dialer.settings.CallPhotoStyle
import com.ogneliss.dialer.settings.CarrierInfoMode
import com.ogneliss.dialer.settings.ContactNameFormat
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.ThemeLook
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.settings.UiScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ЭКРАН ВЫЗОВА — СРАЗУ В СВОЁМ ВИДЕ (2.9.7).
 *
 * Письмо пользователя, 24.11.2026: «экран текущего вызова открывается
 * с мельканием классической темы, а потом переходит в цвет, выбранный для
 * экрана вызова».
 *
 * ── Что было не так ────────────────────────────────────────────────────────
 * Экран вызова читал два десятка настроек вида потоками с начальными
 * значениями (collectAsStateWithLifecycle(initialValue = …)). Первый кадр
 * рисуется до того, как поток отдаст сохранённое значение, — то есть
 * со значениями по умолчанию: тема «Как в системе», облик «Классический»,
 * живой фон в тонах темы, без своего снимка. Через кадр-другой приходили
 * настоящие — и экран перекрашивался у человека на глазах. При холодном
 * запуске (входящий разбудил приложение) настройки читаются с диска,
 * и «чужой» вид держался заметно дольше. Свой снимок фона вдобавок
 * раскодировался уже после первого кадра — до него был виден живой фон.
 *
 * ── Как теперь ─────────────────────────────────────────────────────────────
 * Активность до setContent читает снимок настроек вида ([read]) и, если
 * у этого направления вызова свой фон, раскодирует его. Эти значения — начальные
 * у потоков: первый кадр сразу в своём виде, а дальше всё меняется живьём,
 * как раньше (настройку меняют, пока экран открыт).
 *
 * Ждать дольше [PREFS_BUDGET_MS] нельзя: это главный
 * поток, а звонок должен появиться сразу. Не успели — как было, значения
 * по умолчанию и снимок после первого кадра; строка в журнале. Обычно
 * настройки уже в памяти (их читала служба вызовов) и чтение занимает
 * миллисекунды, снимок экрана раскодируется за десятки.
 */
internal data class CallScreenStart(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val uiScale: UiScale = UiScale.DEFAULT,
    val fontScale: Float = 1f,
    val themeLook: ThemeLook = ThemeLook(),
    val buttonLabels: Boolean = true,
    val callAnimation: Boolean = true,
    val ambientStyle: AmbientStyle = AmbientStyle.DEFAULT,
    /** null — настройка не прочитана: фото не показывается ни так, ни так (как раньше). */
    val callPhotoStyle: CallPhotoStyle? = null,
    val callPhotoSize: CallPhotoSize = CallPhotoSize.LARGE,
    val hideContactNumber: Boolean = false,
    val statusLabels: Boolean = true,
    val callBgIncoming: Long = 0L,
    val callBgOutgoing: Long = 0L,
    val avatarNoPhoto: Long = 0L,
    val avatarUnknown: Long = 0L,
    val avatarScope: AvatarScope = AvatarScope.EVERYWHERE,
    val answerMode: AnswerMode = AnswerMode.TAP,
    val swapAnswer: Boolean = false,
    /** Отбой сдвигом (2.12.4): было — первый кадр с кнопкой, и касание по ней завершало вызов. */
    val slideToHangup: Boolean = false,
    val nameFormat: ContactNameFormat = ContactNameFormat.GIVEN_FIRST,
    val carrierInfo: CarrierInfoMode = CarrierInfoMode.UNKNOWN_ONLY,
    val scamMemo: Boolean = true,
    /** Свой фон того направления, что на экране первым; null — нет или не успели. */
    val background: StartBackground? = null
) {
    companion object {
        private const val TAG = "CallScreenStart"

        /**
         * Сколько первый кадр ждёт настройки и свой фон — вместе. Было: по 250 мс на каждое,
         * до полусекунды без кнопок (2.12.4, ревью 16). Сначала настройки: от них зависит, где
         * «Ответить» и сдвигом ли отбой. Фону — остаток; не успел — появится на открытом экране.
         */
        const val PREFS_BUDGET_MS = 250L

        /** Прочитанное заранее, пока система открывает экран (2.12.4); берётся один раз. */
        private class Prepared(val incoming: Boolean, val base: Deferred<CallScreenStart>, val background: Deferred<StartBackground?>)

        private val prepared = java.util.concurrent.atomic.AtomicReference<Prepared?>(null)

        /** Вызов появился: читать вид экрана и фон, не дожидаясь самого экрана. */
        fun prepare(context: Context, prefs: Prefs, incoming: Boolean, scope: CoroutineScope) {
            val base = scope.async(Dispatchers.Default) {
                runCatching { readPrefs(prefs) }.getOrElse { Logger.w(TAG, "Call look not prepared", it); CallScreenStart() }
            }
            val background = scope.async(Dispatchers.Default) {
                runCatching { preloadBackground(context, base.await(), incoming) }.getOrNull()
            }
            prepared.set(Prepared(incoming, base, background))
        }

        /** Вызовов больше нет: снимок фона в памяти не держим. */
        fun forget() = prepared.set(null)

        /**
         * Снимок до первого кадра. [incoming] — направление вызова на экране:
         * какой свой фон раскодировать заранее; null — не раскодировать.
         */
        fun read(
            context: Context,
            prefs: Prefs,
            incoming: Boolean?,
            /**
             * Сколько ждать настроек (2.9.27). Экраны вызова — всегда [PREFS_BUDGET_MS]; тесты, которые
             * проверяют значения, а не скорость, дают запас: на загруженной машине CI 250 мс однажды
             * не хватило (CallScreenStartTest, 2.9.24), и пришли значения по умолчанию.
             */
            prefsBudgetMs: Long = PREFS_BUDGET_MS
        ): CallScreenStart = runBlocking {
            val started = System.nanoTime()
            val ready = prepared.getAndSet(null)?.takeIf { it.incoming == incoming }
            val base = withTimeoutOrNull(prefsBudgetMs) {
                runCatching { ready?.base?.await() ?: readPrefs(prefs) }
                    .onFailure { Logger.w(TAG, "Настройки вида не прочитаны", it) }
                    .getOrNull()
            }
            if (base == null) {
                Logger.i(TAG, "Настройки вида не успели за $prefsBudgetMs мс — первый кадр по умолчанию")
                return@runBlocking CallScreenStart()
            }
            val background = if (incoming == null) null else {
                // Хотя бы миллисекунда: готовый снимок отдаётся и без остатка
                val left = (prefsBudgetMs - (System.nanoTime() - started) / 1_000_000).coerceAtLeast(1)
                withTimeoutOrNull(left) { if (ready != null) ready.background.await() else preloadBackground(context, base, incoming) }
                    .also { if (it == null && (if (incoming) base.callBgIncoming else base.callBgOutgoing) > 0L) Logger.i(TAG, "Call background not ready for the first frame") }
            }
            val ms = (System.nanoTime() - started) / 1_000_000
            Logger.d(TAG, "Вид экрана вызова прочитан за $ms мс, свой фон — ${if (background != null) "да" else "нет"}")
            base.copy(background = background)
        }

        private suspend fun readPrefs(prefs: Prefs) = CallScreenStart(
            theme = prefs.theme.first(),
            dynamicColor = prefs.flow(SwitchSetting.DYNAMIC_COLOR).first(),
            uiScale = prefs.uiScale.first(),
            fontScale = prefs.fontScale.first(),
            themeLook = prefs.themeLook.first(),
            buttonLabels = prefs.flow(SwitchSetting.BUTTON_LABELS).first(),
            callAnimation = prefs.flow(SwitchSetting.CALL_ANIMATION).first(),
            ambientStyle = prefs.callAmbientStyle.first(),
            callPhotoStyle = prefs.callPhotoStyle.first(),
            callPhotoSize = prefs.callPhotoSize.first(),
            hideContactNumber = prefs.flow(SwitchSetting.CALL_HIDE_CONTACT_NUMBER).first(),
            statusLabels = prefs.flow(SwitchSetting.CALL_STATUS_LABELS).first(),
            callBgIncoming = prefs.callBgIncoming.first(),
            callBgOutgoing = prefs.callBgOutgoing.first(),
            avatarNoPhoto = prefs.avatarNoPhoto.first(),
            avatarUnknown = prefs.avatarUnknown.first(),
            avatarScope = prefs.avatarScope.first(),
            answerMode = prefs.answerMode.first(),
            swapAnswer = prefs.flow(SwitchSetting.SWAP_ANSWER).first(),
            slideToHangup = prefs.flow(SwitchSetting.SLIDE_TO_HANGUP).first(),
            nameFormat = prefs.contactNameFormat.first(),
            carrierInfo = prefs.carrierInfo.first(),
            scamMemo = prefs.flow(SwitchSetting.SCAM_MEMO).first()
        )

        /** Свой снимок фона заранее; в высоком контрасте своего фона нет (InCallActivity). */
        private suspend fun preloadBackground(context: Context, base: CallScreenStart, incoming: Boolean): StartBackground? {
            val kind = if (incoming) CallBackgrounds.Kind.INCOMING else CallBackgrounds.Kind.OUTGOING
            val mark = if (incoming) base.callBgIncoming else base.callBgOutgoing
            if (mark <= 0L || com.ogneliss.dialer.ui.theme.SystemContrast.applies(
                    base.theme,
                    com.ogneliss.dialer.ui.theme.wallpaperColors(base.dynamicColor),
                    com.ogneliss.dialer.ui.theme.SystemContrast.systemHigh(context)
                )
            ) return null
            return loadCustomCallBackground(context, kind)?.let { StartBackground(kind, mark, it) }
        }
    }
}

/** Свой снимок фона, раскодированный до первого кадра: для какого направления и какой версии. */
internal class StartBackground(
    val kind: CallBackgrounds.Kind,
    /** Отметка снимка (Prefs.callBgIncoming/Outgoing): сменили снимок — заготовка не годится. */
    val mark: Long,
    val image: CustomCallBackground
)

/** Заготовка своего фона для rememberCustomCallBackground; null — нет. */
internal val LocalStartBackground = staticCompositionLocalOf<StartBackground?> { null }
