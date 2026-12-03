package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.AccountKey;
import com.railcab.wallet.domain.model.AccountType;
import com.railcab.wallet.domain.model.OwnerType;
import com.railcab.wallet.domain.port.AccountRepository;

import java.time.Instant;
import java.util.Arrays;

/**
 * Creates an app's per-app SYSTEM ledger accounts (issuance, revenue, cash received, ...) up front, so the System accounts
 * screen lists an app as soon as it is configured instead of after its first posting. Idempotent: an existing account is kept.
 * Must run inside a transaction.
 */
public final class SystemAccountProvisioning {

    private SystemAccountProvisioning() {
    }

    /**
     * Ensures every per-app system account of {@code appCode} exists for the tenant.
     *
     * @return the number of account types checked
     */
    public static int ensureForApp(AccountRepository accounts, String tenantId, String appCode, Instant now) {
        AccountType[] types = Arrays.stream(AccountType.values())
                .filter(t -> t.ownerType() == OwnerType.SYSTEM && t.perApp()).toArray(AccountType[]::new);
        for (AccountType type : types) {
            accounts.ensure(AccountKey.system(tenantId, type, appCode), now);
        }
        return types.length;
    }
}
