package com.railcab.wallet.application.port;

import com.railcab.wallet.domain.model.WalletApp;

import java.util.Optional;

/**
 * Read-only queries behind the application-readiness facts. Every organization-owned query takes the organization
 * explicitly and filters on it; nothing here writes.
 */
public interface WalletReadinessPort {

    /** How many of an app's per-app system accounts exist in an organization, and how many of those are not ACTIVE. */
    record SystemAccounts(int present, int inactive) {
    }

    /** @return the wallet registration of an app ({@code wallet_app} is platform-wide), if any */
    Optional<WalletApp> findApp(String appCode);

    /** @return true when the organization has a treasury (issuing budget) row for the app */
    boolean treasuryConfigured(String tenantId, String appCode);

    /** @return the organization's per-app system accounts of the app */
    SystemAccounts systemAccounts(String tenantId, String appCode);
}
