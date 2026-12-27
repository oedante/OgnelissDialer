package com.ogneliss.dialer.ui.navigation

import com.ogneliss.dialer.ui.settings.SettingEntry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.composable
import androidx.compose.runtime.saveable.rememberSaveable
import com.ogneliss.dialer.ui.adaptive.LayoutMode
import com.ogneliss.dialer.ui.adaptive.LocalWindowLayout
import com.ogneliss.dialer.ui.screens.SettingReveal
import com.ogneliss.dialer.ui.screens.SettingsHomeScreen
import com.ogneliss.dialer.ui.screens.PermissionsSettingsScreen
import com.ogneliss.dialer.ui.screens.LegalDocument
import com.ogneliss.dialer.ui.screens.LegalScreen
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.ogneliss.dialer.ui.settings.SettingsCategory
import com.ogneliss.dialer.ui.settings.SettingsRegistry
import com.ogneliss.dialer.ui.screens.FaqScreen
import com.ogneliss.dialer.ui.SettingsCategoryHost
import com.ogneliss.dialer.ui.SETTINGS_LIST_WIDTH
import androidx.navigation.NavGraphBuilder

/**
 * НАСТРОЙКИ (2.9.16, техдолг, этап 3: из RootScreen): главный экран с поиском,
 * разделы, «Вопросы и ответы», разрешения, «О приложении», документы.
 */
internal fun NavGraphBuilder.settingsRoutes(r: RootRoutes): Unit = with(r) {
    var ownNumberOpen by ownNumberOpenState
    var settingsReveal by settingsRevealState

    // Главный экран настроек: семь категорий + поиск
    composable("settings") {
        /*
         * ══════════════════════════════════════════════════════
         * НАСТРОЙКИ В ДВЕ ПАНЕЛИ НА ПЛАНШЕТЕ
         * ══════════════════════════════════════════════════════
         * Этап 7 плана ADAPTIVE_PLAN.md. На планшете список из
         * десяти разделов растягивался на всю ширину, а раздел
         * открывался отдельным экраном поверх — и чтобы
         * заглянуть в соседний, приходилось возвращаться.
         *
         * Теперь слева — разделы, справа — содержимое
         * выбранного. Переход между разделами — одно касание,
         * без возврата. Справа нет стрелки «назад»: она
         * закрыла бы настройки целиком, а «назад» здесь —
         * это выбрать другой раздел.
         *
         * Обработка действий раздела (выгрузка журнала,
         * переходы в списки, открытие документов) вынесена
         * в SettingsCategoryHost — одна и та же для отдельного
         * экрана раздела и для правой панели.
         */
        val settingsLayout = LocalWindowLayout.current
        // Поиск не находит того, чего на экране раздела нет (2.11.14): SettingsRegistry.visibleFor
        val settings by vm.settingsState.collectAsStateWithLifecycle()
        val dialer by vm.state.collectAsStateWithLifecycle()
        val simRules by vm.simRules.collectAsStateWithLifecycle()
        val isShown: (SettingEntry) -> Boolean = {
            SettingsRegistry.visibleFor(it, settings, dialer.sims.size, simRules.isNotEmpty())
        }
        if (settingsLayout.mode == LayoutMode.TABLET) {
            var selected by rememberSaveable {
                mutableStateOf(SettingsCategory.entries.first())
            }
            // «Ещё в „Расширенных“» справа — только пункты того раздела (2.11.14)
            var advancedOf by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(SETTINGS_LIST_WIDTH).fillMaxHeight()) {
                    SettingsHomeScreen(
                        onBack = { nav.popBackStack() },
                        onOpenCategory = { selected = it; advancedOf = null },
                        onOpenEntry = {
                            settingsReveal = SettingReveal(it.id)
                            selected = SettingsRegistry.screenOf(it)
                            advancedOf = null
                        },
                        onOpenFaq = openFaq,
                        selected = advancedOf ?: selected,
                        isShown = isShown
                    )
                }
                // Граница панелей (2.11.14): обе — одной серо-голубой страницей, и было не видно, где кончается список
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // «Назад» из «Расширенных» раздела — в раздел, а не из настроек целиком
                BackHandler(enabled = advancedOf != null) {
                    advancedOf?.let { selected = it }
                    advancedOf = null
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    // Раздел сменился — прокрутка и открытое окно прежнего не переезжают в новый
                    key(selected, advancedOf) {
                    SettingsCategoryHost(
                        category = selected,
                        vm = vm,
                        nav = nav,
                        onBack = { nav.popBackStack() },
                        onOwnNumber = { ownNumberOpen = true },
                        showBack = false,
                        reveal = settingsReveal,
                        onRevealConsumed = { settingsReveal = null },
                        // 2.8.6: «Ещё в „Расширенных“» — справа же, без нового экрана
                        onOpenAdvanced = {
                            advancedOf = selected
                            selected = SettingsCategory.ADVANCED
                        },
                        advancedOf = advancedOf
                    )
                    }
                }
            }
        } else {
            SettingsHomeScreen(
                onBack = { nav.popBackStack() },
                onOpenCategory = { nav.navigate(it.route) },
                // Из поиска переходим сразу в категорию найденной настройки;
                // лежит под «Дополнительно» — раздел её покажет (1.5.8)
                onOpenEntry = {
                    settingsReveal = SettingReveal(it.id)
                    nav.navigate(SettingsRegistry.screenOf(it).route)
                },
                onOpenFaq = openFaq,
                isShown = isShown
            )
        }
    }

    // «Вопросы и ответы» (1.6.0): из меню, настроек и поиска по ним
    composable(
        "faq?q={q}",
        arguments = listOf(
            navArgument("q") { defaultValue = ""; type = NavType.StringType }
        )
    ) { entry ->
        FaqScreen(
            onBack = { nav.popBackStack() },
            openQuestion = entry.arguments?.getString("q")?.takeIf { it.isNotEmpty() },
            isDefaultDialer = isDefaultDialer,
            onOpenLink = openFaqLink
        )
    }

    composable("permissions") {
        PermissionsSettingsScreen(
            isDefaultDialer = isDefaultDialer,
            onRequestDefaultDialer = onRequestDefault,
            onOpenSystemSettings = onOpenSystemSettings,
            onBack = { nav.popBackStack() }
        )
    }

    composable("legal/{doc}") { entry ->
        val doc = runCatching {
            LegalDocument.valueOf(entry.arguments?.getString("doc").orEmpty())
        }.getOrDefault(LegalDocument.PRIVACY)
        LegalScreen(document = doc, onBack = { nav.popBackStack() })
    }

    // По экрану на каждую категорию. Маршруты берутся из самого enum,
    // поэтому новая категория не требует правки навигации здесь.
    SettingsCategory.entries.forEach { category ->
        composable(category.route) {
            SettingsCategoryHost(
                category = category,
                vm = vm,
                nav = nav,
                onBack = { nav.popBackStack() },
                onOwnNumber = { ownNumberOpen = true },
                reveal = settingsReveal,
                onRevealConsumed = { settingsReveal = null },
                onOpenAdvanced = { nav.navigate("settings_more/${category.name}") }
            )
        }
    }

    // Расширенные настройки одного раздела (2.11.14) — по ссылке внизу него
    composable("settings_more/{section}") { entry ->
        val section = runCatching { SettingsCategory.valueOf(entry.arguments?.getString("section").orEmpty()) }.getOrNull()
        SettingsCategoryHost(
            category = SettingsCategory.ADVANCED,
            vm = vm,
            nav = nav,
            onBack = { nav.popBackStack() },
            onOwnNumber = { ownNumberOpen = true },
            advancedOf = section
        )
    }
}
