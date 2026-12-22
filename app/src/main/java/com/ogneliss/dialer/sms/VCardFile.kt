package com.ogneliss.dialer.sms

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * ФАЙЛ .vcf — МНОГО ВИЗИТОК ПОДРЯД (2.11.11, импорт контактов).
 *
 * Форум, пользователь с 4PDA: удалил системные «Контакты» и не может восстановить
 * контакты из сохранённого файла .vcf. Файл — визитки подряд, по одной на контакт:
 * копия из «Контактов» Android, Google Контактов, iPhone, старого телефона. Разбор
 * каждой — VCards.parseWithPhoto; здесь — как поделить файл на визитки и в какой
 * он кодировке. Чистый Kotlin — модульные тесты (VCardFileTest).
 *
 * Файл читается построчно (Sequence), а не целиком: копия на тысячу контактов
 * с фото — десятки мегабайт, строка такого размера не нужна ни в памяти, ни в разборе.
 */
object VCardFile {

    /** Сколько байт начала файла смотреть, чтобы узнать кодировку. */
    const val SNIFF_BYTES = 256 * 1024

    /**
     * Визитки файла по порядку: блоки от BEGIN:VCARD до END:VCARD. Номер блока в
     * последовательности — его место в файле: по нему второй проход (запись) находит
     * отмеченные визитки. Вложенная визитка (AGENT, версия 2.1) — часть внешней.
     * Блок больше [VCards.FILE_CARD_MAX_LENGTH] — пустой строкой: место сохраняется,
     * разбор его отбросит.
     */
    fun blocks(lines: Sequence<String>): Sequence<String> = sequence {
        val sb = StringBuilder()
        var depth = 0
        var tooLong = false
        for (rawLine in lines) {
            val line = rawLine.removePrefix("\uFEFF")
            val marker = line.trim()
            when {
                marker.equals("BEGIN:VCARD", ignoreCase = true) -> {
                    if (depth == 0) {
                        sb.setLength(0)
                        tooLong = false
                    }
                    depth++
                }
                depth == 0 -> continue
            }
            if (!tooLong) {
                sb.append(line).append('\n')
                if (sb.length > VCards.FILE_CARD_MAX_LENGTH) {
                    tooLong = true
                    sb.setLength(0)
                }
            }
            if (marker.equals("END:VCARD", ignoreCase = true)) {
                depth--
                if (depth == 0) yield(if (tooLong) "" else sb.toString())
            }
        }
    }

    /**
     * Кодировка по началу файла: метка BOM (UTF-8, UTF-16); UTF-16 без метки — по нулевым
     * байтам у латиницы; иначе UTF-8, если он правильный. Неправильный UTF-8 — старая
     * однобайтовая выгрузка (версия 2.1 без CHARSET): windows-1251, самая частая у
     * пользователей приложения. Где кодировка указана в самой визитке (CHARSET у
     * QUOTED-PRINTABLE), её применяет разбор — байты такой строки латинские.
     */
    fun charsetOf(head: ByteArray): Charset {
        fun at(i: Int) = head.getOrElse(i) { 0 }.toInt() and 0xFF
        return when {
            head.size >= 3 && at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF -> Charsets.UTF_8
            head.size >= 2 && at(0) == 0xFF && at(1) == 0xFE -> Charsets.UTF_16LE
            head.size >= 2 && at(0) == 0xFE && at(1) == 0xFF -> Charsets.UTF_16BE
            head.size >= 2 && at(0) != 0 && at(1) == 0 -> Charsets.UTF_16LE
            head.size >= 2 && at(0) == 0 && at(1) != 0 -> Charsets.UTF_16BE
            isUtf8(head) -> Charsets.UTF_8
            else -> runCatching { Charset.forName("windows-1251") }.getOrDefault(Charsets.ISO_8859_1)
        }
    }

    /** Правильный UTF-8; последний знак может быть обрезан концом [head] — это не ошибка. */
    private fun isUtf8(head: ByteArray): Boolean {
        // Обрезанный конец — не больше трёх байт продолжения многобайтового знака
        for (cut in 0..3) {
            if (cut > head.size) break
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            try {
                decoder.decode(ByteBuffer.wrap(head, 0, head.size - cut))
                return true
            } catch (_: CharacterCodingException) {
                // Пробуем без последнего байта: знак мог оборваться на границе
            }
        }
        return false
    }
}
