package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.MutualMatch;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MutualMatchRepository {
    MutualMatch save(MutualMatch match);

    Optional<MutualMatch> findById(String id);

    Optional<MutualMatch> findByProfileAIdAndProfileBId(String profileAId, String profileBId);

    List<MutualMatch> findByProfileAIdOrProfileBId(String profileAId, String profileBId);

    long countByStatus(DomainEnums.MutualMatchStatus status);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<MutualMatch> findCreatedBetween(Instant from, Instant to);
}
