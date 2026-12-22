package com.ogneliss.dialer.sms

import androidx.compose.runtime.Immutable
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * ВИЗИТКИ (vCard) В SMS И MMS (2.11.2).
 *
 * Письмо пользователя: «Карточки контактов, присланные в виде SMS, тоже не сохраняются».
 * Визитка приходит двумя путями:
 * • MMS с частью text/x-vcard (text/vcard, text/directory, файл .vcf) — «Поделиться контактом»
 *   в большинстве приложений SMS. Раньше такая часть становилась вложением, которое пузырь
 *   не рисовал вовсе: сообщение выглядело пустым.
 * • Текстом SMS — блок BEGIN:VCARD … END:VCARD (старые телефоны, часть прошивок): человек
 *   видел служебные строки.
 * Теперь визитка — карточкой в пузыре: имя, номера (касание — шторка номера), «Сохранить» —
 * свой редактор контактов с заполненными полями (VCardHandoff → ContactEditViewModel).
 *
 * ── Что разбирается ────────────────────────────────────────────────────────
 * Версии 2.1, 3.0 и 4.0: перенос строк (строка с пробела или табуляции продолжает прежнюю),
 * QUOTED-PRINTABLE с мягким переносом «=» и CHARSET (2.1), экранирование \n \, \; \\ (3.0, 4.0),
 * группы «item1.TEL», типы TYPE=CELL, TYPE="cell,voice" и голые CELL (2.1), tel: у 4.0.
 * Поля: FN, N, TEL, EMAIL, ORG, TITLE, BDAY, NOTE — то, что умеет редактор (ContactDraft).
 * 2.11.11 (импорт файлов .vcf, VCardFile): ещё NICKNAME, ADR, URL — их редактор не показывает,
 * но пишет в новый контакт, — и PHOTO (base64 и data:) по просьбе [VCards.parseWithPhoto].
 * Прочее (группы, мессенджеры, свои поля прошивок) пропускается. Чистый Kotlin — модульные
 * тесты (VCardsTest, VCardFileTest).
 */
@Immutable
data class VCard(
    /** FN — имя для показа. */
    val formattedName: String = "",
    val family: String = "",
    val given: String = "",
    val middle: String = "",
    val phones: List<Value> = emptyList(),
    val emails: List<Value> = emptyList(),
    val company: String = "",
    val title: String = "",
    /** «1988-12-05» или «--12-05» (без года); пусто — нет или не разобрано. */
    val birthday: String = "",
    val note: String = "",
    /** NICKNAME (2.11.11): первое из перечисленных. */
    val nickname: String = "",
    /** ADR (2.11.11). */
    val addresses: List<Address> = emptyList(),
    /** URL (2.11.11). */
    val websites: List<String> = emptyList()
) {
    @Immutable
    data class Value(val value: String, val kind: Kind)

    /** Адрес из ADR: улица — вместе с «доп. адресом» (квартира, корпус), как в «Контактах» Android. */
    @Immutable
    data class Address(
        val street: String = "",
        val poBox: String = "",
        val city: String = "",
        val region: String = "",
        val postcode: String = "",
        val country: String = "",
        val kind: Kind = Kind.OTHER
    ) {
        val isEmpty: Boolean
            get() = listOf(street, poBox, city, region, postcode, country).all { it.isBlank() }
    }

    enum class Kind { MOBILE, HOME, WORK, FAX, OTHER }

    /** Имя: FN, иначе части N, иначе организация, иначе первый номер. */
    val displayName: String
        get() = formattedName
            .ifBlank { listOf(given, middle, family).filter { it.isNotBlank() }.joinToString(" ") }
            .ifBlank { company }
            .ifBlank { phones.firstOrNull()?.value.orEmpty() }

    /** Сохранять нечего: ни имени, ни организации, ни номера, ни почты. */
    val isEmpty: Boolean get() = displayName.isBlank() && emails.isEmpty()
}

/**
 * Визитка для редактора контактов: кладётся перед переходом на «Новый контакт» и забирается
 * его моделью один раз (как SmsForward.pending). Маршрут несёт имя и номер — после
 * перезапуска процесса редактор откроется хотя бы с ними.
 */
