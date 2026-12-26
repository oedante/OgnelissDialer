package com.ogneliss.dialer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import androidx.navigation.compose.currentBackStackEntryAsState
import com.ogneliss.dialer.ui.theme.PanelColors
import com.ogneliss.dialer.ui.components.MainSection
import androidx.navigation.NavHostController
import com.ogneliss.dialer.sms.SmsHealth

/**
 * ПОЛОСЫ НАД ЭКРАНАМИ (2.1.0; вынесены из RootScreen в 2.9.16, техдолг, этап 3):
 * «Вернуться к вызову», «сделать телефоном по умолчанию», «телефон не дал показать
 * экран вызова», беда приёма SMS. Стоят над навигацией, на любом экране.
 *
 * @return показана ли хоть одна: тогда экранам под ними отступ под строку
 *   состояния не нужен — его уже взяла верхняя полоса.
 */
@Composable
internal fun rootTopStrips(
    nav: NavHostController,
    isDefaultDialer: Boolean,
    onRequestDefault: () -> Boolean,
    onOpenSystemSettings: () -> Unit,
    smsProblem: SmsHealth.Problem?
): Boolean {
    val context = LocalContext.current
    /*
     * «ВЕРНУТЬСЯ К ВЫЗОВУ» (2.1.0). Было: ушёл с экрана вызова во время
     * разговора — вернуться можно было только из шторки. Стало: пока
     * идёт, удержан, набирается или звонит вызов, сверху — зелёная полоса,
     * касание открывает экран вызова. Вызовов нет — полосы нет.
     */
    val liveCalls by com.ogneliss.dialer.call.CallManager.calls.collectAsStateWithLifecycle()
    val callRevision by com.ogneliss.dialer.call.CallManager.revision.collectAsStateWithLifecycle()
    val callToReturn = remember(liveCalls, callRevision) {
        liveCalls.any {
            com.ogneliss.dialer.call.CallScreenRules.returnable(
                com.ogneliss.dialer.call.CallDetailsCompat.state(it), it.parent != null
            )
        }
    }
    /*
     * «Телефон не дал показать экран вызова» (1.8.1) — после входящего,
     * у которого экран вызова так и не появился (IncomingScreen.checkShown).
     * Подсказка — тому, у кого действительно не работает, а не каждому.
     */
    val incomingBlocked by remember {
        com.ogneliss.dialer.util.IncomingCallAccess.blockedNotice(context)
    }.collectAsStateWithLifecycle()
    val blockedShown = isDefaultDialer && incomingBlocked == true
    /*
     * Под строку состояния отступает только верхняя полоса (2.1.0):
     * было — каждая сама, и две полосы подряд давали двойной отступ,
     * а экраны под полосой «не дал показать» отступали ещё раз.
     */
    if (callToReturn) {
        ReturnToCallStrip(padTop = true) {
            runCatching {
                context.startActivity(
                    android.content.Intent(context, com.ogneliss.dialer.call.InCallActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
    /*
     * ПОЛОСУ РОЛИ МОЖНО ЗАКРЫТЬ (2.11.13, форум: «как убрать надпись „Без этой
     * роли…“ — хочу набор и журнал здесь, а экран вызова и звонилку — системные,
     * с записью»). Крестик прячет её насовсем: стать телефоном по умолчанию
     * можно в «Настройки → Приложения по умолчанию». Стал телефоном — отметка
     * снимается: если роль потом уйдёт, полоса напомнит снова.
     */
    val rolePrefs = remember(context) {
        context.getSharedPreferences(ROLE_BANNER_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var roleBannerHidden by remember { mutableStateOf(rolePrefs.getBoolean(KEY_ROLE_BANNER_HIDDEN, false)) }
    LaunchedEffect(isDefaultDialer) {
        if (isDefaultDialer && roleBannerHidden) {
            roleBannerHidden = false
            rolePrefs.edit().remove(KEY_ROLE_BANNER_HIDDEN).apply()
        }
    }
    val roleShown = !isDefaultDialer && !roleBannerHidden
    if (roleShown) {
        // Окно роли не открылось — сразу «Приложения по умолчанию», без
        // объяснений (2.1.0, правило автора «выполнить, а не объяснять»)
        DefaultDialerBanner(
            padTop = !callToReturn,
            onRequest = { if (!onRequestDefault()) onOpenSystemSettings() },
            onDismiss = {
                roleBannerHidden = true
                rolePrefs.edit().putBoolean(KEY_ROLE_BANNER_HIDDEN, true).apply()
            }
        )
    }
    if (blockedShown) {
        IncomingBlockedBanner(
            padTop = !callToReturn && isDefaultDialer,
            onFix = {
                com.ogneliss.dialer.util.IncomingCallAccess.dismissNotice(context)
                com.ogneliss.dialer.util.IncomingCallAccess.open(context)
            },
            onDismiss = { com.ogneliss.dialer.util.IncomingCallAccess.dismissNotice(context) }
        )
    }
    // В разделе SMS полоса стоит в самом списке — здесь не дублируем
    val stripRoute by nav.currentBackStackEntryAsState()
    val smsStripShown = smsProblem != null &&
        stripRoute?.destination?.route != MainSection.MESSAGES.route
    if (smsStripShown) smsProblem.let { problem ->
        Box(Modifier.statusBarSpace(!callToReturn && !roleShown && !blockedShown)) {
            com.ogneliss.dialer.ui.conversation.SmsProblemStrip(problem) {
                com.ogneliss.dialer.sms.SmsHealth.fix(context, problem)
            }
        }
    }
    val topStripShown = callToReturn || roleShown || blockedShown || smsStripShown
    return topStripShown
}


/**
 * «Телефон не дал показать экран вызова» (1.8.1): тем же видом, что
 * приглашение стать телефоном по умолчанию, — с кнопкой на нужный экран
 * прошивки и крестиком.
 *
 * 2.11.12 (форум, Honor 20: «все разрешения даны»): второй строкой — что именно
 * включить на этом телефоне и что разрешения приложения тут ни при чём
 * (IncomingCallAccess.fix); кнопка — «Открыть», экран тот же, что назван.
 */
@Composable
private fun IncomingBlockedBanner(padTop: Boolean, onFix: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // Язык сменился — активность пересоздаётся, и текст собирается заново
    val hint = remember(context) { com.ogneliss.dialer.util.IncomingCallAccess.fixText(context) }
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarSpace(padTop)
                .padding(start = Space.m, top = Space.s, bottom = Space.s),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.incoming_blocked_banner),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onFix) { Text(stringResource(R.string.incoming_blocked_action)) }
            IconButton(onClick = onDismiss) {
                Icon(OgnelissIcons.Close, contentDescription = stringResource(R.string.nav_close))
            }
        }
    }
}

/** Где лежит отметка «полоса роли закрыта» (2.11.13). */
private const val ROLE_BANNER_PREFS = "role_banner"
private const val KEY_ROLE_BANNER_HIDDEN = "hidden"

@Composable
private fun DefaultDialerBanner(padTop: Boolean, onRequest: () -> Unit, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                // Подложка — до верха экрана, текст — под строкой состояния (1.5.8)
                .statusBarSpace(padTop)
                // Справа — крестик со своим полем касания, как у соседней полосы
                .padding(start = Space.m, top = Space.s, bottom = Space.s),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.onboarding_default_text),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onRequest) { Text(stringResource(R.string.onboarding_default_action)) }
            IconButton(onClick = onDismiss) {
                Icon(OgnelissIcons.Close, contentDescription = stringResource(R.string.nav_close))
            }
        }
    }
}


