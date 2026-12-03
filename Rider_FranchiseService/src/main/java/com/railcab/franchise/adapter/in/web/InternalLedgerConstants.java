package com.railcab.franchise.adapter.in.web;

/** Wire values of the internal ledger API ({@link InternalLedgerController}). */
final class InternalLedgerConstants {

    /** A refund was given back in Wallet as one SALE_REFUND journal. */
    static final String WALLET_SALE_REFUNDED = "SALE_REFUNDED";

    /** The sale journal is switched off here (franchise.sales-journal): the refund is in the ledger only. */
    static final String WALLET_LEDGER_ONLY = "LEDGER_ONLY";

    /**
     * A posting carried a payment but the sale journal is switched off here (franchise.sales-journal.enabled=false): nothing was
     * stored or booked, so the caller must not treat the sale as paid and should retry later.
     */
    static final String WALLET_SALES_JOURNAL_DISABLED = "SALES_JOURNAL_DISABLED";

    /** How a CASH sale reached the provider: notes and coins, or UPI to the provider's own UPI id. */
    static final String CHANNEL_PATTERN = "^(CASH|UPI)$";
    static final String CHANNEL_MESSAGE = "payment.channel must be CASH or UPI";

    private InternalLedgerConstants() {
    }
}
