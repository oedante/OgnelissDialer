package com.ogneliss.dialer.data

import com.ogneliss.dialer.sms.VCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Повторы при импорте .vcf (2.11.11). Имена и номера — вымышленные. */
class ContactImportPlanTest {

    private fun card(name: String, vararg phones: String) =
        VCard(formattedName = name, phones = phones.map { VCard.Value(it, VCard.Kind.MOBILE) })

    @Test
    fun номерСравниваетсяПоПоследнимДесятиЦифрам() {
        assertEquals("9000000001", ContactImportPlan.phoneKey("+7 (900) 000-00-01"))
        assertEquals("9000000001", ContactImportPlan.phoneKey("8 900 000 00 01"))
        assertNull(ContactImportPlan.phoneKey("112"))
    }

    @Test
    fun повторПоНомеруВКнигеИВФайле() {
        val existing = ContactImportPlan.Existing(setOf("9000000001"), setOf("пётр примеров"))
        val cards = listOf(
            card("Анна Тестова", "8 900 000-00-01"),
            card("Анна Тестова", "+79000000002"),
            card("Анна Т.", "+7 900 000 00 02"),
            // Тот же человек по имени, но с другим номером — не повтор
            card("Пётр Примеров", "+79000000003"),
            // Без номеров — по имени
            card("  Пётр   Примеров "),
            card("Новый Человек")
        )
        assertEquals(listOf(true, false, true, false, true, false), ContactImportPlan.duplicates(cards, existing))
    }
}
