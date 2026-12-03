package com.railcab.franchise.application;

import java.time.Instant;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandVoteStore.PlaceDemand;

/**
 * Demand votes (docs/OPERATING_MODEL_DESIGN.md, section 5): people ask for service in a place no franchise serves yet, and
 * the organization plans its franchises from the counts. The organization and the person always come from the token.
 */
public interface DemandVoteUseCase {

    /** The vote's outcome: {@code recorded} false when the person had already asked for the place and application. */
    record VoteResult(boolean recorded) {
    }

    /**
     * Records the signed-in person's vote.
     *
     * @throws com.railcab.franchise.domain.FranchiseException FORBIDDEN without a person, NOT_FOUND for an unknown or switched-off
     *         place, INVALID for a missing field or an application the organization does not use
     */
    VoteResult vote(String tenantId, String userId, String applicationCode, String locationId, DemandIntent intent);

    /**
     * Detaches a deleted account from its votes in every organization; the votes keep counting under anonymous ids. Called
     * by the service that deletes accounts, before it deletes; safe to repeat.
     *
     * @return how many votes were detached
     */
    int eraseVoter(String userId);

    /**
     * The place an app would ask for service in: by a map point ({@code lat}, {@code lng}: the place of the operating city
     * containing it) or, without a point, by a city name and optionally its state (the one active city or town of that name).
     * Says whether a franchise covers it for the application. Not found is an answer, not an error.
     *
     * @throws com.railcab.franchise.domain.FranchiseException INVALID for a missing application, half a point or neither a point
     *         nor a city, or an application the organization does not use
     */
    com.railcab.franchise.domain.demand.DemandPlace place(String tenantId, String applicationCode, Double lat, Double lng, String city,
                                                           String state);

    /** The planning view: places under {@code parentId} (top places when null) with their rolled-up votes, most first. */
    Paging.Result<PlaceDemand> summary(String tenantId, String applicationCode, String parentId, Instant from, Instant to,
                                       Paging.Query paging);
}
