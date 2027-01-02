package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.data.ContactNames
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.call.ExternalApps
import com.ogneliss.dialer.ui.components.shadowBelow
import com.ogneliss.dialer.ui.components.CardGlass
import com.ogneliss.dialer.ui.components.LocalCardGlass
import com.ogneliss.dialer.ui.components.cardGlassAllowed
import com.ogneliss.dialer.ui.components.cardGlassBackdrop
import com.ogneliss.dialer.ui.components.solid
import com.ogneliss.dialer.ui.components.rememberCardLights
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import com.ogneliss.dialer.ui.theme.Space

import com.ogneliss.dialer.ui.components.DeleteContactDialog
import com.ogneliss.dialer.ui.theme.OgnelissIcons

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.ogneliss.dialer.concurrency.suspendRunCatching

import com.ogneliss.dialer.util.ContactQr
import com.ogneliss.dialer.ui.components.PanelIsland
import com.ogneliss.dialer.ui.components.WithPanelBackdrop
import com.ogneliss.dialer.ui.components.panelBackdropSource
import com.ogneliss.dialer.ui.components.rememberPanelBackdrop
import androidx.compose.ui.text.style.TextOverflow
import com.ogneliss.dialer.ui.theme.FlowUi
import com.ogneliss.dialer.util.ExportShare
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ogneliss.dialer.ui.components.rememberActionHaptics
import com.ogneliss.dialer.ui.components.rememberTouchAnchor
import com.ogneliss.dialer.ui.components.trackTouch
import com.ogneliss.dialer.R
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.ogneliss.dialer.data.ContactMessengers
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.ui.DialerViewModel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ogneliss.dialer.util.PhoneFormatter
import com.ogneliss.dialer.util.RingtonePicker
import java.text.DateFormat

/**
 * КАРТОЧКА АБОНЕНТА.
 *
 * Назначение: вся история общения с одним человеком или номером на одном
 * экране — звонки, статистика, заметка, метки, быстрые действия.
 *
 * Открывается долгим нажатием на карточку журнала или из результатов поиска.
 *
 * ── Почему это важный экран ────────────────────────────────────────────────
 * До сих пор заметки и метки хранились в базе, но посмотреть их было негде.
 * Функция без экрана — это функция, которой нет.
 *
 * ── Что показывается ───────────────────────────────────────────────────────
 * • Сводка: сколько входящих, исходящих, пропущенных, суммарное время
 * • Все номера абонента, если их несколько
 * • Заметка и метки с возможностью редактирования
 * • Полная лента вызовов с датами и длительностью
 *
 * Даты форматируются через DateFormat.getDateTimeInstance() — он учитывает
 * локаль и системные настройки формата, в отличие от жёсткого шаблона.
 */
/** Собирает пустую группу журнала из контакта без истории вызовов. */
/**
 * Карточка по одному номеру.
 *
 * Сначала ищем среди уже загруженных записей и контактов: там есть имя
 * и фотография. Если не нашлось — собираем минимальную карточку,
 * где известен только номер.
 */
private fun groupFromNumber(
    number: String,
    state: com.ogneliss.dialer.ui.UiState
): CallLogGroup {
    val e164 = PhoneFormatter.toE164(number)

    // Записи журнала могло не быть в загруженной странице, но контакт
    // с таким номером даст хотя бы имя
    // 2.1.0: самый полный из совпавших, совпадение и по последним 10 цифрам
    com.ogneliss.dialer.data.ContactMatch.bestFor(state.contacts, e164)
        ?.let { contact ->
            // Открыли по номеру — он и выбран (2.12.4). Было: первый номер контакта, и «Перезвонить»
            // из напоминания вело в карточку, где «Позвонить» — на другой номер
            val own = contact.numbers.firstOrNull { it.e164 == e164 }?.value ?: number
            return groupFromContact(contact).forNumber(own)
        }

    return CallLogGroup(
        key = "number:$number",
        lastCallId = -1,
        number = number,
        e164 = e164,
        displayName = null,
        photoUri = null,
        contactId = null,
        lastType = CallType.OUTGOING,
        lastDate = 0,
        durationSec = 0,
        count = 0,
        incomingCount = 0,
        outgoingCount = 0,
        missedCount = 0,
        rejectedCount = 0,
        totalDurationSec = 0,
        numbers = listOf(number),
        subscriptionLabel = null,
        subscriptionId = null
    )
}

private fun groupFromContact(contact: com.ogneliss.dialer.data.Contact): CallLogGroup {
    val primary = contact.numbers.firstOrNull()
    return CallLogGroup(
        key = "contact:${contact.id}",
        lastCallId = -1,
        number = primary?.value.orEmpty(),
        e164 = primary?.e164.orEmpty(),
        displayName = contact.displayName,
        photoUri = contact.photoUri,
        // -1 — «Мой контакт» без записи в книге (только профиль и SIM)
        contactId = contact.id.takeIf { it >= 0 },
        lastType = CallType.INCOMING,
        lastDate = 0,
        durationSec = 0,
        count = 0,
        incomingCount = 0,
        outgoingCount = 0,
        missedCount = 0,
        rejectedCount = 0,
        totalDurationSec = 0,
        numbers = contact.numbers.map { it.value },
        subscriptionLabel = null,
        subscriptionId = null,
        entries = emptyList()
    )
}

/**
 * НОМЕРА КАРТОЧКИ — ВСЕ НОМЕРА КОНТАКТА (08.12.2026, жалобы пользователей: «в журнале
 * у сохранённого контакта видны не все номера, а только тот, с которого поступил вызов,
 * особенно если группировка не полная»).
 *
 * Было: раздел «Номера», QR-код и «Поделиться» брали номера группы журнала
 * (CallLogGroup.numbers) — только те, с которых были вызовы этой строки. При группировке
 * «Подряд идущие» и «Вызовы абонента по дням» в строке обычно один номер, при «Все вызовы
 * абонента» — те, с которых хоть раз звонили. Остальных номеров контакта карточка из журнала
 * не показывала; из контактов (groupFromContact) — показывала все.
 *
 * Стало: номера контакта в порядке книги, за ними номера группы, которых в контакте нет
 * (номер убрали из контакта, а вызовы с него остались в журнале). Повтор — тот же номер
 * целиком, с кодом страны и добавочным (DialTarget, 2.12.4): разные добавочные одного
 * номера — разные строки, как в группе журнала (2.9.34).
 */
internal fun cardNumbersOf(
    contact: com.ogneliss.dialer.data.Contact?,
    groupNumbers: List<String>
): List<String> =
    (contact?.numbers?.map { it.value }.orEmpty() + groupNumbers)
        .let(com.ogneliss.dialer.util.DialTarget::distinct)

