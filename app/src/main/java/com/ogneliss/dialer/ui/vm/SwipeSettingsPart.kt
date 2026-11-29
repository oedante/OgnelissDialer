package com.ogneliss.dialer.ui.vm

import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.settings.Prefs
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.settings.SwipeTuning

/**
 * СВАЙПЫ: ДЕЙСТВИЯ И ЧУВСТВИТЕЛЬНОСТЬ (вынесено из DialerViewModel в 2.9.17,
 * техдолг, этап 4). Основное действие, дополнительные (кнопками при длинном
 * движении) — у журнала и у раздела SMS; насколько тянуть строку.
 */
interface SwipeSettings {
    val swipeRight: StateFlow<com.ogneliss.dialer.settings.SwipeAction>
    val swipeLeft: StateFlow<com.ogneliss.dialer.settings.SwipeAction>
    val swipeTuning: StateFlow<com.ogneliss.dialer.settings.SwipeTuning>
    fun setSwipeTuning(tuning: com.ogneliss.dialer.settings.SwipeTuning): Job
    fun resetSwipeTuning(): Job
    val swipeRightExtra: StateFlow<List<com.ogneliss.dialer.settings.SwipeAction>>
    val swipeLeftExtra: StateFlow<List<com.ogneliss.dialer.settings.SwipeAction>>
    fun setSwipeExtra(isRight: Boolean, actions: List<com.ogneliss.dialer.settings.SwipeAction>): Job
    val smsSwipeRightExtra: StateFlow<List<com.ogneliss.dialer.settings.SwipeAction>>
    val smsSwipeLeftExtra: StateFlow<List<com.ogneliss.dialer.settings.SwipeAction>>
    /** Дополнительные действия свайпа по ключу настройки: журнал или SMS. */
    fun swipeExtraOf(settingKey: String): StateFlow<List<com.ogneliss.dialer.settings.SwipeAction>>
    fun setSwipeExtraFor(settingKey: String, actions: List<com.ogneliss.dialer.settings.SwipeAction>): Job
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class SwipeSettingsPart @Inject constructor(
    private val prefs: Prefs,
    ctx: VmContext
) : VmPart(ctx), SwipeSettings {
    override val swipeRight = prefs.swipeRight.stateIn(viewModelScope, SharingStarted.Eagerly, SwipeAction.CALL)
    override val swipeLeft = prefs.swipeLeft.stateIn(viewModelScope, SharingStarted.Eagerly, SwipeAction.SMS)

    /**
     * Дополнительные действия свайпа.
     *
     * Основное срабатывает сразу, дополнительные показываются кнопками
     * при более длинном движении: быстрый путь остаётся быстрым,
     * а выбор — доступным.
     */
    /** Параметры чувствительности свайпа. */
    override val swipeTuning = prefs.swipeTuning
        .stateIn(viewModelScope, SharingStarted.Eagerly, SwipeTuning.DEFAULT)

    override fun setSwipeTuning(tuning: SwipeTuning) = viewModelScope.launch {
        prefs.setSwipeTuning(tuning)
    }

    override fun resetSwipeTuning() = viewModelScope.launch { prefs.resetSwipeTuning() }

    override val swipeRightExtra = prefs.swipeRightExtra
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    override val swipeLeftExtra = prefs.swipeLeftExtra
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    override fun setSwipeExtra(isRight: Boolean, actions: List<SwipeAction>) = viewModelScope.launch {
        if (isRight) prefs.setSwipeRightExtra(actions) else prefs.setSwipeLeftExtra(actions)
    }

    /*
     * СВАЙПЫ РАЗДЕЛА «SMS» (2.1.0) — свои, отдельно от журнала (разбор
     * в Prefs.smsSwipeRight). Основное действие — в SettingsState
     * (smsSwipeRight / smsSwipeLeft), дополнительные — здесь.
     */
    override val smsSwipeRightExtra = prefs.smsSwipeRightExtra
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    override val smsSwipeLeftExtra = prefs.smsSwipeLeftExtra
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Дополнительные действия свайпа по ключу настройки: журнал или SMS. */
    override fun swipeExtraOf(settingKey: String): StateFlow<List<SwipeAction>> = when (settingKey) {
        "swipe_right" -> swipeRightExtra
        "swipe_left" -> swipeLeftExtra
        "sms_swipe_right" -> smsSwipeRightExtra
        else -> smsSwipeLeftExtra
    }

    override fun setSwipeExtraFor(settingKey: String, actions: List<SwipeAction>) = viewModelScope.launch {
        when (settingKey) {
            "swipe_right" -> prefs.setSwipeRightExtra(actions)
            "swipe_left" -> prefs.setSwipeLeftExtra(actions)
            "sms_swipe_right" -> prefs.setSmsSwipeRightExtra(actions)
            "sms_swipe_left" -> prefs.setSmsSwipeLeftExtra(actions)
        }
    }
}
