package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
/**
 * The parts of a wallet JournalView this service needs.
 *
 * @param journalId   wallet journal id (needed to refund a consume)
 * @param journalType CONSUME, ADMIN_GRANT, REFUND, AGENT_COMMISSION ...
 * @param totalAmount decimal string, e.g. {@code "10.00"}
 * @param replayed    true when the wallet answered a retry with the original journal
 */
public record WalletJournal(String journalId, String journalType, Money totalAmount, boolean replayed) {
}