// Одна аннотация на оба API: повторять @OptIn нельзя
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubscriberScreen(
    groupKey: String,
    vm: DialerViewModel,
    /*
     * Чёрный и белый списки. Сюда вело окно «Заблокирован маской» —
     * с 2.1.0 его нет (номер под маской разблокируется сразу, разбор
     * у blockingMask). Параметр остаётся, пока его передаёт RootScreen.
     */
    @Suppress("UNUSED_PARAMETER") onOpenBlockLists: () -> Unit,
    onBack: () -> Unit,
    /**
     * Стрелка «назад». Нет — когда карточка стоит правой панелью рядом
     * с журналом (планшет): «назад» там — выбрать другую запись слева.
     */
    showBack: Boolean = true,
    /**
     * Панель «Сведения» поверх беседы (2.11.0, docs/CONVERSATION_CONCEPT.md): шторкой
     * снизу, без ленты «История» — звонки и SMS уже в беседе под шторкой — и без
     * отступов под строку состояния (шторка до неё не доходит).
     */
    panel: Boolean = false,
    /** «Новая группа» из «Ещё → В группу SMS» (2.11.14): редактор с этим номером; null — без неё. */
    onNewSmsGroup: ((String) -> Unit)? = null
) {
    val state by vm.state.collectAsStateWithLifecycle()
    /*
     * «МОЙ КОНТАКТ» (2.1.0): ключ OWN_CARD_KEY. Собирается из профиля «Я»,
     * всех контактов со своими номерами и номеров SIM (ContactMatch.ownContact).
     */
    val isOwnCard = groupKey == OWN_CARD_KEY
    val ownNumberPref by vm.ownNumber.collectAsStateWithLifecycle()
    val ownProfile by vm.ownProfile.collectAsStateWithLifecycle()
    if (isOwnCard) LaunchedEffect(Unit) { vm.refreshOwnProfile() }
    val ownContact = remember(isOwnCard, state.contacts, ownProfile, ownNumberPref, state.sims) {
        if (!isOwnCard) null
        else com.ogneliss.dialer.data.ContactMatch.ownContact(
            contacts = state.contacts,
            profile = ownProfile,
            ownNumbers = com.ogneliss.dialer.data.ContactMatch.ownNumbers(ownNumberPref, state.sims.map { it.number })
        )
    }
    /**
     * Карточка открывается двумя путями: из журнала (есть готовая группа)
     * и из списка контактов (звонков может не быть вовсе).
     *
     * Во втором случае группа собирается из данных контакта — иначе
     * контакт, которому ни разу не звонили, нельзя было бы открыть,
     * а именно ему чаще всего и нужна заметка.
     */
    /*
     * ПОИСК АБОНЕНТА ПО КЛЮЧУ.
     *
     * Три источника, по убыванию точности:
     *
     * 1. Ключ записи журнала — карточка открыта из списка вызовов.
     *
     * 2. «contact:id» — из списка контактов. Записей журнала может
     *    не быть вовсе, если человеку ещё не звонили.
     *
     * 3. «number:...» — из уведомления напоминания. Номер может
     *    не найтись ни в журнале, ни в контактах: запись могли удалить,
     *    а контакта никогда и не было. Тогда собираем карточку
     *    из одного номера — показать её всё равно лучше, чем закрыть
     *    экран сразу после нажатия на уведомление.
     */
    /*
     * ВЫБРАННЫЙ НОМЕР (2.12.4, разбор — CardTarget.kt). Выбор — на эту карточку, переживает
     * поворот; основной номер в книге он не меняет. Ниже всё, что про номер (звонок, SMS, заметка,
     * отметка, блокировка, напоминание), берётся у group — группы для этого номера; что про
     * человека (фото, все номера, история) — у cardGroup.
     */
    val choices = androidx.compose.runtime.saveable.rememberSaveable(saver = CardChoices.Saver) { CardChoices(groupKey) }
    // Панель «Сведения» и широкий экран меняют карточку на месте — чужой выбор не переносим
    if (choices.cardKey != groupKey) choices.startOver(groupKey)
    val pickedNumber by choices.number
    val found = remember(groupKey, state.callLog, state.contacts, ownContact, pickedNumber) {
        val card = ownContact?.let { groupFromContact(it) }
            ?: state.callLog.firstOrNull { it.key == groupKey }
            /*
             * Запасной путь: тот же абонент, другая последняя запись.
             *
             * Ключ карточки — «абонент#номер_записи». После нового звонка
             * номер последней записи меняется, и ключ, взятый со строки
             * журнала мгновением раньше, уже не совпадает. Раньше карточка
             * в этом случае закрывалась сразу — нажатие выглядело
             * пустым. Теперь открывается свежая группа того же абонента.
             */
            ?: groupKey.substringBefore('#').takeIf { '#' in groupKey }?.let { subscriber ->
                state.callLog.firstOrNull { it.key.substringBefore('#') == subscriber }
            }
            ?: groupKey.removePrefix("contact:").toLongOrNull()
                ?.let { id -> state.contacts.firstOrNull { it.id == id } }
                ?.let { contact -> groupFromContact(contact) }
            ?: groupKey.takeIf { it.startsWith("number:") }
                ?.removePrefix("number:")
                ?.let { number -> groupFromNumber(number, state) }
            // Голый номер — ключ из старых мест (закреплённые без звонков
            // до 1.2.4, ярлыки): тоже открываем по номеру, а не закрываемся
            ?: groupKey.takeIf { BARE_NUMBER.matches(it) }
                ?.let { number -> groupFromNumber(number, state) }
        card?.let { it to it.forNumber(pickedNumber) }
    }

    if (found == null) {
        // Группа могла исчезнуть после удаления записей — не показываем пустоту.
        // Но пишем в журнал: молчаливое закрытие со стороны выглядит как
        // «нажатие не сработало», и без записи причину не найти
        LaunchedEffect(Unit) {
            Logger.w("Card", "Группа не найдена, карточка закрыта: ${Logger.maskKey(groupKey)}")
            onBack()
        }
        return
    }
    val (cardGroup, group) = found

    /*
     * НОМЕР СКРЫТ (2.6.0, автор: «Неизвестный номер никак не определяется»,
     * NumberPresentation). Заголовок — «Номер скрыт» (или «Номер не определён»,
     * «Таксофон»); разделов «Номера», заметки и отметки нет — они по номеру;
     * кнопки «Написать», «Напомнить», «Позвонить», «В контакты» — серые, как
     * у системного диалера; в «Ещё» — блокировка всех скрытых номеров
     * (настройка «Блокировать скрытые номера») и удаление истории.
     */
    val hiddenNumber = group.presentation.hidden
    val hiddenContext = LocalContext.current

    /*
     * История вызовов.
     *
     * Если карточка открыта из журнала, записи уже есть в группе.
     * Если из списка контактов — их там нет: загруженная страница журнала
     * могла не дойти до звонков этому человеку. Тогда запрашиваем
     * отдельно, запросом с условием по номеру.
     */
    /*
     * 2.1.0: история — по ВСЕМ номерам контакта карточки, а не только
     * по номерам группы журнала. Было: из журнала карточка брала записи
     * своей группы — при группировке «подряд» это лишь последняя серия
     * звонков, и звонки на второй номер не попадали. Теперь журнал
     * запрашивается по каждому номеру контакта всегда.
     */
    val historyNumbers = remember(cardGroup.numbers, cardGroup.contactId, cardGroup.e164, state.contacts, ownContact) {
        val contact = ownContact ?: state.contacts.firstOrNull { it.id == cardGroup.contactId }
            ?: com.ogneliss.dialer.data.ContactMatch.bestFor(state.contacts, cardGroup.e164)
        (contact?.numbers?.map { it.value }.orEmpty() + cardGroup.numbers)
            .filter { it.isNotBlank() }
            .distinctBy { com.ogneliss.dialer.data.CallLogGrouper.tailKey(PhoneFormatter.toE164(it)) ?: it }
    }
    val historyState = produceState(initialValue = cardGroup.entries, cardGroup.key, historyNumbers, panel) {
        // Панель «Сведения» (2.11.0): ленты нет — и читать незачем
        if (panel) return@produceState
        value = historyNumbers
            .flatMap { number -> suspendRunCatching { vm.historyFor(number) }.getOrDefault(emptyList()) }
            .distinctBy { it.id }
            .sortedByDescending { it.date }
            .ifEmpty { cardGroup.entries }
    }
    val history by historyState
    // SMS с этими номерами — в ту же ленту (только с ролью SMS: без неё читать нельзя)
    val historyContext = LocalContext.current.applicationContext
    val smsHistoryState = produceState(initialValue = emptyList<com.ogneliss.dialer.sms.Message>(), historyNumbers, panel) {
        if (panel) return@produceState
        value = withContext(Dispatchers.IO) {
            suspendRunCatching {
                com.ogneliss.dialer.sms.MessageStore.withNumbers(historyContext, historyNumbers)
            }.getOrDefault(emptyList())
        }
    }
    val smsHistory by smsHistoryState
    val historyFilterState = choices.historyKind
    var historyFilter by historyFilterState
    /** История — только выбранного номера (2.12.4). */
    val historyOneNumberState = choices.historyOneNumber
    val historyOneNumber by historyOneNumberState
    // Один строковый ключ вместо трёх: remember с пятью ключами собирает массив на каждой перерисовке
    val timelineKey = if (historyOneNumber) "${historyFilter.name} ${group.number}" else historyFilter.name
    val timeline = remember(history, smsHistory, timelineKey) {
        fun fits(number: String) = !historyOneNumber || sameCardNumber(number, group.number)
        val calls = if (historyFilter == HistoryFilter.SMS) emptyList() else history.filter { fits(it.number) }.map { HistoryItem.Call(it) }
        val sms = if (historyFilter == HistoryFilter.CALLS) emptyList() else smsHistory.filter { fits(it.address) }.map { HistoryItem.Sms(it) }
        (calls + sms).sortedByDescending { it.date }
    }

    /*
     * История свёрнута по умолчанию.
     *
     * Разворачивать её при каждом открытии карточки незачем: чаще
     * смотрят на последний звонок и кнопки действий, а не на список
     * за полгода.
     */
    /*
     * ОБНОВЛЕНИЕ ПРИ ОТКРЫТИИ КАРТОЧКИ.
     *
     * ── Зачем ──────────────────────────────────────────────────────────────
     * Вы заметили, что при входе в карточку сведения в журнале
     * обновляются — то есть до этого они были неполными.
     *
     * Причина в том, что карточка сама ничего не запрашивала: она
     * ждала, пока данные придут попутно, с очередным обновлением
     * журнала. А оно могло случиться и через десять секунд.
     *
     * Теперь карточка обновляет данные при открытии, как и журнал.
     * Кэш при этом делает первое появление мгновенным: сведения уже
     * есть, а чтение лишь уточняет их.
     */
    LaunchedEffect(cardGroup.e164) { vm.refresh() }

    val historyExpandedState = remember { mutableStateOf(false) }
    var historyExpanded by historyExpandedState

    // QR-код с визиткой: поделиться номером при встрече
    val showQrState = remember { mutableStateOf(false) }
    var showQr by showQrState

    // Отправка визитки: нужен контекст и заголовок выбора приложения
    val context = androidx.compose.ui.platform.LocalContext.current
    val shareTitle = stringResource(R.string.action_share)

    val showStatsState = remember { mutableStateOf(false) }
    var showStats by showStatsState

    CardStatsSheet(history = history, showStatsState = showStatsState)

    CardQrSheet(state = state, ownContact = ownContact, group = group, showQrState = showQrState)

    /*
     * Номер уже заблокирован.
     *
     * Читается из правил блокировки, а не из состояния кнопки: правило
     * могли добавить из журнала, из настроек или свайпом, и карточка
     * обязана это показывать.
     */
    val blockedNumbers by vm.rules.collectAsStateWithLifecycle(initialValue = emptyList())
    val isBlocked = remember(blockedNumbers, group.e164) {
        // kind хранится строкой: "block" | "allow". Сравнение
        // с RuleKind не проходит по типу
        blockedNumbers.any { it.pattern == group.e164 && it.kind == "block" }
    }

    /*
     * ТРЕТЬЕ СОСТОЯНИЕ: НОМЕР ПОД МАСКОЙ.
     *
     * Своего правила у номера нет, но он попадает под маску вида 8800*.
     * Снимать маску отсюда нельзя — разблокировался бы весь диапазон.
     *
     * Было: кнопка «По маске» открывала окно с объяснением и переходом
     * в чёрный список. Стало (2.1.0, правило автора 07.11.2026 «не
     * объяснять — выполнить»): «Разблокировать» сразу — номер уходит
     * в белый список, он сильнее маски; снизу «Отменить» (vm.allowNumber).
     * Номер уже в белом списке — под маской он не заблокирован.
     */
    val blockingMask = remember(blockedNumbers, group.e164) {
        val allowed = blockedNumbers.any { it.isAllow && RulePattern.matches(it.pattern, group.e164) }
        if (isBlocked || allowed) null
        else blockedNumbers.firstOrNull {
            it.isBlock && it.isMask && RulePattern.matches(it.pattern, group.e164)
        }?.pattern
    }

    var exporting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Пока собирается выгрузка, показываем индикатор: на сотне записей
    // это заметная пауза, и без отклика кажется, что нажатие не прошло
    CardExportProgress(exporting = exporting)

    /*
     * «Ещё → Выгрузить историю» (2.1.0, ошибка с 1.5.5): пункт ставил
     * «Готовим…» и больше ничего — выгрузку никто не запускал, и окно
     * ожидания висело до выхода из карточки, а окно «Не удалось
     * подготовить выгрузку» не показывалось никогда. Стало: текст
     * собирается (vm.buildHistoryExport), окно ожидания гаснет, и текст
     * уходит в системный лист «Поделиться» — сохранить файлом можно
     * оттуда же (разбор в ExportShare). Не собралось — окно просто
     * гаснет, причина — в журнале разработчика (ExportController).
     */
    val startExport: () -> Unit = {
        if (!exporting) {
            exporting = true
            scope.launch {
                val text = vm.buildHistoryExport(group)
                exporting = false
                if (text != null) {
                    ExportShare.shareText(
                        context = context,
                        text = text,
                        subject = group.displayName?.takeIf { it.isNotBlank() }
                            ?: PhoneFormatter.format(group.number),
                        chooserTitle = shareTitle
                    )
                }
            }
        }
    }

    /*
     * Фотография запрашивается по номеру.
     *
     * group.photoUri — кэш журнала вызовов, который система заполняет
     * при звонке и часто оставляет пустым. Точечный запрос к книге
     * идёт по индексу PhoneLookup и занимает миллисекунды.
     */
    // Начальное — из уже загруженной книги (2.11.14): с кэшем журнала шапка сначала
    // рисовалась без фото и через мгновение перестраивалась под обложку
    val bookPhotoUri = remember(cardGroup.key, cardGroup.e164) {
        cardGroup.photoUri
            ?: (state.contacts.firstOrNull { it.id == cardGroup.contactId }
                ?: com.ogneliss.dialer.data.ContactMatch.bestFor(state.contacts, cardGroup.e164))?.photoUri
    }
    val ownPhotoUri by produceState<String?>(initialValue = bookPhotoUri, cardGroup.e164) {
        value = suspendRunCatching { vm.photoForNumber(cardGroup.number) }.getOrNull()
            ?: cardGroup.photoUri
    }

    /*
     * ЕСТЬ ЛИ АБОНЕНТ В КНИГЕ.
     *
     * ── Почему не group.contactId ──────────────────────────────────────────
     * Он разбирается из CACHED_LOOKUP_URI журнала, а на многих прошивках
     * последний сегмент этой строки — lookup-ключ, а не число. Разбор
     * возвращает null, и приложение считает контакт отсутствующим —
     * отсюда «Добавить номер» даже у тех, кто в книге давно.
     *
     * Проверка по загруженному списку контактов надёжна: номер
     * в формате E.164 есть у каждой записи.
     */
    val knownContactId = remember(state.contacts, cardGroup.e164, cardGroup.contactId) {
        /*
         * 2.1.0: сначала контакт самой карточки (открыта из контактов —
         * он и есть), иначе самый полный с этим номером. Было: первый по
         * алфавиту — номера, почта и фото приходили из разных дублей.
         */
        cardGroup.contactId?.takeIf { id -> state.contacts.any { it.id == id } }
            ?: com.ogneliss.dialer.data.ContactMatch.bestFor(state.contacts, cardGroup.e164)?.id
            ?: cardGroup.contactId
    }
    /*
     * Фото нет — своя картинка (2.8.0, AvatarPictures), если её показывать
     * в списках и карточках. Только для показа: ярлык на главный экран — по
     * настоящему фото.
     */
    val avatarPictures = com.ogneliss.dialer.ui.components.LocalAvatarPictures.current
    val photoUri = ownPhotoUri?.takeIf { it.isNotBlank() }
        ?: avatarPictures.forLists(known = knownContactId != null)

    // Мессенджеры контакта для кнопки «Написать» — из телефонной книги
    val appContext = LocalContext.current.applicationContext
    val messengerLinksState = produceState(emptyList<ContactMessengers.Link>(), knownContactId) {
        value = knownContactId?.let { id ->
            withContext(Dispatchers.IO) { ContactMessengers.linksFor(appContext, id) }
        } ?: emptyList()
    }
    val messengerLinks by messengerLinksState
    // «Мессенджеры для любого номера» (1.3.5): установленные, которых нет
    // у контакта в книге, — по номеру карточки
    val settingsNow by vm.settingsState.collectAsStateWithLifecycle()
    val byNumberMessengersState = produceState(emptyList<SwipeAction>(), settingsNow[SwitchSetting.MESSENGERS_ANY_NUMBER], messengerLinks) {
        value = if (settingsNow[SwitchSetting.MESSENGERS_ANY_NUMBER]) {
            val inBook = messengerLinks.map { it.kind }.toSet()
            withContext(Dispatchers.IO) { ExternalApps.installedMessengers(appContext) }
                .filter { it !in inBook }
        } else {
            emptyList()
        }
    }
    val byNumberMessengers by byNumberMessengersState
    val writeSheetOpenState = remember { mutableStateOf(false) }
    var writeSheetOpen by writeSheetOpenState
    /** Контакт карточки: из него берутся почта и даты. */
    val cardContact = remember(state.contacts, knownContactId, ownContact) {
        // «Мой контакт» — собранный из всех источников (почта, даты — тоже)
        ownContact ?: state.contacts.firstOrNull { it.id == knownContactId }
    }
    /** Номера карточки: все номера контакта и номера строки журнала (разбор у cardNumbersOf). */
    val cardNumbers = remember(cardContact, group.numbers) { cardNumbersOf(cardContact, group.numbers) }
    // Контакт правили, а выбранного номера в нём больше нет — выбор снимается, а не звонит на старый
    val pickedGone = cardContact != null && pickedNumber?.let { chosen -> cardNumbers.none { sameCardNumber(it, chosen) } } == true
    LaunchedEffect(pickedGone) { if (pickedGone) choices.unpick() }
    val targetClear = isTargetClear(
        picked = pickedNumber != null, numbers = cardNumbers.size,
        // Карточка контакта без записи журнала; «number:…» уже выбрал номер ключом
        fromContacts = cardGroup.lastCallId < 0 && groupKey.startsWith("contact:"),
        hasPrimary = cardContact?.numbers.orEmpty().any { it.primary }
    )
    /*
     * ОДИН СПИСОК НОМЕРОВ НА КАРТОЧКУ (2.12.4, P0·2): строки, выбор и «Позвонить». Было: у выбора
     * свой список, по последним цифрам без добавочного, — номеров в нём бывало меньше, чем строк,
     * и «Позвонить» при невыбранном номере звонило на первый.
     */
    val cardNumberOptions = remember(cardContact, group.numbers) {
        val labels = cardContact?.numbers.orEmpty().associate { com.ogneliss.dialer.util.DialTarget.key(it.value) to it.label }
        cardNumbers.map {
            com.ogneliss.dialer.ui.components.CardNumber(
                it, labels[com.ogneliss.dialer.util.DialTarget.key(it)]?.takeIf { l -> l.isNotBlank() }, operator = null
            )
        }
    }
    /** Вид выбранного номера — «Рабочий»; null — номер один или вида нет. */
    val targetLabel = cardNumberOptions.takeIf { it.size > 1 }?.firstOrNull { sameCardNumber(it.value, group.number) }?.label
    // Карту вынули или «Только SIM N» — прежний выбор не действует
    val cardCall = CardCall(targetClear, choices.sim.intValue.takeIf { slot -> vm.outgoingSims().any { it.slotIndex == slot } } ?: -1)
    val pickForState = remember { mutableStateOf<PickFor?>(null) }
    CardNumberPick(
        vm = vm, group = group, pickForState = pickForState, options = cardNumberOptions, choices = choices,
        onWrite = { number ->
            if (messengerLinks.isEmpty() && byNumberMessengers.isEmpty()) vm.openSms(number) else writeSheetOpen = true
        }
    )
    val simPickState = remember { mutableStateOf(false) }
    CardSimPick(vm = vm, group = group, openState = simPickState, choices = choices)
    CardWriteSheet(
        vm = vm, state = state, group = group, options = cardNumberOptions,
        messengerLinksState = messengerLinksState, byNumberMessengersState = byNumberMessengersState, writeSheetOpenState = writeSheetOpenState
    )

    /*
     * «Ещё → В группу SMS» (2.11.14): та же шторка, что у карточек действий журнала
     * (RecordActionCards). Группы живут в разделе SMS — пока приложение не SMS
     * по умолчанию, их нет и там, и пункта нет.
     */
    val smsGroupsAvailable = remember { com.ogneliss.dialer.sms.SmsRole.isDefault(appContext) }
    var smsGroupSheet by remember { mutableStateOf(false) }
    if (smsGroupSheet) {
        val smsGroups by vm.smsGroups.collectAsStateWithLifecycle()
        val bookNumbers = remember(cardContact) {
            cardContact?.numbers?.distinctBy { com.ogneliss.dialer.util.DialTarget.key(it.value) }.orEmpty()
        }
        com.ogneliss.dialer.ui.conversation.AddToGroupSheet(
            title = stringResource(R.string.sms_group_add_to),
            numbers = if (bookNumbers.size >= 2) {
                bookNumbers.map { it.value to it.label.takeIf { l -> l.isNotBlank() } }
            } else listOf(group.number to null),
            initial = bookNumbers.firstOrNull { it.e164 == group.e164 }?.value ?: group.number,
            smsGroups = smsGroups,
            onAdd = { g, address ->
                vm.saveSmsGroup(g.copy(members = g.members + com.ogneliss.dialer.sms.smsPinKey(address)))
                smsGroupSheet = false
            },
            onCreate = onNewSmsGroup?.let { create -> { address -> smsGroupSheet = false; create(address) } },
            onDismiss = { smsGroupSheet = false }
        )
    }

    /*
     * «Поделиться» текстом — общее для ряда кнопок и меню: у номера
     * не из книги на его месте в ряду «В контакты» (1.7.0), а сам
     * пункт уходит в «Ещё».
     */
    val shareCard: () -> Unit = {
        val name = group.displayName?.takeIf { it.isNotBlank() }
            ?: PhoneFormatter.format(group.number)
        ExportShare.shareText(
            context = context,
            // Читаемый текст, а не vCard: получатель видит имя и номера,
            // а не служебную разметку. vCard остаётся в QR-коде,
            // где его читает камера
            text = ContactQr.plainText(name, cardNumbers, cardContact?.emails.orEmpty()),
            subject = name,
            chooserTitle = shareTitle
        )
    }


    /*
     * ДИАЛОГ НАПОМИНАНИЯ ПОКАЗЫВАЕТСЯ ЗДЕСЬ ЖЕ.
     *
     * Раньше он жил только на главном экране, а кнопка — в карточке
     * абонента: диалог всплывал не при нажатии, а когда карточку
     * закрывали. Человек уже забывал, что нажимал.
     *
     * Правило: диалог живёт на том экране, где стоит вызывающая
     * его кнопка.
     */
    val reminderFor by vm.reminderRequest.collectAsStateWithLifecycle()
    /** Выбранное время напоминания: открывает окно выбора даты и времени. */
    val pendingReminderAtState = remember { mutableStateOf<Long?>(null) }
    var pendingReminderAt by pendingReminderAtState

    /** Напоминание для этого номера, если назначено. */
    val reminders by vm.activeReminders.collectAsStateWithLifecycle()
    val reminderKey = remember(group.number) { com.ogneliss.dialer.util.DialTarget.key(group.number) }
    val reminder = reminders.firstOrNull { it.e164 == reminderKey }

    val reminderDateFormat = remember {
        java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.MEDIUM,
            java.text.DateFormat.SHORT
        )
    }

    CardReminderPicker(vm = vm, reminderFor = reminderFor, targetLabel = targetLabel, several = cardNumbers.size > 1, pendingReminderAtState = pendingReminderAtState)

    CardReminderConfirm(vm = vm, group = group, targetLabel = targetLabel, several = cardNumbers.size > 1, pendingReminderAtState = pendingReminderAtState)

    /*
     * ДРУГИЕ КОНТАКТЫ С ЭТИМ ЖЕ НОМЕРОМ.
     *
     * ── Зачем показывать ───────────────────────────────────────────────────
     * Номер бывает записан на нескольких контактов: рабочий телефон
     * человека и организации, задвоившийся после синхронизации контакт,
     * общий семейный номер.
     *
     * Карточка показывает первого по алфавиту — выбор предсказуемый,
     * но человек об этом не знает и может решить, что остальные записи
     * пропали.
     *
     * Подпись снимает вопрос: видно, что записей несколько, и какие
     * именно.
     */
    val sameNumberContacts = remember(state.contacts, group.e164) {
        state.contacts
            .filter { contact -> contact.numbers.any { it.e164 == group.e164 } }
            .sortedBy { it.displayName.lowercase() }
    }

    /*
     * Отклик на необратимое: блокировка, снятие блокировки, удаление
     * напоминания. Разбор — в ActionHaptics.
     */
    val haptics = rememberActionHaptics()

    /*
     * Карточки действий с номером — по долгому нажатию на строку номера
     * (1.5.8, обзор интерфейса, У1). Место нажатия — для стопки карточек,
     * как в журнале и контактах.
     */
    val touchAnchor = rememberTouchAnchor()
    val numberCardsState = remember { mutableStateOf<NumberCardsTarget?>(null) }
    var numberCards by numberCardsState
    val numberCardsAnchorState = remember { mutableStateOf<Float?>(null) }
    var numberCardsAnchor by numberCardsAnchorState

    // Блокировка — из меню «Ещё» (1.3.5); логика прежней кнопки «Блок».
