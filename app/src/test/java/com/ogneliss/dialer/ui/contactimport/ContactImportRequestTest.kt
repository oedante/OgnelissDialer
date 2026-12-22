package com.ogneliss.dialer.ui.contactimport

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ФАЙЛ ВИЗИТОК ИЗВНЕ (2.11.11): какие намерения открывают экран импорта.
 * Проводник без типа в намерении — тип у провайдера файла или имя «.vcf»;
 * ссылки tel: и sms: и запуск значком — не импорт.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContactImportRequestTest {

    private val file = Uri.parse("content://files.example/document/contacts.vcf")
    private val noName = Uri.parse("content://files.example/document/42")

    @Test
    fun `«Открыть» файл визиток — импорт`() {
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(file, "text/x-vcard")
        assertEquals(file, ContactImportRequest.uriOf(intent) { null })
        // Тип с параметром и в верхнем регистре
        val withCharset = Intent(Intent.ACTION_VIEW).setDataAndType(noName, "Text/VCard; charset=utf-8")
        assertEquals(noName, ContactImportRequest.uriOf(withCharset) { null })
    }

    @Test
    fun `без типа в намерении — по провайдеру или по имени файла`() {
        assertEquals(noName, ContactImportRequest.uriOf(Intent(Intent.ACTION_VIEW, noName)) { "text/vcard" })
        assertEquals(file, ContactImportRequest.uriOf(Intent(Intent.ACTION_VIEW, file)) { null })
        assertNull(ContactImportRequest.uriOf(Intent(Intent.ACTION_VIEW, noName)) { "image/jpeg" })
    }

    @Test
    fun `«Поделиться» файлом визиток — импорт`() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, file)
        assertEquals(file, ContactImportRequest.uriOf(intent) { null })
        // Текст, а не файл, — не импорт
        assertNull(ContactImportRequest.uriOf(Intent(Intent.ACTION_SEND).setType("text/plain")) { null })
    }

    @Test
    fun `ссылки tel и sms и запуск значком — не импорт`() {
        assertNull(ContactImportRequest.uriOf(Intent(Intent.ACTION_VIEW, Uri.parse("tel:+70000000000"))) { null })
        assertNull(ContactImportRequest.uriOf(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:+70000000000"))) { null })
        assertNull(ContactImportRequest.uriOf(Intent(Intent.ACTION_MAIN)) { null })
        assertNull(ContactImportRequest.uriOf(null) { null })
    }
}
