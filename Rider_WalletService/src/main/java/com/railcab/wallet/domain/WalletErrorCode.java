package com.railcab.wallet.domain;

/** Machine-readable error codes of the wallet API (docs/WALLET_API_CONTRACT.md). */
public enum WalletErrorCode {
    VALIDATION_ERROR,
    INSUFFICIENT_BALANCE,
    ACCOUNT_FROZEN,
    APP_NOT_ENABLED,
    APP_NOT_GRANTED,
    IDEMPOTENCY_KEY_REQUIRED,
    IDEMPOTENCY_CONFLICT,
    HOLD_NOT_OPEN,
    LIMIT_EXCEEDED,
    CUSTOMER_NOT_FOUND,
    NOT_FOUND,
    FORBIDDEN,
    PURCHASE_DISABLED,
    /** The amount is at or above the approval threshold: ask for approval instead of doing it directly. */
    APPROVAL_REQUIRED,
    /** The posting belongs to a closed period and can no longer be reversed. */
    PERIOD_CLOSED,
    /** The person who raised a dispute cannot resolve it with a money movement. */
    FOUR_EYES_REQUIRED,
    /** The organization's budget for this app is too small for the grant. */
    TREASURY_EXHAUSTED,
    DOWNSTREAM_UNAVAILABLE,
    /** Another request holds a lock this posting needs for longer than the lock timeout; nothing was posted, retry. */
    BUSY,
    /** A statement export would hold more lines than the configured cap; choose a smaller period or use the paged API. */
    STATEMENT_TOO_LARGE,
    /** A partner float debit would take the balance below minus the credit limit; nothing was posted. */
    FLOAT_LIMIT_EXCEEDED,
    /** An internal call that must name its organization (service token claim or X-Tenant-Id) named none; nothing was posted. */
    TENANT_REQUIRED,
    /** The sale is not PENDING any more (already settled, cancelled or never pending), so it can not be settled or cancelled this way. */
    SALE_NOT_PENDING,
    /** The payout is not in a state that allows this step (e.g. marking paid before approval). */
    PAYOUT_STATE
}
