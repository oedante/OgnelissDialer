package com.ogneliss.dialer.data

/**
 * ══════════════════════════════════════════════════════════════════════════
 * МЕССЕНДЖЕРЫ ПО НОМЕРАМ КОНТАКТА (2.11.8)
 * ══════════════════════════════════════════════════════════════════════════
 * Вопрос пользователя с 4PDA: в «Ещё» журнала и контактов есть WhatsApp
 * и Telegram, но у человека несколько номеров и на каждом свои мессенджеры —
 * по какому из них откроется чат? И у номера в карточке контакта, по
 * долгому нажатию, мессенджеров не было вовсе.
 *
 * Было: «Ещё» открывало мессенджер молча — на номере строки журнала, если
 * он там есть, иначе на первом попавшемся (DialingPart.openMessenger).
 * Человек не видел, куда уйдёт сообщение.
 *
 * Стало:
 * • в «Ещё» мессенджер, который у контакта на одном номере, — одна кнопка,
 *   как раньше; на нескольких — по кнопке на номер, с последними цифрами
 *   («WhatsApp …45-67»); номер записи (строка журнала, основной номер
 *   контакта) — первым;
 * • в карточках номера (долгое нажатие на номер в карточке контакта) —
 *   мессенджеры именно этого номера.
 *
 * ── Как номер мессенджера сравнивается с номером книги ─────────────────────
 * Мессенджеры пишут номер в свою строку книги без восьмёрки и пробелов:
 * «79001234567@s.whatsapp.net». В книге он может стоять как «8 900 …».
 * Сравниваем по последним десяти цифрам — так же номера сопоставляются
 * с контактами в журнале и SMS. Короче семи цифр — не номер.
 *
 * ── Строка без номера ──────────────────────────────────────────────────────
 * У Telegram номер берётся только из подписи строки, и его там бывает нет.
 * Такую строку можно приписать номеру, только если номер у контакта один;
 * иначе неизвестно, чей это Telegram, и у номера его не показываем.
 * В «Ещё» она остаётся одной кнопкой без цифр, как раньше.
 */
object NumberMessengers {

    /** Ключ сравнения номеров: последние 10 цифр; null — не номер. */
    fun key(number: String?): String? {
        val digits = number?.filter { it.isDigit() } ?: return null
        if (digits.length < MIN_DIGITS) return null
        return digits.takeLast(KEY_DIGITS)
    }

    /**
     * Мессенджеры этого номера — по одной строке книги на мессенджер,
     * в порядке [links].
     *
     * @param numbersCount сколько номеров у контакта в книге: строку без
     *        номера отдаём только единственному
     */
    fun forNumber(
        links: List<ContactMessengers.Link>,
        number: String,
        numbersCount: Int
    ): List<ContactMessengers.Link> {
        val target = key(number) ?: return emptyList()
        return links.filter { link ->
            val own = key(link.e164)
            if (own != null) own == target else numbersCount == 1
        }.distinctBy { it.kind }
    }

    /** Кнопка мессенджера в «Ещё». */
    data class Choice(
        val link: ContactMessengers.Link,
        /** Подписать номер: этот мессенджер у контакта на нескольких номерах. */
        val showNumber: Boolean
    )

    /**
     * Кнопки мессенджеров для «Ещё»: порядок мессенджеров — как в [links];
     * внутри мессенджера — номер записи [firstNumber] первым, остальные
     * в порядке книги. Один номер с мессенджером — одна кнопка без цифр.
     */
    fun choices(links: List<ContactMessengers.Link>, firstNumber: String?): List<Choice> {
        val first = key(firstNumber)
        return links.map { it.kind }.distinct().flatMap { kind ->
            val ofKind = links.filter { it.kind == kind }
            val numbered = ofKind.filter { key(it.e164) != null }.distinctBy { key(it.e164) }
            // Строка без номера рядом со строками с номером — скорее всего тот же
            // человек из второй записи книги: лишняя кнопка без цифр только путала бы
            val shown = numbered.ifEmpty { ofKind.take(1) }
                .sortedBy { if (first != null && key(it.e164) == first) 0 else 1 }
            shown.map { Choice(it, showNumber = shown.size > 1) }
        }
    }

    private const val MIN_DIGITS = 7
    private const val KEY_DIGITS = 10
}
