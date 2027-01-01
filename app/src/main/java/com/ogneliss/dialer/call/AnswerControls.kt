package com.ogneliss.dialer.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.theme.CallGreen
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.foundation.layout.Box
import com.ogneliss.dialer.ui.components.appearOn
import com.ogneliss.dialer.ui.theme.Space

/**
 * ОТВЕТИТЬ И ОТКЛОНИТЬ — ОДНИ НА ВСЕ РАСКЛАДКИ, ПСЕВДОЗВОНОК И ПРИМЕР В НАСТРОЙКАХ (2.12.4).
 * Было три копии: стоя, лёжа и в псевдозвонке.
 *
 * «Ответить» больше не увеличивается и не уменьшается без остановки: кнопка не уходит из-под
 * пальца. Зовёт волна вокруг неё ([callWave]).
 *
 * Кругами ([slide], PullToAnswer) — коснулись и не потянули, под ними встаёт «Показать кнопки»:
 * на этот вызов будут кнопки. Касание меняет только способ, сам вызов оно не трогает.
 */
@Composable
internal fun AnswerControls(
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    /** Чей это вызов — CallManager.idOf. */
    callId: Long,
    slide: Boolean,
    vertical: Boolean,
    /** «Ответить» слева (2.1.1, Prefs.swapAnswer). */
    swapped: Boolean,
    modifier: Modifier = Modifier
) {
    var asButtons by rememberShownButtons(callId)
    if (slide && !asButtons) {
        val pull = rememberPullState(callId)
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            if (vertical) VerticalSwipeToAnswer(onAnswer, onDecline, callId, onTap = { pull.tapped = true })
            else PullToAnswer(onAnswer, onDecline, callId, pull, swapped = swapped)
            ShowButtons(R.string.incall_show_buttons, pull) { asButtons = true }
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.l, Alignment.CenterHorizontally)) {
        val decline: @Composable RowScope.() -> Unit = {
            BigButton(
                stringResource(R.string.incall_decline), DeclineRed, OgnelissIcons.CallEnd,
                modifier = Modifier.weight(1f), shareRow = true, onClick = onDecline
            )
        }
        val answer: @Composable RowScope.() -> Unit = {
            BigButton(
                stringResource(R.string.incall_answer), CallGreen, OgnelissIcons.Call,
                modifier = Modifier.weight(1f).callWave(rememberCallWave(callId), CallGreen), shareRow = true, onClick = onAnswer
            )
        }
        if (swapped) { answer(); decline() } else { decline(); answer() }
    }
}

/** Кнопки вместо сдвига — на один вызов: поворот переживает, следующий звонок снова по настройке. */
@Composable
internal fun rememberShownButtons(callId: Long): MutableState<Boolean> = rememberSaveable(callId) { mutableStateOf(false) }

/**
 * «Показать кнопки» — когда коснулись и не потянули (2.12.4): человек ждал кнопку. Место занято
 * всегда, иначе круги уехали бы из-под пальца; пока не нужна, её нет и для TalkBack.
 */
@Composable
internal fun ShowButtons(textRes: Int, state: PullState, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (state.tapped) TextButton(onClick = onClick, colors = callTextButtonColors(), modifier = Modifier.heightIn(min = 48.dp).appearOn(Unit)) {
            Text(stringResource(textRes))
        }
    }
}
