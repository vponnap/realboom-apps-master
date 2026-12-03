package com.railcab.franchise.domain.subscription;

/** Why a driver has no active subscription (sent to Dispatch and the Driver app as codes). */
public enum BlockedReason {
    /** The charge would take the dues over the organization's limit. */
    DUES_LIMIT,
    /** Wallet refused the charge for good. */
    PAYMENT_REFUSED,
    /** The plan is no longer offered to the driver. */
    PLAN_UNAVAILABLE,
    /** The driver never subscribed. */
    NO_SUBSCRIPTION,
    /** The paid period ended and auto-renew is off. */
    EXPIRED
}
