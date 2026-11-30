package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.ui.screens.LegalText.Block
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * РАЗБОР ПОЛИТИКИ И УСЛОВИЙ (2.9.29, этап 7, обзор окон А13): LegalText.
 *
 * Фразы, перенесённые по ширине строки, склеиваются; заголовки отделяются; таблица «какие данные
 * и покидают ли устройство» разбирается на строки с шапкой, «--- --- ---» не показывается.
 */
class LegalTextTest {

    private val sample = """
        Политика — Ogneliss Dialer
        Дата: 16 ноября 2026 г.

        Кратко
        Приложение не запрашивает разрешение INTERNET
        и поэтому не способно установить соединение. Это можно
        самостоятельно проверить.

        1. Кто мы
        Ogneliss Dialer — номеронабиратель.
        Контакт: почта
        Актуальная редакция: сайт

          Данные   Назначение   Покидают устройство?
         --- --- ---
          Журнал вызовов   Показ и группировка   Нет
          Контакты   Имена к номерам   Нет
    """.trimIndent()

    @Test
    fun `перенесённая фраза — одним абзацем`() {
        val blocks = LegalText.blocks(sample)
        assertTrue(blocks.contains(Block.Paragraph(
            "Приложение не запрашивает разрешение INTERNET и поэтому не способно установить соединение. Это можно самостоятельно проверить."
        )))
    }

    @Test
    fun `заголовки — отдельно, строки с заглавной — своими абзацами`() {
        val blocks = LegalText.blocks(sample)
        assertTrue(blocks.contains(Block.Heading("Кратко")))
        assertTrue(blocks.contains(Block.Heading("1. Кто мы")))
        assertTrue(blocks.contains(Block.Paragraph("Контакт: почта")))
        assertTrue(blocks.contains(Block.Paragraph("Актуальная редакция: сайт")))
    }

    @Test
    fun `таблица — строки с шапкой, без черты`() {
        val rows = LegalText.blocks(sample).filterIsInstance<Block.TableRow>()
        assertEquals(2, rows.size)
        assertEquals(listOf("Журнал вызовов", "Показ и группировка", "Нет"), rows[0].cells)
        assertEquals(listOf("Данные", "Назначение", "Покидают устройство?"), rows[0].header)
    }

    @Test
    fun `настоящие файлы политики и условий разбираются без потерь`() {
        listOf("ru", "en").forEach { lang ->
            listOf("privacy_policy.txt", "terms_of_use.txt").forEach { name ->
                val file = File("src/main/assets/legal/$lang/$name")
                val text = file.readText()
                val blocks = LegalText.blocks(text)
                // Каждое слово файла (кроме черты таблицы) есть в разборе
                val shown = blocks.joinToString(" ") { b ->
                    when (b) {
                        is Block.Heading -> b.text
                        is Block.Paragraph -> b.text
                        is Block.TableRow -> b.cells.joinToString(" ") + " " + b.header.orEmpty().joinToString(" ")
                    }
                }.split(Regex("\\s+")).toSet()
                val words = text.split(Regex("\\s+")).filter { it.isNotBlank() && it.any { c -> c != '-' } }
                val lost = words.filter { it !in shown }
                assertTrue("$lang/$name: потеряны слова $lost", lost.isEmpty())
                assertTrue("$lang/$name: нет заголовков", blocks.any { it is Block.Heading })
            }
        }
    }
}
