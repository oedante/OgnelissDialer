package com.ogneliss.dialer.call

/*
 * ЭКРАН ВЫЗОВА ЛЁЖА И НА РАСКЛАДУШКЕ «НОУТБУКОМ» (2.9.19, техдолг, этап 5): кто звонит,
 * плитки разговора, главные кнопки и сами раскладки — вынесены из InCallScreen,
 * где были блоками-лямбдами. Портретная раскладка — InCallPortrait.kt.
 */

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.*
import com.ogneliss.dialer.R
import androidx.compose.runtime.*
import android.telecom.Call
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.verticalScroll
import com.ogneliss.dialer.ui.theme.Space
import androidx.compose.foundation.rememberScrollState
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import com.ogneliss.dialer.ui.theme.CallGreen
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.*
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.ui.theme.DeclineRed
import com.ogneliss.dialer.data.NoteDisplay
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.ui.adaptive.Hinge

/**
 * Кто звонит — для раскладок «лёжа» и «ноутбук»: портрет по высоте окна, имя, оператор,
 * состояние вызова (2.9.19: был блоком identityBlock внутри InCallScreen).
 */
// trackPortrait и trackName — не модификатор самой функции, а слежение за портретом
// и именем: от них расходятся волны живого фона (AmbientFocus). Правило lint об имени
// «modifier» к ним не относится (2.9.19)
@Suppress("ModifierParameter")
@Composable
internal fun CompactCaller(
    showPortrait: Boolean,
    photoUri: String?,
    windowHeightDp: Int,
    largePortrait: Boolean,
    squarePortrait: Boolean,
    trackPortrait: Modifier,
    callerDisplay: NoteDisplay.Result,
    number: String,
    carrierLine: String?,
    simSlot: Int?,
    simName: String?,
    numberLine: String?,
    isDangerTagged: Boolean,
    operatorLine: String?,
    trackName: Modifier,
    redialSession: AutoRedial.Session?,
    state: Int,
    call: Call?,
    redialAttempt: AutoRedial.Session?,
    /** Вторая линия на удержании — плашкой (2.9.30, Б6: лёжа её не было). */
    secondary: Call? = null,
    revision: Int = 0
) {
    /*
     * Портрет и в альбомной ориентации.
     *
     * Раньше он был только в портретной: при повороте
     * телефона звонящий превращался в строку текста.
     * Меньше, чем в портретной — 96 dp против 140:
     * по высоте места вдвое меньше, и крупный портрет
     * вытеснил бы имя за край.
     */
    // Отступ только вместе с портретом: без фотографии
    // экран начинается с имени, и зазор сверху был бы
    // отступом от пустоты
    if (showPortrait) {
        // Лёжа — по высоте окна (1.5.6): 30 % высоты,
        // от 72 до 140 dp; было 88 dp на любом экране
        CallerAvatar(
            photoUri = photoUri,
            size = (windowHeightDp * if (largePortrait) 0.36f else 0.30f).dp
                .coerceIn(
                    FlowUi.callPortraitMin,
                    if (largePortrait) LANDSCAPE_PORTRAIT_MAX_LARGE else LANDSCAPE_PORTRAIT_MAX
                ),
            square = squarePortrait,
            modifier = trackPortrait
        )
        Spacer(Modifier.height(Space.m))
    }

    CallerIdentity(
        display = callerDisplay,
        number = number,
        carrierLine = carrierLine,
        simSlot = simSlot,
        simName = simName,
        numberLine = numberLine,
        danger = isDangerTagged,
        titleSize = FlowUi.callNameSizeLandscape,
        operatorLine = operatorLine,
        titleModifier = trackName
    )

    Spacer(Modifier.height(Space.s))
    if (redialSession != null) RedialStatus(redialSession) else {
        CallStatusLine(state, call)
        redialAttempt?.let { RedialAttemptLine(it) }
        secondary?.let { HoldingLineChip(it, revision, call) }
    }
}

/**
 * Плитки разговора — звук, громкая связь, клавиши, удержание (2.9.19: был блоком
 * controlsBlock внутри InCallScreen). Одни на все раскладки.
 */
@Composable
internal fun InCallControlsBlock(
    revision: Int,
    call: Call?,
    secondary: Call?,
    state: Int,
    audioState: CallAudio?,
    onManualAudioChange: () -> Unit,
    onToggleDialpad: () -> Unit
) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = Space.s, horizontal = Space.s),
        contentAlignment = Alignment.Center
    ) {
        // Возможности читаются заново на каждое событие
        // телефонии: сеть сообщает их не сразу
        val canHold = remember(revision, call) { CallManager.canHold }
        val canMerge = remember(revision, call, secondary) { CallManager.canMerge }
        val canAddCall = remember(revision, call, secondary) { CallManager.canAddCall }
        val canSwap = remember(revision, call, secondary) { CallManager.canSwap }
        val context = androidx.compose.ui.platform.LocalContext.current

        ControlsRow(
            audioState = audioState,
            onManualAudioChange = onManualAudioChange,
            onHold = { CallManager.toggleHold() },
            onDialpad = onToggleDialpad,
            onSwap = { CallManager.swapCalls() },
            onMerge = { CallManager.merge() },
            secondHeld = secondary?.let { CallDetailsCompat.state(it) } == Call.STATE_HOLDING,
            isHolding = state == Call.STATE_HOLDING,
            canHold = canHold,
            canMerge = canMerge,
            canAddCall = canAddCall,
            canSwap = canSwap,
            onAddCall = { openDialerForSecondCall(context) }
        )
    }
}

