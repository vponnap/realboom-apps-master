package com.matrimonial.api.repository;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface InterestRepository {
    Interest save(Interest interest);

    Optional<Interest> findById(String id);

    Optional<Interest> findBySenderProfileIdAndReceiverProfileId(String senderProfileId, String receiverProfileId);

    List<Interest> findByReceiverProfileId(String receiverProfileId);

    List<Interest> findBySenderProfileId(String senderProfileId);

    List<Interest> findByStatus(DomainEnums.InterestStatus status);

    void deleteById(String id);

    long count();

    long countByStatus(DomainEnums.InterestStatus status);

    /** Used for the free daily interest cap (see OperationalSettingsService.interestFreeDailyLimit) - counts interests sent since the given instant, regardless of status. */
    long countBySenderProfileIdAndCreatedAtAfter(String senderProfileId, Instant since);

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<Interest> findCreatedBetween(Instant from, Instant to);
}
