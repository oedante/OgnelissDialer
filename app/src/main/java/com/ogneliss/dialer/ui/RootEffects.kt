package com.ogneliss.dialer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.DisposableEffect
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.screens.PostCallSheet
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.navigation.contactEditRoute
import androidx.navigation.NavHostController
import com.ogneliss.dialer.ui.conversation.ConversationRequest
import com.ogneliss.dialer.sms.SmsHealth
import kotlinx.coroutines.flow.first

/**
 * ЧТО ПЕРЕЧИТЫВАЕТСЯ ПРИ ВОЗВРАЩЕНИИ В ПРИЛОЖЕНИЕ (вынесено из RootScreen в 2.9.16,
 * техдолг, этап 3): беда приёма SMS и роль SMS. Обе меняются вне приложения —
 * в системных настройках и окнах.
 */
@Stable
internal class ForegroundState(smsDefault: Boolean) {
    /*
     * Беда приёма SMS (2.1.0, SmsHealth): уведомления о SMS выключены или на
     * Xiaomi выключен автозапуск, когда диалер — приложение SMS. Критично
     * (SMS приходят молча или теряются) — полоса сверху на любом экране,
     * пересчёт при каждом возвращении в приложение.
     */
    var smsProblem by mutableStateOf<SmsHealth.Problem?>(null)
    /*
     * Наше ли приложение SMS (2.9.2) — для порядка нижней панели по умолчанию
     * (PanelSlots.defaults): роль выдают и забирают в системном окне, поэтому
     * перечитывается при каждом возвращении в приложение.
     */
    var smsDefault by mutableStateOf(smsDefault)
}

@Composable
internal fun rememberForegroundState(vm: DialerViewModel): ForegroundState {
    /*
     * Обновление при возвращении на передний план.
     *
     * Звонок происходит вне списка, и возвращение к нему — естественный
     * момент, чтобы показать свежие данные. Подписка на провайдер этого
     * не покрывает: во время разговора приложение в фоне, и часть
     * прошивок придерживает уведомления.
     */
    val healthContext = LocalContext.current.applicationContext
    val state = remember {
        ForegroundState(runCatching { com.ogneliss.dialer.sms.SmsRole.isDefault(healthContext) }.getOrDefault(false))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.onReturnedToForeground()
                state.smsProblem = runCatching { com.ogneliss.dialer.sms.SmsHealth.problem(healthContext) }.getOrNull()
                state.smsDefault = runCatching { com.ogneliss.dialer.sms.SmsRole.isDefault(healthContext) }.getOrDefault(state.smsDefault)

                /*
                 * Строки возвращаются на место при возврате в приложение.
                 *
                 * Действие свайпа могло открыть SMS или мессенджер:
                 * процесс ушёл в фон, анимация возврата прервалась,
                 * и строка осталась сдвинутой.
                 *
                 * Подписка здесь одна на весь экран. Раньше такая же
                 * стояла в КАЖДОЙ строке: при прокрутке строки создаются
                 * и уничтожаются постоянно, и каждая добавляла и снимала
                 * подписку — десятки операций в секунду ради случая,
                 * который бывает раз в несколько минут.
                 */
                vm.closeAllSwipes()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose { lifecycleOwner.lifecycle.removeObserver(lifecycleObserver) }
    }
    return state
}


/**
 * ЗАПРОСЫ СНАРУЖИ — УВЕДОМЛЕНИЯ, ЗНАЧКИ, «НАПИСАТЬ» (вынесено из RootScreen
 * в 2.9.16, техдолг, этап 3): списки блокировки, раздел со своего значка,
 * карточка и переписка из уведомления; плюс запоминание последнего раздела.
 */
