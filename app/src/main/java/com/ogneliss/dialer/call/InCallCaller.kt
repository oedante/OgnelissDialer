package com.ogneliss.dialer.call

/*
 * Кто звонит: имя, номер, оператор и SIM, портрет (2.9.19, техдолг, этап 5:
 * вынесено из InCallActivity.kt).
 */

import com.ogneliss.dialer.util.Initials
import com.ogneliss.dialer.ui.theme.AvatarPalette
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import com.ogneliss.dialer.ui.theme.Space
import com.ogneliss.dialer.ui.theme.OgnelissIcons
import com.ogneliss.dialer.ui.components.FitText
import com.ogneliss.dialer.ui.theme.danger
import com.ogneliss.dialer.ui.theme.FlowUi
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.ogneliss.dialer.data.NoteDisplay
import com.ogneliss.dialer.util.PhoneFormatter

/**
 * КТО ЗВОНИТ: ИМЯ ИЛИ ЗАМЕТКА, НОМЕР, ПОМЕТКА.
 *
 * ── Три случая ─────────────────────────────────────────────────────────────
 * • Номер в контактах — имя крупно, заметка курсивом под ним,
 *   номер третьей строкой.
 * • Номера нет, но есть заметка — она ВМЕСТО имени: единственное,
 *   что человек знает об этом номере.
 * • Нет ни того, ни другого — только номер, и он же заголовок.
 *
 * Правила общие с журналом вызовов и карточкой абонента: их задаёт
 * NoteDisplay. Своя реализация здесь означала бы, что экраны разойдутся
 * при следующей правке.
 *
 * ── Почему номер показывается даже при известном имени ─────────────────────
 * По нему решают, брать ли трубку: один человек звонит с рабочего
 * и личного, и это меняет ответ. Исключение — когда номер уже стоит
 * заголовком, дублировать его незачем.
 *
 * ── Почему заметка курсивом ────────────────────────────────────────────────
 * Курсив отличает пометку человека от данных телефонии. «Мошенник» —
 * это то, что записал он сам, а не то, что сообщила сеть, и путать
 * одно с другим нельзя.
 */
