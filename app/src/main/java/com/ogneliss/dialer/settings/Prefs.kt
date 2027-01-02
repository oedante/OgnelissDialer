package com.ogneliss.dialer.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.ogneliss.dialer.call.AutoRedialMode
import com.ogneliss.dialer.call.QuietHours
import com.ogneliss.dialer.call.RedialPace
import com.ogneliss.dialer.data.ArchiveRules
import com.ogneliss.dialer.data.GroupingSettings
import com.ogneliss.dialer.data.NotesRetention
import com.ogneliss.dialer.data.PinnedContacts
import com.ogneliss.dialer.data.RuleTime
import com.ogneliss.dialer.log.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/*
 * 2.9.11: переносы настроек — до первого чтения, в одной записи с ними
 * (SwipeSimMigration: «SIM для действий свайпа» → «Позвонить с SIM 1/2»).
 */
private val Context.dataStore by preferencesDataStore(
    name = "ogneliss_prefs",
    produceMigrations = { listOf(SwipeSimMigration) }
)

/**
 * НАСТРОЙКИ ПРИЛОЖЕНИЯ.
 *
 * Назначение: постоянное хранение пользовательских настроек, переживающее
 * перезапуск приложения и перезагрузку устройства.
 *
 * ── Где и как хранится ─────────────────────────────────────────────────────
 * DataStore Preferences — файл в приватном каталоге приложения
 * (/data/data/com.ogneliss.dialer/files/datastore/). Записи атомарны:
 * при внезапном отключении питания файл не окажется наполовину записанным,
 * в отличие от SharedPreferences.
 *
 * ── Что здесь, а что в базе ────────────────────────────────────────────────
 * ЗДЕСЬ (DataStore): одиночные значения-переключатели — тема, язык, жесты,
 * пороги, флаги. Их мало, они читаются при каждом запуске целиком.
 *
 * В БАЗЕ (Room): всё, чего может быть много и что нужно искать —
 * заметки, метки, чёрный и белый списки, T9-индекс.
 * См. data/db/AppDatabase.kt.
 *
 * ── Восстановление после сбоя ──────────────────────────────────────────────
 * Если файл настроек повреждён, DataStore бросает IOException. Мы его
 * перехватываем и отдаём значения по умолчанию, чтобы приложение
 * запустилось, а не падало в цикле.
 */
@Singleton
class Prefs @Inject constructor(@ApplicationContext private val context: Context) : GroupingSettings {

    /**
     * Ключи хранения. Строковые константы — часть контракта совместимости:
     * переименование ключа равносильно сбросу настройки у пользователя.
     */
    private companion object {
        const val TAG = "Prefs"

        /**
         * Сколько дополнительных действий помещается в панель свайпа.
         * Больше трёх кнопок делают их уже комфортного размера,
         * и выбор превращается в прицеливание.
         */
        const val MAX_EXTRA_ACTIONS = 3
    }


    /**
     * Поток настроек с защитой от повреждённого файла.
     * Любая ошибка чтения → пустые настройки → значения по умолчанию.
     */
    private val data: Flow<Preferences> = context.dataStore.data
        .catch { error ->
            if (error is IOException) {
                Logger.e(TAG, "Файл настроек повреждён, применяю значения по умолчанию", error)
                emit(emptyPreferences())
            } else throw error
        }

    // ── Переключатели (2.9.14) ─────────────────────────────────────────────
    /*
     * Все переключатели настроек — по одному описанию (SwitchSetting): ключ,
     * умолчание, копия для приёмника SMS. Здесь только чтение и запись — своих
     * ключей, потоков и методов на каждый переключатель больше нет.
     */

    /*
     * Потоки — по одному на переключатель, созданные заранее: экраны собирают их
     * в Compose (collectAsStateWithLifecycle), и новый объект на каждый вызов
     * переподписывал бы сбор при каждой перерисовке. Так же было и раньше —
     * у каждого переключателя был свой val.
     */
    private val switchFlows: Map<SwitchSetting, Flow<Boolean>> =
        SwitchSetting.entries.associateWith { s -> data.map { s.read(it) } }

    /** Значение переключателя; до первой записи — умолчание из описания. Один и тот же поток. */
    fun flow(setting: SwitchSetting): Flow<Boolean> = switchFlows.getValue(setting)

    /** Все переключатели одним снимком — для SettingsState. */
    val switches: Flow<Map<SwitchSetting, Boolean>> = data.map { SwitchSetting.readAll(it) }

    /** Запись переключателя и, если есть, его копии (SwitchSetting.mirror). */
    suspend fun set(setting: SwitchSetting, value: Boolean) {
        edit(setting.key, value) { it[setting.prefKey] = value }
        setting.mirror?.invoke(context, value)
    }

    // ── Жесты ──────────────────────────────────────────────────────────────
    /**
     * ДОПОЛНИТЕЛЬНЫЕ ДЕЙСТВИЯ СВАЙПА.
     *
     * ── Зачем несколько действий на одну сторону ───────────────────────────
     * Написать человеку можно по-разному: SMS, WhatsApp, Max. Заставлять
     * выбирать одно на все случаи неправильно — нужное зависит от того,
     * кому пишешь.
     *
     * Основное действие срабатывает сразу при коротком свайпе.
     * Дополнительные появляются кнопками, если протянуть дальше:
     * быстрый путь остаётся быстрым, а выбор — доступным.
     *
     * Хранится строкой через запятую: набор небольшой и меняется редко,
     * заводить ради него таблицу избыточно.
     */
    val swipeRightExtra: Flow<List<SwipeAction>> = data.map { p ->
        parseActions(p[PrefsKeys.SWIPE_RIGHT_EXTRA])
    }

    val swipeLeftExtra: Flow<List<SwipeAction>> = data.map { p ->
        parseActions(p[PrefsKeys.SWIPE_LEFT_EXTRA])
    }

    /*
     * СВАЙПЫ РАЗДЕЛА «SMS» (2.1.0).
     *
     * Было: переписки брали свайпы журнала — вправо «Позвонить», влево
     * «SMS», и «SMS» по переписке открывал ту же переписку. Автор,
     * 07.11.2026: «свайпы должны быть „SMS“ и „удалить“, настраиваться
     * отдельно от журнала звонков». Стало: свои ключи, по умолчанию
     * вправо — «SMS» (открыть переписку), влево — «Удалить».
     */
    val smsSwipeRight: Flow<SwipeAction> =
        data.map { SwipeAction.from(it[PrefsKeys.SMS_SWIPE_RIGHT] ?: SwipeAction.SMS.key) }
    val smsSwipeLeft: Flow<SwipeAction> =
        data.map { SwipeAction.from(it[PrefsKeys.SMS_SWIPE_LEFT] ?: SwipeAction.DELETE_FROM_LOG.key) }
    val smsSwipeRightExtra: Flow<List<SwipeAction>> = data.map { parseActions(it[PrefsKeys.SMS_SWIPE_RIGHT_EXTRA]) }
    val smsSwipeLeftExtra: Flow<List<SwipeAction>> = data.map { parseActions(it[PrefsKeys.SMS_SWIPE_LEFT_EXTRA]) }

    suspend fun setSmsSwipeRight(v: SwipeAction) = edit("sms_swipe_right", v.key) { it[PrefsKeys.SMS_SWIPE_RIGHT] = v.key }
    suspend fun setSmsSwipeLeft(v: SwipeAction) = edit("sms_swipe_left", v.key) { it[PrefsKeys.SMS_SWIPE_LEFT] = v.key }
    suspend fun setSmsSwipeRightExtra(actions: List<SwipeAction>) =
        edit("sms_swipe_right_extra", actions.size) {
            it[PrefsKeys.SMS_SWIPE_RIGHT_EXTRA] = actions.joinToString(",") { a -> a.key }
        }
    suspend fun setSmsSwipeLeftExtra(actions: List<SwipeAction>) =
        edit("sms_swipe_left_extra", actions.size) {
            it[PrefsKeys.SMS_SWIPE_LEFT_EXTRA] = actions.joinToString(",") { a -> a.key }
        }