@Composable
internal fun ExternalRequestEffects(
    nav: NavHostController,
    vm: DialerViewModel,
    sections: SectionNavigator,
    openBlockLists: Boolean,
    openSectionRoute: String?,
    prefillToken: Int,
    openCardForNumber: String?,
    openConversation: ConversationRequest?,
    /** Номер из tel: (ACTION_DIAL, ACTION_VIEW) — набор с ним; null — нет. */
    prefilledNumber: String? = null,
    /** «Добавить вызов» с экрана вызова: набор без номера. */
    openDialpad: Boolean = false
) {
    val openSectionFromOutside: (MainSection) -> Unit = { section -> sections.openFromOutside(section) }

    /*
     * НОМЕР ИЗВНЕ — НАБОР НА ВИДУ (2.11.2). «Позвонить» в другом приложении (tel:) или
     * «Добавить вызов», пока у нас открыт другой экран — переписка, контакты, настройки, —
     * вставляли номер в набор журнала под ними: человек не видел ничего. Теперь журнал
     * с набором — наверх, основанием (как значок раздела). Только новые намерения
     * (prefillToken > 0): холодный запуск и так открывает журнал (StartSection — только
     * для значка приложения).
     */
    LaunchedEffect(prefillToken) {
        if (prefillToken > 0 && (!prefilledNumber.isNullOrBlank() || openDialpad)) {
            openSectionFromOutside(MainSection.JOURNAL)
        }
    }
    /*
     * Переход на карточку из уведомления.
     *
     * Однократно: LaunchedEffect с ключом-номером сработает ещё раз
     * только если придёт другое уведомление, а не при каждом повороте
     * экрана.
     */
    LaunchedEffect(openBlockLists) {
        // Уведомление о заблокированном звонке: человек хочет увидеть,
        // каким правилом номер отсечён
        if (openBlockLists) nav.navigate("blocklists")
    }

    // Значок раздела на главном экране (2.1.0): ключ — и раздел, и счётчик намерений
    LaunchedEffect(openSectionRoute, prefillToken) {
        // Открыт снаружи — основанием, «Назад» в нём сворачивает приложение (2.9.8–2.9.9)
        MainSection.entries.firstOrNull { it.route == openSectionRoute }?.let(openSectionFromOutside)
    }

    /*
     * ПОСЛЕДНИЙ ГЛАВНЫЙ РАЗДЕЛ (2.7.0, форум, oleg_p: «либо последний
     * использованный») — для настройки «При запуске открывать → Последний
     * раздел» (StartSection). Запоминаем журнал, SMS и контакты при каждом
     * переходе; заметки, напоминания и вложенные экраны не считаются.
     * Первый кадр пропускаем (drop(1)): это стартовый журнал, и он затёр бы
     * сохранённый раздел раньше, чем MainActivity его прочитает и откроет.
     * Запись в настройки — в фоне, интерфейс не ждёт.
     */
    LaunchedEffect(nav) {
        nav.currentBackStackEntryFlow.drop(1).collect { entry ->
            val route = entry.destination.route
            if (route != null && route in com.ogneliss.dialer.settings.StartSection.MAIN_ROUTES) {
                runCatching { vm.prefs.setLastSection(route) }
            }
        }
    }

    LaunchedEffect(openCardForNumber) {
        openCardForNumber?.let { number ->
            // 2.9.9: карточка из уведомления (пропущенный, напоминание) — поверх журнала:
            // «Назад» — журнал, ещё «Назад» — приложение свёрнуто
            sections.ensureRoot(MainSection.JOURNAL)
            nav.navigate("subscriber/" + android.net.Uri.encode("number:$number"))
        }
    }

    /*
     * Переписка (2.0.0). Ключ — и запрос, и счётчик намерений: второе
     * «Написать» тому же человеку после «Назад» — то же намерение,
     * и без счётчика экран бы не открылся. Та же переписка уже открыта —
     * она заменяется, а не копится в стеке.
     */
    LaunchedEffect(openConversation, prefillToken) {
        openConversation?.let { request ->
            /*
             * 2.9.9 (автор: «по уведомлению открывают SMS, отвечают, „Назад“ — в список
             * SMS, ещё „Назад“ — ожидают скрытие приложения»): переписка снаружи
             * (уведомление, «Написать» из другого приложения) — поверх раздела SMS.
             */
            sections.ensureRoot(MainSection.MESSAGES)
            /*
             * 2.10.4 (автор: «все входящие смс будут отображаться именно там»): входящее
             * участника группы — лентой группы. Только из уведомления о входящем: «Написать»
             * конкретному человеку открывает переписку с ним.
             */
            val group = if (!request.incoming) null else {
                val key = com.ogneliss.dialer.sms.smsPinKey(request.address)
                runCatching { vm.prefs.smsGroups.first() }.getOrDefault(emptyList()).firstOrNull { key in it.members }
            }
            if (group != null) {
                nav.navigate(com.ogneliss.dialer.ui.conversation.GroupChatViewModel.route(group.id)) {
                    popUpTo(com.ogneliss.dialer.ui.conversation.GroupChatViewModel.ROUTE) { inclusive = true }
                    launchSingleTop = true
                }
            } else nav.navigate(request.route()) {
                popUpTo(com.ogneliss.dialer.ui.conversation.ConversationRequest.ROUTE) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
}


/**
 * ОКНО ПОСЛЕ ЗВОНКА (вынесено из RootScreen в 2.9.16, техдолг, этап 3).
 *
 * Показывается поверх ЛЮБОГО экрана приложения: пользователь мог уйти
 * в настройки, пока шёл разговор. Поэтому — в корне, вне навигации.
 */
@Composable
internal fun PostCallHost(
    vm: DialerViewModel,
    prefillToken: Int,
    prefilledNumber: String?,
    openConversation: ConversationRequest?,
    openCardForNumber: String?
) {
    val pendingPostCall by vm.pendingPostCall.collectAsStateWithLifecycle()

    /*
     * ОКНО ПОСЛЕ ЗВОНКА НЕ ПЕРЕЖИВАЕТ УХОД ИЗ ПРИЛОЖЕНИЯ (2.0.2).
     *
     * Жалоба (07.11.2026): поговорил, окно после звонка открылось, человек
     * вышел на рабочий стол, не закрыв его. Потом «Позвонить» на номере
     * в браузере открывал диалер — а вместо набора стояло то самое окно
     * от прошлого звонка.
     *
     * • Окно показано, приложение ушло в фон (ON_STOP) — окно закрыто:
     *   человек решил, что заметка не нужна.
     * • Пришло новое намерение (номер из браузера, «Написать», уведомление
     *   о пропущенном) — человек пришёл за другим, окно закрывается.
     * • Возвращение в приложение — событие старше срока годности (2 мин)
     *   сбрасывается сразу, а не ждёт пересчёта.
     */
    val postCallLifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(postCallLifecycle, pendingPostCall != null) {
        val shown = pendingPostCall != null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> if (shown) vm.dismissPostCall()
                Lifecycle.Event.ON_START -> vm.dropExpiredPostCall()
                else -> Unit
            }
        }
        postCallLifecycle.addObserver(observer)
        onDispose { postCallLifecycle.removeObserver(observer) }
    }
    LaunchedEffect(prefillToken, prefilledNumber, openConversation, openCardForNumber) {
        if (prefillToken > 0 || prefilledNumber != null || openConversation != null || openCardForNumber != null) {
            vm.dismissPostCall()
        }
    }

    // Нужно окну после звонка: показать уже поставленную отметку
    val uiState by vm.state.collectAsStateWithLifecycle()

    pendingPostCall?.let { completed ->
        PostCallSheet(
            number = completed.number,
            displayName = completed.displayName,
            durationSec = completed.durationSec,
            isKnownContact = completed.displayName != null,
            onSaveNote = { note, tags ->
                vm.savePostCallNote(completed.number, note, tags)
            },
            // Отметка — из общего состояния, чтобы фишка показывала
            // уже поставленную раньше, а не всегда пустую
            currentMark = uiState.spamMarks[PhoneFormatter.toE164(completed.number)]?.type,
            onMark = { type ->
                vm.setSpamMark(PhoneFormatter.toE164(completed.number), type)
            },
            onAddContact = {
                vm.createContact(completed.number, completed.displayName)
                vm.dismissPostCall()
            },
            onRemind = { minutes ->
                vm.remindLater(completed.number, completed.displayName, minutes)
                vm.dismissPostCall()
            },
            onBlock = {
                vm.blockNumber(PhoneFormatter.toE164(completed.number))
                vm.dismissPostCall()
            },
            onDismiss = { vm.dismissPostCall() }
        )
    }
}


/**
 * ПОТОКИ СОБЫТИЙ ПРИЛОЖЕНИЯ (вынесено из RootScreen в 2.9.16, техдолг, этап 3):
 * системное окно разрешения по нажатию «Позвонить», переходы в редактор
 * контакта, сообщения о действиях с «Отменить». Каждый поток собирается
 * ровно в одном месте — здесь.
 */
@Composable
internal fun RootEventEffects(
    vm: DialerViewModel,
    nav: NavHostController,
    appSnackbar: SnackbarHostState
) {
    /*
     * ЗВОНОК БЕЗ РАЗРЕШЕНИЯ «ТЕЛЕФОН» (2.1.0): системное окно прямо
     * по нажатию «Позвонить», после «Разрешить» — тот же звонок
     * (разбор в util/PermissionPrompt.kt).
     */
    val permissionPrompt = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> com.ogneliss.dialer.util.PermissionPrompt.onResult(result) }
    LaunchedEffect(Unit) {
        com.ogneliss.dialer.util.PermissionPrompt.requests.collect { permissions ->
            runCatching { permissionPrompt.launch(permissions) }
                .onFailure { com.ogneliss.dialer.util.PermissionPrompt.onResult(emptyMap()) }
        }
    }
    /*
     * СООБЩЕНИЯ О ДЕЙСТВИЯХ — ОДНО ПОЛЕ НА ВСЁ ПРИЛОЖЕНИЕ.
     *
     * ══════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ИХ БЫЛО НЕ ВИДНО
     * ══════════════════════════════════════════════════════════════════
     * Сборщик жил внутри экрана журнала. Пока человек там, всё
     * работало; стоило открыть карточку или настройки — сообщения
     * уходили в пустоту. А блокируют, ставят напоминание и снимают
     * правило как раз чаще всего из карточки.
     *
     * Хуже того, сообщение с кнопкой «Отменить» пропадало вместе
     * с экраном: отменить удаление записи, уйдя в карточку,
     * было нельзя.
     *
     * Теперь поле одно и стоит над всей навигацией — сообщение
     * видно на любом экране, и отмена доступна там же.
     *
     * ⚠️ Поток сообщений один (vm.messages), и собирать его дважды
     * нельзя: канал отдаёт каждое сообщение одному получателю,
     * и половина терялась бы случайным образом.
     */
    /*
     * Свой редактор контактов (1.7.0): запросы «создать», «изменить»,
     * «добавить к контакту» из любого экрана — переходом сюда.
     */
    LaunchedEffect(Unit) {
        vm.contactEditRequests.collect { request ->
            when (request) {
                is DialerViewModel.ContactEditRequest.Create -> nav.navigate(
                    contactEditRoute(number = request.number, name = request.name, numbers = request.numbers)
                )
                is DialerViewModel.ContactEditRequest.Edit -> nav.navigate(
                    contactEditRoute(id = request.contactId, numbers = request.numbers)
                )
                is DialerViewModel.ContactEditRequest.Attach -> nav.navigate(
                    "contacts?pick=attach&number=" + android.net.Uri.encode(request.number)
                )
            }
        }
    }

    val resources = LocalResources.current
    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            val text = message.formatArg
                ?.let { resources.getString(message.textRes, it) }
                ?: resources.getString(message.textRes)

            // 2.1.0: сообщения — только с «Отменить» (разбор у vm.messages);
            // долгого «напоминание может прийти позже» с «Настроить» больше нет
            val result = appSnackbar.showSnackbar(
                message = text,
                actionLabel = message.undo?.let { resources.getString(R.string.msg_undo) },
                duration = SnackbarDuration.Short
            )

            // Погасло без «Отменить» — отложенное действие выполняется
            // (удаление из журнала, 1.5.7: разбор в deleteGroupsWithUndo)
            if (result == SnackbarResult.ActionPerformed) {
                message.undo?.invoke()
            } else {
                message.onTimeout?.invoke()
            }
        }
    }
}
