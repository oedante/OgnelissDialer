package com.ogneliss.dialer.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.bundleOf
import androidx.hilt.navigation.HiltViewModelFactory
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ogneliss.dialer.settings.CarrierInfoMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.components.rememberNumberInfoLabels
import com.ogneliss.dialer.ui.conversation.ConversationRequest
import com.ogneliss.dialer.ui.conversation.ConversationScreen
import com.ogneliss.dialer.ui.conversation.ConversationViewModel
import com.ogneliss.dialer.ui.conversation.SmsForward
import com.ogneliss.dialer.ui.conversation.SmsThreadDelete
import com.ogneliss.dialer.ui.conversation.threadAsGroupInBook
import com.ogneliss.dialer.ui.screens.CardsOrigin
import com.ogneliss.dialer.ui.screens.RecordActionCards
import com.ogneliss.dialer.ui.screens.SubscriberScreen

/**
 * БЕСЕДА СО ВСЕЙ ОБВЯЗКОЙ (2.11.0, docs/CONVERSATION_CONCEPT.md).
 *
 * Одна и та же беседа открывается двумя путями: экраном (телефон — маршрут
 * ConversationRequest.ROUTE) и правой панелью рядом со списком (планшет и
 * раскладушка — ListDetailHost). Звонок, «Переслать», «⋮», панель «Сведения»
 * и строка оператора — здесь, чтобы два пути не разошлись.
 *
 * [card] — ключ карточки абонента для панели «Сведения» (строка журнала,
 * «contact:id»); пусто — карточка по номеру беседы.
 * [onBack] — закрыть беседу: на телефоне — назад, на планшете — убрать панель.
 */
@Composable
internal fun ConversationDestination(
    dialer: DialerViewModel,
    nav: NavController,
    openSection: (MainSection) -> Unit,
    card: String,
    onBack: () -> Unit,
    showBack: Boolean = true,
    /** Сразу с панелью «Сведения» (2.11.14, ConversationRequest.details). */
    details: Boolean = false,
    vm: ConversationViewModel = hiltViewModel()
) {
    val panelKey = card.ifEmpty { "number:" + vm.address }
    // 2.11.2: беседа — по настройке «Журнал как мессенджер»; по умолчанию — классическая переписка
    val settings by dialer.settingsState.collectAsStateWithLifecycle()
    ConversationScreen(
        classic = !settings[com.ogneliss.dialer.settings.SwitchSetting.CONVERSATION_JOURNAL],
        openInfoAtStart = details,
        onBack = onBack,
        onOpenCard = { number ->
            nav.navigate("subscriber/" + android.net.Uri.encode("number:$number"))
        },
        // Слот −1 — карту выбирает обычный путь: «Карта для звонков», запомненная, правило
        onCall = { number, slot -> dialer.call(number, slot) },
        // «Переслать» (2.2.0): раздел SMS, режим «Кому» с этим текстом
        onForward = { text ->
            SmsForward.pending = text
            onBack()
            openSection(MainSection.MESSAGES)
        },
        // «⋮» в шапке (Б14): карточки действий, как у строки списка SMS
        threadActions = { address, dismiss ->
            val state by dialer.state.collectAsStateWithLifecycle()
            val pinnedSms by dialer.smsPinned.collectAsStateWithLifecycle()
            val group = remember(address, state.contacts) { threadAsGroupInBook(address, state.contacts) }
            RecordActionCards(
                group = group,
                vm = dialer,
                anchorY = null,
                origin = CardsOrigin.MESSAGES,
                onOpenCard = {
                    dismiss()
                    nav.navigate("subscriber/" + android.net.Uri.encode(group.key))
                },
                onOpenBlockLists = dismiss,
                onDeleteThread = {
                    dismiss()
                    SmsThreadDelete.pending = address
                    onBack()
                    openSection(MainSection.MESSAGES)
                },
                smsPinned = com.ogneliss.dialer.sms.smsPinKey(address) in pinnedSms,
                onToggleSmsPin = { dialer.toggleSmsPin(address) },
                onNewSmsGroup = { number -> nav.navigate(smsGroupEditRoute(null, number)) },
                onDismiss = dismiss
            )
        },
        onDeleted = { count, commit, undo -> dialer.notifyMessagesDeleted(count, commit, undo) },
        // Панель «Сведения»: карточка абонента без ленты истории — шторкой поверх беседы
        infoPanel = { close ->
            SubscriberScreen(
                groupKey = panelKey,
                vm = dialer,
                onOpenBlockLists = { nav.navigate("blocklists") },
                onBack = close,
                showBack = false,
                panel = true,
                onNewSmsGroup = { number -> close(); nav.navigate(smsGroupEditRoute(null, number)) }
            )
        },
        // Оператор и регион под именем — по настройке журнала «Оператор и регион»
        numberInfo = { e164, known -> numberInfoLine(dialer, e164, known) },
        // Заметка номера (2.11.8) — под именем или вместо номера, как в журнале
        noteOf = { e164 ->
            val state by dialer.state.collectAsStateWithLifecycle()
            state.notes[e164]?.note
        },
        showBack = showBack,
        vm = vm
    )
}