    /*
     * ЗАКРЕПЛЁННЫЕ ПЕРЕПИСКИ (2.1.0) — отдельно от закреплённых журнала
     * (автор: «нужна возможность закрепления в SMS, отдельное от журнала
     * звонков»). Храним адрес переписки в E.164 (или как есть у буквенных
     * отправителей, «Bank»), порядок — порядок закрепления.
     */
    val smsPinned: Flow<List<String>> = data.map { p ->
        p[PrefsKeys.SMS_PINNED]?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct().orEmpty()
    }

    suspend fun setSmsPinned(addresses: List<String>) =
        edit("sms_pinned", addresses.size) { it[PrefsKeys.SMS_PINNED] = addresses.joinToString("\n") }

    /*
     * АРХИВ (2.1.0) — правила в ArchiveRules. Было: только удалить; стало —
     * «В архив» из режима выбора журнала и SMS. Изменение — одним edit
     * (прочитать и записать внутри него): два быстрых нажатия «В архив»
     * подряд не должны терять первое, как при записи готового списка.
     */
    val smsArchived: Flow<Map<String, Long>> = data.map { ArchiveRules.parseSms(it[PrefsKeys.SMS_ARCHIVED]) }

    suspend fun updateSmsArchived(transform: (Map<String, Long>) -> Map<String, Long>) =
        edit("sms_archived", null) {
            it[PrefsKeys.SMS_ARCHIVED] = ArchiveRules.formatSms(transform(ArchiveRules.parseSms(it[PrefsKeys.SMS_ARCHIVED])))
        }

    /*
     * ГРУППЫ SMS (2.10.4, SmsGroups) — как чат: переписки нескольких абонентов одной
     * строкой списка. Изменение — одним edit, как архив: два быстрых изменения подряд
     * не теряют первое.
     */
    val smsGroups: Flow<List<com.ogneliss.dialer.sms.SmsGroup>> =
        data.map { com.ogneliss.dialer.sms.SmsGroups.parse(it[PrefsKeys.SMS_GROUPS]) }

    suspend fun updateSmsGroups(transform: (List<com.ogneliss.dialer.sms.SmsGroup>) -> List<com.ogneliss.dialer.sms.SmsGroup>) =
        edit("sms_groups", null) {
            it[PrefsKeys.SMS_GROUPS] = com.ogneliss.dialer.sms.SmsGroups.encode(
                transform(com.ogneliss.dialer.sms.SmsGroups.parse(it[PrefsKeys.SMS_GROUPS]))
            )
        }

    val callArchived: Flow<Set<Long>> = data.map { ArchiveRules.parseCallIds(it[PrefsKeys.CALL_ARCHIVED]) }

    suspend fun updateCallArchived(transform: (Set<Long>) -> Set<Long>) =
        edit("call_archived", null) {
            it[PrefsKeys.CALL_ARCHIVED] = ArchiveRules.formatCallIds(transform(ArchiveRules.parseCallIds(it[PrefsKeys.CALL_ARCHIVED])))
        }

    private fun parseActions(raw: String?): List<SwipeAction> =
        raw?.split(',')
            ?.mapNotNull { key -> SwipeAction.entries.firstOrNull { it.key == key.trim() } }
            ?.filter { it != SwipeAction.NONE }
            ?.distinct()
            ?.take(MAX_EXTRA_ACTIONS)
            .orEmpty()

    /**
     * НАСТРОЙКИ ЧУВСТВИТЕЛЬНОСТИ СВАЙПА.
     *
     * Собраны в один объект, а не в четыре отдельных потока: они всегда
     * читаются вместе, и раздельная подписка означала бы четыре
     * перерисовки списка вместо одной при сбросе к значениям
     * по умолчанию.
     */
    val swipeTuning: Flow<SwipeTuning> = data.map { p ->
        SwipeTuning(
            triggerDistanceDp = p[PrefsKeys.SWIPE_TRIGGER_DP]
                ?: SwipeTuning.DEFAULT_TRIGGER_DP,
            positionalThresholdPercent = p[PrefsKeys.SWIPE_POSITIONAL]
                ?: SwipeTuning.DEFAULT_POSITIONAL_PERCENT,
            velocityDpPerSecond = p[PrefsKeys.SWIPE_VELOCITY]
                ?: SwipeTuning.DEFAULT_VELOCITY_DP,
            requireHorizontalStart = p[PrefsKeys.SWIPE_HORIZONTAL_START]
                ?: SwipeTuning.DEFAULT_REQUIRE_HORIZONTAL
        )
    }

    val swipeRight: Flow<SwipeAction> =
        data.map { SwipeAction.from(it[PrefsKeys.SWIPE_RIGHT] ?: SwipeAction.CALL.key) }
    val swipeLeft: Flow<SwipeAction> =
        data.map { SwipeAction.from(it[PrefsKeys.SWIPE_LEFT] ?: SwipeAction.SMS.key) }

    // ── Оформление ─────────────────────────────────────────────────────────
    /*
     * Масштаба шрифта здесь нет намеренно: вся типографика задана в sp
     * и подчиняется системной настройке размера шрифта. Своя копия
     * этой настройки конфликтовала бы с системной, и пользователь
     * получал бы двойное увеличение.
     */
    /**
     * ВЫБРАННЫЙ ЯЗЫК ИНТЕРФЕЙСА.
     *
     * Хранится у нас, а не только в AppCompatDelegate: тот не является
     * состоянием Compose, и экран настроек не узнавал бы об изменении —
     * переключатель оставался бы на «Как в системе».
     *
     * Пустая строка означает «следовать за системой».
     */
    val language: Flow<String> = data.map { it[PrefsKeys.LANGUAGE].orEmpty() }

    val fakeCallNumber: Flow<String> = data.map { it[PrefsKeys.FAKE_CALL_NUMBER].orEmpty() }

    val fakeCallAt: Flow<Long> = data.map { it[PrefsKeys.FAKE_CALL_AT] ?: 0L }

    val simCache: Flow<String> = data.map { it[PrefsKeys.SIM_CACHE].orEmpty() }

    val carrierInfo: Flow<CarrierInfoMode> = data.map { p ->
        CarrierInfoMode.from(p[PrefsKeys.CARRIER_INFO])
    }

    val journalStyle: Flow<JournalStyle> = data.map { p ->
        JournalStyle.from(p[PrefsKeys.JOURNAL_STYLE])
    }

    /**
     * ЗАКРЕПЛЁННЫЕ НОМЕРА.
     *
     * Строкой через запятую: набор не больше пяти элементов и меняется
     * редко — заводить ради него таблицу в базе избыточно.
     *
     * Порядок в строке значим: он определяет порядок карточек наверху
     * журнала, и сортировать его нельзя.
     */
    val pinnedNumbers: Flow<List<String>> = data.map { p ->
        p[PrefsKeys.PINNED_NUMBERS]
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.take(PinnedContacts.MAX_PINNED)
            .orEmpty()
    }

