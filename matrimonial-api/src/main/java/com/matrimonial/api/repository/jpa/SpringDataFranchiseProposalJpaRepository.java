package com.matrimonial.api.repository.jpa;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

interface SpringDataFranchiseProposalJpaRepository extends JpaRepository<FranchiseProposalEntity, String>, JpaSpecificationExecutor<FranchiseProposalEntity> {
    List<FranchiseProposalEntity> findByTenantIdAndProfileAIdAndProfileBId(String tenantId, String profileAId, String profileBId);

    List<FranchiseProposalEntity> findByCommissionStatus(com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus status,
                                                         org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByStageAndMeetingAtBetweenAndMeetingReminderSentAtIsNull(
            com.matrimonial.api.domain.franchise.ProposalStage stage, java.time.Instant from, java.time.Instant to,
            org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByStageAndFirstResponseDueAtBeforeAndSlaBreachNotifiedAtIsNull(
            com.matrimonial.api.domain.franchise.ProposalStage stage, java.time.Instant now, org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByTenantIdAndProfileAIdIn(String tenantId, java.util.Collection<String> profileIds,
                                                                org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByTenantIdAndProfileBIdIn(String tenantId, java.util.Collection<String> profileIds,
                                                                org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByTenantIdAndCreatedAtGreaterThanEqual(String tenantId, java.time.Instant since,
                                                                             org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByTenantIdAndFranchiseIdInAndCreatedAtGreaterThanEqual(
            String tenantId, java.util.Collection<String> franchiseIds, java.time.Instant since, org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalEntity> findByTenantIdAndFranchiseBIdInAndCreatedAtGreaterThanEqual(
            String tenantId, java.util.Collection<String> franchiseIds, java.time.Instant since, org.springframework.data.domain.Pageable pageable);

    Optional<FranchiseProposalEntity> findByIdAndTenantId(String id, String tenantId);
}
