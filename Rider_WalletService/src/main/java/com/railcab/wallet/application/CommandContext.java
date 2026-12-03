package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainConstants;

/**
 * Who posts a journal and under which idempotency key.
 *
 * @param tenantId          tenant
 * @param initiatedByUserId initiator stored on the journal
 * @param initiatedByRole   initiator role stored on the journal
 * @param scope             idempotency scope: the user id, {@code SERVICE} for internal callers, {@code SYSTEM}
 * @param idempotencyKey    the key
 * @param requestHash       SHA-256 of the canonical request
 * @param correlationId     request correlation id
 */
public record CommandContext(String tenantId, String initiatedByUserId, String initiatedByRole, String scope,
                             String idempotencyKey, String requestHash, String correlationId) {

    /** @return the context of a request made by an authenticated caller */
    public static CommandContext of(CallerIdentity caller, String idempotencyKey, String requestHash,
                                    String correlationId) {
        String scope = caller.service() ? WalletApplicationConstants.SERVICE_SCOPE : caller.userId();
        String role = caller.service() ? WalletApplicationConstants.SERVICE_ROLE
                : (caller.role() == null ? WalletDomainConstants.SYSTEM_INITIATOR : caller.role());
        return new CommandContext(caller.tenantId(), caller.userId(), role, scope, idempotencyKey, requestHash,
                correlationId);
    }

    /** @return the context of a journal the service posts by itself */
    public static CommandContext system(String tenantId, String idempotencyKey, String requestHash,
                                        String correlationId) {
        return new CommandContext(tenantId, WalletDomainConstants.SYSTEM_INITIATOR,
                WalletDomainConstants.SYSTEM_INITIATOR, WalletDomainConstants.SYSTEM_SCOPE, idempotencyKey,
                requestHash, correlationId);
    }
}
