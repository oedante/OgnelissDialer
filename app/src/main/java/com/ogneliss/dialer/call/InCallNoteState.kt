package com.ogneliss.dialer.call

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.ogneliss.dialer.data.NotesRepository
import com.ogneliss.dialer.data.SpamMarkType
import com.ogneliss.dialer.data.SpamMarksRepository
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.util.PhoneFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * ЗАМЕТКА ВО ВРЕМЯ РАЗГОВОРА.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ ПИСАТЬ ИМЕННО ВО ВРЕМЯ ЗВОНКА
 * ══════════════════════════════════════════════════════════════════════════
 * Договорённости забываются за минуты. «Привезут во вторник после
 * четырёх», «счёт на оплату пришлёт Марина», «перезвонить после 15:00» —
 * всё это произносится один раз, и записать это нужно тогда же.
 *
 * Экран после звонка помогает, но не всегда: разговор может длиться
 * двадцать минут, и к концу начало уже забылось. Плюс после звонка
 * человек часто сразу переключается на другое дело.
 *
 * ── Почему сохранение автоматическое ───────────────────────────────────────
 * Кнопки «Сохранить» здесь нет намеренно. Во время разговора внимание
 * занято, и требовать подтверждения — верный способ потерять текст:
 * человек допишет мысль, положит трубку, и заметка исчезнет вместе
 * с экраном вызова.
 *
 * Текст сохраняется сам через паузу после последнего нажатия и ещё раз
 * при завершении вызова.
 *
 * ── Почему с задержкой, а не на каждый символ ──────────────────────────────
 * Запись в базу на каждую букву — это обращение к диску десятки раз
 * в секунду во время разговора, когда система и так занята обработкой
 * звука. Полторы секунды тишины после ввода — достаточный признак того,
 * что мысль закончена.
 * ══════════════════════════════════════════════════════════════════════════
 */
