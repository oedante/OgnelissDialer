package com.ogneliss.dialer.ui.navigation

import com.ogneliss.dialer.settings.SwitchSetting
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ogneliss.dialer.R
import androidx.navigation.compose.composable
import com.ogneliss.dialer.ui.screens.ContactsScreen
import com.ogneliss.dialer.ui.screens.NotesScreen
import com.ogneliss.dialer.ui.screens.RemindersScreen
import com.ogneliss.dialer.call.FakeCall
import com.ogneliss.dialer.ui.screens.MainDialerScreen
import com.ogneliss.dialer.ui.screens.SubscriberScreen
import com.ogneliss.dialer.ui.components.Motion
import com.ogneliss.dialer.ui.components.MainSection
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.ogneliss.dialer.ui.SectionNavigator
import com.ogneliss.dialer.ui.ListDetailHost
import androidx.navigation.NavGraphBuilder

/**
 * РАЗДЕЛЫ И ВСЁ, ЧТО ОТКРЫВАЕТСЯ ИЗ НИХ (2.9.16, техдолг, этап 3: из RootScreen).
 * Журнал, контакты, SMS, заметки, напоминания; карточка абонента, переписка,
 * редактор контакта, архив журнала. Переходы между разделами — растворением
 * (isSectionList), вглубь — сдвигом (Motion).
 */
