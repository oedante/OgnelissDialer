package com.ogneliss.dialer.ui.vm

import android.app.Application
import com.ogneliss.dialer.R
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.log.Logger
import com.ogneliss.dialer.ui.DialerViewModel
import androidx.compose.runtime.Stable
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.ui.DialerViewModel.ContactEditRequest

/**
 * КОНТАКТЫ: ДЕЙСТВИЯ И СВОЙ РЕДАКТОР (вынесено из DialerViewModel в 2.9.17,
 * техдолг, этап 4). Что именно делать с книгой — ContactActionsController;
 * здесь — перечитать журнал после и снять закрепление удалённого.
 * Сохранение в редакторе (contactSaved) — в DialerViewModel: перечитывает книгу.
 */
interface ContactsActions {
    fun deleteContacts(contactIds: Collection<Long>): Job
    fun copyNumber(number: String)
    fun copyEmail(address: String)
    fun toggleStar(contact: Contact): Job
    suspend fun isSilentContact(contactId: Long): Boolean
    fun setSilentContact(contactId: Long, silent: Boolean): Job
    fun setCustomRingtone(contactId: Long, uri: android.net.Uri?): Job
    fun deleteContact(contactId: Long): Job
    suspend fun photoForNumber(number: String): String?
    val contactEditRequests: SharedFlow<DialerViewModel.ContactEditRequest>
    fun createContact(number: String, name: String? = null, numbers: List<String> = emptyList())
    fun addNumberToExistingContact(number: String)
    fun editContact(contactId: Long, numbers: List<String> = emptyList())
    fun pinContactShortcut(name: String, number: String, e164: String): Boolean

    /**
     * Адресные книги контактов [contacts] со счётом (2.9.36, фильтр «Адресные книги»):
     * подписи — из последнего чтения книги (ContactsRepository.bookLabels).
     */
    fun contactBooks(contacts: List<Contact>): List<ContactBook>

    /** Показать ([shown]) или скрыть книгу [key] в контактах (2.9.36). */
    fun setContactBookShown(key: String, shown: Boolean): Job

    /** Отбор контактов (2.11.10): хранится до смены — разбор у Prefs.contactFilter. */
    fun setContactFilter(filter: ContactFilter): Job

