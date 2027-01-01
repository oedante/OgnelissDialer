package com.ogneliss.dialer.ui.vm

import android.app.Application
import androidx.compose.runtime.Stable
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.di.DefaultDispatcher
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import com.ogneliss.dialer.settings.ContactNameFormat
import com.ogneliss.dialer.ui.components.BlockedReasonText
import com.ogneliss.dialer.ui.components.CallLogRowState

/**
 * ГОТОВЫЕ СТРОКИ ЖУРНАЛА (вынесено из DialerViewModel в 2.9.18, техдолг, этап 4б):
 * пометки блокировки, имена от оператора, карты из книги, сборка в фоне
 * с повторным использованием неизменных строк. Разбор строки — CallLogRowMapper.
 */
interface RowActions {
    val rows: StateFlow<List<com.ogneliss.dialer.ui.components.CallLogRowState>>
    fun rebuildRows(
        groups: List<CallLogGroup>,
        labels: CallLogRowMapper.Labels,
        dateFormat: java.text.SimpleDateFormat
    )
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class RowsPart @Inject constructor(
    private val app: Application,
    private val blocking: BlockingController,
    private val blockedCallLog: BlockedCallLog,
    private val networkNames: NetworkNames,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    /** Как показывать имя, «Оператор и регион». */
    private val settings: SettingsPart,
    /** Значок напоминания в строке. */
    private val reminders: RemindersPart,
    ctx: VmContext
) : VmPart(ctx), RowActions {
    private val _rows = MutableStateFlow<List<CallLogRowState>>(emptyList())

    /** Идущая пересборка строк: новая отменяет её (1.8.0) — разбор у rebuildRows. */
    private var rowsJob: Job? = null

    /** В какой обстановке собраны нынешние строки (1.8.0): CallLogRowMapper.Context. */
    private var rowsContext: CallLogRowMapper.Context? = null

    /** Карты из книги для строк журнала (1.8.0) — разбор у bookMapsFor. */
    @Volatile
    private var bookMaps: BookMaps? = null

    /**
     * ГОТОВЫЕ К ОТРИСОВКЕ СТРОКИ.
     *
     * ── Почему подготовка ушла из экрана во ViewModel ──────────────────────
     * Раньше она выполнялась внутри `remember` в composable, то есть
     * **в главном потоке**. На трёх тысячах записей это разбор трёх тысяч
     * номеров через libphonenumber прямо во время отрисовки — заметная
     * пауза при каждой подгрузке страницы.
     *
     * Здесь работа идёт на Default: счётная задача, пул по числу ядер.
     * Экран получает готовый список и только рисует.
     *
     * ── Инкрементально ─────────────────────────────────────────────────────
     * Подгрузка добавляет полторы сотни записей, а пересобирался список
     * целиком. Теперь строки, чьи данные не изменились, переиспользуются:
     * сравнивается целочисленный отпечаток.
     */
    override val rows: StateFlow<List<CallLogRowState>> = _rows

    /**
     * Пересборка строк.
     *
     * @param labels локализованные подписи — их знает только слой
     *        интерфейса, поэтому передаются снаружи
     */
    override fun rebuildRows(
        groups: List<CallLogGroup>,
        labels: CallLogRowMapper.Labels,
        dateFormat: java.text.SimpleDateFormat
    ) {
        /*
         * ПОСЛЕДНЯЯ ПЕРЕСБОРКА ВЫИГРЫВАЕТ (1.8.0).
         *
         * Звонок, заметка, подгрузка страницы — каждое запускало пересборку
         * отдельной корутиной, и прежняя не отменялась. Две шли рядом,
         * и та, что заканчивалась позже, — иногда это была СТАРАЯ — писала
         * свои строки поверх свежих: до следующего обновления журнал
         * показывал прошлое. Теперь новая отменяет прежнюю; результат
         * отменённой отбрасывается: withContext возвращается отменой,
         * и до записи в _rows дело не доходит.
         */
        rowsJob?.cancel()
        rowsJob = viewModelScope.launch {
            val current = state.value
            /*
             * Подписи о блокировке читаются ДО перехода в фон.
             *
             * snapshot обращается к базе и потому suspend, а внутри
             * withContext мы уже в счётном диспетчере: запрос к диску
             * оттуда занял бы поток, предназначенный для вычислений.
             */
            /*
             * ПОМЕТКА О БЛОКИРОВКЕ — ИЗ ДВУХ ИСТОЧНИКОВ.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ ОДНОГО МАЛО
             * ══════════════════════════════════════════════════════════════
             * blockedCallLog хранит вызовы, которые МЫ отклонили: причина
             * записывается в момент срабатывания.
             *
             * Но человек блокирует номер заранее — из карточки или
             * свайпом. Пока заблокированный не позвонит, записи там нет,
             * и в журнале ничего не менялось: номер выглядел обычным,
             * хотя звонки от него уже не пройдут.
             *
             * Именно это вы и заметили.
             *
             * ── Что добавлено ──────────────────────────────────────────────
             * Правила блокировки. Если номер в чёрном списке, пометка
             * стоит сразу — независимо от того, звонил он после этого
             * или нет.
             *
             * ── Почему записи о вызове важнее ──────────────────────────────
             * Она точнее: говорит не только «заблокирован», но и почему
             * именно — правило, оценка риска, системный список.
             * Поэтому она и перекрывает общую пометку.
             */
            val blockRules = runCatching {
                blocking.allRules.first().filter { it.isBlock }
            }.getOrDefault(emptyList())
            // Точные правила на обе карты и круглые сутки — по номеру, как раньше; остальные — по записи
            val activeRules = blockRules
                .filter { !it.isMask && it.sim == com.ogneliss.dialer.data.RuleSim.BOTH && it.time == null }
                .map { it.pattern }
                .toSet()

            val ruleLabel = app.getString(R.string.blocked_by_rule)

            val blockedLabels = buildMap {
                activeRules.forEach { pattern -> put(pattern, ruleLabel) }

                /*
                 * ПОМЕТКА ДЛЯ ПРАВИЛ-МАСОК.
                 *
                 * Строка выше кладёт в карту сам шаблон, а ищут в ней
                 * потом по номеру: blockedLabels[group.e164]. Для точного
                 * правила это одно и то же, а для маски «+7800*» —
                 * нет: ключ «+7800*» не совпадёт ни с одним номером,
                 * и в журнале заблокированные по маске выглядели
                 * обычными записями.
                 *
                 * Поэтому маски раскрываем по номерам, которые реально
                 * есть в журнале. Их немного, и сравнение идёт только
                 * с масками, а не со всеми правилами.
                 *
                 * putIfAbsent: точное правило точнее маски и уже стоит.
                 */
                /*
                 * 2.9.22: правило одной SIM (RuleSim) — тоже по записи: метка у звонка
                 * той карты, на которую правило действует. Карта записи — её последнего
                 * звонка; неизвестна (одна SIM) — правило действует, как и при звонке.
                 * Правило со временем (RuleTime) — по времени последнего звонка записи.
                 */
                val perGroup = blockRules.filter {
                    it.isMask || it.sim != com.ogneliss.dialer.data.RuleSim.BOTH || it.time != null
                }
                if (perGroup.isNotEmpty()) {
                    val slotOfSub = current.sims.associate { it.subscriptionId.toString() to it.slotIndex }
                    groups.forEach { group ->
                        val slot = group.subscriptionId?.let { slotOfSub[it] }
                        val minute = com.ogneliss.dialer.data.RuleTime.minuteOf(group.lastDate)
                        if (group.e164.isNotBlank() &&
                            perGroup.any { it.appliesTo(slot, minute) && RulePattern.matches(it.pattern, group.e164) }
                        ) {
                            putIfAbsent(group.e164, ruleLabel)
                        }
                    }
                }

                /*
                 * «Без звука — тихие часы» (1.8.0) — у звонка, а не у номера:
                 * по ключу строки, и только той, чей последний звонок — тот
                 * самый тихий. Маппер ищет сначала по ключу строки, потом
                 * по номеру. Разбор — BlockedCallLog.silencedRows.
                 */
                val reasons = blockedCallLog.snapshot()
                reasons.forEach { (number, entry) ->
                    if (entry.outcome != BlockedCallLog.Outcome.SILENCED) {
                        put(number, BlockedReasonText.format(app, entry))
                    }
                }
                BlockedCallLog.silencedRows(groups, reasons).forEach { (rowKey, entry) ->
                    put(rowKey, BlockedReasonText.format(app, entry))
                }
            }
            // Имена от оператора (1.8.0) — тоже до перехода в фон: чтение базы
            val operatorNames = networkNames.snapshot()

            /*
             * ГОТОВЫЕ СТРОКИ — ТОЛЬКО ИЗ ТОЙ ЖЕ ОБСТАНОВКИ (1.8.0).
             *
             * Строки прошлой сборки берутся повторно, если подписи, формат
             * даты, часовой пояс и регион номеров те же: они общие для всех
             * строк и в отпечаток строки не входят. Сменили язык — всё
             * собирается заново. Разбор — CallLogRowMapper.Context.
             */
            val buildContext = CallLogRowMapper.contextOf(labels, dateFormat)
            val previous = if (buildContext != null && buildContext == rowsContext) _rows.value else emptyList()
            val nameFormat = settings.settingsState.value.contactNameFormat

            val prepared = withContext(defaultDispatcher) {
                val book = bookMapsFor(current.contacts, nameFormat)
                CallLogRowMapper.mapIncremental(
                    groups = groups,
                    previous = previous,
                    numberInfo = current.numberInfo,
                    knownNumbers = book.known,
                    /*
                     * ЗНАЧОК SIM — ТОЛЬКО КОГДА КАРТ ДВЕ.
                     *
                     * ══════════════════════════════════════════════════════
                     * ЗАЧЕМ ЭТО УСЛОВИЕ
                     * ══════════════════════════════════════════════════════
                     * На одной карте значок «1» стоял у каждой строки
                     * журнала и не сообщал ничего: выбора всё равно нет.
                     * Хуже того, его принимали за счётчик повторных
                     * звонков — так его прочитал сторонний разбор
                     * интерфейса, и это разумное прочтение: маленькая
                     * цифра рядом со стрелкой выглядит как количество.
                     *
                     * Когда карт две, значок необходим: без него нельзя
                     * понять, с какой ушёл вызов.
                     */
                    simSlots = if (current.sims.size > 1) {
                        current.sims.associate {
                            it.subscriptionId.toString() to it.slotIndex
                        }
                    } else {
                        emptyMap()
                    },
                    /*
                     * Карта по НОМЕРУ, а не по contactId.
                     *
                     * contactId разбирается из CACHED_LOOKUP_URI журнала,
                     * а на многих прошивках последний сегмент этой строки —
                     * lookup-ключ, а не число: разбор возвращает null,
                     * и фотография не находится никогда.
                     *
                     * Номер в E.164 есть у каждой записи и от кэша
                     * журнала не зависит.
                     */
                    /*
                     * Порядок тот же, что при выборе имени: первый
                     * по алфавиту. Иначе карточка могла показать имя
                     * одного контакта с фотографией другого
                     */
                    /*
                     * Подписи о блокировке.
                     *
                     * Формируются здесь, а не в маппере: нужен контекст
                     * для чтения строк, а маппер работает в фоне
                     * и о ресурсах не знает.
                     */
                    blockedLabels = blockedLabels,
                    contactPhotos = book.photos,
                    notes = current.notes,
                    dateFormat = dateFormat,
                    labels = labels,
                    // Настройка «Оператор и регион»: у всех, только
                    // у незнакомых или не показывать
                    carrierInfo = settings.settingsState.value.carrierInfo,
                    // Значок напоминания в строке
                    remindedNumbers = reminders.activeReminders.value.mapTo(HashSet()) { it.subscriber },
                    // «Фамилия Имя» (1.6.2): имя из журнала переставляется,
                    // только если это имя того же контакта — ContactNames
                    contactNames = book.journalNames,
                    // Имя — из книги, а не из журнала (1.7.0): разбор у CallLogRowMapper.nameOf.
                    // Тот же порядок, что у фото: первый по алфавиту
                    bookNames = book.names,
                    // Имена от оператора (1.8.0): у номеров не из книги
                    networkNames = operatorNames,
                    numberLines = book.numberLines
                )
            }
            _rows.value = prepared
            rowsContext = buildContext
        }
    }

    /**
     * КАРТЫ ИЗ ТЕЛЕФОННОЙ КНИГИ ДЛЯ СТРОК ЖУРНАЛА (1.8.0).
     *
     * «Номер в книге», фото, имя по номеру и «Фамилия Имя». Книга меняется
     * редко, а строки пересобираются при каждом звонке, заметке, подгрузке
     * страницы — и каждый раз тысячи контактов сортировались дважды (для фото
     * и для имени) со строчными буквами в каждом сравнении. С тех пор как
     * готовые строки снова берутся повторно, это была бы почти вся работа
     * пересборки. Теперь карты считаются заново, только когда изменилась
     * книга или «Как показывать имя».
     */
    private class BookMaps(
        val contacts: List<Contact>,
        val nameFormat: ContactNameFormat,
        val known: Set<String>,
        val photos: Map<String, String>,
        val names: Map<String, String>,
        val numberLines: Map<String, String>,
        val journalNames: Map<Pair<String, String>, String>
    )

    /*
     * Книга сравнивается по содержимому: при обновлении журнала она
     * перечитывается и приходит новым списком с теми же контактами.
     * Сравнение — один проход, сортировка с картами — несколько.
     */
    private fun bookMapsFor(contacts: List<Contact>, nameFormat: ContactNameFormat): BookMaps {
        bookMaps?.let { cached ->
            if (cached.nameFormat == nameFormat && (cached.contacts === contacts || cached.contacts == contacts)) {
                return cached
            }
        }
        /*
         * Фото и имя — первого по алфавиту, один порядок на обе карты:
         * иначе строка могла показать имя одного контакта с фотографией
         * другого. Строчные буквы считаются один раз на контакт, а не
         * в каждом сравнении сортировки.
         */
        val sorted = contacts
            .map { it.displayName.lowercase() to it }
            .sortedBy { it.first }
        val photos = HashMap<String, String>()
        val names = HashMap<String, String>()
        sorted.forEach { (_, contact) ->
            // 2.1.3: без пустых ключей — иначе скрытый номер получил бы имя и фото
            // контакта, у которого «номер» из одних знаков
            val numbers = contact.numbers.filter { it.e164.isNotBlank() }
            contact.photoUri?.let { photo -> numbers.forEach { photos.putIfAbsent(it.e164, photo) } }
            if (contact.displayName.isNotBlank()) {
                numbers.forEach { names.putIfAbsent(it.e164, contact.displayName) }
            }
        }
        return BookMaps(
            contacts = contacts,
            nameFormat = nameFormat,
            known = contacts.flatMapTo(HashSet()) { c -> c.numbers.map { it.e164 } },
            photos = photos,
            names = names,
            numberLines = CallLogRowMapper.numberLines(sorted.map { it.second }),
            journalNames = ContactNames.journalNames(contacts, nameFormat)
        ).also { bookMaps = it }
    }
}