object VCardHandoff {
    /** Визитка и её фото (2.11.11: визитка из файла .vcf — с фото, если оно в ней было). */
    class Offer(val card: VCard, val photo: ByteArray?)

    @Volatile
    private var pending: Offer? = null

    fun offer(card: VCard, photo: ByteArray? = null) {
        pending = Offer(card, photo)
    }

    /** Визитка, если она для этого имени; забирается в любом случае. */
    fun take(name: String): Offer? {
        val offer = pending
        pending = null
        return offer?.takeIf { it.card.displayName.trim() == name.trim() }
    }
}

/** Визитка с фото — разбор с [VCards.parseWithPhoto]; [photo] — байты снимка как в файле. */
class VCardWithPhoto(val card: VCard, val photo: ByteArray?)

object VCards {

    /** Визитка в тексте SMS: где стоит ([start] включительно, [end] — нет) и что в ней. */
    data class Found(val start: Int, val end: Int, val card: VCard)

    /** Больше не разбираем: визитка с фото — десятки КБ, без фото — сотни байт. */
    const val MAX_LENGTH = 64 * 1024

    /** Визитка из файла (2.11.11): с большим фото бывает и мегабайты. */
    const val FILE_CARD_MAX_LENGTH = 8 * 1024 * 1024

    /** Фото больше — пропускаем: столько книга всё равно не хранит. */
    const val PHOTO_MAX_BYTES = 6 * 1024 * 1024

    /** Типы частей MMS с визиткой. */
    private val PART_TYPES = listOf("text/x-vcard", "text/vcard", "text/directory")

