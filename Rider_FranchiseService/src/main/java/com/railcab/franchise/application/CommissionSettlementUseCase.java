package com.railcab.franchise.application;

/**
 * Credits the earnings of a booked ledger event to the people's wallets. The ledger decides who earns what; the wallet, the only
 * writer of balances, holds the money. Safe to repeat: the wallet credits an event once.
 */
public interface CommissionSettlementUseCase {

    /** What happened to the event's wallet credit. */
    enum Status {
        /** Wallet credits are switched off (the ledger is in shadow mode); nothing was sent. */
        DISABLED,
        /** The shares were credited (or had been already). */
        CREDITED,
        /** The event has no share that belongs to a person's wallet (for example only the platform's), or it was reversed. */
        NOTHING_TO_CREDIT,
        /**
         * A company-run sale: its shares are recorded in the ledger only. Rewards of company-run sales reach wallets with the
         * Wallet-only ledger (docs/OPERATING_MODEL_DESIGN.md, section 6), not from here.
         */
        ORGANIZATION_SALE,
        /** The sale was booked as one Wallet journal with every party's share (franchise.sales-journal). */
        SALE_BOOKED,
        /** The sale's ledger event was reversed (for example the payer could not pay): nothing was booked. */
        SALE_REVERSED,
        /**
         * Wallet could not be reached: the sale is stored in the outbox and a relay books it later. NOT booked yet: the caller must
         * keep the sale unpaid and retry the same posting; the retry answers SALE_BOOKED once Wallet has it (docs/FRANCHISE_PLAN.md,
         * step 11).
         */
        SALE_QUEUED
    }

    /**
     * @param credited  how many people's shares were sent to the wallet
     * @param unresolved shares not credited because they are booked to a role, not to a known person
     */
    record Result(Status status, int credited, int unresolved) {
    }

    /** Credits the event's shares to wallets; throws when the wallet cannot be reached, so the caller retries. */
    Result settle(String tenantId, String franchiseId, String eventId, String appCode);
}
