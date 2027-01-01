package com.ogneliss.dialer.call

/*
 * КТО НА ЛИНИИ — СОСТОЯНИЕ ЭКРАНА ВЫЗОВА (2.9.19, техдолг, этап 5): номер и имя,
 * портрет, оператор, метки, заметка. Вынесено из InCallScreen — там остался
 * вид экрана.
 */

import com.ogneliss.dialer.concurrency.suspendRunCatching
import android.os.Build
import android.telecom.Call
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.ogneliss.dialer.R
import com.ogneliss.dialer.settings.CarrierInfoMode
import com.ogneliss.dialer.data.NoteDisplay
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Кто на линии — для экрана вызова (2.9.19, техдолг, этап 5: вынесено из InCallScreen).
 * Снимок значений на эту перерисовку: читаются они внутри rememberInCallCaller, и при
 * их смене перерисовывается InCallScreen — как и до выноса.
 */
internal class InCallCaller(
    val number: String,
    val name: String?,
    val photoUri: String?,
    val numberLine: String?,
    val carrierLine: String?,
    val callerDisplay: NoteDisplay.Result,
    val isDangerTagged: Boolean,
    val operatorLine: String?,
    val noteState: InCallNoteState
)

/** Заголовок и то, для чего он посчитан (2.12.4). */
internal data class CallerTitle(val number: String, val withNote: Boolean, val display: NoteDisplay.Result) {
    /** Годится ли сейчас: та же линия, и на запертом телефоне — без заметки. */
    fun fits(number: String, locked: Boolean): Boolean = this.number == number && !(locked && withNote)
}

/**
 * Номер, имя, портрет, подписи, метки и заметка текущей линии. Код — прежний, из
 * InCallScreen: живые значения читаются из call по revision, в состояние попадают
 * только непустые (разбор ниже).
 */
