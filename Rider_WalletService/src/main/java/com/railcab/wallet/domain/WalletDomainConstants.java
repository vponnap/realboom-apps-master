package com.railcab.wallet.domain;

import java.math.RoundingMode;

/** Fixed values of the wallet domain. */
public final class WalletDomainConstants {

    private WalletDomainConstants() {
    }

    /** Scale of every money amount (NUMERIC(18,2)). */
    public static final int MONEY_SCALE = 2;
    /** Rounding used for derived amounts such as percentage commission. */
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;
    /** Owner id of system accounts. */
    public static final String SYSTEM_OWNER = "SYSTEM";
    /** Initiator user id and role of journals the service posts by itself (commission, hold expiry). */
    public static final String SYSTEM_INITIATOR = "SYSTEM";
    /** Idempotency scope of journals the service posts by itself. */
    public static final String SYSTEM_SCOPE = "SYSTEM";
    /** Prefix of the idempotency key of an automatic reversal (the commission of a reversed consume). */
    public static final String REVERSAL_KEY_PREFIX = "REV:";
    /** Prefix of the idempotency key of a hold released by the expiry job. */
    public static final String EXPIRY_KEY_PREFIX = "EXPIRE:";
    /** Percent divisor. */
    public static final int PERCENT_BASE = 100;
    /** Number of random hex characters in a generated account number. */
    public static final int ACCOUNT_NO_RANDOM_CHARS = 12;
    /** Separator in account numbers. */
    public static final String ACCOUNT_NO_SEPARATOR = "-";
    /** Reference type of a purchase journal (the reference id is the PaymentService payment id). */
    public static final String REFERENCE_PAYMENT = "PAYMENT";
    /** Reference type of a refund credit (the reference id is the refund id of the system that took the payment). */
    public static final String REFERENCE_REFUND = "REFUND";

    /** Reference type of a franchise commission journal; the reference id is the franchise service's ledger event id. */
    public static final String REFERENCE_FRANCHISE_EVENT = "FRANCHISE_EVENT";
    /** Reference type of a franchise agent allocation; the reference id is the agent's franchise membership id. */
    public static final String REFERENCE_FRANCHISE_AGENT = "FRANCHISE_AGENT";
    /** Unique index allowing one franchise agent allocation per membership (V14). */
    public static final String UK_FRANCHISE_AGENT_ALLOCATION = "uk_journal_franchise_agent_allocation_ref";
    /** Text PostgreSQL puts in a unique-index violation. */
    public static final String DUPLICATE_KEY_MESSAGE = "duplicate key value violates unique constraint";
    /** Unique index allowing one POSTED opening balance per user and app (V9). */
    public static final String UK_OPENING_BALANCE = "uk_journal_opening_balance";
    /** Unique index allowing one refund credit per refund id (V10). */
    public static final String UK_REFUND_CREDIT = "uk_journal_refund_credit_ref";
    /** Reference type of a ride sale (cash or gateway); the reference id is the ride id. */
    public static final String REFERENCE_RIDE = "RIDE";
    /** Reference type of a driver payout and its return; the reference id is the payout id. */
    public static final String REFERENCE_DRIVER_PAYOUT = "DRIVER_PAYOUT";
    /** Unique index allowing one POSTED sale per ride (V15). */
    public static final String UK_RIDE_SALE = "uk_journal_ride_sale_ref";
    /** Unique index allowing one payout, and one return, per payout id (V15). */
    public static final String UK_DRIVER_PAYOUT = "uk_journal_driver_payout_ref";
    /** Reference type of a driver subscription's cashback (PROMOTION_CREDIT); the reference id is the cashback's event id. */
    public static final String REFERENCE_DRIVER_SUBSCRIPTION_CASHBACK = "DRIVER_SUBSCRIPTION_CASHBACK";
    /** The promotions the platform pays a PROMOTION_CREDIT for. */
    public static final java.util.Set<String> PROMOTION_REFERENCES = java.util.Set.of(REFERENCE_DRIVER_SUBSCRIPTION_CASHBACK);
    /** Unique index allowing one POSTED promotion credit per event id (V23). */
    public static final String UK_PROMOTION_CREDIT = "uk_journal_promotion_credit_ref";
    /** Reference type of an agent or franchise payout and its return; the reference id is the payout id. */
    public static final String REFERENCE_EARNINGS_PAYOUT = "EARNINGS_PAYOUT";
    /** Unique index allowing one payout journal, and one return, per payout id (V20). */
    public static final String UK_EARNINGS_PAYOUT = "uk_journal_earnings_payout_ref";
    /** Unique index allowing one POSTED sale journal per sale event id (V16). */
    public static final String UK_SALE = "uk_journal_sale_ref";
    /** Reference type of an offline sales cash handover; the reference id is the handover receipt or batch the staff record. */
    public static final String REFERENCE_OFFLINE_HANDOVER = "OFFLINE_HANDOVER";
    /** Reference type of the one-time move of a driver's ride earnings to their payout balance; the reference id is the driver. */
    public static final String REFERENCE_EARNINGS_TRANSFER = "EARNINGS_TRANSFER";
}
