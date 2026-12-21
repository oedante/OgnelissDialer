package com.ogneliss.dialer.ui.conversation

/**
 * СМАЙЛЫ ДЛЯ ПАНЕЛИ В СТРОКЕ ВВОДА (2.11.6).
 *
 * Автор: «Нужно добавить панель со смайликами или возможность выбора смайлов
 * с запоминанием последних выбранных».
 *
 * ── Свой набор, а не библиотека ─────────────────────────────────────────────
 * Готовая панель (androidx emoji2-emojipicker) — View со своей разметкой: в теме
 * и форме приложения не живёт, и это новая зависимость. Здесь — частые смайлы
 * по разделам, как в клавиатурах: люди, природа, еда, занятия, путешествия,
 * предметы, символы. Флагов нет. Полный набор с оттенками кожи остаётся
 * у клавиатуры телефона — панель для быстрого выбора, а не замена ей.
 * Рисует их шрифт телефона: чего он не знает (старый Android), то панель
 * не показывает (EmojiPanel, Paint.hasGlyph), — пустых квадратов не бывает.
 *
 * Строки — смайлы через пробел; порядок — как в клавиатурах.
 */
internal object EmojiCatalog {

    enum class Section { SMILEYS, NATURE, FOOD, ACTIVITIES, TRAVEL, OBJECTS, SYMBOLS }

    /** Сколько недавних помнить: четыре ряда по восемь. */
    const val RECENT_MAX = 32

    /** Смайлы раздела по порядку, без повторов. */
    fun of(section: Section): List<String> = split(
        when (section) {
            Section.SMILEYS -> SMILEYS
            Section.NATURE -> NATURE
            Section.FOOD -> FOOD
            Section.ACTIVITIES -> ACTIVITIES
            Section.TRAVEL -> TRAVEL
            Section.OBJECTS -> OBJECTS
            Section.SYMBOLS -> SYMBOLS
        }
    )

    internal fun split(raw: String): List<String> = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()

    private const val SMILEYS = """
        😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 ☺️ 😚 😙 😋 😛 😜 🤪 😝 🤑
        🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🤧 🥵 🥶 🥴
        😵 🤯 🤠 🥳 😎 🤓 🧐 😕 😟 🙁 ☹️ 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞
        😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 💩 🤡 👻 👽 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾 🙈 🙉 🙊
        💋 💌 💘 💝 💖 💗 💓 💞 💕 💟 ❣️ 💔 ❤️ 🧡 💛 💚 💙 💜 🤎 🖤 🤍 💯 💢 💥 💫 💦 💨
        💬 💭 💤 👋 🤚 🖐️ ✋ 🖖 👌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏
        🙌 👐 🤲 🤝 🙏 ✍️ 💅 🤳 💪 👀 👁️ 👅 👄 👶 🧒 👦 👧 🧑 👱 👨 🧔 👩 🧓 👴 👵 🙍 🙎
        🙅 🙆 💁 🙋 🙇 🤦 🤷 👮 👷 💂 🕵️ 👸 🤴 👰 🤵 🤰 🤱 👼 🎅 🤶 🦸 🧙 🧚 🧜 🧝 💆 💇
        🚶 🏃 💃 🕺 👯 👫 👬 👭 💏 💑 👪 🗣️ 👤 👥 👣
    """

    private const val NATURE = """
        🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐽 🐸 🐵 🐔 🐧 🐦 🐤 🐣 🐥 🦆 🦅 🦉 🦇 🐺
        🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐜 🦗 🕷️ 🐢 🐍 🦎 🦖 🦕 🐙 🦑 🦐 🦞 🦀 🐡 🐠 🐟 🐬 🐳 🐋
        🦈 🐊 🐅 🐆 🦓 🦍 🐘 🦛 🦏 🐪 🐫 🦒 🦘 🐃 🐂 🐄 🐎 🐖 🐏 🐑 🦙 🐐 🦌 🐕 🐩 🐈 🐓
        🦃 🦚 🦜 🦢 🕊️ 🐇 🦝 🦡 🦦 🦥 🐁 🐀 🐿️ 🦔 🐾 🐉 🐲 🌵 🎄 🌲 🌳 🌴 🌱 🌿 ☘️ 🍀
        🎍 🎋 🍃 🍂 🍁 🍄 🐚 🌾 💐 🌷 🌹 🥀 🌺 🌸 🌼 🌻 🌞 🌝 🌛 🌜 🌚 🌕 🌖 🌗 🌘 🌑 🌒
        🌓 🌔 🌙 🌎 🌍 🌏 🪐 ⭐ 🌟 ✨ ⚡ ☄️ 🔥 🌪️ 🌈 ☀️ 🌤️ ⛅ 🌥️ ☁️ 🌦️ 🌧️ ⛈️ 🌩️ 🌨️ ❄️
        ☃️ ⛄ 🌬️ 💧 ☔ ☂️ 🌊 🌫️
    """

