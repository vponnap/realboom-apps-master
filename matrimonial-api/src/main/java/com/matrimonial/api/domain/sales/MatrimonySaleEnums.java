package com.matrimonial.api.domain.sales;

/** The closed sets of a matrimony sale posted to the Wallet-only ledger (docs/OPERATING_MODEL_DESIGN.md, section 6). */
public final class MatrimonySaleEnums {

    private MatrimonySaleEnums() {
    }

    /** What was sold. Each kind is its own request type in Wallet (its own {@code SYS_SALES} account). */
    public enum SaleKind {
        /** A subscription plan bought through the payment gateway. */
        SUBSCRIPTION,
        /** A credit pack bought through the payment gateway. */
        CREDIT_PACK,
        /** The onboarding fee collected offline (cash, UPI, bank transfer) by a staff member or agent. */
        ONBOARDING_FEE
    }

    /** How the sale was paid; the franchise service and Wallet take the same names. */
    public enum PaymentSource {
        /** Through the payment gateway: Wallet books it from gateway clearing. */
        GATEWAY,
        /** In cash to a staff member or agent and recorded by hand: Wallet books it from the offline sales account. */
        OFFLINE
    }

    /** Who operates the sale, fixed once and never looked up again. */
    public enum OperatorType {
        /** The organization itself (a DIRECT organization, or a HYBRID place no franchise covers): no owner or agent share. */
        ORGANIZATION,
        /** The customer's franchise in a FRANCHISE or HYBRID organization: shared by the franchise's plan. */
        FRANCHISE
    }

    /** Where the posting stands. */
    public enum PostingStatus {
        /** Recorded, not yet booked (or the last try failed); the background job tries it again. */
        PENDING,
        /** Booked: the franchise service stored it and Wallet holds the SALE journal. */
        POSTED,
        /** Refunded in full before it was ever sent to the ledger: never posted. */
        CANCELLED
    }

    /** Where the reversal of a refunded sale stands. */
    public enum ReversalStatus {
        /** Recorded, not yet applied (or the last try failed, or the sale is still being posted); the background job tries again. */
        PENDING,
        /** Posted: the franchise ledger and Wallet gave back the refunded part of the sale (SALE_REFUND). */
        POSTED,
        /** The sale had never been sent to the ledger: the refund was taken off the pending sale instead (or it was cancelled). */
        APPLIED_BEFORE_POSTING
    }
}