    private val BLOCK = Regex(
        "BEGIN:VCARD.*?END:VCARD",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private val FULL_DATE = Regex("""^(\d{4})-?(\d{2})-?(\d{2})$""")
    private val NO_YEAR = Regex("""^--(\d{2})-?(\d{2})$""")

    /** Часть MMS — визитка: по типу или по имени файла. */
    fun isCardPart(contentType: String, name: String?): Boolean =
        PART_TYPES.any { contentType.startsWith(it, ignoreCase = true) } ||
            name?.endsWith(".vcf", ignoreCase = true) == true

    /** Визитки в тексте: блоки BEGIN:VCARD … END:VCARD, которые удалось разобрать. */
    fun find(text: String): List<Found> {
        if (text.length > MAX_LENGTH || !text.contains("BEGIN:VCARD", ignoreCase = true)) return emptyList()
        return BLOCK.findAll(text).mapNotNull { m ->
            parse(m.value)?.let { Found(m.range.first, m.range.last + 1, it) }
        }.toList()
    }

    /**
     * Визитка для строки списка и уведомления: имя из текста или части MMS; «» — визитка
     * частью MMS, текст которой не читали (список — без вложений); null — визитки нет.
     */
    fun previewName(message: Message): String? {
        find(message.body).firstOrNull()?.let { return it.card.displayName }
        message.attachments.firstNotNullOfOrNull { a -> a.text?.let { find(it).firstOrNull()?.card?.displayName } }
            ?.let { return it }
        return if (message.attachments.any { isCardPart(it.contentType, it.name) }) "" else null
    }

    /** Текст без визиток — что показать рядом с карточкой; пусто — только карточки. */
    fun textWithout(text: String, found: List<Found>): String {
        if (found.isEmpty()) return text
        val sb = StringBuilder()
        var at = 0
        found.forEach { f ->
            sb.append(text, at, f.start)
            at = f.end
        }
        sb.append(text, at, text.length)
        return sb.toString().trim()
    }

    /** Одна визитка: блок от BEGIN:VCARD до END:VCARD; null — не визитка или в ней пусто. */
    fun parse(block: String): VCard? = parseBlock(block, MAX_LENGTH, withPhoto = false)?.card

    /**
     * Визитка из файла (2.11.11): предел больше, фото — по просьбе [withPhoto]. Без фото
     * список читается быстро и не держит снимки в памяти; фото берутся при записи.
     */
    fun parseWithPhoto(block: String, withPhoto: Boolean = true): VCardWithPhoto? =
        parseBlock(block, FILE_CARD_MAX_LENGTH, withPhoto)

    private fun parseBlock(block: String, maxLength: Int, withPhoto: Boolean): VCardWithPhoto? {
        if (block.length > maxLength) return null
        var card = VCard()
        var inside = false
        var photo: ByteArray? = null
        val phones = ArrayList<VCard.Value>()
        val emails = ArrayList<VCard.Value>()
        val addresses = ArrayList<VCard.Address>()
        val websites = ArrayList<String>()
        for (line in unfold(block)) {
            val prop = Property.of(line) ?: continue
            if (!inside) {
                if (prop.name == "BEGIN" && prop.raw.trim().equals("VCARD", ignoreCase = true)) inside = true
                continue
            }
            when (prop.name) {
                "END" -> if (prop.raw.trim().equals("VCARD", ignoreCase = true)) break
                "FN" -> card = card.copy(formattedName = prop.text())
                "N" -> {
                    val p = prop.components()
                    card = card.copy(
                        family = p.getOrElse(0) { "" },
                        given = p.getOrElse(1) { "" },
                        middle = p.getOrElse(2) { "" }
                    )
                }
                "TEL" -> phone(prop.text())?.let { phones += VCard.Value(it, phoneKind(prop.types)) }
                "EMAIL" -> prop.text().removePrefix("mailto:").trim()
                    .takeIf { '@' in it }
                    ?.let { emails += VCard.Value(it, emailKind(prop.types)) }
                // Организация;Отдел — в контакте одно поле «Организация»
                "ORG" -> card = card.copy(company = prop.components().firstOrNull { it.isNotBlank() }.orEmpty())
                "TITLE" -> card = card.copy(title = prop.text())
                "BDAY" -> card = card.copy(birthday = birthday(prop.text()))
                "NOTE" -> card = card.copy(note = prop.text())
                "NICKNAME" -> if (card.nickname.isEmpty()) {
                    card = card.copy(nickname = splitUnescaped(prop.decodedRaw(), ',').map { unescape(it).trim() }
                        .firstOrNull { it.isNotEmpty() }.orEmpty())
                }
                "ADR" -> address(prop.components(), addressKind(prop.types)).takeUnless { it.isEmpty }?.let { addresses += it }
                "URL" -> prop.text().takeIf { it.isNotEmpty() }?.let { websites += it }
                "PHOTO" -> if (withPhoto && photo == null) photo = photo(prop)
            }
        }
        if (!inside) return null
        card = card.copy(
            phones = phones.distinctBy { it.value.filter(Char::isDigit) },
            emails = emails.distinctBy { it.value.lowercase() },
            addresses = addresses.distinct(),
            websites = websites.distinct()
        )
        return if (card.isEmpty) null else VCardWithPhoto(card, photo)
    }

    /** ADR: п/я; доп. адрес; улица; город; регион; индекс; страна. */
    private fun address(p: List<String>, kind: VCard.Kind): VCard.Address {
        fun at(i: Int) = p.getOrElse(i) { "" }.trim()
        val street = listOf(at(2), at(1)).filter { it.isNotEmpty() }.joinToString(" ")
        return VCard.Address(
            street = street, poBox = at(0), city = at(3), region = at(4), postcode = at(5), country = at(6), kind = kind
        )
    }

    private fun addressKind(types: Set<String>): VCard.Kind = when {
        "work" in types -> VCard.Kind.WORK
        "home" in types -> VCard.Kind.HOME
        else -> VCard.Kind.OTHER
    }

    /**
     * PHOTO: base64 (2.1 «ENCODING=BASE64», 3.0 «ENCODING=b») или «data:image/…;base64,…» (4.0).
     * Ссылки (VALUE=URI, http) не скачиваются: в сеть импорт не ходит.
     */
    private fun photo(prop: Property): ByteArray? {
        val raw = prop.raw.trim()
        val base64 = when {
            raw.startsWith("data:", ignoreCase = true) ->
                raw.substringAfter(',', "").takeIf { raw.substringBefore(',').contains("base64", ignoreCase = true) }
            prop.params.any { it.first == "ENCODING" && (it.second.equals("B", true) || it.second.equals("BASE64", true)) } -> raw
            else -> null
        } ?: return null
        if (base64.length > PHOTO_MAX_BYTES / 3 * 4 + 1024) return null
        return runCatching { java.util.Base64.getMimeDecoder().decode(base64) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Логические строки: перенос 3.0/4.0 (строка с пробела или табуляции продолжает прежнюю,
     * сам пробел — часть переноса) и мягкий перенос QUOTED-PRINTABLE («=» в конце строки).
     * 2.11.11: base64 версии 2.1 (фото) идёт строками без отступа и без «:» — они тоже
     * продолжают свойство; строка собирается в StringBuilder — фото в сотни строк
     * не копируется заново на каждой.
     */
    internal fun unfold(block: String): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var has = false
        var qp = false
        var base64 = false
        fun endProperty() {
            if (has) out += current.toString()
            current.setLength(0)
            has = false
        }
        for (line in block.split("\r\n", "\n", "\r")) {
            when {
                has && qp && current.endsWith('=') -> {
                    current.setLength(current.length - 1)
                    current.append(line)
                }
                has && line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t') -> current.append(line, 1, line.length)
                has && base64 && line.isNotBlank() && ':' !in line -> current.append(line.trim())
                line.isBlank() -> {
                    // Пустая строка заканчивает base64 версии 2.1
                    base64 = false
                }
                else -> {
                    endProperty()
                    current.append(line)
                    has = true
                    val head = line.substringBefore(':')
                    qp = head.contains("QUOTED-PRINTABLE", ignoreCase = true)
                    base64 = isBase64Head(head)
                }
            }
        }
        endProperty()
        return out
    }

    /** Начало свойства с base64: «;ENCODING=BASE64», «;ENCODING=b», голое «;BASE64» (2.1). */
    private fun isBase64Head(head: String): Boolean =
        head.split(';').drop(1).any { p ->
            val v = p.substringAfter('=').trim().trim('"')
            v.equals("BASE64", ignoreCase = true) ||
                (p.substringBefore('=').trim().equals("ENCODING", ignoreCase = true) && v.equals("B", ignoreCase = true))
        }

    /** Номер из TEL: без «tel:» и параметров ссылки; меньше трёх цифр — не номер. */
    internal fun phone(value: String): String? {
        val v = value.trim().removePrefix("tel:").substringBefore(';').trim()
        return v.takeIf { s -> s.count(Char::isDigit) >= 3 }
    }

    private fun phoneKind(types: Set<String>): VCard.Kind = when {
        "fax" in types -> VCard.Kind.FAX
        "cell" in types || "mobile" in types || "iphone" in types -> VCard.Kind.MOBILE
        "work" in types -> VCard.Kind.WORK
        "home" in types -> VCard.Kind.HOME
        else -> VCard.Kind.OTHER
    }

    private fun emailKind(types: Set<String>): VCard.Kind = when {
        "work" in types -> VCard.Kind.WORK
        "home" in types -> VCard.Kind.HOME
        else -> VCard.Kind.OTHER
    }

    /** «1988-12-05», «19881205», «1988-12-05T00:00:00Z» → «1988-12-05»; «--1205» → «--12-05». */
    internal fun birthday(value: String): String {
        val s = value.trim().substringBefore('T')
        FULL_DATE.matchEntire(s)?.let { m ->
            val (y, mo, d) = m.destructured
            return if (valid(mo, d)) "$y-$mo-$d" else ""
        }
        NO_YEAR.matchEntire(s)?.let { m ->
            val (mo, d) = m.destructured
            return if (valid(mo, d)) "--$mo-$d" else ""
        }
        return ""
    }

    private fun valid(month: String, day: String): Boolean =
        month.toInt() in 1..12 && day.toInt() in 1..31

    /** QUOTED-PRINTABLE: «=D0=90» → байты → строка в [charset]. */
    internal fun quotedPrintable(s: String, charset: Charset): String {
        val out = ByteArrayOutputStream()
        val literal = StringBuilder()
        fun flush() {
            if (literal.isNotEmpty()) {
                out.write(literal.toString().toByteArray(charset))
                literal.setLength(0)
            }
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hi = if (c == '=' && i + 2 <= s.lastIndex) Character.digit(s[i + 1], 16) else -1
            val lo = if (hi >= 0) Character.digit(s[i + 2], 16) else -1
            if (hi >= 0 && lo >= 0) {
                flush()
                out.write(hi * 16 + lo)
                i += 3
            } else {
                literal.append(c)
                i++
            }
        }
        flush()
        return String(out.toByteArray(), charset)
    }

    /** Снять экранирование 3.0/4.0: \n \N — перевод строки, \, \; \\ — сам знак. */
    internal fun unescape(s: String): String {
        if ('\\' !in s) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',', ';', '\\', ':' -> sb.append(n)
                    else -> sb.append(c).append(n)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    /** Разбить по [sep], кроме экранированного «\sep». */
    internal fun splitUnescaped(s: String, sep: Char): List<String> {
        val parts = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' && i + 1 < s.length -> {
                    sb.append(c).append(s[i + 1])
                    i += 2
                    continue
                }
                c == sep -> {
                    parts += sb.toString()
                    sb.setLength(0)
                }
                else -> sb.append(c)
            }
            i++
        }
        parts += sb.toString()
        return parts
    }

