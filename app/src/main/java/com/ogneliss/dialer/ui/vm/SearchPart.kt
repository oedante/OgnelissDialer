package com.ogneliss.dialer.ui.vm

import androidx.compose.runtime.Stable
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.di.DefaultDispatcher
import com.ogneliss.dialer.log.Logger
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.ogneliss.dialer.util.DialDigits
import com.ogneliss.dialer.util.VoiceInput
import com.ogneliss.dialer.util.VoiceQueryParser

/**
 * ПОИСК И ФИЛЬТРЫ ЖУРНАЛА (вынесено из DialerViewModel в 2.9.18, техдолг, этап 4б):
 * набор в поле (сервисные коды, IMEI), поиск с догрузкой журнала, голосовой
 * ввод, фильтр «пропущенные / незнакомые / SIM / период».
 */
interface SearchActions {
    val imeiInfo: StateFlow<List<String>?>
    fun dismissImei()
    fun onQueryChange(q: String)
    val filter: StateFlow<CallLogFilter>
    fun setFilter(value: CallLogFilter)
    val filteredLog: StateFlow<List<CallLogGroup>>
    fun handleVoiceResult(variants: List<String>)
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class SearchPart @Inject constructor(
    private val callLogLoader: CallLogLoader,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val simRepo: SimRepository,
    private val blocking: BlockingController,
    /** Порядок выдачи и как показывать имя. */
    private val settings: SettingsPart,
    /** Фильтр «с напоминанием». */
    private val reminders: RemindersPart,
    private val callActions: CallActionsHolder,
    ctx: VmContext
) : VmPart(ctx), SearchActions {
    /** Сервисные коды и IMEI (*#06#) — тот же CallActions, что у звонков. */
    private val actions get() = callActions.actions

    /**
     * Задача текущего поиска.
     *
     * Хранится, чтобы отменить её при следующем нажатии: продолжать
     * искать по «5» после ввода «55» бессмысленно, а результат первого
     * поиска мог бы прийти позже второго и перезаписать его.
     */
    private var searchJob: Job? = null

    /**
     * Окно IMEI после *#06# (2.9.5): список IMEI по слотам; пустой — прочитать
     * нельзя (окно скажет, где посмотреть); null — окна нет. Разбор у readImeis.
     */
    private val _imeiInfo = MutableStateFlow<List<String>?>(null)
    override val imeiInfo: StateFlow<List<String>?> = _imeiInfo.asStateFlow()

    override fun dismissImei() {
        _imeiInfo.value = null
    }

    override fun onQueryChange(q: String) {
        // Поле ввода обновляется мгновенно и синхронно: задержка здесь
        // означала бы, что цифра появляется с запозданием после нажатия,
        // а это ощущается как подвисание клавиатуры
        _state.update { it.copy(query = q) }

        /*
         * СЕРВИСНЫЙ КОД — СРАЗУ, КАК НАБРАН (2.9.1, форум: «secret code обрабатывать
         * не умеет?»). *#*#код#*#* и *#06# срабатывают на последнем символе,
         * как в системной звонилке, — без кнопки вызова. Передан — поле пустеет;
         * система не приняла — код остаётся в поле, кнопка вызова попробует ещё раз.
         */
        /*
         * 2.9.5 (автор: «не работают»): *#06# показываем сами — окном с IMEI
         * (CallActions.readImeis). Прочитать нельзя — пусть попробует система
         * (handleMmi); не взяла и она — окно скажет, где посмотреть IMEI.
         * Поле пустеет в любом случае: код отработан, звонить им некуда.
         */
        if (q.trim() == com.ogneliss.dialer.call.ServiceCodes.IMEI) {
            val imeis = actions.readImeis()
            _imeiInfo.value = when {
                imeis != null -> imeis
                actions.handleSecretCode(q) -> null
                else -> emptyList()
            }
            _state.update { it.copy(query = "", filteredContacts = emptyList(), filteredLog = emptyList()) }
            searchJob?.cancel()
            return
        }
        if (com.ogneliss.dialer.call.ServiceCodes.isComplete(q) && actions.handleSecretCode(q)) {
            _state.update { it.copy(query = "", filteredContacts = emptyList(), filteredLog = emptyList()) }
            searchJob?.cancel()
            return
        }

        searchJob?.cancel()

        // Пустой запрос очищаем сразу, без похода в фон: ждать нечего,
        // а мигание прежних результатов заметно
        if (q.isEmpty()) {
            _state.update { it.copy(filteredContacts = emptyList(), filteredLog = emptyList()) }
            return
        }

        searchJob = viewModelScope.launch { applyFilter(q) }
    }

    /**
     * ПРИМЕНЕНИЕ ПОИСКОВОГО ЗАПРОСА.
     *
     * ── Почему в фоновом потоке ────────────────────────────────────────────
     * Поиск перебирает все контакты и все загруженные записи журнала,
     * для каждого имени считает совпадение по T9 и ранжирует результат.
     * На тысяче контактов это десятки миллисекунд.
     *
     * Раньше он выполнялся синхронно в главном потоке прямо в обработчике
     * нажатия — то есть между нажатием на цифру и её появлением
     * на экране. При бюджете 16 мс на кадр это гарантированный пропуск
     * кадров, который ощущается как «клавиатура залипает».
     *
     * ── Короткая пауза перед началом ───────────────────────────────────────
     * Между цифрами при быстром наборе проходит 60–100 мс. Пауза
     * в 120 мс означает, что при наборе «495» поиск выполнится один раз
     * вместо трёх: два промежуточных результата пользователь всё равно
     * не успел бы прочитать.
     *
     * Пауза не задерживает отображение самой цифры — та появляется сразу,
     * см. onQueryChange.
     */
    /** Применить запрос (и после обновления журнала, и после смены сортировки). */
    suspend fun applyFilter(query: String) {
        delay(SEARCH_DEBOUNCE_MS)

        /*
         * ПОИСК ДОГРУЖАЕТ ЖУРНАЛ, ЕСЛИ НУЖНО.
         *
         * ══════════════════════════════════════════════════════════════════
         * ЗАЧЕМ
         * ══════════════════════════════════════════════════════════════════
         * Журнал читается страницами: при открытии загружены последние
         * 500 записей. Поиск работал по ним — и звонок годичной давности
         * не находился, хотя он есть.
         *
         * Человек при этом не понимает, почему: он помнит, что звонил,
         * а приложение говорит «ничего не найдено».
         *
         * ── Как решено ─────────────────────────────────────────────────────
         * Если по загруженному ничего не нашлось, подгружаем следующую
         * страницу и пробуем снова. И так, пока не найдём или пока
         * журнал не кончится.
         *
         * ── Почему не грузим всё сразу ─────────────────────────────────────
         * Большинство запросов находят ответ на первой же странице:
         * ищут тех, с кем общались недавно. Читать десять тысяч записей
         * ради этого — платить за редкий случай на каждом поиске.
         *
         * ── Про предел ─────────────────────────────────────────────────────
         * MAX_SEARCH_PAGES ограничивает глубину: без него поиск
         * несуществующего номера прочёл бы весь журнал, и человек ждал бы
         * секунды ради «не найдено».
         */
        var attempts = 0
        while (
            attempts < MAX_SEARCH_PAGES &&
            query.isNotEmpty() &&
            callLogLoader.canLoadMore &&
            !hasMatches(query)
        ) {
            attempts++

            val more = suspendRunCatching { callLogLoader.loadNextPage() }.getOrNull()
                ?: break

            _state.update { it.copy(callLog = more) }

            // Запрос мог измениться, пока грузили: тогда результат
            // уже не нужен
            if (_state.value.query != query) return
        }

        val current = _state.value
        val order = settings.settingsState.value.sortOrder

        val result = withContext(defaultDispatcher) {
            ContactSearch.search(
                contacts = current.contacts,
                callLog = current.callLog,
                query = query,
                order = order,
                notes = current.notes
            )
        }

        // Запрос мог измениться, пока шёл поиск: тогда результат уже
        // не нужен, и показывать его — значит показать ответ на вопрос,
        // которого больше нет
        if (_state.value.query != query) return

        // Имена найденных — в выбранной форме (1.6.2, ContactNames)
        val nameFormat = settings.settingsState.value.contactNameFormat
        val shownContacts = result.contacts.map { ContactNames.present(it, nameFormat) }

        _state.update {
            it.copy(filteredContacts = shownContacts, filteredLog = result.callLog)
        }
    }

    /**
     * Есть ли совпадения в загруженном.
     *
     * Дешёвая проверка перед подгрузкой: полный поиск с ранжированием
     * стоит дороже, а здесь нужен только ответ «да или нет».
     */
    private fun hasMatches(query: String): Boolean {
        val state = _state.value

        // Буквами (1.6.0) — то же сравнение, что в поиске: имя и заметка
        if (com.ogneliss.dialer.util.TextFold.isTextQuery(query)) {
            val text = query.trim()
            return state.contacts.any {
                ContactSearch.nameMatchesText(it.displayName, text) ||
                    ContactSearch.orgMatchesText(it, text)
            } ||
                state.callLog.any { group ->
                    ContactSearch.nameMatchesText(group.displayName, text) ||
                        com.ogneliss.dialer.util.TextFold.contains(state.notes[group.e164]?.note, text)
                }
        }

        val digits = query.filter { it.isDigit() }
        if (digits.isEmpty()) return true

        /*
         * Сравнение то же, что в поиске: «8961…» и «+7961…» — один
         * номер. Здесь это важно не меньше: по ответу решается,
         * догружать ли журнал глубже, и расхождение с поиском дало бы
         * «ничего не найдено» там, где совпадение есть.
         */
        return state.contacts.any { contact ->
            // 2.10.9: и имя с фамилией подряд — как в самом поиске
            ContactSearch.nameMatchesT9(contact.displayName, digits) ||
                contact.numbers.any { DialDigits.matches(it.value, digits) }
        } || state.callLog.any { group ->
            DialDigits.matches(group.number, digits)
        }
    }

    // ── Фильтры журнала ────────────────────────────────────────────────────

    private val _filter = MutableStateFlow(CallLogFilter())
    override val filter: StateFlow<CallLogFilter> = _filter

    override fun setFilter(value: CallLogFilter) {
        _filter.value = value
    }

    /**
     * Журнал с применённым фильтром.
     *
     * Фильтрация идёт по уже загруженным карточкам, а не запросом
     * к провайдеру: при постраничной загрузке запрос с условием
     * сбил бы смещения, и подгрузка сломалась бы.
     */
    override val filteredLog: StateFlow<List<CallLogGroup>> = combine(
        state, _filter
    ) { uiState, activeFilter ->
        uiState to activeFilter
    }
        /*
         * Пропускаем повторы с одинаковым результатом.
         *
         * `state` меняется часто: при загрузке контактов, при появлении
         * данных определителя, при обновлении заметок. Фильтр журнала
         * зависит только от трёх его частей, и пересчитывать выборку
         * при изменении остальных незачем.
         *
         * distinctUntilChanged по этим трём частям отсекает лишние
         * пересчёты — а каждый из них перебирает весь журнал.
         */
        .distinctUntilChangedBy { (uiState, activeFilter) ->
            /*
             * Отметки о спаме — тоже часть ключа.
             *
             * Фильтр «Спам» отбирает по ним, и без этого после новой
             * отметки отфильтрованный журнал остался бы прежним до любого
             * другого изменения. Берётся сам набор номеров, а не размер:
             * снять одну отметку и поставить другую — размер тот же,
             * а выдача другая.
             */
            listOf(uiState.callLog, uiState.notes.size, uiState.spamMarks.keys, activeFilter)
        }
        .map { (uiState, activeFilter) ->
            /*
             * Фильтрация в фоне: перебор всех записей журнала
             * с проверкой типа, периода, SIM и принадлежности контактам.
             * На трёх тысячах записей это десятки миллисекунд, а поток
             * собирается в viewModelScope — то есть в главном потоке.
             */
            withContext(defaultDispatcher) {
                val known = uiState.contacts.flatMapTo(HashSet()) { c ->
                    c.numbers.map { it.e164 }
                }
                // Набор меток спама живёт в одном месте: продублировав его
                // здесь, мы получили бы фильтр, расходящийся с фактической
                // блокировкой
                val spam = blocking.spamNumbers(uiState.spamMarks)

                CallLogFilter.apply(
                    groups = uiState.callLog,
                    filter = activeFilter,
                    slotResolver = { simRepo.slotForAccountId(it) },
                    spamNumbers = spam,
                    knownNumbers = known,
                    // Заметки и напоминания уже загружены для строк
                    // журнала: отдельного чтения фильтр не требует
                    notedNumbers = uiState.notes.keys,
                    remindedNumbers = reminders.activeReminders.value.mapTo(HashSet()) { it.e164 }
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ── Голосовой ввод ─────────────────────────────────────────────────────

    /**
     * Обработка распознанной фразы.
     *
     * Номер набирается сразу, имя подставляется в строку поиска —
     * звонить по совпадению имени автоматически опасно: распознавание
     * ошибается, и «позвони Ане» легко превратится в «позвони Ване».
     * Пусть пользователь подтвердит нажатием.
     */
    override fun handleVoiceResult(variants: List<String>) {
        when (val query = VoiceInput.pickBest(variants)) {
            is VoiceQueryParser.Query.Number -> {
                Logger.i("Voice", "Распознан номер, цифр: ${query.digits.length}")
                onQueryChange(query.digits)
            }
            is VoiceQueryParser.Query.Name -> {
                Logger.i("Voice", "Распознано имя, ищу по контактам")
                searchByName(query.text)
            }
            VoiceQueryParser.Query.Empty ->
                Logger.d("Voice", "Распознать не удалось")
        }
    }


    /** Поиск контакта по произнесённому имени через T9-индекс. */
    private fun searchByName(name: String) {
        val digits = com.ogneliss.dialer.t9.T9Engine.toDigits(name)
        if (digits.isNotEmpty()) onQueryChange(digits)
    }

    private companion object {
        /**
         * Пауза перед выполнением поиска.
         *
         * 120 мс: между цифрами при быстром наборе проходит 60–100 мс,
         * то есть пауза склеивает их в один поиск. Больше — человек
         * успевает заметить задержку; меньше — склейки не происходит.
         */
        /**
         * Сколько страниц догружать при поиске.
         *
         * Пять по 200 — тысяча записей сверх первых пятисот. Дальше
         * ждать дольше, чем человек готов: он скорее решит, что
         * приложение зависло.
         */
        const val MAX_SEARCH_PAGES = 5

        const val SEARCH_DEBOUNCE_MS = 120L
    }
}
