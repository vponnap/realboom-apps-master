package com.railcab.wallet.domain.model;

/** Delivery state of an outbox event. */
public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
