package com.ogneliss.dialer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.screens.LegalDocument
import com.ogneliss.dialer.ui.screens.SettingsCategoryScreen
import com.ogneliss.dialer.ui.screens.SettingReveal
import com.ogneliss.dialer.ui.settings.SettingsCategory
import com.ogneliss.dialer.ui.settings.SettingsRegistry
import com.ogneliss.dialer.ui.settings.SettingEntry
import com.ogneliss.dialer.ui.settings.SettingKind
import com.ogneliss.dialer.ui.help.FaqLink

/**
 * Ширина колонки разделов настроек на планшете — ширина телефона:
 * названия разделов с пояснениями помещаются в строку, как в портрете.
 */
internal val SETTINGS_LIST_WIDTH = 360.dp

/**
 * РАЗДЕЛ НАСТРОЕК ВМЕСТЕ С ОБРАБОТКОЙ ЕГО ДЕЙСТВИЙ.
 *
 * Раньше всё это жило прямо внутри перехода на экран раздела: запуск
 * окна сохранения файла, сообщения о выгрузке, переходы в списки
 * блокировки, быстрый набор, документы. Для настроек в две панели
 * (планшет) тот же раздел показывается справа от списка — и обработку
 * пришлось бы копировать. Вынесена сюда, одна на оба случая.
 */
@Composable
internal fun SettingsCategoryHost(
    category: SettingsCategory,
    vm: DialerViewModel,
    nav: androidx.navigation.NavController,
    onBack: () -> Unit,
    onOwnNumber: () -> Unit,
    showBack: Boolean = true,
    /** Найдено поиском — показать (1.5.8): разбор у SettingReveal. */
    reveal: SettingReveal? = null,
    onRevealConsumed: () -> Unit = {},
    /** Ссылка на «Расширенные настройки» внизу раздела (2.8.6). */
    onOpenAdvanced: ((String) -> Unit)? = null,
    /** «Расширенные» только этого раздела (2.11.14); null — все. */
    advancedOf: SettingsCategory? = null
) {
    val context = LocalContext.current

    /*
     * ЗАПИСЬ ФАЙЛОВ ИЗ НАСТРОЕК.
     *
     * Выгрузка журнала и сохранение технического журнала
     * пишут в файл, который человек выбирает системным
     * окном: приложение не решает за него, куда класть,
     * и не оставляет файлов, о которых владелец не знает.
     *
     * Текст собирается ПОСЛЕ выбора файла, а не до:
     * на десяти тысячах записей это секунда работы,
     * и делать её впустую, если человек передумает,
     * незачем.
     */
    var pendingText by remember {
        mutableStateOf<(suspend () -> String?)?>(null)
    }

    val scope = rememberCoroutineScope()

    /*
     * 2.1.0: без «Сохранено» и «Не удалось сохранить файл» (правило автора
     * 07.11.2026: успех не подтверждается, о некритичной неудаче
     * не сообщаем). Неудача — пустой файл, который окно выбора уже
     * создало, удаляется; причина — в журнале разработчика.
     */
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/*")
    ) { uri ->
        val build = pendingText
        pendingText = null
        if (uri == null || build == null) {
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val text = build()
            val ok = text != null && vm.writeTextToUri(uri, text)
            if (!ok) vm.discardExport(uri)
        }
    }

    /*
     * ВОССТАНОВЛЕНИЕ SMS ИЗ ФАЙЛА (2.2.0): файл выбирает человек; без
     * сообщений об итоге (тихий интерфейс) — восстановленное видно
     * в разделе SMS, подробности — в журнале разработчика.
     */
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { com.ogneliss.dialer.backup.SmsBackup.restore(context, uri) }
    }

    /*
     * ЭКСПОРТ И ИМПОРТ ЗАМЕТОК И СПИСКОВ — ОДНИМ КАСАНИЕМ (2.9.29, этап 7, обзор окон А14).
     * Было: пункт раздела «Данные» открывал второй экран «Данные» с теми же двумя строками
     * (BackupScreen), и нажимать нужно было дважды. Теперь окно выбора файла — сразу, как у
     * копии SMS; без сообщений об итоге (тихий интерфейс), пустой файл неудачной копии удаляется.
     */
    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch { if (!vm.exportBackup(uri)) vm.discardExport(uri) }
    }
    var importing by remember { mutableStateOf<ImportAsk?>(null) }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { importing = ImportAsk(vm.readBackup(uri)) }
    }
    importing?.let { ask ->
        com.ogneliss.dialer.ui.components.ImportBackupDialog(
            plan = ask.plan,
            onImport = { ask.plan?.let(vm::importBackup); importing = null },
            onDismiss = { importing = null }
        )
    }
    // Импорт контактов из .vcf (2.11.11): выбранный файл — на экран импорта
    val contactsImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) nav.navigate(com.ogneliss.dialer.ui.navigation.contactImportRoute(uri))
    }

    SettingsCategoryScreen(
        category = category,
        vm = vm,
        onBack = onBack,
        showBack = showBack,
        // Просьба — только разделу найденной настройки
        reveal = reveal?.takeIf { r -> SettingsRegistry.byCategory(category).any { it.id == r.entryId } },
        onRevealConsumed = onRevealConsumed,
        // У самих «Расширенных» ссылки на себя нет
        onOpenAdvanced = onOpenAdvanced.takeIf { category != SettingsCategory.ADVANCED },
        advancedOf = advancedOf,
        onAction = { key ->
            if (key == "sms_restore") {
                // Любой тип: XML копии в проводниках часто помечен как text/plain или octet-stream
                runCatching { restoreLauncher.launch(arrayOf("*/*")) }
            } else if (key == "backup_export") {
                runCatching { backupExportLauncher.launch(vm.suggestedBackupFileName()) }
            } else if (key == "backup_import") {
                runCatching { backupImportLauncher.launch(arrayOf("application/json", "*/*")) }
            } else if (key == "contacts_import") {
                runCatching { contactsImportLauncher.launch(com.ogneliss.dialer.ui.navigation.VCARD_PICK_TYPES) }
            } else runSettingAction(key, context, nav, vm, onOwnNumber) { build, fileName ->
                pendingText = build
                saveLauncher.launch(fileName)
            }
        }
    )
}



