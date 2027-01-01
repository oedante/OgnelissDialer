package com.ogneliss.dialer.gallery

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.Hyphens
import com.ogneliss.dialer.R

/**
 * ПОМЕСТИЛИСЬ ЛИ ПОДПИСИ (2.12.4, владелец: «проверь ещё на основных языках, что подписи кнопок
 * и интерфейса не прыгают, не съезжают и не ломают интерфейс»).
 *
 * Глазами сотню экранов на четырёх языках не пересмотреть, а немецкая подпись в полтора раза длиннее
 * русской. Здесь у каждого текста на экране спрашивается его готовая разметка: оборван ли он
 * многоточием и не разорвано ли слово посередине. Имена, номера и тексты сообщений не в счёт —
 * ищутся только строки самого приложения.
 */
internal class TextFit(context: Context) {

    /** Строки приложения на языке экрана; с подстановкой («SIM %1$d») — образцом. */
    private val own: List<Own> = R.string::class.java.fields.mapNotNull { field ->
        val text = runCatching { context.getText(field.getInt(null)).toString() }.getOrNull() ?: return@mapNotNull null
        val fixed = text.replace(PLACE, "")
        if (fixed.count { it.isLetter() } < 3) return@mapNotNull null
        val pattern = Regex(
            PLACE.split(text).joinToString(".*", "^", "$") { if (it.isEmpty()) "" else Regex.escape(it) },
            RegexOption.DOT_MATCHES_ALL
        )
        Own(field.name, pattern, withData = PLACE.findAll(text).any { it.value.endsWith('s') })
    }

    /** [withData] — внутри имя или чужой текст: его длина не наша, многоточие на нём законно. */
    private class Own(val name: String, val pattern: Regex, val withData: Boolean)

    /** Что не поместилось на показанном: «имя строки: что случилось: текст». */
    fun problems(nodes: SemanticsNodeInteractionsProvider): List<String> =
        nodes.onAllNodes(HAS_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull(::problem).distinct()

    private fun problem(node: SemanticsNode): String? {
        val box = node.boundsInRoot
        if (box.width <= 0f || box.height <= 0f) return null
        val found = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(found)
        val layout = found.firstOrNull() ?: return null
        val text = layout.layoutInput.text.text
        val match = own.filter { it.pattern.matches(text) }.minByOrNull { it.withData } ?: return null
        val name = match.name
        val cut = (0 until layout.lineCount).any { layout.isLineEllipsized(it) } ||
            layout.getLineEnd(layout.lineCount - 1) < text.trimEnd().length
        val torn = layout.layoutInput.style.hyphens != Hyphens.Auto && (0 until layout.lineCount - 1).any { line ->
            val end = layout.getLineEnd(line)
            end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
        }
        return when {
            cut && match.withData -> null
            cut -> "$name: обрезано: $text"
            torn -> "$name: слово разорвано: $text"
            else -> null
        }
    }

    private companion object {
        val PLACE = Regex("%(\\d+\\$)?[-,.\\d]*[sdf]")
        val HAS_LAYOUT = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
    }
}
