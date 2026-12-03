package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface SpringDataInterestJpaRepository extends JpaRepository<InterestEntity, String> {
    Optional<InterestEntity> findBySenderProfileIdAndReceiverProfileId(String senderProfileId, String receiverProfileId);

    List<InterestEntity> findByReceiverProfileId(String receiverProfileId);

    List<InterestEntity> findBySenderProfileId(String senderProfileId);

    List<InterestEntity> findByStatus(DomainEnums.InterestStatus status);

    long countByStatus(DomainEnums.InterestStatus status);

    long countBySenderProfileIdAndCreatedAtAfter(String senderProfileId, Instant since);

    List<InterestEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
