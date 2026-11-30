package com.ogneliss.dialer.gallery

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDestination
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.ogneliss.dialer.MainActivity
import com.ogneliss.dialer.settings.ThemeMode
import com.ogneliss.dialer.ui.DialerViewModel
import com.ogneliss.dialer.ui.RootScreen
import com.ogneliss.dialer.ui.UiState
import com.ogneliss.dialer.ui.theme.OgnelissDialerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * ВСЕ МАРШРУТЫ НАСТОЯЩЕГО ROOTSCREEN (2.9.16, техдолг, этап 3).
 *
 * Галерея (ScreenGalleryTest) рисует экраны по одному и RootScreen не видит: его
 * NavHost, переходы, обвязка разделов, колонка справа в снимки не попадали. Перед
 * разбиением RootScreen на файлы нужен способ доказать, что ничего не сдвинулось:
 * этот тест рисует RootScreen целиком, обходит каждый маршрут без обязательных
 * аргументов и снимает экран — root_<маршрут>.png в build/gallery. Список маршрутов
 * — root_routes.txt там же. До и после разбиения снимки и список сравниваются.
 *
 * Данных нет (журнал и контакты пустые): важна раскладка и что экран собрался,
 * а не содержимое. Время на этих экранах не показывается — снимки повторяемы.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w393dp-h873dp-xxhdpi")
class RootScreenGalleryTest {

    @get:Rule val rule = androidx.compose.ui.test.junit4.v2.createAndroidComposeRule<MainActivity>()

    private val out = File("build/gallery").apply { mkdirs() }

    private fun settle(ms: Long = 800) {
        rule.mainClock.autoAdvance = false
        var t = 0L
        while (t < ms) {
            rule.mainClock.advanceTimeBy(50)
            ShadowLooper.idleMainLooper()
            Thread.sleep(12)
            t += 50
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun emptyData(vm: DialerViewModel) {
        val field = vm.javaClass.getDeclaredField("_state").apply { isAccessible = true }
        val flow = field.get(vm) as MutableStateFlow<UiState>
        flow.value = flow.value.copy(
            loading = false, callLog = emptyList(), filteredLog = emptyList(), contacts = emptyList(),
            filteredContacts = emptyList(), hasCallLogPermission = true, hasContactsPermission = true
        )
    }

    /** Маршруты графа — и вложенных графов — без обязательных аргументов. */
    private fun destinations(graph: NavGraph): List<NavDestination> = graph.flatMap { d ->
        if (d is NavGraph) destinations(d) else listOf(d)
    }.filter { d -> d.arguments.values.none { !it.isDefaultValuePresent && !it.isNullable } }

    @Test
    fun `каждый маршрут RootScreen собирается`() = renderRoutes(suffix = "", only = null)

    /*
     * ШИРОКИЕ ОКНА ЦЕЛИКОМ (2.9.29, техдолг, этап 7, обзор окон А1).
     *
     * До 2.9.29 галерея рисовала экраны без раскладки окна (ProvideWindowLayout), и снимки
     * «планшет», «боком», «раскладушка» были телефонной раскладкой на большом экране: ни
     * полосы разделов, ни «список + карточка». Здесь — корневой экран, как его собирает
     * MainActivity, в трёх размерах окна: главные разделы.
     */
    private val wideRoutes = setOf("dialer", "contacts", "messages", "notes", "settings")

    @Test
    @Config(sdk = [35], qualifiers = "ru-w1280dp-h800dp-land-xhdpi")
    fun `планшет — корневой экран`() = renderRoutes(suffix = "_tablet", only = wideRoutes)

    @Test
    @Config(sdk = [35], qualifiers = "ru-w673dp-h841dp-xhdpi")
    fun `раскладушка — корневой экран`() = renderRoutes(suffix = "_fold", only = wideRoutes)

    @Test
    @Config(sdk = [35], qualifiers = "ru-w873dp-h393dp-land-xxhdpi")
    fun `телефон боком — корневой экран`() = renderRoutes(suffix = "_land", only = wideRoutes)

    private fun renderRoutes(suffix: String, only: Set<String>?) {
        rule.mainClock.autoAdvance = false
        val vm = ViewModelProvider(rule.activity)[DialerViewModel::class.java]
        settle(300)
        emptyData(vm)
        lateinit var nav: NavHostController
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                nav = rememberNavController()
                OgnelissDialerTheme(themeMode = ThemeMode.LIGHT) {
                    com.ogneliss.dialer.ui.adaptive.ProvideWindowLayout(rule.activity) {
                    RootScreen(
                        isDefaultDialer = true,
                        onRequestDefault = { true },
                        prefilledNumber = null,
                        navController = nav
                    )
                }
                    }
            }
        }
        settle()
        val all = destinations(nav.graph).sortedBy { it.route }
            .filter { only == null || it.route.orEmpty().substringBefore('?') in only }
        val failed = mutableListOf<String>()
        val start = nav.graph.startDestinationId
        all.forEach { d ->
            val name = d.route.orEmpty().substringBefore('?').replace(Regex("[^a-z0-9_]+"), "_").trim('_')
            runCatching {
                rule.activity.runOnUiThread {
                    nav.navigate(d.id, null, androidx.navigation.navOptions { popUpTo(start) })
                }
                settle()
                emptyData(vm)
                settle(200)
                val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
                try {
                    File(out, "root_$name$suffix.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                } finally {
                    bitmap.recycle()
                }
            }.onFailure { failed += "${d.route}: ${it.javaClass.simpleName}: ${it.message?.lineSequence()?.firstOrNull()}" }
        }
        if (only != null) {
            assertTrue("Маршруты не собрались:\n" + failed.joinToString("\n"), failed.isEmpty())
            return
        }
        File(out, "root_routes.txt").writeText(all.joinToString("\n") { it.route.orEmpty() } + "\n")
        assertTrue("маршрутов мало: ${all.size}", all.size >= 30)
        assertTrue("Маршруты не собрались:\n" + failed.joinToString("\n"), failed.isEmpty())
    }
}
