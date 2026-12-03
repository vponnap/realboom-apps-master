package com.railcab.franchise.domain.earnings;

/** Which side of an owner's earnings: the payable account (AVAILABLE) or its pending twin (sales whose money has not arrived). */
public enum EarningsState {
    AVAILABLE,
    PENDING
}
