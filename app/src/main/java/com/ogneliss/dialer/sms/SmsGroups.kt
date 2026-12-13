package com.ogneliss.dialer.sms

import androidx.compose.runtime.Immutable

/**
 * ГРУППЫ SMS — КАК ЧАТ (2.10.4).
 *
 * Автор, 13.12.2026 (снимок чата Telegram): «пользователь может создать не только папку,
 * а группу аналогично чату в телеграмм. Все входящие смс будут отображаться именно там.
 * Ответ на смс через сдвиг влево сообщения в чате. Ответ высылается только одному
 * конкретному абоненту… в общей ленте смс нужно отображать… счётчик непрочитанных.
 * Можно предусмотреть закрепление и скрытие группы». И вторым снимком (список чатов):
 * «группа отображается в общей ленте как переписка с абонентом, но со своим названием…
 * вместо всех аватаров наложением — выбор пользователем цвета и пиктограммы группы».
 *
 * ── Что это ────────────────────────────────────────────────────────────────
 * Группа — не переписка хранилища (групповых SMS не бывает), а собранные вместе
 * переписки нескольких абонентов. В общем списке их строк нет — вместо них одна строка
 * группы: значок её цвета, название, «Имя: последнее сообщение», время и непрочитанные.
 * В самой группе — общая лента; ответ уходит одному абоненту (GroupChatScreen).
 *
 * ── Правила ────────────────────────────────────────────────────────────────
 * • Абонент — ключ smsPinKey (E.164 или буквенный отправитель без регистра): «8 912…»
 *   и «+7 912…» — один участник.
 * • Абонент — только в одной группе: иначе непонятно, где его сообщения. Добавили
 *   в другую — из прежней он уходит ([save]).
 * • Группа без участников не хранится.
 * • Закреплённая — сверху списка, над закреплёнными переписками. Скрытая — не видна
 *   в общем списке, её открывают из шторки «Фильтры» (там все группы).
 *
 * ── Хранение ───────────────────────────────────────────────────────────────
 * Строкой настройки sms_groups (Prefs.smsGroups): группа — строка, поля через табуляцию,
 * участники через запятую; в названии и ключах табуляция, перевод строки, запятая
 * и знак процента записываются как %09, %0A, %2C, %25. Чистый Kotlin — модульные тесты.
 */
@Immutable
data class SmsGroup(
    val id: String,
    val name: String,
    /** Ключи участников (smsPinKey), в порядке добавления. */
    val members: List<String>,
    /** Номер тона палитры портретов (AvatarPalette.toneAt). */
    val color: Int = 0,
    /** Номер значка (SmsGroupIcons). */
    val icon: Int = 0,
    val pinned: Boolean = false,
    val hidden: Boolean = false,
    /** Когда создана — место в списке, пока сообщений нет. */
    val created: Long = 0L
)

object SmsGroups {

    /** Название — не длиннее: строка списка и шапка чата в одну строку. */
    const val NAME_MAX = 40

    fun parse(raw: String?): List<SmsGroup> {
        if (raw.isNullOrBlank()) return emptyList()
        val seenIds = HashSet<String>()
        val taken = HashSet<String>()
        return raw.split('\n').mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 7) return@mapNotNull null
            val id = unescape(f[0]).trim()
            if (id.isEmpty() || !seenIds.add(id)) return@mapNotNull null
            val members = f[6].split(',').map { unescape(it).trim() }.filter { it.isNotEmpty() }
                // Один абонент — одна группа: при повторе остаётся первая
                .filter { taken.add(it) }
            if (members.isEmpty()) return@mapNotNull null
            SmsGroup(
                id = id,
                name = unescape(f[1]).trim().take(NAME_MAX),
                members = members,
                color = f[2].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                icon = f[3].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                pinned = 'p' in f[4],
                hidden = 'h' in f[4],
                created = f[5].toLongOrNull() ?: 0L
            )
        }
    }

    fun encode(groups: List<SmsGroup>): String = groups
        .filter { it.members.isNotEmpty() }
        .joinToString("\n") { g ->
            listOf(
                escape(g.id),
                escape(g.name.take(NAME_MAX)),
                g.color.toString(),
                g.icon.toString(),
                (if (g.pinned) "p" else "") + (if (g.hidden) "h" else ""),
                g.created.toString(),
                g.members.joinToString(",") { escape(it) }
            ).joinToString("\t")
        }

    /** Ключ абонента → его группа. */
    fun index(groups: List<SmsGroup>): Map<String, SmsGroup> = buildMap {
        groups.forEach { g -> g.members.forEach { if (it !in this) put(it, g) } }
    }

    /**
     * Сохранить [group] (новую или изменённую): её участники уходят из других групп,
     * опустевшие группы удаляются. Новая — в конец списка.
     */
    fun save(groups: List<SmsGroup>, group: SmsGroup): List<SmsGroup> {
        val members = group.members.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val saved = group.copy(name = group.name.trim().take(NAME_MAX), members = members)
        val updated = groups.map { g ->
            if (g.id == group.id) saved else g.copy(members = g.members.filterNot { it in members })
        }
        val result = if (groups.any { it.id == group.id }) updated else updated + saved
        return result.filter { it.members.isNotEmpty() }
    }

    fun remove(groups: List<SmsGroup>, id: String): List<SmsGroup> = groups.filterNot { it.id == id }

    /** Новый id: время создания в base36, при совпадении — с суффиксом. */
    fun newId(now: Long, groups: List<SmsGroup>): String {
        val base = "g" + now.toString(36)
        if (groups.none { it.id == base }) return base
        var n = 2
        while (groups.any { it.id == "$base-$n" }) n++
        return "$base-$n"
    }

    private fun escape(s: String): String = buildString {
        s.forEach { c ->
            when (c) {
                '%' -> append("%25")
                '\t' -> append("%09")
                '\n' -> append("%0A")
                '\r' -> append("%0D")
                ',' -> append("%2C")
                else -> append(c)
            }
        }
    }

    private fun unescape(s: String): String {
        if ('%' !in s) return s
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val code = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (code != null) {
                    out.append(code.toChar())
                    i += 3
                    continue
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }
}
