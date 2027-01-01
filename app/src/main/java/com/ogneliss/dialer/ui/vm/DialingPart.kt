package com.ogneliss.dialer.ui.vm

import android.app.Application
import androidx.compose.runtime.Stable
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.settings.SwitchSetting
import com.ogneliss.dialer.settings.SwipeAction
import com.ogneliss.dialer.util.PhoneFormatter
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.ogneliss.dialer.call.CallActions
import com.ogneliss.dialer.call.ExternalApps
import com.ogneliss.dialer.call.SimRouter
import com.ogneliss.dialer.data.SimCallPlan
import com.ogneliss.dialer.settings.SettingsCommands
import com.ogneliss.dialer.ui.components.CardNumber
import com.ogneliss.dialer.ui.components.swipe.AndroidRevealStrings
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.components.swipe.RevealActionFactory
import com.ogneliss.dialer.ui.theme.MessageBlue
import com.ogneliss.dialer.ui.DialerViewModel.NumberRequest
import com.ogneliss.dialer.ui.DialerViewModel.SimAction
import com.ogneliss.dialer.ui.DialerViewModel.SimRequest

/**
 * ЗВОНОК, СВАЙПЫ, ВЫБОР SIM (вынесено из DialerViewModel в 2.9.18, техдолг, этап 4б):
 * звонок с выбором карты, кнопка вызова на клавиатуре, панель свайпа и её
 * действия, окно выбора SIM, письмо, SMS, быстрый набор по цифре. Типы окна
 * выбора (SimRequest, SimAction) — в DialerViewModel: их знают экраны.
 */
