package com.ogneliss.dialer.sms

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Файл .vcf со многими визитками (2.11.11, импорт контактов). Имена и номера — вымышленные. */
class VCardFileTest {

    private val photoBytes = byteArrayOf(-1, -40, -1, -32, 0, 16, 74, 70, 73, 70, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9)
    private val photo64 = java.util.Base64.getEncoder().encodeToString(photoBytes)

    @Test
    fun файлДелитсяНаВизиткиПоПорядку() {
        val file = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Анна Тестова
            TEL;TYPE=CELL:+79000000001
            END:VCARD
            мусор между визитками
            begin:vcard
            VERSION:2.1
            N:Примеров;Пётр;;;
            TEL;HOME:+79000000002
            end:vcard
            BEGIN:VCARD
            VERSION:3.0
            END:VCARD
        """.trimIndent()
        val blocks = VCardFile.blocks(file.lineSequence()).toList()
        assertEquals(3, blocks.size)
        val cards = blocks.map { VCards.parseWithPhoto(it, withPhoto = false)?.card }
        assertEquals("Анна Тестова", cards[0]?.displayName)
        assertEquals("Пётр Примеров", cards[1]?.displayName)
        // Пустая визитка — на своём месте, но не разбирается
        assertNull(cards[2])
    }

    @Test
    fun меткаBomВНачалеФайлаНеМешает() {
        val file = "\uFEFFBEGIN:VCARD\nVERSION:3.0\nFN:Анна Тестова\nEND:VCARD\n"
        assertEquals(1, VCardFile.blocks(file.lineSequence()).count())
    }

    @Test
    fun вложеннаяВизиткаОстаётсяЧастьюВнешней() {
        val file = listOf(
            "BEGIN:VCARD", "VERSION:2.1", "FN:Анна Тестова", "AGENT:",
            "BEGIN:VCARD", "VERSION:2.1", "FN:Помощник", "END:VCARD",
            "TEL;CELL:+79000000001", "END:VCARD"
        )
        assertEquals(1, VCardFile.blocks(listOf(*file.toTypedArray()).asSequence()).count())
    }

    @Test
    fun фотоВерсии30СПереносами() {
        val folded = photo64.chunked(10).joinToString("\n ")
        val block = "BEGIN:VCARD\nVERSION:3.0\nFN:Анна Тестова\nPHOTO;ENCODING=b;TYPE=JPEG:$folded\nEND:VCARD"
        val parsed = VCards.parseWithPhoto(block)
        assertNotNull(parsed)
        assertArrayEquals(photoBytes, parsed!!.photo)
        // Без просьбы — фото не читается
        assertNull(VCards.parseWithPhoto(block, withPhoto = false)!!.photo)
    }

    @Test
    fun фотоВерсии21СтрокамиБезОтступа() {
        val lines = listOf("BEGIN:VCARD", "VERSION:2.1", "N:Тестова;Анна;;;", "PHOTO;ENCODING=BASE64;JPEG:" + photo64.take(12)) +
            photo64.drop(12).chunked(8) + listOf("", "TEL;CELL:+79000000001", "END:VCARD")
        val parsed = VCards.parseWithPhoto(lines.joinToString("\r\n"))!!
        assertArrayEquals(photoBytes, parsed.photo)
        // Номер после фото не потерялся
        assertEquals("+79000000001", parsed.card.phones.single().value)
    }

    @Test
    fun фотоВерсии40ИСсылкаНеСкачивается() {
        val inline = "BEGIN:VCARD\nVERSION:4.0\nFN:Анна Тестова\nPHOTO:data:image/jpeg;base64,$photo64\nEND:VCARD"
        assertArrayEquals(photoBytes, VCards.parseWithPhoto(inline)!!.photo)
        val link = "BEGIN:VCARD\nVERSION:3.0\nFN:Анна Тестова\nPHOTO;VALUE=URI:https://example.com/a.jpg\nEND:VCARD"
        assertNull(VCards.parseWithPhoto(link)!!.photo)
    }

    @Test
    fun адресСайтИПрозвище() {
        val block = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Анна Тестова
            NICKNAME:Аня,Анюта
            ADR;TYPE=HOME:;кв. 1;ул. Примерная\, 1;Город;Область;000000;Страна
            ADR;TYPE=WORK:;;;;;;
            URL:https://example.com
            END:VCARD
        """.trimIndent()
        val card = VCards.parse(block)!!
        assertEquals("Аня", card.nickname)
        assertEquals(
            listOf(VCard.Address("ул. Примерная, 1 кв. 1", "", "Город", "Область", "000000", "Страна", VCard.Kind.HOME)),
            card.addresses
        )
        assertEquals(listOf("https://example.com"), card.websites)
    }

    @Test
    fun кодировкаПоНачалуФайла() {
        val text = "BEGIN:VCARD\nFN:Анна\nEND:VCARD"
        assertEquals(Charsets.UTF_8, VCardFile.charsetOf(text.toByteArray(Charsets.UTF_8)))
        assertEquals(Charsets.UTF_8, VCardFile.charsetOf(byteArrayOf(-17, -69, -65) + text.toByteArray()))
        assertEquals(Charsets.UTF_16LE, VCardFile.charsetOf(text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(Charsets.UTF_16BE, VCardFile.charsetOf(text.toByteArray(Charsets.UTF_16BE)))
        val cp1251 = java.nio.charset.Charset.forName("windows-1251")
        assertEquals(cp1251, VCardFile.charsetOf(text.toByteArray(cp1251)))
        // Многобайтовый знак, обрезанный концом прочитанного начала, — всё равно UTF-8
        val utf8 = text.toByteArray(Charsets.UTF_8)
        // Первый байт буквы «А» без второго
        val cut = utf8.copyOf(utf8.indexOfFirst { it < 0 } + 1)
        assertTrue(cut.last() < 0)
        assertEquals(Charsets.UTF_8, VCardFile.charsetOf(cut))
    }
}
