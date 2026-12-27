package com.ogneliss.dialer.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ogneliss.dialer.call.FakeCall
import com.ogneliss.dialer.ui.screens.SettingReveal
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.help.FaqLink
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.SettingsState
import androidx.navigation.NavHostController
import androidx.compose.runtime.State
import androidx.compose.runtime.MutableState
import android.content.Context
import com.ogneliss.dialer.settings.PanelSlot
import com.ogneliss.dialer.ui.screens.SectionLinks

/**
 * ВСЁ, ЧТО МАРШРУТАМ НУЖНО ОТ КОРНЯ (2.9.16, техдолг, этап 3).
 *
 * До 2.9.16 все маршруты жили внутри функции RootScreen на 1400 строк и брали
 * это из её локальных переменных. Теперь маршруты — графами по файлам
 * (sectionRoutes, settingsRoutes, toolRoutes), а переменные корня — здесь,
 * под теми же именами: тела маршрутов перенесены без правок.
 *
 * Создаётся внутри построителя NavHost при каждом его вызове — поэтому граф
 * пересоздаётся ровно тогда же, когда и раньше (построитель захватывает те же
 * значения). Состояния — объектами State: читать их можно только внутри
 * экрана, иначе чтение уйдёт в построитель графа.
 */
internal class RootRoutes(
    val vm: DialerViewModel,
    val nav: NavHostController,
    val context: Context,
    /** Переход между разделами (SectionNavigator). */
    val openSection: (MainSection) -> Unit,
    val settingsState: State<SettingsState>,
    /** Диалог своего номера (RootScreen). */
    val ownNumberOpenState: MutableState<Boolean>,
    /** Настройка, найденная поиском, — для раздела, который откроется (SettingReveal). */
    val settingsRevealState: MutableState<SettingReveal?>,
    val openFaq: (String?) -> Unit,
    val openFaqLink: (FaqLink) -> Unit,
    /** Места нижней панели (PanelSlots.resolve). */
    val panelSlots: List<PanelSlot>,
    val isDefaultDialer: Boolean,
    val onRequestDefault: () -> Boolean,
    val onOpenSystemSettings: () -> Unit,
    val prefilledNumber: String?,
    val prefillToken: Int,
    val openDialpad: Boolean
) {
    // Переходы разделов «Заметки» и «Напоминания» (2.9.2, SectionLinks): те же, что у контактов
    val sectionLinks: (openCard: (String) -> Unit) -> SectionLinks = { openCard ->
        SectionLinks(
            onOpenSection = openSection,
            onOpenDialpad = {
                vm.requestDialpad()
                openSection(MainSection.JOURNAL)
            },
            onOpenSettings = { nav.navigate("settings") },
            onOpenHelp = { nav.navigate("faq") },
            onFakeCall = { FakeCall.ringNow(context) },
            onOpenOwnCard = { openCard(com.ogneliss.dialer.ui.screens.OWN_CARD_KEY) }
        )
    }
}


/**
 * Контакты как соседний список, а не выбор контакта для настройки
 * (закрепить, псевдозвонок): по этому признаку переход между журналом
 * и контактами — растворением (1.6.0).
 */
internal fun isContactsList(entry: androidx.navigation.NavBackStackEntry): Boolean =
    entry.destination.route?.startsWith(MainSection.CONTACTS.route) == true &&
        entry.arguments?.getString("pick").isNullOrEmpty()

/**
 * Маршрут своего редактора контакта (1.7.0): правка по id или новый с номером и именем.
 * [numbers] — остальные номера карточки («Мой контакт» собран из нескольких карточек книги).
 */
internal fun contactEditRoute(
    id: Long = -1L,
    number: String = "",
    name: String? = null,
    numbers: List<String> = emptyList()
): String =
    "contact_edit?id=$id&number=" + android.net.Uri.encode(number) +
        "&name=" + android.net.Uri.encode(name.orEmpty()) +
        "&numbers=" + android.net.Uri.encode(numbers.joinToString("\n"))

/** Импорт контактов из файла .vcf (2.11.11): файл — строкой Uri. */
internal const val CONTACT_IMPORT_ROUTE = "contact_import?uri={uri}"

internal fun contactImportRoute(uri: android.net.Uri): String =
    "contact_import?uri=" + android.net.Uri.encode(uri.toString())

/**
 * Типы файла визиток для окна выбора файла (2.11.11). Последний — любой: проводники
 * и облака часто помечают .vcf как application/octet-stream, и без него файл не выбрать.
 */
internal val VCARD_PICK_TYPES = arrayOf("text/x-vcard", "text/vcard", "text/directory", "*/*")

/** Соседи контактов в карусели (2.1.0): переход растворением, а не сдвигом. */
internal val SIBLING_ROUTES = setOf(
    MainSection.JOURNAL.route,
    MainSection.MESSAGES.route,
    // 2.9.2: заметки и напоминания — тоже разделы панели (конструктор)
    MainSection.NOTES.route,
    MainSection.REMINDERS.route
)

/** Разделы-соседи карусели: журнал, SMS, список контактов (2.1.0). */
internal fun isSectionList(entry: androidx.navigation.NavBackStackEntry): Boolean =
    entry.destination.route in SIBLING_ROUTES || isContactsList(entry)