    val theme: Flow<ThemeMode> = data.map { p ->
        runCatching { ThemeMode.valueOf(p[PrefsKeys.THEME] ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    /** Цветовая тема (1.8.4); не выбирали — «Малахит» (2.12.4, ThemePreset.from). */
    val themePreset: Flow<ThemePreset> = data.map { presetOf(it) }

    private fun presetOf(p: Preferences) =
        ThemePreset.from(p[PrefsKeys.THEME_PRESET], ownAccent = p[PrefsKeys.ACCENT_COLOR] != null)

    /** Свой акцент (1.9.0): ARGB; null — акцент цветовой темы. */
    val accentColor: Flow<Int?> = data.map { it[PrefsKeys.ACCENT_COLOR] }
    val cornerSize: Flow<CornerSize> = data.map { CornerSize.from(it[PrefsKeys.CORNER_SIZE]) }
    val listDensity: Flow<ListDensity> = data.map { ListDensity.from(it[PrefsKeys.LIST_DENSITY]) }
    /** Скорость анимаций (2.12.4): в Motion её кладёт OgnelissApp. */
    val animationSpeed: Flow<AnimationSpeed> = data.map { AnimationSpeed.from(it[PrefsKeys.ANIMATION_SPEED]) }
    val uiFont: Flow<UiFont> = data.map { UiFont.from(it[PrefsKeys.UI_FONT]) }
    /** Файл шрифта (2.11.13, UiFont.PHONE и FILE); null — не выбирали. */
    val uiFontFile: Flow<String?> = data.map { it[PrefsKeys.UI_FONT_FILE] }

    /** Тема целиком (1.9.0): одно чтение хранилища на все четыре значения. */
    val themeLook: Flow<ThemeLook> = data.map {
        ThemeLook(
            preset = presetOf(it),
            accent = it[PrefsKeys.ACCENT_COLOR],
            corners = CornerSize.from(it[PrefsKeys.CORNER_SIZE]),
            font = UiFont.from(it[PrefsKeys.UI_FONT]),
            fontFile = it[PrefsKeys.UI_FONT_FILE]
        )
    }.distinctUntilChanged()
    /** По умолчанию false: динамический цвет системы перекрасил бы бренд. */

    /**
     * Отметки своего фона экрана вызова (2.7.4): входящие и исходящие.
     * Время сохранения снимка; 0 — снимка нет. Меняется при каждой замене,
     * поэтому открытый экран вызова перечитывает файл.
     */
    val callBgIncoming: Flow<Long> = data.map { it[PrefsKeys.CALL_BG_INCOMING] ?: 0L }
    val callBgOutgoing: Flow<Long> = data.map { it[PrefsKeys.CALL_BG_OUTGOING] ?: 0L }
    val avatarNoPhoto: Flow<Long> = data.map { it[PrefsKeys.AVATAR_NO_PHOTO] ?: 0L }
    val avatarUnknown: Flow<Long> = data.map { it[PrefsKeys.AVATAR_UNKNOWN] ?: 0L }
    val avatarScope: Flow<AvatarScope> = data.map { AvatarScope.from(it[PrefsKeys.AVATAR_SCOPE]) }

    /** Масштаб интерфейса (1.5.6): по умолчанию 90 % с 1.8.0 (было «Авто») — разбор в ui/theme/UiScale.kt. */
    val uiScale: Flow<UiScale> = data.map { UiScale.from(it[PrefsKeys.UI_SCALE]) }

    /**
     * ПОДСКАЗКА О СВАЙПАХ — ОДИН РАЗ (2.2.2).
     *
     * Форум, 12.11.2026: «не знал про свайп, я видел, что плашки двигаются,
     * но для чего, не понял, а там дальше чуть надо выдвинуть и отпустить».
     * Автор: «наверное, надо краткое обучение добавить. Я ради свайпов
     * и делал приложение». Полоса над журналом — пока человек не нажмёт
     * «Понятно» или не выполнит первый свайп; сброс настроек её возвращает.
     */
    val swipeHintDone: Flow<Boolean> = data.map { it[PrefsKeys.SWIPE_HINT_DONE] ?: false }

    suspend fun setSwipeHintDone() = edit("swipe_hint_done", true) { it[PrefsKeys.SWIPE_HINT_DONE] = true }

    /**
     * Подсказка об удержании строки журнала показана (2.11.14) — следующая после подсказки
     * о свайпах и не в тот же раз. Уходит по «Понятно» и после первого долгого нажатия.
     */
    val holdHintDone: Flow<Boolean> = data.map { it[PrefsKeys.HOLD_HINT_DONE] ?: false }

    suspend fun setHoldHintDone() = edit("hold_hint_done", true) { it[PrefsKeys.HOLD_HINT_DONE] = true }

    /** Размер шрифта (2.2.1): множитель поверх системного, 0,8…1,6. */
    val fontScale: Flow<Float> = data.map { FontScale.clamp(it[PrefsKeys.FONT_SCALE] ?: FontScale.DEFAULT) }
    val smsTextScale: Flow<Float> = data.map { FontScale.clamp(it[PrefsKeys.SMS_TEXT_SCALE] ?: FontScale.DEFAULT) }

    /** Недавние смайлы панели строки ввода (2.11.6, EmojiCatalog): последний выбранный — первым. */
    val recentEmoji: Flow<List<String>> = data.map { p ->
        p[PrefsKeys.EMOJI_RECENT]?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
    }.distinctUntilChanged()

    /** Выбранный смайл — первым в недавних; без повторов, не больше EmojiCatalog.RECENT_MAX. */
    suspend fun addRecentEmoji(emoji: String) = edit("emoji_recent", emoji) { p ->
        val now = p[PrefsKeys.EMOJI_RECENT]?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
        p[PrefsKeys.EMOJI_RECENT] = com.ogneliss.dialer.ui.conversation.EmojiEditing.pushRecent(now, emoji).joinToString(" ")
    }
    val dialpadHeight: Flow<Float> = data.map { DialpadHeight.clamp(it[PrefsKeys.DIALPAD_HEIGHT] ?: DialpadHeight.DEFAULT) }
    /** Размер имён и фото в списках (2.10.3): разбор у ListNameScale. */
    val listNameScale: Flow<Float> = data.map { FontScale.clamp(it[PrefsKeys.LIST_NAME_SCALE] ?: FontScale.DEFAULT) }
    val listPhotoScale: Flow<Float> = data.map { FontScale.clamp(it[PrefsKeys.LIST_PHOTO_SCALE] ?: FontScale.DEFAULT) }
    val favouritePhotoScale: Flow<Float> =
        data.map { FavouritePhotoScale.clamp(it[PrefsKeys.FAVOURITE_PHOTO_SCALE] ?: FavouritePhotoScale.DEFAULT) }

    /** Фото звонящего на экране вызова (1.5.5): разбор в CallPhotoStyle. */
    val callPhotoStyle: Flow<CallPhotoStyle> = data.map { CallPhotoStyle.from(it[PrefsKeys.CALL_PHOTO_STYLE]) }

    /**
     * Облик живого фона вызова (2.9.5). Не выбирали — по теме приложения: у «Малахита» свой
     * (2.12.4), у остальных и с цветами из обоев — прежний, «Стекло и свет» (THEME).
     */
    val callAmbientStyle: Flow<com.ogneliss.dialer.call.AmbientStyle> = data.map { prefs ->
        com.ogneliss.dialer.call.AmbientStyle.entries.firstOrNull { it.name == prefs[PrefsKeys.CALL_AMBIENT_STYLE] }
            ?: com.ogneliss.dialer.call.AmbientStyle.defaultFor(
                presetOf(prefs), SwitchSetting.DYNAMIC_COLOR.read(prefs)
            )
    }

    suspend fun setCallAmbientStyle(v: com.ogneliss.dialer.call.AmbientStyle) =
        edit("call_ambient_style", v.name) { it[PrefsKeys.CALL_AMBIENT_STYLE] = v.name }

    /** Правила защиты от спама — для какой SIM (2.9.8): разбор в SpamSimScope; по умолчанию — для всех. */
    val spamSimScope: Flow<com.ogneliss.dialer.call.SpamSimScope> =
        data.map { com.ogneliss.dialer.call.SpamSimScope.from(it[PrefsKeys.SPAM_SIM_SCOPE]) }

    suspend fun setSpamSimScope(v: com.ogneliss.dialer.call.SpamSimScope) =
        edit("spam_sim_scope", v.name) { it[PrefsKeys.SPAM_SIM_SCOPE] = v.name }

    /**
     * Свои правила SIM 2 (2.9.12, SpamSimScope.SEPARATE). Пока правило не меняли —
     * значение общего: включив «Свои для каждой SIM», человек начинает с того же
     * набора и меняет только то, что у второй карты иначе.
     */
    val spamSim2Rules: Flow<com.ogneliss.dialer.call.SpamPolicy.Settings> = data.map { p ->
        com.ogneliss.dialer.call.SpamPolicy.Settings(
            blockHidden = p[PrefsKeys.SPAM_SIM2_HIDDEN] ?: SwitchSetting.BLOCK_HIDDEN.read(p),
            blockNotInContacts = p[PrefsKeys.SPAM_SIM2_NOT_IN_CONTACTS] ?: SwitchSetting.BLOCK_NOT_IN_CONTACTS.read(p),
            blockTaggedSpam = p[PrefsKeys.SPAM_SIM2_TAGGED] ?: SwitchSetting.BLOCK_TAGGED_SPAM.read(p),
            quietHours = QuietHours.from(p[PrefsKeys.SPAM_SIM2_QUIET] ?: p[PrefsKeys.QUIET_HOURS]),
            // 2.11.5: своё время — оба конца разом, свои или общие (пишутся всегда вместе)
            quietCustom = if (p[PrefsKeys.SPAM_SIM2_QUIET_FROM] != null) {
                QuietHours.customOf(p[PrefsKeys.SPAM_SIM2_QUIET_FROM], p[PrefsKeys.SPAM_SIM2_QUIET_TO])
            } else {
                QuietHours.customOf(p[PrefsKeys.QUIET_FROM], p[PrefsKeys.QUIET_TO])
            }
        )
    }.distinctUntilChanged()

    suspend fun setSpamSim2BlockHidden(v: Boolean) =
        edit("spam_sim2_block_hidden", v) { it[PrefsKeys.SPAM_SIM2_HIDDEN] = v }
    suspend fun setSpamSim2BlockNotInContacts(v: Boolean) =
        edit("spam_sim2_block_not_in_contacts", v) { it[PrefsKeys.SPAM_SIM2_NOT_IN_CONTACTS] = v }
    suspend fun setSpamSim2BlockTagged(v: Boolean) =
        edit("spam_sim2_block_tagged_spam", v) { it[PrefsKeys.SPAM_SIM2_TAGGED] = v }
    suspend fun setSpamSim2QuietHours(v: QuietHours) =
        edit("spam_sim2_quiet_hours", v.name) { it[PrefsKeys.SPAM_SIM2_QUIET] = v.name }

    /** Своё время тихих часов SIM 2 (2.11.5): промежуток и вариант «Своё время» — одной записью. */
    suspend fun setSpamSim2QuietCustom(t: RuleTime) =
        edit("spam_sim2_quiet_hours", "${QuietHours.CUSTOM.name} ${t.fromMinute}–${t.toMinute}") {
            it[PrefsKeys.SPAM_SIM2_QUIET_FROM] = t.fromMinute
            it[PrefsKeys.SPAM_SIM2_QUIET_TO] = t.toMinute
            it[PrefsKeys.SPAM_SIM2_QUIET] = QuietHours.CUSTOM.name
        }

    /** Размер портрета на экране вызова (1.5.7): разбор в CallPhotoSize. */
    val callPhotoSize: Flow<CallPhotoSize> = data.map { CallPhotoSize.from(it[PrefsKeys.CALL_PHOTO_SIZE]) }

    /** Ответ на вызов (1.5.8): разбор в AnswerMode. */
    val answerMode: Flow<AnswerMode> = data.map { AnswerMode.from(it[PrefsKeys.ANSWER_MODE]) }

    /** Форма значков-виджетов «SMS» и «Контакты» (2.1.3): разбор в WidgetShape. */
    val widgetShape: Flow<WidgetShape> = data.map { WidgetShape.from(it[PrefsKeys.WIDGET_SHAPE]) }

    /** Что открывать при запуске значком (2.7.0): по умолчанию журнал. Разбор — StartSection. */
    val startSection: Flow<StartChoice> = data.map { StartChoice.from(it[PrefsKeys.START_SECTION]) }

    /** Последний открытый главный раздел (маршрут) или null, пока не запоминали (2.7.0). */
    val lastSection: Flow<String?> = data.map { it[PrefsKeys.LAST_SECTION] }

    /** Как показывать имя контакта (1.6.2): разбор в ContactNameFormat. */
    val contactNameFormat: Flow<ContactNameFormat> =
        data.map { ContactNameFormat.from(it[PrefsKeys.CONTACT_NAME_FORMAT]) }

    /** Порядок списка контактов (1.6.2): разбор в ContactSort. */
    val contactSort: Flow<ContactSort> = data.map { ContactSort.from(it[PrefsKeys.CONTACT_SORT]) }

    /**
     * ОТБОР КОНТАКТОВ ХРАНИТСЯ (2.11.10; форум: «почему-то эпизодически слетает
     * фильтр»). Было (2.2.2–2.11.9): «Все», «Избранные», «Часто»… жили, пока экран
     * контактов в памяти, — карточка контакта, другой раздел, закрытое свайпом
     * приложение сбрасывали отбор на «Все», и снаружи это выглядело случайным.
     * Скрытые книги хранились и раньше (hiddenContactBooks). Стало: отбор — тоже
     * здесь, до смены рукой; заголовок раздела и число на «Фильтрах» показывают,
     * что он включён. Выбор контакта для закрепления — свой отбор, с «Все».
     */
    val contactFilter: Flow<com.ogneliss.dialer.data.ContactFilter> =
        data.map { com.ogneliss.dialer.data.ContactFilter.from(it[PrefsKeys.CONTACT_FILTER]) }

    /**
     * Аккаунт, в который человек сохранил последний новый контакт (1.7.0):
     * в редакторе он стоит первым. Пусто — ещё не выбирали.
     */
    val contactAccount: Flow<String> = data.map { it[PrefsKeys.CONTACT_ACCOUNT].orEmpty() }

    /**
     * По умолчанию CONSECUTIVE — так работают штатные диалеры,
     * и журнал читается как хронологическая лента. Режим BY_CONTACT
     * меняет смысл экрана на «список людей», это осознанный выбор.
     */
    override val groupingMode: Flow<GroupingMode> = data.map { p ->
        /*
         * По умолчанию объединяем ВСЕ вызовы абонента.
         *
         * Прежнее умолчание «подряд идущие» показывало одного человека
         * несколькими карточками: позвонил утром, потом кто-то другой,
         * потом он же вечером — три записи вместо одной. Журнал из-за
         * этого выглядел длиннее, чем есть, и найти нужного человека
         * было труднее.
         *
         * Режим «подряд идущие» остаётся в настройках: он полезен, когда
         * важна последовательность событий, а не итог общения.
         */
        runCatching { GroupingMode.valueOf(p[PrefsKeys.GROUPING_MODE] ?: GroupingMode.BY_CONTACT.name) }
            .getOrDefault(GroupingMode.BY_CONTACT)
    }
    val sortOrder: Flow<SortOrder> = data.map { p ->
        runCatching { SortOrder.valueOf(p[PrefsKeys.SORT_ORDER] ?: SortOrder.RELEVANCE.name) }
            .getOrDefault(SortOrder.RELEVANCE)
    }
    /** -1 означает «спрашивать» или «использовать системную SIM по умолчанию». */
    val defaultSim: Flow<Int> = data.map { it[PrefsKeys.DEFAULT_SIM] ?: -1 }

    /** Карта для звонков и SMS (2.9.1): тот же ключ default_sim, разбор у OutgoingSim. */
    val outgoingSim: Flow<OutgoingSim> = defaultSim.map { OutgoingSim.fromSlot(it) }

    /** «Карта по номеру» (2.9.11): правила выбора SIM по началу номера, разбор у SimRules. */
    val simRules: Flow<List<SimRule>> = data.map { SimRules.parse(it[PrefsKeys.SIM_RULES]) }.distinctUntilChanged()

    /**
     * Имена слотов SIM, заданные пользователем.
     * Пустая строка означает «использовать системное имя».
     * Ключ карты — ИНДЕКС СЛОТА, а не номер телефона: номер может
     * отсутствовать в карте, слот есть всегда.
     */
    val simLabels: Flow<Map<Int, String>> = data.map { p ->
        buildMap {
            p[PrefsKeys.SIM_LABEL_1]?.takeIf { it.isNotBlank() }?.let { put(0, it) }
            p[PrefsKeys.SIM_LABEL_2]?.takeIf { it.isNotBlank() }?.let { put(1, it) }
        }
    }

    /**
     * Цвета карт по слоту (2.11.10, SimFill): в карте только выбранные — AUTO не хранится,
     * у такой карты прежняя палитра.
     */
    val simFills: Flow<Map<Int, SimFill>> = data.map { p ->
        buildMap {
            SimFill.from(p[PrefsKeys.SIM_FILL_1]).takeIf { it != SimFill.AUTO }?.let { put(0, it) }
            SimFill.from(p[PrefsKeys.SIM_FILL_2]).takeIf { it != SimFill.AUTO }?.let { put(1, it) }
        }
    }.distinctUntilChanged()

    /**
     * Автодозвон (1.8.0). По умолчанию — «Предлагать»: экран после «занято»
     * спрашивает, а без согласия ничего не набирается. Разбор — RedialPolicy.
     */
    val autoRedialMode: Flow<AutoRedialMode> = data.map { AutoRedialMode.from(it[PrefsKeys.AUTO_REDIAL]) }

    /** Сколько раз и как часто повторять (1.8.0): по умолчанию 5 раз через 10 с. */
    val autoRedialPace: Flow<RedialPace> = data.map { RedialPace.from(it[PrefsKeys.AUTO_REDIAL_PACE]) }

    /** Места нижней панели (2.9.2): строка PanelSlots; null — порядок по роли SMS. */
    val panelSlots: Flow<String?> = data.map { it[PrefsKeys.PANEL_SLOTS] }

    suspend fun setPanelSlots(v: List<PanelSlot>) = edit("panel_slots", PanelSlots.encode(v)) {
        keepOwnPanelSlots(it)
        it[PrefsKeys.PANEL_SLOTS] = PanelSlots.encode(v)
    }

    suspend fun resetPanelSlots() = edit("panel_slots", "по умолчанию") {
        keepOwnPanelSlots(it)
        it.remove(PrefsKeys.PANEL_SLOTS)
    }

    /** «Моя раскладка» (2.12.4): последняя своя — и после закрытия приложения. */
    val panelSlotsOwn: Flow<String?> = data.map { it[PrefsKeys.PANEL_SLOTS_OWN] }

    private fun keepOwnPanelSlots(p: androidx.datastore.preferences.core.MutablePreferences) {
        val current = PanelSlots.parse(p[PrefsKeys.PANEL_SLOTS]) ?: return
        if (!PanelSlots.isPreset(current)) p[PrefsKeys.PANEL_SLOTS_OWN] = PanelSlots.encode(current)
    }

    /**
     * «Инструменты» меню (2.9.3, автор: «давай сделаем их настраиваемыми, как сейчас
     * раздел папок; по умолчанию всё включено, но пользователь может выключить
     * ненужное»): строка FolderOrder; null — всё и по порядку MenuTool.
     */
    val menuTools: Flow<String?> = data.map { it[PrefsKeys.MENU_TOOLS] }

    suspend fun setMenuTools(v: String) = edit("menu_tools", "…") { it[PrefsKeys.MENU_TOOLS] = v }

    /**
     * Колонка справа (2.9.9, автор: «боковую панель тоже желательно настраивать —
     * порядок, отображение»): строка FolderOrder; null — всё и по порядку RailItem.
     */
    val railItems: Flow<String?> = data.map { it[PrefsKeys.RAIL_ITEMS] }

    suspend fun setRailItems(v: String) = edit("rail_items", "…") { it[PrefsKeys.RAIL_ITEMS] = v }

    /** Текст SMS в уведомлениях скрыт (2.9.1). По умолчанию — нет, текст виден. */
    /** Текст SMS в уведомлениях (2.9.12): выбор, а не выбран — прежний переключатель 2.9.1. */
    val smsTextMode: Flow<com.ogneliss.dialer.sms.SmsTextMode> = data.map {
        com.ogneliss.dialer.sms.SmsTextMode.resolve(it[PrefsKeys.SMS_TEXT_MODE], it[PrefsKeys.SMS_HIDE_TEXT])
    }

    /** Отмена отправки SMS (2.2.0): по умолчанию 5 секунд. */
    val smsUndoSend: Flow<UndoSend> = data.map { UndoSend.from(it[PrefsKeys.SMS_UNDO_SEND]) }

    /** Автоудаление кодов (2.2.0): по умолчанию выключено — удаление без спроса. */
    val smsOtpCleanup: Flow<OtpCleanup> = data.map { OtpCleanup.from(it[PrefsKeys.SMS_OTP_CLEANUP]) }

    /** Папки SMS (2.2.0): порядок и видимость строкой, разбор — SmsFolders. */
    val smsFolders: Flow<String?> = data.map { it[PrefsKeys.SMS_FOLDERS] }

    /**
     * ВХОДЯЩИЙ ПЛАШКОЙ СВЕРХУ (2.1.0). Включено — пока телефон
     * разблокирован и экран горит, входящий — плашкой с фото, «Ответить»
     * и «Отклонить» поверх того, чем человек занят (OgnelissInCallService).
     * Выключено — входящий всегда открывает экран вызова на весь экран.
     *
     * По умолчанию ВКЛЮЧЕНО (автор, 08.11.2026, после вопроса тестировщика):
     * так ведут себя стандартные звонилки. Где плашка может не всплыть или
     * не продержаться (IncomingScreen.bannerSafe) — экран вызова целиком
     * и при включённой настройке.
     */

    /**
     * СРОК ЖИЗНИ ЗАМЕТОК.
     *
     * По умолчанию не удалять: заметка — то, что человек написал сам,
     * и стирать её без спроса нельзя. Настройка для тех, у кого заметок
     * накопилось столько, что они мешают поиску.
     */
    val notesRetention: Flow<NotesRetention.Period> = data.map { p ->
        NotesRetention.Period.from(p[PrefsKeys.NOTES_RETENTION])
    }

    /**
     * Чьи заметки чистить.
     *
     * По умолчанию только номера вне книги: заметка о человеке
     * из контактов относится к живой связи, а не к разовому делу.
     */
    val notesRetentionScope: Flow<NotesRetention.Scope> = data.map { p ->
        NotesRetention.Scope.from(p[PrefsKeys.NOTES_RETENTION_SCOPE])
    }

    /** Ежемесячный аудит забытых контактов. */

    /**
     * ПРИНЯТАЯ РЕДАКЦИЯ ДОКУМЕНТОВ.
     *
     * ── Почему версия, а не булев флаг ─────────────────────────────────────
     * Документы меняются. Флаг «согласился» означал бы, что человек принял
     * условия, которых мог не видеть: обновили политику — а согласие
     * осталось от прежней редакции.
     *
     * Номер версии позволяет спросить заново именно тогда, когда условия
     * изменились существенно, и не дёргать людей при исправлении опечаток.
     */
    val consentVersion: Flow<Int> = data.map { it[PrefsKeys.CONSENT_VERSION] ?: 0 }

    // ── Экран после звонка ─────────────────────────────────────────────────

    /** Тихие часы для незнакомых (1.8.0). Выключены по умолчанию: правило для тех, кто его выбрал. */
    val quietHours: Flow<QuietHours> = data.map { QuietHours.from(it[PrefsKeys.QUIET_HOURS]) }
    /** Своё время тихих часов (2.11.5, QuietHours.CUSTOM); не выбирали — с 22:00 до 07:00. */
    val quietCustom: Flow<RuleTime> = data.map { QuietHours.customOf(it[PrefsKeys.QUIET_FROM], it[PrefsKeys.QUIET_TO]) }
        .distinctUntilChanged()
    /** Эвристическая автоблокировка. ВЫКЛЮЧЕНА по умолчанию: ложное
     *  срабатывание вредит сильнее, чем пропущенный спам. */
    /** Порог 0..100. Высокий по умолчанию — консервативно. */
    /** Идентификаторы явно разрешённых внешних определителей. Пусто = все выключены. */
    val externalLookupIds: Flow<Set<String>> =
        data.map { it[PrefsKeys.EXTERNAL_LOOKUP_IDS] ?: emptySet() }

    // ── Служебное ──────────────────────────────────────────────────────────
    val onboardingDone: Flow<Boolean> = data.map { it[PrefsKeys.ONBOARDING_DONE] ?: false }

    /**
     * СОБСТВЕННЫЙ НОМЕР.
     *
     * Пустая строка означает «не указан» — и это обычное состояние,
     * а не сбой: телефон свой номер знает далеко не всегда. Оператор
     * записывает его на SIM-карту по желанию, и многие не записывают.
     *
     * Нужен, чтобы поделиться своей карточкой.
     */
    val ownNumber: Flow<String> = data.map { it[PrefsKeys.OWN_NUMBER].orEmpty() }

    // ── Сеттеры ────────────────────────────────────────────────────────────
    suspend fun setSwipeRightExtra(actions: List<SwipeAction>) =
        edit("swipe_right_extra", actions.size) {
            it[PrefsKeys.SWIPE_RIGHT_EXTRA] = actions.joinToString(",") { a -> a.key }
        }

    suspend fun setSwipeLeftExtra(actions: List<SwipeAction>) =
        edit("swipe_left_extra", actions.size) {
            it[PrefsKeys.SWIPE_LEFT_EXTRA] = actions.joinToString(",") { a -> a.key }
        }

    suspend fun setSwipeTuning(tuning: SwipeTuning) =
        edit("swipe_tuning", tuning.triggerDistanceDp) {
            it[PrefsKeys.SWIPE_TRIGGER_DP] = tuning.triggerDistanceDp
            it[PrefsKeys.SWIPE_POSITIONAL] = tuning.positionalThresholdPercent
            it[PrefsKeys.SWIPE_VELOCITY] = tuning.velocityDpPerSecond
            it[PrefsKeys.SWIPE_HORIZONTAL_START] = tuning.requireHorizontalStart
        }

    /**
     * Сброс параметров свайпа.
     *
     * Ключи удаляются, а не перезаписываются значениями по умолчанию:
     * так настройка снова следует за кодом. Если значения по умолчанию
     * изменятся в следующей версии, пользователь получит новые,
     * а не замороженные старые.
     */
    suspend fun resetSwipeTuning() = edit("swipe_tuning_reset", true) {
        it.remove(PrefsKeys.SWIPE_TRIGGER_DP)
        it.remove(PrefsKeys.SWIPE_POSITIONAL)
        it.remove(PrefsKeys.SWIPE_VELOCITY)
        it.remove(PrefsKeys.SWIPE_HORIZONTAL_START)
    }

    suspend fun setSwipeRight(v: SwipeAction) = edit("swipe_right", v.key) { it[PrefsKeys.SWIPE_RIGHT] = v.key }
    suspend fun setSwipeLeft(v: SwipeAction) = edit("swipe_left", v.key) { it[PrefsKeys.SWIPE_LEFT] = v.key }
    suspend fun setPinnedNumbers(numbers: List<String>) {
        edit("pinned_numbers", numbers.size) {
            it[PrefsKeys.PINNED_NUMBERS] = numbers.joinToString(",")
        }
        // Виджет «Закреплённые» (2.2.0) — сразу с новым списком
        com.ogneliss.dialer.widget.PinnedWidget.update(context)
    }

    suspend fun setSimCache(json: String) =
        edit("sim_cache", "…") { it[PrefsKeys.SIM_CACHE] = json }

    suspend fun setFakeCallAt(at: Long) =
        edit("fake_call_at", at) { it[PrefsKeys.FAKE_CALL_AT] = at }

    suspend fun setFakeCallNumber(number: String) =
        edit("fake_call_number", Logger.mask(number)) { it[PrefsKeys.FAKE_CALL_NUMBER] = number }

    suspend fun setCarrierInfo(mode: CarrierInfoMode) =
        edit("carrier_info", mode.name) { it[PrefsKeys.CARRIER_INFO] = mode.name }

    suspend fun setJournalStyle(style: JournalStyle) =
        edit("journal_style", style.name) { it[PrefsKeys.JOURNAL_STYLE] = style.name }

    suspend fun setLanguage(tag: String) =
        edit("language", tag) { it[PrefsKeys.LANGUAGE] = tag }

    suspend fun setTheme(v: ThemeMode) = edit("theme", v.name) { it[PrefsKeys.THEME] = v.name }
    suspend fun setThemePreset(v: ThemePreset) =
        edit("theme_preset", v.name) { it[PrefsKeys.THEME_PRESET] = v.name }
    /** null — акцент цветовой темы: ключ удаляется. */
    suspend fun setAccentColor(v: Int?) = edit("accent_color", v?.let { Integer.toHexString(it) }) {
        if (v == null) {
            it.remove(PrefsKeys.ACCENT_COLOR)
        } else {
            it[PrefsKeys.ACCENT_COLOR] = v
        }
    }
    suspend fun setCornerSize(v: CornerSize) = edit("corner_size", v.name) { it[PrefsKeys.CORNER_SIZE] = v.name }
    suspend fun setAnimationSpeed(v: AnimationSpeed) = edit("animation_speed", v.name) { it[PrefsKeys.ANIMATION_SPEED] = v.name }
    suspend fun setListDensity(v: ListDensity) = edit("list_density", v.name) { it[PrefsKeys.LIST_DENSITY] = v.name }
    suspend fun setUiFont(v: UiFont) = edit("ui_font", v.name) { it[PrefsKeys.UI_FONT] = v.name }

    /** Шрифт телефона или свой файл (2.11.13): вариант и путь — одной записью. */
    suspend fun setUiFontFile(v: UiFont, path: String) = edit("ui_font_file", v.name) {
        it[PrefsKeys.UI_FONT] = v.name
        it[PrefsKeys.UI_FONT_FILE] = path
    }
    suspend fun setCallBgIncoming(mark: Long) =
        edit("call_bg_incoming", mark) { it[PrefsKeys.CALL_BG_INCOMING] = mark }
    suspend fun setCallBgOutgoing(mark: Long) =
        edit("call_bg_outgoing", mark) { it[PrefsKeys.CALL_BG_OUTGOING] = mark }
    suspend fun setAvatarNoPhoto(mark: Long) =
        edit("avatar_no_photo", mark) { it[PrefsKeys.AVATAR_NO_PHOTO] = mark }
    suspend fun setAvatarUnknown(mark: Long) =
        edit("avatar_unknown", mark) { it[PrefsKeys.AVATAR_UNKNOWN] = mark }
    suspend fun setAvatarScope(v: AvatarScope) =
        edit("avatar_scope", v.name) { it[PrefsKeys.AVATAR_SCOPE] = v.name }
    suspend fun setFontScale(v: Float) =
        edit("font_scale", v) { it[PrefsKeys.FONT_SCALE] = FontScale.clamp(v) }
    suspend fun setSmsTextScale(v: Float) =
        edit("sms_text_scale", v) { it[PrefsKeys.SMS_TEXT_SCALE] = FontScale.clamp(v) }
    suspend fun setDialpadHeight(v: Float) =
        edit(DialpadHeight.KEY, v) { it[PrefsKeys.DIALPAD_HEIGHT] = DialpadHeight.clamp(v) }
    suspend fun setListNameScale(v: Float) =
        edit(ListNameScale.KEY, v) { it[PrefsKeys.LIST_NAME_SCALE] = FontScale.clamp(v) }
    suspend fun setListPhotoScale(v: Float) =
        edit(ListPhotoScale.KEY, v) { it[PrefsKeys.LIST_PHOTO_SCALE] = FontScale.clamp(v) }
    suspend fun setFavouritePhotoScale(v: Float) =
        edit(FavouritePhotoScale.KEY, v) { it[PrefsKeys.FAVOURITE_PHOTO_SCALE] = FavouritePhotoScale.clamp(v) }

    /** Режим для слабого зрения: все его значения — одной записью, экран меняется один раз (VisionMode). */
    suspend fun setVisionMode(on: Boolean, systemFont: Float, systemDark: Boolean) =
        edit(SwitchSetting.VISION_MODE.key, on) {
            if (on) VisionMode.enable(it, systemFont, systemDark) else VisionMode.disable(it)
        }
    suspend fun setUiScale(v: UiScale) =
        edit("ui_scale", v.name) { it[PrefsKeys.UI_SCALE] = v.name }
    suspend fun setCallPhotoStyle(v: CallPhotoStyle) =
        edit("call_photo_style", v.name) { it[PrefsKeys.CALL_PHOTO_STYLE] = v.name }
    suspend fun setCallPhotoSize(v: CallPhotoSize) =
        edit("call_photo_size", v.name) { it[PrefsKeys.CALL_PHOTO_SIZE] = v.name }
    suspend fun setAnswerMode(v: AnswerMode) =
        edit("answer_mode", v.name) { it[PrefsKeys.ANSWER_MODE] = v.name }
    suspend fun setWidgetShape(v: WidgetShape) =
        edit("widget_shape", v.name) { it[PrefsKeys.WIDGET_SHAPE] = v.name }
    suspend fun setStartSection(v: StartChoice) =
        edit("start_section", v.name) { it[PrefsKeys.START_SECTION] = v.name }
    suspend fun setLastSection(route: String) =
        edit("last_section", route) { it[PrefsKeys.LAST_SECTION] = route }
    suspend fun setContactNameFormat(v: ContactNameFormat) =
        edit("contact_name_format", v.name) { it[PrefsKeys.CONTACT_NAME_FORMAT] = v.name }
    suspend fun setContactSort(v: ContactSort) =
        edit("contact_sort", v.name) { it[PrefsKeys.CONTACT_SORT] = v.name }
    suspend fun setContactFilter(v: com.ogneliss.dialer.data.ContactFilter) =
        edit("contact_filter", v.name) { it[PrefsKeys.CONTACT_FILTER] = v.name }
    suspend fun setContactAccount(key: String) =
        edit("contact_account", "…") { it[PrefsKeys.CONTACT_ACCOUNT] = key }
    suspend fun setGroupingMode(v: GroupingMode) =
        edit("grouping_mode", v.name) { it[PrefsKeys.GROUPING_MODE] = v.name }
    suspend fun setSortOrder(v: SortOrder) = edit("sort_order", v.name) { it[PrefsKeys.SORT_ORDER] = v.name }
    suspend fun setDefaultSim(v: Int) = edit("default_sim", v) { it[PrefsKeys.DEFAULT_SIM] = v }
    suspend fun setOutgoingSim(v: OutgoingSim) = setDefaultSim(v.slot)

    /** В журнал — только число правил: маска бывает целым номером. */
    suspend fun setSimRules(rules: List<SimRule>) =
        edit("sim_rules", rules.size) { it[PrefsKeys.SIM_RULES] = SimRules.format(rules) }
    suspend fun setSimLabel(slotIndex: Int, label: String) = edit("sim_label", "…") {
        when (slotIndex) {
            0 -> it[PrefsKeys.SIM_LABEL_1] = label
            1 -> it[PrefsKeys.SIM_LABEL_2] = label
        }
    }

    suspend fun setSimFill(slotIndex: Int, fill: SimFill) = edit("sim_fill_${slotIndex + 1}", fill.name) {
        when (slotIndex) {
            0 -> it[PrefsKeys.SIM_FILL_1] = fill.name
            1 -> it[PrefsKeys.SIM_FILL_2] = fill.name
        }
    }

    suspend fun setAutoRedialMode(v: AutoRedialMode) =
        edit("auto_redial", v.name) { it[PrefsKeys.AUTO_REDIAL] = v.name }
    suspend fun setAutoRedialPace(v: RedialPace) =
        edit("auto_redial_pace", v.name) { it[PrefsKeys.AUTO_REDIAL_PACE] = v.name }

    // 2.9.1: копия в SmsSettings — уведомление собирает приёмник SMS, без DataStore
    suspend fun setSmsTextMode(v: com.ogneliss.dialer.sms.SmsTextMode) {
        edit("sms_text_mode", v.name) { it[PrefsKeys.SMS_TEXT_MODE] = v.name }
        // Копия для уведомлений — они строятся без корутин (SmsSettings)
        com.ogneliss.dialer.sms.SmsSettings.putString(context, com.ogneliss.dialer.sms.SmsSettings.KEY_TEXT_MODE, v.name)
    }
    // 2.2.0: копия в SmsSettings — для приёмника SMS и очереди без корутин
    suspend fun setSmsUndoSend(v: UndoSend) {
        edit("sms_undo_send", v.name) { it[PrefsKeys.SMS_UNDO_SEND] = v.name }
        com.ogneliss.dialer.sms.SmsSettings.putInt(context, com.ogneliss.dialer.sms.SmsSettings.KEY_UNDO_SECONDS, v.seconds)
    }
    suspend fun setSmsFolders(v: String) = edit("sms_folders", "…") { it[PrefsKeys.SMS_FOLDERS] = v }

    suspend fun setSmsOtpCleanup(v: OtpCleanup) {
        edit("sms_otp_cleanup", v.name) { it[PrefsKeys.SMS_OTP_CLEANUP] = v.name }
        com.ogneliss.dialer.sms.SmsSettings.putInt(context, com.ogneliss.dialer.sms.SmsSettings.KEY_OTP_HOURS, v.hours)
    }
    suspend fun setQuietHours(v: QuietHours) =
        edit("quiet_hours", v.name) { it[PrefsKeys.QUIET_HOURS] = v.name }

    /** Своё время тихих часов (2.11.5): промежуток и вариант «Своё время» — одной записью. */
    suspend fun setQuietCustom(t: RuleTime) =
        edit("quiet_hours", "${QuietHours.CUSTOM.name} ${t.fromMinute}–${t.toMinute}") {
            it[PrefsKeys.QUIET_FROM] = t.fromMinute
            it[PrefsKeys.QUIET_TO] = t.toMinute
            it[PrefsKeys.QUIET_HOURS] = QuietHours.CUSTOM.name
        }
    suspend fun setNotesRetention(v: NotesRetention.Period) =
        edit("notes_retention", v.name) { it[PrefsKeys.NOTES_RETENTION] = v.name }

    suspend fun setNotesRetentionScope(v: NotesRetention.Scope) =
        edit("notes_retention_scope", v.name) { it[PrefsKeys.NOTES_RETENTION_SCOPE] = v.name }

    suspend fun setConsentVersion(v: Int) =
        edit("consent_version", v) { it[PrefsKeys.CONSENT_VERSION] = v }

    /**
     * Скрытые адресные книги в контактах (2.9.36, ContactBooks): хранятся скрытые, а не
     * видимые — новая книга видна сразу. Ключи содержат адреса аккаунтов — в журнал
     * пишется только их число.
     */
    val hiddenContactBooks: Flow<Set<String>> =
        data.map { it[PrefsKeys.HIDDEN_CONTACT_BOOKS] ?: emptySet() }

    suspend fun setHiddenContactBooks(v: Set<String>) =
        edit("hidden_contact_books", v.size) { it[PrefsKeys.HIDDEN_CONTACT_BOOKS] = v }

    suspend fun setExternalLookupIds(v: Set<String>) =
        edit("external_lookup_ids", v.size) { it[PrefsKeys.EXTERNAL_LOOKUP_IDS] = v }
    suspend fun setOnboardingDone(v: Boolean) =
        edit("onboarding_done", v) { it[PrefsKeys.ONBOARDING_DONE] = v }

    suspend fun setOwnNumber(value: String) =
        edit("own_number", Logger.mask(value)) { it[PrefsKeys.OWN_NUMBER] = value }

    /** Метка установки (2.7.1, DeviceTransfer): та же — в no_backup, который не переносится. */
    val installId: Flow<String?> = data.map { it[PrefsKeys.INSTALL_ID] }

    suspend fun setInstallId(id: String) = edit("install_id", "…") { it[PrefsKeys.INSTALL_ID] = id }

    /**
     * ПЕРЕНОС НА НОВЫЙ ТЕЛЕФОН (2.7.1, DeviceTransfer): убрать то, что
     * привязано к старому телефону, а не к человеку.
     * • sim_cache — сведения о SIM старого телефона;
     * • fake_call_at — псевдозвонок ставился будильником старого телефона,
     *   здесь будильника нет, а отметка «запланирован» осталась бы;
     * • call_archived — номера записей системного журнала (CallLog._ID):
     *   на новом телефоне у звонков другие номера, и в архив попали бы чужие.
     * Остальное — заметки, правила, настройки — человека, оно и переносится.
     */
    suspend fun forgetDeviceBound() = edit("device_bound", "убрано") {
        it.remove(PrefsKeys.SIM_CACHE)
        it.remove(PrefsKeys.FAKE_CALL_AT)
        it.remove(PrefsKeys.CALL_ARCHIVED)
    }

    /**
     * Сброс всех настроек к значениям по умолчанию. Заметки и списки — в базе, их это не касается.
     *
     * ДАННЫЕ ИЗ ЭТОГО ЖЕ ФАЙЛА ОСТАЮТСЯ (2.11.14, PrefsKeys.DATA). Было: стиралось всё хранилище —
     * вместе с группами SMS, архивом, закреплёнными, правилами и названиями SIM и согласием
     * с условиями, хотя окно обещало сохранить данные; после сброса приложение снова спрашивало
     * согласие и брало язык системы.
     *
     * [keepData] = false — стереть всё, как у нового приложения: только для тестов.
     */
    suspend fun resetAll(keepData: Boolean = true) {
        runCatching {
            context.dataStore.edit {
                /*
                 * «Отдельные значки» (2.9.4) не сбрасываются: настройка повторяет
                 * то, что хранит Android, а значки приложение само не убирает
                 * (SectionIcons.reconcile) — иначе переключатель показывал бы
                 * «выкл.» при значках в списке приложений.
                 */
                val icons = it[SwitchSetting.SECTION_ICONS.prefKey]
                if (keepData) {
                    it.asMap().keys.filter { key -> key.name !in PrefsKeys.DATA }.forEach { key -> it.remove(key) }
                } else {
                    it.clear()
                }
                if (icons != null) it[SwitchSetting.SECTION_ICONS.prefKey] = icons
            }
        }
            .onSuccess {
                Logger.i(TAG, "Настройки сброшены к значениям по умолчанию")
                // 2.7.4: отметки свои фоны вызова сброшены вместе с настройками —
                // файлы без отметки никому не нужны, убираем и их
                com.ogneliss.dialer.call.CallBackgrounds.Kind.entries.forEach {
                    com.ogneliss.dialer.call.CallBackgrounds.delete(context, it)
                }
                // Копия настроек SMS для мест без корутин (2.2.0) — тоже к умолчаниям,
                // иначе отмена отправки и автоудаление кодов остались бы прежними
                com.ogneliss.dialer.sms.SmsSettings.putInt(
                    context, com.ogneliss.dialer.sms.SmsSettings.KEY_UNDO_SECONDS, UndoSend.from(null).seconds
                )
                com.ogneliss.dialer.sms.SmsSettings.putInt(
                    context, com.ogneliss.dialer.sms.SmsSettings.KEY_OTP_HOURS, OtpCleanup.from(null).hours
                )
                // 2.8.6: и переключатели — отчёт о доставке (раньше оставался прежним)
                // и «Отключить уведомления SMS»: после сброса уведомления снова идут.
                // 2.9.14: все переключатели с копией — по их описанию (SwitchSetting.mirror)
                SwitchSetting.entries.forEach { s -> s.mirror?.invoke(context, s.default) }
                com.ogneliss.dialer.sms.SmsSettings.put(
                    context, com.ogneliss.dialer.sms.SmsSettings.KEY_HIDE_TEXT, false
                )
                com.ogneliss.dialer.sms.SmsSettings.putString(
                    context, com.ogneliss.dialer.sms.SmsSettings.KEY_TEXT_MODE, com.ogneliss.dialer.sms.SmsTextMode.SHOW.name
                )
            }
            .onFailure { Logger.e(TAG, "Не удалось сбросить настройки", it) }
    }

    /**
     * Общая обёртка записи: логирует изменение и не даёт исключению
     * из хранилища уронить вызывающий код.
     *
     * value — то, что попадёт в журнал, а не то, что записано. Номер —
     * через Logger.mask, свои тексты человека (подпись SIM, названия папок,
     * аккаунт — часто это почта) — «…» (2.7.0, обзор безопасности: logcat
     * пишется и в release). Строку обёртка дополнительно пропускает через
     * maskKey — номер, переданный по ошибке целиком, в журнал не попадёт.
     */
    private suspend fun edit(name: String, value: Any?, block: (MutablePreferences) -> Unit) {
        runCatching { context.dataStore.edit(block) }
            .onSuccess {
                val shown = if (value is String) Logger.maskKey(value) else value
                Logger.d(TAG, "Настройка '$name' = $shown")
            }
            .onFailure { Logger.e(TAG, "Не удалось сохранить настройку '$name'", it) }
    }
}
