package com.ogneliss.dialer.call

/*
 * Вторая линия: второй входящий во время разговора, конференция и её участники,
 * «Добавить вызов» (2.9.19, техдолг, этап 5: вынесено из InCallActivity.kt).
 */

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.animateContentSize
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.appearOn
import com.ogneliss.dialer.ui.theme.danger
import androidx.compose.ui.semantics.contentDescription
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.concurrency.suspendRunCatching
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextOverflow
import android.telecom.Call
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * Открыть набор номера для второго вызова, не завершая текущий.
 *
 * Приложение запускается с флагом «открыть клавиатуру»: человек пришёл
 * набирать номер, а не смотреть журнал. Дальше всё обычным путём —
 * набранный номер уходит в систему, и Telecom сам ставит текущий вызов
 * на удержание (мы проверили заранее, что сеть это умеет, — иначе
 * плитки не было бы).
 *
 * Экран вызова при этом не закрывается: он вернётся, как только
 * новый вызов начнётся.
 */
internal fun openDialerForSecondCall(context: android.content.Context) {
    runCatching {
        context.startActivity(
            android.content.Intent(context, com.ogneliss.dialer.MainActivity::class.java)
                .putExtra(com.ogneliss.dialer.MainActivity.EXTRA_OPEN_DIALPAD, true)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure { Logger.w("InCall", "Не удалось открыть набор для второго вызова", it) }
}

/** Имя по номеру из книги, иначе номер — для плашек второго вызова и участников. */
@Composable
private fun rememberCallerLabel(
    /** Номер вызова как есть; пусто — скрыт. */
    raw: String,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository
): String {
    val fallback = if (raw.isBlank()) stringResource(R.string.incall_hidden_number)
    else PhoneFormatter.format(raw)

    // key (2.12.4): у нового номера прежнее имя не висит, пока ищется своё
    val name by key(raw) { produceState<String?>(null, raw) {
        value = if (raw.isBlank()) null
        else suspendRunCatching { contactsRepo.lookupByNumber(raw) }.getOrNull()
    } }
    return name?.takeIf { it.isNotBlank() } ?: fallback
}

/** «SIM 2 · Билайн» вызова по его CallManager.idOf; null — карта одна или не известна. Задаёт InCallActivity. */
internal val LocalLineSim = staticCompositionLocalOf<suspend (Long) -> String?> { { null } }

/** Карта линии (2.12.4, ревью 08): у второй она своя, а на экране стояла только карта текущей. */
@Composable
internal fun rememberLineSim(callId: Long): String? {
    val read = LocalLineSim.current
    return key(callId) { produceState<String?>(null, callId) { value = read(callId) } }.value
}

/**
 * ПЛАШКА ВТОРОГО ВХОДЯЩЕГО.
 *
 * Три кнопки, а не две: при втором звонке выбор не «ответить или нет»,
 * а «что станет с тем, с кем говорю сейчас». Удержание — первым,
 * как в системном приложении: это самый частый и самый безопасный
 * выбор — никого не теряешь.
 */
@Composable
internal fun WaitingCallBanner(
    call: Call,
    /** С кем говорим сейчас — для вопроса перед разрывом (2.12.4). */
    currentId: Long,
    currentName: String,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository,
    /**
     * Текущий можно удержать (2.4.3). Нельзя — остаётся «Завершить
     * и ответить», а «Ответить и удержать» не показывается: Telecom всё
     * равно завершил бы неудерживаемый вызов (CallLines.waitingAnswer).
     */
    holdPossible: Boolean,
    /** «Завершить текущий и ответить»: оба вызова — те, что были на экране (2.12.4). */
    onEndAndAnswer: () -> Unit,
    onReplyWithText: () -> Unit
) {
    val raw = call.details?.handle?.schemeSpecificPart.orEmpty()
    val found = rememberCallerLabel(raw, contactsRepo)
    // Тёзки (2.12.4): «Анна» звонит, пока говоришь с «Анной», — различают последние цифры
    val label = if (found != currentName) found else CallScreenRules.tellApart(
        found, raw, remember(currentId) { CallManager.byId(currentId)?.details?.handle?.schemeSpecificPart.orEmpty() }
    )
    val sim = rememberLineSim(CallManager.idOf(call))
    /*
     * ПЕРЕД РАЗРЫВОМ — ВОПРОС (2.12.4, ревью 03). Удержать нельзя — ответ стоит текущего
     * разговора, и одного касания для этого мало. Сменился кто-то из двоих или удержание
     * вернулось — вопрос закрывается: он был о другом. Удержание есть — «Завершить» выбрали
     * рядом с «Удержать» сознательно, там без вопроса.
     */
    var confirmEnd by remember(call, currentId, holdPossible) { mutableStateOf(false) }
    if (confirmEnd) com.ogneliss.dialer.ui.components.ConfirmDialog(
        title = stringResource(R.string.incall_end_answer_title),
        text = stringResource(R.string.incall_end_answer_text).format(currentName, label),
        confirm = stringResource(R.string.incall_end_answer_confirm),
        onConfirm = {
            confirmEnd = false
            onEndAndAnswer()
        },
        onDismiss = { confirmEnd = false },
        destructive = true
    )

    /*
     * ПЛАШКА ПОЯВИЛАСЬ ПОД ПАЛЬЦЕМ (2.12.4). Её нижняя кнопка — «Завершить текущий и ответить» —
     * встаёт туда, где только что были «Удержать» и «Добавить вызов». Полсекунды она молчит.
     */
    val shownAt = remember(call) { android.os.SystemClock.uptimeMillis() }
    fun fresh(action: () -> Unit): () -> Unit = { if (!CallScreenRules.isStale(shownAt)) action() }
    // Видно 48 dp, а не 40 в зоне касания 48: рядом — решение о чужом разговоре
    val line = Modifier.fillMaxWidth().heightIn(min = 48.dp)

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        // В нижней панели — цвет клавиши (1.4.0): secondaryContainer
        // в светлой теме совпадал с панелью по яркости. «Второй вызов» —
        // синим заголовком: событие видно и без цветной заливки
        color = PanelColors.key(),
        // Над живым фоном — тень и ободок (1.6.0)
        // Проявляется сразу рабочей (2.12.4): кнопки под ней при этом стоят
        modifier = Modifier
            .appearOn(CallManager.idOf(call), scaleFrom = 0.96f)
            .fillMaxWidth()
            .ambientEdge(
                LocalControlsOnAmbient.current,
                MaterialTheme.shapes.extraLarge,
                MaterialTheme.colorScheme.outlineVariant
            )
    ) {
        Column(Modifier.padding(Space.l)) {
            Text(
                listOfNotNull(stringResource(R.string.incall_waiting_title), sim).joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Кого удержит или завершит ответ (2.12.4): портрет текущего бывает выше и скрыт
            Text(
                stringResource(R.string.incall_waiting_current, currentName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Две строки: по-немецки номер терял последние цифры — те, что различают
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(Space.m))

            /*
             * Зелёная — только у ответа, который никого не теряет (2.12.4). Было: удержать
             * нельзя — зелёной становилась «Завершить текущий и ответить», и привычное
             * «зелёная = ответить» обрывало разговор. Теперь — причина словами и обычная кнопка.
             */
            if (!holdPossible) Text(
                stringResource(R.string.incall_waiting_no_hold),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else Button(
                onClick = fresh { CallManager.answerWaitingHoldCurrent(call) },
                colors = ButtonDefaults.buttonColors(containerColor = LocalCallInks.current.answer, contentColor = LocalCallInks.current.on(LocalCallInks.current.answer)),
                modifier = line
            ) {
                Text(stringResource(R.string.incall_waiting_hold_answer), textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(Space.s))

            /*
             * Столбцом во всю ширину (2.9.29, этап 7, обзор окон А6): в ряду из двух кнопок
             * «Завершить текущий и ответить» обрезалось до «Завершить / текущий и», а ряд
             * выходил неровным (снимок incall_waiting).
             */
            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedButton(
                    onClick = fresh { CallManager.reject(CallManager.idOf(call)) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.danger),
                    modifier = line
                ) { Text(stringResource(R.string.incall_decline)) }
                // Последней (2.12.4): единственная, что обрывает разговор
                OutlinedButton(
                    onClick = fresh { if (holdPossible) onEndAndAnswer() else confirmEnd = true },
                    modifier = line
                ) {
                    Text(
                        stringResource(R.string.incall_waiting_end_answer),
                        textAlign = TextAlign.Center
                    )
                }
            }
            /*
             * 2.1.0: отклонить второй входящий с текстом. Было: кнопка
             * «Отклонить с сообщением» показывалась только у единственного
             * звонящего вызова. Стало: и здесь — именно для этого вызова.
             */
            if (QuickReply.isAvailable(CallManager.idOf(call))) {
                TextButton(onClick = fresh(onReplyWithText), modifier = line) {
                    Text(stringResource(R.string.quick_reply_action), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/**
 * УЧАСТНИКИ КОНФЕРЕНЦИИ.
 *
 * Кнопки у участника — только те, что сеть разрешила: «отключить»
 * без разрешения на части сетей кладёт трубку всей конференции,
 * а «поговорить отдельно» без разрешения просто ничего не делает.
 */
@Composable
internal fun ConferencePanel(
    participants: List<Call>,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        // Лежит в нижней панели: цвет клавиши, а не панели — иначе сливался бы
        color = PanelColors.key(),
        // Над живым фоном — тень и ободок (1.6.0)
        modifier = Modifier
            .fillMaxWidth()
            .ambientEdge(
                LocalControlsOnAmbient.current,
                MaterialTheme.shapes.extraLarge,
                MaterialTheme.colorScheme.outlineVariant
            )
    ) {
        // Кто-то вышел — строки смыкаются (2.12.4)
        Column(Modifier.animateContentSize(Motion.move(IntSize.VisibilityThreshold)).padding(vertical = Space.s)) {
            Text(
                stringResource(R.string.incall_conference_title, participants.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s)
            )

            // Много участников — прокручивается список, а не весь экран (2.12.4): половина
            // четвёртой строки видна, понятно, что есть ещё
            Column(Modifier.heightIn(max = PARTICIPANT_ROW * 3.5f).verticalScroll(rememberScrollState())) {
            // Строка — за своим участником (2.12.4, ревью 06): вышел один — имя и кнопки
            // следующего не достаются его строке. И TalkBack называет, кого отключить
            participants.forEach { child -> key(CallManager.idOf(child)) {
                val label = rememberCallerLabel(child.details?.handle?.schemeSpecificPart.orEmpty(), contactsRepo)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = PARTICIPANT_ROW)
                        .padding(start = Space.l, end = Space.xs)
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (CallManager.canSplitParticipant(child)) {
                        IconButton(onClick = { CallManager.splitParticipant(child) }) {
                            Icon(
                                OgnelissIcons.CallSplit,
                                contentDescription = stringResource(R.string.incall_conference_split).format(label)
                            )
                        }
                    }

                    if (CallManager.canDropParticipant(child)) {
                        IconButton(onClick = { CallManager.dropParticipant(child) }) {
                            Icon(
                                OgnelissIcons.CallEnd,
                                contentDescription = stringResource(R.string.incall_conference_drop).format(label),
                                tint = MaterialTheme.colorScheme.danger
                            )
                        }
                    }
                }
            } }
            }
        }
    }
}

/** Строка участника конференции. */
private val PARTICIPANT_ROW = 56.dp