@Composable
internal fun CallerIdentity(
    display: NoteDisplay.Result,
    number: String,
    /** «Билайн · Москва и Московская область» или null. */
    carrierLine: String?,
    titleSize: TextUnit,
    /** Слот и название SIM вызова (2.1.3); null — подписи нет. */
    simSlot: Int? = null,
    simName: String? = null,
    /** Вместо номера под именем — например, тип номера. null — номер. */
    numberLine: String? = null,
    /**
     * У номера метка «спам» или «мошенники».
     *
     * Заголовок тогда красный: цвет доходит до человека раньше текста,
     * а на экране вызова счёт идёт на секунды.
     */
    danger: Boolean = false,
    /** «по данным оператора» (1.8.0): чьё имя в заголовке. null — не нужно. */
    operatorLine: String? = null,
    /** Для заголовка: от него идут волны, когда фото нет (1.8.1). */
    titleModifier: Modifier = Modifier
) {
    /*
     * СЛОВО НЕ РВЁТСЯ ПОСЕРЕДИНЕ (2.6.0, крайние настройки: шрифт 160 %,
     * экран 360 dp — «Константинопольс / кий»). FitText уменьшает имя,
     * пока самое длинное слово не встанет в строку (не меньше 50 %).
     */
    com.ogneliss.dialer.ui.components.FitText(
        display.title,
        modifier = titleModifier,
        color = if (danger) MaterialTheme.colorScheme.danger else androidx.compose.ui.graphics.Color.Unspecified,
        // До половины: при шрифте 160 % имя больше обычного вдвое — половина и есть обычное
        minScale = 0.5f,
        style = androidx.compose.ui.text.TextStyle(
        fontSize = titleSize,
        // 2.7.6: над снимком — мягкая тень, имя читается на пёстром фоне
        shadow = callTextShadow(),
        /*
         * МЕЖСТРОЧНЫЙ ИНТЕРВАЛ ЗАДАЁТСЯ ВМЕСТЕ С РАЗМЕРОМ.
         *
         * ══════════════════════════════════════════════════════════════════
         * ЧТО БЫЛО НЕ ТАК
         * ══════════════════════════════════════════════════════════════════
         * Указан был только fontSize. Интервал при этом остаётся
         * от стиля по умолчанию — он рассчитан на обычный текст,
         * а не на 36 sp.
         *
         * Пока имя помещалось в строку, разницы не было. Длинное —
         * «Дмитрий Плиточник Краснодар» — переносилось на две,
         * и строки наезжали друг на друга.
         *
         * ── Почему 1.15 ────────────────────────────────────────────────────
         * Обычный для заголовков множитель — 1.2–1.3, но здесь текст
         * крупный и в одну-две строки: широкий интервал разрывал бы
         * имя на два несвязанных куска. 1.15 достаточно, чтобы буквы
         * не задевали друг друга, и достаточно тесно, чтобы имя
         * читалось целиком.
         */
        lineHeight = titleSize * 1.15f
        ),
        textAlign = TextAlign.Center,
        /*
         * Три строки — предел.
         *
         * Совсем длинное имя иначе вытеснит номер и кнопки за край
         * экрана. Обрыв многоточием честнее: видно, что имя длиннее,
         * и остальное на месте. Номер — одной (2.12.4): при шрифте 200 % он рвался надвое.
         */
        maxLines = if (display.title == PhoneFormatter.format(number)) 1 else 3
    )

    // Источник имени — сразу под ним, мелко и прямым начертанием:
    // это сведения сети, а не пометка человека (та — курсивом ниже)
    operatorLine?.let { line ->
        Spacer(Modifier.height(Space.xxs))
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center
        )
    }

    display.subtitle?.let { note ->
        Spacer(Modifier.height(Space.xs))
        Text(
            note,
            style = MaterialTheme.typography.bodyLarge,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }

    // Номер не дублируется, если он уже стоит заголовком
    // Номера нет (конференция, 2.12.4) — и пустой строки под именем тоже
    val shownNumber = numberLine ?: PhoneFormatter.format(number)
    if (display.title != PhoneFormatter.format(number) && shownNumber.isNotBlank()) {
        Spacer(Modifier.height(Space.xs))
        // 2.7.6: над снимком — крупнее и чётче (CallNumberText)
        CallNumberText(shownNumber)
    }

    /*
     * Оператор и регион — мельче номера.
     *
     * Порядок сверху вниз: кто звонит, с какого номера, откуда номер.
     * Последнее — уточнение, и набирать его тем же кеглем значит
     * спорить с именем за внимание в те три секунды, что есть
     * на решение.
     */
    carrierLine?.let {
        Spacer(Modifier.height(Space.xs))
        Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline,
            textAlign = TextAlign.Center,
            modifier = Modifier.wholeOrNone()
        )
    }

    /*
     * Через какую SIM идёт вызов (2.1.3) — последней строкой, цветом карты
     * (SimColors), как пометки SIM в журнале: «▯ SIM 1» или «▯ SIM 2 ·
     * Рабочая», если карте дано своё название. При одной SIM строки нет.
     */
    simSlot?.let { slot ->
        val ordinal = "SIM ${slot + 1}"
        val label = if (simName.isNullOrBlank() || simName == ordinal) ordinal else "$ordinal · $simName"
        val simColor = com.ogneliss.dialer.ui.theme.SimColors.of(slot)
        Spacer(Modifier.height(Space.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                OgnelissIcons.SimCard,
                contentDescription = null,
                tint = simColor,
                modifier = Modifier.size(FlowUi.iconSizeInline)
            )
            Spacer(Modifier.width(Space.xs))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = simColor)
        }
    }
}

/**
 * ПОРТРЕТ ЗВОНЯЩЕГО.
 *
 * ── Почему отдельным компонентом ───────────────────────────────────────────
 * Рисуется в двух ориентациях с разным размером. Держать две копии
 * означало бы, что при следующей правке одну забудут — и при повороте
 * телефона портрет вёл бы себя иначе.
 *
 * ── Без фотографии портрета нет вовсе ──────────────────────────────────────
 * Раньше при отсутствии снимка рисовался серый круг с силуэтом. На экране
 * вызова он занимал верхнюю треть и не сообщал ничего: силуэт одинаков
 * у всех, кто не завёл фотографию, а таких большинство. Имя при этом
 * уезжало вниз, и у длинного имени в три строки — «Екатерина
 * Ставропольская Квартиросъемщик» — на него оставалась узкая полоса.
 *
 * Теперь: есть снимок — есть портрет, нет снимка — экран начинается
 * с имени.
 *
 * ⚠️ Компонент возвращает пустоту, поэтому отступ ПОСЛЕ него ставится
 * только вместе с портретом: иначе на экране без фотографии остался бы
 * висеть зазор от несуществующего элемента.
 */