/** Файл выбран и проверен (2.12.4); [plan] null — это не копия приложения. */
@androidx.compose.runtime.Immutable
private class ImportAsk(val plan: com.ogneliss.dialer.backup.ImportPlan?)

/**
 * ДЕЙСТВИЕ ПУНКТА НАСТРОЕК — ОДНО НА РАЗДЕЛЫ НАСТРОЕК И «ВОПРОСЫ И ОТВЕТЫ».
 *
 * До 1.6.0 этот разбор жил внутри SettingsCategoryHost. Кнопки под ответами
 * (FaqScreen) делают то же, что пункты в настройках, — и разбор вынесен,
 * чтобы два места не разошлись: поправили переход здесь — поправился
 * и там.
 *
 * @param saveToFile выгрузка в файл: окно выбора файла есть только у раздела
 *   настроек. null — у вызывающего его нет; такие пункты «Вопросы и ответы»
 *   не выполняют, а открывают их раздел (ACTIONS_OF_SETTINGS_SCREEN).
 */
private fun runSettingAction(
    key: String,
    context: android.content.Context,
    nav: androidx.navigation.NavController,
    vm: DialerViewModel,
    onOwnNumber: () -> Unit,
    saveToFile: ((build: suspend () -> String?, fileName: String) -> Unit)?
) {
    when (key) {
        "block_list" -> nav.navigate("blocklists")
        "spam_overview" -> nav.navigate("spam")
        "speed_dial" -> nav.navigate("speeddial")
        "backup_export", "backup_import", "contacts_import" -> {
            // Окно выбора файла — у раздела настроек (2.9.29; импорт .vcf — 2.11.11);
            // сюда ключ не доходит: он в ACTIONS_OF_SETTINGS_SCREEN
        }

        "calllog_export" -> saveToFile?.invoke({ vm.buildCallLogCsv() }, vm.callLogCsvFileName())

        "log_save" -> saveToFile?.invoke({ vm.buildLogText() }, "ogneliss.log")
        // Резервная копия SMS (2.2.0): файл XML в выбранное место; восстановление — у раздела настроек
        "sms_backup" -> saveToFile?.invoke(
            { com.ogneliss.dialer.backup.SmsBackup.export(context) },
            com.ogneliss.dialer.backup.SmsBackup.fileName()
        )
        "sms_folders" -> nav.navigate("sms_folders")
        // Конструктор нижней панели (2.9.2)
        "panel_slots" -> nav.navigate("panel_slots")
        "sms_restore" -> {
            // Окно выбора файла копии — у раздела настроек (SettingsCategoryHost,
            // restoreLauncher); сюда ключ не доходит: он в ACTIONS_OF_SETTINGS_SCREEN
        }
        "stats" -> nav.navigate("stats")
        /*
         * Приложение SMS по умолчанию (2.0.0). Уже по умолчанию — системный
         * выбор приложений: отказаться от роли можно только там.
         */
        "sms_default_app" -> {
            val activity = context as? android.app.Activity
            val request = com.ogneliss.dialer.sms.SmsRole.request(context)
            when {
                activity == null -> Unit
                request != null -> runCatching {
                    // Ответ и разбор отказа — у MainActivity (RoleRequests, 2.10.0: Activity Result API)
                    com.ogneliss.dialer.util.RoleAccess.markRequested()
                    (activity as? com.ogneliss.dialer.util.RoleRequests)?.requestSmsRole(request)
                }
                else -> com.ogneliss.dialer.util.DefaultDialer.openSystemDefaultApps(activity)
            }
        }
        "swipe_tuning" -> nav.navigate("swipe_tuning")
        // 2.9.11: «Карта по номеру» — свой экран со списком правил
        "sim_rules" -> nav.navigate("sim_rules")
        // 2.9.12: свои правила защиты от спама для SIM 2
        "spam_sim2" -> nav.navigate("spam_sim2")
        // 2.9.12: экран вызова с текущими настройками, тихо (псевдозвонок без звука)
        "call_preview" -> { com.ogneliss.dialer.call.FakeCall.preview(context) }
        "pinned" -> nav.navigate("pinned")
        // Значок раздела на главный экран (2.12.4: было в меню «SMS» и «Контактов»); подтверждает система
        "pin_sms" -> { com.ogneliss.dialer.widget.SectionWidgets.requestPin(context, com.ogneliss.dialer.ui.components.MainSection.MESSAGES) }
        "pin_contacts" -> { com.ogneliss.dialer.widget.SectionWidgets.requestPin(context, com.ogneliss.dialer.ui.components.MainSection.CONTACTS) }
        /*
         * Свой номер: диалог поверх настроек.
         *
         * Отдельный экран ради одного поля был бы
         * лишним переходом — человек пришёл
         * изменить номер, а не изучать раздел.
         */
        "own_number" -> onOwnNumber()

        "external_lookup" -> nav.navigate("external_lookup")
        "permissions" -> nav.navigate("permissions")
        /*
         * ДОКУМЕНТЫ ОТКРЫВАЮТСЯ НА САЙТЕ.
         *
         * ── Почему не встроенный экран ────────────
         * Встроенная копия устаревает: редакцию
         * правят, а у людей на телефонах остаётся
         * та, что была в их версии приложения.
         * Для политики конфиденциальности это
         * важно — она обязана быть актуальной.
         *
         * На сайте лежит та же редакция, что
         * в репозитории: страницы собираются
         * из тех же файлов.
         *
         * Встроенный экран остаётся запасным:
         * если браузера нет или ссылка
         * не открылась, документ показывается
         * из приложения. Без сети человек всё
         * равно должен их прочитать.
         */
        /*
         * 2.9.38 (обзор Б22): запасной путь — сразу встроенный текст того же
         * документа. Было — второй экран «О приложении» со своим списком,
         * где документ надо было искать ещё раз.
         */
        "privacy" -> openDocument(
            context, com.ogneliss.dialer.util.AppLinks.PRIVACY
        ) { nav.navigate("legal/${LegalDocument.PRIVACY.name}") }

        "terms" -> openDocument(
            context, com.ogneliss.dialer.util.AppLinks.TERMS
        ) { nav.navigate("legal/${LegalDocument.TERMS.name}") }

        // Лицензия Apache 2.0 и исходный код (1.5.7)
        "license" -> openDocument(
            context, com.ogneliss.dialer.util.AppLinks.LICENSE
        ) { nav.navigate("legal/${LegalDocument.LICENSE.name}") }

        // Без браузера — текст лицензии: в нём адрес исходного кода
        "source_code" -> openDocument(
            context, com.ogneliss.dialer.util.AppLinks.SOURCE_CODE
        ) { nav.navigate("legal/${LegalDocument.LICENSE.name}") }

        "licenses" -> openDocument(
            context, com.ogneliss.dialer.util.AppLinks.LICENSES
        ) { nav.navigate("legal/${LegalDocument.LICENSES.name}") }

        /*
         * «Версия» ведёт в магазин.
         *
         * Сам номер версии уже виден в подписи
         * пункта, а нажимают на него обычно
         * за обновлением или чтобы оставить отзыв.
         *
         * Не из Google Play — строка только со
         * сведениями (2.9.38, SettingsCategoryScreen):
         * второго экрана «О приложении» больше нет.
         */
        /*
         * Выбор «звонящего» — тот же экран,
         * что и выбор номера для закрепления:
         * список контактов с поиском. Заводить
         * ради этого второй такой экран
         * не за чем.
         */
        "fake_call_number" -> nav.navigate("contacts?pick=fake")

        /*
         * 2.1.0: магазин — только у установленного из Google Play
         * (InstallSource). «Оценить» без него не показывается вовсе
         * (SettingsRegistry.shown); было — сообщение «Google Play
         * недоступен». «Версия» без магазина — строка без нажатия (2.9.38).
         * Магазин не открылся (нет ни Google Play, ни браузера) — молча:
         * номер версии и так в подписи.
         */
        "rate_app", "version" -> openDocument(
            context,
            "https://play.google.com/store/apps/details" +
                "?id=com.ogneliss.dialer"
        ) {}

        else -> vm.handleSettingsAction(key)
    }
}

