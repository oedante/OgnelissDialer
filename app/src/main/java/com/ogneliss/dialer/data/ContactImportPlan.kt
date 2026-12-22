package com.ogneliss.dialer.data

import com.ogneliss.dialer.sms.VCard

/**
 * КАКИЕ ВИЗИТКИ ФАЙЛА УЖЕ ЕСТЬ В КОНТАКТАХ (2.11.11, импорт .vcf).
 *
 * Копию восстанавливают и тогда, когда часть контактов уже на месте: второй
 * «Иванов» с тем же номером никому не нужен. Такие визитки в списке импорта
 * помечены «Уже есть в контактах» и сняты — человек может отметить их сам.
 *
 * Своё — по номеру: общий хотя бы один номер (последние 10 цифр: «8 900…» и
 * «+7 900…» — один номер). Визитка без номеров — по имени. Повтор внутри самого
 * файла — тоже повтор: копии, собранные из двух телефонов, часто его содержат.
 * Чистый Kotlin — модульные тесты (ContactImportPlanTest).
 */
object ContactImportPlan {

    /** Номеров с меньшим числом цифр не сравниваем: короткие номера служб совпадают случайно. */
    private const val MIN_DIGITS = 5
    private const val KEY_DIGITS = 10
    private val SPACES = Regex("\\s+")

    class Existing(val phones: Set<String>, val names: Set<String>) {
        companion object {
            val NONE = Existing(emptySet(), emptySet())
        }
    }

    fun phoneKey(number: String): String? {
        val digits = number.filter(Char::isDigit)
        return if (digits.length < MIN_DIGITS) null else digits.takeLast(KEY_DIGITS)
    }

    fun nameKey(name: String): String? =
        name.trim().lowercase().replace(SPACES, " ").ifEmpty { null }

    /** Для каждой визитки по порядку — есть ли уже такой контакт (в книге или выше в файле). */
    fun duplicates(cards: List<VCard>, existing: Existing): List<Boolean> {
        val phones = HashSet(existing.phones)
        val names = HashSet(existing.names)
        return cards.map { card ->
            val keys = card.phones.mapNotNull { phoneKey(it.value) }
            val name = nameKey(card.displayName)
            val duplicate = if (keys.isNotEmpty()) keys.any { it in phones } else name != null && name in names
            phones += keys
            name?.let { names += it }
            duplicate
        }
    }
}