@Composable
internal fun rememberInCallCaller(
    call: Call?,
    /** Счётчик событий телефонии: Call изменяемый, Compose его изменений не видит. */
    revision: Int,
    numberingPlan: com.ogneliss.dialer.data.NumberingPlan,
    /** Настройка «Оператор и регион»: та же, что в журнале. */
    carrierInfo: CarrierInfoMode,
    contactsRepo: com.ogneliss.dialer.data.ContactsRepository,
    notesRepo: com.ogneliss.dialer.data.NotesRepository,
    spamMarksRepo: com.ogneliss.dialer.data.SpamMarksRepository,
    /** Область приложения: заметка сохраняется и после закрытия экрана. */
    appScope: kotlinx.coroutines.CoroutineScope,
    /** У сохранённого контакта — тип номера вместо номера. */
    hideContactNumber: Boolean,
    /** «Фамилия Имя» (1.6.2). */
    familyFirst: Boolean,
    /** Телефон заперт: заметку не показываем (2.12.4, CallPrivacy). */
    locked: Boolean
): InCallCaller {
    /*
     * ЛИЧНОСТЬ СОБЕСЕДНИКА «ЗАЛИПАЕТ».
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ФОТО ПРОПАДАЛО ПРИ ЗАВЕРШЕНИИ
     * ══════════════════════════════════════════════════════════════════════
     * Номер, имя и фотография брались напрямую из call. Как только
     * разговор заканчивается, система убирает объект вызова, call
     * становится null — и всё разом обнулялось: имя, номер, портрет.
     *
     * На экране это выглядело так: «Вызов завершён», а вместо человека
     * серый силуэт без имени и номера. Хотя экран ещё секунду виден
     * и должен показывать, с кем говорили.
     *
     * ── Та же причина у мигания при ответе ─────────────────────────────────
     * При нажатии «Ответить» система пересобирает список вызовов,
     * и call на короткое время приходит пустым. Экран успевал
     * перерисоваться пустым и обратно — это и читалось как вспышка.
     *
     * ── Как теперь ─────────────────────────────────────────────────────────
     * Живые значения читаются из call, но в состояние попадают только
     * непустые. Стало известно имя — запомнили; пропал вызов — держим
     * последнее известное. Обратно в «неизвестно» экран уже не падает.
     *
     * Фотографию отдельно чинить не нужно: produceState ниже перезапускается
     * по ключу number, а number больше не обнуляется — значит, и портрет
     * остаётся на месте.
     */
    /*
     * ЗАЛИПАНИЕ — В ПРЕДЕЛАХ ОДНОЙ ЛИНИИ (2.4.3, обзор логики звонков).
     *
     * Было: имя и номер держались между ЛЮБЫМИ вызовами. Переключили линию
     * («Переключить», ответ на второй входящий, «поговорить отдельно»)
     * на незнакомый номер — номер на экране новый, а имя прежнего
     * собеседника: «Мама» над чужим номером. Собрали конференцию — у неё
     * нет ни номера, ни имени, и экран так и показывал последнего
     * собеседника. Стало: состояние привязано к линии ([identityCall] —
     * текущий вызов, а в миг, когда его нет, — последний); новая линия —
     * новое имя, номер и портрет. Конференция — «Конференция», без номера
     * (участники — в панели ниже).
     */
    val lastCall = remember { arrayOfNulls<Call>(1) }
    if (call != null) lastCall[0] = call
    val identityCall = lastCall[0]
    val conference = remember(revision, identityCall) { identityCall?.let { CallManager.isConference(it) } == true }
    // Заголовок — просто «Конференция»: число и имена участников — в панели ниже
    val conferenceTitle = if (conference) stringResource(R.string.incall_conference) else null
    val liveNumber = remember(revision, call, conference) {
        if (conference) "" else call?.details?.handle?.schemeSpecificPart.orEmpty()
    }
    val liveName = remember(revision, call, conferenceTitle) {
        conferenceTitle ?: CallDetailsCompat.contactDisplayName(call?.details)
    }

    var number by remember(identityCall) { mutableStateOf(liveNumber) }
    var name by remember(identityCall) { mutableStateOf(liveName) }

    /*
     * ИМЯ ОТ ОПЕРАТОРА (1.8.0, «маркировка звонков»): название организации,
     * которое сеть передала вместе с номером. «Залипает» так же, как имя:
     * пропал вызов — держим последнее. Разбор — CallDetailsCompat.networkName.
     */
    val liveNetworkName = remember(revision, call) { CallDetailsCompat.networkName(call?.details) }
    var networkName by remember(identityCall) { mutableStateOf(liveNetworkName) }
    LaunchedEffect(liveNetworkName) {
        if (!liveNetworkName.isNullOrBlank()) networkName = liveNetworkName
    }

    /*
     * ДО ANDROID 11 ИМЯ КОНТАКТА ИЩЕМ САМИ (1.8.0).
     *
     * Система отдаёт имя контакта в вызове только с Android 11
     * (CallDetailsCompat.contactDisplayName). На Android 8–10 экран вызова
     * показывал контакт номером — запасной путь, обещанный в CallDetailsCompat,
     * так и не был сделан. Поиск по номеру идёт по индексу и занимает
     * миллисекунды; пока он идёт, на экране номер.
     */
    LaunchedEffect(liveNumber) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && liveNumber.isNotBlank() && name.isNullOrBlank()) {
            val found = suspendRunCatching { contactsRepo.lookupByNumber(liveNumber) }
                .getOrNull()?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
            name = if (familyFirst) {
                suspendRunCatching { contactsRepo.familyFirstName(liveNumber, found) }.getOrNull() ?: found
            } else found
        }
    }

    /*
     * Ключи здесь — строки, а не объекты.
     *
     * LaunchedEffect сравнивает ключи по equals, поэтому пересозданная
     * строка с тем же содержимым перезапуска не вызывает. Раньше
     * ключом служил объект details, и он менялся при каждом обновлении
     * от системы — чтение фотографии запускалось заново по нескольку
     * раз в секунду, и портрет мигал.
     */
    LaunchedEffect(liveNumber) {
        if (liveNumber.isNotBlank()) number = liveNumber
    }
    LaunchedEffect(liveName, familyFirst) {
        if (!liveName.isNullOrBlank()) {
            name = liveName
            /*
             * «Фамилия Имя» (1.6.2): система даёт имя только в основной
             * форме. Переставляем, если это имя того же контакта, —
             * разбор у ContactsRepository.familyFirstName. Сначала
             * показываем как есть: запрос короткий, но входящий ждать
             * его не должен.
             */
            if (familyFirst) {
                suspendRunCatching {
                    contactsRepo.familyFirstName(liveNumber.ifBlank { number }, liveName)
                }.getOrNull()?.let { name = it }
            }
        }
    }

    /*
     * Фотография звонящего.
     *
     * Details её не содержит — система отдаёт только имя. Запрашиваем
     * сами точечным запросом по номеру; он идёт по индексу и занимает
     * миллисекунды, что допустимо даже на экране входящего вызова.
     *
     * produceState: пока запрос идёт, показывается обобщённая иконка,
     * и экран не ждёт результата.
     */
    /*
     * key(number) — здесь и ниже (2.12.4, ревью 06): produceState при смене ключа держит прежнее
     * значение, пока не готово новое, и над номером Анны секунду стояли фото Бориса, его
     * оператор или красный цвет «мошенника». Новый номер — с чистого листа.
     */
    val contactPhotoUri by key(number) {
        produceState<String?>(initialValue = null, number) {
            value = suspendRunCatching { contactsRepo.photoUriForNumber(number) }.getOrNull()
        }
    }
    /*
     * Фото нет — своя картинка (2.8.0, AvatarPictures), если её показывать на
     * экране вызова: контакт без фото или неизвестный номер. Дальше — как фото:
     * круг, квадрат, по ширине или во весь экран — по настройке.
     */
    val avatarPictures = com.ogneliss.dialer.ui.components.LocalAvatarPictures.current
    val photoUri = contactPhotoUri?.takeIf { it.isNotBlank() }
        ?: avatarPictures.forCallScreen(known = !name.isNullOrBlank())
    // Тип номера — только если он понадобится: настройка включена
    // и звонит сохранённый контакт
    val numberType by key(number) {
        produceState<String?>(null, number, hideContactNumber, name) {
            value = if (hideContactNumber && !name.isNullOrBlank()) {
                suspendRunCatching { contactsRepo.numberTypeLabel(number) }.getOrNull()
            } else null
        }
    }
    /*
     * ══════════════════════════════════════════════════════════════════════
     * ЧТО ПОКАЗАТЬ ПОД ИМЕНЕМ
     * ══════════════════════════════════════════════════════════════════════
     * Отзыв в Google Play просил дважды: «показывать у сохранённых
     * контактов только имя». Против было одно возражение: у контакта
     * бывает несколько номеров, в том числе зарубежный, и номер
     * показывает, какой именно звонит.
     *
     * Поэтому при включённой настройке вместо номера — его тип из книги:
     * «Мобильный», «Рабочий», своя подпись. Какой номер звонит — видно,
     * цифр нет. Если тип не прочитался — номер, как обычно: лучше лишние
     * цифры, чем гадать. У незнакомых номеров номер показывается всегда.
     */
    val numberLine = if (hideContactNumber && !name.isNullOrBlank() && numberType != null) {
        numberType
    } else null

    /*
     * ЗАМЕТКА О ЗВОНЯЩЕМ.
     *
     * Самый нужный момент для заметки — именно этот: человек решает,
     * брать трубку или нет, и «мошенники» или «доставка мебели» отвечают
     * на вопрос лучше любого номера.
     *
     * Предел длины здесь больше, чем в списке: экран пустой, места хватает.
     */
    /*
     * rememberCoroutineScope здесь больше нет.
     *
     * Он остался от прежней версии сохранения заметки и после перехода
     * на appScope (см. ниже) не использовался ни разу — переменная жила
     * только в предупреждениях компилятора. Область композиции для
     * заметки и не годится: она умирает вместе с экраном вызова,
     * то есть ровно в момент, когда заметку надо дописать.
     */

    /*
     * ЗАМЕТКА ЖИВЁТ ДОЛЬШЕ ЭКРАНА.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ НЕ rememberCoroutineScope
     * ══════════════════════════════════════════════════════════════════════
     * Она умирает вместе с композицией. Экран вызова закрывается ровно
     * в тот момент, когда разговор окончен, — и сохранение заметки,
     * запущенное за миг до этого, обрывается на полпути.
     *
     * В логе это выглядело так:
     *   W [InCallNote] Не удалось прочитать заметку
     *   Q.T: The coroutine scope left the composition
     *
     * Текст при этом терялся молча: человек написал, разговор
     * закончился, заметки нет.
     *
     * Область приложения переживает закрытие экрана: запись доходит
     * до базы, даже если экран уже пропал.
     */
    val noteState = remember(number) { InCallNoteState(notesRepo, spamMarksRepo, appScope) }

    /*
     * Панель заметки не закрывается сама.
     *
     * AnimatedVisibility скрывает содержимое, но состояние остаётся:
     * текст не теряется, если человек свернул панель посмотреть
     * на экран вызова и открыл снова.
     */
    LaunchedEffect(number) { noteState.load(number) }

    // Завершение вызова: экран вот-вот исчезнет, ждать паузу нельзя
    DisposableEffect(number) { onDispose { noteState.saveNow() } }

    /*
     * ИМЯ, ЗАМЕТКА И НОМЕР ПО ОБЩИМ ПРАВИЛАМ.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ЧЕРЕЗ NoteDisplay
     * ══════════════════════════════════════════════════════════════════════
     * Те же правила действуют в журнале вызовов и в карточке абонента:
     *
     * • номер в контактах — имя сверху, заметка курсивом под ним;
     * • номера нет — заметка ВМЕСТО имени: она единственное, что
     *   человек знает об этом номере;
     * • нет ни того, ни другого — только номер.
     *
     * Своя реализация здесь означала бы, что при следующей правке
     * экраны разойдутся: в журнале «Сантехник Иван», а на входящем
     * просто номер. Человек не поймёт, почему приложение узнаёт
     * звонящего в одном месте и не узнаёт в другом.
     *
     * Отдельно важно на экране входящего: решение брать трубку
     * принимается за секунды, и заметка «мошенник» или «врач» —
     * ровно то, ради чего она записывалась.
     */
    /*
     * Ключ — только номер.
     *
     * Имя выводится из тех же данных и меняется вместе с ним; держать
     * его вторым ключом значит перезапускать чтение заметки всякий раз,
     * когда строка имени пересоздалась — а это происходило постоянно.
     */
    /*
     * ОПЕРАТОР И РЕГИОН ЗВОНЯЩЕГО.
     *
     * Читается в фоне: первое обращение к реестру после установки
     * распаковывает файл на четыре мегабайта, и на главном потоке
     * это дало бы заметную задержку ровно в момент звонка.
     *
     * Ключ — номер: пока идёт разговор, он не меняется, и повторных
     * обращений не будет.
     */
    val carrierLine by key(number) { produceState<String?>(null, number, carrierInfo, name) {
        value = withContext(Dispatchers.IO) {
            val known = !name.isNullOrBlank()
            val show = when (carrierInfo) {
                CarrierInfoMode.HIDDEN -> false
                CarrierInfoMode.ALL -> true
                CarrierInfoMode.UNKNOWN_ONLY -> !known
            }
            if (!show || number.isBlank()) return@withContext null

            numberingPlan.lookup(PhoneFormatter.toE164(number))?.let { entry ->
                listOf(
                    com.ogneliss.dialer.data.NumberingPlan.shortOperatorName(entry.operator),
                    entry.region
                ).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }
    } }

    // Метки из заметки — с заглавной: на экране вызова это заголовок
    val fraudLabel = stringResource(R.string.tag_fraud)
        .replaceFirstChar { it.titlecase() }
    val spamLabel = stringResource(R.string.tag_spam)
        .replaceFirstChar { it.titlecase() }

    val computed by produceState(
        initialValue = CallerTitle(
            number = number,
            withNote = false,
            display = NoteDisplay.Result(PhoneFormatter.format(number), null, false)
        ),
        // Одним ключом: четыре ключа — это уже vararg, нестабильный массив (compose_stability_check)
        number to locked,
        /*
         * name — тоже ключ.
         *
         * Имя теперь попадает в состояние через LaunchedEffect, то есть
         * на кадр позже номера. Без этого ключа заголовок считался бы
         * один раз, когда имени ещё нет, и на экране навсегда остался бы
         * номер вместо «Любимая».
         *
         * Ключ — строка, сравнение по содержимому: пока имя не изменилось,
         * перезапуска нет.
         */
        name,
        // Имя от оператора (1.8.0) — тоже: приходит вместе с вызовом или чуть позже
        networkName
    ) {
        val display = runCatching {
            // Заперт — заметку и не читаем: на экране ей взяться неоткуда
            val stored = if (locked) null else notesRepo.get(PhoneFormatter.toE164(number))
            // Отметка — из своего хранилища, а не из заметки
            val tags = listOfNotNull(
                spamMarksRepo.get(PhoneFormatter.toE164(number))?.type?.key
            )

            /*
             * ══════════════════════════════════════════════════════════════
             * МЕТКА «СПАМ» ИЛИ «МОШЕННИКИ» — ВМЕСТО ИМЕНИ
             * ══════════════════════════════════════════════════════════════
             * Экран вызова — единственное место, где метка нужна по-настоящему:
             * на решение «брать или нет» у человека три секунды, и номер
             * ему ничего не скажет. «Мошенники» крупно и красным — скажет.
             *
             * Сюда вызов попадает, только когда переключатель «Блокировать
             * помеченные» выключен: при включённом SpamPolicy отклоняет
             * помеченный номер ещё до звонка. То есть этот экран — ровно
             * тот случай, когда человек решил сам.
             *
             * ⚠️ Имя из книги метку не вытесняет, а стоит над ней: если
             * номер записан в контактах и при этом помечен, человек сам
             * его записал — и имя важнее. Но и метку показать надо,
             * поэтому она идёт подписью.
             */
            val warning = when {
                "fraud" in tags -> fraudLabel
                "spam" in tags -> spamLabel
                else -> null
            }

            when {
                warning != null && name.isNullOrBlank() -> NoteDisplay.Result(
                    title = warning,
                    subtitle = stored?.note?.takeIf { it.isNotBlank() },
                    titleFromNote = true
                )

                warning != null -> NoteDisplay.Result(
                    title = name.orEmpty(),
                    subtitle = warning,
                    titleFromNote = false
                )

                // Имя от оператора — вместо имени, если нет ни контакта, ни заметки:
                // заметка человека важнее сведений сети (1.8.0)
                else -> NoteDisplay.forCallScreen(
                    displayName = name ?: networkName?.takeIf { stored?.note.isNullOrBlank() },
                    note = stored?.note,
                    formattedNumber = PhoneFormatter.format(number)
                )
            }
        }.getOrElse {
            NoteDisplay.Result(PhoneFormatter.format(number), null, false)
        }
        value = CallerTitle(number, withNote = !locked, display = display)
    }
    /*
     * Телефон заперли или линия сменилась, а новый заголовок ещё не готов (2.12.4):
     * produceState держит прежнее значение до конца пересчёта, и заметка — или чужая
     * заметка — мелькнула бы. До готовности — только имя или номер.
     */
    val callerDisplay = computed.display.takeIf { computed.fits(number, locked) }
        ?: NoteDisplay.forCallScreen(name ?: networkName, note = null, formattedNumber = PhoneFormatter.format(number))

    /*
     * Есть ли у номера опасная метка — для цвета заголовка.
     *
     * Считается отдельно от callerDisplay, потому что тот отвечает
     * на вопрос «что написать», а этот — «каким цветом». Смешать их
     * значило бы добавить в общий NoteDisplay поле, нужное только здесь.
     */
    val isDangerTagged by key(number) {
        produceState(false, number) {
            value = runCatching {
                spamMarksRepo.get(PhoneFormatter.toE164(number)) != null
            }.getOrDefault(false)
        }
    }

    /*
     * Чьё имя в заголовке — подписью (1.8.0). Имя от оператора — не контакт
     * и не заметка: «по данным оператора». Заголовок — заметка или метка, —
     * имя сети уходит в подпись целиком: «Банк — по данным оператора».
     * Подменить имя мошенник может так же, как номер, — поэтому оно
     * не красится и не выдаётся за проверенное.
     */
    val operatorLine = when {
        !name.isNullOrBlank() || networkName.isNullOrBlank() -> null
        callerDisplay.titleFromNote -> stringResource(R.string.cnap_source_named, networkName.orEmpty())
        else -> stringResource(R.string.cnap_source)
    }

    /*
     * СКРЫТЫЙ НОМЕР — ПОДПИСЬЮ, А НЕ ПУСТОТОЙ (2.9.29, этап 7, обзор окон А5).
     * Номера нет, имени нет — заголовок был пустым, видна только плашка «Входящий вызов»
     * (снимок incall_hidden_number). Теперь — та же подпись, что в журнале и карточке:
     * «Номер скрыт», «Номер не определён» или «Таксофон» по способу показа номера.
     */
    val context = androidx.compose.ui.platform.LocalContext.current
    val presentationCode = call?.details?.handlePresentation
    val shownDisplay = if (number.isBlank() && name.isNullOrBlank() && callerDisplay.title.isBlank()) {
        callerDisplay.copy(
            title = com.ogneliss.dialer.ui.components.hiddenNumberLabel(
                context, com.ogneliss.dialer.data.NumberPresentation.of(presentationCode, number)
            )
        )
    } else callerDisplay

    return InCallCaller(
        number = number,
        name = name,
        photoUri = photoUri,
        numberLine = numberLine,
        carrierLine = carrierLine,
        callerDisplay = shownDisplay,
        isDangerTagged = isDangerTagged,
        operatorLine = operatorLine,
        noteState = noteState
    )
}