@Composable
internal fun CallerAvatar(
    photoUri: String?,
    size: Dp,
    /** Скруглённый квадрат вместо круга (настройка «Фото на экране вызова», 1.5.5). */
    square: Boolean = false,
    modifier: Modifier = Modifier,
    /** Имя из книги, когда фото нет, — буквами на «Малахите» (2.12.4, [drawnPortraitName]). */
    name: String? = null
) {
    if (photoUri.isNullOrBlank() && name != null) {
        InitialsPortrait(name, size, if (square) MaterialTheme.shapes.extraLarge else CircleShape, modifier)
        return
    }
    // Пустой путь и путь на удалённый файл — одно и то же: показывать
    // нечего. Проверка на пустую строку нужна, потому что часть
    // прошивок отдаёт "" вместо null
    val uri = photoUri?.takeIf { it.isNotBlank() } ?: return

    /*
     * КРУГ, А НЕ СКРУГЛЁННЫЙ КВАДРАТ.
     *
     * ── Почему здесь исключение из общего правила ──────────────────────────
     * По правилам приложения аватары — shapes.extraLarge. На экране
     * вызова портрет остаётся единственным крупным пятном, и квадрат
     * с закруглениями спорил с круглыми кнопками управления
     * и с кнопкой завершения: три разные формы на пустом экране.
     *
     * 1.5.5: круг — по умолчанию; квадрат — по выбору пользователя
     * (отзыв в магазине), со скруглением шторок и диалогов: в мягком стиле
     * острый угол выбивался бы.
     *
     * ── Мягкий край вместо тени (1.5.7) ────────────────────────────────────
     * Было: обрезка по форме и тень 4 dp — чёткий тёмный край посреди
     * светлых волн («слишком резкие границы», автор, 22.10). Стало: край
     * фото растворяется на 4 % поперечника, под ним — светлый ореол цвета
     * страницы; тени нет. Разбор — SoftPortrait.kt.
     */
    val shape = if (square) MaterialTheme.shapes.extraLarge else CircleShape
    Box(
        modifier
            .size(size)
            .softHalo(
                shape,
                MaterialTheme.colorScheme.surfaceBright.copy(alpha = PORTRAIT_HALO_ALPHA),
                PORTRAIT_HALO
            )
    ) {
        // Другой человек — прежнее лицо убирается сразу, не дожидаясь нового (2.12.4)
        androidx.compose.runtime.key(uri) { AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // Во весь портрет: размер может задать и раскладка (1.5.6)
            modifier = Modifier
                .fillMaxSize()
                .softPortrait(
                    shape,
                    PORTRAIT_FEATHER,
                    placeholder = MaterialTheme.colorScheme.surfaceContainerHighest
                )
        ) }
    }
}

/** Растворение края портрета — доля поперечника (набросок F, 1.5.7). */
private const val PORTRAIT_FEATHER = 0.04f
/** Ореол вокруг портрета: ширина — доля поперечника, плотность у края. */
private const val PORTRAIT_HALO = 0.06f
private const val PORTRAIT_HALO_ALPHA = 0.85f

/**
 * ПОРТРЕТ С БУКВАМИ НА ВЫЗОВЕ (2.12.4, «Малахит»). Было: контакт без фото — одно имя посреди
 * экрана, хотя в журнале и карточке у него цветной круг. Стало: тот же круг с теми же буквами —
 * человека узнают по цвету раньше, чем прочтут имя. У незнакомого номера круга нет, как и было:
 * силуэт у всех одинаков и места под именем не стоит.
 */
@Composable
private fun InitialsPortrait(name: String, size: Dp, shape: androidx.compose.ui.graphics.Shape, modifier: Modifier) {
    val look = remember(name) { AvatarPalette.pastel(name) }
    BoxWithConstraints(modifier.size(size).clip(shape).background(look.brush), contentAlignment = Alignment.Center) {
        Text(
            Initials.of(name).orEmpty(),
            fontSize = with(LocalDensity.current) { (maxWidth * 0.36f).toSp() },
            fontWeight = FontWeight.Medium,
            color = look.ink,
            maxLines = 1,
            // Имя написано рядом словами
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

/** Имя для портрета с буквами: фото нет, фон «Малахит», и имя — из книги, а не от оператора. */
@Composable
internal fun drawnPortraitName(photoUri: String?, name: String?, onAmbient: Boolean): String? = name?.takeIf {
    photoUri.isNullOrBlank() && onAmbient && LocalAmbientStyle.current == AmbientStyle.MALACHITE && Initials.of(it) != null
}