internal fun NavGraphBuilder.sectionRoutes(r: RootRoutes): Unit = with(r) {
    val settings by settingsState

    composable(
        "dialer",
        // Журнал и контакты — соседи (1.6.0): между ними —
        // растворение, без сдвига (разбор у Motion.enterSibling)
        // 2.1.0: соседи — и SMS (isSectionList)
        exitTransition = {
            if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitForward(this)
        },
        popEnterTransition = {
            if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterBackward(this)
        }
    ) {
        /*
         * ══════════════════════════════════════════════════════
         * ЖУРНАЛ И КАРТОЧКА РЯДОМ НА ПЛАНШЕТЕ
         * ══════════════════════════════════════════════════════
         * Этап 6 плана ADAPTIVE_PLAN.md. На планшете касание
         * записи открывает карточку справа, а не вместо журнала:
         * журнал остаётся на месте, по нему можно идти дальше,
         * и карточка следующего абонента — одно касание.
         *
         * Каждая половина получает свою раскладку по своей
         * ширине (ProvidePaneLayout): для журнала половина
         * планшета — это раскладушка, и клавиатура открывается
         * внизу, а не сбоку; карточка — одной колонкой.
         *
         * Выбранная запись переживает поворот и складывание
         * (rememberSaveable). На телефоне и раскладушке
         * в портрете всё как было — карточка открывается
         * отдельным экраном.
         */
        ListDetailHost(vm = vm, nav = nav) { openCard ->
            MainDialerScreen(
                vm = vm,
                prefilledNumber = prefilledNumber,
                prefillToken = prefillToken,
                openDialpad = openDialpad,
                // Контакты — соседний список (1.6.0): разбор у openSection
                onOpenContacts = { openSection(MainSection.CONTACTS) },
                onOpenSection = openSection,
                onOpenSettings = { nav.navigate("settings") },
                onOpenHelp = { nav.navigate("faq") },
                // Ключ группы кодирует ListDetailHost: он содержит
                // символы, недопустимые в маршруте без экранирования
                onOpenSubscriber = openCard,
                onOpenBlockLists = { nav.navigate("blocklists") },
                onOpenFakeCallPicker = { nav.navigate("contacts?pick=fake") },
                // 2.9.2: заметки и напоминания — разделы (openSection), как контакты
                onOpenNotes = { openSection(MainSection.NOTES) },
                onOpenReminders = { openSection(MainSection.REMINDERS) },
                onOpenArchive = { nav.navigate("call_archive") },
                // Полный список закреплённых — экран «Закреплённые» (2.1.0)
                onOpenPinned = { nav.navigate("pinned") },
                // «В группу SMS» → «Новая группа» (2.10.5)
                onNewSmsGroup = { number -> nav.navigate(smsGroupEditRoute(null, number)) }
            )
        }
    }
    composable(
        SectionNavigator.CONTACTS_ROUTE,
        arguments = listOf(
            navArgument("pick") { defaultValue = ""; type = NavType.StringType },
            // Номер для «Добавить номер к контакту» (1.7.0)
            navArgument("number") { defaultValue = ""; type = NavType.StringType }
        ),
        // Из журнала и обратно — растворением, как соседи (1.6.0);
        // выбор контакта из настроек — прежним сдвигом
        enterTransition = {
            if (initialState.destination.route in SIBLING_ROUTES && isContactsList(targetState)) {
                Motion.enterSibling(this)
            } else {
                Motion.enterForward(this)
            }
        },
        popExitTransition = {
            if (targetState.destination.route in SIBLING_ROUTES && isContactsList(initialState)) {
                Motion.exitSibling(this)
            } else {
                Motion.exitBackward(this)
            }
        },
        // 2.1.0: из контактов в SMS (свайп по панели) — тоже растворением:
        // уходящий экран не должен ехать против жеста
        exitTransition = {
            if (isContactsList(initialState) && isSectionList(targetState)) Motion.exitSibling(this)
            else Motion.exitForward(this)
        },
        popEnterTransition = {
            if (isContactsList(targetState) && isSectionList(initialState)) Motion.enterSibling(this)
            else Motion.enterBackward(this)
        }
    ) { entry ->
        /*
         * Режим выбора для закрепления.
         *
         * Экран контактов один и тот же: заводить второй список
         * ради выбора означало бы поддерживать два поиска,
         * две группировки и два набора свайпов — и они разошлись
         * бы при первой же правке.
         */
        val pickMode = entry.arguments?.getString("pick").orEmpty()
        // В режиме выбора (закрепить, псевдозвонок) касание выбирает
        // контакт, а не открывает карточку — правая панель не нужна
        ListDetailHost(vm = vm, nav = nav, enabled = pickMode.isEmpty()) { openCard ->
        ContactsScreen(
            vm = vm,
            onOpenNotes = { openSection(MainSection.NOTES) },
            // «Мой контакт» из меню (2.4.0) — своя карточка, как из журнала
            onOpenOwnCard = { openCard(com.ogneliss.dialer.ui.screens.OWN_CARD_KEY) },
            // Псевдозвонок с экрана контактов запускается сразу,
            // без выбора времени: окно с вариантами живёт
            // в журнале, а здесь нужна та же кнопка «сейчас»
            onFakeCall = { FakeCall.ringNow(context) },
            /*
             * Режим выбора один, а применений два: закрепление
             * номера и выбор «звонящего» для псевдозвонка.
             * Экран об этом не знает — он просто возвращает
             * номер, а что с ним делать, решает маршрут.
             */
            pickForPinning = pickMode == "pin" || pickMode == "fake" || pickMode == "attach",
            // «Добавить номер к контакту» (1.7.0): выбран контакт —
            // редактор с номером новой строкой, выбор из стека уходит
            onPickedContact = if (pickMode == "attach") {
                { id ->
                    val number = entry.arguments?.getString("number").orEmpty()
                    nav.navigate(contactEditRoute(id = id, number = number)) {
                        popUpTo("contacts?pick={pick}&number={number}") { inclusive = true }
                    }
                }
            } else null,
            pickTitleRes = if (pickMode == "attach") R.string.contacts_pick_attach_title
            else R.string.pinned_pick_title,
            onPicked = { e164 ->
                when (pickMode) {
                    "fake" -> vm.setFakeCallNumber(e164)
                    else -> vm.pinNumber(e164)
                }
                nav.popBackStack()
            },
            onBack = { nav.popBackStack() },
            // Карточка открывается по ключу группы журнала;
            // для контакта без звонков ключ строится по его id
            onOpenContact = { id -> openCard("contact:$id") },
            // Из карточек долгого нажатия: блокировка по маске (1.5.7)
            onOpenBlockLists = { nav.navigate("blocklists") },
            // Та же панель, что у журнала (1.6.0): переключатель,
            // список разделов, клавиатура набора — в журнале
            onOpenSection = openSection,
            onOpenDialpad = {
                vm.requestDialpad()
                openSection(MainSection.JOURNAL)
            },
            onOpenSettings = { nav.navigate("settings") },
            onOpenReminders = { openSection(MainSection.REMINDERS) },
            onOpenHelp = { nav.navigate("faq") },
            // Полный список закреплённых — экран «Закреплённые» (2.1.0)
            onOpenPinned = { nav.navigate("pinned") },
            // «В группу SMS» → «Новая группа» (2.10.5)
            onNewSmsGroup = { number -> nav.navigate(smsGroupEditRoute(null, number)) }
        )
        }
    }


    // Карточка абонента: вся история общения с одним человеком
    composable(
        "subscriber/{key}",
        arguments = listOf(navArgument("key") { type = NavType.StringType })
    ) { entry ->
        val key = android.net.Uri.decode(entry.arguments?.getString("key").orEmpty())
        SubscriberScreen(
            groupKey = key,
            vm = vm,
            onOpenBlockLists = { nav.navigate("blocklists") },
            onBack = { nav.popBackStack() }
        )
    }

    /*
     * Свой редактор контакта (1.7.0). id > 0 — правка,
     * иначе новый контакт с номером и именем.
     */
    composable(
        "contact_edit?id={id}&number={number}&name={name}",
        arguments = listOf(
            navArgument(com.ogneliss.dialer.ui.contactedit.ARG_ID) { defaultValue = -1L; type = NavType.LongType },
            navArgument(com.ogneliss.dialer.ui.contactedit.ARG_NUMBER) { defaultValue = ""; type = NavType.StringType },
            navArgument(com.ogneliss.dialer.ui.contactedit.ARG_NAME) { defaultValue = ""; type = NavType.StringType }
        )
    ) {
        com.ogneliss.dialer.ui.contactedit.ContactEditScreen(
            onClose = { nav.popBackStack() },
            onSaved = {
                vm.contactSaved()
                nav.popBackStack()
            }
        )
    }

    /*
     * Раздел «SMS» (2.0.0): список переписок — кнопкой на нижней
     * панели рядом с журналом, как соседний раздел.
     */
    composable(
        MainSection.MESSAGES.route,
        enterTransition = { Motion.enterSibling(this) },
        popExitTransition = { Motion.exitSibling(this) },
        // 2.1.0: к соседям (журнал, контакты) — растворением; в переписку — сдвигом
        exitTransition = {
            if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitForward(this)
        },
        popEnterTransition = {
            if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterBackward(this)
        }
    ) {
        com.ogneliss.dialer.ui.conversation.MessagesScreen(
            vm = vm,
            onOpenConversation = { number ->
                // Пересылка (2.2.0): текст ждёт в SmsForward — уходит в поле переписки
                val forwarded = com.ogneliss.dialer.ui.conversation.SmsForward.take()
                nav.navigate(com.ogneliss.dialer.ui.conversation.ConversationRequest(number, forwarded, null).route())
            },
            onOpenSection = openSection,
            onOpenDialpad = {
                vm.requestDialpad()
                openSection(MainSection.JOURNAL)
            },
            onOpenSettings = { nav.navigate("settings") },
            onOpenNotes = { openSection(MainSection.NOTES) },
            onOpenReminders = { openSection(MainSection.REMINDERS) },
            onOpenHelp = { nav.navigate("faq") },
            onFakeCall = { FakeCall.ringNow(context) },
            onOpenCard = { key -> nav.navigate("subscriber/" + android.net.Uri.encode(key)) },
            onOpenBlockLists = { nav.navigate("blocklists") },
            // 2.2.0: найденное поиском сообщение — переписка, прокрученная к нему
            onOpenMessage = { address, key ->
                nav.navigate(com.ogneliss.dialer.ui.conversation.ConversationRequest(address, null, null, key).route())
            },
            // 2.10.4: группы SMS — общая лента и редактор
            onOpenGroup = { id -> nav.navigate(com.ogneliss.dialer.ui.conversation.GroupChatViewModel.route(id)) },
            onEditGroup = { id -> nav.navigate(smsGroupEditRoute(id)) },
            // «В группу SMS» в карточках строки → «Новая группа» (2.10.5)
            onNewGroupWith = { number -> nav.navigate(smsGroupEditRoute(null, number)) }
        )
    }

    /*
     * Группа SMS (2.10.4): общая лента участников, ответ — одному. Касание имени —
     * переписка с ним; шапка — редактор.
     */
    composable(
        com.ogneliss.dialer.ui.conversation.GroupChatViewModel.ROUTE,
        arguments = listOf(
            navArgument(com.ogneliss.dialer.ui.conversation.GroupChatViewModel.ARG_ID) { type = NavType.StringType }
        )
    ) {
        com.ogneliss.dialer.ui.conversation.GroupChatScreen(
            vm = vm,
            onBack = { nav.popBackStack() },
            onOpenConversation = { address ->
                nav.navigate(com.ogneliss.dialer.ui.conversation.ConversationRequest(address, null, null).route())
            },
            onEdit = { id -> nav.navigate(smsGroupEditRoute(id)) }
        )
    }

    // Редактор группы SMS (2.10.4): id пуст — новая; новая после «Сохранить» — сразу лентой
    composable(
        SMS_GROUP_EDIT_ROUTE,
        arguments = listOf(
            navArgument("id") { defaultValue = ""; type = NavType.StringType },
            // «В группу SMS» → «Новая группа» (2.10.5): номер, с которого начинают
            navArgument("member") { defaultValue = ""; type = NavType.StringType }
        )
    ) { entry ->
        val id = entry.arguments?.getString("id").orEmpty().ifEmpty { null }
        com.ogneliss.dialer.ui.conversation.GroupEditScreen(
            vm = vm,
            groupId = id,
            initialMember = entry.arguments?.getString("member").orEmpty().ifEmpty { null },
            onBack = { nav.popBackStack() },
            onSaved = { saved, created ->
                if (created) nav.navigate(com.ogneliss.dialer.ui.conversation.GroupChatViewModel.route(saved)) {
                    popUpTo(SMS_GROUP_EDIT_ROUTE) { inclusive = true }
                } else nav.popBackStack()
            }
        )
    }

    /*
     * Переписка SMS (2.0.0): из журнала, карточки, уведомления
     * и ссылок sms: других приложений.
     */
    composable(
        com.ogneliss.dialer.ui.conversation.ConversationRequest.ROUTE,
        arguments = listOf(
            navArgument(com.ogneliss.dialer.ui.conversation.ConversationRequest.ARG_ADDRESS) { defaultValue = ""; type = NavType.StringType },
            navArgument(com.ogneliss.dialer.ui.conversation.ConversationRequest.ARG_BODY) { defaultValue = ""; type = NavType.StringType },
            navArgument(com.ogneliss.dialer.ui.conversation.ConversationRequest.ARG_SUB) { defaultValue = -1; type = NavType.IntType },
            navArgument(com.ogneliss.dialer.ui.conversation.ConversationRequest.ARG_MSG) { defaultValue = ""; type = NavType.StringType }
        )
    ) {
        com.ogneliss.dialer.ui.conversation.ConversationScreen(
            onBack = { nav.popBackStack() },
            onOpenCard = { number ->
                nav.navigate("subscriber/" + android.net.Uri.encode("number:$number"))
            },
            onCall = { number -> vm.call(number) },
            // «Переслать» (2.2.0): раздел SMS, режим «Кому» с этим текстом
            onForward = { text ->
                com.ogneliss.dialer.ui.conversation.SmsForward.pending = text
                nav.popBackStack()
                openSection(MainSection.MESSAGES)
            },
            // «⋮» в шапке (Б14): карточки действий, как у строки списка SMS
            threadActions = { address, dismiss ->
                val dialer by vm.state.collectAsStateWithLifecycle()
                val pinnedSms by vm.smsPinned.collectAsStateWithLifecycle()
                val group = androidx.compose.runtime.remember(address, dialer.contacts) {
                    com.ogneliss.dialer.ui.conversation.threadAsGroupInBook(address, dialer.contacts)
                }
                com.ogneliss.dialer.ui.screens.RecordActionCards(
                    group = group,
                    vm = vm,
                    anchorY = null,
                    origin = com.ogneliss.dialer.ui.screens.CardsOrigin.MESSAGES,
                    onOpenCard = {
                        dismiss()
                        nav.navigate("subscriber/" + android.net.Uri.encode(group.key))
                    },
                    onOpenBlockLists = dismiss,
                    onDeleteThread = {
                        dismiss()
                        com.ogneliss.dialer.ui.conversation.SmsThreadDelete.pending = address
                        nav.popBackStack()
                        openSection(MainSection.MESSAGES)
                    },
                    smsPinned = com.ogneliss.dialer.sms.smsPinKey(address) in pinnedSms,
                    onToggleSmsPin = { vm.toggleSmsPin(address) },
                    onNewSmsGroup = { number -> nav.navigate(smsGroupEditRoute(null, number)) },
                    onDismiss = dismiss
                )
            }
        )
    }

    /*
     * Архив журнала (2.1.0): «Ещё» → «Архив». Архив SMS — внутри
     * раздела SMS (MessagesScreen), своим видом списка.
     */
    composable("call_archive") {
        com.ogneliss.dialer.ui.screens.CallArchiveScreen(vm = vm, onBack = { nav.popBackStack() })
    }

    /*
     * Заметки и напоминания.
     *
     * Отдельные экраны, а не фильтры списков: заметку ищут,
     * когда забыли, к кому она относится, а напоминания нужны
     * по времени, а не по человеку. Разбор — в шапках самих
     * экранов.
     */
    /*
     * 2.9.2: заметки и напоминания — разделы нижней панели (конструктор,
     * PanelSlots): переход к ним и между ними — как между журналом,
     * SMS и контактами (openSection, растворением), у них та же панель
     * и то же «Меню» (SectionLinks). Было — экраны «вглубь» со стрелкой.
     */
    composable(
        MainSection.NOTES.route,
        enterTransition = { if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterForward(this) },
        popExitTransition = { if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitBackward(this) },
        exitTransition = { if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitForward(this) },
        popEnterTransition = { if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterBackward(this) }
    ) {
        /*
         * ══════════════════════════════════════════════════════════
         * ВОТ ПОЧЕМУ СВАЙП НЕ РАБОТАЛ — И НИКОГДА НЕ РАБОТАЛ
         * ══════════════════════════════════════════════════════════
         * Экран заметок умеет листаться, но колбэки перелистывания
         * сюда просто не передавались: onSwipeNext и onSwipePrevious
         * оставались по умолчанию null, а при null жест выключен
         * (enabled = false). Передача — как в контактах: с учётом той
         * же настройки panelSwipeNav и в том же порядке карусели
         * журнал → SMS → контакты → заметки → напоминания.
         */
        ListDetailHost(vm = vm, nav = nav) { openCard ->
        NotesScreen(
            vm = vm,
            onOpenCard = openCard,
            onSwipeNext = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) {
                { openSection(MainSection.REMINDERS) }
            } else null,
            onSwipePrevious = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) {
                { openSection(MainSection.CONTACTS) }
            } else null,
            links = sectionLinks(openCard)
        )
        }
    }

    composable(
        MainSection.REMINDERS.route,
        enterTransition = { if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterForward(this) },
        popExitTransition = { if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitBackward(this) },
        exitTransition = { if (isSectionList(targetState)) Motion.exitSibling(this) else Motion.exitForward(this) },
        popEnterTransition = { if (isSectionList(initialState)) Motion.enterSibling(this) else Motion.enterBackward(this) }
    ) {
        ListDetailHost(vm = vm, nav = nav) { openCard ->
        RemindersScreen(
            vm = vm,
            onOpenCard = openCard,
            // Напоминания — последний раздел карусели: вперёд листать
            // некуда, назад — к заметкам. Разбор — у NotesScreen выше
            onSwipeNext = null,
            onSwipePrevious = if (settings[SwitchSetting.PANEL_SWIPE_NAV]) {
                { openSection(MainSection.NOTES) }
            } else null,
            links = sectionLinks(openCard)
        )
        }
    }
}

/** Редактор группы SMS (2.10.4): id пуст — новая группа. */
private const val SMS_GROUP_EDIT_ROUTE = "sms_group_edit?id={id}&member={member}"

private fun smsGroupEditRoute(id: String?, member: String? = null): String =
    "sms_group_edit?id=" + android.net.Uri.encode(id.orEmpty()) + "&member=" + android.net.Uri.encode(member.orEmpty())
