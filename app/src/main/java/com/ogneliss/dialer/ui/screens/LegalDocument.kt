package com.ogneliss.dialer.ui.screens

import com.ogneliss.dialer.R
import com.ogneliss.dialer.util.AppLinks

/**
 * Какие юридические документы показываем.
 *
 * [url] — тот же документ на сайте (2.1.0): встроенный текст не прочитался —
 * LegalScreen открывает его там, без сообщения «Не удалось открыть».
 *
 * 2.9.38: перенесён из AboutScreen.kt — второй экран «О приложении» убран
 * (обзор окон Б22), документы открываются из раздела настроек «О приложении».
 */
enum class LegalDocument(val assetName: String, val titleRes: Int, val url: String) {
    PRIVACY("privacy_policy.txt", R.string.settings_privacy_policy, AppLinks.PRIVACY),

    /**
     * Лицензия Apache 2.0 (1.5.7). До 1.5.7 здесь было лицензионное
     * соглашение закрытой программы: только личное некоммерческое
     * использование, запрет изменять и распространять. Код открыт —
     * соглашение снято.
     */
    LICENSE("license.txt", R.string.settings_license, AppLinks.LICENSE),
    TERMS("terms_of_use.txt", R.string.settings_terms, AppLinks.TERMS),
    LICENSES("licenses.txt", R.string.settings_licenses, AppLinks.LICENSES)
}
