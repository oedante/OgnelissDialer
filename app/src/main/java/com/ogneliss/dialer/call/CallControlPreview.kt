package com.ogneliss.dialer.call

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ogneliss.dialer.R
import com.ogneliss.dialer.settings.AnswerMode
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.components.SegmentedChoice
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space

/**
 * ЖИВОЙ ПРИМЕР В «УПРАВЛЕНИИ ВЫЗОВОМ» (2.12.4, ревью: «Не заставлять звонить себе для проверки»).
 *
 * Те же ответ и отбой, что на экране вызова, с выбранными сейчас настройками: тянется, вибрирует
 * и срабатывает, только звонка нет — внизу написано, что сработало. Лёжа вертикального сдвига
 * нет, там стоит горизонтальный, — и в примере так же.
 */
@Composable
internal fun CallControlPreview(mode: AnswerMode, swapped: Boolean, slideToHangup: Boolean) {
    var shown by remember { mutableStateOf(PreviewCall.INCOMING) }
    // Сменили способ, сторону или вызов — пример начинается заново
    val example = listOf(mode, swapped, slideToHangup, shown).hashCode().toLong()
    var fired by remember(example) { mutableStateOf<Int?>(null) }
    val landscape = LocalWindowLayout.current.isShort
    Surface(color = PanelColors.panel(), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Column(
            Modifier.padding(Space.l),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)
        ) {
            SegmentedChoice(PreviewCall.entries, shown, { shown = it }, { stringResource(it.labelRes) })
            if (shown == PreviewCall.INCOMING) AnswerControls(
                onAnswer = { fired = R.string.incall_answer }, onDecline = { fired = R.string.incall_decline },
                // «Показать кнопки» запоминается на один вызов — и на один пример
                callId = example,
                slide = useSlideToAnswer(mode != AnswerMode.TAP), vertical = mode == AnswerMode.SWIPE_VERTICAL && !landscape,
                swapped = swapped
            ) else {
                val dialing = shown == PreviewCall.OUTGOING
                val label = hangupLabel(HangupTarget(), dialing)
                val end = { fired = if (dialing) R.string.incall_cancel_call else R.string.incall_hangup }
                if (useSlideToAnswer(slideToHangup)) PullToHangup(end, label, example, rememberPullState(example), dialing = dialing)
                else BigButton(label, DeclineRed, OgnelissIcons.CallEnd, onClick = end)
            }
            Text(
                fired?.let { stringResource(R.string.swipe_tuning_fired).format(stringResource(it)) }
                    ?: stringResource(R.string.settings_call_control_try),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** Что показать в примере (2.12.4): у каждого вызова свои кнопки и слова. */
private enum class PreviewCall(val labelRes: Int) {
    INCOMING(R.string.call_preview_incoming), OUTGOING(R.string.call_preview_outgoing), TALK(R.string.call_preview_talk)
}
