package com.ogneliss.dialer.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ogneliss.dialer.ui.adaptive.ProvidePaneLayout
import androidx.compose.runtime.saveable.rememberSaveable
import com.ogneliss.dialer.ui.adaptive.LayoutMode
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.screens.SubscriberScreen
import com.ogneliss.dialer.ui.components.predictiveBackScale

/**
 * Правая половина, пока запись не выбрана: значок на месте будущей
 * карточки. Пустая панель выглядела бы недогруженным экраном.
 *
 * 2.1.0: без подписи «Выберите вызов, чтобы увидеть здесь карточку» —
 * правило автора 07.11.2026, пояснений не показываем; значок остался.
 */
@Composable
private fun DetailPlaceholder(icon: ImageVector) {
    Column(
        Modifier.fillMaxSize().padding(Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(48.dp)
        )
    }
}


/**
 * «СПИСОК — ПОДРОБНОСТИ» НА ПЛАНШЕТЕ ДЛЯ ЛЮБОГО СПИСКА С КАРТОЧКАМИ.
 *
 * ══════════════════════════════════════════════════════════════════════════
 * ЗАЧЕМ ОБЩИЙ
 * ══════════════════════════════════════════════════════════════════════════
 * Журнал получил раскладку «список слева, карточка справа» первым.
 * Контакты, заметки и напоминания — такие же списки, из которых
 * открывается та же карточка абонента. Копировать раскладку четыре раза
 * значило бы четыре места, где она однажды разойдётся.
 *
 * Экран-список получает функцию openCard и зовёт её, как раньше звал
 * переход на карточку. Что она сделает — решает этот компонент:
 * на планшете покажет карточку справа, на телефоне — перейдёт на экран
 * карточки, как всегда.
 *
 * Каждая половина — со своей раскладкой по своей ширине
 * (ProvidePaneLayout): для списка половина планшета — это раскладушка.
 *
 * ── enabled ────────────────────────────────────────────────────────────────
 * false — всегда как на телефоне. Нужен контактам в режиме выбора:
 * там касание выбирает контакт, и правая панель стояла бы пустой.
 *
 * ── 2.11.0: БЕСЕДА ВМЕСТО КАРТОЧКИ (docs/CONVERSATION_CONCEPT.md) ───────────
 * Автор: «диалер превратим в мессенджер». Касание строки журнала, контакта,
 * результата поиска, заметки, напоминания открывает беседу с человеком —
 * звонки и SMS одной лентой; карточка — панелью «Сведения» внутри беседы.
 * Номер беседы по ключу — ConversationTarget. Карточкой, как раньше, —
 * «Мой контакт», скрытый номер, контакт без номеров.
 *
 * ── 2.11.2: БЕСЕДА — ПО ВЫБОРУ ──────────────────────────────────────────────
 * Автор: «новую версию журнала сделаем для начала опциональной. По умолчанию
 * должна быть классическая версия журнала и SMS, как раньше». Беседа — при
 * включённой «Журнал как мессенджер» (SwitchSetting.CONVERSATION_JOURNAL);
 * выключена (по умолчанию) — карточка абонента, как до 2.11.0.
 */
@Composable
internal fun ListDetailHost(
    vm: DialerViewModel,
    nav: androidx.navigation.NavController,
    /** Переход между разделами — «Переслать» и «Удалить переписку» из беседы (2.11.0). */
    openSection: (com.ogneliss.dialer.ui.components.MainSection) -> Unit,
    enabled: Boolean = true,
    list: @Composable (openCard: (String) -> Unit) -> Unit
) {
    val listDetail = enabled && hasTwoPanes()
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    // Справа беседа открыта сразу со «Сведениями» (2.11.14, detailsKey)
    var detailsFor by rememberSaveable { mutableStateOf<String?>(null) }

    // 2.11.2: беседа — только при «Журнал как мессенджер»; по умолчанию — карточка, как до 2.11.0
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val conversation = settings[com.ogneliss.dialer.settings.SwitchSetting.CONVERSATION_JOURNAL]
    val openCard: (String) -> Unit = { raw ->
        // 2.11.14: «details|ключ» — беседа сразу с панелью «Сведения» (detailsKey)
        val details = raw.startsWith(DETAILS_KEY_PREFIX)
        val key = raw.removePrefix(DETAILS_KEY_PREFIX)
        if (listDetail) {
            selectedKey = key
            detailsFor = key.takeIf { details }
        } else {
            val number = if (!vm.settingsState.value[com.ogneliss.dialer.settings.SwitchSetting.CONVERSATION_JOURNAL]) null
            else com.ogneliss.dialer.ui.conversation.ConversationTarget.numberFor(key, vm.state.value)
            if (number != null) {
                nav.navigate(
                    com.ogneliss.dialer.ui.conversation.ConversationRequest(number, null, null, card = key, details = details).route()
                )
            }
            // Ключ кодируется: в нём бывают символы, недопустимые в маршруте
            else nav.navigate("subscriber/" + android.net.Uri.encode(key))
        }
    }

    TwoPaneHost(
        opened = selectedKey,
        onClose = { selectedKey = null },
        twoPanes = listDetail,
        enabled = enabled,
        placeholder = OgnelissIcons.Person,
        list = { list(openCard) }
    ) { key, showBack ->
        // 2.11.0: беседа, если есть номер; иначе карточка, как раньше.
        // 2.11.2: беседа — только при «Журнал как мессенджер»
        val number = remember(key, conversation) {
            if (!conversation) null
            else com.ogneliss.dialer.ui.conversation.ConversationTarget.numberFor(key, vm.state.value)
        }
        if (number != null) {
            com.ogneliss.dialer.ui.navigation.ConversationPane(
                dialer = vm,
                nav = nav,
                openSection = openSection,
                card = key,
                number = number,
                onClose = { selectedKey = null },
                details = detailsFor == key,
                showBack = showBack
            )
        } else {
            SubscriberScreen(
                groupKey = key,
                vm = vm,
                onOpenBlockLists = { nav.navigate("blocklists") },
                onBack = { selectedKey = null },
                showBack = showBack,
                onNewSmsGroup = { number ->
                    nav.navigate(com.ogneliss.dialer.ui.navigation.smsGroupEditRoute(null, number))
                }
            )
        }
    }
}

