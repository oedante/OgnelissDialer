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
    var fired by remember { mutableStateOf<Int?>(null) }
    val landscape = LocalWindowLayout.current.isShort
    Surface(color = PanelColors.panel(), shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Column(
            Modifier.padding(Space.l),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)
        ) {
            AnswerControls(
                onAnswer = { fired = R.string.incall_answer }, onDecline = { fired = R.string.incall_decline },
                // Сменили настройку — пример начинается заново: «Показать кнопки» в нём не запоминается
                callId = mode.ordinal.toLong(),
                slide = useSlideToAnswer(mode != AnswerMode.TAP), vertical = mode == AnswerMode.SWIPE_VERTICAL && !landscape,
                swapped = swapped
            )
            if (useSlideToAnswer(slideToHangup)) SlideToHangup(onHangup = { fired = R.string.incall_hangup })
            else BigButton(stringResource(R.string.incall_hangup), DeclineRed, OgnelissIcons.CallEnd) { fired = R.string.incall_hangup }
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
