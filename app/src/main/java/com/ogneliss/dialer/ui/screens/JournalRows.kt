package com.ogneliss.dialer.ui.screens

/*
 * СТРОКИ ЖУРНАЛА (2.9.21, техдолг, этап 5): сборка готовых строк, закреплённых, дней
 * и подписей — вынесена из MainDialerScreen; там остался вид экрана.
 */

import androidx.compose.runtime.remember
import androidx.core.os.ConfigurationCompat
import com.ogneliss.dialer.ui.components.swipe.RevealAction
import com.ogneliss.dialer.ui.SettingsState
import com.ogneliss.dialer.settings.SwitchSetting
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.data.PinnedContacts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.JournalDays
import com.ogneliss.dialer.data.CallLogGroup
import com.ogneliss.dialer.data.CallLogRowMapper
import com.ogneliss.dialer.data.CallType
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.components.*
import com.ogneliss.dialer.ui.components.CallLogRowState
import com.ogneliss.dialer.data.RulePattern
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.foundation.lazy.LazyListState
import com.ogneliss.dialer.ui.UiState

/**
 * Готовые строки журнала и всё, что к ним нужно экрану (2.9.21, техдолг, этап 5: вынесено
 * из MainDialerScreen). Снимок значений на эту перерисовку: читаются они внутри
 * rememberJournalRows, и при их смене перерисовывается MainDialerScreen — как и до выноса.
 */
internal class JournalRows(
    val rows: List<CallLogRowState>,
    val startHint: RevealAction?,
    val endHint: RevealAction?,
    val contactRows: List<CallLogRowState>,
    val pinnedRows: List<CallLogRowState>,
    val pinnedWithoutCalls: List<PinnedOnlyRow>,
    val dateGroups: List<Pair<Long, List<CallLogRowState>>>,
    val dayLocale: Locale,
    val dayLabels: Map<Long, String>,
    val dayLabelForKey: (Any) -> String?,
    val liveRow: (CallLogRowState) -> CallLogRowState
)

/**
 * Строки журнала: из записей — готовые строки с подписями и пометками, закреплённые сверху,
 * разбиение по дням и подписи дней, подсказки свайпа, контакты в выдаче поиска. Код — прежний,
 * из MainDialerScreen.
 */