// На уровне функции, а не в содержимом экрана: меню вызывается из верхней
// панели (topBar) — соседнего блока, откуда локальные переменные
// содержимого не видны (ошибка сборки 05.10.2026)
    val moreOpenState = remember { mutableStateOf(false) }
    var moreOpen by moreOpenState

    /*
     * ВЫБОР SIM ДОЛГИМ НАЖАТИЕМ (1.7.0; с 1.8.0 — общими карточками
     * SimChoiceOverlay из RootScreen, vm.chooseSim). Касание — как раньше:
     * запомненная для номера карта или общая по умолчанию. Одна карта —
     * долгого нажатия нет.
     */
    // 2.12.4: «Только SIM 1» — выбирать не из чего. Было: касание «SIM 1 ▾» («сменить») сразу звонило
    val multiSim = com.ogneliss.dialer.data.SimCallPlan.outgoing(state.sims, settingsNow.outgoingSim.slot).size > 1
    // Слот SIM по аккаунту записи журнала — считается один раз на аккаунт (2.1.3)
    val callSlots = remember(state.sims) { HashMap<String?, Int?>() }
    // В меню места много — полные подписи, а не «Блок» / «Разблок.»
    val blockLabelRes = when {
        // Скрытый номер — блокировка всех скрытых (2.6.0)
        hiddenNumber -> if (settingsNow[SwitchSetting.BLOCK_HIDDEN]) R.string.card_unblock_hidden else R.string.card_block_hidden
        isBlocked || blockingMask != null -> R.string.action_unblock
        else -> R.string.action_block
    }
    val onBlockAction: () -> Unit = {
        haptics()
        when {
            hiddenNumber -> vm.setSwitch("block_hidden", !settingsNow[SwitchSetting.BLOCK_HIDDEN])
            isBlocked -> vm.removeRule(group.e164)
            // Под маской — в белый список с «Отменить» (2.1.0, разбор у blockingMask)
            blockingMask != null -> vm.allowNumber(group.e164)
            else -> vm.blockNumber(group.e164)
        }
    }


    val note = state.notes[group.e164]
    // С 1.1.1 отметка отдельно от заметки — разбор в SpamMarkEntity
    val spamMark = state.spamMarks[group.e164]?.type
    /*
     * Отметка «Спам / Мошенники» у контактов из книги (1.3.4, 05.10.2026,
     * задача автора). Целый блок отметки у «Любимой» — лишний: своих
     * контактов спамом не отмечают. Блок виден у незнакомых номеров,
     * у контакта — если отметка уже стоит (её видно и можно снять) или
     * если её попросили через «Ещё» → «Отметить как спам».
     */
    var markRequested by remember(group.e164) { mutableStateOf(false) }
    val showMarkSection = !hiddenNumber && (knownContactId == null || spamMark != null || markRequested)
    val editingNoteState = remember { mutableStateOf(false) }
    var editingNote by editingNoteState
    var confirmDelete by remember { mutableStateOf(false) }

    // Выбор мелодии открывает системный диалог: он показывает и встроенные
    // звуки, и файлы пользователя, и не требует доступа к аудиофайлам
    val ringtoneTitle = stringResource(R.string.contact_ringtone)
    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        group.contactId?.let { id ->
            vm.setCustomRingtone(id, RingtonePicker.extractResult(result.data))
        }
    }
    /*
     * ЗАГОЛОВОК КАРТОЧКИ.
     *
     * takeIf { isNotBlank() } обязателен. Для номера, которого нет
     * в книге, группа отдаёт displayName ПУСТОЙ СТРОКОЙ, а не null,
     * поэтому оператор ?: не срабатывал: заголовок оставался пустым,
     * шапка выглядела незагрузившейся, и понять, чья это карточка,
     * можно было только по списку номеров ниже.
     *
     * Это же значение уходит в ярлык на рабочий стол и в подпись
     * фотографии для чтения с экрана — там пустая строка была бы
     * ещё заметнее.
     */
    /*
     * ══════════════════════════════════════════════════════════════════════
     * ЧЕМ ПОДПИСАНА КАРТОЧКА: ИМЯ, ЗАМЕТКА ИЛИ НОМЕР
     * ══════════════════════════════════════════════════════════════════════
     * Порядок тот же, что в журнале, и это не совпадение: человек видит
     * строку в списке и открывает её — подпись обязана совпасть,
     * иначе кажется, что открылось не то.
     *
     *   1. имя из книги — самое точное, что у нас есть;
     *   2. заметка — то, что человек написал сам: «Замер мебели».
     *      Для номера не из книги это единственное осмысленное имя;
     *   3. номер — когда больше нечего сказать.
     */
    /*
     * ИМЯ — ИЗ КНИГИ, А НЕ ИЗ ЖУРНАЛА (1.7.0).
     *
     * Автор, 24.10: «некоторые контакты хоть и имеют портрет, но
     * отображают только номер… после звонка опять обновилось правильно».
     * Фото карточка брала из книги (knownContactId), а имя — из записи
     * журнала: его система пишет в момент звонка и не обновляет, если
     * контакт сохранили позже. Теперь, если номер есть в книге, имя — оттуда,
     * того же контакта, что и фото (первого по алфавиту), в форме из
     * «Как показывать имя» (1.6.2, data/ContactNames.kt). Номера в книге
     * нет — имя из журнала, как было.
     */
    val nameFormat = settingsNow.contactNameFormat
    val shownName = remember(state.contacts, knownContactId, group.displayName, nameFormat) {
        state.contacts.firstOrNull { it.id == knownContactId }
            ?.let { book -> ContactNames.shown(book, nameFormat) }
            ?: group.displayName
    }
    // Оператор и регион под заголовком — по настройке, как в журнале (1.7.0)
    val numberInfoLabels = com.ogneliss.dialer.ui.components.rememberNumberInfoLabels()
    val infoLine = remember(state.numberInfo, group.e164, knownContactId, settingsNow.carrierInfo) {
        when (settingsNow.carrierInfo) {
            com.ogneliss.dialer.settings.CarrierInfoMode.HIDDEN -> null
            com.ogneliss.dialer.settings.CarrierInfoMode.ALL ->
                numberInfoLabels.infoSummary(state.numberInfo[group.e164])
            com.ogneliss.dialer.settings.CarrierInfoMode.UNKNOWN_ONLY ->
                if (knownContactId != null) null
                else numberInfoLabels.infoSummary(state.numberInfo[group.e164])
        }
    }
    /*
     * ИМЯ ОТ ОПЕРАТОРА (1.8.0, «маркировка звонков»): разбор в data/NetworkNames.kt.
     * Только у номера не из книги — книга и заметка человека важнее сети,
     * и порядок тот же, что в журнале: имя, заметка, имя от оператора, номер.
     */
    val operatorName by produceState<String?>(null, group.e164, knownContactId, shownName) {
        value = if (knownContactId == null && shownName.isNullOrBlank()) {
            vm.networkNameOf(group.e164)
        } else null
    }
    val noteTitle = note?.note?.takeIf { it.isNotBlank() }
    val title = shownName?.takeIf { it.isNotBlank() }
        ?: noteTitle
        ?: operatorName
        ?: if (hiddenNumber) com.ogneliss.dialer.ui.components.hiddenNumberLabel(hiddenContext, group.presentation)
        else PhoneFormatter.format(group.number)
    // Чья подпись в заголовке — видно строкой ниже, как в журнале
    val networkLineText = operatorName?.let { name ->
        if (noteTitle != null) stringResource(R.string.cnap_source_named, name)
        else listOfNotNull(stringResource(R.string.cnap_source_line), infoLine).joinToString(" · ")
    }
    val headerInfoLine = networkLineText ?: infoLine
    /*
     * ОРГАНИЗАЦИЯ ПОД ИМЕНЕМ (2.6.0, вместе с поиском по организации —
     * форум, oleg_p). У делового контакта «Газпромбанк, менеджер» говорит
     * больше имени; раньше её было видно только в редакторе.
     */
    val organizationLine = cardContact?.organizationLine?.takeIf { it.isNotBlank() }


    /*
     * ══════════════════════════════════════════════════════════════════════
     * СТРОКА ЗАГОЛОВКА НАД ОБЛОЖКОЙ
     * ══════════════════════════════════════════════════════════════════════
     * Обложка уходит под строку заголовка до верха экрана. Пока она там:
     *
     * • строка заголовка прозрачная, значки белые (сверху на фото лёгкое
     *   затемнение — на светлых фото белое иначе терялось бы);
     * • значки строки состояния (часы, батарея) — тоже светлые;
     * • имени в заголовке нет: оно под фото, второй раз не нужно.
     *
     * Когда шапка уехала вверх, строка заголовка становится обычной:
     * непрозрачная, тёмные значки, имя в заголовке — чтобы было видно,
     * чья это карточка.
     *
     * В две колонки (телефон лёжа) обложка в левой колонке, под строку
     * заголовка не уходит — там всё как раньше, только без имени
     * в заголовке: оно всегда видно слева.
     */
    val cardListState = rememberLazyListState()
    // Фото на весь экран по нажатию на обложку (1.8.4): адрес открытого снимка
    val photoViewerState = remember { mutableStateOf<String?>(null) }
    var photoViewer by photoViewerState
    CardPhotoViewer(title = title, photoViewerState = photoViewerState)
    val cardTwoColumns = LocalWindowLayout.current.hasRoomForSidePanel
    val coverBehindBar = !photoUri.isNullOrBlank() && !cardTwoColumns
    /*
     * ══════════════════════════════════════════════════════════════════════
     * СТРОКА ЗАГОЛОВКА — ПО ПРОКРУТКЕ, А НЕ ПЕРЕКЛЮЧАТЕЛЕМ
     * ══════════════════════════════════════════════════════════════════════
     * Первая версия (1.1.3) переключала строку заголовка одним событием —
     * «шапка целиком уехала». Из этого вышло три ошибки, найденные
     * на устройстве:
     *
     * 1. Имя в заголовке появлялось, только когда уезжали и кнопки
     *    действий под именем, — а не само имя.
     * 2. Мигание — только в светлой теме, что и подсказало причину.
     *    Цвет анимировался от Color.Transparent к фону. Но Transparent —
     *    это прозрачный ЧЁРНЫЙ (0, 0, 0, 0), и по дороге к белому цвет
     *    проходил через серый: строка на миг темнела. В тёмной теме
     *    фон и так тёмный — промежуточного серого не видно. Теперь
     *    меняется только прозрачность самого цвета фона, а сам цвет
     *    не меняется — темнеть нечему.
     * 3. Невидимые значки. Пока шапка не уехала целиком, значки
     *    оставались белыми — даже когда фото уже скрылось и под ними
     *    белый фон. «Назад» и меню пропадали, а вместе с ними и часы
     *    со строки состояния, которую я делал светлой над обложкой.
     *
     * Теперь всё ведёт положение прокрутки:
     *
     * • подложка строки проявляется плавно, ровно по мере того как фото
     *   уходит под неё, и становится полностью непрозрачной, когда фото
     *   скрылось, — ничего не просвечивает;
     * • значки — белые над фото и тёмные над фоном, переход по той же
     *   прокрутке;
     * • имя в заголовке появляется, когда само имя под фото уехало под
     *   строку заголовка, — измеряется по его настоящему положению
     *   на экране.
     *
     * Строку состояния больше не трогаем: наше окно не заходит под неё
     * (отступы корня приложения), значит, над ней никогда нет фото —
     * светлые значки на светлом фоне просто исчезали.
     *
     * ── 1.5.8: фото — до верха экрана (обзор интерфейса, У3) ───────────────
     * Корень больше не отступает сверху (разбор в RootScreen): обложка
     * уходит и под строку заголовка, и под строку состояния, как в профиле
     * Telegram. Значки строки состояния — светлые, пока под ними фото
     * (LightStatusIconsOnPhoto — тот же приём, что на экране вызова),
     * и прежние, когда строка заголовка стала непрозрачной. На планшете,
     * где карточка — правая половина, часы стоят над журналом: там всё
     * как раньше, фото под строку состояния не уходит (ListDetailHost).
     */
    val density = LocalDensity.current
    val coverHeightPxState = remember { mutableIntStateOf(0) }
    var coverHeightPx by coverHeightPxState
    val nameBottomInRootState = remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var nameBottomInRoot by nameBottomInRootState
    var barBottomInRoot by remember { mutableFloatStateOf(0f) }

    /*
     * Фото под строкой состояния — только когда карточка на весь экран
     * и начинается с самого верха. Над ней может стоять баннер «Сделать
     * основным» — тогда под часами он, а не фото, и значки должны
     * остаться тёмными: светлые на светлом баннере пропали бы.
     * Место карточки меряется, а не угадывается (cardTopInRoot).
     */
    var cardTopInRoot by remember { mutableFloatStateOf(0f) }
    val coverUnderStatusBar = coverBehindBar && showBack && cardTopInRoot < 1f
    val statusBarPx = if (coverUnderStatusBar) WindowInsets.statusBars.getTop(density) else 0
    val coverProgress by remember(coverBehindBar, statusBarPx) {
        derivedStateOf {
            if (!coverBehindBar) return@derivedStateOf 1f
            if (cardListState.firstVisibleItemIndex > 0) return@derivedStateOf 1f
            // Строка заголовка — и строка состояния над ней, если фото под ней
            val barPx = with(density) { 64.dp.toPx() } + statusBarPx
            val travel = (coverHeightPx - barPx).coerceAtLeast(1f)
            /*
             * Подложка — только на последних 120 dp пути (2.12.4). Было: с первого пикселя, и поверх
             * фото, пока его видно почти целиком, лежала полупрозрачная полоса с резким краем.
             */
            val fade = with(density) { COVER_BAR_FADE.toPx() }.coerceAtMost(travel)
            ((cardListState.firstVisibleItemScrollOffset - (travel - fade)) / fade).coerceIn(0f, 1f)
        }
    }
    val nameHidden by remember {
        derivedStateOf {
            cardListState.firstVisibleItemIndex > 0 || nameBottomInRoot <= barBottomInRoot
        }
    }
    val showBarTitle = !cardTwoColumns && nameHidden
    val cardScrolled by remember { derivedStateOf { cardListState.canScrollBackward } }

    /*
     * СТЕКЛЯННАЯ КАРТОЧКА (2.10.6, разбор — CardGlass.kt). Фон с пятнами
     * света рисуется под каркасом (его containerColor — прозрачный), разделы —
     * матовым стеклом. Нет на высоком контрасте и на чёрном фоне.
     */
    val tintedPage = com.ogneliss.dialer.ui.theme.OgnelissTheme.pageColor(com.ogneliss.dialer.ui.theme.PageTone.TINTED)
    val cardDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardLights = if (cardGlassAllowed()) rememberCardLights(photoUri, tintedPage) else null
    val cardSurface = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.card
    val cardHero = com.ogneliss.dialer.ui.theme.OgnelissTheme.surfaces.hero
    val cardKey = com.ogneliss.dialer.ui.theme.PanelColors.key()
    val cardGlass = cardLights?.let { lights ->
        remember(cardSurface, cardDark, lights.glow, cardHero, cardKey) {
            // «Малахит» (2.12.4): под карточками ровный тон, а не свет — стеклу нечего преломлять
            if (cardHero.isSpecified) CardGlass.solid(cardSurface, cardKey, cardDark)
            else CardGlass.of(cardSurface, cardDark, lights.glow)
        }
    }
    // Высота шапки в списке и верх списка — для света фона (замеряются ниже)
    var headerItemPx by remember { mutableIntStateOf(0) }
    // Модификатор замера — один на экран: шапка остаётся пропускаемой
    val headerSize = remember { Modifier.onSizeChanged { headerItemPx = it.height } }
    var listTopInRoot by remember { mutableFloatStateOf(0f) }
    val cardBackdrop = remember(cardLights, tintedPage, cardHero, cardDark, photoUri, cardTwoColumns, coverBehindBar, density) {
        cardLights?.let { lights ->
            Modifier.cardGlassBackdrop(
                lights = lights,
                page = tintedPage,
                hero = cardHero,
                dark = cardDark,
                panes = photoUri.isNullOrBlank(),
                belowCover = coverBehindBar,
                headerBottom = {
                    when {
                        // Две колонки: шапка слева прокручивается сама — свет у верха, неподвижный
                        cardTwoColumns -> with(density) { GLASS_TWO_COLUMNS_HEADER.toPx() }
                        coverBehindBar -> coverHeightPx.toFloat()
                        headerItemPx > 0 -> listTopInRoot - cardTopInRoot + headerItemPx
                        else -> 0f
                    }
                },
                scroll = {
                    when {
                        cardTwoColumns -> 0f
                        cardListState.firstVisibleItemIndex == 0 -> cardListState.firstVisibleItemScrollOffset.toFloat()
                        else -> headerItemPx.toFloat()
                    }
                }
            )
        } ?: Modifier
    }
    /*
     * Строка заголовка без фото над стеклом — прозрачная, пока список
     * не прокручен: под ней свет шапки, как на макете. Прокрутили — за 48 dp
     * становится непрозрачной: строки уходят под её край, а не обрываются
     * в воздухе.
     */
    val glassBar = cardGlass != null && photoUri.isNullOrBlank() && !cardTwoColumns
    val glassBarProgress by remember(density) {
        derivedStateOf {
            if (cardListState.firstVisibleItemIndex > 0) 1f
            else (cardListState.firstVisibleItemScrollOffset / with(density) { GLASS_BAR_FADE.toPx() }).coerceIn(0f, 1f)
        }
    }
    val barProgress = if (glassBar) glassBarProgress else coverProgress
    val barContainer = MaterialTheme.colorScheme.background.copy(alpha = barProgress)
    // Светлые значки строки состояния, пока под ними фото (1.5.8)
    com.ogneliss.dialer.call.LightStatusIconsOnPhoto(coverUnderStatusBar && coverProgress < 0.5f)
    val barIcons = androidx.compose.ui.graphics.lerp(
        Color.White, MaterialTheme.colorScheme.onSurface, coverProgress
    )

    androidx.compose.runtime.CompositionLocalProvider(
        com.ogneliss.dialer.ui.theme.LocalPageTone provides com.ogneliss.dialer.ui.theme.PageTone.TINTED
    ) {
        numberCards?.let { target ->
            NumberActionCards(
                target = target,
                vm = vm,
                anchorY = numberCardsAnchor,
                onDismiss = { numberCards = null }
            )
        }
        Scaffold(
            // Размытие под карточками номера — в корне (RootScreen.kt, LocalCardsBlur, 1.8.0)
            modifier = Modifier
                .onGloballyPositioned { coords -> cardTopInRoot = coords.positionInRoot().y }
                // Стекло (2.10.6): фон со светом — под всем экраном
                .then(cardBackdrop),
            // Как настройки Ogneliss Mail: серо-голубая страница, группы — карточками (1.5.6);
            // со стеклом страницу рисует фон (cardGlassBackdrop)
            containerColor = if (cardGlass != null) Color.Transparent else tintedPage,
            // В edge-to-edge содержимое иначе уезжает под системные панели
            contentWindowInsets = if (panel) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            topBar = {
                /*
                 * СВОРАЧИВАЮЩАЯСЯ ШАПКА С ПОРТРЕТОМ.
                 *
                 * ══════════════════════════════════════════════════════════════
                 * ПОЧЕМУ ПРОШЛАЯ ПОПЫТКА НЕ РАБОТАЛА
                 * ══════════════════════════════════════════════════════════════
                 * LargeTopAppBar был подключён, но портрет остался в списке
                 * под ним. Шапке было нечего сворачивать, кроме заголовка,
                 * и на глаз ничего не менялось.
                 *
                 * Теперь портрет ВНУТРИ шапки: он и есть то, что уезжает.
                 *
                 * ── Как это устроено ───────────────────────────────────────────
                 * collapsedFraction идёт от 0 (развёрнуто) до 1 (свёрнуто).
                 * По нему гасим портрет и уменьшаем имя — плавно, а не
                 * скачком: резкая смена на середине жеста читается как сбой.
                 *
                 * Заголовок при этом остаётся всегда: свёрнутая шапка должна
                 * отвечать на вопрос «чья это карточка», иначе придётся
                 * прокручивать наверх.
                 */
                /*
                 * ОБЫЧНАЯ ШАПКА С ИМЕНЕМ.
                 *
                 * ══════════════════════════════════════════════════════════════
                 * ПОЧЕМУ ОТКАЗАЛИСЬ ОТ СВОРАЧИВАЮЩЕЙСЯ
                 * ══════════════════════════════════════════════════════════════
                 * Портрет внутри шапки ломал две вещи сразу: имя пропадало
                 * при некоторых состояниях, а фотография обрезалась
                 * по высоте, потому что шапка задаёт её сама и не даёт
                 * задать пропорции.
                 *
                 * Смысла в сворачивании не оказалось: портрет и так уезжает
                 * вместе со списком, если он в списке. Сложность была,
                 * выигрыша не было.
                 *
                 * Имя теперь всегда сверху и всегда видно — это главное,
                 * ради чего шапка нужна.
                 */
                // Общая шапка (2.7.0, ScreenTopBar): свои здесь только цвета поверх обложки
                com.ogneliss.dialer.ui.components.ScreenTopBar(
                    title = title,
                    onBack = onBack,
                    showBack = showBack,
                    windowInsets = if (panel) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            barBottomInRoot = coords.positionInRoot().y + coords.size.height
                        }
                        /*
                         * Тень под шапкой (2.9.0, автор: «в… карточке звонка под шапкой
                         * нужна тень, чтобы понимать, что выше что-то есть»): когда список
                         * прокручен и шапка уже не прозрачная над фото. Под фото тень
                         * не нужна — там граница и так видна.
                         */
                        .shadowBelow(cardScrolled && barProgress >= 0.99f),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = barContainer,
                        navigationIconContentColor = barIcons,
                        actionIconContentColor = barIcons
                    ),
                    titleContent = {
                        /*
                         * Имя — когда имени под фото уже не видно. С фото рядом
                         * маленький круглый портрет: фото «уходит» в строку
                         * заголовка кружком, как в журнале, — видно, чья
                         * карточка, и после прокрутки.
                         *
                         * Появление плавное: без этого строка дёргалась, когда
                         * в ней вдруг возникал текст.
                         */
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showBarTitle,
                            enter = com.ogneliss.dialer.ui.components.Motion.appear,
                            exit = com.ogneliss.dialer.ui.components.Motion.disappear
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                photoUri?.takeIf { it.isNotBlank() }?.let { uri ->
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(Modifier.width(Space.m))
                                }
                                Text(
                                    title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        /*
                         * Звезда перед меню, а не после.
                         *
                         * «Ещё» — всегда последний элемент шапки: так
                         * устроено в системных приложениях, и рука тянется
                         * к правому краю именно за ним. Звезда после меню
                         * ломала этот порядок.
                         */
                        val starContact = remember(state.contacts, knownContactId) {
                            state.contacts.firstOrNull { it.id == knownContactId }
                        }

                        if (starContact != null) {
                            IconButton(onClick = { vm.toggleStar(starContact) }) {
                                Icon(
                                    if (starContact.starred) OgnelissIcons.Star
                                    else OgnelissIcons.StarBorder,
                                    contentDescription = stringResource(
                                        if (starContact.starred) R.string.cards_unfavourite else R.string.action_favourite
                                    )
                                )
                            }
                        }

                        // Состояние «на голосовую почту» — из книги, при открытии
                        // карточки и смене контакта (1.3.4)
                        var silentContact by remember(knownContactId) { mutableStateOf<Boolean?>(null) }
                        LaunchedEffect(knownContactId) {
                            silentContact = knownContactId?.let { vm.isSilentContact(it) }
                        }

                        SubscriberMoreMenu(
                            knownContactId = knownContactId,
                            onStats = { showStats = true },
                            onQr = { showQr = true },
                            onExport = startExport,
                            onRingtone = {
                                ringtoneLauncher.launch(
                                    RingtonePicker.createIntent(null, ringtoneTitle)
                                )
                            },
                            silent = silentContact,
                            onSilent = { id, value ->
                                silentContact = value
                                vm.setSilentContact(id, value)
                            },
                            // Значок — фото или буквы с меткой действия, как у ярлыков из лаунчера (2.5.0)
                            onShortcut = {
                                com.ogneliss.dialer.util.ContactShortcuts.requestPinDirect(appContext, title, group.number, ownPhotoUri, sms = false)
                            },
                            onSmsShortcut = {
                                com.ogneliss.dialer.util.ContactShortcuts.requestPinDirect(appContext, title, group.number, ownPhotoUri, sms = true)
                            },
                            // «Мой контакт» собран из всех своих карточек: в форме — те же номера, что на экране
                            onEdit = { id -> vm.editContact(id, ownContact?.numbers?.map { it.value }.orEmpty()) },
                            // Номер не из книги (1.7.0): «К контакту» и «Поделиться» —
                            // в меню; «В контакты» — кнопкой в ряду
                            onAddToExisting = if (knownContactId == null && !hiddenNumber) {
                                { vm.addNumberToExistingContact(group.number) }
                            } else null,
                            onShare = if (knownContactId == null && !hiddenNumber) shareCard else null,
                            onDelete = { confirmDelete = true },
                            onMarkSpam = if (showMarkSection || hiddenNumber) null else {
                                { markRequested = true }
                            },
                            onAddToSmsGroup = if (smsGroupsAvailable && !hiddenNumber && group.number.isNotBlank()) {
                                { smsGroupSheet = true }
                            } else null,
                            open = moreOpen,
                            onDismiss = { moreOpen = false },
                            blockLabelRes = blockLabelRes,
                            blockActive = isBlocked || blockingMask != null,
                            onBlock = onBlockAction
                        )
                    }
                )
            }
        ) { pad ->
            /*
             * ЛАНДШАФТ: ШИРИНА ОГРАНИЧЕНА, ПОРТРЕТ НИЖЕ.
             *
             * ══════════════════════════════════════════════════════════════════
             * ЧТО БЫЛО НЕ ТАК
             * ══════════════════════════════════════════════════════════════════
             * Карточка — одна колонка на всю ширину. В ландшафте это 900 dp:
             * строка «8 (967) 111-22-33» с тремя кнопками растягивалась
             * от края до края, между номером и кнопками оставалось полэкрана
             * пустоты, а глазу приходилось возвращаться через всю ширину
             * к следующей строке.
             *
             * Портрет при этом занимал экран целиком: при пропорции 1.9
             * и ширине 900 dp он выше, чем сам экран в ландшафте.
             *
             * ── Как теперь ─────────────────────────────────────────────────────
             * Содержимое ограничено 560 dp и стоит по центру — примерно
             * ширина телефона в портрете, то есть привычная длина строки.
             * Портрет в ландшафте плоский: 3.2 вместо 1.9.
             *
             * ⚠️ Это не планшетная раскладка в две колонки. Она была бы
             * лучше, но требует вынести шапку из списка отдельным
             * компонентом — четыреста строк разметки со ссылками
             * на полтора десятка локальных значений. Такое нельзя делать
             * вслепую; разбор — в docs/UI_AUDIT.md.
             */
            /*
             * Два разных вопроса, раньше слитые в один:
             *
             * • ограничивать ли ширину — да, на любом окне шире телефона
             *   (раскрытая раскладушка в портрете тоже);
             * • делать ли фото плоским — только когда окно лежит: в портрете
             *   раскладушки высоты хватает на обычные пропорции.
             */
            val windowLayout = LocalWindowLayout.current
            val landscape = windowLayout.isWide

            /*
             * ══════════════════════════════════════════════════════════════════
             * КАРТОЧКА В ДВЕ КОЛОНКИ НА ШИРОКОМ ОКНЕ
             * ══════════════════════════════════════════════════════════════════
             * На телефоне лёжа карточка шла одной лентой: фото, имя, кнопки,
             * номера, заметка, сведения, история. Высоты ~360 dp — и до истории
             * надо было прокручивать несколько экранов, а сбоку пустовало
             * пол-экрана.
             *
             * Теперь слева — шапка (фото с именем и кнопки действий), справа —
             * всё остальное. Кто это и что с ним сделать видно всегда, а номера,
             * заметка и история прокручиваются рядом.
             *
             * Признак тот же, что у клавиатуры сбоку в журнале: разбор
             * в WindowLayout.hasRoomForSidePanel.
             */
            val twoColumns = windowLayout.hasRoomForSidePanel

            // Фото плоское, только когда окно лежит и шапка во всю ширину.
            // В левой колонке шириной 360 dp обычные пропорции — как на телефоне
            val flatPhoto = windowLayout.isLandscape && !twoColumns

            /*
             * БЫСТРЫЕ ДЕЙСТВИЯ — ВНИЗУ (1.3.4, 05.10.2026, задача автора: «кнопки
             * лучше расположить внизу, чтобы соблюсти наш принцип доступности»).
             * Было: ряд из пяти кнопок в шапке под фото — уезжал вверх при прокрутке,
             * и до «Позвонить» на большом телефоне не дотянуться одной рукой.
             * Стало: стоя — неподвижная нижняя панель, как в журнале и на экране
             * вызова (bottomPanel, surfaceContainer); список прокручивается над ней.
             * Шапка отдельной колонкой (широкий экран) — ряд остаётся в ней.
             * Сами действия не менялись — ряд перенесён целиком.
             */
            /*
             * НА КАКОЙ НОМЕР И С КАКОЙ КАРТЫ — НАД КНОПКАМИ (2.12.4, CardTarget.kt). Номер и карта —
             * каждый своей кнопкой; обе только выбирают. Карта приходит вместе со своим номером:
             * сменили номер — прежняя карта рядом с новым номером не стоит ни кадра.
             */
            val routed by produceState<Pair<String, com.ogneliss.dialer.call.SimRouter.Route>?>(
                // Новый звонок или смена карт — решение могло измениться
                null, group.number, settingsNow, "${cardGroup.lastDate} ${state.sims.joinToString { it.subscriptionId.toString() }}"
            ) { value = if (state.sims.size > 1 && !hiddenNumber) group.number to vm.callRoute(group.number) else null }
            val several = cardNumbers.size > 1
            val simText = if (hiddenNumber || !targetClear || state.sims.size < 2) null else {
                val route = if (cardCall.slot >= 0) com.ogneliss.dialer.call.SimRouter.Route.Card(cardCall.slot)
                else routed?.takeIf { it.first == group.number }?.second
                val label = routeSimLabel(route, state.sims, settingsNow.simLabels)
                when {
                    route == null || route is com.ogneliss.dialer.call.SimRouter.Route.Emergency -> null
                    label == null -> stringResource(R.string.card_target_ask_sim)
                    multiSim || several -> label
                    else -> stringResource(R.string.card_target_fixed_sim, label)
                }
            }
            val numberText = when {
                hiddenNumber || !several -> null
                !targetClear -> stringResource(R.string.card_target_pick)
                else -> listOfNotNull(targetLabel, PhoneFormatter.format(group.number)).joinToString(" · ")
            }
            val targetLine = if (numberText == null && simText == null) null else TargetLine(
                number = numberText, onNumber = { pickForState.value = PickFor.CALL },
                sim = simText, onSim = if (multiSim) { { simPickState.value = true } } else null
            )
            val quickActions: @Composable RowScope.() -> Unit = {
                CardQuickActions(
                    vm = vm, group = group, hiddenNumber = hiddenNumber, knownContactId = knownContactId, messengerLinksState = messengerLinksState, byNumberMessengersState = byNumberMessengersState, writeSheetOpenState = writeSheetOpenState, pickForState = pickForState, call = cardCall, shareCard = shareCard, moreOpenState = moreOpenState, multiSim = multiSim, title = title
                )
            }

            // Обложка во всю ширину, а под ней в шапке ничего: кнопки — в нижней
            // панели. Тогда отступ под фото даёт лист обложки (1.8.4)
            val coverSheetOnly = !photoUri.isNullOrBlank() && !twoColumns
            val header: @Composable (Modifier) -> Unit = { headerModifier ->
                CardHeader(
                    knownContactId = knownContactId, photoUri = photoUri, title = title, headerInfoLine = headerInfoLine, organizationLine = organizationLine, cardListState = cardListState, photoViewerState = photoViewerState, coverHeightPxState = coverHeightPxState, nameBottomInRootState = nameBottomInRootState, twoColumns = twoColumns, flatPhoto = flatPhoto, quickActions = quickActions, targetLine = targetLine, coverSheetOnly = coverSheetOnly,
                    modifier = headerModifier
                )
            }

            // С обложкой список начинается от самого верха — под строкой
            // заголовка: так фото уходит до верха экрана. Без обложки —
            // как раньше, под строкой заголовка
            val layoutDir = LocalLayoutDirection.current
            /*
             * Быстрые действия стоя — остров над списком (13.12.2026, PanelIsland.kt),
             * как нижняя панель разделов: список уходит под него, последняя строка
             * поднимается над ним запасом высотой в остров (islandPx).
             */
            // Страница карточки серо-голубая (TINTED): подложка размытия — её цвета
            val islandBackdrop = rememberPanelBackdrop(tintedPage)
            var islandPx by remember { mutableIntStateOf(0) }
            val islandHeight = with(LocalDensity.current) { islandPx.toDp() }
            // Стекло — шапке, разделам и острову; шторки и диалоги экрана — без него
            CompositionLocalProvider(LocalCardGlass provides cardGlass) {
            Box(
                Modifier
                    .padding(
                        start = pad.calculateStartPadding(layoutDir),
                        top = if (coverBehindBar) 0.dp else pad.calculateTopPadding(),
                        end = pad.calculateEndPadding(layoutDir),
                        bottom = pad.calculateBottomPadding()
                    )
                    .fillMaxSize()
                    .onGloballyPositioned { listTopInRoot = it.positionInRoot().y }
            ) {
            Row(Modifier.fillMaxSize().panelBackdropSource(islandBackdrop)) {

            if (twoColumns) {
                /*
                 * Левая колонка — кто это и что с ним сделать: фото с именем
                 * и круглые кнопки действий. Прокручивается сама по себе:
                 * на телефоне лёжа высоты ~360 dp, и шапка может в неё
                 * не поместиться.
                 */
                Column(
                    Modifier
                        .width(CARD_SIDE_COLUMN_WIDTH)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    header(Modifier)
                }
            }

            LazyColumn(
                state = cardListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // Место долгого нажатия на номер — для карточек (1.5.8)
                    .trackTouch(touchAnchor)
                    .then(
                        if (landscape) {
                            // Предел — внутри доли ряда, по центру (2.11.14): weight задаёт
                            // ширину жёстко, и на планшете строки шли на 890 dp
                            Modifier
                                .wrapContentWidth(Alignment.CenterHorizontally)
                                .widthIn(max = CARD_CONTENT_MAX_WIDTH)
                                .fillMaxWidth()
                        } else {
                            Modifier
                        }
                    )
            ) {

                // ── Шапка: аватар и быстрые действия ───────────────────────────
                // Шапка — отдельной колонкой слева, когда колонок две
                // Высота шапки — для света фона (стеклянная карточка, 2.10.6)
                if (!twoColumns) item { header(headerSize) }

                // ── Сводка по вызовам ──────────────────────────────────────────
                /*
                 * СВОДКА ПО ВЫЗОВАМ ПЕРЕЕХАЛА В ДИАЛОГ.
                 *
                 * ══════════════════════════════════════════════════════════════
                 * ПОЧЕМУ
                 * ══════════════════════════════════════════════════════════════
                 * «70 входящих, 107 исходящих, 290 минут» — интересно, но
                 * нужно редко. А занимало это треть первого экрана карточки,
                 * отодвигая номера и заметку вниз.
                 *
                 * Открывается из меню «Ещё», как остальное редкое.
                 */

                cardNumbersSection(
                    vm = vm, group = group, hiddenNumber = hiddenNumber, cardContact = cardContact, numbers = cardNumbers, touchAnchor = touchAnchor, numberCardsState = numberCardsState, numberCardsAnchorState = numberCardsAnchorState, multiSim = multiSim, title = title,
                    call = cardCall, choices = choices
                )

                cardNoteSection(
                    vm = vm, group = group, hiddenNumber = hiddenNumber, cardContact = cardContact, pendingReminderAtState = pendingReminderAtState, reminder = reminder, reminderDateFormat = reminderDateFormat, haptics = haptics, note = note, spamMark = spamMark, showMarkSection = showMarkSection, editingNoteState = editingNoteState, title = title
                )

                cardSameNumberSection(
                    vm = vm, knownContactId = knownContactId, sameNumberContacts = sameNumberContacts
                )

                // В панели «Сведения» (2.11.0) истории нет: звонки и SMS — в беседе под шторкой
                if (!panel) cardHistorySection(
                    vm = vm, state = state, historyNumbers = historyNumbers, historyState = historyState, smsHistoryState = smsHistoryState, historyFilterState = historyFilterState, historyOneNumberState = historyOneNumberState, timeline = timeline, historyExpandedState = historyExpandedState, callSlots = callSlots
                )

                // ── Действия с контактом ───────────────────────────────────────
                /*
                 * ── Выгрузка истории: внизу ────────────────────────────────
                 *
                 * Ею пользуются редко — при споре с оператором или для
                 * заявления. Держать её выше истории значило отодвигать
                 * то, ради чего карточку открывают чаще всего.
                 */

                /*
                 * Выгрузка истории только в меню «Ещё».
                 *
                 * Здесь она дублировалась: тот же пункт был и внизу списка,
                 * и в меню. Два входа в одно действие не дают выбора,
                 * а занимают место и заставляют гадать, есть ли разница.
                 */

                /*
                 * Раздел «Действия с контактом» переехал в меню «Ещё».
                 *
                 * Мелодия звонка и правка контакта — раз в месяц, а строки
                 * занимали место на каждом открытии карточки.
                 */

                // Под островом быстрых действий — его высота (стоя), чтобы последняя строка выходила из-под него
                item { Spacer(Modifier.height(Space.xxl + if (twoColumns) 0.dp else islandHeight)) }
            }
            }

            // Быстрые действия — островом над списком (стоя); см. quickActions
            if (!twoColumns) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { islandPx = it.height }
                ) {
                    WithPanelBackdrop(islandBackdrop) {
                        PanelIsland {
                            targetLine?.let { CallTargetLine(it) }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = FlowUi.contentPadding, vertical = Space.m),
                                // По высоте кнопки равняет QuickAction — по низу кругов
                                horizontalArrangement = Arrangement.spacedBy(Space.s)
                            ) { quickActions() }
                        }
                    }
                }
            }
            }
            }
        }
    }

    // Удаление контакта необратимо и затрагивает все аккаунты —
    // подтверждение обязательно (DeleteContactDialog, 1.3.4)
    if (confirmDelete && knownContactId != null) {
        DeleteContactDialog(
            pinned = vm.isContactPinned(knownContactId),
            onConfirm = {
                vm.deleteContact(knownContactId)
                confirmDelete = false
                onBack()
            },
            onDismiss = { confirmDelete = false }
        )
    }

    if (editingNote) {
        NoteEditorDialog(
            displayName = title,
            initialNote = note?.note.orEmpty(),
            initialTags = note?.tags?.toSet() ?: emptySet(),
            onSave = { text, tags ->
                vm.saveNote(group.e164, text, tags.toList())
                editingNote = false
            },
            onDismiss = { editingNote = false }
        )
    }
}


/** Ключ карточки «Мой контакт» (2.1.0): разбор у SubscriberScreen. */
const val OWN_CARD_KEY = "own"

/** Строка заголовка над стеклом без фото (2.10.6) проявляется за первые 48 dp прокрутки. */
private val GLASS_BAR_FADE = 48.dp

/** Строка заголовка над фото проявляется, когда от него под ней осталось 120 dp. */
private val COVER_BAR_FADE = 120.dp

/** Свет фона в две колонки — по верху экрана на такую высоту (шапка — в своей колонке). */
private val GLASS_TWO_COLUMNS_HEADER = 340.dp