interface DialingActions {
    val simRules: StateFlow<List<com.ogneliss.dialer.settings.SimRule>>
    fun setSimRules(rules: List<com.ogneliss.dialer.settings.SimRule>): Job
    fun simSlotForAccount(accountId: String?): Int?
    fun requestDialpad()
    fun takeDialpadRequest(): Boolean
    fun directActionAppearance(action: SwipeAction): RevealAction?
    fun revealActionsFor(
        primary: SwipeAction,
        extra: List<SwipeAction>,
        group: CallLogGroup,
        sims: List<SimSlot>,
        onAction: ((SwipeAction) -> Unit)? = null
    ): List<RevealAction>
    fun call(number: String, slotIndex: Int = -1): Job
    /** С какой карты уйдёт звонок на [number], если карту не выбирать (2.12.4, карточка). */
    suspend fun callRoute(number: String): SimRouter.Route
    fun callFromDialpad(query: String, slotIndex: Int)
    val numberRequest: StateFlow<NumberRequest?>
    fun dismissNumberRequest()
    fun chooseCall(group: CallLogGroup, displayName: String? = null)
    /** Карты для исходящих: «Только SIM N» — одна (2.9.1). */
    fun outgoingSims(): List<SimSlot>
    fun handleSwipe(action: SwipeAction, group: CallLogGroup): Job
    fun revealActions(action: SwipeAction, group: CallLogGroup, sims: List<SimSlot>): List<RevealAction>
    fun openSms(number: String)
    fun openSmsFromSim(number: String, sim: SimSlot)
    fun handsetAction(): SwipeAction
    val simRequest: StateFlow<SimRequest?>
    fun dismissSimRequest()
    fun chooseSim(number: String, action: SimAction, displayName: String? = null)
    fun performSwipe(action: SwipeAction, group: CallLogGroup, onBeforeDialog: () -> Unit = {})
    /**
     * Номер для звонка по строке журнала (2.11.7): основной номер контакта, если
     * включено «Звонить на основной номер», иначе номер строки. Разбор у PrimaryNumber.
     */
    fun journalCallNumber(group: CallLogGroup): String
    fun openEmail(address: String)
    suspend fun dialSpeedDial(digit: Int): Boolean
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class DialingPart @Inject constructor(
    private val app: Application,
    private val prefs: Prefs,
    private val simRepo: SimRepository,
    private val simPrefs: SimPreferenceRepository,
    private val simRouter: SimRouter,
    private val numberInfoRepo: NumberInfoRepository,
    private val blocking: BlockingController,
    private val blockedCallLog: BlockedCallLog,
    private val speedDialStore: com.ogneliss.dialer.settings.SpeedDialStore,
    private val callActions: CallActionsHolder,
    private val settings: SettingsPart,
    /** Набор очищает поле поиска. */
    private val search: SearchPart,
    /** Свайп «Удалить» — с «Отменить». */
    private val deletion: DeletionPart,
    /** Свайпы «Заметка», «Напоминание», «Копировать», письмо без почты. */
    private val notes: NotesPart,
    private val reminders: RemindersPart,
    private val contacts: ContactsPart,
    ctx: VmContext
) : VmPart(ctx), DialingActions {
    /** Тот же CallActions, что у поиска и экранов (vm.actions). */
    private val actions get() = callActions.actions

    /** Правила «SIM по шаблону номера» (2.9.11) — раздел «Правил номеров» (2.9.23, SimRuleParts.kt). */
    override val simRules = prefs.simRules.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    override fun setSimRules(rules: List<com.ogneliss.dialer.settings.SimRule>) = viewModelScope.launch { prefs.setSimRules(rules) }

    /** Слот SIM записи журнала — для истории карточки (2.1.3); null — карта одна. */
    override fun simSlotForAccount(accountId: String?): Int? = simRepo.slotForAccountId(accountId)

    /*
     * КЛАВИАТУРА ИЗ КОНТАКТОВ (1.6.0, вариант «Б»).
     *
     * У контактов та же панель, что у журнала, и кнопка клавиатуры на ней
     * ведёт в журнал: набор номера живёт там. Журнал открывается заново,
     * и просьба «открыть клавиатуру» ждёт его здесь — экран забирает её
     * один раз, при появлении (разбор в MainDialerScreen, ON_START).
     */
    @Volatile
    private var dialpadRequested = false


    override fun requestDialpad() {
        dialpadRequested = true
    }

    /** Была просьба открыть клавиатуру — true, и просьба снимается. */
    override fun takeDialpadRequest(): Boolean {
        val requested = dialpadRequested
        dialpadRequested = false
        return requested
    }

    /**
     * Кнопки панели для набора действий.
     *
     * Если дополнительных нет, поведение прежнее: одно действие,
     * прямое срабатывание. Если есть — панель показывает и основное,
     * и дополнительные, чтобы выбор был явным.
     */
    /**
     * Вид прямого действия для подсказки при свайпе.
     *
     * Строится один раз на набор настроек: подсказка одинакова
     * для всех строк и зависит только от выбранного действия.
     */
    override fun directActionAppearance(action: SwipeAction): RevealAction? =
        if (action == SwipeAction.NONE) null
        else RevealActionFactory.appearanceOnly(action, revealStrings)

    override fun revealActionsFor(
        primary: SwipeAction,
        extra: List<SwipeAction>,
        group: CallLogGroup,
        sims: List<SimSlot>,
        /**
         * Своё выполнение кнопки (раздел SMS, 2.0.2): там «Удалить» удаляет
         * переписку, а не запись журнала. null — performSwipe, как в журнале.
         */
        onAction: ((SwipeAction) -> Unit)?
    ): List<RevealAction> {
        // Свайп выключен — выключен целиком, вместе с дополнительными
        // действиями: иначе панель раскрывалась бы с одними «дополнительными»
        if (primary == SwipeAction.NONE) return emptyList()
        if (extra.isEmpty()) return revealActions(primary, group, sims)

        /*
         * НЕСКОЛЬКО ДЕЙСТВИЙ — ПО КНОПКЕ НА ДЕЙСТВИЕ (1.2.5).
         *
         * Первая версия брала первую кнопку из «панели по номерам» каждого
         * действия. Такие кнопки рассчитаны на выбор номера: одинаковый
         * синий цвет, общий значок сообщения, подпись — номер. В итоге
         * SMS, Telegram и WhatsApp на панели выглядели одинаково, а под
         * значком стоял номер (с телефона, 30.09.2026).
         *
         * Теперь у каждого действия своя кнопка: значок и цвет — те же,
         * что в настройках свайпа, подпись — название действия. Номер
         * действие выбирает само (handleSwipe): для мессенджеров — тот,
         * на котором мессенджер у контакта есть.
         */
        return (listOf(primary) + extra)
            .filter { it != SwipeAction.NONE }
            .distinct()
            .map { action ->
                val visual = RevealActionFactory.iconOf(action)
                val label = app.getString(SettingsCommands.swipeActionLabelRes(action))
                RevealAction(
                    label = label,
                    description = label,
                    color = visual?.second ?: MessageBlue,
                    icon = visual?.first,
                    onClick = { if (onAction != null) onAction(action) else performSwipe(action, group) }
                )
            }
    }

    /**
     * ВЫЗОВ С ВЫБОРОМ SIM.
     *
     * С какой карты — решает SimRouter: порядок там. Слот указан — выбор сделан сейчас. Выбранной
     * карты нет в телефоне — окно «С какой SIM», а не звонок с другой (2.12.4).
     *
     * Автоматически SIM по истории НЕ угадываем: молчаливая смена карты
     * означает звонок с другого номера, а это вопрос денег и того,
     * какой номер увидит собеседник.
     */
    override suspend fun callRoute(number: String): SimRouter.Route = simRouter.route(number)

    override fun call(number: String, slotIndex: Int): Job {
        // Второе касание, пока решается карта, — не второй звонок (2.12.4)
        calling?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch {
            when (val route = simRouter.route(number, slotIndex)) {
                is SimRouter.Route.Card -> {
                    if (slotIndex >= 0) rememberChoice(number, slotIndex)
                    place(number, route.slot)
                }
                is SimRouter.Route.Ask -> askSim(number, SimAction.CALL, route.sims, missing = true)
                /*
                 * Карт две, и ни одна не выбрана — спросить, как свайп и трубка (2.12.4). Было: касание
                 * в карточке, заметках, напоминаниях и статистике уходило в систему, и та молча брала
                 * карту из настроек Android либо спрашивала уже на экране вызова.
                 */
                SimRouter.Route.System -> {
                    // «Только SIM N», а списка карт система сейчас не дала, — спрашивать не о чем
                    val sims = outgoingSims()
                    if (slotIndex < 0 && sims.size > 1) askSim(number, SimAction.CALL, sims) else place(number, -1)
                }
                SimRouter.Route.Emergency -> place(number, -1)
            }
        }.also { calling = it }
    }

    private var calling: Job? = null

    private fun place(number: String, slot: Int) = actions.placeCall(number, slot) { placed ->
        when (placed) {
            CallActions.Placed.SENT -> clearDialedQuery()
            // Карту вынули, пока решали
            CallActions.Placed.NO_CARD -> viewModelScope.launch {
                askSim(number, SimAction.CALL, simRepo.callableSlots(), missing = true)
            }
            // Набранное остаётся на месте: можно повторить
            CallActions.Placed.FAILED -> notify(R.string.msg_call_not_started)
            CallActions.Placed.DENIED -> Unit
        }
    }

    /**
     * Явный выбор запоминается по настройке — и всегда, когда прежней запомненной карты нет:
     * иначе вопрос о ней повторялся бы каждый звонок.
     */
    private suspend fun rememberChoice(number: String, slot: Int) {
        val e164 = PhoneFormatter.toE164(number)
        val stale = simPrefs.slotFor(e164)?.let { old -> simRepo.callableSlots().none { it.slotIndex == old } } == true
        if (stale || prefs.flow(SwitchSetting.REMEMBER_SIM).first()) simPrefs.remember(e164, slot)
    }

    /*
     * НАБОР ОЧИЩАЕТСЯ ПОСЛЕ ЛЮБОГО ЗВОНКА, НЕ ТОЛЬКО С КНОПКИ КЛАВИАТУРЫ (2.11.10,
     * форум: «очищать "наборник" после того как я через T9 нашёл контакт и позвонил»).
     * Кнопка вызова клавиатуры поле очищала (callFromDialpad), а касание найденного
     * контакта, свайп «Позвонить» и звонок из его карточки — нет. Человек закрывает
     * приложение жестом «назад» — с Android 12 экран при этом не закрывается, а уходит
     * в фон, — и при следующем заходе в наборе висели прошлые цифры, а журнал был
     * отфильтрован по ним. Теперь звонок, ушедший при набранном запросе, очищает его,
     * откуда бы он ни ушёл.
     */
    private fun clearDialedQuery() {
        if (state.value.query.isNotEmpty()) search.onQueryChange("")
    }

    /**
     * Нажатие кнопки вызова на клавиатуре.
     * Если у введённого номера есть совпадение с контактом, у которого
     * несколько номеров, показываем выбор — иначе звоним сразу.
     */
    override fun callFromDialpad(query: String, slotIndex: Int) {
        if (query.isBlank()) return
        // 2.1.0: *#06# и *#*#код#*#* — не вызов, а сервисный код (CallActions.handleSecretCode)
        if (actions.handleSecretCode(query)) {
            search.onQueryChange("")
            return
        }
        /*
         * Поле очистит сам звонок, когда уйдёт (clearDialedQuery): иначе журнал остался бы
         * отфильтрован по набранному. Было (до 2.12.4): поле очищалось сразу — и при отказе,
         * и при вопросе о карте номер приходилось набирать заново.
         */
        call(query, slotIndex)
    }

    /*
     * НА КАКОЙ НОМЕР (2.12.4). Контакт без записи журнала, номеров несколько, основного нет —
     * первый по порядку в книге никто не выбирал: спрашиваем, как карточка (isTargetClear).
     * Было: трубка, свайп и найденный контакт молча звонили на первый, а окно выбора номера
     * в журнале не открывалось ниоткуда. Запись журнала — другое дело: её номер известен.
     */
    private val _numberRequest = MutableStateFlow<NumberRequest?>(null)
    override val numberRequest: StateFlow<NumberRequest?> = _numberRequest
    override fun dismissNumberRequest() { _numberRequest.value = null }

    private fun contactOf(group: CallLogGroup) = state.value.contacts.firstOrNull { it.id == group.contactId }

    private fun severalNumbers(group: CallLogGroup) = group.lastCallId < 0 && group.numbers.size > 1

    private fun numberUnclear(group: CallLogGroup) = severalNumbers(group) && PrimaryNumber.of(contactOf(group)) == null

    /** [slot] ≥ 0 — карта уже выбрана самим действием («Позвонить с SIM N»). */
    private fun askNumber(group: CallLogGroup, slot: Int = -1) {
        val labels = contactOf(group)?.numbers.orEmpty().associate { it.value to it.label }
        val sims = outgoingSims()
        _numberRequest.value = NumberRequest(
            title = group.displayName?.takeIf { it.isNotBlank() } ?: PhoneFormatter.format(group.number),
            numbers = group.numbers.map { number ->
                CardNumber(
                    value = number,
                    label = labels[number]?.takeIf { it.isNotBlank() },
                    operator = state.value.numberInfo[PhoneFormatter.toE164(number)]?.operatorHint
                )
            },
            sims = if (slot < 0) sims else state.value.sims.filter { it.slotIndex == slot },
            slot = slot
        )
    }

    override fun outgoingSims(): List<SimSlot> =
        SimCallPlan.outgoing(state.value.sims, settings.settingsState.value.outgoingSim.slot)

    /** Долгое нажатие на трубку: номеров несколько — номер и карта одним окном, иначе карта. */
    override fun chooseCall(group: CallLogGroup, displayName: String?) {
        if (severalNumbers(group)) askNumber(group)
        else chooseSim(journalCallNumber(group), SimAction.CALL, displayName)
    }

    /** Мессенджер для группы журнала — разбор у handleSwipe. */
    private suspend fun openMessenger(action: SwipeAction, group: CallLogGroup) {
        val contactId = group.contactId ?: state.value.contacts
            .firstOrNull { c -> c.numbers.any { it.e164 == group.e164 } }?.id
        val links = contactId?.let { id ->
            withContext(Dispatchers.IO) { ContactMessengers.linksFor(app, id) }
        }.orEmpty().filter { it.kind == action }
        // Номер строки журнала, если на нём мессенджер есть; иначе — любой,
        // на котором есть; иначе — по номеру, как было
        val link = links.firstOrNull { it.e164 == group.e164 } ?: links.firstOrNull()
        if (link != null && ContactMessengers.open(app, link)) return
        when (action) {
            SwipeAction.WHATSAPP -> actions.openWhatsApp(group.number)
            SwipeAction.TELEGRAM -> ExternalApps.telegram(app, group.number)
            SwipeAction.VIBER -> ExternalApps.viber(app, group.number)
            else -> Unit
        }
    }

    override fun journalCallNumber(group: CallLogGroup): String {
        val number = PrimaryNumber.callNumber(
            group, state.value.contacts, settings.settingsState.value[SwitchSetting.CALL_LOG_PRIMARY]
        )
        if (number != group.number) Logger.d(TAG, "Звонок по строке журнала — на основной номер контакта")
        return number
    }

    override fun handleSwipe(action: SwipeAction, group: CallLogGroup) = viewModelScope.launch {
        when (action) {
            // 2.11.7: основной номер контакта, если включено (journalCallNumber)
            SwipeAction.CALL -> call(journalCallNumber(group))
            /*
             * «Позвонить с SIM N» (2.9.8, форум, Bublikov34): карта — в самом действии,
             * без вопроса. Карты в слоте нет — спросить (2.12.4): было — звонок с другой.
             */
            SwipeAction.CALL_SIM1, SwipeAction.CALL_SIM2 ->
                call(journalCallNumber(group), SwipeAction.simSlotOf(action) ?: -1)
            SwipeAction.SMS -> actions.openSms(group.number)
            /*
             * Мессенджеры — через телефонную книгу (1.2.5): открывается чат
             * на том номере, где мессенджер у контакта есть. Раньше свайп
             * открывал мессенджер по номеру строки журнала — а это мог быть
             * городской номер или номер без этого мессенджера. Если строки
             * книги нет (номер не в контактах), — по номеру, как было.
             */
            SwipeAction.WHATSAPP, SwipeAction.TELEGRAM,
            SwipeAction.VIBER -> openMessenger(action, group)

            /*
             * Заметка открывается редактором, а не сохраняется молча:
             * текст пишет человек, и подставить за него нечего.
             */
            SwipeAction.ADD_NOTE -> notes.openNoteEditor(group)
            SwipeAction.SHARE_NUMBER -> ExternalApps.share(app, group.number)
            /*
             * Напоминание спрашивает срок, а не ставится молча.
             *
             * Раньше оно уходило на час вперёд без подтверждения: человек
             * не знал, сработало ли, и не мог задать нужное время.
             * А срок зависит от дела — «освободится через пять минут»
             * и «позвонить завтра» требуют разного.
             */
            SwipeAction.REMIND_CALLBACK -> reminders.requestReminder(group)
            SwipeAction.EDIT_BEFORE_CALL -> actions.editBeforeCall(group.number)
            SwipeAction.VIEW_CONTACT -> group.contactId?.let { actions.viewContact(it) }
            /*
             * Удаление свайпом. 1.3.0 — после окна «Удалить из журнала?»:
             * свайп легко сделать случайно, а из системного журнала запись
             * не вернуть. 1.5.7 — ещё и «Отменить»: из системного журнала
             * запись уходит, когда сообщение погаснет (deleteGroupsWithUndo).
             *
             * 2.1.0: окна больше нет — правило автора 07.11.2026 «выполнить,
             * а не спрашивать»; от случайного свайпа защищает «Отменить».
             */
            SwipeAction.DELETE_FROM_LOG -> deletion.deleteGroupsWithUndo(listOf(group))
            /*
             * Блокировка идёт в общие правила, а не в отдельное хранилище.
             *
             * Раньше свайп писал в BlockListStore — легаси-хранилище
             * на DataStore, которое нигде больше не читалось. Номер,
             * заблокированный свайпом, не появлялся в списке блокировки
             * и не участвовал в фильтрации входящих: функция выглядела
             * рабочей и не работала.
             */
            // Блокировка идёт через единый контроллер: раньше свайп писал
            // в отдельное хранилище, которое нигде не читалось, и номер
            // не появлялся ни в списке, ни в фильтрации
            SwipeAction.BLOCK_NUMBER -> viewModelScope.launch {
                blocking.block(group.e164)
                // Блокировка обратима, и человек должен об этом узнать
                // сразу: искать способ разблокировать в настройках
                // через минуту — уже поздно
                notify(
                    R.string.msg_blocked,
                    group.displayName ?: PhoneFormatter.format(group.number)
                ) {
                    viewModelScope.launch {
                        blockedCallLog.forget(group.e164)
                        blocking.removeRule(group.e164)
                        // Пометка о блокировке снимается с записи сразу
                        refresh()
                    }
                }
            }
            SwipeAction.EMAIL -> {
                val email = state.value.contacts
                    .firstOrNull { c -> c.numbers.any { it.e164 == group.e164 } }
                    ?.emails?.firstOrNull()
                email?.let { openEmail(it) }
            }
            // Копирование делает то же, что пункт в шторке: обе точки
            // ведут в один метод, чтобы не разойтись при правках
            SwipeAction.COPY_NUMBER -> contacts.copyNumber(group.number)

            SwipeAction.NONE -> Unit
        }
    }








    /**
     * Кнопки для раскрывающейся панели свайпа.
     * Строки берутся из ресурсов через контекст приложения: фабрика
     * не зависит от Compose и потому тестируема.
     */
    override fun revealActions(
        action: SwipeAction,
        group: CallLogGroup,
        sims: List<SimSlot>
    ): List<RevealAction> {
        val contact = group.contactId?.let { id ->
            state.value.contacts.firstOrNull { it.id == id }
        }
        val numbers = contact?.numbers?.map { it.value } ?: group.numbers
        val labels = contact?.numbers?.map { it.label } ?: numbers.map { null }

        return RevealActionFactory.build(
            action = action,
            numbers = numbers,
            labels = labels,
            sims = sims,
            strings = revealStrings,
            onCall = { number, slot -> call(number, slot) },
            onSms = { openSms(it) },
            onMessenger = { ExternalApps.whatsapp(app, it) },
            onSimple = { handleSwipe(it, group) }
        )
    }

    /** Локализованные строки для панели свайпа. */
    private val revealStrings = AndroidRevealStrings(app)


    /** Открыть SMS-приложение по умолчанию. Своих SMS приложение не отправляет. */
    override fun openSms(number: String) = ExternalApps.sms(app, number)

    /** SMS с выбранной SIM — подсказкой приложению сообщений (1.7.0, ExternalApps.smsFromSim). */
    override fun openSmsFromSim(number: String, sim: com.ogneliss.dialer.data.SimSlot) =
        ExternalApps.smsFromSim(app, number, sim.subscriptionId, sim.slotIndex)

    // ── Выбор SIM для действия свайпа ──────────────────────────────────────

    /*
     * Здесь жила «SIM для действий свайпа» (swipeSimMode). 2.9.11: убрана — карта
     * в самом действии («Позвонить с SIM 1/2»), сохранённый выбор перенесён
     * в свайпы (SwipeSimMigration). Кнопка-трубка в строке — handsetAction.
     */

    /**
     * ЧЕМ ЗВОНИТ КНОПКА-ТРУБКА В СТРОКЕ ЖУРНАЛА И КОНТАКТОВ (2.9.11).
     *
     * Трубка идёт тем же путём, что свайп вызова (два способа сделать одно
     * не должны давать разное). До 2.9.11 обоих вела «SIM для действий свайпа»;
     * её выбор теперь в свайпах, и трубка берёт карту оттуда же:
     *  - звонящие свайпы журнала — только «Позвонить с SIM N» (одна карта) — с неё;
     *  - есть «Позвонить» или свайпы на разные карты — как «Позвонить»: при двух
     *    картах спросить. Молча выбрать одну из двух нельзя — это звонок с другого
     *    номера (см. call);
     *  - выбрана «Карта для звонков и SMS» — «Позвонить»: call возьмёт её.
     */
    override fun handsetAction(): SwipeAction {
        val s = settings.settingsState.value
        if (s.outgoingSim != com.ogneliss.dialer.settings.OutgoingSim.ASK) return SwipeAction.CALL
        return SwipeAction.handsetCall(s.swipeRight, s.swipeLeft)
    }

    /**
     * Запрос выбора SIM.
     *
     * Живёт во ViewModel, а не в экране: выбор открывается из журнала,
     * контактов, карточки, карточек действий, заметок, напоминаний —
     * а показывает его один хозяин — окно SimChoiceOverlay в RootScreen.
     * Держать состояние в каждом экране значило бы разное поведение
     * и два окна сразу, когда журнал и контакты на экране вместе.
     */
    private val _simRequest = MutableStateFlow<SimRequest?>(null)
    override val simRequest: StateFlow<SimRequest?> = _simRequest

    override fun dismissSimRequest() { _simRequest.value = null }

    /**
     * ВЫБОР SIM ДОЛГИМ НАЖАТИЕМ — ИЗ ЛЮБОГО МЕСТА (1.8.0).
     *
     * Автор: «не на всех кнопках звонка и сообщений можно выбрать
     * сим-карту» и «окно выбора не учитывает действие». Теперь любая кнопка
     * звонка или SMS по долгому нажатию зовёт сюда, а окно знает, для чего
     * карта: звонок — зелёная трубка и запоминание за номером, SMS —
     * синий конверт и пояснение, что карта — подсказка приложению сообщений.
     *
     * Одна карта — выбирать нечего: действие выполняется сразу, как касание.
     */
    override fun chooseSim(number: String, action: SimAction, displayName: String?) {
        // 2.9.1: выбрана «Карта для звонков и SMS» — окна выбора нет, сразу с неё
        val sims = outgoingSims()
        if (sims.size < 2) {
            val only = sims.singleOrNull()?.takeIf { state.value.sims.size > 1 }
            when {
                // Без слота: call() сам возьмёт выбранную карту и не запишет её номеру
                action == SimAction.CALL -> call(number)
                only != null -> openSmsFromSim(number, only)
                else -> openSms(number)
            }
            return
        }
        askSim(number, action, sims, displayName)
    }

    /** Показать окно выбора. [missing] — выбранной карты нет: окно говорит об этом (2.12.4). */
    private fun askSim(
        number: String,
        action: SimAction,
        sims: List<SimSlot>,
        displayName: String? = null,
        missing: Boolean = false
    ) {
        val e164 = PhoneFormatter.toE164(number)
        val contact = state.value.contacts.firstOrNull { c -> c.numbers.any { it.e164 == e164 } }
        // Оператор номера — тот же разбор, что у строки журнала; из кэша, если он там есть
        val info = state.value.numberInfo[e164] ?: numberInfoRepo.describe(number, contact != null)
        viewModelScope.launch {
            val remembers = action == SimAction.CALL && prefs.flow(SwitchSetting.REMEMBER_SIM).first()
            _simRequest.value = SimRequest(
                displayName = displayName?.takeIf { it.isNotBlank() }
                    ?: contact?.displayName
                    ?: PhoneFormatter.format(number),
                number = number,
                sims = sims,
                action = action,
                photoUri = contact?.photoUri,
                contactName = contact?.displayName,
                numberOperator = info.operatorHint,
                remembers = remembers,
                missing = missing,
                onChosen = { slot ->
                    when (action) {
                        SimAction.CALL -> call(number, slot)
                        SimAction.SMS -> sims.firstOrNull { it.slotIndex == slot }
                            ?.let { openSmsFromSim(number, it) }
                    }
                }
            )
        }
    }

    /**
     * ВЫПОЛНЕНИЕ ДЕЙСТВИЯ СВАЙПА.
     *
     * Номер берётся от ПОСЛЕДНЕГО вызова в карточке: свайп по записи
     * журнала продолжает разговор, который в ней записан, а не открывает
     * выбор из всех номеров абонента.
     *
     * При двух активных картах «Позвонить» поднимает выбор карты — только
     * это действие: у «Позвонить с SIM N» карта в самом действии (2.9.11:
     * отдельной «SIM для действий свайпа» больше нет), а SMS отправляет
     * приложение сообщений, и карту выбирает оно.
     */
    /**
     * @param onBeforeDialog вызывается перед показом диалога выбора SIM
     *        Нужен, чтобы строка вернулась на место: диалог перекрывает
     *        экран, и сдвинутая под ним карточка остаётся сдвинутой,
     *        когда диалог закроется.
     */
    override fun performSwipe(
        action: SwipeAction,
        group: CallLogGroup,
        onBeforeDialog: () -> Unit
    ) {
        // Первый свайп сделан — подсказка о свайпах больше не нужна (2.2.2)
        if (action != SwipeAction.NONE) viewModelScope.launch { prefs.setSwipeHintDone() }
        /*
         * Номер скрыт (2.6.0, NumberPresentation): звонить, писать, отмечать,
         * заносить в книгу некуда — такой свайп ничего не делает. Убрать из
         * журнала можно, как любую запись.
         */
        if (group.presentation.hidden && action != SwipeAction.DELETE_FROM_LOG) {
            Logger.d(TAG, "Свайп ${action.key} по вызову без номера — пропущен")
            return
        }
        val slot = SwipeAction.simSlotOf(action) ?: -1
        if ((action == SwipeAction.CALL || action == SwipeAction.SMS || slot >= 0) && numberUnclear(group)) {
            onBeforeDialog()
            askNumber(group, slot)
            return
        }
        if (action != SwipeAction.CALL) {
            handleSwipe(action, group)
            return
        }
        /*
         * Карта известна (общая, запомненная или по правилу) — звоним без окна (2.12.4: одинаково
         * с кнопкой набора; до этого запомненную карту свайп не учитывал). Другая карта —
         * долгим нажатием на трубку, как раньше.
         */
        // 2.11.7: звонок — на основной номер контакта, если включено (journalCallNumber)
        val number = journalCallNumber(group)
        viewModelScope.launch {
            when (val route = simRouter.route(number)) {
                is SimRouter.Route.Ask -> {
                    // Сначала возвращаем строку, потом показываем выбор
                    onBeforeDialog()
                    askSim(number, SimAction.CALL, route.sims, group.displayName, missing = true)
                }
                SimRouter.Route.System -> if (state.value.sims.size > 1) {
                    onBeforeDialog()
                    chooseSim(number, SimAction.CALL, group.displayName)
                } else call(number)
                is SimRouter.Route.Card, SimRouter.Route.Emergency -> call(number)
            }
        }
    }

    /**
     * Написать на адрес из карточки.
     *
     * Тот же путь, что у свайпа «письмо»: один метод на обе точки входа,
     * чтобы поведение не разошлось при правках.
     *
     * 2.1.0: почтового приложения нет — было «Почтовое приложение
     * не найдено», стало — адрес молча копируется (запасной путь по правилу
     * автора 07.11.2026): его можно вставить туда, откуда человек пишет.
     */
    override fun openEmail(address: String) {
        if (!actions.openEmail(address)) {
            Logger.i(TAG, "Почтового приложения нет — адрес скопирован")
            contacts.copyEmail(address)
        }
    }

    /**
     * Долгое нажатие цифры на клавиатуре.
     *
     * @return true, если вызов начат; false — слот пуст и нужно предложить
     *         назначить контакт
     */
    override suspend fun dialSpeedDial(digit: Int): Boolean {
        val entry = speedDialStore.get(digit) ?: return false
        call(entry.number)
        return true
    }
}


/** Тег журнала — прежний, «DialerVM»: строки в журнале разработчика не меняются. */
private const val TAG = "DialerVM"