/**
 * Беседа правой панелью (планшет, ListDetailHost): своя модель на каждого человека —
 * свой черновик и своя лента.
 *
 * Модель — в своём хранилище, которое очищается, когда панель закрыли или выбрали
 * другую запись: в хранилище экрана списка модели копились бы по одной на каждую
 * открытую запись, и каждая следила бы за хранилищем SMS до ухода из раздела.
 * Сохранённое состояние (черновик при повороте) — у записи навигации списка, как
 * у экрана беседы; номер и ключ — аргументами по умолчанию (DEFAULT_ARGS_KEY),
 * как из маршрута.
 */
@Composable
internal fun ConversationPane(
    dialer: DialerViewModel,
    nav: NavController,
    openSection: (MainSection) -> Unit,
    card: String,
    number: String,
    onClose: () -> Unit,
    details: Boolean = false,
    /** Стрелка «Назад»: карточка во весь экран — окно стало узким (2.11.14). */
    showBack: Boolean = false,
    /** Текст в поле — «Переслать» (2.11.15, раздел SMS на планшете). */
    body: String? = null,
    /** Сообщение, к которому прокрутить, — найденное поиском (2.11.15). */
    messageKey: String? = null,
    /** Номер открытия с текстом или сообщением: у каждого — своя модель; 0 — обычное. */
    visit: Int = 0
) {
    val key = "conversation:$card:$number" + if (visit == 0) "" else "#$visit"
    val paneVm: ConversationViewModel = paneViewModel(
        key,
        bundleOf(
            ConversationRequest.ARG_ADDRESS to number,
            ConversationRequest.ARG_CARD to card,
            ConversationRequest.ARG_BODY to body.orEmpty(),
            ConversationRequest.ARG_MSG to messageKey.orEmpty()
        )
    )
    ConversationDestination(
        dialer = dialer,
        nav = nav,
        openSection = openSection,
        card = card,
        onBack = onClose,
        showBack = showBack,
        details = details,
        vm = paneVm
    )
}

/**
 * Модель правой панели (2.11.15 — и для ленты группы SMS): своя на каждый [key], живёт, пока
 * панель на экране; [args] — как аргументы маршрута. Разбор — у [ConversationPane].
 */
@Composable
internal inline fun <reified T : androidx.lifecycle.ViewModel> paneViewModel(key: String, args: android.os.Bundle): T {
    val owner = checkNotNull(LocalViewModelStoreOwner.current)
    val defaults = owner as? HasDefaultViewModelProviderFactory
    val context = LocalContext.current
    val paneStore = remember(key) { PaneStoreOwner() }
    DisposableEffect(paneStore) { onDispose { paneStore.viewModelStore.clear() } }
    val extras = remember(owner, key) {
        MutableCreationExtras(defaults?.defaultViewModelCreationExtras ?: CreationExtras.Empty).apply {
            set(DEFAULT_ARGS_KEY, args)
        }
    }
    val factory = remember(owner, context) {
        defaults?.let { HiltViewModelFactory(context, it.defaultViewModelProviderFactory) }
    }
    return viewModel(viewModelStoreOwner = paneStore, key = key, factory = factory, extras = extras)
}

/** Хранилище модели беседы в правой панели — живёт, пока панель на экране. */
internal class PaneStoreOwner : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

/** Строка «оператор · регион» под именем — как в журнале и карточке (CarrierInfoMode). */
@Composable
private fun numberInfoLine(dialer: DialerViewModel, e164: String, known: Boolean): String? {
    val state by dialer.state.collectAsStateWithLifecycle()
    val settings by dialer.settingsState.collectAsStateWithLifecycle()
    val labels = rememberNumberInfoLabels()
    val info = state.numberInfo[e164]
    return when (settings.carrierInfo) {
        CarrierInfoMode.HIDDEN -> null
        CarrierInfoMode.ALL -> labels.infoSummary(info)
        CarrierInfoMode.UNKNOWN_ONLY -> if (known) null else labels.infoSummary(info)
    }
}