/**
 * Действия, которым нужен сам экран раздела: подписи SIM — его окно,
 * выгрузки — его выбор файла. Кнопка в «Вопросах и ответах» для них
 * открывает раздел и подсвечивает пункт, а не выполняет действие.
 */
private val ACTIONS_OF_SETTINGS_SCREEN = setOf(
    "sim_labels", "calllog_export", "log_save", "sms_backup", "sms_restore", "backup_export", "backup_import",
    "contacts_import"
)


/**
 * «ВОПРОСЫ И ОТВЕТЫ» (1.6.0): кнопка под ответом делает то же, что пункт
 * в настройках, — тем же кодом (runSettingAction).
 *
 * Переключатель и выбор — раздел открывается и подсвечивает пункт, как
 * после поиска по настройкам. Действие и ссылка в системные настройки
 * выполняются сразу: «Работа в фоне» открывает системное окно, а не
 * раздел, где пришлось бы нажимать ещё раз. Кроме действий, которым
 * нужен сам экран раздела (ACTIONS_OF_SETTINGS_SCREEN), и опасных — им
 * нужно его подтверждение: для них раздел открывается, как для
 * переключателя.
 *
 * Вынесено из RootScreen в 2.9.16 (техдолг, этап 3) — рядом с runSettingAction.
 */
