package com.railcab.franchise.domain.onboarding;

/** What a bank routing code is; derived from the account's country, never sent by the caller. */
public enum RoutingType {
    IFSC,
    ABA,
    SORT_CODE,
    SWIFT
}