    /** Свойство визитки: «item1.TEL;TYPE=CELL:+7 900…» → имя, параметры, значение. */
    private class Property(
        val name: String,
        val params: List<Pair<String, String>>,
        val raw: String
    ) {
        /** Типы в нижнем регистре: TYPE=CELL,VOICE; TYPE="cell,voice"; голые CELL (2.1). */
        val types: Set<String>
            get() = params.filter { it.first == "TYPE" }
                .flatMap { it.second.split(',') }
                .map { it.trim().trim('"').lowercase() }
                .filter { it.isNotEmpty() }
                .toSet()

        /** Значение без разбора экранирования — для списков через запятую (NICKNAME). */
        fun decodedRaw(): String = decoded()

        private fun decoded(): String {
            val qp = params.any { it.first == "ENCODING" && it.second.equals("QUOTED-PRINTABLE", ignoreCase = true) }
            if (!qp) return raw
            val charset = params.firstOrNull { it.first == "CHARSET" }
                ?.let { runCatching { Charset.forName(it.second.trim('"')) }.getOrNull() }
                ?: Charsets.UTF_8
            return quotedPrintable(raw, charset)
        }

        fun text(): String = unescape(decoded()).trim()

        fun components(): List<String> = splitUnescaped(decoded(), ';').map { unescape(it).trim() }

        companion object {
            private val ENCODINGS = setOf("QUOTED-PRINTABLE", "BASE64", "B", "8BIT", "7BIT")

            fun of(line: String): Property? {
                var quoted = false
                var colon = -1
                for (i in line.indices) {
                    when (line[i]) {
                        '"' -> quoted = !quoted
                        ':' -> if (!quoted) {
                            colon = i
                            break
                        }
                    }
                }
                if (colon <= 0) return null
                val head = splitParams(line.substring(0, colon))
                val name = head.first().substringAfterLast('.').trim().uppercase()
                if (name.isEmpty()) return null
                val params = head.drop(1).map { p ->
                    val eq = p.indexOf('=')
                    if (eq > 0) p.substring(0, eq).trim().uppercase() to p.substring(eq + 1).trim()
                    else {
                        val bare = p.trim()
                        (if (bare.uppercase() in ENCODINGS) "ENCODING" else "TYPE") to bare
                    }
                }
                return Property(name, params, line.substring(colon + 1))
            }

            /** Параметры через «;», кроме «;» в кавычках. */
            private fun splitParams(head: String): List<String> {
                val parts = ArrayList<String>()
                val sb = StringBuilder()
                var quoted = false
                head.forEach { c ->
                    when {
                        c == '"' -> {
                            quoted = !quoted
                            sb.append(c)
                        }
                        c == ';' && !quoted -> {
                            parts += sb.toString()
                            sb.setLength(0)
                        }
                        else -> sb.append(c)
                    }
                }
                parts += sb.toString()
                return parts
            }
        }
    }
}
