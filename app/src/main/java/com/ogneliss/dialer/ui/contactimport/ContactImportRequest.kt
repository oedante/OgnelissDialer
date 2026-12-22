package com.ogneliss.dialer.ui.contactimport

import android.content.Intent
import android.net.Uri

/**
 * ФАЙЛ ВИЗИТОК ИЗВНЕ (2.11.11): «Открыть» в проводнике (VIEW) и «Поделиться» (SEND).
 * Какие намерения доходят до приложения — фильтры MainActivity в AndroidManifest;
 * здесь — достать из намерения сам файл. null — намерение не про визитки (tel:,
 * sms:, значок приложения), его разбирают другие.
 */
object ContactImportRequest {

    private val TYPES = setOf("text/x-vcard", "text/vcard", "text/directory")
    private val FILE_SCHEMES = setOf("content", "file")

    /** [resolveType] — тип файла у его провайдера: проводник часто не пишет тип в намерение. */
    fun uriOf(intent: Intent?, resolveType: (Uri) -> String?): Uri? {
        intent ?: return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.takeIf { uri ->
                uri.scheme?.lowercase() in FILE_SCHEMES &&
                    (isCardType(intent.type ?: runCatching { resolveType(uri) }.getOrNull()) || isCardName(uri))
            }
            Intent.ACTION_SEND -> if (!isCardType(intent.type)) null else {
                androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
    }

    private fun isCardType(type: String?): Boolean =
        type?.substringBefore(';')?.trim()?.lowercase() in TYPES

    private fun isCardName(uri: Uri): Boolean =
        uri.lastPathSegment.orEmpty().endsWith(".vcf", ignoreCase = true)
}