/** Помещаются ли рядом список и подробности: планшет, а с 2.9.31 (Б2) — и раскладушка от 720 dp. */
@Composable
internal fun hasTwoPanes(): Boolean {
    val window = LocalWindowLayout.current
    return window.mode == LayoutMode.TABLET ||
        (window.mode == LayoutMode.FOLDABLE && window.widthDp >= LIST_DETAIL_MIN_WIDTH_DP)
}

/**
 * Что открыто справа (2.11.15) — ключ строки: список отмечает её цветом, как в почте. null —
 * ничего или одна панель. Читают строки журнала, контактов и SMS ([isOpenedBeside]).
 */
internal val LocalOpenedKey = compositionLocalOf<String?> { null }

/** Строка с ключом [key] открыта в правой панели. */
@Composable
internal fun isOpenedBeside(key: String): Boolean = LocalOpenedKey.current == key

/**
 * ДВЕ ПАНЕЛИ: СПИСОК СЛЕВА, ВЫБРАННОЕ СПРАВА — ОБЩАЯ РАСКЛАДКА (2.11.15).
 *
 * Была внутри [ListDetailHost] — для карточки абонента. Понадобилась и разделу SMS (список
 * переписок и переписка), а вторая такая же раскладка однажды разошлась бы с первой.
 *
 * [opened] — ключ выбранного (null — ничего), [detail] получает его и признак «показать
 * стрелку „Назад“»: она нужна, когда окно стало узким и выбранное — во весь экран.
 */
@Composable
internal fun TwoPaneHost(
    opened: String?,
    onClose: () -> Unit,
    twoPanes: Boolean,
    enabled: Boolean = true,
    /** Значок правой панели, пока ничего не выбрано. */
    placeholder: ImageVector,
    /** Ключ строки, которую список отметит цветом; обычно — сам [opened]. */
    openedRow: String? = opened,
    list: @Composable () -> Unit,
    detail: @Composable (key: String, showBack: Boolean) -> Unit
) {
    // «Назад» за пальцем (2.9.38, Б3): обработчик — ниже обеих панелей, ход — карточке
    val back = com.ogneliss.dialer.ui.components.rememberPredictiveBackProgress()
    val pane: @Composable (key: String, showBack: Boolean) -> Unit = { key, showBack ->
        // key(): у каждого абонента своё состояние карточки —
        // прокрутка, открытые диалоги
        androidx.compose.runtime.key(key) {
            Box(
                Modifier.predictiveBackScale(
                    back.reader,
                    androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                )
            ) { detail(key, showBack) }
        }
    }

    if (!twoPanes) {
        /*
         * СЛОЖИЛИ ИЛИ ПОВЕРНУЛИ — ОТКРЫТАЯ КАРТОЧКА ОСТАЁТСЯ (2.11.14). Было: в узком окне
         * рисовался только список, и карточка, открытая рядом с ним, пропадала. Теперь она
         * во весь экран, «Назад» возвращает к списку. Список под ней живёт (прокрутка), но
         * TalkBack его не читает.
         */
        val key = opened.takeIf { enabled }
        Box(Modifier.fillMaxSize()) {
            Box(if (key == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics { }) {
                list()
            }
            if (key != null) pane(key, true)
        }
        com.ogneliss.dialer.ui.components.PredictiveBackEffect(back, enabled = key != null) { onClose() }
    } else {
        // Две панели — под строкой состояния, как до 1.5.8: фото карточки
        // справа не уходит под часы, которые стоят над журналом слева
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                CompositionLocalProvider(LocalOpenedKey provides openedRow) { ProvidePaneLayout { list() } }
            }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                ProvidePaneLayout {
                    if (opened == null) DetailPlaceholder(placeholder) else pane(opened, false)
                }
            }
        }
        /*
         * «Назад» закрывает карточку справа (2.9.26, обзор порядка «Назад», этап 6): на телефоне
         * карточка — отдельный экран, и «Назад» закрывает её первой; на планшете обработчика
         * не было — «Назад» прокручивало список или сворачивало приложение, а карточка
         * оставалась. Объявлен после обеих панелей — спрашивается раньше обработчиков списка
         * (выбор, поиск, «наверх»), как на телефоне.
         */
        com.ogneliss.dialer.ui.components.PredictiveBackEffect(back, enabled = opened != null) { onClose() }
    }
}

/**
 * Ключ «открыть со сведениями» (2.11.14): журнал-беседа, двойное касание строки
 * или касание портрета — беседа сразу с панелью «Сведения». Без беседы — карточка, как
 * обычное касание.
 */
internal const val DETAILS_KEY_PREFIX = "details|"

internal fun detailsKey(key: String): String = DETAILS_KEY_PREFIX + key

/** С какой ширины окна карточка открывается рядом со списком (2.9.31, Б2). */
private const val LIST_DETAIL_MIN_WIDTH_DP = 720
