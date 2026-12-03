package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.repository.document.FranchiseProposalDocument;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

interface SpringDataFranchiseProposalMongoRepository extends MongoRepository<FranchiseProposalDocument, String> {
    List<FranchiseProposalDocument> findByTenantIdAndProfileAIdAndProfileBId(String tenantId, String profileAId, String profileBId);

    List<FranchiseProposalDocument> findByCommissionStatus(com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus status,
                                                           org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByStageAndMeetingAtBetweenAndMeetingReminderSentAtIsNull(
            com.matrimonial.api.domain.franchise.ProposalStage stage, java.time.Instant from, java.time.Instant to,
            org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByStageAndFirstResponseDueAtBeforeAndSlaBreachNotifiedAtIsNull(
            com.matrimonial.api.domain.franchise.ProposalStage stage, java.time.Instant now, org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByTenantIdAndProfileAIdIn(String tenantId, java.util.Collection<String> profileIds,
                                                                  org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByTenantIdAndProfileBIdIn(String tenantId, java.util.Collection<String> profileIds,
                                                                  org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByTenantIdAndCreatedAtGreaterThanEqual(String tenantId, java.time.Instant since,
                                                                               org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByTenantIdAndFranchiseIdInAndCreatedAtGreaterThanEqual(
            String tenantId, java.util.Collection<String> franchiseIds, java.time.Instant since, org.springframework.data.domain.Pageable pageable);

    List<FranchiseProposalDocument> findByTenantIdAndFranchiseBIdInAndCreatedAtGreaterThanEqual(
            String tenantId, java.util.Collection<String> franchiseIds, java.time.Instant since, org.springframework.data.domain.Pageable pageable);

    Optional<FranchiseProposalDocument> findByIdAndTenantId(String id, String tenantId);
}