@Composable
internal fun rememberJournalRows(
    vm: DialerViewModel,
    state: UiState,
    settings: SettingsState,
    rules: List<com.ogneliss.dialer.data.NumberRule>,
    reminders: List<com.ogneliss.dialer.data.RemindersRepository.Reminder>,
    activeFilter: com.ogneliss.dialer.data.CallLogFilter,
    listState: LazyListState,
    hiddenKeys: Set<String>,
    list: List<CallLogGroup>,
    today: Long,
    infoLabels: CallLogRowMapper.Labels,
    contactPhotos: Map<String, String>
): JournalRows {
    // ── Формат даты, зависящий от локали (2.9.21: здесь, а не параметром — SimpleDateFormat для Compose неустойчив) ──
    val configuration = LocalConfiguration.current
    val locale = ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()
    val dateFormat = remember(locale) { SimpleDateFormat("d MMM, HH:mm", locale) }
    val allRows by vm.rows.collectAsStateWithLifecycle()

    /*
     * СТРОКИ, КОТОРЫЕ ДЕЙСТВИТЕЛЬНО ПОКАЗЫВАЮТСЯ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ФИЛЬТРЫ НЕ РАБОТАЛИ
     * ══════════════════════════════════════════════════════════════════════
     * Фильтр применялся к `list`, а на экран шли `rows` — полный набор
     * из модели. Отбор происходил и никуда не девался.
     *
     * Выглядело это так: пустое состояние появлялось сверху (потому
     * что отфильтрованный `list` пуст), а под ним оставался прежний
     * список целиком. Человек видел одновременно «звонков нет»
     * и сами звонки.
     *
     * Здесь строки отбираются по тем же ключам, что и список: у записи
     * журнала и у строки один ключ, и сопоставление точное.
     */
    /*
     * ФИЛЬТР ВХОДИТ В КЛЮЧ ПЕРЕСЧЁТА.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ СБРОС НЕ РАБОТАЛ
     * ══════════════════════════════════════════════════════════════════════
     * Ключи были только allRows и list. При сбросе фильтра меняется
     * activeFilter, а list пересчитывается своим потоком — с задержкой
     * в кадр.
     *
     * В этот момент remember видел прежние allRows и прежний list,
     * ключ не менялся — и возвращал старый отбор. Дальше list приходил
     * новый, но пересчёт уже не запускался: ключ снова совпадал.
     *
     * Список так и оставался отфильтрованным до перезапуска приложения.
     *
     * ── Почему добавление фильтра решает ───────────────────────────────────
     * activeFilter меняется в тот же миг, что и нажатие. Ключ становится
     * другим сразу, и ветка «фильтра нет» отдаёт полный список,
     * не дожидаясь потока.
     */
    val shownRows = remember(allRows, list, activeFilter, state.query, hiddenKeys) {
        val shown = if (!activeFilter.isActive && state.query.isEmpty()) {
            allRows
        } else {
            val visible = list.mapTo(HashSet()) { it.key }
            allRows.filter { it.key in visible }
        }
        if (hiddenKeys.isEmpty()) shown else shown.filterNot { it.key in hiddenKeys }
    }

    /*
     * ВОССТАНОВЛЕНИЕ, КОГДА СТРОКИ УЖЕ ПРИШЛИ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ОДНОГО initialFirstVisibleItemIndex НЕ ХВАТИЛО
     * ══════════════════════════════════════════════════════════════════════
     * Начальное положение применяется в момент первого измерения списка.
     * А при возврате из карточки список в этот момент ещё пуст: строки
     * собираются в фоне и приходят кадром позже. Пустому списку нечего
     * прокручивать, положение обрезается до нуля — и человек снова
     * оказывается в начале, хотя значение во ViewModel сохранилось
     * правильно.
     *
     * Поэтому положение восстанавливается ещё раз, когда строки
     * появились.
     *
     * ── Один раз за заход на экран ─────────────────────────────────────────
     * Признак живёт в remember: при возврате композиция создаётся заново,
     * и восстановление срабатывает снова. Но пока человек остаётся
     * на экране, список больше не дёргается — иначе любое обновление
     * журнала (новый звонок) возвращало бы его к сохранённой позиции.
     */



    /*
     * Подсказки прямого действия: иконка и цвет под строкой.
     *
     * Зависят только от настроек жестов, поэтому считаются один раз
     * на экран, а не для каждой строки — иначе одна и та же работа
     * повторялась бы десятки раз при прокрутке.
     */
    val startHint = remember(settings.swipeRight) {
        vm.directActionAppearance(settings.swipeRight)
    }
    val endHint = remember(settings.swipeLeft) {
        vm.directActionAppearance(settings.swipeLeft)
    }


    /*
     * Найденные контакты как строки журнала.
     *
     * Контакт превращается в CallLogGroup: у него есть номер, имя
     * и фотография — всё, что нужно карточке. Счётчики нулевые,
     * и карточка их не показывает.
     *
     * Так найденный контакт получает тот же свайп, что и запись
     * журнала: поиск нужен, чтобы быстро позвонить, и жест должен
     * работать одинаково.
     */
    val contactRows = remember(state.filteredContacts, contactPhotos, state.query) {
        state.filteredContacts.mapNotNull { contact ->
            val primary = contact.numbers.firstOrNull() ?: return@mapNotNull null
            CallLogRowState(
                key = "contact:${contact.id}",
                number = primary.value,
                e164 = primary.e164,
                contactId = contact.id,
                isContact = true,
                title = contact.displayName,
                formattedNumber = PhoneFormatter.format(primary.value),
                dateLabel = "",
                noteLine = null,
                titleFromNote = false,
                infoLabel = null,
                infoIsWarning = false,
                photoUri = contact.photoUri,
                lastType = CallType.INCOMING,
                count = 0,
                incomingCount = 0,
                outgoingCount = 0,
                missedCount = 0,
                hasMissed = false,
                simLabel = null,
                simSlotIndex = null,
                numbersCount = contact.numbers.size,
                accessibilityLabel = contact.displayName,
                signature = contact.id.hashCode(),
                group = CallLogGroup(
                    key = "contact:${contact.id}",
                    lastCallId = -1,
                    number = primary.value,
                    e164 = primary.e164,
                    displayName = contact.displayName,
                    photoUri = contact.photoUri,
                    contactId = contact.id,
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
                    subscriptionId = null
                )
            )
        }
    }


    /*
     * ОДИН ЧЕЛОВЕК — ОДНА СТРОКА В ВЫДАЧЕ (2.9.35, Б9, обзор журнала п. 8).
     *
     * При поиске над журналом идут найденные контакты, а ниже — найденные
     * записи журнала. Человек, с которым были звонки, попадал в обе части:
     * Анна и Григорий в выдаче по цифрам, Борис по «Бор» — дважды подряд.
     * Над клавиатурой видно 4–5 строк, и дубли занимали половину из них.
     *
     * Убираем запись журнала, если её контакт уже показан выше: строка
     * контакта стоит по качеству совпадения и показывает совпавший номер,
     * а история звонков — в карточке. В журнальной части остаются номера
     * без контакта и контакты, которые выше не попали.
     */
    val rows = remember(shownRows, contactRows, state.query) {
        if (state.query.isEmpty() || contactRows.isEmpty()) return@remember shownRows
        val shownIds = contactRows.mapNotNullTo(HashSet()) { it.contactId }
        shownRows.filterNot { row -> row.contactId != null && row.contactId in shownIds }
    }

    /*
     * ПЕРВЫЙ ЗАПУСК — ОДНА ПОДСКАЗКА О ЖЕСТАХ (2.7.0, обзор вида 15.11.2026).
     *
     * Было: шторка GestureHintSheet «Два жеста, о которых стоит знать»
     * открывалась сама при первом запуске и одновременно с ней в списке
     * висела плашка о свайпах (swipeHintDone) — обе про одно, обе с «Понятно».
     * Стало: только плашка — она тише и стоит в контексте, у самих строк.
     * Шторку нигде больше не открывали (ни настройки, ни «Вопросы и ответы»),
     * поэтому компонент и признак «показана» удалены; ключ gesture_hint_shown
     * в хранилище остался неиспользуемым.
     */


    val pinnedNumbers by vm.pinnedNumbers.collectAsStateWithLifecycle()


    /*
     * Закреплённые вынесены в отдельную группу над датами.
     *
     * Ключи remember выбраны так, чтобы пересчёт шёл при настоящих
     * изменениях: размер списка, первая запись, состав закреплённых
     * и запрос. Ссылка на сам список для этого не годится — она
     * меняется при каждом обновлении журнала.
     *
     * При поиске закреплённые не показываются: человек ищет
     * конкретного абонента, и лишняя группа сверху ему мешает.
     */
    // Ключ — сами строки, а не их число и первая: иначе изменение записи
    // в середине журнала (ключ карточки меняется после каждого звонка)
    // оставляло здесь старые строки со старыми ключами
    /*
     * ══════════════════════════════════════════════════════════════════════
     * ЗАКРЕПЛЁННЫЕ — ПО КОНТАКТУ, А НЕ ТОЛЬКО ПО НОМЕРУ (1.2.4)
     * ══════════════════════════════════════════════════════════════════════
     * Закрепляется номер. Но группа журнала у контакта одна на все его
     * номера, и её «номер» — номер последнего звонка. Позвонили с другого
     * номера того же контакта — группа сменила номер, перестала совпадать
     * с закреплённым, и закреплённая карточка превращалась в «без звонков»:
     * без портрета, а нажатие открывало карточку по голому номеру, которую
     * карточка не умела искать, — и тут же закрывалась (лог 30.09.2026:
     * «Группа не найдена» на каждое нажатие).
     *
     * Теперь строка закреплена, если её номер закреплён ИЛИ закреплён любой
     * другой номер того же контакта. Порядок — по первому закреплённому
     * номеру контакта; на каждый закреплённый номер — одна строка.
     */
    /*
     * ЗАКРЕПЛЁННЫЙ — КОНТАКТ (1.3.2, 03.10.2026).
     * Было (1.2.4–1.3.1): закреплялся номер, а контакт подбирался к нему
     * здесь, на каждом пересчёте. Строка «без звонков» при этом не рисовала
     * фото и открывала карточку по номеру — после очистки журнала автор
     * видел закреплённого без портрета и без реакции на нажатие.
     * Стало: в записи хранится ключ контакта (устройство — PinnedContacts),
     * строка относится к закреплённому, если это звонок с любого номера
     * этого контакта; строка без звонков — с фото и открывает карточку
     * контакта тем же путём, что экран «Контакты».
     */
    val pins = remember(pinnedNumbers) { pinnedNumbers.map(PinnedContacts::parse) }
    val lookupById = remember(state.contacts) {
        state.contacts.associate { it.id to it.lookupKey }
    }
    /*
     * Номер → контакт по книге на экране (2.0.0): закреплённый человек
     * с двумя номерами находит строку звонка на любой из них, даже если
     * журнал сгруппирован до того, как книга дочиталась.
     */
    val lookupByNumber = remember(state.contacts) {
        buildMap {
            state.contacts.forEach { contact ->
                contact.numbers.forEach { n ->
                    if (n.e164.isBlank()) return@forEach
                    putIfAbsent(n.e164, contact.lookupKey)
                    com.ogneliss.dialer.data.CallLogGrouper.tailKey(n.e164)?.let { putIfAbsent(it, contact.lookupKey) }
                }
            }
        }
    }
    fun pinIndexOf(row: CallLogRowState): Int? {
        val lookup = row.group.contactId?.let { lookupById[it] }
            ?: lookupByNumber[row.e164]
            ?: com.ogneliss.dialer.data.CallLogGrouper.tailKey(row.e164)?.let { lookupByNumber[it] }
        return PinnedContacts.indexOf(pins, row.e164, lookup).takeIf { it >= 0 }
    }

    val pinnedRows = remember(rows, pins, lookupById, lookupByNumber, state.query) {
        if (pins.isEmpty() || state.query.isNotEmpty()) emptyList()
        else {
            // Строки идут от новых к старым: у контакта остаётся последний звонок
            rows.mapNotNull { row -> pinIndexOf(row)?.let { it to row } }
                .distinctBy { it.first }
                .sortedBy { it.first }
                .map { it.second }
        }
    }

    /*
     * ЗАКРЕПЛЁННЫЕ, ПО КОТОРЫМ НЕ БЫЛО ЗВОНКОВ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ЧТО БЫЛО НЕ ТАК
     * ══════════════════════════════════════════════════════════════════════
     * Закреплённые собирались фильтрацией строк журнала. Значит номер,
     * по которому ещё не звонили, не появлялся вовсе: в настройках
     * он числился закреплённым, а в журнале его не было.
     *
     * Заметнее всего это на городских номерах из книги — их закрепляют
     * заранее, до первого звонка, ровно ради того, чтобы не искать
     * потом. То есть функция не работала именно в том случае, ради
     * которого её и открывают.
     *
     * ── Как теперь ─────────────────────────────────────────────────────────
     * Для закреплённых без истории строка собирается из книги: имя,
     * фотография, номер. Позвонить по ней можно, а истории в ней нет —
     * потому что её и правда нет.
     */
    val pinnedWithoutCalls = remember(pins, pinnedRows, state.contacts, state.query) {
        if (pins.isEmpty() || state.query.isNotEmpty()) emptyList()
        else {
            val covered = pinnedRows.mapNotNullTo(HashSet()) { pinIndexOf(it) }
            val byLookup = state.contacts.associateBy { it.lookupKey }
            val byNumber = buildMap {
                state.contacts.forEach { contact ->
                    contact.numbers.forEach { number -> if (number.e164.isNotBlank()) putIfAbsent(number.e164, contact) }
                }
            }

            pins.withIndex()
                .filterNot { it.index in covered }
                .mapNotNull { (_, pin) ->
                    // Контакт — по ключу; не нашёлся (удалён, ключ сменился) —
                    // по запасному номеру, как закреплённый номер
                    val contact = pin.lookupKey?.let { byLookup[it] } ?: byNumber[pin.e164]
                    val e164 = pin.e164.ifEmpty { contact?.numbers?.firstOrNull()?.e164.orEmpty() }
                    if (e164.isEmpty()) return@mapNotNull null
                    PinnedOnlyRow(
                        key = pin.raw,
                        e164 = e164,
                        title = contact?.displayName ?: PhoneFormatter.format(e164),
                        photoUri = contact?.photoUri,
                        openKey = contact?.let { "contact:${it.id}" } ?: "number:$e164"
                    )
                }
        }
    }

    val unpinnedRows = remember(rows, pinnedRows) {
        if (pinnedRows.isEmpty()) rows
        else {
            val pinnedKeys = pinnedRows.mapTo(HashSet()) { it.key }
            rows.filterNot { it.key in pinnedKeys }
        }
    }


    /*
     * Разбивка по датам считается в фоне.
     *
     * На тысяче записей она занимает десятки миллисекунд — в главном
     * потоке это заметный рывок при каждом обновлении журнала.
     *
     * С 1.8.1 — по дням, как лента Ogneliss Mail (разбор в JournalDays):
     * «СЕГОДНЯ», «ВЧЕРА», «29 октября · ЧЕТВЕРГ». Заодно — день каждой
     * строки для плавающей даты (FloatingDatePill).
     */
    val dayList by produceState(
        initialValue = emptyList<Pair<Long, List<CallLogRowState>>>() to emptyMap<String, Long>(),
        unpinnedRows
    ) {
        value = withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            val groups = unpinnedRows.groupBy { JournalDays.dayStart(it.group.lastDate, now) }
                .toList()
                .sortedByDescending { it.first }
            val dayOfKey = HashMap<String, Long>(unpinnedRows.size * 2)
            groups.forEach { (day, rowsOfDay) -> rowsOfDay.forEach { dayOfKey[it.key] = day } }
            groups to dayOfKey
        }
    }
    val dateGroups = dayList.first

    // Подписи дней — на языке приложения; пересчёт — вместе с разбивкой
    // (она пересобирается и в полночь: «Сегодня» становится «Вчера»)
    val dayLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val todayText = stringResource(R.string.date_group_today)
    val yesterdayText = stringResource(R.string.date_group_yesterday)
    val dayLabels = remember(dateGroups, dayLocale, todayText, yesterdayText) {
        val now = System.currentTimeMillis()
        val dayMonth = android.text.format.DateFormat.getBestDateTimePattern(dayLocale, "dMMMM")
        val dayMonthYear = android.text.format.DateFormat.getBestDateTimePattern(dayLocale, "dMMMMy")
        dateGroups.associate { (day, _) ->
            day to JournalDays.label(day, now, dayLocale, todayText, yesterdayText, dayMonth, dayMonthYear)
        }
    }
    val pinnedHeader = stringResource(R.string.pinned_header)
    val pinnedKeys = remember(pinnedRows, pinnedWithoutCalls) {
        buildSet {
            pinnedRows.forEach { add("pin_${it.key}") }
            pinnedWithoutCalls.forEach { add("pin_only_${it.key}") }
        }
    }
    val dayOfKey = dayList.second
    // Подпись дня для плавающей даты по ключу строки ленты; закреплённые —
    // «Закреплённые», как в почте; подписи разделов, поиск, напоминания — нет
    val dayLabelForKey: (Any) -> String? = remember(dayOfKey, dayLabels, pinnedKeys, pinnedHeader) {
        { key ->
            val rowKey = key as? String
            when {
                rowKey == null -> null
                rowKey in pinnedKeys -> pinnedHeader
                else -> dayOfKey[rowKey]?.let { dayLabels[it] }
            }
        }
    }

    /*
     * ВОССТАНОВЛЕНИЕ ЖДЁТ ИМЕННО ТО, ЧТО РИСУЕТСЯ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ПРОШЛАЯ ПОПЫТКА НЕ ПОМОГЛА
     * ══════════════════════════════════════════════════════════════════════
     * Первый раз положение восстанавливалось по начальному значению
     * LazyListState — не сработало, потому что при возврате список ещё
     * пуст. Второй раз стало ждать появления rows — тоже мало: rows
     * это плоский список строк, а LazyColumn рисует dateGroups —
     * строки, разложенные по датам, с заголовками между ними.
     * Собирается это в фоне и приходит ещё кадром позже.
     *
     * То есть индекс применялся к списку, в котором нужного элемента
     * ещё нет, и снова обрезался до нуля.
     *
     * В контактах ровно эта правка уже сделана и работает — там ждём
     * grouped. Здесь ждём dateGroups.
     *
     * ⚠️ Признак того, что впредь ждать надо именно нарисованное:
     * промежуточные списки готовы раньше, и по ним восстанавливать
     * положение нельзя.
     */
    var scrollRestored by remember { mutableStateOf(false) }
    LaunchedEffect(dateGroups.isEmpty()) {
        if (!scrollRestored && dateGroups.isNotEmpty()) {
            scrollRestored = true
            if (vm.logScrollIndex > 0 || vm.logScrollOffset > 0) {
                runCatching {
                    listState.scrollToItem(vm.logScrollIndex, vm.logScrollOffset)
                }
            }
        }
    }


    /*
     * Ключ пересборки строк — целое число, а не строка.
     *
     * Строковый вариант собирался заново при каждой перерисовке экрана:
     * несколько подстановок и выделение памяти под результат, который
     * тут же отбрасывался как неизменившийся.
     *
     * derivedStateOf вдобавок сообщает об изменении, только когда
     * меняется результат, а не при каждом чтении зависимостей.
     */
    /*
     * ══════════════════════════════════════════════════════════════════════
     * ОШИБКА 1.0 — 1.2.2: КЛЮЧ СМОТРЕЛ НА СПИСОК ПЕРВОГО ПОКАЗА ЭКРАНА
     * ══════════════════════════════════════════════════════════════════════
     * Здесь стоял `list` — обычная переменная этой функции. derivedStateOf
     * внутри remember { } создаётся один раз и запоминает `list` таким,
     * каким он был при первом показе экрана, — и дальше считал размер
     * и первую запись ЭТОГО, давно устаревшего списка.
     *
     * Пересборка строк случалась, только если менялось что-то ещё
     * из ключа: число заметок, контактов, сведений о номерах. После
     * обычного звонка ничего из этого не менялось — строки журнала
     * оставались старыми, со старыми ключами карточек. А ключ карточки
     * включает номер последней записи вызова («абонент#id»), и после
     * звонка он другой. Нажатие открывало карточку по старому ключу,
     * карточка не находила такой группы и тут же закрывалась — со стороны
     * «ничего не происходит». Сообщено пользователем по логу 30.09.2026.
     *
     * Теперь список берётся через rememberUpdatedState — всегда текущий,
     * а в ключ входят ключи всех групп, а не только первой: слияние
     * вызовов в середине журнала тоже меняет ключ.
     */
    val currentList by rememberUpdatedState(list)
    /*
     * ТО ЖЕ — СО ВСЕМ ОСТАЛЬНЫМ (2.10.10, автор: «при открытии данные оператора
     * и другие данные не показываются до следующего открытия»).
     *
     * С 2.9.21 этот код — отдельная функция (журнал по частям), и `state`,
     * `settings`, `rules`, `reminders`, `today` стали её параметрами — обычными
     * значениями, а не State. derivedStateOf внутри remember { } запомнил их
     * такими, какими они были при первом показе экрана, — та же ошибка, что
     * разобрана выше про `list`. Ключ видел только список записей: подписи
     * оператора и региона, пришедшие после первой сборки строк, контакты,
     * заметки, правила, напоминания, настройки показа — всё это доходило до
     * строк лишь при следующем открытии (тогда ключ считается заново).
     *
     * Теперь каждый — через rememberUpdatedState, как список.
     */
    val currentState by rememberUpdatedState(state)
    val currentSettings by rememberUpdatedState(settings)
    val currentRules by rememberUpdatedState(rules)
    val currentReminders by rememberUpdatedState(reminders)
    val currentToday by rememberUpdatedState(today)
    val rowsKey by remember {
        derivedStateOf {
            var h = currentList.size
            h = 31 * h + currentList.fold(0) { acc, g -> 31 * acc + g.key.hashCode() }

            /*
             * ПОИСКОВЫЙ ЗАПРОС — ЧАСТЬ КЛЮЧА.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ СПИСОК ОСТАВАЛСЯ ОТФИЛЬТРОВАННЫМ
             * ══════════════════════════════════════════════════════════════
             * Строки собираются из `list`, а он при непустом запросе —
             * это результат поиска. Ключ считался по длине списка
             * и ключу первой записи: если после очистки запроса
             * длина совпала с длиной выдачи, а первая запись осталась
             * той же — а так и бывает, когда искали свежий номер, —
             * ключ не менялся. Пересборка не запускалась, и на экране
             * висел список из поиска при пустом поле ввода.
             *
             * Длина запроса делает ключ разным для «искали» и «не ищем»
             * в любом случае.
             */
            h = 31 * h + currentState.query.length
            /*
             * Сведения о номерах — по содержимому (2.10.10): обновление журнала
             * кладёт новую карту того же размера, и при смене подписи (контакт
             * появился в книге — номер стал знакомым) размер ключа не менял.
             */
            h = 31 * h + currentState.numberInfo.hashCode()
            /*
             * Заметки — по самому списку, а не по числу (1.8.0): поправили
             * текст заметки — число то же, ключ был прежним, и строка
             * показывала старый текст до следующего звонка. Новый список
             * заметок приходит только при их изменении.
             */
            h = 31 * h + System.identityHashCode(currentState.notes)
            h = 31 * h + currentState.contacts.size

            /*
             * Фотографии и группировка — тоже часть ключа.
             *
             * ── Почему размера контактов мало ──────────────────────────────
             * Книга читается параллельно с журналом. Когда она приходит,
             * СОСТАВ контактов не меняется — их число то же, что было
             * при прошлом чтении. Ключ оставался прежним, пересборка
             * не запускалась, и строки жили без фотографий и без общей
             * группировки по номерам одного человека.
             *
             * Появлялось это только после захода в контакты: там свой
             * пересчёт с другими ключами.
             *
             * Фотографии теперь входят в отпечаток книги ниже — вместе
             * с именами и номерами (1.8.0): прежний размер карты фотографий
             * в этом месте не обновлялся вовсе, разбор там же.
             */
            h = 31 * h + currentState.sims.size
            /*
             * Режим показа оператора — тоже часть ключа.
             *
             * Иначе переключение настройки «Оператор и регион»
             * не перестраивало бы уже собранные строки: список
             * менялся бы только после следующего звонка.
             */
            h = 31 * h + currentSettings.carrierInfo.ordinal
            // «Как показывать имя» (1.6.2): строки пересобираются с новым именем
            h = 31 * h + currentSettings.contactNameFormat.ordinal
            /*
             * Имена из книги (1.7.0): переименовали контакт — число контактов
             * то же, а строки должны пересобраться. С 1.8.0 — и фото, и номера:
             * раньше здесь стоял размер карты фотографий, но карта — обычная
             * переменная экрана, и внутри derivedStateOf она осталась такой,
             * какой была при первом показе (та же ошибка, что разобрана выше
             * про список). Сменили фото — строка его не получала.
             */
            h = 31 * h + currentState.contacts.sumOf { contact ->
                var c = contact.displayName.hashCode()
                c = 31 * c + (contact.photoUri?.hashCode() ?: 0)
                contact.numbers.forEach { c = 31 * c + it.e164.hashCode() }
                c
            }
            // Полночь (1.8.0): «Сегодня» становится «Вчера» — разбор у today
            h = 31 * h + currentToday.hashCode()

            /*
             * ПРАВИЛА БЛОКИРОВКИ — ТОЖЕ ЧАСТЬ КЛЮЧА.
             *
             * ══════════════════════════════════════════════════════════════
             * ПОЧЕМУ ПОМЕТКА ПОЯВЛЯЛАСЬ ТОЛЬКО ПОСЛЕ ПЕРЕОТКРЫТИЯ
             * ══════════════════════════════════════════════════════════════
             * Блокировка меняет правила, но не журнал: те же записи,
             * те же даты, то же число контактов. Ключ оставался прежним,
             * пересборка строк не запускалась, и подпись «заблокирован»
             * не появлялась, пока экран не пересоздадут.
             *
             * Для номера из книги это иногда срабатывало с первого раза —
             * но не потому, что работало: просто чтение контактов после
             * refresh() успевало поменять карту фотографий, и ключ менялся
             * заодно. У номера не из книги меняться было нечему, отсюда
             * и «со второго раза».
             *
             * Считаем по количеству правил и содержимому: удаление одного
             * правила и добавление другого оставляют количество прежним.
             */
            /*
             * ПРАВИЛА И НАПОМИНАНИЯ — ПО СОДЕРЖИМОМУ, А НЕ ПО КОЛИЧЕСТВУ.
             *
             * Размера мало: заменил одно правило другим — количество
             * то же, ключ прежний, строка берётся из прошлого списка
             * без пометки. С напоминанием ещё хуже: перенёс его
             * на другое время, и количество не менялось вовсе.
             *
             * Считаем по содержимому: шаблон и вид правила, номер
             * и время срабатывания.
             */
            h = 31 * h + currentRules.sumOf { it.pattern.hashCode() + it.kind.hashCode() }
            h = 31 * h + currentReminders.sumOf { it.e164.hashCode() + it.atMillis.hashCode() }
            h
        }
    }


    // Подписи и формат даты — тоже ключи: сменились — строки собираются заново
    LaunchedEffect(rowsKey, infoLabels, dateFormat) {
        vm.rebuildRows(list, infoLabels, dateFormat)
    }

    val blockedLabelText = stringResource(R.string.blocked_by_rule)
    /*
     * Мошенники важнее спама: если стоят обе метки, показывается эта.
     *
     * С заглавной: в заметке метки пишутся строчными, как фишки
     * («спам»), а в строке журнала это начало фразы — строчная буква
     * там читается как обрезанный текст.
     */
    val fraudLabelText = stringResource(R.string.tag_fraud)
        .replaceFirstChar { it.titlecase() }
    val spamLabelText = stringResource(R.string.tag_spam)
        .replaceFirstChar { it.titlecase() }

    /*
     * ПОМЕТКИ БЛОКИРОВКИ И НАПОМИНАНИЯ — ПРИ ОТРИСОВКЕ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ НЕ ЧЕРЕЗ ПЕРЕСБОРКУ СТРОК
     * ══════════════════════════════════════════════════════════════════════
     * Обе пометки лежали внутри готовой строки, а строки собираются
     * в фоне по ключу. Значит между «человек нажал заблокировать»
     * и «пометка появилась» стоит цепочка: правило записалось →
     * обновился поток правил → изменился ключ → перезапустился эффект →
     * пересборка дошла до конца → строки заменились.
     *
     * Любое звено этой цепочки, задержавшееся на секунду, выглядит
     * как «не работает». Мы уже чинили её дважды — добавляли правила
     * в ключ, считали хеш по содержимому, — и каждый раз оставалась
     * задержка в непредсказуемый момент.
     *
     * Здесь цепочки нет: наборы заблокированных и напоминаний приходят
     * из потоков напрямую, и пометка считается в момент отрисовки
     * строки. Поток эмитит — Compose перерисовывает. Пересборка строк
     * к этому больше не причастна.
     *
     * ── Цена ───────────────────────────────────────────────────────────────
     * Копия объекта строки на каждую видимую запись при изменении
     * наборов. Записей на экране десяток, копия — это десяток ссылок;
     * дешевле, чем повторная сборка всего списка.
     */
    val blockedByRule = remember(rules, reminders) {
        rules.filter { it.isBlock }
    }

    val liveRow: (CallLogRowState) -> CallLogRowState = { row ->
        // 2.9.22: правило одной SIM — только у звонков этой карты (RuleSim.covers);
        // правило со временем — по времени последнего звонка строки (RuleTime.contains)
        val minute = if (blockedByRule.any { it.time != null }) RuleTime.minuteOf(row.group.lastDate) else null
        val blocked = blockedByRule.any { rule ->
            rule.appliesTo(row.simSlotIndex, minute) &&
                (if (rule.isMask) RulePattern.matches(rule.pattern, row.e164) else rule.pattern == row.e164)
        }

        val hasReminder = reminders.any { it.e164 == row.e164 }

        /*
         * ══════════════════════════════════════════════════════════════════
         * МЕТКА «СПАМ» ВИДНА В ЖУРНАЛЕ, НО НЕ ВЫДАЁТ СЕБЯ ЗА БЛОКИРОВКУ
         * ══════════════════════════════════════════════════════════════════
         * Метку ставят, чтобы в следующий раз узнать номер ещё до ответа.
         * Раньше она жила только в карточке: в журнале номер с меткой
         * «спам» ничем не отличался от соседей, и узнать его можно было,
         * только открыв.
         *
         * ⚠️ Метка — не блокировка, и показывать её надо иначе. Номер
         * с меткой звонит как обычно; если нарисовать у него значок
         * блокировки, человек решит, что звонки отрезаны, и пропустит
         * настоящий. Поэтому своя строка со значком предупреждения,
         * а не общая с пометкой «Заблокирован».
         *
         * Когда номер и помечен, и заблокирован, показывается только
         * блокировка: она сильнее и уже сообщает главное.
         */
        // Отметка из своего хранилища, а не из заметки: с 1.1.1 это
        // разные вещи — разбор в SpamMarkEntity
        val mark = state.spamMarks[row.e164]?.type
        val dangerTag = mark != null

        /*
         * ПЕРЕКЛЮЧАТЕЛЬ «БЛОКИРОВАТЬ ПОМЕЧЕННЫЕ» РЕШАЕТ, ЧТО ПОКАЗАТЬ.
         *
         * Включён — номер с меткой действительно блокируется: SpamPolicy
         * отклоняет его до звонка (правило 5, USER_TAG). Значит в журнале
         * он должен выглядеть заблокированным, а не «помеченным»:
         * иначе человек видит предупреждение и думает, что звонки
         * проходят.
         *
         * Выключен — звонки проходят, и строка предупреждает меткой.
         * Это тот же расчёт, что в SpamPolicy, и держать его надо
         * в согласии с ним: разойдутся — журнал начнёт врать о том,
         * что происходит со звонками.
         */
        val blockedByTag = dangerTag && settings[SwitchSetting.BLOCK_TAGGED_SPAM]
        val isBlocked = blocked || blockedByTag

        val warning = when {
            isBlocked || row.blockedLabel != null -> null
            mark == SpamMarkType.FRAUD -> fraudLabelText
            mark == SpamMarkType.SPAM -> spamLabelText
            else -> null
        }

        if (isBlocked == (row.blockedLabel != null) &&
            hasReminder == row.hasReminder &&
            warning == row.warningTag
        ) {
            row
        } else {
            row.copy(
                // Подпись из журнала заблокированных важнее: там указана
                // причина. Правило даёт общую пометку, когда причины нет
                blockedLabel = row.blockedLabel ?: blockedLabelText.takeIf { isBlocked },
                hasReminder = hasReminder,
                warningTag = warning
            )
        }
    }

    return JournalRows(
        rows = rows,
        startHint = startHint,
        endHint = endHint,
        contactRows = contactRows,
        pinnedRows = pinnedRows,
        pinnedWithoutCalls = pinnedWithoutCalls,
        dateGroups = dateGroups,
        dayLocale = dayLocale,
        dayLabels = dayLabels,
        dayLabelForKey = dayLabelForKey,
        liveRow = liveRow
    )
}