    private const val FOOD = """
        🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍈 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🥬 🥒 🌶️ 🌽 🥕 🧄
        🧅 🥔 🍠 🥐 🥯 🍞 🥖 🥨 🧀 🥚 🍳 🧈 🥞 🧇 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🥙 🧆 🌮
        🌯 🥗 🥘 🥫 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍙 🍚 🍘 🍥 🥠 🍢 🍡 🍧 🍨 🍦 🥧 🧁 🍰 🎂
        🍮 🍭 🍬 🍫 🍿 🍩 🍪 🌰 🥜 🍯 🥛 🍼 ☕ 🍵 🧃 🥤 🍶 🍺 🍻 🥂 🍷 🥃 🍸 🍹 🧉 🍾
        🧊 🥄 🍴 🍽️ 🥣 🥡 🥢 🧂
    """

    private const val ACTIVITIES = """
        ⚽ 🏀 🏈 ⚾ 🥎 🎾 🏐 🏉 🥏 🎱 🏓 🏸 🏒 🏑 🥍 🏏 🥅 ⛳ 🎣 🤿 🥊 🥋 🎽 🛹 🛷 ⛸️
        🥌 🎿 ⛷️ 🏂 🏋️ 🤸 🤺 ⛹️ 🤾 🏌️ 🏇 🧘 🏄 🏊 🤽 🚣 🧗 🚵 🚴 🏆 🥇 🥈 🥉 🏅 🎖️ 🏵️
        🎗️ 🎫 🎟️ 🎪 🤹 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🪕 🎻 🎲 ♟️ 🎯 🎳 🎮 🎰 🧩 🎉
        🎊 🎈 🎁 🎀 🎃 🎆 🎇 🧨 🎐 🎑 🎎 🧧
    """

    private const val TRAVEL = """
        🚗 🚕 🚙 🚌 🚎 🏎️ 🚓 🚑 🚒 🚐 🚚 🚛 🚜 🛴 🚲 🛵 🏍️ 🛺 🚨 🚔 🚍 🚘 🚖 🚡 🚠 🚟
        🚃 🚋 🚞 🚝 🚄 🚅 🚈 🚂 🚆 🚇 🚊 🚉 ✈️ 🛫 🛬 🛩️ 💺 🛰️ 🚀 🛸 🚁 🛶 ⛵ 🚤 🛥️ 🛳️
        ⛴️ 🚢 ⚓ ⛽ 🚧 🚦 🚥 🚏 🗺️ 🗿 🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ ⛱️ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️
        🗻 🏕️ ⛺ 🏠 🏡 🏘️ 🏚️ 🏗️ 🏭 🏢 🏬 🏣 🏤 🏥 🏦 🏨 🏪 🏫 🏩 💒 🏛️ ⛪ 🕌 🕍 🕋 ⛩️
        🗾 🏞️ 🌅 🌄 🌠 🌇 🌆 🏙️ 🌃 🌌 🌉 🌁
    """

    private const val OBJECTS = """
        ⌚ 📱 📲 💻 ⌨️ 🖥️ 🖨️ 🖱️ 💽 💾 💿 📀 📼 📷 📸 📹 🎥 📽️ 🎞️ 📞 ☎️ 📟 📠 📺 📻 🎙️
        ⏱️ ⏲️ ⏰ 🕰️ ⌛ ⏳ 📡 🔋 🔌 💡 🔦 🕯️ 🧯 💸 💵 💴 💶 💷 💰 💳 💎 ⚖️ 🧰 🔧 🔨 🛠️
        ⛏️ 🔩 ⚙️ 🧱 🧲 🔮 📿 🧿 💈 ⚗️ 🔭 🔬 💊 💉 🧬 🦠 🧪 🌡️ 🧹 🧺 🧻 🚿 🛁 🧼 🧽 🧴
        🛎️ 🔑 🗝️ 🚪 🛋️ 🛏️ 🧸 🖼️ 🛍️ 🛒 🏮 ✉️ 📩 📨 📧 📥 📤 📦 🏷️ 📪 📫 📬 📭 📮 📯 📜
        📃 📄 📑 🧾 📊 📈 📉 🗒️ 🗓️ 📆 📅 🗑️ 📇 🗃️ 🗳️ 🗄️ 📋 📁 📂 🗂️ 🗞️ 📰 📓 📔 📒 📕
        📗 📘 📙 📚 📖 🔖 🧷 🔗 📎 🖇️ 📐 📏 🧮 📌 📍 ✂️ 🖊️ 🖋️ ✒️ 🖌️ 🖍️ 📝 ✏️ 🔍 🔎 🔏
        🔐 🔒 🔓
    """