class InCallNoteState(
    private val notes: NotesRepository,
    /*
     * Отметки «спам» и «мошенники» — отдельное хранилище с 1.1.1.
     * Фишки на экране вызова пишут туда, а не в заметку: разбор
     * в SpamMarkEntity.
     */
    private val marks: SpamMarksRepository,
    private val scope: CoroutineScope
) {

    private companion object {
        const val TAG = "InCallNote"

        /**
         * Пауза перед сохранением. Полторы секунды: меньше — начнём
         * писать в базу посреди слова, больше — рискуем не успеть
         * до завершения вызова.
         */
        const val SAVE_DELAY_MS = 1500L

        /**
         * Чтение и запись заметок — по очереди, один замок на все экземпляры (2.12.4):
         * линии переключили A → B → A, и новое чтение A ждёт, пока допишется прежний ввод A.
         */
        val io = Mutex()
    }

    /*
     * ЗАПИСЬ — ТОЛЬКО ПОСЛЕ ВВОДА (2.12.4).
     *
     * Было: выход с экрана вызова сохранял поле всегда. Поле ещё пустое (заметка не
     * дочитана, чтение не удалось) или заметка — из одних меток и подписи: «пустой текст»
     * удалял всю запись, хотя человек ничего не вводил. А у обычной заметки каждый звонок
     * сдвигал updatedAt и с ним срок автоочистки. Стало: [edited] — человек менял текст;
     * без этого ни записи, ни удаления нет.
     */
    private var edited = false

    /** Текст из базы дочитан. До этого писать нельзя: неизвестно, что затрём. */
    private var loaded = false

    /** Отметку уже нажали: запоздавшее чтение её не меняет. */
    private var tagTouched = false

    /** Поля выше и [text] меняют и главный поток (ввод), и корутины [scope]. */
    private val lock = Any()

    private var saveJob: Job? = null
    private var currentNumber: String? = null

    /**
     * ТЕКСТ ЗАМЕТКИ КАК СОСТОЯНИЕ COMPOSE.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ mutableStateOf, А НЕ ОБЫЧНОЕ ПОЛЕ
     * ══════════════════════════════════════════════════════════════════════
     * Было обычное поле класса. Присваивание в него ничего не сообщает
     * Compose: экран не знает, что значение изменилось, и продолжает
     * рисовать прежнее.
     *
     * Со стороны это выглядело так, будто поле ввода не работает вовсе:
     * человек нажимает клавиши, символы уходят в onTextChange, значение
     * в объекте меняется — а на экране пусто. Ввести текст было нельзя.
     *
     * mutableStateOf делает поле наблюдаемым: любое присваивание
     * перерисовывает то, что его читает.
     *
     * ── Про загрузку существующей заметки ──────────────────────────────────
     * Она приходит из базы асинхронно, уже после первой отрисовки.
     * С обычным полем текст не появился бы и там — ещё одна причина,
     * по которой поле должно быть состоянием.
     */
    var text: String by mutableStateOf("")
        private set

    /**
     * ВЫБРАННЫЕ МЕТКИ.
     *
     * Состояние Compose по той же причине, что и текст: обычное поле
     * не сообщает об изменении, и нажатая метка не отмечалась бы
     * на экране.
     *
     * Метки сохраняются сразу, а не по кнопке: их ставят одним
     * нажатием во время разговора, и ждать сохранения текста незачем —
     * текста может не быть вовсе.
     */
    var tags: Set<String> by mutableStateOf(emptySet())
        private set

    /**
     * Переключение метки.
     *
     * Сохраняется немедленно: человек услышал предложение кредита,
     * отметил «спам» и положил трубку — экран закроется раньше, чем
     * сработает отложенное сохранение текста.
     */
    fun toggleTag(key: String) {
        // Номер берётся из currentNumber: отдельного поля e164
        // в классе нет, оно вычисляется при каждом обращении
        val number = currentNumber ?: return

        /*
         * Отметка одна: повторное нажатие на выбранную снимает её,
         * нажатие на другую — заменяет. Номер не может быть
         * одновременно спамом и мошенниками.
         */
        val type = SpamMarkType.fromKey(key) ?: return
        val selected = key in tags
        tagTouched = true
        tags = if (selected) emptySet() else setOf(key)

        scope.launch {
            runCatching {
                val e164 = PhoneFormatter.toE164(number)
                if (selected) marks.unmark(e164) else marks.mark(e164, type)
            }.onFailure { Logger.w(TAG, "Не удалось сохранить отметку", it) }
        }
    }

    /**
     * Загрузка существующей заметки.
     *
     * Если про этот номер уже что-то записано, показываем текст:
     * человек дополняет запись, а не начинает с чистого листа
     * и не затирает прежнюю.
     */
    fun load(number: String) {
        currentNumber = number
        scope.launch {
            val e164 = PhoneFormatter.toE164(number)
            runCatching { io.withLock { readStored(e164) } }
                .onFailure { Logger.w(TAG, "Не удалось прочитать заметку", it) }
            // Отметка — из своего хранилища: человек мог поставить
            // её раньше, и фишка должна быть видна выбранной
            runCatching {
                val mark = marks.get(e164)?.type?.key
                synchronized(lock) { if (!tagTouched) tags = setOfNotNull(mark) }
            }.onFailure { Logger.w(TAG, "Не удалось прочитать отметку", it) }
        }
    }

    /**
     * Дочитать заметку один раз; вызывается под [io].
     *
     * Ввод мог начаться раньше, чем база ответила: набранное остаётся, прежняя запись —
     * строкой ниже. Ниже, а не выше: курсор стоит в набранном и не прыгает.
     */
    private suspend fun readStored(e164: String) {
        if (synchronized(lock) { loaded }) return
        val stored = notes.get(e164)?.note.orEmpty()
        synchronized(lock) {
            text = when {
                !edited || text.isBlank() -> stored
                stored.isBlank() -> text
                else -> text.trimEnd() + "\n" + stored
            }
            loaded = true
        }
    }

    /**
     * Ввод текста.
     *
     * Сохранение откладывается: предыдущая отложенная задача отменяется,
     * и отсчёт начинается заново. Так запись в базу происходит один раз
     * после окончания ввода, а не на каждую букву.
     */
    fun onTextChange(value: String) {
        synchronized(lock) {
            text = value
            edited = true
        }

        saveJob?.cancel()
        saveJob = scope.launch {
            delay(SAVE_DELAY_MS)
            save()
        }
    }

    /**
     * Немедленное сохранение.
     *
     * Вызывается при завершении вызова: экран вот-вот исчезнет,
     * и ждать паузу больше нельзя. Человек ничего не менял — ничего и не делает.
     */
    fun saveNow() {
        saveJob?.cancel()
        if (!synchronized(lock) { edited }) return
        scope.launch { save() }
    }

    private suspend fun save() {
        val number = currentNumber ?: return
        val e164 = PhoneFormatter.toE164(number)

        runCatching {
            io.withLock {
                // Чтение не удалось и сейчас — исключение: прежняя запись остаётся как была
                readStored(e164)
                val typed = synchronized(lock) { text.takeIf { edited } } ?: return
                // Метки и подпись заметки остаются прежними, даже когда текст стёрт
                notes.updateText(e164, typed)
                synchronized(lock) { if (text == typed) edited = false }
            }
            Logger.d(TAG, "Заметка сохранена для ${Logger.mask(e164)}")
        }.onFailure { Logger.w(TAG, "Не удалось сохранить заметку", it) }
    }
}
