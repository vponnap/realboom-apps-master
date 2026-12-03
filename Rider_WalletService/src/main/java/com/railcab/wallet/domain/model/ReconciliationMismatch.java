package com.railcab.wallet.domain.model;

/**
 * One invariant that did not hold during a reconciliation run.
 *
 * @param kind     which check failed, e.g. {@code ACCOUNT_BALANCE}
 * @param ref      what it failed for (account no, journal id, ...)
 * @param expected expected value
 * @param actual   actual value
 */
public record ReconciliationMismatch(String kind, String ref, String expected, String actual) {
}
