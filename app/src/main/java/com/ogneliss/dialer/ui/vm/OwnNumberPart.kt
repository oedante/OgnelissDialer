package com.ogneliss.dialer.ui.vm

import android.app.Application
import androidx.compose.runtime.Stable
import com.ogneliss.dialer.concurrency.suspendRunCatching
import com.ogneliss.dialer.data.*
import com.ogneliss.dialer.settings.Prefs
import com.ogneliss.dialer.util.PhoneFormatter
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * СВОЙ НОМЕР И ПРОФИЛЬ «Я» (вынесено из DialerViewModel в 2.9.18, техдолг, этап 4б).
 */
interface OwnNumberActions {
    val ownNumber: StateFlow<String>
    val ownProfile: StateFlow<Contact?>
    fun refreshOwnProfile(): Job
    suspend fun detectOwnNumber(): Boolean
    fun setOwnNumber(value: String): Job
}

// @Stable — разбор у VmContext (2.9.17)
@Stable
@ViewModelScoped
class OwnNumberPart @Inject constructor(
    private val app: Application,
    private val prefs: Prefs,
    private val contactsRepo: ContactsRepository,
    private val ownNumberSource: OwnNumber,
    ctx: VmContext
) : VmPart(ctx), OwnNumberActions {
    /**
     * СОБСТВЕННЫЙ НОМЕР.
     *
     * Пусто — не указан. Показывается в меню, чтобы человек видел,
     * знает ли приложение его номер, и мог поправить.
     */
    override val ownNumber = prefs.ownNumber
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /**
     * Профиль «Я» системных контактов (2.1.0) — для «Моего контакта».
     * Читается по просьбе карточки (refreshOwnProfile): нужен редко,
     * а держать его в общем чтении книги — лишний запрос при каждом
     * обновлении контактов.
     */
    private val _ownProfile = MutableStateFlow<com.ogneliss.dialer.data.Contact?>(null)
    override val ownProfile: StateFlow<com.ogneliss.dialer.data.Contact?> = _ownProfile

    override fun refreshOwnProfile() = viewModelScope.launch {
        _ownProfile.value = suspendRunCatching { contactsRepo.loadProfile() }.getOrNull()
    }

    /**
     * Попытка определить номер у системы.
     *
     * @return false, если система его не знает — тогда интерфейс просит
     *         ввести вручную. Это не ошибка: у большинства операторов
     *         поле на SIM пустое.
     */
    override suspend fun detectOwnNumber(): Boolean {
        val detected = ownNumberSource.detect(app) ?: return false
        prefs.setOwnNumber(detected)
        return true
    }

    override fun setOwnNumber(value: String) = viewModelScope.launch {
        prefs.setOwnNumber(PhoneFormatter.toE164(value))
    }
}
