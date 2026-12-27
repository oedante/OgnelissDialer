package com.ogneliss.dialer.ui.help

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.ogneliss.dialer.R
import com.ogneliss.dialer.ui.screens.LegalDocument
import com.ogneliss.dialer.ui.settings.SettingsCategory

/**
 * «ВОПРОСЫ И ОТВЕТЫ» (1.6.0) — ЧТО СПРАШИВАЮТ И КУДА ВЕДЁТ ОТВЕТ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ ВНУТРИ ПРИЛОЖЕНИЯ
 * ══════════════════════════════════════════════════════════════════════════
 * Автор, 23.10: «FAQ надо в самом приложении сделать тоже. Чтобы
 * пользователя на сайт постоянно не перебрасывали». Документы открываются
 * на сайте — там их редакция всегда последняя, — а ответ на «как сделать…»
 * нужен здесь и сейчас, в том числе без сети. И ответ не только
 * объясняет, а ведёт: кнопка под ним открывает ту самую настройку.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * КАК УСТРОЕНО
 * ══════════════════════════════════════════════════════════════════════════
 * Текст — строки faq_q_* и faq_a_* на четырёх языках. Места в настройках
 * в тексте не написаны, а подставлены (%1$s, %2$s…) из названий самих
 * пунктов — ссылки [FaqLink.Setting] и [FaqLink.Section] по порядку:
 * переименуют пункт или перенесут в другой раздел — ответ не устареет.
 * Число подстановок в каждом языке сверяет scripts/prebuild_check.py.
 *
 * Те же вопросы — на сайте, /dialer/faq: страницу собирает
 * scripts/faq_site.py из этих же строк и этого файла. Поэтому вид записей
 * ниже простой и одинаковый — скрипт читает его без компилятора.
 *
 * Поиск по настройкам находит и вопросы (SettingsHomeScreen).
 */
sealed interface FaqLink {
    /**
     * Пункт настроек по id реестра. В тексте — путь «Настройки → раздел →
     * «пункт»»; кнопка открывает раздел и подсвечивает пункт, а действие
     * (системный экран, отправка журнала) выполняет сразу.
     *
     * @param button false — путь только в тексте, без кнопки: когда кнопка
     *   вела бы туда же, куда соседняя (экспорт и импорт — один экран).
     */
    data class Setting(val entryId: String, val button: Boolean = true) : FaqLink

    /** Раздел настроек целиком: путь «Настройки → раздел». */
    data class Section(val category: SettingsCategory) : FaqLink

    /** Стать телефоном по умолчанию — системное окно. Уже стал — кнопки нет. */
    data object DefaultDialer : FaqLink

    /** Документ, встроенный в приложение: открывается здесь, без сайта. */
    data class Document(val document: LegalDocument) : FaqLink

    /** Исходный код на GitHub — в браузере. */
    data object SourceCode : FaqLink

    /** Письмо разработчику. */
    data object Mail : FaqLink
}

/** Место в настройках: путь к нему подставляется в текст ответа. */
val FaqLink.inText: Boolean
    get() = this is FaqLink.Setting || this is FaqLink.Section

/** Показывать под ответом кнопкой. */
val FaqLink.isButton: Boolean
    get() = this !is FaqLink.Setting || button

@Immutable
class FaqItem(
    /** Постоянный id: по нему поиск открывает вопрос, а сайт ставит якорь. */
    val id: String,
    @StringRes val question: Int,
    @StringRes val answer: Int,
    val links: List<FaqLink> = emptyList()
)

@Immutable
class FaqSection(@StringRes val title: Int, val items: List<FaqItem>)

object Faq {