/**
 * Главные кнопки лёжа и на раскладушке: ответить и отклонить (касанием или сдвигом),
 * завершить, кнопки автодозвона; над ними — памятка о мошенниках (2.9.19: был блоком
 * mainButtons внутри InCallScreen).
 */
@Composable
internal fun CompactCallButtons(
    /** Вызов, который на экране (2.12.4): кнопки — для него, CallManager.idOf. */
    callId: Long,
    memo: ScamMemoState,
    redialSession: AutoRedial.Session?,
    state: Int,
    slideAnswer: Boolean,
    verticalAnswer: Boolean,
    landscape: Boolean,
    swapAnswer: Boolean
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      // Памятка о мошенниках (1.8.0) — над кнопками
      AnimatedVisibility(memo.visible) {
          ScamMemoCard(onDismiss = memo::dismiss, modifier = Modifier.padding(bottom = Space.m))
      }
      if (redialSession != null) {
          RedialButtons(redialSession)
      } else if (state == Call.STATE_RINGING && slideAnswer) {
          // Ответ сдвигом (1.5.8): от случайного касания
          if (verticalAnswer && !landscape) VerticalSwipeToAnswer(
              onAnswer = { CallManager.answer(callId) },
              onDecline = { CallManager.reject(callId) }, callId = callId
          ) else SlideToAnswer(
              onAnswer = { CallManager.answer(callId) },
              onDecline = { CallManager.reject(callId) }, callId = callId,
              swapped = swapAnswer
          )
      } else
      Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(Space.l, Alignment.CenterHorizontally)
      ) {
          if (state == Call.STATE_RINGING) {
              val decline: @Composable RowScope.() -> Unit = {
                  BigButton(
                      stringResource(R.string.incall_decline),
                      DeclineRed,
                      OgnelissIcons.CallEnd,
                      modifier = Modifier.weight(1f),
                      shareRow = true
                  ) {
                      CallManager.reject(callId)
                  }
              }
              val answer: @Composable RowScope.() -> Unit = {
                  BigButton(
                      stringResource(R.string.incall_answer),
                      CallGreen,
                      OgnelissIcons.Call,
                      modifier = Modifier.weight(1f),
                      shareRow = true
                  ) {
                      CallManager.answer(callId)
                  }
              }
              // «Ответить» слева (2.1.1, Prefs.swapAnswer)
              if (swapAnswer) { answer(); decline() } else { decline(); answer() }
          } else if (useSlideToAnswer(LocalSlideToHangup.current)) {
              // Отбой сдвигом (2.11.13, SlideToHangup)
              SlideToHangup(onHangup = { CallManager.hangup(callId) }, callId = callId)
          } else {
              BigButton(
                  stringResource(R.string.incall_hangup),
                  DeclineRed,
                  OgnelissIcons.CallEnd
              ) {
                  CallManager.hangup(callId)
              }
          }
      }
    }
}

/**
 * Раскладушка в положении «ноутбук»: собеседник — над сгибом, кнопки — под ним
 * (2.9.19: ветка InCallScreen). Разбор — у вызова в InCallScreen.
 */
@Composable
internal fun TabletopCallLayout(
    hinge: Hinge,
    /** Над сгибом: кто на линии или тоновый набор (2.12.4). */
    upperBlock: @Composable () -> Unit,
    /** Второй входящий, кнопки разговора, заметка (2.9.30, Б6: «ноутбуком» их не было). */
    middleBlock: @Composable ColumnScope.() -> Unit,
    mainButtons: @Composable () -> Unit
) {
    val density = LocalDensity.current
    // Сгиб — в координатах окна, а содержимое начинается ниже
    // строки состояния: вычитаем её
    val topInsetDp = with(density) {
        WindowInsets.safeDrawing.getTop(density).toDp().value
    }
    val aboveHinge = (hinge.startDp - topInsetDp).coerceAtLeast(0f).dp
    val hingeThickness = (hinge.endDp - hinge.startDp).coerceAtLeast(0f).dp

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(aboveHinge)
                .padding(FlowUi.contentPadding),
            contentAlignment = Alignment.Center
        ) {
            // Прокрутка — на случай низкой половины: четыре ряда клавиш выше имени (2.12.4)
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                upperBlock()
            }
        }

        Spacer(Modifier.height(hingeThickness))

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(FlowUi.contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = middleBlock
            )
            mainButtons()
        }
    }
}

/**
 * Лёжа: собеседник (или тоновый набор) слева, плитки и кнопки справа (2.9.19: ветка
 * InCallScreen). Разбор — у вызова в InCallScreen.
 */
@Composable
internal fun LandscapeCallLayout(
    inCall: Boolean,
    showDialpad: Boolean,
    identityBlock: @Composable () -> Unit,
    dtmfBlock: @Composable () -> Unit,
    /**
     * Второй входящий, конференция, кнопки разговора, заметка, ответ сообщением (2.9.30, Б6).
     * Было — только кнопки разговора, и только во время разговора.
     */
    middleBlock: @Composable ColumnScope.() -> Unit,
    mainButtons: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxSize().padding(FlowUi.contentPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showDialpad && inCall) dtmfBlock() else identityBlock()
        }
        Spacer(Modifier.width(FlowUi.contentPadding))
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = middleBlock
            )
            mainButtons()
        }
    }
}

/** Портрет лёжа — не крупнее 140 dp: по высоте места вдвое меньше (1.5.6). */
private val LANDSCAPE_PORTRAIT_MAX = 140.dp
private val LANDSCAPE_PORTRAIT_MAX_LARGE = 170.dp
