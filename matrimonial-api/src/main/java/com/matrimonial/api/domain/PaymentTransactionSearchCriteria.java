package com.matrimonial.api.domain;

import lombok.Builder;

import java.time.Instant;

/**
 * Ops-side filters for the payment console. Plain domain types only - each backend's
 * repository turns this into its own query, so nothing Mongo- or JPA-specific appears here.
 *
 * Unlike the customer's own history (naturally bounded by one profile, so it can be paged in
 * memory), this searches across every customer and has to be a real paginated query - see
 * CLAUDE.md's note on InMemoryPaginator's limits.
 *
 * @param createdFrom inclusive lower bound on createdAt; null means unbounded.
 * @param createdTo   exclusive upper bound on createdAt; null means unbounded.
 */
@Builder
public record PaymentTransactionSearchCriteria(String profileId,
                                                DomainEnums.PaymentStatus status,
                                                DomainEnums.PaymentTransactionType type,
                                                DomainEnums.PaymentGatewayType gatewayType,
                                                Instant createdFrom,
                                                Instant createdTo) {
}