    /**
     * Сделать номер [number] контакта основным или снять отметку (2.11.7,
     * разбор у PrimaryNumber). Не вышло — только журнал: см. setPrimaryNumber
     * у ContactEditRepository.
     */
    fun setPrimaryNumber(contactId: Long, number: String, primary: Boolean): Job
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class ContactsPart @Inject constructor(
    private val app: Application,
    private val contactActions: ContactActionsController,
    private val contactsRepo: ContactsRepository,
    private val pinned: PinnedController,
    /** Закрепления — снять у удалённого контакта. */
    private val pinnedPart: PinnedPart,
    /** Скрытые адресные книги (2.9.36). */
    private val prefs: com.ogneliss.dialer.settings.Prefs,
    /** Основной номер (2.11.7). */
    private val contactEdit: ContactEditRepository,
    ctx: VmContext
) : VmPart(ctx), ContactsActions {
    override fun setPrimaryNumber(contactId: Long, number: String, primary: Boolean) = viewModelScope.launch {
        if (!contactEdit.setPrimaryNumber(contactId, number, primary)) return@launch
        /*
         * Книга — сразу, мимо отметки ContactsStamp: флаг «По умолчанию» не
         * обязательно двигает время правки контакта, и обычное обновление могло
         * решить, что книга не менялась, — галочка появилась бы только после
         * следующей правки. Пустой ответ не записывается (как reloadContacts).
         */
        suspendRunCatching { contactsRepo.loadAll() }
            .onFailure { Logger.w(TAG, "Книга после отметки основного номера не прочитана", it) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?.let { loaded -> _state.update { it.copy(contacts = loaded) } }
    }

    override fun contactBooks(contacts: List<Contact>): List<ContactBook> =
        ContactBooks.list(contacts, contactsRepo.bookLabels)

    override fun setContactBookShown(key: String, shown: Boolean) = viewModelScope.launch {
        val hidden = prefs.hiddenContactBooks.first()
        prefs.setHiddenContactBooks(if (shown) hidden - key else hidden + key)
    }

    override fun setContactFilter(filter: ContactFilter) = viewModelScope.launch {
        prefs.setContactFilter(filter)
    }

    /** Снятие избранного или удаление нескольких контактов сразу. */
    override fun deleteContacts(contactIds: Collection<Long>) = viewModelScope.launch {
        // Тот же путь, что у одного контакта: с закреплёнными (1.3.4)
        contactIds.forEach { deleteContactNow(it) }
        refresh()
    }

    /**
     * КОПИРОВАНИЕ НОМЕРА В БУФЕР.
     *
     * ══════════════════════════════════════════════════════════════════════
     * ПОЧЕМУ ЭТО ПОНАДОБИЛОСЬ ОТДЕЛЬНО
     * ══════════════════════════════════════════════════════════════════════
     * Действие COPY_NUMBER было объявлено в списке свайпов и в шторке,
     * но обрабатывалось как `Unit` — то есть не делало ничего.
     * Человек выбирал «Копировать номер», и ничего не происходило.
     *
     * ── Зачем номер копируют ───────────────────────────────────────────────
     * Чаще не для звонка: продиктовать, вставить в заявку, отправить
     * коллеге. Без кнопки его переписывают с экрана — и там ошибаются.
     *
     * ── Про отклик ─────────────────────────────────────────────────────────
     * С Android 13 система сама показывает, что скопировано, и своё
     * сообщение стало бы вторым. До 2.1.0 на старых версиях показывалось
     * своё; теперь — только вибрация у кнопки (разбор у copyNumber).
     */
    /*
     * 2.1.0: до Android 13 было своё «Номер скопирован» (на 13+ его
     * показывает сама система). Стало: сообщения нет нигде — откликом
     * служит вибрация у кнопки (карточки, карточка абонента), а на 13+
     * по-прежнему системная плашка.
     */
    override fun copyNumber(number: String) {
        runCatching {
            val clipboard = app.getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(
                android.content.ClipData.newPlainText(
                    app.getString(R.string.action_copy_number),
                    number
                )
            )
        }.onFailure { Logger.w(TAG, "Не удалось скопировать номер", it) }
    }

    /**
     * Копирование адреса почты из карточки (1.3.2, 01.10.2026) —
     * так же, как номера: без своего сообщения (2.1.0, разбор у copyNumber).
     */
    override fun copyEmail(address: String) {
        runCatching {
            val clipboard = app.getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.setPrimaryClip(
                android.content.ClipData.newPlainText(
                    app.getString(R.string.action_copy_email),
                    address
                )
            )
        }.onFailure { Logger.w(TAG, "Не удалось скопировать адрес", it) }
    }

    // ── Контакты ───────────────────────────────────────────────────────────
    // Действия вынесены в ContactActionsController: там граница проходит
    // по смыслу — репозитории читают и пишут, контроллер решает, что делать

    override fun toggleStar(contact: Contact) = viewModelScope.launch {
        contactActions.toggleStar(contact)
        refresh()
    }

    override suspend fun isSilentContact(contactId: Long): Boolean = contactActions.isSilent(contactId)

    override fun setSilentContact(contactId: Long, silent: Boolean) = viewModelScope.launch {
        contactActions.setSilent(contactId, silent)
        refresh()
    }

    override fun setCustomRingtone(contactId: Long, uri: android.net.Uri?) = viewModelScope.launch {
        contactActions.setRingtone(contactId, uri)
    }

    /**
     * Удаление контакта. Разрушительно: удаляется агрегат вместе
     * с записями из всех аккаунтов. Вызывать только после подтверждения.
     */

    /*
     * Удаление контакта (1.3.4, 04.10.2026, задача автора).
     * Было: контакт удалялся из книги, а закрепление оставалось — в журнале
     * висел закреплённый «по запасному номеру» без имени и фото.
     * Стало: сначала удаление; только если оно прошло — снимаются все
     * закрепления контакта (по ключу и по каждому номеру).
     *
     * 2.1.0: сообщений «Контакт удалён» и «Не удалось удалить контакт»
     * больше нет (правило автора 07.11.2026). Удаление и так видно —
     * контакт пропал из списка; неудача остаётся видна тем же списком,
     * а причина — в журнале разработчика. Подтверждение перед удалением
     * (DeleteContactDialog) осталось: удаление необратимо.
     */
    override fun deleteContact(contactId: Long) = viewModelScope.launch {
        deleteContactNow(contactId)
        refresh()
    }

    private suspend fun deleteContactNow(contactId: Long): Boolean {
        val contact = state.value.contacts.firstOrNull { it.id == contactId }
        if (!contactActions.delete(contactId)) {
            Logger.w(TAG, "Контакт не удалён")
            return false
        }
        if (contact != null && pinned.unpinContact(pinnedPart.pinnedNumbers.value, contact)) {
            Logger.i(TAG, "Удалённый контакт снят с закреплённых")
        }
        return true
    }

    /**
     * Фотография контакта по номеру.
     *
     * Точечный запрос к книге: кэш журнала часто пуст, а книга —
     * источник правды. Идёт по индексу PhoneLookup и занимает
     * миллисекунды.
     */
    override suspend fun photoForNumber(number: String): String? =
        suspendRunCatching { contactsRepo.photoUriForNumber(number) }.getOrNull()

    /*
     * СВОЙ РЕДАКТОР КОНТАКТОВ (1.7.0).
     *
     * «Создать», «Изменить», «Добавить к контакту» больше не уходят
     * в системное приложение: на OPPO, OnePlus, realme оно закрыто, пока
     * основной — не системный «Телефон» (письмо с OPPO Reno 14), и автор:
     * «очень много запросов на редактор контакта». Здесь — только запрос
     * на переход; маршрут открывает RootScreen, сам редактор —
     * ui/contactedit. Системное приложение — пунктом в меню редактора.
     */

    private val _contactEditRequests = MutableSharedFlow<ContactEditRequest>(extraBufferCapacity = 2)
    override val contactEditRequests: SharedFlow<ContactEditRequest> = _contactEditRequests

    override fun createContact(number: String, name: String?, numbers: List<String>) {
        _contactEditRequests.tryEmit(ContactEditRequest.Create(number, name, numbers))
    }

    override fun addNumberToExistingContact(number: String) {
        _contactEditRequests.tryEmit(ContactEditRequest.Attach(number))
    }

    override fun editContact(contactId: Long, numbers: List<String>) {
        _contactEditRequests.tryEmit(ContactEditRequest.Edit(contactId, numbers))
    }


    override fun pinContactShortcut(name: String, number: String, e164: String): Boolean =
        contactActions.pinShortcut(name, number, e164)
}


/** Тег журнала — прежний, «DialerVM»: строки в журнале разработчика не меняются. */
private const val TAG = "DialerVM"