internal fun handleFaqLink(
    link: FaqLink,
    context: android.content.Context,
    nav: androidx.navigation.NavController,
    vm: DialerViewModel,
    onRequestDefault: () -> Boolean,
    onOwnNumber: () -> Unit,
    /** Открыть раздел найденной настройки и подсветить пункт (SettingReveal). */
    revealSetting: (SettingEntry) -> Unit
) {
    when (link) {
        is FaqLink.Setting -> SettingsRegistry.byId(link.entryId)?.let { entry ->
            when (val kind = entry.kind) {
                is SettingKind.SystemLink -> vm.handleSettingsAction("system:${kind.key}")
                is SettingKind.Action -> {
                    if (entry.dangerous || kind.key in ACTIONS_OF_SETTINGS_SCREEN) {
                        revealSetting(entry)
                    } else {
                        runSettingAction(kind.key, context, nav, vm, onOwnNumber, saveToFile = null)
                    }
                }
                else -> revealSetting(entry)
            }
        }
        is FaqLink.Section -> nav.navigate(link.category.route)
        // Оболочка не показала системное окно — тогда системные «Приложения по умолчанию»
        FaqLink.DefaultDialer -> {
            val shown = onRequestDefault()
            if (!shown) vm.handleSettingsAction("system:default_apps")
        }
        // Лицензия — встроенным текстом: ответ не должен уводить на сайт
        is FaqLink.Document -> nav.navigate("legal/${link.document.name}")
        FaqLink.SourceCode -> openDocument(context, com.ogneliss.dialer.util.AppLinks.SOURCE_CODE) {
            nav.navigate("legal/${LegalDocument.LICENSE.name}")
        }
        FaqLink.Mail -> vm.openEmail(com.ogneliss.dialer.util.AppLinks.SUPPORT_EMAIL)
    }
}


/**
 * Открытие документа на сайте с запасным вариантом.
 *
 * Браузера может не быть вовсе — на некоторых прошивках его удаляют,
 * — а ссылка может не открыться из-за отсутствия сети. Оставлять
 * человека без документа нельзя: он имеет право их прочитать
 * в любой момент.
 */
private fun openDocument(
    context: android.content.Context,
    url: String,
    fallback: () -> Unit
) {
    val opened = runCatching {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            android.net.Uri.parse(url)
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)

        if (intent.resolveActivity(context.packageManager) == null) return@runCatching false
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    if (!opened) fallback()
}
