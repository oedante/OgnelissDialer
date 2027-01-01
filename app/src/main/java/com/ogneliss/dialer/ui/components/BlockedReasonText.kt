package com.ogneliss.dialer.ui.components

import android.content.Context
import com.ogneliss.dialer.R
import com.ogneliss.dialer.call.SpamPolicy
import com.ogneliss.dialer.data.BlockedCallLog

/**
 * ПОДПИСЬ О БЛОКИРОВКЕ ДЛЯ СТРОКИ ЖУРНАЛА.
 *
 * ── Почему причина названа своими словами ──────────────────────────────────
 * «Заблокирован» без объяснения оставляет главный вопрос без ответа:
 * человек видит, что звонок не прошёл, но не знает, какое правило
 * сработало и где его менять.
 *
 * «Заблокирован — вы отметили как спам» отвечает сразу: понятно, что
 * произошло и что это его собственное решение, которое можно отменить.
 *
 * ── Почему «Без звука» отличается от «Заблокирован» ────────────────────────
 * При блокировке звонящий слышит короткие гудки — для него это «занято»
 * или «недоступен». При беззвучном пропуске идут обычные гудки, и он
 * решит, что вы просто не берёте трубку.
 *
 * Для человека это разница между «меня отсекли» и «до меня не дозвонились»,
 * и она влияет на то, перезвонит ли он.
 */
object BlockedReasonText {

    fun format(context: Context, entry: BlockedCallLog.Entry): String {
        val prefix = context.getString(
            when (entry.outcome) {
                BlockedCallLog.Outcome.BLOCKED -> R.string.blocked_prefix
                BlockedCallLog.Outcome.SILENCED -> R.string.silenced_prefix
            }
        )

        val reason = reasonRes(entry.reason)?.let { context.getString(it) }

        // Причина не у каждого решения: NO_RULE_MATCHED и подобные
        // означают «правило не сработало», и объяснять там нечего.
        // Перед тире — неразрывный пробел (2.10.0, обзор А16): тире не уходит в начало строки
        return if (reason != null) "$prefix\u00A0— $reason" else prefix
    }

    /**
     * «Проверить номер» (2.12.4): что будет, если номер позвонит сейчас, — «Пройдёт — есть
     * в контактах», «Заблокирован — тихие часы». [bySim] — решение для каждой SIM по порядку;
     * у карт оно разное — «SIM 1: … SIM 2: …».
     */
    fun checked(context: Context, bySim: List<SpamPolicy.Decision>): String {
        val lines = bySim.map { decision ->
            val outcome = context.getString(
                when (decision.action) {
                    SpamPolicy.Action.BLOCK -> R.string.blocked_prefix
                    SpamPolicy.Action.SILENCE -> R.string.silenced_prefix
                    SpamPolicy.Action.ALLOW -> R.string.rule_check_pass
                }
            )
            val reason = when (decision.reason) {
                SpamPolicy.Reason.ALLOW_LIST -> R.string.rule_check_allow_list
                SpamPolicy.Reason.IN_CONTACTS -> R.string.rule_check_in_contacts
                else -> reasonRes(decision.reason)
            }
            if (reason == null) outcome else outcome + "\u00A0— " + context.getString(reason)
        }
        return if (lines.distinct().size == 1) lines.first()
        else lines.mapIndexed { i, line -> "SIM ${i + 1}: $line" }.joinToString(". ")
    }

    /**
     * Причины, о которых есть что сказать.
     *
     * Разрешающие решения (ALLOW_LIST, IN_CONTACTS) сюда не попадают:
     * до этой подписи они не доходят, вызов прошёл.
     */
    fun reasonRes(reason: SpamPolicy.Reason): Int? = when (reason) {
        SpamPolicy.Reason.APP_BLOCK_LIST -> R.string.block_reason_app_list
        SpamPolicy.Reason.SYSTEM_BLOCK_LIST -> R.string.block_reason_system_list
        SpamPolicy.Reason.USER_TAG -> R.string.block_reason_user_tag
        SpamPolicy.Reason.HIDDEN_BLOCKED -> R.string.block_reason_hidden
        SpamPolicy.Reason.NOT_IN_CONTACTS -> R.string.block_reason_not_in_contacts
        SpamPolicy.Reason.OTHER_REGION -> R.string.block_reason_other_region
        // «Без звука — тихие часы» (1.8.0): видно, почему телефон молчал
        SpamPolicy.Reason.QUIET_HOURS -> R.string.block_reason_quiet_hours

        SpamPolicy.Reason.ALLOW_LIST,
        SpamPolicy.Reason.HIDDEN_ALLOWED,
        SpamPolicy.Reason.QUIET_REPEAT,
        SpamPolicy.Reason.UNSURE,
        SpamPolicy.Reason.IN_CONTACTS,
        SpamPolicy.Reason.NO_RULE_MATCHED -> null
    }
}
