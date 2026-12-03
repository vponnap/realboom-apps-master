package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Terms of a partner float that do not live on the ledger account: the minimum-balance alert threshold and who last set the
 * credit limit. The credit limit amount itself is {@link Account#creditLimit()}.
 *
 * @param accountId         the float (AGENT_FLOAT) account
 * @param tenantId          organization
 * @param alertThreshold    notify and list the float when its balance falls below this; null for none
 * @param creditLimitSetBy  admin who last set the credit limit, or null when never set
 * @param creditLimitSetAt  when the current credit limit took effect
 * @param creditLimitReason the reason the admin gave
 */
public record FloatTerms(UUID accountId, String tenantId, Money alertThreshold, String creditLimitSetBy,
                         Instant creditLimitSetAt, String creditLimitReason) {
}
