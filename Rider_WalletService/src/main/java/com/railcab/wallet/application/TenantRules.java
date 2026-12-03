package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;

/**
 * Who may reach organization-owned configuration that is not part of the ledger (commission rules, wallet apps,
 * reconciliation runs). Pure and stateless. A record with no organization belongs to the platform organization
 * (the configured default tenant): only that organization may read or change it.
 */
final class TenantRules {

    private TenantRules() {
    }

    /** @return true when the caller belongs to the platform organization */
    static boolean isPlatform(String callerTenant, String platformTenant) {
        return callerTenant != null && callerTenant.equals(platformTenant);
    }

    /** @return true when a record of {@code recordTenant} may be read: it is the caller's own, with unowned records belonging to the platform */
    static boolean canRead(String recordTenant, String callerTenant, String platformTenant) {
        return recordTenant == null || recordTenant.isBlank()
                ? isPlatform(callerTenant, platformTenant)
                : recordTenant.equals(callerTenant);
    }

    /** @return true when a record of {@code recordTenant} may be changed: the caller's own, or a shared one for the platform */
    static boolean canChange(String recordTenant, String callerTenant, String platformTenant) {
        return recordTenant == null ? isPlatform(callerTenant, platformTenant) : recordTenant.equals(callerTenant);
    }

    /**
     * @throws WalletDomainException FORBIDDEN unless the caller belongs to the platform organization
     */
    static void requirePlatform(String callerTenant, String platformTenant) {
        if (!isPlatform(callerTenant, platformTenant)) {
            throw new WalletDomainException(WalletErrorCode.FORBIDDEN, "Only the platform organization may do this");
        }
    }
}
