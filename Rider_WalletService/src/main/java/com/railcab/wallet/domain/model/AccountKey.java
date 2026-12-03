package com.railcab.wallet.domain.model;

import com.railcab.wallet.domain.WalletDomainConstants;

/**
 * Natural key of a ledger account: tenant, owner, type and (for per-app system accounts) app.
 *
 * @param tenantId    tenant
 * @param ownerType   owner type (always {@code accountType.ownerType()})
 * @param ownerId     owner user id or {@code SYSTEM}
 * @param accountType account type
 * @param appCode     app for per-app system accounts, otherwise null
 */
public record AccountKey(String tenantId, OwnerType ownerType, String ownerId, AccountType accountType, String appCode) {

    /** @return the key of a customer or agent account */
    public static AccountKey party(String tenantId, AccountType type, String userId) {
        return new AccountKey(tenantId, type.ownerType(), userId, type, null);
    }

    /** @return the key of a system account; {@code appCode} is ignored for types that are not per app */
    public static AccountKey system(String tenantId, AccountType type, String appCode) {
        return new AccountKey(tenantId, OwnerType.SYSTEM, WalletDomainConstants.SYSTEM_OWNER, type,
                type.perApp() ? appCode : null);
    }
}