    val sections: List<FaqSection> = listOf(
        FaqSection(
            R.string.faq_section_start,
            listOf(
                FaqItem(
                    "default", R.string.faq_q_default, R.string.faq_a_default,
                    listOf(FaqLink.DefaultDialer, FaqLink.Setting("sys_default_apps"))
                ),
                FaqItem(
                    "internet", R.string.faq_q_internet, R.string.faq_a_internet,
                    listOf(FaqLink.Setting("carrier_info"))
                ),
                // 2.7.1: перенос «телефон на телефон» снова переносит данные (вариант «Б»
                // автора, политика 1.3); файл — для переноса без такого копирования
                FaqItem(
                    "transfer", R.string.faq_q_transfer, R.string.faq_a_transfer,
                    listOf(FaqLink.Setting("backup_export"), FaqLink.Setting("backup_import", button = false))
                )
            )
        ),
        FaqSection(
            R.string.faq_section_lists,
            listOf(
                // 2.7.0: путь к «Отдельным значкам» — из пояснения настройки убрана подробность.
                // 2.9.2: ответ — про панель варианта «А» и её конструктор (было — переключатель 1.6.0)
                FaqItem(
                    "switch", R.string.faq_q_switch, R.string.faq_a_switch,
                    listOf(FaqLink.Setting("panel_slots"), FaqLink.Setting("section_icons"))
                ),
                FaqItem("search", R.string.faq_q_search, R.string.faq_a_search),
                // 1.6.2, отзыв в Google Play: «редактировать контакты и делать
                // их сортировку по фамилии»
                FaqItem(
                    "names", R.string.faq_q_names, R.string.faq_a_names,
                    listOf(FaqLink.Setting("contact_name_format"), FaqLink.Setting("contact_sort"))
                ),
                // 27.12.2026, форум: «зрение не очень, то, что есть, мелковато»
                FaqItem(
                    "vision", R.string.faq_q_vision, R.string.faq_a_vision,
                    listOf(
                        FaqLink.Setting("vision_mode"), FaqLink.Setting("font_scale"),
                        FaqLink.Setting("list_name_scale"), FaqLink.Setting("favourite_photo_scale")
                    )
                ),
                FaqItem("undo", R.string.faq_q_undo, R.string.faq_a_undo),
                FaqItem(
                    "spam", R.string.faq_q_spam, R.string.faq_a_spam,
                    listOf(FaqLink.Section(SettingsCategory.SPAM))
                )
            )
        ),
        FaqSection(
            R.string.faq_section_calls,
            listOf(
                FaqItem(
                    "slide", R.string.faq_q_slide, R.string.faq_a_slide,
                    listOf(FaqLink.Setting("answer_mode"))
                ),
                // 2.9.11: и «Карта по номеру» — правила по началу номера (комментарий не внутри
                // FaqItem: scripts/faq_site.py разбирает его регулярным выражением)
                FaqItem(
                    "sim", R.string.faq_q_sim, R.string.faq_a_sim,
                    listOf(FaqLink.Setting("remember_sim"), FaqLink.Setting("sim_labels"), FaqLink.Setting("sim_rules"))
                ),
                // 1.8.0: автодозвон, тихие часы, имя от оператора, памятка
                FaqItem(
                    "redial", R.string.faq_q_redial, R.string.faq_a_redial,
                    listOf(FaqLink.Setting("redial"))
                ),
                FaqItem(
                    "quiet", R.string.faq_q_quiet, R.string.faq_a_quiet,
                    listOf(FaqLink.Setting("quiet_hours"))
                ),
                // 2.7.0: пояснение «Авто-громкой связи» сокращено — условия работы теперь здесь
                FaqItem(
                    "speaker", R.string.faq_q_speaker, R.string.faq_a_speaker,
                    listOf(FaqLink.Setting("smart_speaker"))
                ),
                // 2.9.36: кнопка вызова поверх приложений (CallBubble) — где разрешение и когда её нет
                FaqItem(
                    "call_bubble", R.string.faq_q_call_bubble, R.string.faq_a_call_bubble,
                    listOf(FaqLink.Setting("call_bubble"))
                ),
                FaqItem("operator_name", R.string.faq_q_operator_name, R.string.faq_a_operator_name),
                FaqItem(
                    "scam", R.string.faq_q_scam, R.string.faq_a_scam,
                    listOf(FaqLink.Setting("scam_memo"))
                ),
                FaqItem(
                    "missed", R.string.faq_q_missed, R.string.faq_a_missed,
                    listOf(FaqLink.Setting("battery"))
                ),
                // 1.8.1: отзыв «при звонке не загорается экран» и проверка прошивок
                FaqItem(
                    "incoming", R.string.faq_q_incoming, R.string.faq_a_incoming,
                    listOf(FaqLink.Setting("incoming_screen"))
                ),
                FaqItem("recording", R.string.faq_q_recording, R.string.faq_a_recording)
            )
        ),
        // 2.0.0: SMS и MMS в диалере, коды из SMS
        FaqSection(
            R.string.faq_section_messages,
            listOf(
                // 2.1.0: «Писать SMS в диалере» убран — одна ссылка, на роль SMS
                FaqItem(
                    "sms", R.string.faq_q_sms, R.string.faq_a_sms,
                    listOf(FaqLink.Setting("sms_default_app"))
                ),
                FaqItem("codes", R.string.faq_q_codes, R.string.faq_a_codes),
                // 2.11.14: группы SMS (о них не знали) и сведения о человеке в журнале-беседе
                FaqItem("groups", R.string.faq_q_groups, R.string.faq_a_groups),
                FaqItem(
                    "conversation", R.string.faq_q_conversation, R.string.faq_a_conversation,
                    listOf(FaqLink.Setting("conversation_journal"))
                )
            )
        ),
        FaqSection(
            R.string.faq_section_about,
            listOf(
                FaqItem(
                    "work", R.string.faq_q_work, R.string.faq_a_work,
                    listOf(FaqLink.Document(LegalDocument.LICENSE), FaqLink.SourceCode)
                ),
                FaqItem(
                    "contact", R.string.faq_q_contact, R.string.faq_a_contact,
                    listOf(FaqLink.Mail, FaqLink.Setting("log_share"))
                )
            )
        )
    )

    /** Все вопросы по порядку. */
    val items: List<FaqItem> = sections.flatMap { it.items }

    fun byId(id: String?): FaqItem? = id?.let { wanted -> items.firstOrNull { it.id == wanted } }
}
