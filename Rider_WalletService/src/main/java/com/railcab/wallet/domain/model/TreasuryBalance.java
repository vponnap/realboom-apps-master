package com.railcab.wallet.domain.model;

import java.time.Instant;

/**
 * What an organization may still issue in one app.
 *
 * @param appCode   the app
 * @param balance   credits still available to issue
 * @param updatedAt last change
 */
public record TreasuryBalance(String appCode, Money balance, Instant updatedAt) {
}
