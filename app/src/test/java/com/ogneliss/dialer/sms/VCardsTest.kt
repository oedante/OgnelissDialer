package com.ogneliss.dialer.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Визитки в SMS и MMS (2.11.2): версии 2.1, 3.0, 4.0. Имена и номера — вымышленные. */
class VCardsTest {

    @Test
    fun версия21_quotedPrintableИМягкийПеренос() {
        val block = listOf(
            "BEGIN:VCARD",
            "VERSION:2.1",
            "N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=D0=9F=D0=B5=D1=82=D1=80=D0=BE=D0=B2;=D0=98=D0=B2=D0=B0=D0=BD;;;",
            "FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=D0=98=D0=B2=D0=B0=D0=BD=20=",
            "=D0=9F=D0=B5=D1=82=D1=80=D0=BE=D0=B2",
            "TEL;CELL:+79000000001",
            "TEL;HOME;VOICE:8 (900) 000-00-02",
            "END:VCARD"
        ).joinToString("\r\n")
        val card = VCards.parse(block)!!
        assertEquals("Иван Петров", card.formattedName)
        assertEquals("Петров", card.family)
        assertEquals("Иван", card.given)
        assertEquals(
            listOf(
                VCard.Value("+79000000001", VCard.Kind.MOBILE),
                VCard.Value("8 (900) 000-00-02", VCard.Kind.HOME)
            ),
            card.phones
        )
    }

    @Test
    fun версия30_переносСтрокиИЭкранирование() {
        val block = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Анна Смирнова
            N:Смирнова;Анна;Сергеевна;;
            ORG:ООО Пример;Отдел продаж
            TITLE:Менеджер
            item1.TEL;TYPE=WORK,VOICE:+7 900 000-00-03
            EMAIL;TYPE=INTERNET,WORK:anna@example.com
            NOTE:Первая строка\nвторая\, с запятой и длинным
              продолжением
            BDAY:1990-04-15
            END:VCARD
        """.trimIndent()
        val card = VCards.parse(block)!!
        assertEquals("Анна Смирнова", card.displayName)
        assertEquals("Сергеевна", card.middle)
        assertEquals("ООО Пример", card.company)
        assertEquals("Менеджер", card.title)
        assertEquals(listOf(VCard.Value("+7 900 000-00-03", VCard.Kind.WORK)), card.phones)
        assertEquals(listOf(VCard.Value("anna@example.com", VCard.Kind.WORK)), card.emails)
        assertEquals("Первая строка\nвторая, с запятой и длинным продолжением", card.note)
        assertEquals("1990-04-15", card.birthday)
    }

    @Test
    fun версия40_telСсылкаИТипВКавычках() {
        val block = listOf(
            "BEGIN:VCARD",
            "VERSION:4.0",
            "FN:Олег",
            "TEL;VALUE=uri;TYPE=\"cell,voice\":tel:+79000000004;ext=12",
            "BDAY:--0721",
            "END:VCARD"
        ).joinToString("\n")
        val card = VCards.parse(block)!!
        assertEquals(listOf(VCard.Value("+79000000004", VCard.Kind.MOBILE)), card.phones)
        assertEquals("--07-21", card.birthday)
    }

    @Test
    fun визиткаВТекстеSms_находитсяИУбираетсяИзТекста() {
        val text = "Вот контакт:\nBEGIN:VCARD\nVERSION:2.1\nN:;Мастер;;;\nTEL;CELL:+79000000005\nEND:VCARD\nЗвони"
        val found = VCards.find(text)
        assertEquals(1, found.size)
        assertEquals("Мастер", found[0].card.displayName)
        assertEquals("Вот контакт:\n\nЗвони", VCards.textWithout(text, found))
    }

    @Test
    fun безИмени_имяПоНомеру_аПустаяНеВизитка() {
        val onlyPhone = VCards.parse("BEGIN:VCARD\nTEL:+79000000006\nEND:VCARD")!!
        assertEquals("+79000000006", onlyPhone.displayName)
        assertNull(VCards.parse("BEGIN:VCARD\nVERSION:3.0\nEND:VCARD"))
        assertNull(VCards.parse("просто текст"))
        assertTrue(VCards.find("обычное сообщение без визитки").isEmpty())
    }

    @Test
    fun повторНомера_одинРаз() {
        val card = VCards.parse("BEGIN:VCARD\nFN:Ира\nTEL;CELL:+7 900 000-00-07\nTEL:+79000000007\nEND:VCARD")!!
        assertEquals(1, card.phones.size)
    }

    @Test
    fun деньРождения_форматы() {
        assertEquals("1988-12-05", VCards.birthday("19881205"))
        assertEquals("1988-12-05", VCards.birthday("1988-12-05T00:00:00Z"))
        assertEquals("--12-05", VCards.birthday("--12-05"))
        assertEquals("", VCards.birthday("1988-13-05"))
        assertEquals("", VCards.birthday("вчера"))
    }

    @Test
    fun частьMms_поТипуИИмениФайла() {
        assertTrue(VCards.isCardPart("text/x-vcard", null))
        assertTrue(VCards.isCardPart("text/vcard", "contact.vcf"))
        assertTrue(VCards.isCardPart("application/octet-stream", "Контакт.VCF"))
        assertFalse(VCards.isCardPart("image/jpeg", "photo.jpg"))
    }

    @Test
    fun подписьВСписке_изТекстаИзЧастиИБезТекстаЧасти() {
        fun message(body: String, attachments: List<Message.Attachment> = emptyList()) = Message(
            id = 1L, isMms = attachments.isNotEmpty(), threadId = 1L, address = "+79000000009", body = body,
            date = 0L, outgoing = false, status = Message.Status.RECEIVED, read = true, subId = null,
            attachments = attachments
        )
        val vcf = "BEGIN:VCARD\nFN:Сосед\nTEL:+79000000010\nEND:VCARD"
        assertEquals("Сосед", VCards.previewName(message(vcf)))
        assertEquals("Сосед", VCards.previewName(message("", listOf(Message.Attachment("u", "text/x-vcard", null, vcf)))))
        assertEquals("", VCards.previewName(message("", listOf(Message.Attachment("", "text/x-vcard", null)))))
        assertNull(VCards.previewName(message("Привет", listOf(Message.Attachment("u", "image/jpeg", null)))))
    }

    @Test
    fun передачаВРедактор_одинРазИТолькоДляСвоегоИмени() {
        val card = VCard(formattedName = "Иван", phones = listOf(VCard.Value("+79000000008", VCard.Kind.MOBILE)))
        VCardHandoff.offer(card)
        assertNull(VCardHandoff.take("Пётр"))
        VCardHandoff.offer(card)
        val taken = VCardHandoff.take("Иван")
        assertEquals(card, taken?.card)
        assertNull(taken?.photo)
        assertNull(VCardHandoff.take("Иван"))
        // 2.11.11: визитка из файла — с фото
        VCardHandoff.offer(card, byteArrayOf(1, 2, 3))
        assertEquals(3, VCardHandoff.take("Иван")?.photo?.size)
    }
}