/**
 * «ВЕРНУТЬСЯ К ВЫЗОВУ» (2.1.0): зелёная полоса сверху, пока есть вызов.
 * Зелёный в приложении — только звонок; здесь он и есть. Высота — цель
 * касания (48 dp), вся полоса — одна кнопка.
 */
@Composable
private fun ReturnToCallStrip(padTop: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.incall_return)
    Surface(color = com.ogneliss.dialer.ui.theme.CallGreen, contentColor = androidx.compose.ui.graphics.Color.White) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarSpace(padTop)
                .clickable(onClickLabel = label, onClick = onClick)
                .heightIn(min = com.ogneliss.dialer.ui.theme.Dimens.MIN_TOUCH_TARGET)
                .padding(horizontal = Space.l, vertical = Space.xs),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(OgnelissIcons.Call, contentDescription = null, modifier = Modifier.size(com.ogneliss.dialer.ui.theme.FlowUi.iconSizeInline))
            Spacer(Modifier.width(Space.s))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Отступ под строку состояния — только у верхней из полос (2.1.0). */
@Composable
private fun Modifier.statusBarSpace(pad: Boolean): Modifier =
    if (pad) windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)) else this


/**
 * Боковая полоса навигации: четыре главных экрана.
 *
 * Выбранный пункт определяется по маршруту: у контактов он с параметром
 * («contacts?pick={pick}»), поэтому сравнение по началу строки.
 */
@Composable
internal fun AppNavigationRail(
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    // 2.9.3: все разделы, как на нижней панели — «SMS» здесь не было с 2.0.0
    NavigationRail(
        containerColor = PanelColors.panel()
    ) {
        Spacer(Modifier.weight(1f))
        MainSection.entries.forEach { section ->
            val route = section.route
            val selected = currentRoute == route || currentRoute.startsWith("$route?")
            NavigationRailItem(
                selected = selected,
                onClick = { if (!selected) onNavigate(route) },
                // 2.9.38 (Б23): открытый раздел — залитым значком
                icon = { Icon(section.icon(selected), contentDescription = null) },
                label = { Text(stringResource(section.labelRes)) }
            )
        }
        Spacer(Modifier.weight(1f))
    }
}
