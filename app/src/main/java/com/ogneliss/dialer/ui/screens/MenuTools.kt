package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.components.toSection
import com.ogneliss.dialer.settings.PanelSlot
import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.components.FolderOrder
import com.ogneliss.dialer.ui.components.MainSection
import com.ogneliss.dialer.ui.theme.OgnelissIcons

/**
 * «ИНСТРУМЕНТЫ» МЕНЮ — ПОРЯДОК И ПОКАЗ, КАК У ПАПОК (2.9.3).
 *
 * Автор, 23.11.2026, о разделах в «Меню»: «давай сделаем их настраиваемыми,
 * как сейчас раздел папок. По умолчанию всё включено, но пользователь может
 * выключить ненужное». В 2.9.2 «Меню» само прятало разделы, которые стоят
 * на нижней панели, — человек не мог ни вернуть их, ни убрать лишнее.
 *
 * Теперь строки «Инструментов» — как папки: значок «настроить» справа от
 * подписи открывает экран порядка и показа (MenuFoldersScreen), хранится
 * строкой FolderOrder в Prefs.menuTools. Ни одна строка не обязательна
 * (у папок «Все» скрыть нельзя): раздел, которого нет ни на панели,
 * ни в «Меню», человек убрал сам. Экран настройки помечает такие разделы
 * «Нет на нижней панели», чтобы это было видно до выключения.
 *
 * 2.11.15 (решение владельца 27.12.2026): по умолчанию «Меню» не повторяет разделы, которые
 * стоят на нижней панели, — «SMS» и «Контакты» были и там, и там. Отличие от 2.9.2: это
 * видно в настройке (переключатель выключен) и включается обратно. Кто порядок уже менял —
 * у того всё, как он выбрал.
 */
internal enum class MenuTool(@StringRes val labelRes: Int) {
    OWN_CONTACT(R.string.menu_my_contact),
    FAKE_CALL(R.string.fake_call_title),
    MESSAGES(R.string.nav_messages),
    CONTACTS(R.string.nav_contacts),
    NOTES(R.string.nav_notes),
    REMINDERS(R.string.nav_reminders);

    /** Значок строки — тот же, что в меню (свойство, а не поле: значки строятся лениво). */
    val icon: ImageVector
        get() = when (this) {
            OWN_CONTACT -> OgnelissIcons.AccountCircle
            FAKE_CALL -> OgnelissIcons.MobileVibrate
            MESSAGES -> MainSection.MESSAGES.icon
            CONTACTS -> MainSection.CONTACTS.icon
            NOTES -> MainSection.NOTES.icon
            REMINDERS -> MainSection.REMINDERS.icon
        }

    /** Раздел строки; у «Моего контакта» и псевдозвонка раздела нет. */
    val section: MainSection?
        get() = when (this) {
            MESSAGES -> MainSection.MESSAGES
            CONTACTS -> MainSection.CONTACTS
            NOTES -> MainSection.NOTES
            REMINDERS -> MainSection.REMINDERS
            else -> null
        }

    companion object {
        /** Ключи в порядке по умолчанию. */
        val keys: List<String> = entries.map { it.name }

        /** Нет обязательной строки: FolderOrder ждёт имя, пустое не совпадёт ни с одним. */
        const val NO_FIXED = ""

        /** Порядок по умолчанию: разделы нижней панели [onPanel] скрыты — они и так под рукой. */
        fun defaults(onPanel: Set<MainSection>): String =
            FolderOrder.encode(entries.map { it.name to (it.section == null || it.section !in onPanel) }, NO_FIXED)

        /** Видимые строки по порядку; [raw] пуст — по умолчанию ([defaults]). */
        fun visible(raw: String?, onPanel: Set<MainSection> = emptySet()): List<MenuTool> =
            FolderOrder.visible(raw?.takeIf { it.isNotBlank() } ?: defaults(onPanel), keys, NO_FIXED).map { valueOf(it) }

        /** Разделы, которые стоят на нижней панели. */
        fun onPanel(slots: List<PanelSlot>): Set<MainSection> =
            slots.filter { it != PanelSlot.MENU }.mapTo(HashSet()) { it.toSection() }

        /** Строки для экрана настройки (MenuFoldersScreen): ключ, подпись, значок. */
        fun items(): List<Triple<String, Int, ImageVector>> = entries.map { Triple(it.name, it.labelRes, it.icon) }
    }
}

/**
 * Открыть настройку «Инструментов» (2.9.3) — даёт корень (RootScreen), чтобы
 * значок «настроить» был в меню любого раздела без параметра у каждого экрана.
 * null — значка нет (снимки галереи, превью).
 */
internal val LocalOpenMenuTools = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Открыть пункт настроек по id и подсветить его (2.10.3) — даёт корень (RootScreen),
 * как и [LocalOpenMenuTools]. Нужен меню «SMS» и «Контактов»: пункт «Значки «SMS»
 * и «Контакты»» ведёт к их настройке в «Расширенных». null — пункта нет.
 */
internal val LocalRevealSetting = staticCompositionLocalOf<((String) -> Unit)?> { null }
