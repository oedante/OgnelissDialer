package com.ogneliss.dialer.data

/**
 * КАКОЙ АККАУНТ ТЕЛЕФОНИИ — КАКАЯ КАРТА (2.12.4, ревью 08). Чистая логика, без Android.
 *
 * Было: id аккаунта равен номеру подписки, иначе — аккаунт с тем же местом в списке. Среди аккаунтов
 * бывают и не карты (SIP, звонки мессенджеров), а карта без голосовой связи аккаунта не имеет — места
 * сдвигались, и звонок мог уйти с другой карты.
 *
 * Стало — от надёжного к догадке: id, подписка по данным системы, номер самой карты, название,
 * которое есть только у одной. По месту — последним и только если карт и аккаунтов осталось поровну.
 */
internal object SimAccounts {

    data class Account(
        val id: String,
        /** Подписка по данным системы (Android 11+); null — не сообщила. */
        val subId: Int? = null,
        val label: String? = null
    )

    /**
     * Слот → id аккаунта; карты без пары в ответе нет.
     * @param iccIds подписка → номер самой карты: до Android 9 он и есть id аккаунта
     * @param guess можно ли по месту; для журнала — нет: лучше без метки, чем с чужой
     */
    fun match(
        slots: List<SimSlot>,
        accounts: List<Account>,
        iccIds: Map<Int, String> = emptyMap(),
        guess: Boolean = true
    ): Map<Int, String> {
        val found = sortedMapOf<Int, String>()
        val freeSlots = slots.sortedBy { it.slotIndex }.toMutableList()
        val freeAccounts = accounts.toMutableList()

        fun pair(same: (SimSlot, Account) -> Boolean) {
            for (slot in freeSlots.toList()) {
                val account = freeAccounts.filter { same(slot, it) }.singleOrNull() ?: continue
                // И у аккаунта карта должна быть одна: две «MTS» ничего не различают
                if (freeSlots.count { same(it, account) } != 1) continue
                found[slot.slotIndex] = account.id
                freeSlots.remove(slot)
                freeAccounts.remove(account)
            }
        }
        pair { slot, account -> account.id == slot.subscriptionId.toString() }
        pair { slot, account -> account.subId == slot.subscriptionId }
        pair { slot, account -> iccIds[slot.subscriptionId]?.takeIf { it.isNotBlank() } == account.id }
        // Система знает подписку аккаунта, и это другая карта — названию и месту не верим
        freeAccounts.removeAll { account -> account.subId != null }
        pair { slot, account -> !slot.systemName.isNullOrBlank() && slot.systemName == account.label }
        if (guess && freeSlots.size == freeAccounts.size) {
            freeSlots.zip(freeAccounts).forEach { (slot, account) -> found[slot.slotIndex] = account.id }
        }
        return found
    }
}