    private const val SYMBOLS = """
        ✅ ☑️ ✔️ ❌ ❎ ➕ ➖ ➗ ✖️ ♾️ ‼️ ⁉️ ❓ ❔ ❗ ❕ 〰️ ➰ ➿ 💲 💱 ™️ ©️ ®️ ⚠️ 🚸 ⛔ 🚫
        🛑 📛 🔞 📵 🚭 ♻️ 🔰 ⚜️ 🔱 〽️ ✳️ ✴️ ❇️ 💠 🌀 ♨️ 🆘 🆗 🆙 🆒 🆕 🆓 🆔 🆚 🅰️ 🅱️ 🆎 🆑
        🅾️ 🅿️ Ⓜ️ ℹ️ 🏧 ♿ 🚻 🚹 🚺 🚼 🚾 🚮 📶 📳 📴 🔣 🔤 🔡 🔠 🔢 0️⃣ 1️⃣ 2️⃣ 3️⃣ 4️⃣
        5️⃣ 6️⃣ 7️⃣ 8️⃣ 9️⃣ 🔟 #️⃣ *️⃣ ▶️ ⏸️ ⏯️ ⏹️ ⏺️ ⏭️ ⏮️ ⏩ ⏪ ⏫ ⏬ ◀️ 🔼 🔽 ➡️ ⬅️ ⬆️ ⬇️
        ↗️ ↘️ ↙️ ↖️ ↕️ ↔️ ↪️ ↩️ ⤴️ ⤵️ 🔀 🔁 🔂 🔄 🔃 🔙 🔚 🔛 🔜 🔝 🎵 🎶 🔈 🔇 🔉 🔊 🔔 🔕
        📣 📢 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 🟫 ⬛ ⬜ 🔺 🔻 🔸 🔹 🔶 🔷 🔳 🔲
        ▪️ ▫️ ◾ ◽ ◼️ ◻️ ♠️ ♣️ ♥️ ♦️ 🃏 🎴 🀄 ♈ ♉ ♊ ♋ ♌ ♍ ♎ ♏ ♐ ♑ ♒ ♓ ⛎ ☮️ ☯️ ⚛️ ☢️ ☣️
        🕐 🕑 🕒 🕓 🕔 🕕 🕖 🕗 🕘 🕙 🕚 🕛
    """
}

/**
 * Правка текста смайлами (2.11.6) — без Compose, чтобы проверялась юнит-тестом.
 * Позиции — индексы символов строки (UTF-16), как у TextRange.
 */
internal object EmojiEditing {

    /** Текст и курсор после правки. */
    data class Edit(val text: String, val cursor: Int)

    /** Смайл — вместо выделения [selStart]…[selEnd] (или у курсора), курсор — за ним. */
    fun insert(text: String, selStart: Int, selEnd: Int, emoji: String): Edit {
        val from = minOf(selStart, selEnd).coerceIn(0, text.length)
        val to = maxOf(selStart, selEnd).coerceIn(0, text.length)
        return Edit(text.substring(0, from) + emoji + text.substring(to), from + emoji.length)
    }

    /**
     * «Стереть» панели: выделение — целиком, иначе знак перед курсором — целиком,
     * со всеми его частями: «👍🏽» и «👨‍👩‍👧» — одно касание, а не половина смайла.
     */
    fun deleteBefore(text: String, selStart: Int, selEnd: Int): Edit {
        val from = minOf(selStart, selEnd).coerceIn(0, text.length)
        val to = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (from != to) return Edit(text.substring(0, from) + text.substring(to), from)
        if (from == 0) return Edit(text, 0)
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(text)
        val prev = it.preceding(from).takeIf { p -> p != java.text.BreakIterator.DONE } ?: 0
        return Edit(text.substring(0, prev) + text.substring(from), prev)
    }

    /** Недавние: выбранный — первым, без повторов, не больше [max]. */
    fun pushRecent(recent: List<String>, emoji: String, max: Int = EmojiCatalog.RECENT_MAX): List<String> =
        (listOf(emoji) + recent.filter { it != emoji }).take(max)
}
