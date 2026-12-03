package com.railcab.wallet.domain.model;

/** State of a lot allocation: reserved by a hold, consumed, or given back to its lot. */
public enum AllocationStatus {
    HELD,
    ALLOCATED,
    RELEASED
}
